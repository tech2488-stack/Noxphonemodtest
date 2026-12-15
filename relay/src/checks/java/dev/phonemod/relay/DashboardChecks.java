package dev.phonemod.relay;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** The moderation website: Discord sign-in against a mock Discord, sessions, CSRF, headers and the API mapping. */
public final class DashboardChecks {
    private DashboardChecks() {}

    static final String SECRET = "s3cret-test";
    static final String CLIENT_ID = "4242";
    static final String SITE = "https://mod.example";
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01, 0x02, (byte) 0xFF, (byte) 0xD9};

    static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5)).build();

    record Res(int status, HttpHeaders headers, byte[] body) {
        String text() { return new String(body, StandardCharsets.UTF_8); }
        JsonObject json() { return JsonParser.parseString(text()).getAsJsonObject(); }
        String header(String name) { return headers.firstValue(name).orElse(null); }
        List<String> cookies() { return headers.allValues("Set-Cookie"); }
        String cookie(String name) {
            for (String c : cookies()) if (c.startsWith(name + "=")) return c;
            return null;
        }
    }

    /** records what the dashboard asked for and answers with canned JSON */
    static final class FakeApi implements ModerationApi {
        final List<String> calls = Collections.synchronizedList(new ArrayList<>());

        static JsonObject ok() {
            JsonObject o = new JsonObject();
            o.addProperty("ok", true);
            return o;
        }

        @Override public JsonObject stats() {
            calls.add("stats");
            JsonObject o = new JsonObject();
            o.addProperty("open", 3);
            o.addProperty("maxRep", MAX_REP);
            return o;
        }

        @Override public JsonObject queue() {
            calls.add("queue");
            JsonObject o = new JsonObject();
            o.add("items", new com.google.gson.JsonArray());
            return o;
        }

        @Override public JsonObject decide(String key, String decision, Moderator by) {
            if (key.equals("post:decided")) throw new ApiException(409, "already decided");
            if (key.equals("post:missing")) throw new ApiException(404, "no such item");
            calls.add("decide " + key + " " + decision + " " + by.id() + " " + by.name());
            JsonObject o = ok();
            o.addProperty("affected", 2);
            return o;
        }

        @Override public JsonObject posts(long before, int limit, String query, String filter) {
            calls.add("posts " + before + " " + limit + " [" + query + "] " + filter);
            JsonObject o = new JsonObject();
            o.add("posts", new com.google.gson.JsonArray());
            o.add("next", com.google.gson.JsonNull.INSTANCE);
            return o;
        }

        @Override public JsonObject post(String id) {
            if (id.equals("missing")) throw new ApiException(404, "no such post");
            if (id.equals("boom")) throw new IllegalStateException("kaboom");
            calls.add("post " + id);
            JsonObject o = new JsonObject();
            o.addProperty("id", id);
            return o;
        }

        @Override public JsonObject hidePost(String id, boolean hidden, Moderator by) {
            calls.add("hidePost " + id + " " + hidden + " " + by.id());
            return ok();
        }

        @Override public JsonObject deletePost(String id, Moderator by) {
            calls.add("deletePost " + id + " " + by.id());
            return ok();
        }

        @Override public JsonObject hideComment(String postId, String commentId, boolean hidden, Moderator by) {
            calls.add("hideComment " + postId + " " + commentId + " " + hidden + " " + by.id());
            return ok();
        }

        @Override public JsonObject players(String query, String sort, int limit) {
            calls.add("players [" + query + "] " + sort + " " + limit);
            JsonObject o = new JsonObject();
            o.add("players", new com.google.gson.JsonArray());
            return o;
        }

        @Override public JsonObject ban(String uuid, boolean banned, Moderator by) {
            calls.add("ban " + uuid + " " + banned + " " + by.id());
            return ok();
        }

        @Override public JsonObject log(int limit) {
            calls.add("log " + limit);
            JsonObject o = new JsonObject();
            o.add("entries", new com.google.gson.JsonArray());
            return o;
        }

        @Override public byte[] image(String postId, int k) {
            calls.add("image " + postId + " " + k);
            return postId.equals("p1") && k == 0 ? JPEG : null;
        }

        String last() { synchronized (calls) { return calls.isEmpty() ? null : calls.get(calls.size() - 1); } }
    }

    /** a stand-in for discord.com: /api/oauth2/token and /api/users/@me */
    static final class MockDiscord {
        final HttpServer server;
        final List<String> problems = Collections.synchronizedList(new ArrayList<>());
        final List<String> requests = Collections.synchronizedList(new ArrayList<>());

        MockDiscord() throws IOException {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 16);
            server.createContext("/api/oauth2/token", this::token);
            server.createContext("/api/users/@me", this::me);
            server.start();
        }

        String base() { return "http://127.0.0.1:" + server.getAddress().getPort(); }

        void token(HttpExchange ex) throws IOException {
            requests.add("token");
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> f = new HashMap<>();
            for (String part : body.split("&")) {
                int eq = part.indexOf('=');
                if (eq > 0) f.put(URLDecoder.decode(part.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8));
            }
            if (!ex.getRequestMethod().equals("POST")) problems.add("token method " + ex.getRequestMethod());
            String ct = ex.getRequestHeaders().getFirst("Content-Type");
            if (ct == null || !ct.startsWith("application/x-www-form-urlencoded")) problems.add("token content type " + ct);
            if (!SECRET.equals(f.get("client_secret"))) problems.add("client_secret");
            if (!CLIENT_ID.equals(f.get("client_id"))) problems.add("client_id");
            if (!"authorization_code".equals(f.get("grant_type"))) problems.add("grant_type");
            if (!(SITE + "/auth/callback").equals(f.get("redirect_uri"))) problems.add("redirect_uri " + f.get("redirect_uri"));
            String code = f.get("code");
            String token = code == null ? null : switch (code) {
                case "good-code" -> "tok-mod";
                case "other-code" -> "tok-user";
                default -> null;
            };
            if ("fail-code".equals(code)) { reply(ex, 500, "{\"error\":\"DISCORD-INTERNAL-DETAIL\"}"); return; }
            if (token == null) { problems.add("code " + code); reply(ex, 400, "{\"error\":\"invalid_grant\"}"); return; }
            reply(ex, 200, "{\"access_token\":\"" + token + "\",\"token_type\":\"Bearer\",\"expires_in\":604800,\"scope\":\"identify\"}");
        }

        void me(HttpExchange ex) throws IOException {
            requests.add("me");
            String auth = ex.getRequestHeaders().getFirst("Authorization");
            if ("Bearer tok-mod".equals(auth)) reply(ex, 200, "{\"id\":\"111\",\"username\":\"mod\",\"global_name\":\"Mod One\"}");
            else if ("Bearer tok-user".equals(auth)) reply(ex, 200, "{\"id\":\"222\",\"username\":\"someone\",\"global_name\":null}");
            else { problems.add("bearer " + auth); reply(ex, 401, "{\"message\":\"401: Unauthorized\"}"); }
        }

        static void reply(HttpExchange ex, int status, String json) throws IOException {
            byte[] b = json.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "application/json");
            ex.sendResponseHeaders(status, b.length);
            try (OutputStream o = ex.getResponseBody()) { o.write(b); }
        }
    }

    static String base;

    static Res send(String method, String path, String cookie, Map<String, String> headers, byte[] body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(15));
        if (cookie != null) b.header("Cookie", cookie);
        if (headers != null) headers.forEach(b::header);
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
        HttpResponse<byte[]> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
        Res res = new Res(r.statusCode(), r.headers(), r.body());
        checkHeaders(res, method + " " + path);
        return res;
    }

    static int responses;

    /** every response carries the security headers; API and image responses aren't cached */
    static void checkHeaders(Res r, String what) {
        responses++;
        assert Dashboard.CSP.equals(r.header("Content-Security-Policy")) : "CSP on " + what;
        assert r.header("Content-Security-Policy").equals("default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; "
                + "connect-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'") : "CSP text";
        assert "nosniff".equals(r.header("X-Content-Type-Options")) : "nosniff on " + what;
        assert "no-referrer".equals(r.header("Referrer-Policy")) : "Referrer-Policy on " + what;
        assert "DENY".equals(r.header("X-Frame-Options")) : "X-Frame-Options on " + what;
        String path = what.substring(what.indexOf(' ') + 1);
        if (path.startsWith("/api/") || path.startsWith("/img/"))
            assert "no-store".equals(r.header("Cache-Control")) : "Cache-Control on " + what;
    }

    static Res get(String path, String cookie) throws Exception { return send("GET", path, cookie, null, null); }

    static Res post(String path, String cookie, String csrf, String json) throws Exception {
        Map<String, String> h = new HashMap<>();
        h.put("Content-Type", "application/json");
        if (csrf != null) h.put("X-CSRF-Token", csrf);
        return send("POST", path, cookie, h, json.getBytes(StandardCharsets.UTF_8));
    }

    static Map<String, String> params(String query) {
        Map<String, String> m = new HashMap<>();
        for (String part : query.split("&")) {
            int eq = part.indexOf('=');
            m.put(part.substring(0, eq), URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8));
        }
        return m;
    }

    /** the value part of a Set-Cookie line */
    static String value(String setCookie) {
        int eq = setCookie.indexOf('='), semi = setCookie.indexOf(';');
        return setCookie.substring(eq + 1, semi < 0 ? setCookie.length() : semi);
    }

    static List<String> attrs(String setCookie) {
        List<String> out = new ArrayList<>();
        for (String a : setCookie.split(";")) out.add(a.trim());
        return out.subList(1, out.size());
    }

    /** GET /auth/login; returns the state, which is also in the nox_oauth cookie */
    static String login(String discord) throws Exception {
        Res r = get("/auth/login", null);
        assert r.status() == 302 : "login redirects, got " + r.status();
        String loc = r.header("Location");
        assert loc.startsWith(discord + "/oauth2/authorize?") : loc;
        Map<String, String> p = params(loc.substring(loc.indexOf('?') + 1));
        assert "code".equals(p.get("response_type"));
        assert CLIENT_ID.equals(p.get("client_id"));
        assert "identify".equals(p.get("scope"));
        assert (SITE + "/auth/callback").equals(p.get("redirect_uri")) : p.get("redirect_uri");
        String c = r.cookie("nox_oauth");
        assert c != null : "nox_oauth cookie";
        List<String> a = attrs(c);
        assert a.contains("HttpOnly") && a.contains("Secure") && a.contains("SameSite=Lax") && a.contains("Path=/auth") : c;
        String state = value(c);
        assert state.equals(p.get("state")) : "state in cookie and URL";
        assert state.matches("[A-Za-z0-9_-]{75}") : "16 random bytes, expiry and HMAC-SHA256, URL-safe base64: " + state;
        return state;
    }

    static Res callback(String state, String cookieState, String code) throws Exception {
        String q = "/auth/callback?code=" + code + (state == null ? "" : "&state=" + state);
        return get(q, cookieState == null ? null : "nox_oauth=" + cookieState);
    }

    /** copies of a state that must all be refused: a flipped bit, a later expiry under the old signature, another spelling */
    static List<String> tampered(String state) {
        List<String> out = new ArrayList<>();
        byte[] b = java.util.Base64.getUrlDecoder().decode(state);
        java.util.Base64.Encoder enc = java.util.Base64.getUrlEncoder().withoutPadding();
        for (int i : new int[] {0, 15, 20, 30, b.length - 1}) {
            byte[] c = b.clone();
            c[i] ^= 1;
            out.add(enc.encodeToString(c));
        }
        byte[] later = b.clone();
        java.nio.ByteBuffer.wrap(later, 16, 8).putLong(Long.MAX_VALUE);
        out.add(enc.encodeToString(later));
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
        char last = state.charAt(state.length() - 1);
        String respelled = state.substring(0, state.length() - 1) + alphabet.charAt(alphabet.indexOf(last) ^ 1);
        assert Arrays.equals(java.util.Base64.getUrlDecoder().decode(respelled), b) : "same bytes, other spelling";
        out.add(respelled);
        return out;
    }

    static int freePort() throws IOException {
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) { return s.getLocalPort(); }
    }

    public static void run() throws Exception {
        Path dir = Files.createTempDirectory("dashboard-checks");
        MockDiscord discord = new MockDiscord();
        FakeApi api = new FakeApi();
        Dashboard d = null;
        Dashboard off = null;
        try {
            // ---- configuration
            Properties none = new Properties();
            assert Dashboard.start(none, dir, api) == null : "no dashboard-port means off";
            Properties zero = new Properties();
            zero.setProperty("dashboard-port", "0");
            assert Dashboard.start(zero, dir, api) == null : "dashboard-port=0 means off";
            System.out.println("PASS dashboard is off without dashboard-port");

            Files.writeString(dir.resolve("secret.txt"), "  " + SECRET + "\n");
            Path creds = Files.createDirectory(dir.resolve("creds"));
            Files.writeString(creds.resolve("discord-client-secret"), "from-credentials\n");
            Properties sp = new Properties();
            sp.setProperty("discord-client-secret-file", "secret.txt");
            assert SECRET.equals(Dashboard.readSecret(sp, dir, null)) : "secret file, relative to the relay folder, trimmed";
            assert "from-credentials".equals(Dashboard.readSecret(sp, dir, creds.toString())) : "$CREDENTIALS_DIRECTORY wins";
            assert SECRET.equals(Dashboard.readSecret(sp, dir, dir.resolve("nope").toString())) : "falls back without the credential";
            assert "".equals(Dashboard.readSecret(new Properties(), dir, null)) : "no secret";
            System.out.println("PASS client secret from $CREDENTIALS_DIRECTORY or discord-client-secret-file");

            Properties c = new Properties();
            c.setProperty("dashboard-port", String.valueOf(freePort()));
            c.setProperty("dashboard-url", SITE + "/");
            c.setProperty("discord-client-id", CLIENT_ID);
            c.setProperty("discord-client-secret-file", "secret.txt");
            c.setProperty("moderators", " 111 , 333 ");
            c.setProperty("discord-api", discord.base());
            d = Dashboard.start(c, dir, api);
            assert d != null && d.configured() : "dashboard starts configured";
            base = "http://127.0.0.1:" + d.port();

            // ---- signing in
            Res r = get("/", null);
            assert r.status() == 200 && r.header("Content-Type").startsWith("text/html") : "login page " + r.status();
            assert r.text().contains("/auth/login") : "login page links to /auth/login";
            System.out.println("PASS / without a session shows the login page");

            String state = login(discord.base());
            System.out.println("PASS /auth/login redirects to Discord with state, client_id, scope and redirect_uri; nox_oauth cookie");

            assert callback(null, state, "good-code").status() == 400 : "missing state";
            assert callback("wrong", state, "good-code").status() == 400 : "wrong state";
            assert callback(state, null, "good-code").status() == 400 : "state without the cookie";
            assert callback(state, state, "good-code").status() == 400 : "a state is single use, even after a refused try";
            String s2 = login(discord.base());
            String s3 = login(discord.base());
            assert callback(s2, s3, "good-code").status() == 400 : "state must equal the cookie";
            assert callback(s3, s3, "").status() == 400 : "no code";
            assert discord.requests.isEmpty() : "Discord isn't asked for a refused callback";
            String s4 = login(discord.base());
            long real = System.currentTimeMillis();
            d.clock = () -> real + Dashboard.STATE_TTL_MS + 60_000;
            assert callback(s4, s4, "good-code").status() == 400 : "a state expires after 10 minutes";
            d.clock = System::currentTimeMillis;
            System.out.println("PASS callback with a missing, wrong, mismatched, expired or reused state answers 400");

            String good = login(discord.base());
            for (String t : tampered(good)) assert callback(t, t, "good-code").status() == 400 : "tampered state " + t;
            assert callback("abc", "abc", "good-code").status() == 400 : "not a state";
            assert discord.requests.isEmpty() : "Discord isn't asked for a tampered state";
            System.out.println("PASS a tampered, forged-expiry, re-spelled or made-up state answers 400");
            r = callback(good, good, "good-code");
            assert r.status() == 302 && "/".equals(r.header("Location")) : "good callback " + r.status() + " " + r.text();
            String sc = r.cookie("nox_session");
            assert sc != null : "nox_session cookie";
            List<String> a = attrs(sc);
            assert a.contains("HttpOnly") && a.contains("Secure") && a.contains("SameSite=Lax") && a.contains("Path=/")
                    && a.contains("Max-Age=43200") : sc;
            String token = value(sc);
            assert token.matches("[A-Za-z0-9_-]{43}") : "session token is 32 random bytes";
            String oauthClear = r.cookie("nox_oauth");
            assert oauthClear != null && attrs(oauthClear).contains("Max-Age=0") : "nox_oauth is cleared";
            assert callback(good, good, "good-code").status() == 400 : "the good state can't be used again";
            assert discord.problems.isEmpty() : "mock Discord saw " + discord.problems;
            assert discord.requests.equals(List.of("token", "me")) : discord.requests;
            String session = "nox_session=" + token;
            System.out.println("PASS moderator callback trades the code, reads @me and sets nox_session (HttpOnly, Secure, SameSite=Lax)");

            r = get("/", "other=1; " + session);
            assert r.status() == 200 && r.header("Content-Type").startsWith("text/html") : "dashboard page";
            assert !r.text().contains("Moderators sign in with Discord") : "signed in, not the login page";
            System.out.println("PASS / with a session shows the dashboard");

            r = get("/api/me", session);
            assert r.status() == 200 : "me " + r.status();
            JsonObject me = r.json();
            assert me.get("id").getAsString().equals("111") && me.get("name").getAsString().equals("Mod One") : me;
            String csrf = me.get("csrf").getAsString();
            assert csrf.length() >= 40 && !csrf.equals(token) : "own CSRF token";
            System.out.println("PASS /api/me returns id, name and csrf");

            int sessions = d.sessionCount();
            r = callback(login(discord.base()), null, "other-code");
            assert r.status() == 400 : "cookie is still needed";
            String other = login(discord.base());
            r = callback(other, other, "other-code");
            assert r.status() == 403 : "non-moderator gets 403, got " + r.status();
            assert r.cookie("nox_session") == null : "no session for a non-moderator";
            assert r.header("Content-Type").startsWith("text/html") : "denied page";
            assert d.sessionCount() == sessions : "no session kept";
            System.out.println("PASS a Discord user who isn't a moderator gets the denied page (403) and no session");

            String fail = login(discord.base());
            r = callback(fail, fail, "fail-code");
            assert r.status() >= 400 && r.cookie("nox_session") == null : "Discord failure";
            assert !r.text().contains("DISCORD-INTERNAL-DETAIL") && !r.text().contains(SECRET) : "no details from Discord";
            assert discord.problems.isEmpty() : "mock Discord saw " + discord.problems;
            System.out.println("PASS a Discord failure shows an error page without Discord's details");

            // ---- the API
            for (String p : List.of("/api/me", "/api/stats", "/api/queue", "/api/posts", "/api/log", "/img/p1/0")) {
                r = get(p, null);
                assert r.status() == 401 && r.json().get("error").getAsString().equals("login") : p + " without a session";
                r = get(p, "nox_session=forged");
                assert r.status() == 401 : p + " with a forged session";
            }
            r = post("/api/decide", null, csrf, "{\"key\":\"post:abc\",\"decision\":\"approve\"}");
            assert r.status() == 401 : "POST without a session";
            System.out.println("PASS API and images without a session answer 401 {\"error\":\"login\"}");

            int before = api.calls.size();
            r = post("/api/decide", session, null, "{\"key\":\"post:abc\",\"decision\":\"approve\"}");
            assert r.status() == 403 && r.json().get("error").getAsString().equals("csrf") : "no CSRF";
            r = post("/api/decide", session, csrf + "x", "{\"key\":\"post:abc\",\"decision\":\"approve\"}");
            assert r.status() == 403 && r.json().get("error").getAsString().equals("csrf") : "wrong CSRF";
            r = send("POST", "/api/decide", session, Map.of("X-CSRF-Token", csrf, "Content-Type", "text/plain"),
                    "{\"key\":\"post:abc\",\"decision\":\"approve\"}".getBytes(StandardCharsets.UTF_8));
            assert r.status() == 403 : "POST must be JSON";
            assert api.calls.size() == before : "refused POSTs never reach the API";
            System.out.println("PASS POST without, with a wrong CSRF token or not JSON answers 403 {\"error\":\"csrf\"}");

            r = post("/api/decide", session, csrf, "{\"key\":\"post:abc\",\"decision\":\"approve\"}");
            assert r.status() == 200 && r.json().get("affected").getAsInt() == 2 : "decide " + r.status();
            assert "decide post:abc approve 111 Mod One".equals(api.last()) : api.last();
            r = send("POST", "/api/decide", session, Map.of("X-CSRF-Token", csrf, "Content-Type", "application/json; charset=utf-8"),
                    "{\"key\":\"comment:abc:c-1\",\"decision\":\"dismiss\"}".getBytes(StandardCharsets.UTF_8));
            assert r.status() == 200 && "decide comment:abc:c-1 dismiss 111 Mod One".equals(api.last()) : api.last();
            assert post("/api/post/hide", session, csrf, "{\"id\":\"abc\",\"hidden\":true}").status() == 200;
            assert "hidePost abc true 111".equals(api.last()) : api.last();
            assert post("/api/post/delete", session, csrf, "{\"id\":\"abc\"}").status() == 200;
            assert "deletePost abc 111".equals(api.last()) : api.last();
            assert post("/api/comment/hide", session, csrf, "{\"postId\":\"abc\",\"commentId\":\"c-1\",\"hidden\":false}").status() == 200;
            assert "hideComment abc c-1 false 111".equals(api.last()) : api.last();
            assert post("/api/player/ban", session, csrf, "{\"uuid\":\"0f3c-aa\",\"banned\":true}").status() == 200;
            assert "ban 0f3c-aa true 111".equals(api.last()) : api.last();
            System.out.println("PASS POST with the CSRF token reaches the API as the signed-in moderator");

            before = api.calls.size();
            for (String bad : List.of("{\"key\":\"post:abc\",\"decision\":\"maybe\"}", "{\"key\":\"post:../x\",\"decision\":\"approve\"}",
                    "{\"key\":\"thing:abc\",\"decision\":\"approve\"}", "{\"decision\":\"approve\"}", "not json", "[1,2]")) {
                r = post("/api/decide", session, csrf, bad);
                assert r.status() == 400 && r.json().has("error") : bad + " -> " + r.status();
            }
            assert post("/api/post/hide", session, csrf, "{\"id\":\"abc\",\"hidden\":\"yes\"}").status() == 400 : "hidden is a boolean";
            assert post("/api/post/hide", session, csrf, "{\"id\":\"a/b\",\"hidden\":true}").status() == 400 : "ids are [A-Za-z0-9-]";
            assert post("/api/player/ban", session, csrf, "{\"uuid\":\"\",\"banned\":true}").status() == 400 : "empty id";
            assert api.calls.size() == before : "bad input never reaches the API";
            System.out.println("PASS bad POST bodies answer 400");

            r = post("/api/decide", session, csrf, "{\"key\":\"post:decided\",\"decision\":\"approve\"}");
            assert r.status() == 409 && r.json().get("error").getAsString().equals("already decided") : "409 " + r.status();
            r = post("/api/decide", session, csrf, "{\"key\":\"post:missing\",\"decision\":\"approve\"}");
            assert r.status() == 404 && r.json().get("error").getAsString().equals("no such item") : "404 " + r.status();
            r = get("/api/post?id=missing", session);
            assert r.status() == 404 && r.json().get("error").getAsString().equals("no such post") : "404 post";
            r = get("/api/post?id=boom", session);
            assert r.status() == 500 && r.json().get("error").getAsString().equals("server") : "unexpected -> 500";
            System.out.println("PASS ApiException maps to its status with {\"error\": message}; anything else is 500 server");

            StringBuilder big = new StringBuilder("{\"key\":\"post:abc\",\"decision\":\"approve\",\"pad\":\"");
            while (big.length() < 20_000) big.append("xxxxxxxxxx");
            big.append("\"}");
            before = api.calls.size();
            r = post("/api/decide", session, csrf, big.toString());
            assert r.status() == 413 : "oversized body " + r.status();
            assert api.calls.size() == before : "oversized body never reaches the API";
            System.out.println("PASS request bodies over 16 KB are refused");

            r = get("/api/stats", session);
            assert r.status() == 200 && r.json().get("open").getAsInt() == 3 && r.header("Content-Type").startsWith("application/json");
            assert get("/api/queue", session).status() == 200 && "queue".equals(api.last());
            r = get("/api/posts", session);
            assert r.status() == 200 && r.json().has("next") && r.json().get("next").isJsonNull() : "JSON nulls are kept";
            assert ("posts " + Long.MAX_VALUE + " 50 [] all").equals(api.last()) : api.last();
            assert get("/api/posts?before=1700&limit=999&q=Steve%20Cap&filter=hidden", session).status() == 200;
            assert "posts 1700 100 [Steve Cap] hidden".equals(api.last()) : api.last();
            assert get("/api/posts?limit=0&filter=stories", session).status() == 200;
            assert ("posts " + Long.MAX_VALUE + " 1 [] stories").equals(api.last()) : api.last();
            assert get("/api/post?id=abc-1", session).status() == 200 && "post abc-1".equals(api.last());
            assert get("/api/players", session).status() == 200 && "players [] rep 200".equals(api.last()) : api.last();
            assert get("/api/players?sort=name&limit=100000&q=al", session).status() == 200;
            assert "players [al] name 500".equals(api.last()) : api.last();
            assert get("/api/log", session).status() == 200 && "log 200".equals(api.last()) : api.last();
            assert get("/api/log?limit=5000", session).status() == 200 && "log 1000".equals(api.last()) : api.last();
            assert get("/api/log?limit=-4", session).status() == 200 && "log 1".equals(api.last()) : api.last();
            before = api.calls.size();
            for (String bad : List.of("/api/posts?filter=all2", "/api/posts?limit=ten", "/api/posts?before=x",
                    "/api/players?sort=age", "/api/post", "/api/post?id=a.b", "/api/post?id=%2e%2e%2fx", "/api/log?limit=1e3")) {
                r = get(bad, session);
                assert r.status() == 400 && r.json().has("error") : bad + " -> " + r.status();
            }
            assert api.calls.size() == before : "bad queries never reach the API";
            assert get("/api/nothing", session).status() == 404 : "unknown API path";
            assert get("/api/decide", session).status() == 405 : "GET on a POST endpoint";
            assert post("/api/stats", session, csrf, "{}").status() == 405 : "POST on a GET endpoint";
            System.out.println("PASS GET endpoints map to the API with validated, clamped query parameters");

            r = get("/img/p1/0", session);
            assert r.status() == 200 && "image/jpeg".equals(r.header("Content-Type")) && Arrays.equals(r.body(), JPEG) : "image";
            assert "no-store".equals(r.header("Cache-Control"));
            assert get("/img/p1/1", session).status() == 404 : "no such picture";
            assert get("/img/p1/x", session).status() == 404 : "bad index";
            assert get("/img/p.1/0", session).status() == 404 : "bad post id";
            assert get("/img/p1/0/extra", session).status() == 404 : "extra path";
            System.out.println("PASS /img/<postId>/<k> answers image/jpeg bytes or 404");

            // ---- static files
            boolean haveJs = Dashboard.class.getResource("/dashboard/assets/app.js") != null;
            r = get("/assets/app.js", null);
            if (haveJs) assert r.status() == 200 && r.header("Content-Type").startsWith("text/javascript") : "app.js";
            else assert r.status() == 404 : "app.js isn't in this build";
            boolean haveCss = Dashboard.class.getResource("/dashboard/assets/app.css") != null;
            r = get("/assets/app.css", null);
            if (haveCss) assert r.status() == 200 && r.header("Content-Type").startsWith("text/css") : "app.css";
            for (String bad : List.of("/assets/../index.html", "/assets/..%2Findex.html", "/assets/%2e%2e%2flogin.html",
                    "/assets/a/b.js", "/assets/.hidden.js", "/assets/..", "/assets/app.exe", "/assets/", "/assets/ap%20p.js",
                    "/assets/../../dev/phonemod/relay/Dashboard.class", "/assets/app.js%00.png")) {
                r = get(bad, null);
                assert r.status() == 404 : bad + " -> " + r.status();
            }
            assert get("/nothing", null).status() == 404 : "unknown page";
            System.out.println("PASS /assets serves only [A-Za-z0-9._-]+ names with known types; traversal and bad names are 404");

            // ---- sessions end
            Map<String, String> h = new HashMap<>();
            r = send("POST", "/auth/logout", session, h, new byte[0]);
            assert r.status() == 403 : "logout needs the CSRF header";
            h.put("X-CSRF-Token", "nope");
            assert send("POST", "/auth/logout", session, h, new byte[0]).status() == 403 : "wrong CSRF on logout";
            assert get("/auth/logout", session).status() == 405 : "logout is POST";
            h.put("X-CSRF-Token", csrf);
            r = send("POST", "/auth/logout", session, h, new byte[0]);
            assert r.status() == 200 && r.json().get("ok").getAsBoolean() : "logout " + r.status();
            assert r.cookie("nox_session") != null && attrs(r.cookie("nox_session")).contains("Max-Age=0") : "cookie cleared";
            assert get("/api/me", session).status() == 401 : "the session is over";
            assert post("/api/decide", session, csrf, "{\"key\":\"post:abc\",\"decision\":\"approve\"}").status() == 401;
            assert get("/", session).text().contains("/auth/login") : "back to the login page";
            System.out.println("PASS logout needs the CSRF token and ends the session");

            for (int i = 0; i < 1500; i++) {
                Res flood = send("GET", "/auth/login", null, null, null);
                assert flood.status() == 302 : "anonymous sign-in start " + i + " -> " + flood.status();
            }
            String again = login(discord.base());
            r = callback(again, again, "good-code");
            assert r.status() == 302 && r.cookie("nox_session") != null : "sign-in after a flood of /auth/login";
            System.out.println("PASS a flood of 1500 anonymous /auth/login requests doesn't block a later sign-in");
            String token2 = value(r.cookie("nox_session"));
            assert !token2.equals(token) : "a new session token";
            assert get("/api/me", "nox_session=" + token2).status() == 200;
            long now = System.currentTimeMillis();
            d.clock = () -> now + Dashboard.SESSION_TTL_MS + 1000;
            assert get("/api/me", "nox_session=" + token2).status() == 401 : "sessions end after 12 hours";
            assert d.sessionCount() == 0 && d.stateCount() == 0 : "expired sessions and states are purged";
            d.clock = System::currentTimeMillis;
            System.out.println("PASS sessions expire after 12 hours and are purged");

            // ---- not configured
            Properties nc = new Properties();
            nc.setProperty("dashboard-port", String.valueOf(freePort()));
            nc.setProperty("dashboard-url", SITE);
            nc.setProperty("moderators", "111");
            nc.setProperty("discord-api", discord.base());
            off = Dashboard.start(nc, dir, api);
            assert off != null && !off.configured() : "starts without a client id";
            String saved = base;
            base = "http://127.0.0.1:" + off.port();
            for (String p : List.of("/", "/auth/login", "/auth/callback?code=x&state=y")) {
                r = get(p, null);
                assert r.status() == 503 && r.text().contains("Discord sign-in isn't set up yet") : p + " -> " + r.status();
            }
            r = get("/api/me", null);
            assert r.status() == 503 && r.json().has("error") : "API answers 503";
            assert get("/img/p1/0", null).status() == 503;
            base = saved;
            System.out.println("PASS without a client id, secret or moderators every page says sign-in isn't set up (503)");

            assert discord.problems.isEmpty() : "mock Discord saw " + discord.problems;
            System.out.println("PASS every one of " + responses + " responses carried the security headers");
        } finally {
            if (d != null) d.stop();
            if (off != null) off.stop();
            discord.server.stop(0);
            try (var walk = Files.walk(dir)) {
                walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> { try { Files.delete(p); } catch (IOException ignored) {} });
            }
        }
        System.out.println("PASS dashboard checks");
    }
}
