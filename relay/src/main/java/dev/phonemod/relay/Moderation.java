package dev.phonemod.relay;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.function.Consumer;

/**
 * Instacraft moderation (relay/MODERATION.md). Players report posts, stories and comments from the phone (g_report);
 * reports from players whose earlier reports were right (reputation) can hide an item until a moderator decides on
 * the dashboard. Reports, reputation and the moderation log are kept in relay-data/moderation.json; whether a post or
 * comment is hidden is kept on it, in gram.json.
 * Everything here holds the Gram lock, so phones (Gram.handle) and the dashboard's HTTP threads share one lock order
 * and see one consistent state. Nothing here talks to the network while holding it.
 */
public final class Moderation implements ModerationApi {
    static final List<String> REASONS = List.of("spam", "nudity", "hate", "harassment", "violence", "self_harm", "scam", "other");
    static final int NOTE_MAX = 200, PER_HOUR = 10, LOG_MAX = 1000;
    static final long HOUR_MS = 3600_000L, KEEP_DECIDED_MS = 180L * 24 * HOUR_MS;
    static final Moderator AUTO = new Moderator("auto", "Reputation threshold");

    /** what was reported, as it was then: the dashboard shows it even after the item is gone */
    static final class Snapshot {
        String author, authorName, text;
        boolean story, video;
        int pics;
    }

    static final class Report {
        String id, key, postId, commentId;
        /** the reporter: uuid and name */
        String by, name;
        String reason, note;
        long ts;
        /** the reporter's reputation when they reported */
        int weight;
        /** open, approved, rejected or dismissed; when and by which moderator (Discord id) */
        String status = "open";
        long decidedTs;
        String decidedBy;
        Snapshot snap;

        boolean open() { return "open".equals(status); }
    }

    /** a player's record as a reporter */
    static final class Rep {
        int rep, approved, rejected;
    }

    static final class Mod {
        String id, name;
    }

    static final class LogEntry {
        long ts;
        Mod moderator;
        String action, key, detail;
    }

    static final class Data {
        List<Report> reports = new ArrayList<>();
        /** uuid -> record as a reporter */
        Map<String, Rep> players = new HashMap<>();
        /** oldest first */
        List<LogEntry> log = new ArrayList<>();
        /** item key -> when its reports reached the threshold; gone once it's decided */
        Map<String, Long> escalated = new HashMap<>();
    }

    private static final Gson GSON = new GsonBuilder().create();
    private final RelayServer relay;
    private final Gram gram;
    private final Path file;
    Data data = new Data();
    private boolean dirty;

    Moderation(RelayServer relay, Path dataDir) {
        this.relay = relay;
        this.gram = relay.gram;
        this.file = dataDir.resolve("moderation.json");
        try {
            if (Files.exists(file)) {
                Data d = GSON.fromJson(Files.readString(file), Data.class);
                if (d != null) data = d;
            }
        } catch (Exception e) {
            // never start over silently: keep the bad file, and take the backup's copy instead
            System.err.println("[relay] moderation.json unreadable: " + e);
            try { Files.copy(file, file.resolveSibling("moderation.json.broken-" + System.currentTimeMillis())); } catch (Exception ignored) {}
            try {
                Data d = GSON.fromJson(Files.readString(relay.backup.file("relay-data/moderation.json")), Data.class);
                // written out at the next save, before the backup's good copy could be replaced by the broken file
                if (d != null) { data = d; dirty = true; System.out.println("[relay] moderation: loaded the backup copy instead"); }
            } catch (Exception ignored) {}
        }
        if (data.reports == null) data.reports = new ArrayList<>();
        if (data.players == null) data.players = new HashMap<>();
        if (data.log == null) data.log = new ArrayList<>();
        if (data.escalated == null) data.escalated = new HashMap<>();
        data.reports.removeIf(r -> r == null || r.key == null || r.by == null || r.postId == null || parseKey(r.key) == null);
        for (Report r : data.reports) {
            if (r.status == null) r.status = "open";
            if (r.snap == null) r.snap = new Snapshot();
        }
        data.players.values().removeIf(Objects::isNull);
        data.log.removeIf(e -> e == null || e.moderator == null);
        trim(System.currentTimeMillis());
    }

    /** writes moderation.json if something changed: a temp file moved over the old one, like gram.json */
    void save() {
        synchronized (gram) {
            if (!dirty) return;
            dirty = false;
            trim(System.currentTimeMillis());
            try {
                Files.createDirectories(file.toAbsolutePath().getParent());
                Path tmp = file.resolveSibling("moderation.json.tmp");
                Files.writeString(tmp, GSON.toJson(data));
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (Exception e) { System.err.println("[relay] moderation save failed: " + e); dirty = true; }
        }
    }

    /** the log keeps its newest entries; decided reports go after 180 days */
    private void trim(long now) {
        data.reports.removeIf(r -> !r.open() && now - Math.max(r.ts, r.decidedTs) > KEEP_DECIDED_MS);
        if (data.log.size() > LOG_MAX) data.log.subList(0, data.log.size() - LOG_MAX).clear();
        Set<String> open = new HashSet<>();
        for (Report r : data.reports) if (r.open()) open.add(r.key);
        data.escalated.keySet().retainAll(open);
    }

    // ---------- items and reputation ----------

    /** {postId, commentId or null} for "post:<id>" or "comment:<postId>:<commentId>", or null */
    static String[] parseKey(String key) {
        if (key == null) return null;
        String[] k = key.split(":", -1);
        if (k.length == 2 && k[0].equals("post") && !k[1].isBlank()) return new String[]{k[1], null};
        if (k.length == 3 && k[0].equals("comment") && !k[1].isBlank() && !k[2].isBlank()) return new String[]{k[1], k[2]};
        return null;
    }

    static String key(String postId, String commentId) {
        return commentId == null ? "post:" + postId : "comment:" + postId + ":" + commentId;
    }

    private Gram.Post find(String id) { return id == null ? null : gram.data.posts.get(id); }

    private static Gram.Comment comment(Gram.Post p, String id) {
        if (p == null || id == null) return null;
        for (Gram.Comment cm : p.comments) if (id.equals(cm.id)) return cm;
        return null;
    }

    int rep(String uuid) {
        synchronized (gram) {
            Rep r = uuid == null ? null : data.players.get(uuid);
            return r == null ? 0 : r.rep;
        }
    }

    private List<Report> open(String key) {
        List<Report> l = new ArrayList<>();
        for (Report r : data.reports) if (r.open() && r.key.equals(key)) l.add(r);
        return l;
    }

    /** the current reputation of an item's open reporters, added up */
    private int weight(List<Report> open) {
        int w = 0;
        for (Report r : open) w += rep(r.by);
        return w;
    }

    /** a post with open reports, on it or on one of its comments: kept as evidence until they're decided */
    boolean holds(String postId) {
        synchronized (gram) {
            for (Report r : data.reports) if (r.open() && r.postId.equals(postId)) return true;
            return false;
        }
    }

    private void hide(Gram.Post p, Gram.Comment cm, String how, String by, long now) {
        if (cm != null) {
            cm.hidden = how;
            cm.hiddenTs = how == null ? 0 : now;
            cm.hiddenBy = how == null ? null : by;
        } else {
            p.hidden = how;
            p.hiddenTs = how == null ? 0 : now;
            p.hiddenBy = how == null ? null : by;
        }
        gram.dirty = true;
    }

    private void logEntry(Moderator by, String action, String key, String detail) {
        LogEntry e = new LogEntry();
        e.ts = System.currentTimeMillis();
        e.moderator = new Mod();
        e.moderator.id = by == null ? "?" : by.id();
        e.moderator.name = by == null ? "?" : by.name();
        e.action = action;
        e.key = key;
        e.detail = detail == null ? "" : detail;
        data.log.add(e);
        if (data.log.size() > LOG_MAX) data.log.subList(0, data.log.size() - LOG_MAX).clear();
        dirty = true;
    }

    private static String snippet(String s) {
        if (s == null) return "";
        s = s.replace('\n', ' ').trim();
        return s.length() > 80 ? s.substring(0, 77) + "..." : s;
    }

    // ---------- from phones ----------

    /** g_report: a player reports a post or story (no cid) or a comment */
    void report(Conn c, Frames.Frame f) {
        synchronized (gram) {
            String me = c.uuid, id = f.str("id"), cid = f.str("cid");
            if (cid != null && cid.isBlank()) cid = null;
            if (me == null || id == null || id.isBlank() || id.contains(":") || cid != null && cid.contains(":")) return;
            String key = key(id, cid), what = cid == null ? "post" : "comment";
            // one report per player per item, ever
            for (Report r : data.reports) if (r.by.equals(me) && r.key.equals(key)) { answer(c, id, cid, "already"); return; }
            Gram.Post p = find(id);
            Gram.Comment cm = comment(p, cid);
            if (!Gram.shown(p) || cid != null && !Gram.shown(cm)) { c.error("That " + what + " isn't available anymore."); return; }
            if (me.equals(cid == null ? p.by : cm.by)) { c.error("You can't report your own " + what + "."); return; }
            long now = System.currentTimeMillis();
            int recent = 0;
            for (Report r : data.reports) if (r.by.equals(me) && now - r.ts < HOUR_MS) recent++;
            if (recent >= PER_HOUR) { c.error("You've sent a lot of reports. Try again later."); return; }
            String reason = f.str("reason");
            reason = reason == null ? "other" : reason.trim().toLowerCase(Locale.ROOT);
            if (!REASONS.contains(reason)) reason = "other";
            String note = f.str("note");
            note = note == null ? "" : note.trim();
            if (note.length() > NOTE_MAX) note = note.substring(0, Character.isHighSurrogate(note.charAt(NOTE_MAX - 1)) ? NOTE_MAX - 1 : NOTE_MAX);
            Report r = new Report();
            r.id = UUID.randomUUID().toString();
            r.key = key;
            r.postId = id;
            r.commentId = cid;
            r.by = me;
            r.name = c.name;
            r.reason = reason;
            r.note = note;
            r.ts = now;
            r.weight = rep(me);
            r.snap = new Snapshot();
            r.snap.author = cid == null ? p.by : cm.by;
            r.snap.authorName = cid == null ? p.name : cm.name;
            r.snap.text = cid == null ? p.cap : cm.text;
            r.snap.story = p.story;
            r.snap.video = p.video != null;
            r.snap.pics = p.pics;
            data.reports.add(r);
            dirty = true;
            answer(c, id, cid, "received");
            // enough trusted reporters: hidden until a moderator decides, and first in the queue
            List<Report> open = open(key);
            int w = weight(open);
            if (w >= HIDE_THRESHOLD) {
                hide(p, cm, "auto", AUTO.id(), now);
                data.escalated.putIfAbsent(key, now);
                logEntry(AUTO, "auto-hide", key, "weight " + w + " from " + open.size() + (open.size() == 1 ? " report" : " reports"));
            }
            save();
        }
    }

    private static void answer(Conn c, String id, String cid, String status) {
        JsonObject o = Conn.msg("g_report_ok");
        o.addProperty("id", id);
        if (cid != null) o.addProperty("cid", cid);
        o.addProperty("status", status);
        c.send(o, null);
    }

    // ---------- the dashboard (ModerationApi) ----------

    private static int limit(int limit, int def, int max) {
        if (limit == 0) return def;
        if (limit < 1 || limit > max) throw new ApiException(400, "limit must be 1-" + max);
        return limit;
    }

    private static String need(String s, String what) {
        if (s == null || s.isBlank()) throw new ApiException(400, "Missing " + what);
        return s.trim();
    }

    private JsonObject person(String uuid, String fallbackName) {
        JsonObject o = new JsonObject();
        o.addProperty("uuid", uuid);
        String n = uuid == null ? "?" : relay.store.name(uuid);
        o.addProperty("name", "?".equals(n) && fallbackName != null ? fallbackName : n);
        o.addProperty("rep", rep(uuid));
        return o;
    }

    private JsonObject reportJson(Report r) {
        JsonObject o = new JsonObject();
        o.addProperty("id", r.id);
        o.addProperty("key", r.key);
        o.add("by", person(r.by, r.name));
        o.addProperty("reason", r.reason);
        o.addProperty("note", r.note == null ? "" : r.note);
        o.addProperty("ts", r.ts);
        o.addProperty("weight", r.weight);
        o.addProperty("status", r.status);
        return o;
    }

    private JsonObject postJson(Gram.Post p) {
        JsonObject o = new JsonObject();
        o.addProperty("id", p.id);
        o.add("by", person(p.by, p.name));
        o.addProperty("cap", p.cap == null ? "" : p.cap);
        o.addProperty("ts", p.ts);
        o.addProperty("story", p.story);
        o.addProperty("video", p.video != null);
        o.addProperty("pics", p.pics);
        o.addProperty("likes", p.likes.size());
        o.addProperty("comments", p.comments.size());
        o.addProperty("hidden", p.hidden);
        o.addProperty("authorDeleted", p.authorDeleted);
        o.addProperty("openReports", open(key(p.id, null)).size());
        return o;
    }

    private JsonObject commentJson(Gram.Post p, Gram.Comment cm) {
        JsonObject o = new JsonObject();
        o.addProperty("id", cm.id);
        o.add("by", person(cm.by, cm.name));
        o.addProperty("text", cm.text);
        o.addProperty("ts", cm.ts);
        o.addProperty("replyTo", cm.replyTo);
        o.addProperty("likes", cm.likes.size());
        o.addProperty("hidden", cm.hidden);
        o.addProperty("openReports", open(key(p.id, cm.id)).size());
        return o;
    }

    private record Item(JsonObject json, Long escalatedTs, int weight, long firstTs) {}

    /** every item with open reports: escalated first (oldest escalation first), then heaviest, then oldest first report */
    private List<Item> items() {
        Map<String, List<Report>> byKey = new LinkedHashMap<>();
        for (Report r : data.reports) if (r.open()) byKey.computeIfAbsent(r.key, k -> new ArrayList<>()).add(r);
        List<Item> items = new ArrayList<>();
        for (var e : byKey.entrySet()) {
            String key = e.getKey();
            List<Report> rs = e.getValue();
            rs.sort(Comparator.comparingLong(r -> r.ts));
            String[] k = parseKey(key);
            boolean isComment = k[1] != null;
            Gram.Post p = find(k[0]);
            Gram.Comment cm = comment(p, k[1]);
            boolean exists = isComment ? cm != null : p != null;
            Snapshot s = rs.get(0).snap;
            String author = exists ? (isComment ? cm.by : p.by) : s.author;
            String authorName = exists ? (isComment ? cm.name : p.name) : s.authorName;
            String text = exists ? (isComment ? cm.text : p.cap) : s.text;
            boolean story = !isComment && (p != null ? p.story : s.story);
            int w = weight(rs);
            Long esc = data.escalated.get(key);
            JsonObject o = new JsonObject();
            o.addProperty("key", key);
            o.addProperty("kind", isComment ? "comment" : story ? "story" : "post");
            o.addProperty("postId", k[0]);
            o.addProperty("commentId", k[1]);
            o.add("author", person(author, authorName));
            o.addProperty("text", text == null ? "" : text);
            // a comment shows the post it is on: that post's pictures and video
            o.addProperty("video", p != null ? p.video != null : !isComment && s.video);
            o.addProperty("pics", p != null ? p.pics : isComment ? 0 : Math.max(1, s.pics));
            o.addProperty("exists", exists);
            o.addProperty("hidden", !exists ? null : isComment ? cm.hidden : p.hidden);
            o.addProperty("authorDeleted", !isComment && p != null && p.authorDeleted);
            o.addProperty("escalated", esc != null);
            o.addProperty("weight", w);
            o.addProperty("threshold", HIDE_THRESHOLD);
            o.addProperty("firstTs", rs.get(0).ts);
            o.addProperty("lastTs", rs.get(rs.size() - 1).ts);
            JsonArray arr = new JsonArray();
            for (Report r : rs) arr.add(reportJson(r));
            o.add("reports", arr);
            items.add(new Item(o, esc, w, rs.get(0).ts));
        }
        items.sort((a, b) -> {
            if ((a.escalatedTs() != null) != (b.escalatedTs() != null)) return a.escalatedTs() != null ? -1 : 1;
            if (a.escalatedTs() != null && !a.escalatedTs().equals(b.escalatedTs())) return Long.compare(a.escalatedTs(), b.escalatedTs());
            if (a.weight() != b.weight()) return Integer.compare(b.weight(), a.weight());
            return Long.compare(a.firstTs(), b.firstTs());
        });
        return items;
    }

    @Override
    public JsonObject stats() {
        int players = relay.store.allNames().size();
        synchronized (gram) {
            Set<String> open = new HashSet<>();
            for (Report r : data.reports) if (r.open()) open.add(r.key);
            int escalated = 0, hidden = 0;
            for (String k : data.escalated.keySet()) if (open.contains(k)) escalated++;
            for (Gram.Post p : gram.data.posts.values()) if (!Gram.shown(p)) hidden++;
            JsonObject o = new JsonObject();
            o.addProperty("open", open.size());
            o.addProperty("escalated", escalated);
            o.addProperty("hidden", hidden);
            o.addProperty("posts", gram.data.posts.size());
            o.addProperty("players", players);
            o.addProperty("maxRep", MAX_REP);
            o.addProperty("threshold", HIDE_THRESHOLD);
            return o;
        }
    }

    @Override
    public JsonObject queue() {
        synchronized (gram) {
            JsonArray arr = new JsonArray();
            for (Item i : items()) arr.add(i.json());
            JsonObject o = new JsonObject();
            o.add("items", arr);
            return o;
        }
    }

    @Override
    public JsonObject decide(String key, String decision, Moderator by) {
        String[] k = parseKey(key);
        if (k == null) throw new ApiException(400, "Bad item key");
        if (!"approve".equals(decision) && !"reject".equals(decision) && !"dismiss".equals(decision))
            throw new ApiException(400, "decision must be approve, reject or dismiss");
        synchronized (gram) {
            List<Report> open = open(key);
            if (open.isEmpty()) {
                boolean any = false;
                for (Report r : data.reports) if (r.key.equals(key)) { any = true; break; }
                throw any ? new ApiException(409, "That item was already decided") : new ApiException(404, "No reports on that item");
            }
            long now = System.currentTimeMillis();
            String status = switch (decision) { case "approve" -> "approved"; case "reject" -> "rejected"; default -> "dismissed"; };
            for (Report r : open) {
                r.status = status;
                r.decidedTs = now;
                r.decidedBy = by == null ? "?" : by.id();
                Rep rp = data.players.computeIfAbsent(r.by, x -> new Rep());
                if (decision.equals("approve")) { rp.rep = Math.min(MAX_REP, rp.rep + 1); rp.approved++; }
                else if (decision.equals("reject")) { rp.rep = 0; rp.rejected++; }
            }
            Gram.Post p = find(k[0]);
            Gram.Comment cm = comment(p, k[1]);
            if (k[1] == null ? p != null : cm != null) {
                String hidden = cm != null ? cm.hidden : p.hidden;
                if (decision.equals("approve")) hide(p, cm, "removed", by == null ? "?" : by.id(), now);
                else if ("auto".equals(hidden)) hide(p, cm, null, null, now);
            }
            data.escalated.remove(key);
            logEntry(by, decision, key, open.size() + (open.size() == 1 ? " report" : " reports"));
            // a post its author deleted was only kept for this
            if (p != null && p.authorDeleted && !holds(p.id)) gram.remove(p.id);
            gram.save();
            save();
            JsonObject o = new JsonObject();
            o.addProperty("ok", true);
            o.addProperty("affected", open.size());
            return o;
        }
    }

    @Override
    public JsonObject posts(long before, int limit, String query, String filter) {
        int n = limit(limit, 50, 100);
        String f = filter == null || filter.isBlank() ? "all" : filter.trim().toLowerCase(Locale.ROOT);
        if (!f.equals("all") && !f.equals("hidden") && !f.equals("stories")) throw new ApiException(400, "filter must be all, hidden or stories");
        long bound = before <= 0 ? Long.MAX_VALUE : before;
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        Map<String, String> names = q.isEmpty() ? Map.of() : relay.store.allNames();
        synchronized (gram) {
            List<Gram.Post> list = new ArrayList<>();
            for (Gram.Post p : gram.data.posts.values()) {
                if (p.ts >= bound || f.equals("hidden") && Gram.shown(p) || f.equals("stories") && !p.story) continue;
                if (!q.isEmpty() && !(contains(p.name, q) || contains(names.get(p.by), q) || contains(p.cap, q))) continue;
                list.add(p);
            }
            list.sort((a, b) -> Long.compare(b.ts, a.ts));
            JsonArray arr = new JsonArray();
            for (int i = 0; i < Math.min(n, list.size()); i++) arr.add(postJson(list.get(i)));
            JsonObject o = new JsonObject();
            o.add("posts", arr);
            if (list.size() > n) o.addProperty("next", list.get(n - 1).ts); else o.add("next", JsonNull.INSTANCE);
            return o;
        }
    }

    private static boolean contains(String s, String lowerQuery) { return s != null && s.toLowerCase(Locale.ROOT).contains(lowerQuery); }

    @Override
    public JsonObject post(String id) {
        String pid = need(id, "id");
        synchronized (gram) {
            Gram.Post p = find(pid);
            if (p == null) throw new ApiException(404, "No post with that id");
            JsonArray cs = new JsonArray();
            for (Gram.Comment cm : p.comments) cs.add(commentJson(p, cm));
            List<Report> rs = new ArrayList<>();
            for (Report r : data.reports) if (r.postId.equals(pid)) rs.add(r);
            rs.sort((a, b) -> Long.compare(b.ts, a.ts));
            JsonArray reports = new JsonArray();
            for (Report r : rs) reports.add(reportJson(r));
            JsonObject o = new JsonObject();
            o.add("post", postJson(p));
            o.add("comments", cs);
            o.add("reports", reports);
            return o;
        }
    }

    private static JsonObject ok() {
        JsonObject o = new JsonObject();
        o.addProperty("ok", true);
        return o;
    }

    @Override
    public JsonObject hidePost(String id, boolean hidden, Moderator by) {
        String pid = need(id, "id");
        synchronized (gram) {
            Gram.Post p = find(pid);
            if (p == null) throw new ApiException(404, "No post with that id");
            hide(p, null, hidden ? "removed" : null, by == null ? "?" : by.id(), System.currentTimeMillis());
            logEntry(by, hidden ? "hide" : "restore", key(pid, null), snippet(p.cap));
            gram.save();
            save();
            return ok();
        }
    }

    @Override
    public JsonObject deletePost(String id, Moderator by) {
        String pid = need(id, "id");
        synchronized (gram) {
            Gram.Post p = find(pid);
            if (p == null) throw new ApiException(404, "No post with that id");
            gram.remove(pid);
            logEntry(by, "delete", key(pid, null), snippet(p.cap));
            gram.save();
            save();
            return ok();
        }
    }

    @Override
    public JsonObject hideComment(String postId, String commentId, boolean hidden, Moderator by) {
        String pid = need(postId, "postId"), cid = need(commentId, "commentId");
        synchronized (gram) {
            Gram.Post p = find(pid);
            Gram.Comment cm = comment(p, cid);
            if (cm == null) throw new ApiException(404, "No comment with that id");
            hide(p, cm, hidden ? "removed" : null, by == null ? "?" : by.id(), System.currentTimeMillis());
            logEntry(by, hidden ? "hide" : "restore", key(pid, cid), snippet(cm.text));
            gram.save();
            save();
            return ok();
        }
    }

    @Override
    public JsonObject players(String query, String sort, int limit) {
        int n = limit(limit, 200, 500);
        String s = sort == null || sort.isBlank() ? "rep" : sort.trim().toLowerCase(Locale.ROOT);
        if (!s.equals("rep") && !s.equals("name")) throw new ApiException(400, "sort must be rep or name");
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        Map<String, String> names = relay.store.allNames();
        synchronized (gram) {
            Map<String, String> otherNames = new HashMap<>();
            Map<String, Integer> posts = new HashMap<>(), reportsOpen = new HashMap<>();
            for (Gram.Post p : gram.data.posts.values()) { posts.merge(p.by, 1, Integer::sum); otherNames.putIfAbsent(p.by, p.name); }
            for (Report r : data.reports) { if (r.open()) reportsOpen.merge(r.by, 1, Integer::sum); otherNames.putIfAbsent(r.by, r.name); }
            Set<String> all = new LinkedHashSet<>(names.keySet());
            all.addAll(data.players.keySet());
            all.addAll(posts.keySet());
            all.addAll(gram.data.banned);
            List<JsonObject> rows = new ArrayList<>();
            for (String u : all) {
                if (u == null) continue;
                String name = names.getOrDefault(u, otherNames.getOrDefault(u, "?"));
                if (name == null) name = "?";
                if (!q.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(q) && !u.toLowerCase(Locale.ROOT).startsWith(q)) continue;
                Rep r = data.players.getOrDefault(u, new Rep());
                JsonObject o = new JsonObject();
                o.addProperty("uuid", u);
                o.addProperty("name", name);
                o.addProperty("rep", r.rep);
                o.addProperty("approved", r.approved);
                o.addProperty("rejected", r.rejected);
                o.addProperty("reportsOpen", reportsOpen.getOrDefault(u, 0));
                o.addProperty("banned", gram.data.banned.contains(u));
                o.addProperty("posts", posts.getOrDefault(u, 0));
                rows.add(o);
            }
            Comparator<JsonObject> byName = Comparator.comparing(o -> o.get("name").getAsString().toLowerCase(Locale.ROOT));
            rows.sort(s.equals("rep") ? Comparator.<JsonObject>comparingInt(o -> -o.get("rep").getAsInt()).thenComparing(byName) : byName);
            JsonArray arr = new JsonArray();
            for (int i = 0; i < Math.min(n, rows.size()); i++) arr.add(rows.get(i));
            JsonObject o = new JsonObject();
            o.add("players", arr);
            return o;
        }
    }

    @Override
    public JsonObject ban(String uuid, boolean banned, Moderator by) {
        String u = need(uuid, "uuid").toLowerCase(Locale.ROOT);
        if (u.matches("[0-9a-f]{32}")) u = RelayServer.dashed(u);
        if (!u.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) throw new ApiException(400, "Bad uuid");
        Map<String, String> names = relay.store.allNames();
        synchronized (gram) {
            boolean known = names.containsKey(u) || data.players.containsKey(u) || gram.data.banned.contains(u);
            for (Gram.Post p : gram.data.posts.values()) if (p.by.equals(u)) { known = true; break; }
            if (!known) throw new ApiException(404, "No player with that uuid");
            if (banned) gram.data.banned.add(u); else gram.data.banned.remove(u);
            gram.dirty = true;
            logEntry(by, banned ? "ban" : "unban", "player:" + u, names.getOrDefault(u, ""));
            gram.save();
            save();
            return ok();
        }
    }

    @Override
    public JsonObject log(int limit) {
        int n = limit(limit, 200, 1000);
        synchronized (gram) {
            JsonArray arr = new JsonArray();
            for (int i = data.log.size() - 1; i >= 0 && arr.size() < n; i--) {
                LogEntry e = data.log.get(i);
                JsonObject o = new JsonObject();
                o.addProperty("ts", e.ts);
                JsonObject m = new JsonObject();
                m.addProperty("id", e.moderator.id);
                m.addProperty("name", e.moderator.name);
                o.add("moderator", m);
                o.addProperty("action", e.action);
                o.addProperty("key", e.key);
                o.addProperty("detail", e.detail == null ? "" : e.detail);
                arr.add(o);
            }
            JsonObject o = new JsonObject();
            o.add("entries", arr);
            return o;
        }
    }

    @Override
    public byte[] image(String postId, int k) {
        if (postId == null || postId.isBlank() || k < 0) return null;
        Path f;
        synchronized (gram) {
            Gram.Post p = find(postId);
            if (p == null || k >= Math.max(1, p.pics)) return null;
            f = gram.img(postId, k);
        }
        try { return Files.readAllBytes(f); } catch (Exception e) { return null; }
    }

    // ---------- console ----------

    /** "reports": items with open reports, escalated first; "rep <player>": a player's record as a reporter */
    void command(String[] args, Consumer<String> out) {
        List<String> lines = new ArrayList<>();
        if (args[0].equalsIgnoreCase("rep")) {
            if (args.length < 2) { out.accept("rep <player>  - a player's report reputation"); return; }
            String uuid = relay.store.uuidByName(args[1]);
            if (uuid == null) { out.accept("No phone user called " + args[1] + "."); return; }
            String name = relay.store.name(uuid);
            synchronized (gram) {
                Rep r = data.players.getOrDefault(uuid, new Rep());
                int open = 0;
                for (Report x : data.reports) if (x.open() && x.by.equals(uuid)) open++;
                lines.add(name + ": reputation " + r.rep + "/" + MAX_REP + ", " + r.approved + " reports taken down, "
                    + r.rejected + " false, " + open + " open");
            }
        } else {
            synchronized (gram) {
                List<Item> items = items();
                lines.add(items.isEmpty() ? "No open reports." : items.size() + (items.size() == 1 ? " reported item" : " reported items") + ", escalated first:");
                for (Item i : items) {
                    JsonObject o = i.json();
                    int n = o.getAsJsonArray("reports").size();
                    String hidden = o.get("hidden").isJsonNull() ? null : o.get("hidden").getAsString();
                    lines.add(" - " + (i.escalatedTs() != null ? "[escalated] " : "") + o.get("key").getAsString()
                        + "  " + o.get("kind").getAsString() + " by " + o.getAsJsonObject("author").get("name").getAsString()
                        + ", weight " + i.weight() + "/" + HIDE_THRESHOLD + ", " + n + (n == 1 ? " report" : " reports")
                        + (hidden != null ? ", hidden (" + hidden + ")" : "") + (o.get("exists").getAsBoolean() ? "" : ", gone")
                        + "  \"" + snippet(o.get("text").getAsString()) + "\"");
                }
            }
        }
        for (String l : lines) out.accept(l);
    }
}
