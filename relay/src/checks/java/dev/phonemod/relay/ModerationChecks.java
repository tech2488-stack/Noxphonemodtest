package dev.phonemod.relay;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

/**
 * Instacraft moderation (relay/MODERATION.md): reputation and the hide threshold, decisions, refused reports, what
 * players see of hidden items, evidence kept for moderators, moderation.json and gram.json across restarts, the JSON
 * shapes of every ModerationApi answer, the shared Gram lock, and a real relay on a socket end to end.
 */
public final class ModerationChecks {
    private ModerationChecks() {}

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01, 0x02, (byte) 0xFF, (byte) 0xD9};
    static final byte[] JPEG2 = {(byte) 0xFF, (byte) 0xD8, 0x07, 0x08, 0x09, (byte) 0xFF, (byte) 0xD9};
    static final ModerationApi.Moderator MOD = new ModerationApi.Moderator("1057049596334977065", "Celeste");

    static final String[] QUEUE_KEYS = {"key", "kind", "postId", "commentId", "author", "text", "video", "pics", "exists",
        "hidden", "authorDeleted", "escalated", "weight", "threshold", "firstTs", "lastTs", "reports"};
    static final String[] REPORT_KEYS = {"id", "key", "by", "reason", "note", "ts", "weight", "status"};
    static final String[] POST_KEYS = {"id", "by", "cap", "ts", "story", "video", "pics", "likes", "comments", "hidden",
        "authorDeleted", "openReports"};
    static final String[] COMMENT_KEYS = {"id", "by", "text", "ts", "replyTo", "likes", "hidden", "openReports"};
    static final String[] PERSON_KEYS = {"uuid", "name", "rep"};
    static final String[] PLAYER_KEYS = {"uuid", "name", "rep", "approved", "rejected", "reportsOpen", "banned", "posts"};
    static final String[] LOG_KEYS = {"ts", "moderator", "action", "key", "detail"};

    public static void run() throws Exception {
        Path root = Files.createTempDirectory("npp-moderation-checks");
        try {
            reputation(root.resolve("reputation"));
            threshold(root.resolve("threshold"));
            decisions(root.resolve("decisions"));
            refusals(root.resolve("refusals"));
            whatPlayersSee(root.resolve("visibility"));
            evidence(root.resolve("evidence"));
            storage(root.resolve("storage"));
            apiShapes(root.resolve("api"));
            oneLock(root.resolve("lock"));
            cleanupKeepsEvidence(root.resolve("cleanup"));
            endToEnd(root.resolve("e2e"));
            moderationOff(root.resolve("off"));
        } finally {
            deleteTree(root);
        }
        System.out.println("PASS moderation checks");
    }

    // ---------- reputation and the threshold ----------

    static void reputation(Path dir) throws Exception {
        RelayServer r = relay(dir, 25599);
        Moderation m = r.moderation;
        Phone author = new Phone(r, "Author"), ann = new Phone(r, "Ann"), ben = new Phone(r, "Ben");
        setRep(r, ann, 49);
        String p1 = author.post("one", false);
        assert "received".equals(status(ann.report(p1, null, "spam", "")));
        m.decide("post:" + p1, "approve", MOD);
        assert m.rep(ann.uuid) == 50 && rec(r, ann).approved == 1 : "49 + 1 = 50";
        String p2 = author.post("two", false);
        ann.report(p2, null, "spam", "");
        assert last(r).weight == 50 : "a report's weight is the reporter's reputation when they report";
        m.decide("post:" + p2, "approve", MOD);
        assert m.rep(ann.uuid) == ModerationApi.MAX_REP && rec(r, ann).approved == 2 : "reputation stops at " + ModerationApi.MAX_REP;
        for (int i = 0; i < 3; i++) {
            String p = author.post("b" + i, false);
            ben.report(p, null, "spam", "");
            m.decide("post:" + p, "approve", MOD);
        }
        assert m.rep(ben.uuid) == 3 && rec(r, ben).approved == 3 : "everyone starts at 0 and gains 1 per approved report";
        System.out.println("PASS reputation: +1 per approved report from 0, capped at " + ModerationApi.MAX_REP);

        // the CURRENT reputation of the open reporters, added up, against HIDE_THRESHOLD
        Phone cat = new Phone(r, "Cat"), dan = new Phone(r, "Dan"), eve = new Phone(r, "Eve"), fay = new Phone(r, "Fay");
        setRep(r, cat, 49);
        setRep(r, dan, 50);
        String q = author.post("threshold", false);
        cat.report(q, null, "spam", "");
        dan.report(q, null, "spam", "");
        assert hidden(r, q) == null && item(m, "post:" + q).get("weight").getAsInt() == 99 : "49 + 50 = 99 stays up";
        eve.report(q, null, "spam", "");
        assert last(r).weight == 0 && hidden(r, q) == null;
        setRep(r, eve, 1);
        assert item(m, "post:" + q).get("weight").getAsInt() == 100 : "the queue's weight is the current reputation";
        fay.report(q, null, "spam", "");
        assert "auto".equals(hidden(r, q)) : "49 + 50 + 1 (now) + 0 = 100 hides, though Eve's report weighed 0";
        System.out.println("PASS threshold arithmetic: 99 stays up; current reputation adding up to " + ModerationApi.HIDE_THRESHOLD + " hides");
        r.stop();
    }

    static void threshold(Path dir) throws Exception {
        RelayServer r = relay(dir, 25599);
        Moderation m = r.moderation;
        Phone author = new Phone(r, "Author"), viewer = new Phone(r, "Viewer");
        String many = author.post("many reporters at 0", false);
        for (int i = 0; i < 40; i++) assert "received".equals(status(new Phone(r, "Zero" + i).report(many, null, "spam", "")));
        JsonObject im = item(m, "post:" + many);
        assert hidden(r, many) == null && !im.get("escalated").getAsBoolean() && im.get("weight").getAsInt() == 0
            && im.getAsJsonArray("reports").size() == 40;
        assert feedIds(viewer).contains(many);
        System.out.println("PASS 40 reporters at reputation 0 never hide anything");

        String thirty = author.post("one at 30", false);
        Phone t = new Phone(r, "Thirty");
        setRep(r, t, 30);
        t.report(thirty, null, "spam", "");
        String q = author.post("two at the maximum", false);
        Phone x = new Phone(r, "MaxOne"), y = new Phone(r, "MaxTwo");
        setRep(r, x, 50);
        setRep(r, y, 50);
        x.report(q, null, "hate", "");
        assert hidden(r, q) == null && !item(m, "post:" + q).get("escalated").getAsBoolean() : "one reporter at 50 isn't enough";
        long before = System.currentTimeMillis();
        y.report(q, null, "hate", "");
        Gram.Post p = r.gram.data.posts.get(q);
        assert "auto".equals(p.hidden) && "auto".equals(p.hiddenBy) && p.hiddenTs >= before;
        JsonObject iq = item(m, "post:" + q);
        assert iq.get("escalated").getAsBoolean() && iq.get("weight").getAsInt() == 100 && "auto".equals(iq.get("hidden").getAsString());
        assert m.data.escalated.get("post:" + q) >= before : "escalated with its time";
        assert !feedIds(viewer).contains(q) && !feedIds(author).contains(q);
        JsonObject entry = m.log(1).getAsJsonArray("entries").get(0).getAsJsonObject();
        assert entry.get("action").getAsString().equals("auto-hide") && entry.get("key").getAsString().equals("post:" + q);
        assert entry.getAsJsonObject("moderator").get("id").getAsString().equals("auto")
            && entry.getAsJsonObject("moderator").get("name").getAsString().equals("Reputation threshold");
        JsonObject st = m.stats();
        assert st.get("escalated").getAsInt() == 1 && st.get("hidden").getAsInt() == 1 && st.get("open").getAsInt() == 3;
        System.out.println("PASS two reporters at 50 hide an item as auto, escalate it and log auto-hide");

        String q2 = author.post("escalated later", false);
        x.report(q2, null, "spam", "");
        y.report(q2, null, "spam", "");
        List<String> order = new ArrayList<>();
        for (JsonElement e : m.queue().getAsJsonArray("items")) order.add(e.getAsJsonObject().get("key").getAsString());
        assert order.equals(List.of("post:" + q, "post:" + q2, "post:" + thirty, "post:" + many)) : "queue order " + order;
        System.out.println("PASS queue: escalated first (oldest escalation first), then weight, then oldest report");

        List<String> lines = new ArrayList<>();
        Admin.run(r, new String[]{"reports"}, lines::add);
        assert lines.size() == 5 && lines.get(0).startsWith("4 reported items") && lines.get(1).contains("[escalated] post:" + q)
            && lines.get(4).contains("post:" + many) && lines.get(4).contains("40 reports") : "reports: " + lines;
        lines.clear();
        Admin.run(r, new String[]{"rep", "MaxOne"}, lines::add);
        assert lines.size() == 1 && lines.get(0).startsWith("MaxOne: reputation 50/50") : "rep: " + lines;
        lines.clear();
        Admin.run(r, new String[]{"help", "instacraft"}, lines::add);
        assert String.join("\n", lines).contains("reports") && String.join("\n", lines).contains("rep <player>");
        System.out.println("PASS console: reports (escalated first) and rep <player>");
        r.stop();
    }

    // ---------- decisions ----------

    static void decisions(Path dir) throws Exception {
        RelayServer r = relay(dir, 25599);
        Moderation m = r.moderation;
        Phone author = new Phone(r, "Author"), viewer = new Phone(r, "Viewer");
        Phone r1 = new Phone(r, "R1"), r2 = new Phone(r, "R2");
        setRep(r, r1, 10);
        setRep(r, r2, 50);
        String p = author.post("take me down", false);
        r1.report(p, null, "spam", "");
        r2.report(p, null, "spam", "");
        JsonObject res = m.decide("post:" + p, "approve", MOD);
        assert res.get("ok").getAsBoolean() && res.get("affected").getAsInt() == 2;
        Gram.Post gp = r.gram.data.posts.get(p);
        assert "removed".equals(gp.hidden) && MOD.id().equals(gp.hiddenBy) && gp.hiddenTs > 0;
        assert m.rep(r1.uuid) == 11 && rec(r, r1).approved == 1 && m.rep(r2.uuid) == 50 && rec(r, r2).approved == 1;
        assert statuses(m, "post:" + p).equals(Set.of("approved"));
        assert !feedIds(viewer).contains(p);
        JsonObject entry = m.log(1).getAsJsonArray("entries").get(0).getAsJsonObject();
        assert entry.get("action").getAsString().equals("approve") && entry.getAsJsonObject("moderator").get("id").getAsString().equals(MOD.id())
            && entry.getAsJsonObject("moderator").get("name").getAsString().equals(MOD.name());
        System.out.println("PASS approve: hidden as removed, every reporter +1 (capped) and approved++");

        Phone r3 = new Phone(r, "R3"), r4 = new Phone(r, "R4");
        setRep(r, r3, 50);
        setRep(r, r4, 40);
        rec(r, r4).approved = 7;
        String q = author.post("false alarm", false);
        r3.report(q, null, "nudity", "");
        r4.report(q, null, "nudity", "");
        Phone r4b = new Phone(r, "R4b");
        setRep(r, r4b, 10);
        r4b.report(q, null, "nudity", "");
        assert "auto".equals(hidden(r, q));
        assert m.decide("post:" + q, "reject", MOD).get("affected").getAsInt() == 3;
        assert hidden(r, q) == null && r.gram.data.posts.get(q).hiddenTs == 0 && feedIds(viewer).contains(q);
        assert m.rep(r3.uuid) == 0 && m.rep(r4.uuid) == 0 && m.rep(r4b.uuid) == 0;
        assert rec(r, r3).rejected == 1 && rec(r, r4).rejected == 1 && rec(r, r4).approved == 7;
        assert statuses(m, "post:" + q).equals(Set.of("rejected"));
        System.out.println("PASS reject: the auto-hidden item comes back, every reporter's reputation goes to 0, rejected++");

        Phone r5 = new Phone(r, "R5"), r6 = new Phone(r, "R6");
        setRep(r, r5, 50);
        setRep(r, r6, 50);
        String s = author.post("borderline", false);
        r5.report(s, null, "violence", "");
        r6.report(s, null, "violence", "");
        assert "auto".equals(hidden(r, s));
        m.decide("post:" + s, "dismiss", MOD);
        assert hidden(r, s) == null && feedIds(viewer).contains(s);
        assert m.rep(r5.uuid) == 50 && m.rep(r6.uuid) == 50 && rec(r, r5).approved == 0 && rec(r, r5).rejected == 0;
        assert statuses(m, "post:" + s).equals(Set.of("dismissed"));
        assert !item(m, "post:" + s, true) : "a decided item leaves the queue";
        System.out.println("PASS dismiss: the auto-hidden item comes back, reputation unchanged");

        // only the threshold's hiding is undone: a moderator's own take-down stays
        Phone r7 = new Phone(r, "R7");
        String t = author.post("taken down by hand", false);
        r7.report(t, null, "scam", "");
        m.hidePost(t, true, MOD);
        m.decide("post:" + t, "dismiss", MOD);
        assert "removed".equals(hidden(r, t));
        System.out.println("PASS reject and dismiss only restore what the threshold hid");

        String host = author.post("host", false);
        String cid = viewer.comment(host, "rude words");
        assert "received".equals(status(r1.report(host, cid, "harassment", "")));
        m.decide("comment:" + host + ":" + cid, "approve", MOD);
        assert "removed".equals(comment(r, host, cid).hidden) && hidden(r, host) == null && m.rep(r1.uuid) == 12;
        System.out.println("PASS decisions on a comment hide the comment, not its post");

        expectApi(409, () -> m.decide("post:" + p, "approve", MOD));
        expectApi(404, () -> m.decide("post:nothing-here", "approve", MOD));
        expectApi(400, () -> m.decide("bogus", "approve", MOD));
        expectApi(400, () -> m.decide("comment:only-post", "approve", MOD));
        expectApi(400, () -> m.decide("post:" + q, "maybe", MOD));
        System.out.println("PASS decide answers 409 when already decided, 404 without reports, 400 for bad input");
        r.stop();
    }

    // ---------- refused reports ----------

    static void refusals(Path dir) throws Exception {
        RelayServer r = relay(dir, 25599);
        Moderation m = r.moderation;
        Phone author = new Phone(r, "Author"), rep = new Phone(r, "Reporter"), other = new Phone(r, "Other");
        String p = author.post("mine", false);
        String cid = author.comment(p, "my comment");
        assert "You can't report your own post.".equals(error(author.report(p, null, "spam", "")));
        assert "You can't report your own comment.".equals(error(author.report(p, cid, "spam", "")));
        assert m.data.reports.isEmpty();
        System.out.println("PASS own posts and comments can't be reported");

        Msg ok = rep.report(p, cid, "nonsense", "x".repeat(300));
        assert ok.type().equals("g_report_ok") && ok.json().get("id").getAsString().equals(p)
            && ok.json().get("cid").getAsString().equals(cid) && ok.json().get("status").getAsString().equals("received");
        Moderation.Report rr = last(r);
        assert rr.reason.equals("other") && rr.note.length() == 200 && rr.key.equals("comment:" + p + ":" + cid);
        assert rr.snap.author.equals(author.uuid) && rr.snap.authorName.equals("Author") && rr.snap.text.equals("my comment") && !rr.snap.story && !rr.snap.video;
        Msg ok2 = rep.report(p, null, "nudity", "  look  ");
        assert "received".equals(status(ok2)) && !ok2.json().has("cid");
        rr = last(r);
        assert rr.reason.equals("nudity") && rr.note.equals("look") && rr.snap.text.equals("mine") && rr.name.equals("Reporter");
        String story = author.post("a story", true);
        r.gram.data.posts.get(story).video = "not-a-real-video";
        rep.report(story, null, "self_harm", "");
        rr = last(r);
        assert rr.snap.story && rr.snap.video && rr.reason.equals("self_harm");
        System.out.println("PASS reports: unknown reason -> other, note trimmed to 200, a snapshot of the item stored");

        assert "already".equals(status(rep.report(p, null, "spam", "")));
        int n = m.data.reports.size();
        m.decide("post:" + p, "dismiss", MOD);
        Msg again = rep.report(p, null, "spam", "");
        assert "already".equals(status(again)) && again.json().get("id").getAsString().equals(p) && m.data.reports.size() == n;
        System.out.println("PASS one report per player per item, ever: again (even after a decision) answers already");

        String h = author.post("hidden", false);
        m.hidePost(h, true, MOD);
        assert "That post isn't available anymore.".equals(error(rep.report(h, null, "spam", "")));
        String hp = author.post("host", false);
        String hc = other.comment(hp, "bad"), hc2 = other.comment(hp, "also bad");
        m.hideComment(hp, hc, true, MOD);
        assert "That comment isn't available anymore.".equals(error(rep.report(hp, hc, "spam", "")));
        m.hidePost(hp, true, MOD);
        assert "That comment isn't available anymore.".equals(error(rep.report(hp, hc2, "spam", ""))) : "comments of a hidden post are hidden too";
        assert "That post isn't available anymore.".equals(error(rep.report("no-such-post", null, "spam", "")));
        assert "That comment isn't available anymore.".equals(error(rep.report(p, "no-such-comment", "spam", "")));
        assert m.data.reports.size() == n;
        System.out.println("PASS hidden and missing items are refused");

        Phone busy = new Phone(r, "Busy");
        List<String> posts = new ArrayList<>();
        for (int i = 0; i < 11; i++) posts.add(author.post("rate " + i, false));
        for (int i = 0; i < 10; i++) assert "received".equals(status(busy.report(posts.get(i), null, "spam", "")));
        assert "You've sent a lot of reports. Try again later.".equals(error(busy.report(posts.get(10), null, "spam", "")));
        int mine = 0;
        for (Moderation.Report x : m.data.reports) if (x.by.equals(busy.uuid)) mine++;
        assert mine == 10;
        // the hour rolls: reports older than an hour no longer count
        for (Moderation.Report x : m.data.reports) if (x.by.equals(busy.uuid) && x.postId.equals(posts.get(0))) x.ts -= Moderation.HOUR_MS;
        assert "received".equals(status(busy.report(posts.get(10), null, "spam", "")));
        assert "You've sent a lot of reports. Try again later.".equals(error(busy.report(story, null, "spam", "")));
        System.out.println("PASS at most 10 reports per player in any rolling hour");
        r.stop();
    }

    // ---------- what players see ----------

    static void whatPlayersSee(Path dir) throws Exception {
        RelayServer r = relay(dir, 25599);
        Moderation m = r.moderation;
        Phone a = new Phone(r, "Author"), v = new Phone(r, "Viewer"), w = new Phone(r, "Writer");
        v.send(obj("t", "g_follow", "uuid", a.uuid));
        String p1 = a.post("first", false), p2 = a.post("second", false), s1 = a.post("story", true);
        String c1 = v.comment(p1, "one"), c2 = v.comment(p1, "two"), c3 = w.comment(p1, "three");
        a.send(obj("t", "g_cpin", "id", p1, "cid", c3));
        v.send(obj("t", "g_like", "id", p1, "on", true));
        a.send(obj("t", "g_hl_add", "id", s1, "title", "Trip"));
        assert feedIds(v).contains(p1) && stories(v).contains(s1) && profilePosts(v, a).contains(p1) && highlightItems(v, a).contains(s1);
        JsonObject meta = feedPost(v, p1);
        assert meta.get("comments").getAsInt() == 3 && lastTexts(meta).equals(List.of("two", "three")) && meta.get("pinned").getAsString().equals(c3);
        assert activityIds(a).contains(p1);
        Msg img = v.get("g_img", obj("t", "g_img", "id", p1));
        assert img != null && Arrays.equals(img.data(), JPEG);
        int before = r.gram.stats(a.uuid)[0];

        m.hidePost(p1, true, MOD);
        for (Phone who : List.of(v, a)) {
            assert !feedIds(who).contains(p1) && feedIds(who).contains(p2) : "feed";
            assert !feedIds(who, "following").contains(p1) : "following feed";
            assert !profilePosts(who, a).contains(p1) && profilePosts(who, a).contains(p2) : "profile";
            assert who.get("g_post", obj("t", "g_post_get", "id", p1)) == null : "g_post_get";
            assert who.get("g_img", obj("t", "g_img", "id", p1)) == null : "g_img";
        }
        assert v.get("g_img", obj("t", "g_img", "id", p2)) != null;
        assert !activityIds(a).contains(p1);
        boolean likeSeen = false;
        for (JsonElement e : a.get("g_activity", obj("t", "g_activity")).json().getAsJsonArray("items"))
            if (e.getAsJsonObject().get("kind").getAsString().equals("like")) { likeSeen = true; assert !e.getAsJsonObject().has("id"); }
        assert likeSeen : "the activity entry stays, without its id";
        assert r.gram.stats(a.uuid)[0] == before - 1 : "whois counts visible posts";
        Gram.Post hp = r.gram.data.posts.get(p1);
        int acts = r.gram.data.activity.get(a.uuid).size(), comments = hp.comments.size();
        v.send(obj("t", "g_like", "id", p1, "on", false));
        w.send(obj("t", "g_like", "id", p1, "on", true));
        assert hp.likes.equals(Set.of(v.uuid)) : "likes ignored";
        assert v.send(obj("t", "g_comment", "id", p1, "text", "ignored")).isEmpty() && hp.comments.size() == comments : "comments ignored";
        w.send(obj("t", "g_clike", "id", p1, "cid", c1));
        assert comment(r, p1, c1).likes.isEmpty() : "comment likes ignored";
        a.send(obj("t", "g_cpin", "id", p1, "cid", c1));
        assert hp.pinned.equals(c3) : "pins ignored";
        v.send(obj("t", "g_share", "id", p1));
        assert r.gram.data.activity.get(a.uuid).size() == acts : "shares ignored";
        System.out.println("PASS a hidden post: gone from feeds, profiles, g_post_get, g_img and activity ids; likes, comments, pins and shares ignored");
        m.hidePost(p1, false, MOD);
        assert feedIds(v).contains(p1) && activityIds(a).contains(p1);

        m.hidePost(s1, true, MOD);
        assert !stories(v).contains(s1) && !stories(a).contains(s1) : "stories";
        assert !highlightItems(v, a).contains(s1) && profile(v, a).getAsJsonArray("highlights").isEmpty() : "highlights";
        a.send(obj("t", "g_hl_add", "id", s1, "title", "Again"));
        assert profile(a, a).getAsJsonArray("highlights").isEmpty() : "a hidden story can't be highlighted";
        m.hidePost(s1, false, MOD);
        assert stories(v).contains(s1) && highlightItems(v, a).contains(s1);
        System.out.println("PASS a hidden story: gone from Stories and highlights");

        assert activityTexts(a).contains("three");
        m.hideComment(p1, c3, true, MOD);
        assert !activityTexts(a).contains("three") && activityTexts(a).contains("one") : "a hidden comment's text leaves the activity";
        meta = feedPost(v, p1);
        assert meta.get("comments").getAsInt() == 2 && lastTexts(meta).equals(List.of("one", "two")) && !meta.has("pinned");
        JsonObject full = v.get("g_post", obj("t", "g_post_get", "id", p1)).json().getAsJsonObject("post");
        List<String> ids = new ArrayList<>();
        for (JsonElement e : full.getAsJsonArray("allComments")) ids.add(e.getAsJsonObject().get("id").getAsString());
        assert ids.equals(List.of(c1, c2)) && !full.has("pinned") && full.get("comments").getAsInt() == 2;
        JsonObject inProfile = null;
        for (JsonElement e : profile(v, a).getAsJsonArray("posts")) if (e.getAsJsonObject().get("id").getAsString().equals(p1)) inProfile = e.getAsJsonObject();
        assert inProfile != null && inProfile.get("comments").getAsInt() == 2;
        w.send(obj("t", "g_clike", "id", p1, "cid", c3));
        assert comment(r, p1, c3).likes.isEmpty();
        m.hideComment(p1, c3, false, MOD);
        assert feedPost(v, p1).get("pinned").getAsString().equals(c3) && activityTexts(a).contains("three");
        // a liked comment's text goes too, once it's hidden
        a.send(obj("t", "g_clike", "id", p1, "cid", c1));
        assert activityTexts(v).contains("one");
        m.hideComment(p1, c1, true, MOD);
        assert !activityTexts(v).contains("one");
        m.hideComment(p1, c1, false, MOD);
        System.out.println("PASS a hidden comment: left out of allComments, last comments, activity text; not counted, not pinned");

        // the video of a hidden post comes back as missing
        Msg up = first(drainAfter(a, () -> r.media.onUp(a.c, new Frames.Frame(JsonParser.parseString(obj("uid", "u1", "idx", 0, "total", 1)).getAsJsonObject(), JPEG2))), "up_ok");
        String media = up.json().get("media").getAsString();
        String vp = first(a.send(obj("t", "g_post", "cap", "a video", "video", media, "vms", 1000), JPEG), "g_posted").json().getAsJsonObject("post").get("id").getAsString();
        Msg got = first(drainAfter(v, () -> r.media.onGet(v.c, new Frames.Frame(JsonParser.parseString(obj("id", media)).getAsJsonObject(), new byte[0]))), "media");
        assert !got.json().has("missing") && Arrays.equals(got.data(), JPEG2);
        m.hidePost(vp, true, MOD);
        got = first(drainAfter(v, () -> r.media.onGet(v.c, new Frames.Frame(JsonParser.parseString(obj("id", media)).getAsJsonObject(), new byte[0]))), "media");
        assert got.json().get("missing").getAsBoolean() && (got.data() == null || got.data().length == 0) : "media_get of a hidden post's video";
        m.hidePost(vp, false, MOD);
        System.out.println("PASS media_get answers missing for the video of a hidden post");
        r.stop();
    }

    static List<String> activityTexts(Phone p) throws Exception {
        List<String> l = new ArrayList<>();
        for (JsonElement e : p.get("g_activity", obj("t", "g_activity")).json().getAsJsonArray("items"))
            if (e.getAsJsonObject().has("text")) l.add(e.getAsJsonObject().get("text").getAsString());
        return l;
    }

    static List<Msg> drainAfter(Phone p, Call call) throws Exception {
        call.run();
        return drain(p.c);
    }

    // ---------- evidence ----------

    static void evidence(Path dir) throws Exception {
        RelayServer r = relay(dir, 25599);
        Moderation m = r.moderation;
        Phone a = new Phone(r, "Author"), rep = new Phone(r, "Reporter"), v = new Phone(r, "Viewer");
        String plain = a.post("plain", false);
        a.send(obj("t", "g_delete", "id", plain));
        assert !r.gram.data.posts.containsKey(plain) : "without reports a delete is immediate";

        String p = a.post("evidence", false);
        rep.report(p, null, "scam", "");
        a.send(obj("t", "g_delete", "id", p));
        Gram.Post kept = r.gram.data.posts.get(p);
        assert kept != null && kept.authorDeleted;
        assert !feedIds(v).contains(p) && !feedIds(a).contains(p) && a.get("g_post", obj("t", "g_post_get", "id", p)) == null;
        assert Files.exists(r.gram.img(p, 0)) && Arrays.equals(m.image(p, 0), JPEG);
        assert item(m, "post:" + p).get("authorDeleted").getAsBoolean() && item(m, "post:" + p).get("exists").getAsBoolean();
        assert m.post(p).getAsJsonObject("post").get("authorDeleted").getAsBoolean();
        assert m.stats().get("hidden").getAsInt() == 1;
        assert "That post isn't available anymore.".equals(error(v.report(p, null, "spam", "")));
        m.decide("post:" + p, "dismiss", MOD);
        assert !r.gram.data.posts.containsKey(p) && !Files.exists(r.gram.img(p, 0));
        expectApi(404, () -> m.post(p));
        Moderation.Report rr = null;
        for (Moderation.Report x : m.data.reports) if (x.postId.equals(p)) rr = x;
        assert rr != null && rr.snap.text.equals("evidence") && rr.status.equals("dismissed");
        System.out.println("PASS an author's delete keeps a reported post hidden as evidence; it goes for good once decided");

        String host = a.post("host", false);
        String cid = v.comment(host, "bad words");
        rep.report(host, cid, "hate", "");
        a.send(obj("t", "g_delete", "id", host));
        assert r.gram.data.posts.get(host).authorDeleted : "an open report on a comment keeps its post too";
        m.decide("comment:" + host + ":" + cid, "approve", MOD);
        assert !r.gram.data.posts.containsKey(host);
        System.out.println("PASS a reported comment keeps its deleted post until it's decided");

        String gone = a.post("snapshot caption", false);
        rep.report(gone, null, "spam", "");
        m.deletePost(gone, MOD);
        JsonObject gi = item(m, "post:" + gone);
        assert !gi.get("exists").getAsBoolean() && gi.get("text").getAsString().equals("snapshot caption") && gi.get("kind").getAsString().equals("post")
            && gi.getAsJsonObject("author").get("uuid").getAsString().equals(a.uuid) && gi.get("hidden").isJsonNull();
        System.out.println("PASS an item that's gone shows its report snapshot");

        String s = a.post("old story", true), control = a.post("old unreported story", true);
        rep.report(s, null, "violence", "");
        long old = System.currentTimeMillis() - 25 * 3600_000L;
        r.gram.data.posts.get(s).ts = old;
        r.gram.data.posts.get(control).ts = old;
        v.send(obj("t", "g_feed", "tab", "all"));
        assert r.gram.data.posts.containsKey(s) && !r.gram.data.posts.containsKey(control);
        assert !stories(a).contains(s) : "it's not in Stories after its 24 hours, just kept";
        m.decide("post:" + s, "dismiss", MOD);
        v.send(obj("t", "g_feed", "tab", "all"));
        assert !r.gram.data.posts.containsKey(s);
        System.out.println("PASS a reported story outlives its 24 hours until it's decided");
        r.stop();
    }

    // ---------- storage ----------

    static void storage(Path dir) throws Exception {
        RelayServer r = relay(dir, 25599);
        Moderation m = r.moderation;
        Phone a = new Phone(r, "Author"), x = new Phone(r, "Xena"), y = new Phone(r, "Yuri"), z = new Phone(r, "Zed");
        setRep(r, x, 50);
        setRep(r, y, 50);
        String auto = a.post("auto hidden", false);
        x.report(auto, null, "spam", "");
        y.report(auto, null, "spam", "");
        String removed = a.post("removed", false);
        m.hidePost(removed, true, MOD);
        String host = a.post("host", false);
        String cid = z.comment(host, "hidden comment");
        m.hideComment(host, cid, true, MOD);
        String deleted = a.post("deleted", false);
        z.report(deleted, null, "other", "keep this");
        a.send(obj("t", "g_delete", "id", deleted));
        String decided = a.post("decided", false);
        z.report(decided, null, "spam", "");
        m.decide("post:" + decided, "approve", MOD);
        String queue = m.queue().toString(), log = m.log(1000).toString(), players = m.players("", "rep", 500).toString(), stats = m.stats().toString();
        long autoTs = r.gram.data.posts.get(auto).hiddenTs, commentTs = comment(r, host, cid).hiddenTs;
        long escalatedAt = m.data.escalated.get("post:" + auto);
        r.stop();

        Path mj = dir.resolve("relay-data").resolve("moderation.json");
        assert Files.exists(mj) && !Files.exists(mj.resolveSibling("moderation.json.tmp"));
        String gj = Files.readString(dir.resolve("relay-data").resolve("gram.json"));
        assert gj.contains("\"hidden\":\"auto\"") && gj.contains("\"hiddenBy\":\"auto\"") && gj.contains("\"authorDeleted\":true");

        RelayServer r2 = relay(dir, 25599);
        Moderation m2 = r2.moderation;
        assert m2.queue().toString().equals(queue) && m2.log(1000).toString().equals(log)
            && m2.players("", "rep", 500).toString().equals(players) && m2.stats().toString().equals(stats);
        assert m2.rep(x.uuid) == 50 && m2.rep(z.uuid) == 1 && rec(r2, z).approved == 1;
        assert m2.data.escalated.get("post:" + auto) == escalatedAt;
        Gram.Post pa = r2.gram.data.posts.get(auto), pr = r2.gram.data.posts.get(removed), pd = r2.gram.data.posts.get(deleted);
        assert "auto".equals(pa.hidden) && "auto".equals(pa.hiddenBy) && pa.hiddenTs == autoTs;
        assert "removed".equals(pr.hidden) && MOD.id().equals(pr.hiddenBy) && pr.hiddenTs > 0;
        assert pd.authorDeleted && pd.hidden == null;
        Gram.Comment hc = comment(r2, host, cid);
        assert "removed".equals(hc.hidden) && MOD.id().equals(hc.hiddenBy) && hc.hiddenTs == commentTs;
        Phone v = new Phone(r2, "Viewer");
        List<String> feed = feedIds(v);
        assert !feed.contains(auto) && !feed.contains(removed) && !feed.contains(deleted) && feed.contains(host);
        assert feedPost(v, host).get("comments").getAsInt() == 0;
        System.out.println("PASS moderation.json and the new gram.json fields survive a restart");

        r2.stop();
        assert Files.exists(r2.backup.file("relay-data/moderation.json")) : "the backup copies moderation.json";
        Files.writeString(mj, "{ this is not json");
        RelayServer r3 = relay(dir, 25599);
        Moderation m3 = r3.moderation;
        assert m3.queue().toString().equals(queue) : "the backup's copy loads";
        m3.save();
        assert JsonParser.parseString(Files.readString(mj)).isJsonObject() : "the backup's copy is written out at the next save";
        try (Stream<Path> s = Files.list(mj.getParent())) {
            assert s.anyMatch(f -> f.getFileName().toString().startsWith("moderation.json.broken-")) : "the unreadable file is kept";
        }
        System.out.println("PASS an unreadable moderation.json is kept aside and the backup's copy loads");

        long now = System.currentTimeMillis();
        synchronized (r3.gram) {
            for (int i = 0; i < 1005; i++) {
                Moderation.LogEntry e = new Moderation.LogEntry();
                e.ts = now;
                e.moderator = new Moderation.Mod();
                e.moderator.id = "filler";
                e.moderator.name = "Filler";
                e.action = "hide";
                e.key = "post:filler-" + i;
                e.detail = "";
                m3.data.log.add(e);
            }
            m3.data.reports.add(oldReport(z, "old-decided", "approved", now - 200L * 24 * 3600_000L));
            m3.data.reports.add(oldReport(z, "old-open", "open", now - 200L * 24 * 3600_000L));
            m3.data.reports.add(oldReport(z, "recent-decided", "rejected", now - 100L * 24 * 3600_000L));
        }
        m3.hidePost(removed, false, MOD);
        assert m3.data.log.size() == 1000 && m3.log(1000).getAsJsonArray("entries").size() == 1000;
        assert m3.log(1).getAsJsonArray("entries").get(0).getAsJsonObject().get("action").getAsString().equals("restore");
        assert !hasReport(m3, "post:old-decided") && hasReport(m3, "post:old-open") && hasReport(m3, "post:recent-decided");
        r3.stop();
        RelayServer r4 = relay(dir, 25599);
        assert r4.moderation.data.log.size() == 1000 && !hasReport(r4.moderation, "post:old-decided") && hasReport(r4.moderation, "post:old-open");
        r4.stop();
        Path gjf = dir.resolve("relay-data").resolve("gram.json");
        Files.writeString(gjf, "{ broken");
        RelayServer r5 = relay(dir, 25599);
        assert r5.gram.data.posts.containsKey(auto) : "gram: the backup's copy loads";
        r5.gram.save();
        assert JsonParser.parseString(Files.readString(gjf)).isJsonObject() : "gram: the backup's copy is written out at the next save";
        r5.stop();
        System.out.println("PASS the log keeps its newest 1000 entries; decided reports go after 180 days, open ones stay");
    }

    static Moderation.Report oldReport(Phone by, String postId, String status, long ts) {
        Moderation.Report r = new Moderation.Report();
        r.id = UUID.randomUUID().toString();
        r.key = "post:" + postId;
        r.postId = postId;
        r.by = by.uuid;
        r.name = by.name;
        r.reason = "spam";
        r.note = "";
        r.ts = ts;
        r.status = status;
        if (!status.equals("open")) { r.decidedTs = ts; r.decidedBy = MOD.id(); }
        r.snap = new Moderation.Snapshot();
        r.snap.text = "old";
        return r;
    }

    static boolean hasReport(Moderation m, String key) {
        for (Moderation.Report r : m.data.reports) if (r.key.equals(key)) return true;
        return false;
    }

    // ---------- the dashboard's API ----------

    static void apiShapes(Path dir) throws Exception {
        RelayServer r = relay(dir, 25599);
        Moderation m = r.moderation;
        Phone a = new Phone(r, "Alice"), b = new Phone(r, "Bob"), c = new Phone(r, "Carol");
        String p = a.post("Sunset over the lake", false);
        String cid = b.comment(p, "nice");
        Msg replied = first(c.send(obj("t", "g_comment", "id", p, "text", "agreed", "reply", cid)), "g_post");
        JsonArray all = replied.json().getAsJsonObject("post").getAsJsonArray("allComments");
        String rid = all.get(all.size() - 1).getAsJsonObject().get("id").getAsString();
        String story = b.post("Story time", true);
        JsonObject multi = new JsonObject();
        multi.addProperty("t", "g_post");
        multi.addProperty("cap", "two pics");
        JsonArray sizes = new JsonArray();
        sizes.add(JPEG.length);
        sizes.add(JPEG2.length);
        multi.add("sizes", sizes);
        byte[] both = new byte[JPEG.length + JPEG2.length];
        System.arraycopy(JPEG, 0, both, 0, JPEG.length);
        System.arraycopy(JPEG2, 0, both, JPEG.length, JPEG2.length);
        String mp = first(a.send(multi.toString(), both), "g_posted").json().getAsJsonObject("post").get("id").getAsString();
        long base = System.currentTimeMillis() - 10_000;
        r.gram.data.posts.get(p).ts = base;
        r.gram.data.posts.get(story).ts = base + 1;
        r.gram.data.posts.get(mp).ts = base + 2;
        b.report(p, null, "spam", "a note");
        c.report(p, cid, "harassment", "");
        c.report(story, null, "scam", "");
        for (Moderation.Report x : m.data.reports) if (x.key.equals("post:" + p)) x.ts -= 1000; // reported a second earlier

        JsonObject st = m.stats();
        keys(st, "open", "escalated", "hidden", "posts", "players", "maxRep", "threshold");
        assert st.get("open").getAsInt() == 3 && st.get("posts").getAsInt() == 3 && st.get("players").getAsInt() == 3
            && st.get("maxRep").getAsInt() == 50 && st.get("threshold").getAsInt() == 100 && st.get("hidden").getAsInt() == 0;

        JsonObject q = m.queue();
        keys(q, "items");
        assert q.getAsJsonArray("items").size() == 3;
        for (JsonElement e : q.getAsJsonArray("items")) {
            JsonObject i = e.getAsJsonObject();
            keys(i, QUEUE_KEYS);
            keys(i.getAsJsonObject("author"), PERSON_KEYS);
            for (JsonElement re : i.getAsJsonArray("reports")) {
                keys(re.getAsJsonObject(), REPORT_KEYS);
                keys(re.getAsJsonObject().getAsJsonObject("by"), PERSON_KEYS);
                assert re.getAsJsonObject().get("status").getAsString().equals("open");
            }
            assert i.get("threshold").getAsInt() == 100 && i.get("hidden").isJsonNull();
        }
        JsonObject ip = item(m, "post:" + p), ic = item(m, "comment:" + p + ":" + cid), is = item(m, "post:" + story);
        assert ip.get("kind").getAsString().equals("post") && ip.get("commentId").isJsonNull() && ip.get("postId").getAsString().equals(p)
            && ip.get("pics").getAsInt() == 1 && ip.get("exists").getAsBoolean() && ip.get("text").getAsString().equals("Sunset over the lake")
            && ip.getAsJsonObject("author").get("name").getAsString().equals("Alice");
        JsonObject firstReport = ip.getAsJsonArray("reports").get(0).getAsJsonObject();
        assert firstReport.get("note").getAsString().equals("a note") && firstReport.get("key").getAsString().equals("post:" + p)
            && firstReport.getAsJsonObject("by").get("name").getAsString().equals("Bob");
        assert ic.get("pics").getAsInt() == 1 && !ic.get("video").getAsBoolean() : "a comment item shows its post's pictures";
        assert ic.get("kind").getAsString().equals("comment") && ic.get("commentId").getAsString().equals(cid) && ic.get("text").getAsString().equals("nice")
            && ic.getAsJsonObject("author").get("uuid").getAsString().equals(b.uuid);
        assert is.get("kind").getAsString().equals("story");

        JsonObject one = m.post(p);
        keys(one, "post", "comments", "reports");
        keys(one.getAsJsonObject("post"), POST_KEYS);
        keys(one.getAsJsonObject("post").getAsJsonObject("by"), PERSON_KEYS);
        assert one.getAsJsonObject("post").get("openReports").getAsInt() == 1 && one.getAsJsonObject("post").get("comments").getAsInt() == 2;
        JsonArray cs = one.getAsJsonArray("comments");
        for (JsonElement e : cs) { keys(e.getAsJsonObject(), COMMENT_KEYS); keys(e.getAsJsonObject().getAsJsonObject("by"), PERSON_KEYS); }
        assert cs.get(0).getAsJsonObject().get("replyTo").isJsonNull() && cs.get(0).getAsJsonObject().get("openReports").getAsInt() == 1;
        assert cs.get(1).getAsJsonObject().get("replyTo").getAsString().equals(cid) && cs.get(1).getAsJsonObject().get("id").getAsString().equals(rid);
        JsonArray prs = one.getAsJsonArray("reports");
        assert prs.size() == 2 && prs.get(0).getAsJsonObject().get("key").getAsString().equals("comment:" + p + ":" + cid) : "newest first";
        for (JsonElement e : prs) keys(e.getAsJsonObject(), REPORT_KEYS);
        expectApi(404, () -> m.post("missing"));
        expectApi(400, () -> m.post(""));

        JsonObject page = m.posts(Long.MAX_VALUE, 2, "", "all");
        keys(page, "posts", "next");
        assert ids(page).equals(List.of(mp, story)) && page.get("next").getAsLong() == base + 1;
        for (JsonElement e : page.getAsJsonArray("posts")) keys(e.getAsJsonObject(), POST_KEYS);
        JsonObject rest = m.posts(page.get("next").getAsLong(), 2, "", "all");
        assert ids(rest).equals(List.of(p)) && rest.get("next").isJsonNull();
        assert ids(m.posts(0, 0, null, null)).equals(List.of(mp, story, p)) : "defaults";
        assert ids(m.posts(Long.MAX_VALUE, 50, "", "stories")).equals(List.of(story));
        assert ids(m.posts(Long.MAX_VALUE, 50, "SUNSET", "all")).equals(List.of(p)) : "caption, ignoring case";
        assert ids(m.posts(Long.MAX_VALUE, 50, "bob", "all")).equals(List.of(story)) : "author name";
        assert ids(m.posts(Long.MAX_VALUE, 50, "", "hidden")).isEmpty();
        expectApi(400, () -> m.posts(Long.MAX_VALUE, 101, "", "all"));
        expectApi(400, () -> m.posts(Long.MAX_VALUE, 50, "", "weird"));

        JsonObject d = m.decide("post:" + p, "approve", MOD);
        keys(d, "ok", "affected");
        assert ids(m.posts(Long.MAX_VALUE, 50, "", "hidden")).equals(List.of(p)) && m.post(p).getAsJsonObject("post").get("hidden").getAsString().equals("removed");
        JsonObject decidedReport = null;
        for (JsonElement e : m.post(p).getAsJsonArray("reports"))
            if (e.getAsJsonObject().get("key").getAsString().equals("post:" + p)) decidedReport = e.getAsJsonObject();
        assert decidedReport != null && decidedReport.get("status").getAsString().equals("approved");

        keys(m.hidePost(p, false, MOD), "ok");
        assert r.gram.data.posts.get(p).hidden == null;
        keys(m.hidePost(p, true, MOD), "ok");
        expectApi(404, () -> m.hidePost("missing", true, MOD));
        expectApi(400, () -> m.hidePost(" ", true, MOD));
        keys(m.hideComment(p, cid, true, MOD), "ok");
        assert "removed".equals(comment(r, p, cid).hidden) && m.post(p).getAsJsonArray("comments").get(0).getAsJsonObject().get("hidden").getAsString().equals("removed");
        expectApi(404, () -> m.hideComment(p, "missing", true, MOD));
        expectApi(404, () -> m.hideComment("missing", cid, true, MOD));
        expectApi(400, () -> m.hideComment(p, null, true, MOD));
        String doomed = a.post("doomed", false);
        keys(m.deletePost(doomed, MOD), "ok");
        assert !r.gram.data.posts.containsKey(doomed) && !Files.exists(r.gram.img(doomed, 0));
        expectApi(404, () -> m.deletePost(doomed, MOD));

        JsonObject pl = m.players("", "rep", 200);
        keys(pl, "players");
        for (JsonElement e : pl.getAsJsonArray("players")) keys(e.getAsJsonObject(), PLAYER_KEYS);
        JsonArray first = pl.getAsJsonArray("players");
        assert first.get(0).getAsJsonObject().get("name").getAsString().equals("Bob") && first.get(0).getAsJsonObject().get("rep").getAsInt() == 1 : "highest reputation first";
        List<String> byName = new ArrayList<>();
        for (JsonElement e : m.players(null, "name", 0).getAsJsonArray("players")) byName.add(e.getAsJsonObject().get("name").getAsString());
        assert byName.equals(List.of("Alice", "Bob", "Carol"));
        JsonArray carol = m.players("car", "rep", 10).getAsJsonArray("players");
        assert carol.size() == 1;
        JsonObject cr = carol.get(0).getAsJsonObject();
        assert cr.get("uuid").getAsString().equals(c.uuid) && cr.get("reportsOpen").getAsInt() == 2 && cr.get("posts").getAsInt() == 0 && !cr.get("banned").getAsBoolean();
        JsonObject al = m.players("alice", "rep", 10).getAsJsonArray("players").get(0).getAsJsonObject();
        assert al.get("posts").getAsInt() == 2 && al.get("approved").getAsInt() == 0;
        assert m.players("", "rep", 1).getAsJsonArray("players").size() == 1;
        expectApi(400, () -> m.players("", "age", 10));
        expectApi(400, () -> m.players("", "rep", 501));

        keys(m.ban(c.uuid, true, MOD), "ok");
        assert r.gram.data.banned.contains(c.uuid) && "You can't post on Gram.".equals(error(first(c.send(obj("t", "g_post", "cap", "x"), JPEG), "error")));
        assert m.players("car", "rep", 10).getAsJsonArray("players").get(0).getAsJsonObject().get("banned").getAsBoolean();
        keys(m.ban(c.uuid.toUpperCase(Locale.ROOT), false, MOD), "ok");
        assert !r.gram.data.banned.contains(c.uuid);
        expectApi(400, () -> m.ban("nope", true, MOD));
        expectApi(404, () -> m.ban(UUID.randomUUID().toString(), true, MOD));

        JsonObject lg = m.log(200);
        keys(lg, "entries");
        Set<String> actions = new HashSet<>();
        long prev = Long.MAX_VALUE;
        for (JsonElement e : lg.getAsJsonArray("entries")) {
            JsonObject le = e.getAsJsonObject();
            keys(le, LOG_KEYS);
            keys(le.getAsJsonObject("moderator"), "id", "name");
            assert le.get("ts").getAsLong() <= prev : "newest first";
            prev = le.get("ts").getAsLong();
            actions.add(le.get("action").getAsString());
        }
        assert actions.equals(Set.of("approve", "hide", "restore", "delete", "ban", "unban")) : "actions " + actions;
        assert lg.getAsJsonArray("entries").get(0).getAsJsonObject().get("action").getAsString().equals("unban");
        assert m.log(2).getAsJsonArray("entries").size() == 2;
        expectApi(400, () -> m.log(1001));
        expectApi(400, () -> m.log(-1));

        assert Arrays.equals(m.image(p, 0), JPEG) : "hidden posts too";
        assert Arrays.equals(m.image(mp, 0), JPEG) && Arrays.equals(m.image(mp, 1), JPEG2);
        assert m.image(mp, 2) == null && m.image(p, -1) == null && m.image("missing", 0) == null && m.image(null, 0) == null;
        System.out.println("PASS every ModerationApi answer has its documented keys; bad input is 400, missing items 404");
        r.stop();
    }

    // ---------- one lock ----------

    static void oneLock(Path dir) throws Exception {
        RelayServer r = relay(dir, 25599);
        AtomicReference<JsonObject> got = new AtomicReference<>();
        Thread t;
        synchronized (r.gram) {
            t = new Thread(() -> got.set(r.moderation.queue()), "moderation-lock-check");
            t.start();
            long until = System.currentTimeMillis() + 5000;
            while (t.getState() != Thread.State.BLOCKED && System.currentTimeMillis() < until) Thread.sleep(5);
            assert t.getState() == Thread.State.BLOCKED && got.get() == null : "the dashboard waits for Gram's lock";
        }
        t.join(5000);
        assert got.get() != null;
        System.out.println("PASS dashboard calls take the same lock as Gram");
        r.stop();
    }

    // ---------- gram's space limits ----------

    static void cleanupKeepsEvidence(Path dir) throws Exception {
        RelayServer r = relay(dir, 25599, "dashboard-port=1\ngram-max-posts=2\ngram-max-mb=1\n");
        Phone a = new Phone(r, "Author"), b = new Phone(r, "Big"), rep = new Phone(r, "Reporter");
        String p1 = a.post("reported", false);
        rep.report(p1, null, "spam", "");
        String p2 = a.post("two", false), p3 = a.post("three", false), p4 = a.post("four", false);
        assert r.gram.data.posts.containsKey(p1) && !r.gram.data.posts.containsKey(p2) && r.gram.data.posts.containsKey(p3) && r.gram.data.posts.containsKey(p4)
            : "gram-max-posts skips posts kept as evidence";
        byte[] big = new byte[600 * 1024];
        String big1 = first(b.send(obj("t", "g_post", "cap", "big one"), big), "g_posted").json().getAsJsonObject("post").get("id").getAsString();
        rep.report(big1, null, "spam", "");
        b.send(obj("t", "g_post", "cap", "big two"), big);
        long total = 0;
        for (Gram.Post p : r.gram.data.posts.values()) total += p.bytes;
        assert r.gram.data.posts.containsKey(p1) && r.gram.data.posts.containsKey(big1) && total <= 1024 * 1024 : "gram-max-mb skips posts kept as evidence";
        System.out.println("PASS gram-max-posts and gram-max-mb never remove a post with open reports");
        r.stop();
    }

    // ---------- moderation off ----------

    static void moderationOff(Path dir) throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0)) { port = s.getLocalPort(); }
        RelayServer r = relay(dir, port, "");
        assert r.moderation == null : "no dashboard-port, no moderation";
        Phone a = new Phone(r, "Author"), rep = new Phone(r, "Reporter");
        String p = a.post("post", false), s = a.post("story", true);
        assert rep.send(obj("t", "g_report", "id", p, "reason", "spam")).isEmpty() && rep.send(obj("t", "g_report", "id", s, "reason", "spam")).isEmpty();
        r.gram.data.posts.get(s).ts = System.currentTimeMillis() - 25 * 3600_000L;
        a.send(obj("t", "g_delete", "id", p));
        assert !r.gram.data.posts.containsKey(p) && !r.gram.data.posts.containsKey(s) : "nothing is held";
        List<String> lines = new ArrayList<>();
        Admin.run(r, new String[]{"reports"}, lines::add);
        assert lines.size() == 1 && lines.get(0).contains("off");
        AtomicReference<Throwable> failed = new AtomicReference<>();
        Thread relayThread = new Thread(() -> { try { r.run(); } catch (Throwable e) { failed.set(e); } }, "moderation-off-relay");
        relayThread.start();
        try (Client c = Client.connect(port)) {
            JsonObject welcome = c.login("Carl", UUID.randomUUID().toString());
            assert welcome.get("t").getAsString().equals("welcome") && !welcome.has("plusReports") : "no plusReports without moderation";
            c.send(JsonParser.parseString(obj("t", "g_report", "id", "whatever", "reason", "spam")).getAsJsonObject(), null);
            c.send(JsonParser.parseString(obj("t", "ping")).getAsJsonObject(), null);
            assert c.next("g_report_ok", "error", "pong").type().equals("pong") : "g_report gets no answer";
        } finally {
            r.stop();
            relayThread.join(10_000);
        }
        assert !relayThread.isAlive() && failed.get() == null;
        System.out.println("PASS without dashboard-port: no plusReports, g_report ignored, nothing held");
    }

    // ---------- a real relay, end to end ----------

    static void endToEnd(Path dir) throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0)) { port = s.getLocalPort(); }
        RelayServer r = relay(dir, port);
        AtomicReference<Throwable> failed = new AtomicReference<>();
        Thread relayThread = new Thread(() -> { try { r.run(); } catch (Throwable e) { failed.set(e); } }, "moderation-e2e-relay");
        relayThread.start();
        String aliceId = UUID.randomUUID().toString(), bobId = UUID.randomUUID().toString();
        try (Client alice = Client.connect(port); Client bob = Client.connect(port)) {
            JsonObject welcome = alice.login("Alice", aliceId);
            assert welcome.get("t").getAsString().equals("welcome") && welcome.get("plusReports").getAsBoolean() : "welcome has plusReports";
            assert bob.login("Bob", bobId).get("plusReports").getAsBoolean();
            JsonObject post = new JsonObject();
            post.addProperty("t", "g_post");
            post.addProperty("cap", "end to end");
            alice.send(post, JPEG);
            String id = alice.next("g_posted").json().getAsJsonObject("post").get("id").getAsString();
            JsonObject report = new JsonObject();
            report.addProperty("t", "g_report");
            report.addProperty("id", id);
            report.addProperty("reason", "spam");
            report.addProperty("note", "from a socket");
            bob.send(report, null);
            Frames.Frame ok = bob.next("g_report_ok", "error");
            assert ok.type().equals("g_report_ok") && ok.str("id").equals(id) && ok.str("status").equals("received") && !ok.json().has("cid");
            bob.send(report, null);
            assert bob.next("g_report_ok", "error").str("status").equals("already");
            alice.send(report, null);
            assert "You can't report your own post.".equals(alice.next("g_report_ok", "error").str("text"));
            assert hasReport(r.moderation, "post:" + id) && item(r.moderation, "post:" + id).getAsJsonObject("author").get("uuid").getAsString().equals(aliceId);
        } finally {
            r.stop();
            relayThread.join(10_000);
        }
        assert !relayThread.isAlive() && failed.get() == null : "the relay shuts down cleanly: " + failed.get();
        System.out.println("PASS end to end: a real relay on port " + port + " takes g_post and g_report over sockets and shuts down");
    }

    /** a phone on a real socket: hello, challenge, login, welcome */
    static final class Client implements Closeable {
        final Socket socket;
        final DataInputStream in;
        final DataOutputStream out;

        private Client(Socket socket) throws IOException {
            this.socket = socket;
            socket.setSoTimeout(10_000);
            in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        }

        /** the relay starts listening on its own thread: try for a few seconds */
        static Client connect(int port) throws Exception {
            long until = System.currentTimeMillis() + 10_000;
            while (true) {
                try { return new Client(new Socket("127.0.0.1", port)); } catch (IOException notYet) {
                    if (System.currentTimeMillis() > until) throw notYet;
                    Thread.sleep(50);
                }
            }
        }

        JsonObject login(String name, String uuid) throws IOException {
            JsonObject hello = new JsonObject();
            hello.addProperty("t", "hello");
            hello.addProperty("name", name);
            hello.addProperty("uuid", uuid);
            send(hello, null);
            Frames.Frame ch = next("challenge");
            assert !ch.bool("onlineMode");
            JsonObject login = new JsonObject();
            login.addProperty("t", "login");
            send(login, null);
            return next("welcome", "error").json();
        }

        void send(JsonObject o, byte[] data) throws IOException { Frames.write(out, o, data); }

        /** the next frame of one of these types (others are skipped) */
        Frames.Frame next(String... types) throws IOException {
            while (true) {
                Frames.Frame f = Frames.read(in);
                for (String t : types) if (f.type().equals(t)) return f;
            }
        }

        @Override
        public void close() { try { socket.close(); } catch (IOException ignored) {} }
    }

    // ---------- helpers ----------

    record Msg(JsonObject json, byte[] data) {
        String type() { return json.has("t") ? json.get("t").getAsString() : ""; }
    }

    /** a phone talking to Gram directly; what the relay sends it is read back from its outgoing queue */
    static final class Phone {
        final RelayServer r;
        final Conn c;
        final String uuid, name;

        Phone(RelayServer r, String name) {
            this.r = r;
            this.name = name;
            this.uuid = UUID.nameUUIDFromBytes(("player:" + name).getBytes(StandardCharsets.UTF_8)).toString();
            c = new Conn(r, null);
            c.uuid = uuid;
            c.name = name;
            r.store.seen(uuid, name);
        }

        List<Msg> send(String json, byte[] data) throws Exception {
            r.gram.handle(c, new Frames.Frame(JsonParser.parseString(json).getAsJsonObject(), data == null ? new byte[0] : data));
            return drain(c);
        }

        List<Msg> send(String json) throws Exception { return send(json, null); }

        /** the first answer of this type, or null */
        Msg get(String type, String json) throws Exception { return first(send(json), type); }

        String post(String cap, boolean story) throws Exception {
            Msg m = first(send(obj("t", "g_post", "cap", cap, "story", story), JPEG), "g_posted");
            assert m != null : "g_post answers g_posted";
            return m.json().getAsJsonObject("post").get("id").getAsString();
        }

        String comment(String postId, String text) throws Exception {
            Msg m = get("g_post", obj("t", "g_comment", "id", postId, "text", text));
            JsonArray all = m.json().getAsJsonObject("post").getAsJsonArray("allComments");
            return all.get(all.size() - 1).getAsJsonObject().get("id").getAsString();
        }

        /** g_report: the g_report_ok or error it got back */
        Msg report(String id, String cid, String reason, String note) throws Exception {
            List<Msg> got = send(obj("t", "g_report", "id", id, "cid", cid, "reason", reason, "note", note));
            for (Msg m : got) if (m.type().equals("g_report_ok") || m.type().equals("error")) return m;
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    static List<Msg> drain(Conn c) throws Exception {
        Field f = Conn.class.getDeclaredField("urgent");
        f.setAccessible(true);
        Deque<Object> q = (Deque<Object>) f.get(c);
        List<Msg> out = new ArrayList<>();
        Object o;
        while ((o = q.poll()) != null) {
            Method json = o.getClass().getDeclaredMethod("json"), data = o.getClass().getDeclaredMethod("data");
            json.setAccessible(true);
            data.setAccessible(true);
            out.add(new Msg((JsonObject) json.invoke(o), (byte[]) data.invoke(o)));
        }
        return out;
    }

    /** a relay with moderation on (dashboard-port set; the dashboard itself only starts from main) */
    static RelayServer relay(Path dir, int port) throws IOException { return relay(dir, port, "dashboard-port=1\n"); }

    static RelayServer relay(Path dir, int port, String extra) throws IOException {
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("relay.properties"),
            "port=" + port + "\nonline-mode=false\ngram-cooldown-seconds=0\nudp-port=" + port + "\n" + extra);
        return new RelayServer(dir, port);
    }

    static String obj(Object... kv) {
        JsonObject o = new JsonObject();
        for (int i = 0; i < kv.length; i += 2) {
            String k = (String) kv[i];
            Object v = kv[i + 1];
            if (v instanceof Boolean b) o.addProperty(k, b);
            else if (v instanceof Number n) o.addProperty(k, n);
            else if (v != null) o.addProperty(k, v.toString());
        }
        return o.toString();
    }

    static Msg first(List<Msg> msgs, String type) {
        for (Msg m : msgs) if (m.type().equals(type)) return m;
        return null;
    }

    static String status(Msg m) { return m != null && m.type().equals("g_report_ok") ? m.json().get("status").getAsString() : null; }

    static String error(Msg m) { return m != null && m.type().equals("error") ? m.json().get("text").getAsString() : null; }

    static void setRep(RelayServer r, Phone p, int rep) { rec(r, p).rep = rep; }

    static Moderation.Rep rec(RelayServer r, Phone p) { return r.moderation.data.players.computeIfAbsent(p.uuid, k -> new Moderation.Rep()); }

    static Moderation.Report last(RelayServer r) { return r.moderation.data.reports.get(r.moderation.data.reports.size() - 1); }

    static String hidden(RelayServer r, String postId) { return r.gram.data.posts.get(postId).hidden; }

    static Gram.Comment comment(RelayServer r, String postId, String cid) {
        for (Gram.Comment cm : r.gram.data.posts.get(postId).comments) if (cm.id.equals(cid)) return cm;
        return null;
    }

    static Set<String> statuses(Moderation m, String key) {
        Set<String> s = new HashSet<>();
        for (Moderation.Report r : m.data.reports) if (r.key.equals(key)) s.add(r.status);
        return s;
    }

    static boolean item(Moderation m, String key, boolean present) { return (item(m, key) != null) == present; }

    static JsonObject item(Moderation m, String key) {
        for (JsonElement e : m.queue().getAsJsonArray("items")) if (e.getAsJsonObject().get("key").getAsString().equals(key)) return e.getAsJsonObject();
        return null;
    }

    static List<String> ids(JsonObject page) {
        List<String> l = new ArrayList<>();
        for (JsonElement e : page.getAsJsonArray("posts")) l.add(e.getAsJsonObject().get("id").getAsString());
        return l;
    }

    static List<String> feedIds(Phone p) throws Exception { return feedIds(p, "all"); }

    static List<String> feedIds(Phone p, String tab) throws Exception {
        List<String> l = new ArrayList<>();
        for (JsonElement e : p.get("g_feed", obj("t", "g_feed", "tab", tab)).json().getAsJsonArray("posts")) l.add(e.getAsJsonObject().get("id").getAsString());
        return l;
    }

    static JsonObject feedPost(Phone p, String id) throws Exception {
        for (JsonElement e : p.get("g_feed", obj("t", "g_feed", "tab", "all")).json().getAsJsonArray("posts"))
            if (e.getAsJsonObject().get("id").getAsString().equals(id)) return e.getAsJsonObject();
        return null;
    }

    static List<String> lastTexts(JsonObject meta) {
        List<String> l = new ArrayList<>();
        for (JsonElement e : meta.getAsJsonArray("last")) l.add(e.getAsJsonObject().get("text").getAsString());
        return l;
    }

    static List<String> stories(Phone p) throws Exception {
        List<String> l = new ArrayList<>();
        for (JsonElement u : p.get("g_stories", obj("t", "g_stories")).json().getAsJsonArray("users"))
            for (JsonElement e : u.getAsJsonObject().getAsJsonArray("items")) l.add(e.getAsJsonObject().get("id").getAsString());
        return l;
    }

    static JsonObject profile(Phone viewer, Phone who) throws Exception {
        return viewer.get("g_profile", obj("t", "g_profile", "uuid", who.uuid)).json();
    }

    static List<String> profilePosts(Phone viewer, Phone who) throws Exception {
        List<String> l = new ArrayList<>();
        for (JsonElement e : profile(viewer, who).getAsJsonArray("posts")) l.add(e.getAsJsonObject().get("id").getAsString());
        return l;
    }

    static List<String> highlightItems(Phone viewer, Phone who) throws Exception {
        List<String> l = new ArrayList<>();
        for (JsonElement h : profile(viewer, who).getAsJsonArray("highlights"))
            for (JsonElement e : h.getAsJsonObject().getAsJsonArray("items")) l.add(e.getAsJsonObject().get("id").getAsString());
        return l;
    }

    static List<String> activityIds(Phone p) throws Exception {
        List<String> l = new ArrayList<>();
        for (JsonElement e : p.get("g_activity", obj("t", "g_activity")).json().getAsJsonArray("items"))
            if (e.getAsJsonObject().has("id")) l.add(e.getAsJsonObject().get("id").getAsString());
        return l;
    }

    static void keys(JsonObject o, String... keys) {
        for (String k : keys) assert o.has(k) : "missing \"" + k + "\" in " + o;
    }

    interface Call { void run() throws Exception; }

    static void expectApi(int status, Call call) throws Exception {
        try {
            call.run();
        } catch (ModerationApi.ApiException e) {
            assert e.status == status : "expected " + status + ", got " + e.status + " (" + e.getMessage() + ")";
            return;
        }
        throw new AssertionError("expected ApiException " + status);
    }

    static void deleteTree(Path root) {
        try (Stream<Path> s = Files.walk(root)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) {} });
        } catch (IOException ignored) {}
    }
}
