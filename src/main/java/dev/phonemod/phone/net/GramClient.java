package dev.phonemod.phone.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.media.DynImage;
import dev.phonemod.phone.media.Images;
import dev.phonemod.phone.media.MediaLimits;
import dev.phonemod.phone.media.Video;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;

public final class GramClient {
   public static final List<GramClient.Post> following = new ArrayList<>();
   public static final List<GramClient.Post> everyone = new ArrayList<>();
   public static final List<GramClient.StoryUser> stories = new ArrayList<>();
   public static final Map<String, GramClient.Profile> profiles = new HashMap<>();
   public static final Map<String, GramClient.Post> posts = new HashMap<>();
   public static List<String[]> searchResults = new ArrayList<>();
   public static long feedAt;
   public static boolean justPosted;
   private static final java.util.LinkedHashMap<String, DynImage> IMAGES = new java.util.LinkedHashMap<>(32, 0.75F, true);
   private static final java.util.LinkedHashMap<String, Long> asked = new java.util.LinkedHashMap<>();
   private static final java.util.LinkedHashMap<String, DynImage> thumbs = new java.util.LinkedHashMap<>(64, 0.75F, true);
   private static final java.util.LinkedHashMap<String, byte[]> sources = new java.util.LinkedHashMap<>(32, 0.75F, true);
   // Bound outstanding network/decode requests, including when a user rapidly scrolls Explore.
   private static final int IMAGE_REQUEST_LIMIT = 16;
   private static final long IMAGE_RETRY_NS = 20_000_000_000L;
   private static final Map<String, Long> decoding = new HashMap<>();
   private static final java.util.concurrent.ThreadPoolExecutor THUMBNAILS = new java.util.concurrent.ThreadPoolExecutor(
      2, 2, 30L, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.ArrayBlockingQueue<>(IMAGE_REQUEST_LIMIT), r -> {
         Thread thread = new Thread(r, "phone-social-images"); thread.setDaemon(true); return thread;
      });
   private static final java.util.Set<String> smallRequests = new java.util.HashSet<>();
   private static int sourceBytes;
   private static int imageSession;

   private static void cacheThumb(String id, Images.Pixels px, byte[] data) {
      DynImage img = thumbs.computeIfAbsent(id, k -> new DynImage("gram_thumb", true));
      img.set(px.argb(), px.w(), px.h());
      if (thumbs.size() > 64) thumbs.pollFirstEntry().getValue().release();
      if (data.length <= 1024 * 1024) {
         byte[] old = sources.put(id, data);
         sourceBytes += data.length - (old == null ? 0 : old.length);
         while (sourceBytes > 6 * 1024 * 1024 || sources.size() > 64)
            sourceBytes -= sources.pollFirstEntry().getValue().length;
      }
      asked.remove(id);
      smallRequests.remove(id);
      Phone.get().dirty();
   }

   private static void cacheImage(String id, Images.Pixels px) {
      DynImage img = IMAGES.computeIfAbsent(id, k -> new DynImage("gram", true));
      img.set(px.argb(), px.w(), px.h());
      asked.remove(id);
      smallRequests.remove(id);
      if (IMAGES.size() > 24) IMAGES.pollFirstEntry().getValue().release();
      Phone.get().dirty();
   }
   public static final Map<String, Long> profileAsked = new HashMap<>();
   public static float uploading = -1.0F;

   private GramClient() {
   }

   private static boolean send(JsonObject o, byte[] data) {
      return RelayClient.get().send(o, data);
   }

   public static void refresh() {
      JsonObject a = RelayClient.msg("g_feed");
      a.addProperty("tab", "following");
      boolean followingSent = send(a, null);
      boolean allSent = pending || requestFeed(false);
      if (pending && append) refreshQueued = true;
      boolean storiesSent = send(RelayClient.msg("g_stories"), null);
      feedAt = followingSent && allSent && storiesSent ? System.currentTimeMillis() : 0;
   }

   // The relay echoes the tab but not the cursor. Keep one all-feed request in flight.
   private static long before;
   private static boolean pending, append, refreshQueued;

   static void disconnect() {
      imageSession++;
      asked.clear();
      decoding.clear();
      THUMBNAILS.getQueue().clear();
      smallRequests.clear();
      thumbs.values().forEach(DynImage::release);
      thumbs.clear();
      sources.clear();
      sourceBytes = 0;
      IMAGES.values().forEach(DynImage::release);
      IMAGES.clear();
      before = 0;
      pending = refreshQueued = false;
      feedAt = 0;
   }

   static JsonObject feedRequest(boolean older) {
      if (pending || older && before == 0) return null;
      JsonObject request = RelayClient.msg("g_feed");
      request.addProperty("tab", "all");
      if (older) request.addProperty("before", before);
      append = older;
      pending = true;
      return request;
   }

   public static boolean loadOlder() {
      return requestFeed(true);
   }

   private static boolean requestFeed(boolean older) {
      JsonObject request = feedRequest(older);
      if (request == null) return false;
      if (send(request, null)) return true;
      pending = false;
      return false;
   }

   public static boolean loadingFeed() {
      return pending;
   }

   private static void receiveFeed(JsonObject j) {
      boolean all = "all".equals(str(j, "tab"));
      if (all && !pending) return;
      List<Post> list = all ? everyone : following;
      if (!all || !append) list.clear();
      Set<String> ids = new HashSet<>();
      for (Post p : list) ids.add(p.id);
      long oldest = all && append ? before : Long.MAX_VALUE;
      long next = 0;
      for (JsonElement e : j.getAsJsonArray("posts")) {
         JsonObject o = e.getAsJsonObject();
         long ts = o.get("ts").getAsLong();
         if (ts > 0 && ts < oldest) next = oldest = ts;
         String id = str(o, "id");
         if (id != null && !id.isEmpty() && ids.add(id)) list.add(post(o));
      }
      if (all) {
         reelList = null;
         before = next;
         pending = false;
         if (refreshQueued) {
            refreshQueued = false;
            requestFeed(false);
         }
      }
   }

   public static void profile(String uuid) {
      profileAsked.put(uuid, System.currentTimeMillis());
      JsonObject o = RelayClient.msg("g_profile");
      o.addProperty("uuid", uuid);
      send(o, null);
   }

   public static void follow(String uuid, boolean on) {
      GramClient.Profile p = profiles.get(uuid);
      if (p != null) {
         p.isFollowing = on;
         p.followers += on ? 1 : -1;
      }

      JsonObject o = RelayClient.msg("g_follow");
      o.addProperty("uuid", uuid);
      o.addProperty("on", on);
      send(o, null);
   }

   public static void like(GramClient.Post p, boolean on) {
      if (p.liked != on) {
         p.liked = on;
         p.likes += on ? 1 : -1;
      }

      JsonObject o = RelayClient.msg("g_like");
      o.addProperty("id", p.id);
      o.addProperty("on", on);
      send(o, null);
   }

   public static void comment(GramClient.Post p, String text) {
      JsonObject o = RelayClient.msg("g_comment");
      o.addProperty("id", p.id);
      o.addProperty("text", text);
      send(o, null);
   }

   public static void open(GramClient.Post p) {
      JsonObject o = RelayClient.msg("g_post_get");
      o.addProperty("id", p.id);
      send(o, null);
   }

   public static void delete(GramClient.Post p) {
      JsonObject o = RelayClient.msg("g_delete");
      o.addProperty("id", p.id);
      send(o, null);
      following.removeIf(x -> x.id.equals(p.id));
      reelList = null;
      everyone.removeIf(x -> x.id.equals(p.id));

      for (GramClient.Profile pr : profiles.values()) {
         pr.posts.removeIf(x -> x.id.equals(p.id));
      }
   }

   /** Report reasons in the order the Report sheet lists them (MODERATION.md, Phone protocol). */
   public record ReportReason(String id, String label) {}

   public static final List<ReportReason> REPORT_REASONS = List.of(
      new ReportReason("spam", "Spam"),
      new ReportReason("nudity", "Nudity or sexual content"),
      new ReportReason("hate", "Hate speech or symbols"),
      new ReportReason("harassment", "Bullying or harassment"),
      new ReportReason("violence", "Violence or threats"),
      new ReportReason("self_harm", "Suicide or self-harm"),
      new ReportReason("scam", "Scam or fraud"),
      new ReportReason("other", "Something else")
   );
   public static final int REPORT_NOTE_LIMIT = 200;

   /** Reports a post, or one of its comments when commentId is set. Returns false when nothing was sent. */
   public static boolean report(String postId, String commentId, String reason, String note) {
      JsonObject o = reportRequest(postId, commentId, reason, note);
      if (o == null) return false;
      if (send(o, null)) return true;
      Phone.get().notify("Instacraft", "Report not sent: no connection", null, "gram", null);
      return false;
   }

   static JsonObject reportRequest(String postId, String commentId, String reason, String note) {
      if (!reportId(postId) || commentId != null && !reportId(commentId)) return null;
      String value = "other";
      for (ReportReason r : REPORT_REASONS) {
         if (r.id().equals(reason)) value = r.id();
      }
      JsonObject o = RelayClient.msg("g_report");
      o.addProperty("id", postId);
      if (commentId != null) o.addProperty("cid", commentId);
      o.addProperty("reason", value);
      String text = note == null ? "" : note.strip();
      if (text.length() > REPORT_NOTE_LIMIT) {
         int end = Character.isHighSurrogate(text.charAt(REPORT_NOTE_LIMIT - 1)) ? REPORT_NOTE_LIMIT - 1 : REPORT_NOTE_LIMIT;
         text = text.substring(0, end);
      }
      if (!text.isEmpty()) o.addProperty("note", text);
      return o;
   }

   private static boolean reportId(String id) {
      return id != null && !id.isBlank() && id.length() <= 128;
   }

   static String reportResult(JsonObject j) {
      String item = str(j, "cid") != null ? "comment" : "post";
      return "already".equals(str(j, "status"))
         ? "You've already reported this " + item + "."
         : "Report received. A moderator will review this " + item + ".";
   }

   public static void search(String q) {
      JsonObject o = RelayClient.msg("g_search");
      o.addProperty("q", q);
      send(o, null);
   }

   public static void post(Path photo, String caption, boolean story) {
      if (Video.isVideo(photo)) {
         postVideo(photo, caption, story);
      } else {
         long session = RelayClient.get().sessionId();
         Images.WORKER.submit(() -> {
            try {
               byte[] jpg = Images.jpeg(Images.fit(Images.decode(MediaLimits.file(photo, MediaLimits.IMAGE_BYTES)), 720), 0.85F);
               Minecraft.getInstance().execute(() -> {
                  JsonObject o = RelayClient.msg("g_post");
                  o.addProperty("cap", caption == null ? "" : caption);
                  o.addProperty("story", story);
                  if (!RelayClient.get().sendForSession(session, o, jpg)) {
                     Phone.get().notify("Instacraft", "Not posted: no connection", null, "gram", null);
                  }
               });
            } catch (Exception var4) {
               System.err.println("[phone] gram post failed: " + var4);
            }
         });
      }
   }

   private static void postVideo(Path video, String caption, boolean story) {
      long session = RelayClient.get().sessionId();
      uploading = 0.05F;
      Images.WORKER.submit(() -> {
         try {
            byte[] jpg = Images.jpeg(Images.fit(Images.decode(Video.poster(video)), 720), 0.85F);
            long ms = Video.readDuration(video);
            Minecraft.getInstance().execute(() -> {
               if (!RelayClient.get().activeSession(session)) {
                  uploading = -1.0F;
                  Phone.get().notify("Instacraft", "Not posted: connection changed", null, "gram", null);
                  return;
               }
               MediaClient.upload(video, (id, err) -> {
                  uploading = -1.0F;
                  if (id == null || !RelayClient.get().activeSession(session)) {
                     Phone.get().notify("Instacraft", "Not posted: " + (err == null ? "no connection" : err), null, "gram", null);
                  } else {
                     JsonObject o = RelayClient.msg("g_post");
                     o.addProperty("cap", caption == null ? "" : caption);
                     o.addProperty("story", story);
                     o.addProperty("video", id);
                     o.addProperty("vms", ms);
                     if (!RelayClient.get().sendForSession(session, o, jpg))
                        Phone.get().notify("Instacraft", "Not posted: connection changed", null, "gram", null);
                  }
               });
            });
         } catch (Exception var6) {
            uploading = -1.0F;
            System.err.println("[phone] video post failed: " + var6);
         }
      });
   }

   private static List<GramClient.Post> reelList;

   public static List<GramClient.Post> reels() {
      if (reelList != null) return reelList;
      List<GramClient.Post> out = new ArrayList<>();

      for (GramClient.Post p : everyone) {
         if (p.video != null) {
            out.add(p);
         }
      }

      reelList = out;
      return out;
   }

   public static DynImage image(String id) { return image(id, false); }

   public static DynImage thumbnail(String id) { return image(id, true); }

   private static DynImage image(String id, boolean small) {
      DynImage img = IMAGES.get(id);
      if (img != null && img.ready()) return img;
      DynImage preview = thumbs.get(id);
      if (small && preview != null && preview.ready()) return preview;
      if (id == null || id.isBlank() || id.length() > 128 || !RelayClient.get().connected()) return preview;
      long now = System.nanoTime();
      // Expire old network requests, but never duplicate a job still decoding.
      asked.entrySet().removeIf(e -> {
         if (decoding.containsKey(e.getKey()) || now - e.getValue() <= IMAGE_RETRY_NS) return false;
         smallRequests.remove(e.getKey());
         return true;
      });
      Long sent = asked.get(id);
      if (sent == null) {
         if (asked.size() >= IMAGE_REQUEST_LIMIT) return preview;
         byte[] data = sources.get(id);
         if (data == null) {
            JsonObject o = RelayClient.msg("g_img");
            o.addProperty("id", id);
            if (!send(o, null)) return preview;
         }
         Long ticket = now;
         asked.putLast(id, ticket);
         if (small) smallRequests.add(id);
         else smallRequests.remove(id);
         if (data != null) decodeImage(id, data, ticket);
      } else if (!small) smallRequests.remove(id);
      return preview;
   }

   private static void decodeImage(String id, byte[] data, Long ticket) {
      if (decoding.putIfAbsent(id, ticket) != null) return;
      int session = imageSession;
      boolean small = smallRequests.contains(id);
      int size = small ? 256 : 720;
      try { THUMBNAILS.execute(() -> {
         Images.Pixels px = null;
         try {
            px = Images.pixels(Images.fit(Images.decode(data, size), size));
         } catch (Exception ignored) {
            // Keep the retry delay for invalid images.
         }
         Images.Pixels decoded = px;
         Minecraft.getInstance().execute(() -> {
            if (imageSession != session || !decoding.remove(id, ticket) || asked.get(id) != ticket) return;
            if (decoded == null) return;
            if (small) cacheThumb(id, decoded, data);
            else cacheImage(id, decoded);
         });
      }); } catch (java.util.concurrent.RejectedExecutionException busy) {
         decoding.remove(id, ticket);
         asked.remove(id, ticket);
         smallRequests.remove(id);
      }
   }

   public static void handle(JsonObject j, byte[] data, String type) {
      switch (type) {
         case "g_feed":
            receiveFeed(j);
            break;
         case "g_stories":
            stories.clear();

            for (JsonElement e : j.getAsJsonArray("users")) {
               JsonObject u = e.getAsJsonObject();
               GramClient.StoryUser s = new GramClient.StoryUser();
               s.uuid = str(u, "uuid");
               s.name = str(u, "name");

               for (JsonElement it : u.getAsJsonArray("items")) {
                  s.items.add(post(it.getAsJsonObject()));
               }

               stories.add(s);
            }
            break;
         case "g_profile": {
            GramClient.Profile p = new GramClient.Profile();
            p.uuid = str(j, "uuid");
            p.name = str(j, "name");
            p.followers = j.get("followers").getAsInt();
            p.following = j.get("following").getAsInt();
            p.isFollowing = j.get("isFollowing").getAsBoolean();
            p.followsYou = j.get("followsYou").getAsBoolean();

            for (JsonElement e : j.getAsJsonArray("posts")) {
               p.posts.add(post(e.getAsJsonObject()));
            }

            profiles.put(p.uuid, p);
            break;
         }
         case "g_post": {
            reelList = null;
            GramClient.Post p = post(j.getAsJsonObject("post"));
            JsonObject o = j.getAsJsonObject("post");
            if (o.has("allComments")) {
               p.all = new ArrayList<>();

               for (JsonElement e : o.getAsJsonArray("allComments")) {
                  JsonObject c = e.getAsJsonObject();
                  p.all.add(new String[]{str(c, "name"), str(c, "text"), str(c, "by"), str(c, "id")});
               }
            }

            for (List<GramClient.Post> l : List.of(following, everyone)) {
               for (int i = 0; i < l.size(); i++) {
                  if (l.get(i).id.equals(p.id)) {
                     l.set(i, p);
                  }
               }
            }

            for (GramClient.Profile pr : profiles.values()) {
               for (int ix = 0; ix < pr.posts.size(); ix++) {
                  if (pr.posts.get(ix).id.equals(p.id)) {
                     pr.posts.set(ix, p);
                  }
               }
            }
            break;
         }
         case "g_posted": {
            GramClient.Post p = post(j.getAsJsonObject("post"));
            justPosted = true;
            Phone.get().notify("Instacraft", p.story ? "Added to your story" : "Your post is up", null, "gram", null);
            if (pending) refreshQueued = true;
            refresh();
            break;
         }
         case "g_img":
            String id = str(j, "id");
            Long ticket = asked.get(id);
            if (ticket == null || data == null || data.length == 0) break;
            decodeImage(id, data, ticket);
            break;
         case "g_report_ok":
            Phone.get().notify("Instacraft", reportResult(j), null, "gram", null);
            break;
         case "g_search":
            List<String[]> r = new ArrayList<>();

            for (JsonElement e : j.getAsJsonArray("users")) {
               JsonObject u = e.getAsJsonObject();
               r.add(new String[]{str(u, "uuid"), str(u, "name")});
            }

            searchResults = r;
            break;
         case "g_note":
            String name = str(j, "name");
            String kind = String.valueOf(str(j, "kind"));

            String body = switch (kind) {
               case "like" -> name + " liked your post.";
               case "comment" -> name + " commented on your post.";
               default -> name + " started following you.";
            };
            UUID u = null;

            try {
               u = UUID.fromString(str(j, "from"));
            } catch (Exception var11) {
            }

            Phone.get().notify("Instacraft", body, u, "gram", () -> Phone.get().open("gram"));
      }
   }

   private static GramClient.Post post(JsonObject o) {
      GramClient.Post p = new GramClient.Post();
      p.id = str(o, "id");
      p.by = str(o, "by");
      p.name = str(o, "name");
      p.cap = str(o, "cap");
      p.ts = o.get("ts").getAsLong();
      p.story = o.get("story").getAsBoolean();
      p.likes = o.get("likes").getAsInt();
      p.liked = o.get("liked").getAsBoolean();
      p.comments = o.get("comments").getAsInt();
      p.video = str(o, "video");
      p.vms = o.has("vms") ? o.get("vms").getAsLong() : 0L;
      if (o.has("last")) {
         for (JsonElement e : o.getAsJsonArray("last")) {
            JsonObject c = e.getAsJsonObject();
            p.last.add(new String[]{str(c, "name"), str(c, "text")});
         }
      }

      GramClient.Post old = posts.get(p.id);
      if (old != null && p.all == null) {
         p.all = old.all;
      }

      posts.put(p.id, p);
      return p;
   }

   private static String str(JsonObject o, String k) {
      return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
   }

   public static void demo(String me, String myName, String other, String otherName) {
      following.clear();
      String[][] d = new String[][]{{other, otherName, "sunset over the base \ud83c\udf05"}, {me, myName, "first post!"}};
      long t = System.currentTimeMillis();

      for (int i = 0; i < d.length; i++) {
         GramClient.Post p = new GramClient.Post();
         p.id = "demo" + i + "-0000-0000";
         p.by = d[i][0];
         p.name = d[i][1];
         p.cap = d[i][2];
         p.ts = t - i * 3600000L;
         p.likes = 12 - i * 9;
         p.liked = i == 0;
         p.comments = 3 - i;
         p.last.add(new String[]{"Steve", "so good"});
         following.add(p);
         posts.put(p.id, p);
      }

      GramClient.StoryUser s = new GramClient.StoryUser();
      s.uuid = other;
      s.name = otherName;
      s.items.add(following.get(0));
      stories.clear();
      stories.add(s);
      GramClient.Profile pr = new GramClient.Profile();
      pr.uuid = me;
      pr.name = myName;
      pr.followers = 4;
      pr.following = 2;
      pr.posts.add(following.get(1));
      profiles.put(me, pr);
   }

   public static void demoImage(String id, Path file) {
      try {
         Images.Pixels px = Images.pixels(Images.decode(MediaLimits.file(file, MediaLimits.IMAGE_BYTES)));
         cacheImage(id, px);
      } catch (Exception var4) {
      }
   }

   public static final class Post {
      public String id;
      public String by;
      public String name;
      public String cap;
      public long ts;
      public boolean story;
      public boolean liked;
      public int likes;
      public int comments;
      public String video;
      public long vms;
      public List<String[]> last = new ArrayList<>();
      public List<String[]> all;
   }

   public static final class Profile {
      public String uuid;
      public String name;
      public int followers;
      public int following;
      public boolean isFollowing;
      public boolean followsYou;
      public List<GramClient.Post> posts = new ArrayList<>();
   }

   public static final class StoryUser {
      public String uuid;
      public String name;
      public List<GramClient.Post> items = new ArrayList<>();
   }
}
