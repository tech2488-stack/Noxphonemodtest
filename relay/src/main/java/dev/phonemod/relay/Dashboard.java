package dev.phonemod.relay;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The moderation website (relay/MODERATION.md, sections Configuration and Dashboard): a small HTTP server on
 * 127.0.0.1 that nginx puts behind HTTPS. Moderators sign in with Discord; the pages live in the jar under
 * /dashboard and talk to the JSON API here, which hands every request to {@link ModerationApi}.
 */
public final class Dashboard {
    static final long STATE_TTL_MS = 10 * 60_000L;
    static final long SESSION_TTL_MS = 12 * 3600_000L;
    static final int MAX_BODY = 16 * 1024;
    /** consumed sign-in states remembered until they expire; the oldest is forgotten when full, never refusing a sign-in */
    static final int MAX_USED_STATES = 10_000;
    private static final int STATE_RANDOM = 16, STATE_SIGNED = STATE_RANDOM + 8, STATE_BYTES = STATE_SIGNED + 32;
    static final String CSP = "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; "
            + "connect-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";

    /** keeps documented nulls such as "hidden": null and "next": null */
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9-]{1,64}");
    private static final Pattern ASSET = Pattern.compile("[A-Za-z0-9._-]{1,100}");
    private static final Pattern KEY = Pattern.compile("post:[A-Za-z0-9-]{1,64}|comment:[A-Za-z0-9-]{1,64}:[A-Za-z0-9-]{1,64}");
    private static final Pattern IMG = Pattern.compile("/img/([A-Za-z0-9-]{1,64})/([0-9]{1,3})");
    private static final Pattern DISCORD_ID = Pattern.compile("[0-9]{1,25}");
    private static final Set<String> GET_API = Set.of("/api/me", "/api/stats", "/api/queue", "/api/posts", "/api/post",
            "/api/players", "/api/log");
    private static final Set<String> POST_API = Set.of("/api/decide", "/api/post/hide", "/api/post/delete",
            "/api/comment/hide", "/api/player/ban");
    private static final Map<String, String> TYPES = Map.of("js", "text/javascript; charset=utf-8",
            "css", "text/css; charset=utf-8", "svg", "image/svg+xml", "png", "image/png", "ico", "image/x-icon");

    /** one signed-in moderator; the access token from Discord is never kept */
    record Session(String token, String csrf, ModerationApi.Moderator who, long expires) {}

    private final ModerationApi api;
    private final HttpServer server;
    private final ThreadPoolExecutor pool;
    private final HttpClient http;
    private final String clientId, secret, dashboardUrl, discordApi;
    private final Set<String> moderators;
    private final boolean configured;
    private final SecureRandom random = new SecureRandom();
    /** signs OAuth states; made at startup and never written anywhere */
    private final SecretKeySpec stateKey;
    /** OAuth states already presented to /auth/callback -> their expiry, oldest first */
    private final LinkedHashMap<String, Long> usedStates = new LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) { return size() > MAX_USED_STATES; }
    };
    /** session token -> session */
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    /** the checks move time forward with this */
    volatile LongSupplier clock = System::currentTimeMillis;
    private volatile long nextPurge;

    /** starts the dashboard when relay.properties sets dashboard-port, or returns null when it's off */
    public static Dashboard start(Properties config, Path base, ModerationApi api) {
        int port;
        try {
            port = Integer.parseInt(config.getProperty("dashboard-port", "0").trim());
        } catch (NumberFormatException e) {
            System.err.println("[relay] dashboard-port isn't a number; the dashboard is off");
            return null;
        }
        if (port == 0) return null;
        try {
            Dashboard d = new Dashboard(config, base, api, port, System.getenv("CREDENTIALS_DIRECTORY"));
            System.out.println("[relay] dashboard on 127.0.0.1:" + d.port()
                    + (d.configured ? "" : " (Discord sign-in isn't set up yet)"));
            return d;
        } catch (IOException | RuntimeException e) {
            System.err.println("[relay] dashboard couldn't start on 127.0.0.1:" + port + ": " + e);
            return null;
        }
    }

    Dashboard(Properties config, Path base, ModerationApi api, int port, String credentialsDir) throws IOException {
        this.api = api;
        byte[] key = new byte[32];
        random.nextBytes(key);
        stateKey = new SecretKeySpec(key, "HmacSHA256");
        clientId = config.getProperty("discord-client-id", "").trim();
        secret = readSecret(config, base, credentialsDir);
        dashboardUrl = stripSlash(config.getProperty("dashboard-url", "").trim());
        String d = stripSlash(config.getProperty("discord-api", "").trim());
        discordApi = d.isEmpty() ? "https://discord.com" : d;
        Set<String> mods = new LinkedHashSet<>();
        for (String id : config.getProperty("moderators", "").split(",")) if (!id.isBlank()) mods.add(id.trim());
        moderators = Set.copyOf(mods);
        configured = !clientId.isEmpty() && !secret.isEmpty() && !moderators.isEmpty() && !dashboardUrl.isEmpty();
        http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        pool = new ThreadPoolExecutor(4, 4, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64), r -> {
            Thread t = new Thread(r, "relay-dashboard");
            t.setDaemon(true);
            return t;
        }, new ThreadPoolExecutor.AbortPolicy());
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 64);
        server.createContext("/", this::handle);
        server.setExecutor(pool);
        server.start();
    }

    public void stop() {
        server.stop(0);
        pool.shutdownNow();
        http.close();
    }

    /** the port it listens on */
    int port() { return server.getAddress().getPort(); }

    boolean configured() { return configured; }

    /** the Discord client secret: $CREDENTIALS_DIRECTORY/discord-client-secret, else discord-client-secret-file */
    static String readSecret(Properties config, Path base, String credentialsDir) {
        try {
            if (credentialsDir != null && !credentialsDir.isBlank()) {
                Path p = Path.of(credentialsDir, "discord-client-secret");
                if (Files.isRegularFile(p)) return Files.readString(p).trim();
            }
            String file = config.getProperty("discord-client-secret-file", "").trim();
            if (!file.isEmpty()) return Files.readString(base == null ? Path.of(file) : base.resolve(file)).trim();
        } catch (IOException | RuntimeException e) {
            System.err.println("[relay] dashboard couldn't read the Discord client secret (" + e.getClass().getSimpleName() + ")");
        }
        return "";
    }

    // ---- requests

    private void handle(HttpExchange ex) {
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getRawPath();
        if (path == null) path = "/";
        boolean json = path.startsWith("/api/") || path.startsWith("/img/");
        try (ex) {
            Headers h = ex.getResponseHeaders();
            h.set("Content-Security-Policy", CSP);
            h.set("X-Content-Type-Options", "nosniff");
            h.set("Referrer-Policy", "no-referrer");
            h.set("X-Frame-Options", "DENY");
            if (json) h.set("Cache-Control", "no-store");
            try {
                purge(false);
                if (json) api(ex, method, path);
                else route(ex, method, path);
            } catch (ModerationApi.ApiException e) {
                int status = e.status >= 400 && e.status <= 599 ? e.status : 400;
                if (json || path.startsWith("/auth/logout")) sendJson(ex, status, error(e.getMessage()));
                else page(ex, status, "Something's wrong", e.getMessage());
            } catch (Exception e) {
                System.err.println("[relay] dashboard: " + method + " " + path + " failed: " + e);
                if (json || path.startsWith("/auth/logout")) sendJson(ex, 500, error("server"));
                else page(ex, 500, "Something went wrong", "The relay ran into a problem. Try again.");
            }
        } catch (IOException ignored) {
            // the browser went away, or the response had already started
        }
    }

    private void route(HttpExchange ex, String method, String path) throws IOException {
        if (path.startsWith("/assets/")) {
            if (!method.equals("GET")) { page(ex, 405, "Not allowed", "That doesn't work here."); return; }
            asset(ex, path.substring("/assets/".length()));
            return;
        }
        boolean known = path.equals("/") || path.equals("/auth/login") || path.equals("/auth/callback") || path.equals("/auth/logout");
        if (!known) { page(ex, 404, "Not found", "There's nothing here."); return; }
        if (!configured) {
            if (path.equals("/auth/logout")) { sendJson(ex, 503, error("not configured")); return; }
            page(ex, 503, "Discord sign-in isn't set up yet",
                    "Set discord-client-id, the client secret, dashboard-url and moderators for the relay, then restart it.");
            return;
        }
        String want = path.equals("/auth/logout") ? "POST" : "GET";
        if (!method.equals(want)) {
            if (want.equals("POST")) sendJson(ex, 405, error("method"));
            else page(ex, 405, "Not allowed", "That doesn't work here.");
            return;
        }
        switch (path) {
            case "/" -> {
                ex.getResponseHeaders().set("Cache-Control", "no-store");
                if (session(ex) != null) servePage(ex, 200, "index.html");
                else servePage(ex, 200, "login.html");
            }
            case "/auth/login" -> login(ex);
            case "/auth/callback" -> callback(ex);
            default -> logout(ex);
        }
    }

    // ---- signing in

    private void login(HttpExchange ex) throws IOException {
        String state = newState(clock.getAsLong() + STATE_TTL_MS);
        Headers h = ex.getResponseHeaders();
        h.add("Set-Cookie", "nox_oauth=" + state + "; Path=/auth; Max-Age=" + STATE_TTL_MS / 1000 + "; HttpOnly; Secure; SameSite=Lax");
        h.set("Cache-Control", "no-store");
        h.set("Location", discordApi + "/oauth2/authorize?response_type=code&client_id=" + enc(clientId)
                + "&scope=identify&state=" + enc(state) + "&redirect_uri=" + enc(redirectUri()));
        ex.sendResponseHeaders(302, -1);
    }

    private void callback(HttpExchange ex) throws IOException {
        Map<String, String> q = query(ex);
        Headers h = ex.getResponseHeaders();
        h.set("Cache-Control", "no-store");
        h.add("Set-Cookie", "nox_oauth=; Path=/auth; Max-Age=0; HttpOnly; Secure; SameSite=Lax");
        String state = q.get("state"), cookie = cookie(ex, "nox_oauth");
        long expires = state == null ? -1 : stateExpiry(state);
        // a genuine, unexpired state is used up the first time it's presented, even when the rest is refused
        boolean fresh = expires > clock.getAsLong() && useState(state, expires);
        if (!fresh || cookie == null || !same(cookie, state)) {
            page(ex, 400, "Sign-in expired", "This sign-in link has expired or was already used. Go back and sign in again.");
            return;
        }
        String code = q.get("code");
        if (code == null || code.isEmpty() || code.length() > 512) {
            page(ex, 400, "Sign-in cancelled", "Discord didn't sign you in. Go back and try again.");
            return;
        }
        JsonObject user;
        try {
            user = discordUser(exchange(code));
        } catch (Exception e) {
            System.err.println("[relay] dashboard: Discord sign-in failed (" + e.getClass().getSimpleName()
                    + (e instanceof DiscordException ? ": " + e.getMessage() : "") + ")");
            page(ex, 502, "Couldn't sign in", "Discord sign-in didn't work. Go back and try again.");
            return;
        }
        String id = str(user, "id");
        if (id == null || !DISCORD_ID.matcher(id).matches() || !moderators.contains(id)) {
            servePage(ex, 403, "denied.html");
            return;
        }
        String name = str(user, "global_name");
        if (name == null || name.isBlank()) name = str(user, "username");
        if (name == null || name.isBlank()) name = id;
        if (name.length() > 64) name = name.substring(0, 64);
        Session s = new Session(token(), token(), new ModerationApi.Moderator(id, name), clock.getAsLong() + SESSION_TTL_MS);
        sessions.put(s.token(), s);
        System.out.println("[relay] dashboard: " + name + " (" + id + ") signed in");
        h.add("Set-Cookie", "nox_session=" + s.token() + "; Path=/; Max-Age=" + SESSION_TTL_MS / 1000 + "; HttpOnly; Secure; SameSite=Lax");
        h.set("Location", "/");
        ex.sendResponseHeaders(302, -1);
    }

    private void logout(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        Session s = session(ex);
        if (s == null) { sendJson(ex, 401, error("login")); return; }
        if (!csrfOk(ex, s)) { sendJson(ex, 403, error("csrf")); return; }
        sessions.remove(s.token());
        ex.getResponseHeaders().add("Set-Cookie", "nox_session=; Path=/; Max-Age=0; HttpOnly; Secure; SameSite=Lax");
        JsonObject o = new JsonObject();
        o.addProperty("ok", true);
        sendJson(ex, 200, o);
    }

    private String redirectUri() { return dashboardUrl + "/auth/callback"; }

    /** a failure talking to Discord; the message never carries what Discord sent */
    private static final class DiscordException extends IOException {
        DiscordException(String m) { super(m); }
    }

    private String exchange(String code) throws IOException, InterruptedException {
        String form = "client_id=" + enc(clientId) + "&client_secret=" + enc(secret) + "&grant_type=authorization_code"
                + "&code=" + enc(code) + "&redirect_uri=" + enc(redirectUri());
        HttpRequest req = HttpRequest.newBuilder(URI.create(discordApi + "/api/oauth2/token"))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new DiscordException("token status " + res.statusCode());
        String token = str(parseObject(res.body()), "access_token");
        if (token == null || token.isEmpty()) throw new DiscordException("no access token");
        return token;
    }

    private JsonObject discordUser(String token) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(discordApi + "/api/users/@me"))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json")
                .GET().build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new DiscordException("user status " + res.statusCode());
        return parseObject(res.body());
    }

    private static JsonObject parseObject(String body) throws DiscordException {
        try {
            JsonElement e = JsonParser.parseString(body);
            if (e != null && e.isJsonObject()) return e.getAsJsonObject();
        } catch (JsonParseException ignored) {}
        throw new DiscordException("unreadable answer");
    }

    // ---- sessions

    private Session session(HttpExchange ex) {
        String token = cookie(ex, "nox_session");
        if (token == null) return null;
        Session s = sessions.get(token);
        if (s == null) return null;
        if (s.expires() <= clock.getAsLong()) {
            sessions.remove(token);
            return null;
        }
        return s;
    }

    private static boolean csrfOk(HttpExchange ex, Session s) {
        String sent = ex.getRequestHeaders().getFirst("X-CSRF-Token");
        return sent != null && same(sent, s.csrf());
    }

    /** constant-time comparison */
    private static boolean same(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    /** drops expired sign-in states and sessions, at most once a minute unless forced */
    private void purge(boolean force) {
        long now = clock.getAsLong();
        if (!force && now < nextPurge) return;
        nextPurge = now + 60_000;
        synchronized (usedStates) { usedStates.values().removeIf(exp -> exp <= now); }
        sessions.values().removeIf(s -> s.expires() <= now);
    }

    int sessionCount() { return sessions.size(); }

    /** consumed states still remembered */
    int stateCount() { synchronized (usedStates) { return usedStates.size(); } }

    /** an OAuth state: 16 random bytes, the expiry, and an HMAC-SHA256 of both, URL-safe base64 */
    private String newState(long expires) {
        byte[] b = new byte[STATE_BYTES];
        random.nextBytes(b);
        ByteBuffer.wrap(b, STATE_RANDOM, 8).putLong(expires);
        System.arraycopy(mac(b), 0, b, STATE_SIGNED, 32);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** the expiry signed into a state, or -1 when it isn't one of ours */
    private long stateExpiry(String state) {
        byte[] b;
        try { b = Base64.getUrlDecoder().decode(state); } catch (IllegalArgumentException e) { return -1; }
        // one spelling per state, so a re-spelled copy can't slip past the used list
        if (b.length != STATE_BYTES || !Base64.getUrlEncoder().withoutPadding().encodeToString(b).equals(state)) return -1;
        byte[] sig = Arrays.copyOfRange(b, STATE_SIGNED, STATE_BYTES);
        if (!MessageDigest.isEqual(mac(b), sig)) return -1;
        return ByteBuffer.wrap(b, STATE_RANDOM, 8).getLong();
    }

    private byte[] mac(byte[] state) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(stateKey);
            m.update(state, 0, STATE_SIGNED);
            return m.doFinal();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    /** true the first time a state is used */
    private boolean useState(String state, long expires) {
        synchronized (usedStates) { return usedStates.putIfAbsent(state, expires) == null; }
    }

    /** 32 random bytes, URL-safe base64 */
    private String token() {
        byte[] b = new byte[32];
        random.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    // ---- API

    private void api(HttpExchange ex, String method, String path) throws IOException {
        if (!configured) { sendJson(ex, 503, error("not configured")); return; }
        Session s = session(ex);
        if (s == null) { sendJson(ex, 401, error("login")); return; }
        if (path.startsWith("/img/")) { image(ex, method, path); return; }
        boolean get = GET_API.contains(path), post = POST_API.contains(path);
        if (!get && !post) { sendJson(ex, 404, error("not found")); return; }
        if (!method.equals(get ? "GET" : "POST")) { sendJson(ex, 405, error("method")); return; }
        JsonObject out;
        if (get) {
            Map<String, String> q = query(ex);
            out = switch (path) {
                case "/api/me" -> {
                    JsonObject me = new JsonObject();
                    me.addProperty("id", s.who().id());
                    me.addProperty("name", s.who().name());
                    me.addProperty("csrf", s.csrf());
                    yield me;
                }
                case "/api/stats" -> api.stats();
                case "/api/queue" -> api.queue();
                case "/api/posts" -> api.posts(before(q.get("before")), limit(q.get("limit"), 1, 100, 50),
                        text(q.get("q")), oneOf(q.get("filter"), "filter", "all", "hidden", "stories"));
                case "/api/post" -> api.post(id(q.get("id"), "id"));
                case "/api/players" -> api.players(text(q.get("q")), oneOf(q.get("sort"), "sort", "rep", "name"),
                        limit(q.get("limit"), 1, 500, 200));
                default -> api.log(limit(q.get("limit"), 1, 1000, 200));
            };
        } else {
            if (!csrfOk(ex, s) || !isJson(ex)) { sendJson(ex, 403, error("csrf")); return; }
            JsonObject b = body(ex);
            ModerationApi.Moderator by = s.who();
            out = switch (path) {
                case "/api/decide" -> api.decide(key(str(b, "key")), oneOf(str(b, "decision"), "decision", null,
                        "approve", "reject", "dismiss"), by);
                case "/api/post/hide" -> api.hidePost(id(str(b, "id"), "id"), bool(b, "hidden"), by);
                case "/api/post/delete" -> api.deletePost(id(str(b, "id"), "id"), by);
                case "/api/comment/hide" -> api.hideComment(id(str(b, "postId"), "postId"),
                        id(str(b, "commentId"), "commentId"), bool(b, "hidden"), by);
                default -> api.ban(id(str(b, "uuid"), "uuid"), bool(b, "banned"), by);
            };
        }
        sendJson(ex, 200, out == null ? new JsonObject() : out);
    }

    private void image(HttpExchange ex, String method, String path) throws IOException {
        Matcher m = IMG.matcher(path);
        if (!m.matches()) { sendJson(ex, 404, error("not found")); return; }
        if (!method.equals("GET")) { sendJson(ex, 405, error("method")); return; }
        byte[] jpeg = api.image(m.group(1), Integer.parseInt(m.group(2)));
        if (jpeg == null) { sendJson(ex, 404, error("not found")); return; }
        send(ex, 200, "image/jpeg", jpeg);
    }

    private static boolean isJson(HttpExchange ex) {
        String ct = ex.getRequestHeaders().getFirst("Content-Type");
        if (ct == null) return false;
        int semi = ct.indexOf(';');
        return (semi < 0 ? ct : ct.substring(0, semi)).trim().toLowerCase(Locale.ROOT).equals("application/json");
    }

    private static JsonObject body(HttpExchange ex) throws IOException {
        String len = ex.getRequestHeaders().getFirst("Content-Length");
        if (len != null) {
            long n;
            try { n = Long.parseLong(len.trim()); } catch (NumberFormatException e) { throw bad(400, "body"); }
            if (n > MAX_BODY) throw bad(413, "too large");
        }
        byte[] b;
        try (InputStream in = ex.getRequestBody()) { b = in.readNBytes(MAX_BODY + 1); }
        if (b.length > MAX_BODY) throw bad(413, "too large");
        try {
            JsonElement e = JsonParser.parseString(new String(b, StandardCharsets.UTF_8));
            if (e != null && e.isJsonObject()) return e.getAsJsonObject();
        } catch (JsonParseException ignored) {}
        throw bad(400, "body");
    }

    private static ModerationApi.ApiException bad(int status, String error) {
        return new ModerationApi.ApiException(status, error);
    }

    private static String str(JsonObject o, String name) {
        JsonElement e = o.get(name);
        return e instanceof JsonPrimitive p && p.isString() ? p.getAsString() : null;
    }

    private static boolean bool(JsonObject o, String name) {
        JsonElement e = o.get(name);
        if (e instanceof JsonPrimitive p && p.isBoolean()) return p.getAsBoolean();
        throw bad(400, name);
    }

    private static String id(String v, String name) {
        if (v == null || !ID.matcher(v).matches()) throw bad(400, name);
        return v;
    }

    private static String key(String v) {
        if (v == null || !KEY.matcher(v).matches()) throw bad(400, "key");
        return v;
    }

    /** v must be one of options; missing means the first option, or 400 when there's no default */
    private static String oneOf(String v, String name, String... options) {
        if (v == null || v.isEmpty()) {
            if (options[0] != null) return options[0];
            throw bad(400, name);
        }
        for (String o : options) if (v.equals(o)) return v;
        throw bad(400, name);
    }

    private static int limit(String v, int min, int max, int def) {
        if (v == null || v.isEmpty()) return def;
        long n;
        try { n = Long.parseLong(v.trim()); } catch (NumberFormatException e) { throw bad(400, "limit"); }
        return (int) Math.max(min, Math.min(max, n));
    }

    private static long before(String v) {
        if (v == null || v.isEmpty() || v.equals("null")) return Long.MAX_VALUE;
        try { return Math.max(0, Long.parseLong(v.trim())); } catch (NumberFormatException e) { throw bad(400, "before"); }
    }

    /** a search text: at most 100 characters, without control characters */
    private static String text(String v) {
        if (v == null) return "";
        String t = v.replaceAll("\\p{Cntrl}", "").trim();
        return t.length() > 100 ? t.substring(0, 100) : t;
    }

    private static JsonObject error(String message) {
        JsonObject o = new JsonObject();
        o.addProperty("error", message == null ? "error" : message);
        return o;
    }

    // ---- static files

    private void asset(HttpExchange ex, String name) throws IOException {
        int dot = name.lastIndexOf('.');
        String type = dot > 0 ? TYPES.get(name.substring(dot + 1).toLowerCase(Locale.ROOT)) : null;
        byte[] b = type != null && ASSET.matcher(name).matches() && !name.startsWith(".") && !name.contains("..")
                ? resource("assets/" + name) : null;
        if (b == null) { page(ex, 404, "Not found", "There's nothing here."); return; }
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        send(ex, 200, type, b);
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream in = Dashboard.class.getResourceAsStream("/dashboard/" + name)) {
            return in == null ? null : in.readAllBytes();
        }
    }

    /** index.html, login.html or denied.html from the jar, or a plain stand-in when the build lacks it */
    private void servePage(HttpExchange ex, int status, String name) throws IOException {
        byte[] b = resource(name);
        if (b != null) { send(ex, status, "text/html; charset=utf-8", b); return; }
        switch (name) {
            case "login.html" -> page(ex, status, "NoxPhone+ moderation", "Moderators sign in with Discord.",
                    "/auth/login", "Sign in with Discord");
            case "denied.html" -> page(ex, status, "Not a moderator",
                    "This Discord account isn't on the relay's moderator list.", "/", "Back");
            default -> page(ex, status, "NoxPhone+ moderation", "The dashboard's pages are missing from this relay build.");
        }
    }

    private static void page(HttpExchange ex, int status, String title, String text) throws IOException {
        page(ex, status, title, text, "/", "Back to the dashboard");
    }

    private static void page(HttpExchange ex, int status, String title, String text, String link, String label) throws IOException {
        String html = "<!doctype html>\n<html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>" + esc(title) + "</title><link rel=\"stylesheet\" href=\"/assets/app.css\"></head>\n"
                + "<body><main class=\"message\"><h1>" + esc(title) + "</h1><p>" + esc(text) + "</p>"
                + "<p><a href=\"" + esc(link) + "\">" + esc(label) + "</a></p></main></body></html>\n";
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        send(ex, status, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    // ---- HTTP helpers

    private static void sendJson(HttpExchange ex, int status, JsonObject o) throws IOException {
        send(ex, status, "application/json; charset=utf-8", GSON.toJson(o).getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange ex, int status, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        boolean head = ex.getRequestMethod().equals("HEAD");
        ex.sendResponseHeaders(status, head || body.length == 0 ? -1 : body.length);
        if (!head && body.length > 0) {
            try (OutputStream out = ex.getResponseBody()) { out.write(body); }
        }
    }

    private static Map<String, String> query(HttpExchange ex) {
        Map<String, String> q = new HashMap<>();
        String raw = ex.getRequestURI().getRawQuery();
        if (raw == null || raw.isEmpty()) return q;
        for (String part : raw.split("&")) {
            if (part.isEmpty()) continue;
            int eq = part.indexOf('=');
            try {
                String k = URLDecoder.decode(eq < 0 ? part : part.substring(0, eq), StandardCharsets.UTF_8);
                String v = eq < 0 ? "" : URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8);
                q.putIfAbsent(k, v);
            } catch (IllegalArgumentException e) {
                throw bad(400, "query");
            }
        }
        return q;
    }

    private static String cookie(HttpExchange ex, String name) {
        for (String header : ex.getRequestHeaders().getOrDefault("Cookie", java.util.List.of())) {
            for (String part : header.split(";")) {
                String p = part.trim();
                if (p.startsWith(name + "=")) {
                    String v = p.substring(name.length() + 1);
                    return v.isEmpty() ? null : v;
                }
            }
        }
        return null;
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static String stripSlash(String s) {
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
