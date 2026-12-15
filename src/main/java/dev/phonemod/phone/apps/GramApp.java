package dev.phonemod.phone.apps;

import com.google.gson.reflect.TypeToken;
import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.Sounds;
import dev.phonemod.phone.data.Json;
import dev.phonemod.phone.media.Avatars;
import dev.phonemod.phone.media.DynImage;
import dev.phonemod.phone.media.Images;
import dev.phonemod.phone.media.Photos;
import dev.phonemod.phone.media.Video;
import dev.phonemod.phone.net.GramClient;
import dev.phonemod.phone.net.MediaClient;
import dev.phonemod.phone.net.Net;
import dev.phonemod.phone.net.RelayClient;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.TextField;
import dev.phonemod.phone.ui.Theme;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

public final class GramApp extends BaseApp {
   private static final int RED = -53184;
   private static final int BLUE = -16738826;
   private static final int TAB = 44;
   private static final Identifier LOGO = Ids.of("textures/ui/instacraft_logo.png");
   private static final Identifier RING = Ids.of("textures/ui/story_ring.png");
   private GramApp.View view = GramApp.View.FEED;
   private boolean everyoneTab;
   private boolean explorePeople;
   private String profileOf;
   private GramClient.Post opened;
   private boolean postFromSaved;
   private Path picked;
   private boolean asStory;
   private final TextField caption = new TextField("Write a caption...");
   private final TextField comment = new TextField("Add a comment...");
   private final TextField searchField = new TextField("Search loaded posts");
   private List<GramClient.Post> localSearchResults = List.of();
   private boolean localSearchActive;
   private GramClient.StoryUser storyUser;
   private int storyIndex;
   private long storyAt;
   private long storyOpenAt;
   private final Set<String> seenStories = new HashSet<>();
   private long lastTap;
   private long heartAt;
   private String heartPost;
   private final Map<String, Long> likePop = new HashMap<>();
   private final Map<String, GramApp.Bookmark> saved = new LinkedHashMap<>();
   private boolean savedLoaded;
   private long tabAt;
   private Video.Player player;
   private String playerFor;
   private String wantVideo;
   private boolean feedSound;
   private int reel;
   private String reelAnchor;
   private List<GramClient.Post> reelSnapshot;
   private boolean resumeReel = true;
   private int pagesLeft = 3;
   private boolean advance;
   private float reelShown;
   private float reelDrag;
   private boolean reelDragging;
   private double reelPressY;
   private long refreshAt;
   private float tabSlide;
   private float underline;
   private float storySw;
   private boolean profileReels;
   private Video.Player preview;
   private static final Identifier MASK = Ids.of("textures/ui/crop_mask.png");
   private Path editPick;
   private float zoom = 1.0F;
   private float fx = 0.5F;
   private float fy = 0.5F;
   private float zoomShown = 1.0F;
   private float fxShown = 0.5F;
   private float fyShown = 0.5F;
   private boolean cropDrag;
   private boolean zoomDrag;
   private double dragX;
   private double dragY;
   private float dragFx;
   private float dragFy;
   private long editAt;
   private long savedAt;
   private int cropX;
   private int cropY;
   private int cropS;
   private int sliderX;
   private int sliderY;
   private int sliderW;
   private GramApp.ReportTarget report;
   private boolean reportSent;
   private long reportAt;

   public GramApp() {
      super("gram", "Instacraft");
      this.comment.onSubmit = t -> {
         if (this.opened != null && !t.isBlank()) {
            GramClient.comment(this.opened, t);
            this.comment.text = "";
         }
      };
      this.searchField.onSubmit = this::submitExploreSearch;
   }

   @Override
   public String description() {
      return "Share photos and videos with friends";
   }

   @Override
   public boolean typing() {
      return this.caption.focused || this.comment.focused || this.searchField.focused;
   }

   @Override
   public boolean lightStatusBar() {
      return this.view == GramApp.View.REELS || this.storyUser != null || Theme.dark();
   }

   @Override
   protected int pageDepth() {
      return switch (this.view) {
         case FEED, SEARCH, REELS, SAVED -> 0;
         case PICK, PROFILE -> 1;
         case CAPTION, POST, EDIT -> 2;
      };
   }

   @Override
   protected Object pageKey() {
      GramApp.View v = this.view != GramApp.View.SEARCH && this.view != GramApp.View.REELS ? this.view : GramApp.View.FEED;
      return v + ":" + this.profileOf + ":" + (this.opened == null ? "" : this.opened.id);
   }

   private boolean active;

   @Override
   public boolean takesAudioFocus() {
      return active && (view == View.REELS || player != null && player.playing() && !player.muted()
         || preview != null && preview.playing() && !preview.muted());
   }

   @Override
   public void onOpen() {
      this.active = true;
      this.resumeReel = true;
      this.loadBookmarks();
      this.pagesLeft = 3;
      this.advance = false;
      if (System.currentTimeMillis() - GramClient.feedAt > 15000L) {
         GramClient.refresh();
      }
   }

   @Override
   public void onClose() {
      this.active = false;
      this.report = null;
      this.captions.clear();
      this.advance = false;
      this.reelDragging = false;
      this.reelSnapshot = null;
      MediaClient.select(null);
      this.stopVideo();
      if (this.preview != null) {
         this.preview.close();
         this.preview = null;
      }
   }

   @Override
   public boolean back() {
      if (this.report != null) {
         this.closeReport();
         return true;
      } else if (this.storyUser != null) {
         this.storyUser = null;
         return true;
      } else {
         switch (this.view) {
            case SEARCH:
            case REELS:
            case PICK:
               this.tab(GramApp.View.FEED);
               return true;
            case SAVED:
               this.tab(GramApp.View.FEED);
               return true;
            case CAPTION:
               this.view = GramApp.View.PICK;
               return true;
            case PROFILE:
               this.view = GramApp.View.FEED;
               this.profileOf = null;
               return true;
            case POST:
               this.view = this.profileOf != null ? GramApp.View.PROFILE : this.postFromSaved ? GramApp.View.SAVED : GramApp.View.FEED;
               this.postFromSaved = false;
               this.opened = null;
               return true;
            case EDIT:
               this.view = GramApp.View.PROFILE;
               return true;
            default:
               return false;
         }
      }
   }

   private static String me() {
      return Net.me();
   }

   private static String relayProblem() {
      if (!RelayClient.get().connected()) {
         return "Not connected to the phone relay, so Instacraft can't load. Check Settings > Developer Options > Relay Address.";
      } else {
         return Net.welcomed && !Net.relayAtLeast("1.10.0")
            ? "This server's PhoneRelay plugin is out of date, so posts and profiles can't load. Update it to 1.10.2 or newer (and remove any older PhoneRelay jars from the plugins folder)."
            : null;
      }
   }

   private void tab(GramApp.View v) {
      if (this.view != v) {
         this.tabAt = System.currentTimeMillis();
         if (this.view == View.REELS) {
            this.stopVideo();
            this.reelDragging = false;
            this.reelDrag = 0;
         }
         if (v == View.REELS) this.resumeReel = true;
      }

      this.view = v;
      this.scroll = this.scrollTarget = 0.0F;
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      Phone phone = Phone.get();
      if (!this.active || phone.mode() == Phone.Mode.AWAY || phone.current() != this || !phone.inWorld()) return;
      if (GramClient.justPosted) {
         GramClient.justPosted = false;
         this.tab(GramApp.View.FEED);
      }

      this.wantVideo = null;
      // Keep the bounded current/next download across in-app tab changes.
      // onClose still cancels reel downloads and closes playback.
      this.background(g);
      switch (this.view) {
         case FEED:
            this.drawFeed(g);
            break;
         case SAVED:
            this.drawSaved(g);
            break;
         case SEARCH:
            this.drawExplore(g);
            break;
         case REELS:
            this.drawReels(g);
            break;
         case PICK:
            this.drawPick(g);
            break;
         case CAPTION:
            this.drawCaption(g);
            break;
         case PROFILE:
            this.drawProfile(g);
            break;
         case POST:
            this.drawPost(g);
            break;
         case EDIT:
            this.drawEdit(g);
      }

      if (this.view == GramApp.View.FEED || this.view == GramApp.View.SEARCH || this.view == GramApp.View.PROFILE || this.view == GramApp.View.REELS) {
         this.drawTabs(g);
      }

      if (this.storyUser != null) {
         this.drawStory(g);
      }

      if (this.report != null) {
         this.drawReport(g);
      }

      float t = (float)(System.currentTimeMillis() - this.tabAt) / 180.0F;
      if (t < 1.0F) {
         g.fill(0, 0, G.W, G.H, (int)((1.0F - t) * 255.0F) << 24 | (this.view == GramApp.View.REELS ? 0 : Theme.bg() & 16777215));
      }

      if (this.wantVideo == null) {
         this.stopVideo();
      }

      if (this.view != GramApp.View.CAPTION && this.preview != null) {
         this.preview.close();
         this.preview = null;
      }
   }

   private void drawTabs(G g) {
      int y = G.H - 44;
      boolean dark = this.view == GramApp.View.REELS;
      g.fill(0, y, G.W, 44, dark ? -16777216 : Theme.bg());
      g.hline(0, y, G.W, dark ? -14277082 : Theme.line());
      int w = G.W / 5;
      String[] icons = new String[]{"home", "search", "plus_square", "reels", null};
      int fg = dark ? -1 : Theme.text();

      for (int i = 0; i < 5; i++) {
         int cx = i * w + w / 2;

         boolean on = switch (i) {
            case 0 -> this.view == GramApp.View.FEED;
            case 1 -> this.view == GramApp.View.SEARCH;
            default -> false;
            case 3 -> this.view == GramApp.View.REELS;
            case 4 -> this.view == GramApp.View.PROFILE && me().equals(this.profileOf);
         };
         if (icons[i] != null) {
            int s = on ? 13 : 12;
            g.image(Ids.of("textures/ui/" + icons[i] + ".png"), cx - s / 2.0F, y + 8, s, s, 64, 64, on ? fg : fg & 16777215 | -1342177280);
         } else {
            if (on) {
               g.circle(cx, y + 14, 8, fg);
            }

            face(g, me(), "", cx - 7, y + 7, 14);
         }

         int idx = i;
         this.hit(i * w, y, w, 30, () -> {
            switch (idx) {
               case 0:
                  if (this.view == GramApp.View.FEED) {
                     this.scrollTarget = 0.0F;
                     GramClient.refresh();
                  }

                  this.tab(GramApp.View.FEED);
                  break;
               case 1:
                  this.tab(GramApp.View.SEARCH);
                  break;
               case 2:
                  this.tab(GramApp.View.PICK);
                  this.asStory = false;
                  break;
               case 3:
                  this.tab(GramApp.View.REELS);
                  // Preserve the selected post and any active transfer on return.
                  this.pagesLeft = 3;
                  break;
               default:
                  this.tabAt = System.currentTimeMillis();
                  this.openProfile(me());
            }
         });
      }
   }

   private void openProfile(String uuid) {
      this.profileOf = uuid;
      this.tab(GramApp.View.PROFILE);
      GramClient.profile(uuid);
   }

   private void submitExploreSearch(String query) {
      if (this.explorePeople) {
         GramClient.search(query);
      } else if (query == null || query.isBlank()) {
         this.localSearchResults = List.of();
         this.localSearchActive = false;
         this.scroll = this.scrollTarget = 0.0F;
      } else {
         this.localSearchResults = searchLoadedPosts(GramClient.everyone, query);
         this.localSearchActive = true;
         this.scroll = this.scrollTarget = 0.0F;
      }
   }

   private void openPost(GramClient.Post p) {
      this.postFromSaved = this.view == GramApp.View.SAVED;
      this.opened = p;
      this.view = GramApp.View.POST;
      this.scroll = this.scrollTarget = 0.0F;
      GramClient.open(p);
   }

   private static void bold(G g, String s, float x, float y, int c, float size) {
      g.text(s, x, y, c, size);
      g.text(s, x + 0.35F, y, c, size);
   }

   private static void face(G g, String uuid, String name, int x, int y, int size) {
      try {
         g.face(UUID.fromString(uuid), name, x, y, size);
      } catch (Exception var7) {
         g.circle(x + size / 2, y + size / 2, size / 2, -7434605);
      }
   }

   private GramClient.StoryUser storyOf(String uuid) {
      for (GramClient.StoryUser s : GramClient.stories) {
         if (s.uuid.equals(uuid)) {
            return s;
         }
      }

      return null;
   }

   private void ringedFace(G g, String uuid, String name, int x, int y, int size) {
      if (this.storyOf(uuid) != null) {
         int r = size + 6;
         if (this.seenStories.contains(uuid)) {
            g.circle(x + size / 2, y + size / 2, r / 2, Theme.line());
         } else {
            g.image(RING, x - 3, y - 3, r, r, 128, 128);
         }

         g.circle(x + size / 2, y + size / 2, size / 2 + 1, Theme.bg());
      }

      face(g, uuid, name, x, y, size);
   }

   private static void spinner(G g, int cx, int cy) {
      long t = System.currentTimeMillis();

      for (int i = 0; i < 8; i++) {
         double a = i * Math.PI / 4.0;
         long k = ((i - t / 90L) % 8L + 8L) % 8L;
         int al = (int)(40.0 + 215L * k / 7.0);
         g.fill((int)Math.round(cx + Math.sin(a) * 5.0), (int)Math.round(cy - Math.cos(a) * 5.0), 2, 2, al << 24 | Theme.sub() & 16777215);
      }
   }

   private void drawFeed(G g) {
      int top = 42;
      this.viewTop = top;
      this.viewBottom = G.H - 44;
      List<GramClient.Post> list = this.everyoneTab ? GramClient.everyone : GramClient.following;
      if (this.scroll < -28.0F && System.currentTimeMillis() - this.refreshAt > 1500L) {
         this.refreshAt = System.currentTimeMillis();
         GramClient.refresh();
      }

      int y = top - (int)this.scroll;
      g.clip(0, top, G.W, this.viewBottom - top);
      if (this.scroll < -2.0F || System.currentTimeMillis() - this.refreshAt < 700L) {
         spinner(g, G.W / 2, top + 10);
      }

      y = this.drawStories(g, y);
      if (GramClient.uploading >= 0.0F) {
         g.text("Posting...", 10.0F, y + 2, Theme.sub(), 0.55F);
         float sh = (float)(System.currentTimeMillis() % 1200L) / 1200.0F;
         g.round(10, y + 11, G.W - 20, 2, 1, Theme.line());
         g.round(10 + Math.round((G.W - 60) * sh), y + 11, 40, 2, 1, -16738826);
         y += 18;
      }

      int sw = G.W - 24;
      g.round(12, y + 2, sw, 14, 7, Theme.field());
      this.tabSlide = this.tabSlide + ((this.everyoneTab ? 1.0F : 0.0F) - this.tabSlide) * 0.3F;
      g.round(Math.round(13.0F + this.tabSlide * (sw / 2.0F - 1.0F)), y + 3, sw / 2 - 1, 12, 6, Theme.dark() ? -12040118 : -1);
      g.center("Following", 12.0F + sw / 4.0F, y + 6, Theme.text(), 0.5F);
      g.center("For You", 12.0F + sw * 3 / 4.0F, y + 6, Theme.text(), 0.5F);
      this.hit(12, Math.max(y + 2, top), sw / 2, 14, () -> this.everyoneTab = false);
      this.hit(12 + sw / 2, Math.max(y + 2, top), sw / 2, 14, () -> this.everyoneTab = true);
      y += 20;
      String problem = relayProblem();
      if (problem != null) {
         g.round(10, y, G.W - 20, 40, 10, Theme.dark() ? -12965346 : -2843);
         List<String> ls = g.wrap(problem, G.W - 36, 0.5F);

         for (int i = 0; i < ls.size() && i < 4; i++) {
            g.text(ls.get(i), 18.0F, y + 6 + i * 8, Theme.dark() ? -15750 : -7714048, 0.5F);
         }

         y += 46;
      }

      if (list.isEmpty()) {
         g.center(this.everyoneTab ? "Nothing posted yet" : "Welcome to Instacraft", G.W / 2.0F, y + 30, Theme.text(), 0.75F);
         if (!this.everyoneTab) {
            g.center("Follow people to see their photos and videos.", G.W / 2.0F, y + 44, Theme.sub(), 0.5F);
            this.button(g, "See posts from everyone", G.W / 2 - 55, y + 58, 110, 16, -16738826, -1, () -> this.everyoneTab = true);
         }
      }

      String best = null;
      float bestD = Float.MAX_VALUE;
      int yy = y;

      for (GramClient.Post p : list) {
         if (yy >= viewBottom) break;
         int h = this.cardHeight(g, p);
         if (p.video != null) {
            float c = yy + 26 + G.W / 2.0F;
            float d = Math.abs(c - (top + this.viewBottom) / 2.0F);
            if (d < bestD && c > top && c < this.viewBottom) {
               bestD = d;
               best = p.id;
            }
         }

         yy += h;
      }

      for (GramClient.Post p : list) {
         y = this.drawPostCard(g, p, y, false, p.id.equals(best), this.feedSound);
      }

      this.contentHeight = y + (int)this.scroll - top + 10;
      g.unclip();
      g.fill(0, 0, G.W, top, Theme.bg());
      g.image(LOGO, 10.0F, 21.0F, 72.0F, 16.0F, 512, 115, Theme.text());
      g.image(Ids.of("textures/ui/bookmark.png"), G.W - 42, 23.0F, 13.0F, 13.0F, 64, 64, Theme.text());
      g.image(Ids.of("textures/ui/send.png"), G.W - 21, 23.0F, 13.0F, 13.0F, 64, 64, Theme.text());
      this.hit(G.W - 48, 18, 22, 22, () -> this.tab(GramApp.View.SAVED));
      this.hit(G.W - 26, 18, 26, 22, () -> Phone.get().open("messages"));
      g.hline(0, top - 1, G.W, Theme.line());
   }

   private void drawSaved(G g) {
      List<GramClient.Post> list = this.savedPosts();
      int top = 40;
      this.viewTop = top;
      this.viewBottom = G.H - 10;
      int y = top - (int)this.scroll;
      g.clip(0, top, G.W, this.viewBottom - top);
      if (list.isEmpty()) {
         g.center("No saved posts", G.W / 2.0F, top + 44, Theme.sub(), 0.8F);
         g.center("Bookmark a post to keep it here.", G.W / 2.0F, top + 57, Theme.sub(), 0.5F);
      }

      String best = null;
      float bestDistance = Float.MAX_VALUE;
      for (GramClient.Post post : list) {
         if (y >= viewBottom) break;
         int h = this.cardHeight(g, post);
         if (post.video != null) {
            float center = y + 26 + G.W / 2.0F;
            float distance = Math.abs(center - (top + this.viewBottom) / 2.0F);
            if (distance < bestDistance && center > top && center < this.viewBottom) {
               bestDistance = distance;
               best = post.id;
            }
         }
         y += h;
      }

      y = top - (int)this.scroll;
      for (GramClient.Post post : list) {
         y = this.drawPostCard(g, post, y, false, post.id.equals(best), true);
      }

      this.contentHeight = y + (int)this.scroll - top + 10;
      g.unclip();
      g.fill(0, 0, G.W, top, Theme.bg());
      g.text("<", 8.0F, 22.0F, Theme.text(), 1.1F);
      this.hit(0, 18, 30, 20, this::back);
      g.center("Saved", G.W / 2.0F, 24.0F, Theme.text(), 0.8F);
      g.right(String.valueOf(list.size()), G.W - 10, 23.0F, Theme.sub(), 0.55F);
   }

   private void loadBookmarks() {
      if (this.savedLoaded) return;
      this.savedLoaded = true;
      List<GramApp.Bookmark> stored = Json.read(
         Json.dir().resolve(dev.phonemod.phone.data.Settings.get().relayFile("gram-bookmarks", ".json")), (new TypeToken<List<GramApp.Bookmark>>() {}).getType(), new ArrayList<>()
      );
      for (GramApp.Bookmark bookmark : stored) {
         if (bookmark != null && bookmark.id != null && !bookmark.id.isBlank() && bookmark.id.length() <= 128) {
            this.saved.putIfAbsent(bookmark.id, new GramApp.Bookmark(bookmark.toPost()));
            if (this.saved.size() == MAX_BOOKMARKS) break;
         }
      }
   }

   private List<GramClient.Post> savedPosts() {
      this.loadBookmarks();
      List<GramClient.Post> posts = new ArrayList<>(this.saved.size());
      for (GramApp.Bookmark bookmark : this.saved.values()) {
         GramClient.Post post = GramClient.posts.get(bookmark.id);
         posts.add(post == null ? bookmark.toPost() : post);
      }
      return posts;
   }

   private void toggleBookmark(GramClient.Post post) {
      this.loadBookmarks();
      if (post.id == null || post.id.isBlank() || post.id.length() > 128) return;
      if (this.saved.remove(post.id) == null) {
         if (this.saved.size() >= MAX_BOOKMARKS) {
            Phone.get().notify("Instacraft", "Saved posts limit reached", null, "gram", null);
            return;
         }
         this.saved.put(post.id, new GramApp.Bookmark(post));
      }
      Json.writeAsync(Json.dir().resolve(dev.phonemod.phone.data.Settings.get().relayFile("gram-bookmarks", ".json")), new ArrayList<>(this.saved.values()));
   }

   private static final int MAX_BOOKMARKS = 200;

   static final class Bookmark {
      public String id;
      public String by;
      public String name;
      public String cap;
      public String video;
      public long ts;
      public long vms;
      public int likes;
      public int comments;
      public boolean liked;

      public Bookmark() {}

      Bookmark(GramClient.Post post) {
         this.id = limited(post.id, 128);
         this.by = limited(post.by, 64);
         this.name = limited(post.name, 64);
         this.cap = limited(post.cap, 512);
         this.video = limited(post.video, 128);
         this.ts = post.ts;
         this.vms = post.vms;
         this.likes = post.likes;
         this.comments = post.comments;
         this.liked = post.liked;
      }

      GramClient.Post toPost() {
         GramClient.Post post = new GramClient.Post();
         post.id = this.id;
         post.by = this.by;
         post.name = this.name;
         post.cap = this.cap;
         post.video = this.video;
         post.ts = this.ts;
         post.vms = this.vms;
         post.likes = this.likes;
         post.comments = this.comments;
         post.liked = this.liked;
         return post;
      }

      private static String limited(String value, int max) {
         if (value == null) return null;
         int count = value.codePointCount(0, value.length());
         return count <= max ? value : value.substring(0, value.offsetByCodePoints(0, max));
      }
   }

   private int drawStories(G g, int y) {
      int x = 8;
      GramClient.StoryUser mine = this.storyOf(me());
      this.storyBubble(g, x, y + 4, me(), "Your story", mine != null, false, true);
      this.hit(x, Math.max(y + 4, this.viewTop), 36, 44, () -> {
         if (this.storyOf(me()) != null) {
            this.openStory(this.storyOf(me()));
         } else {
            this.tab(GramApp.View.PICK);
            this.asStory = true;
         }
      });
      x += 44;

      for (GramClient.StoryUser s : GramClient.stories) {
         if (!s.uuid.equals(me())) {
            this.storyBubble(g, x, y + 4, s.uuid, s.name, true, this.seenStories.contains(s.uuid), false);
            this.hit(x, Math.max(y + 4, this.viewTop), 36, 44, () -> this.openStory(s));
            x += 44;
            if (x > G.W) {
               break;
            }
         }
      }

      g.hline(0, y + 50, G.W, Theme.line());
      return y + 52;
   }

   private void storyBubble(G g, int x, int y, String uuid, String name, boolean ring, boolean seen, boolean mine) {
      int size = 30;
      int cx = x + 18;
      int cy = y + 17;
      if (ring) {
         if (seen) {
            g.circle(cx, cy, size / 2 + 3, Theme.line());
         } else {
            g.image(RING, cx - size / 2.0F - 3.0F, cy - size / 2.0F - 3.0F, size + 6, size + 6, 128, 128);
         }

         g.circle(cx, cy, size / 2 + 1, Theme.bg());
      }

      face(g, uuid, name, cx - size / 2, cy - size / 2, size);
      if (mine && !ring) {
         g.circle(cx + 11, cy + 11, 6, Theme.bg());
         g.circle(cx + 11, cy + 11, 5, -16738826);
         g.center("+", cx + 11, cy + 8, -1, 0.55F);
      }

      g.center(g.ellipsize(name, 40, 0.42F), cx, y + 37, Theme.text(), 0.42F);
   }

   private record Caption(String name, String text, int width, List<String> lines) {}
   private final java.util.WeakHashMap<GramClient.Post, Caption> captions = new java.util.WeakHashMap<>();

   private List<String> caption(G g, GramClient.Post post) {
      Caption cached = captions.get(post);
      if (cached == null || cached.name != post.name || cached.text != post.cap || cached.width != G.W) {
         cached = new Caption(post.name, post.cap, G.W, g.wrap(post.name + "  " + post.cap, G.W - 18, 0.6F));
         captions.put(post, cached);
      }
      return cached.lines;
   }

   private int cardHeight(G g, GramClient.Post p) {
      int h = 26 + G.W + 22 + 10;
      if (p.cap != null && !p.cap.isEmpty()) {
         h += caption(g, p).size() * 9;
      }

      if (p.comments > 2) {
         h += 9;
      }

      h += p.last.size() * 9 + 9;
      return h + 8;
   }

   private int drawPostCard(G g, GramClient.Post p, int y, boolean full, boolean playHere, boolean sound) {
      if (!full) {
         int height = cardHeight(g, p);
         if (!visible(y, height)) return y + height;
      }
      if (this.visible(y, 26)) {
         this.ringedFace(g, p.by, p.name, 9, y + 5, 17);
         bold(g, p.name, 32.0F, y + 7, Theme.text(), 0.62F);
         dev.phonemod.phone.net.Roles.draw(g, p.by, 32 + g.width(p.name, 0.62F, true), y + 7, 0.62F, G.W - 32);
         if (p.video != null) {
            g.text("Original audio", 32.0F, y + 15, Theme.sub(), 0.42F);
         }

         this.listHit(0, y, G.W / 2, 26, () -> this.openProfile(p.by));
         g.right("•••", G.W - 10, y + 9, Theme.text(), 0.55F);
         if (p.by.equals(me())) {
            this.listHit(G.W - 30, y, 30, 26, () -> {
               GramClient.delete(p);
               Phone.get().notify("Instacraft", "Post deleted", null, "gram", null);
               if (this.view == GramApp.View.POST) {
                  this.back();
               }
            });
         } else if (canReport(p.by)) {
            this.listHit(G.W - 30, y, 30, 26, () -> this.openReport(p.id, null));
         }
      }

      y += 26;
      int ph = G.W;
      if (this.visible(y, ph)) {
         boolean drewVideo = false;
         if (p.video != null && playHere) {
            Video.Player pl = this.videoFor(p, sound);
            if (pl != null && pl.image() != null) {
               pl.draw(g, 0.0F, y, G.W, ph, true);
               drewVideo = true;
            }
         }

         if (!drewVideo) {
            DynImage img = GramClient.image(p.id);
            if (img != null) {
               g.cover(img.id, 0, y, G.W, ph, img.width(), img.height());
            } else {
               g.fill(0, y, G.W, ph, Theme.bg2());
            }
         }

         if (p.video != null) {
            g.image(Ids.of("textures/ui/reels.png"), G.W - 16, y + 6, 10.0F, 10.0F, 64, 64, -1);
            g.circle(G.W - 12, y + ph - 12, 7, -2013265920);
            g.image(Ids.of(sound ? "textures/ui/speaker.png" : "textures/ui/muted.png"), G.W - 16, y + ph - 16, 8.0F, 8.0F, 64, 64, -1);
            if (playHere && !drewVideo) {
               spinner(g, G.W / 2, y + ph / 2);
            }
         }

         this.heartBurst(g, p, y, ph);
         this.listHit(0, y, G.W, ph, () -> {
            long now = System.currentTimeMillis();
            if (now - this.lastTap < 320L) {
               if (!p.liked) {
                  this.like(p, true);
               }

               this.heartPost = p.id;
               this.heartAt = now;
               this.lastTap = 0L;
            } else {
               this.lastTap = now;
               if (p.video != null) {
                  if (this.view == GramApp.View.FEED) {
                     this.feedSound = !this.feedSound;
                     if (this.player != null) {
                        this.player.setMuted(!this.feedSound);
                     }
                  } else if (this.player != null) {
                     this.player.toggle();
                  }
               }
            }
         });
      }

      y += ph;
      if (this.visible(y, 22)) {
         float hs = 13.0F * this.likeScale(p.id);
         g.image(
            Ids.of(p.liked ? "textures/ui/heart.png" : "textures/ui/heart_line.png"),
            15.5F - hs / 2.0F,
            y + 11 - hs / 2.0F,
            hs,
            hs,
            64,
            64,
            p.liked ? -53184 : Theme.text()
         );
         this.listHit(4, y, 22, 22, () -> this.like(p, !p.liked));
         g.image(Ids.of("textures/ui/comment.png"), 31.0F, y + 5, 13.0F, 13.0F, 64, 64, Theme.text());
         this.listHit(26, y, 22, 22, () -> this.openPost(p));
         g.image(Ids.of("textures/ui/send.png"), 53.0F, y + 5, 13.0F, 13.0F, 64, 64, Theme.text());
         this.listHit(48, y, 22, 22, () -> Phone.get().open("messages"));
         this.loadBookmarks();
         boolean sv = this.saved.containsKey(p.id);
         g.image(Ids.of("textures/ui/bookmark.png"), G.W - 22, y + 5, 12.0F, 12.0F, 64, 64, Theme.text());
         if (sv) {
            g.fill(G.W - 19, y + 7, 6, 7, Theme.text());
         }

         this.listHit(G.W - 28, y, 26, 22, () -> {
            this.toggleBookmark(p);
            Sounds.play(Sounds.TAP, 1.3F, 0.3F);
         });
      }

      y += 22;
      if (this.visible(y, 10) && p.likes > 0) {
         bold(g, p.likes + (p.likes == 1 ? " like" : " likes"), 9.0F, y, Theme.text(), 0.6F);
      }

      y += 10;
      if (p.cap != null && !p.cap.isEmpty()) {
         List<String> lines = caption(g, p);

         for (int i = 0; i < lines.size(); i++) {
            if (this.visible(y, 9)) {
               String l = lines.get(i);
               if (i == 0 && l.startsWith(p.name)) {
                  bold(g, p.name, 9.0F, y, Theme.text(), 0.6F);
                  g.text(l.substring(p.name.length()), 9.4F + g.width(p.name, 0.6F, false), y, Theme.text(), 0.6F);
               } else {
                  g.text(l, 9.0F, y, Theme.text(), 0.6F);
               }
            }

            y += 9;
         }
      }

      if (!full) {
         if (p.comments > 2) {
            if (this.visible(y, 9)) {
               g.text("View all " + p.comments + " comments", 9.0F, y, Theme.sub(), 0.55F);
               int top = Math.max(y, this.viewTop);
               this.hit(0, top, G.W, Math.min(y + 9, this.viewBottom) - top, () -> this.openPost(p));
            }
            y += 9;
         }

         for (String[] c : p.last) {
            if (this.visible(y, 9)) {
               float nw = g.width(c[0], 0.55F, false);
               bold(g, c[0], 9.0F, y, Theme.text(), 0.55F);
               g.text(g.ellipsize(c[1], G.W - 30 - Math.round(nw), 0.55F), 13.0F + nw, y, Theme.text(), 0.55F);
            }

            y += 9;
         }
      }

      if (this.visible(y, 9)) {
         g.text(longAgo(p.ts), 9.0F, y + 1, Theme.sub(), 0.42F);
      }

      y += 9;
      return y + 8;
   }

   private void like(GramClient.Post p, boolean on) {
      GramClient.like(p, on);
      if (on) {
         this.likePop.put(p.id, System.currentTimeMillis());
      }

      Sounds.play(Sounds.TAP, on ? 1.4F : 1.1F, 0.3F);
   }

   private float likeScale(String id) {
      Long t0 = this.likePop.get(id);
      if (t0 == null) {
         return 1.0F;
      } else {
         float t = (float)(System.currentTimeMillis() - t0) / 350.0F;
         return t >= 1.0F ? 1.0F : 1.0F + 0.4F * (float)Math.sin(t * Math.PI) * (1.0F - t * 0.5F);
      }
   }

   private void heartBurst(G g, GramClient.Post p, int y, int ph) {
      if (p.id.equals(this.heartPost)) {
         float t = (float)(System.currentTimeMillis() - this.heartAt) / 800.0F;
         if (!(t >= 1.0F)) {
            float s = t < 0.2F ? t / 0.2F * 1.25F : (t < 0.35F ? 1.25F - (t - 0.2F) / 0.15F * 0.25F : 1.0F);
            int a = t > 0.7F ? Math.round((1.0F - (t - 0.7F) / 0.3F) * 255.0F) : 255;
            float sz = 56.0F * s;
            float lift = t > 0.7F ? (t - 0.7F) / 0.3F * 18.0F : 0.0F;
            g.image(Ids.of("textures/ui/heart.png"), G.W / 2.0F - sz / 2.0F, y + ph / 2.0F - sz / 2.0F - lift, sz, sz, 64, 64, a << 24 | 16777215);
         }
      }
   }

   private static String longAgo(long ts) {
      long s = Math.max(0L, (System.currentTimeMillis() - ts) / 1000L);
      if (s < 60L) {
         return "JUST NOW";
      } else if (s < 3600L) {
         long m = s / 60L;
         return m + (m == 1L ? " MINUTE AGO" : " MINUTES AGO");
      } else if (s < 86400L) {
         long h = s / 3600L;
         return h + (h == 1L ? " HOUR AGO" : " HOURS AGO");
      } else {
         long d = s / 86400L;
         return d + (d == 1L ? " DAY AGO" : " DAYS AGO");
      }
   }

   private static String shortAgo(long ts) {
      long s = Math.max(0L, (System.currentTimeMillis() - ts) / 1000L);
      if (s < 60L) {
         return "now";
      } else if (s < 3600L) {
         return s / 60L + "m";
      } else {
         return s < 86400L ? s / 3600L + "h" : s / 86400L + "d";
      }
   }

   private Video.Player videoFor(GramClient.Post p, boolean sound) {
      this.wantVideo = p.id;
      if (this.player == null || !p.id.equals(this.playerFor)) {
         this.stopVideo();
         Path file = MediaClient.get(p.video);
         if (file == null) return null;
         this.player = new Video.Player(file, true);
         this.player.loop = true;
         this.playerFor = p.id;
      }
      this.player.setMuted(!sound);
      this.player.update();
      return this.player;
   }

   private void stopVideo() {
      if (this.player != null) {
         this.player.close();
         this.player = null;
         this.playerFor = null;
      }
   }

   private void moveReel(int delta) {
      int last = GramClient.reels().size() - 1;
      this.advance = delta > 0 && this.reel == last;
      int next = reelIndex(GramClient.reels().size(), this.reel, delta);
      if (next != this.reel) this.stopVideo();
      this.reel = next;
      List<GramClient.Post> items = GramClient.reels();
      this.reelAnchor = items.isEmpty() ? null : items.get(next).id;
      this.pagesLeft = 3;
   }

   public static int reelIndex(int size, int current, int delta) {
      return Math.clamp(current + delta, 0, Math.max(0, size - 1));
   }

   public int testBookmarkRowY() {
      for (BaseApp.Hit hit : this.hits) {
         if (hit.x() == G.W - 28 && hit.w() == 26 && hit.h() == 22) return hit.y() + hit.h() / 2;
      }
      return -1;
   }

   public void testReloadBookmarks() {
      this.saved.clear();
      this.savedLoaded = false;
      this.loadBookmarks();
   }

   private void drawReels(G g) {
      List<GramClient.Post> reels = GramClient.reels();
      g.fill(0, 0, G.W, G.H, -16777216);
      this.viewTop = 0;
      this.viewBottom = G.H - 44;
      this.contentHeight = 0;
      int h = G.H - 44;
      boolean viewing = this.storyUser == null;
      if (this.reelSnapshot != reels) {
         int restored = ReelNavigation.restore(reels, p -> p.id, this.reelAnchor, this.reel);
         if (this.reel != restored) this.resumeReel = true;
         this.reel = restored;
         this.reelSnapshot = reels;
      }
      this.reel = Math.clamp(this.reel, 0, Math.max(0, reels.size() - 1));
      if (this.advance && this.reel + 1 < reels.size()) {
         this.reel++;
         this.advance = false;
      }
      if (viewing && this.reel + 2 >= reels.size() && this.pagesLeft > 0 && RelayClient.get().connected()
         && GramClient.loadOlder()) this.pagesLeft--;
      if (reels.isEmpty()) {
         if (GramClient.loadingFeed()) spinner(g, G.W / 2, G.H / 2);
         else {
            g.center("No reels yet", G.W / 2.0F, G.H / 2.0F - 10.0F, -1, 0.8F);
            g.center(this.pagesLeft == 0 ? "Scroll to look further back." : "Record a video with the Camera and post it.", G.W / 2.0F, G.H / 2.0F + 4.0F, -1426063361, 0.5F);
         }
      }

      if (!reels.isEmpty()) this.reelAnchor = reels.get(this.reel).id;
      if (viewing && !reels.isEmpty()) {
         String media = reels.get(this.reel).video;
         if (this.resumeReel) MediaClient.resumeReel(media);
         else MediaClient.select(media);
      }
      float goal = this.reel * h - (this.reelDragging ? this.reelDrag : 0.0F);
      if (viewing && this.resumeReel && !reels.isEmpty()) {
         this.reelShown = goal;
         this.resumeReel = false;
      }
      this.reelShown = this.reelShown + (goal - this.reelShown) * (this.reelDragging ? 0.7F : 0.25F);
      if (Math.abs(goal - this.reelShown) < 0.3F) {
         this.reelShown = goal;
      }

      int first = Math.max(0, (int)(this.reelShown / h) - 1);
      for (int i = first; i < reels.size() && i <= first + 3; i++) {
         float y = i * h - this.reelShown;
         if (y < h && y > -h) {
            GramClient.Post p = reels.get(i);
            boolean cur = viewing && i == this.reel && Math.abs(y) < h * 0.5F;
            boolean drew = false;
            if (cur) {
               Video.Player pl = this.videoFor(p, true);
               if (pl != null && !pl.failed && pl.image() != null) {
                  if (pl.playing() && !this.reelDragging && i + 1 < reels.size()) {
                     MediaClient.preload(reels.get(i + 1).video);
                  }
                  pl.draw(g, 0.0F, y, G.W, h, true);
                  drew = true;
               }
            }

            if (!drew) {
               DynImage img = GramClient.thumbnail(p.id);
               if (img != null) {
                  g.cover(img.id, 0, Math.round(y), G.W, h, img.width(), img.height());
               }

               if (cur) {
                  int mid = Math.round(y + h / 2.0F);
                  String error = this.player != null && this.player.failed ? "Cannot play" : MediaClient.problem(p.video);
                  if (error == null) {
                     spinner(g, G.W / 2, mid);
                     float fraction = MediaClient.progress(p.video);
                     String label = this.player != null ? "Opening…" : fraction == 0 ? "Loading…" : Math.round(fraction * 100) + "%";
                     g.center(label, G.W / 2F, mid + 16, -1, 0.65F);
                  } else {
                     g.center(error, G.W / 2F, mid - 22, -1, 0.75F);
                     this.button(g, "Retry", G.W / 2 - 30, mid + 7, 60, 22, -16738826, -1, () -> {
                        MediaClient.retry(p.video, this.player != null && this.player.failed);
                        this.stopVideo();
                     });
                  }
               }
            }

            for (int k = 0; k < 40; k += 4) {
               g.fill(0, Math.round(y + h - 40.0F + k), G.W, 4, (int)(k * 3.5F) << 24);
            }

            int by = Math.round(y + h - 34.0F);
            face(g, p.by, p.name, 10, by, 16);
            bold(g, p.name, 31.0F, by + 4, -1, 0.62F);
            if (p.cap != null) {
               g.text(g.ellipsize(p.cap, G.W - 60, 0.55F), 10.0F, by + 21, -1, 0.55F);
            }

            int rx = G.W - 18;
            int ry = Math.round(y + h - 120.0F);
            float hs = 15.0F * this.likeScale(p.id);
            g.image(
               Ids.of(p.liked ? "textures/ui/heart.png" : "textures/ui/heart_line.png"), rx - hs / 2.0F, ry - hs / 2.0F, hs, hs, 64, 64, p.liked ? -53184 : -1
            );
            g.center(String.valueOf(p.likes), rx, ry + 10, -1, 0.45F);
            this.hit(rx - 12, ry - 12, 24, 30, () -> this.like(p, !p.liked));
            g.image(Ids.of("textures/ui/comment.png"), rx - 7, ry + 24, 14.0F, 14.0F, 64, 64, -1);
            g.center(String.valueOf(p.comments), rx, ry + 41, -1, 0.45F);
            this.hit(rx - 12, ry + 20, 24, 30, () -> this.openPost(p));
            g.image(Ids.of("textures/ui/send.png"), rx - 7, ry + 56, 14.0F, 14.0F, 64, 64, -1);
            this.heartBurst(g, p, Math.round(y), h);
            if (cur && this.player != null && !this.player.failed && this.player.ready) {
               if (!this.player.playing()) {
                  g.circle(G.W / 2, Math.round(y + h / 2.0F), 16, 1711276032);
                  MusicApp.playIcon(g, G.W / 2 + 2, Math.round(y + h / 2.0F), 8, -1, true);
               }

               float f = this.player.durationMs() == 0L ? 0.0F : (float)this.player.position() / (float)this.player.durationMs();
               g.fill(0, Math.round(y + h - 1.0F), Math.round(G.W * f), 1, -855638017);
            }
         }
      }

      bold(g, "Reels", 12.0F, 23.0F, -1, 1.0F);
   }

   private void drawPost(G g) {
      GramClient.Post p = GramClient.posts.getOrDefault(this.opened.id, this.opened);
      this.opened = p;
      int top = 40;
      this.viewTop = top;
      this.viewBottom = G.H - 44;
      int y = top - (int)this.scroll;
      g.clip(0, top, G.W, this.viewBottom - top);
      y = this.drawPostCard(g, p, y, true, true, true);
      g.hline(0, y, G.W, Theme.line());
      y += 6;
      if (p.all == null) {
         spinner(g, G.W / 2, y + 8);
      } else if (p.all.isEmpty()) {
         g.center("No comments yet", G.W / 2.0F, y + 4, Theme.text(), 0.65F);
         g.center("Start the conversation.", G.W / 2.0F, y + 15, Theme.sub(), 0.5F);
      } else {
         for (String[] c : p.all) {
            List<String> lines = g.wrap(c[1], G.W - 44, 0.55F);
            if (this.visible(y, 12 + lines.size() * 9)) {
               face(g, c[2], c[0], 9, y, 15);
               bold(g, c[0], 30.0F, y, Theme.text(), 0.55F);
               String cid = c.length > 3 ? c[3] : null;
               if (cid != null && canReport(c[2])) {
                  g.right("•••", G.W - 10, y, Theme.sub(), 0.45F);
                  this.listHit(G.W - 30, y - 3, 30, 12, () -> this.openReport(p.id, cid));
               }

               for (int i = 0; i < lines.size(); i++) {
                  g.text(lines.get(i), 30.0F, y + 9 + i * 9, Theme.text(), 0.55F);
               }
            }

            y += 14 + lines.size() * 9;
         }
      }

      this.contentHeight = y + (int)this.scroll - top + 10;
      g.unclip();
      g.fill(0, 0, G.W, top, Theme.bg());
      g.text("<", 8.0F, 22.0F, Theme.text(), 1.1F);
      this.hit(0, 18, 30, 20, this::back);
      g.center(p.video != null ? "Reel" : "Post", G.W / 2.0F, 24.0F, Theme.text(), 0.75F);
      int by = G.H - 44;
      g.fill(0, by, G.W, 44, Theme.bg());
      g.hline(0, by, G.W, Theme.line());
      face(g, me(), "", 8, by + 7, 15);
      this.comment.render(g, 28, by + 5, G.W - 66, 18, 0.62F);
      g.right("Post", G.W - 10, by + 10, this.comment.text.isBlank() ? -2013227530 : -16738826, 0.65F);
      this.hit(G.W - 36, by, 36, 30, () -> this.comment.onSubmit.accept(this.comment.text.trim()));
   }

   private void drawProfile(G g) {
      GramClient.Profile pr = GramClient.profiles.get(this.profileOf);
      boolean mine = me().equals(this.profileOf);
      int top = 40;
      this.viewTop = top;
      this.viewBottom = G.H - 44;
      if (pr != null) {
         int y = top + 6 - (int)this.scroll;
         g.clip(0, top, G.W, this.viewBottom - top);
         this.ringedFace(g, pr.uuid, pr.name, 14, y + 2, 44);
         if (mine) {
            g.circle(52, y + 40, 7, Theme.bg());
            g.circle(52, y + 40, 6, -16738826);
            g.center("+", 52.0F, y + 37, -1, 0.55F);
            this.hit(10, Math.max(y, top), 52, 52, this::openEdit);
         }

         int sx = 70;
         int cw = (G.W - 76) / 3;
         stat(g, sx, y + 12, cw, pr.posts.size(), "posts");
         stat(g, sx + cw, y + 12, cw, pr.followers, "followers");
         stat(g, sx + cw * 2, y + 12, cw, pr.following, "following");
         y += 54;
         bold(g, pr.name, 12.0F, y, Theme.text(), 0.62F);
         y += 10;
         if (pr.followsYou && !mine) {
            g.text("Follows you", 12.0F, y, Theme.sub(), 0.5F);
            y += 9;
         }

         y += 4;
         int bw = (G.W - 30) / 2;
         if (mine) {
            this.button(g, "Edit profile", 12, y, bw, 16, Theme.field(), Theme.text(), this::openEdit);
            this.button(g, "Share profile", 18 + bw, y, bw, 16, Theme.field(), Theme.text(), () -> {});
         } else {
            boolean f = pr.isFollowing;
            this.button(g, f ? "Following" : "Follow", 12, y, bw, 16, f ? Theme.field() : -16738826, f ? Theme.text() : -1, () -> {
               GramClient.follow(pr.uuid, !pr.isFollowing);
               Sounds.play(Sounds.TAP, 1.2F, 0.3F);
            });
            this.button(g, "Message", 18 + bw, y, bw, 16, Theme.field(), Theme.text(), () -> {
               Phone.get().open("messages");
               MessagesApp.INSTANCE.openThread(pr.uuid);
            });
         }

         y += 24;
         int half = G.W / 2;
         g.image(Ids.of("textures/ui/grid.png"), half / 2.0F - 5.0F, y + 3, 10.0F, 10.0F, 64, 64, this.profileReels ? Theme.sub() : Theme.text());
         g.image(Ids.of("textures/ui/reels.png"), half + half / 2.0F - 5.0F, y + 3, 10.0F, 10.0F, 64, 64, this.profileReels ? Theme.text() : Theme.sub());
         this.hit(0, Math.max(y, top), half, 16, () -> this.profileReels = false);
         this.hit(half, Math.max(y, top), half, 16, () -> this.profileReels = true);
         this.underline = this.underline + ((this.profileReels ? 1.0F : 0.0F) - this.underline) * 0.3F;
         g.fill(Math.round(this.underline * half), y + 15, half, 1, Theme.text());
         y += 17;
         List<GramClient.Post> posts = this.profileReels ? pr.posts.stream().filter(px -> px.video != null).toList() : pr.posts;
         int cols = G.W >= 260 ? 4 : 3;
         int cell = (G.W - cols + 1) / cols;
         int ch = this.profileReels ? Math.round(cell * 16 / 9.0F) : cell;

         for (int i = 0; i < posts.size(); i++) {
            GramClient.Post p = posts.get(i);
            int x = i % cols * (cell + 1);
            int cy = y + i / cols * (ch + 1);
            if (this.visible(cy, ch)) {
               DynImage img = GramClient.thumbnail(p.id);
               if (img != null) {
                  g.cover(img.id, x, cy, cell, ch, img.width(), img.height());
               } else {
                  g.fill(x, cy, cell, ch, Theme.bg2());
               }

               if (p.video != null) {
                  g.image(Ids.of("textures/ui/reels.png"), x + cell - 11, cy + 3, 8.0F, 8.0F, 64, 64, -1);
               }

               this.hit(x, Math.max(cy, this.viewTop), cell, ch, () -> this.openPost(p));
            }
         }

         if (posts.isEmpty()) {
            g.center(this.profileReels ? "No reels yet" : "No posts yet", G.W / 2.0F, y + 20, Theme.text(), 0.7F);
            if (mine && !this.profileReels) {
               this.button(g, "Share your first photo", G.W / 2 - 50, y + 36, 100, 16, -16738826, -1, () -> this.tab(GramApp.View.PICK));
            }
         }

         y += (posts.size() + cols - 1) / cols * (ch + 1);
         this.contentHeight = y + (int)this.scroll - top + 10;
         g.unclip();
         g.fill(0, 0, G.W, top, Theme.bg());
         if (!mine) {
            g.text("<", 8.0F, 22.0F, Theme.text(), 1.1F);
            this.hit(0, 18, 30, 20, this::back);
         }

         bold(g, pr.name, mine ? 12.0F : 26.0F, 24.0F, Theme.text(), 0.8F);
      } else {
         g.fill(0, 0, G.W, top, Theme.bg());
         if (!mine) {
            g.text("<", 8.0F, 22.0F, Theme.text(), 1.1F);
            this.hit(0, 18, 30, 20, this::back);
         }

         long asked = GramClient.profileAsked.getOrDefault(this.profileOf, 0L);
         String problem = relayProblem();
         if (problem == null && System.currentTimeMillis() - asked < 6000L) {
            spinner(g, G.W / 2, top + 40);
         } else {
            g.center("Couldn't load this profile", G.W / 2.0F, top + 30, Theme.text(), 0.75F);
            List<String> ls = g.wrap(problem != null ? problem : "The phone relay didn't answer. Check your connection and try again.", G.W - 30, 0.5F);

            for (int ix = 0; ix < ls.size(); ix++) {
               g.center(ls.get(ix), G.W / 2.0F, top + 44 + ix * 8, Theme.sub(), 0.5F);
            }

            this.button(g, "Try Again", G.W / 2 - 35, top + 50 + ls.size() * 8, 70, 16, -16738826, -1, () -> GramClient.profile(this.profileOf));
         }
      }
   }

   private static void stat(G g, int x, int y, int w, int n, String label) {
      float nw = g.width(String.valueOf(n), 0.8F, false);
      bold(g, String.valueOf(n), x + w / 2.0F - nw / 2.0F, y, Theme.text(), 0.8F);
      g.center(label, x + w / 2.0F, y + 10, Theme.text(), 0.45F);
   }

   private void drawExplore(G g) {
      int top = 64;
      this.viewTop = top;
      this.viewBottom = G.H - 44;
      g.round(10, 43, G.W - 20, 17, 8, Theme.field());
      int half = (G.W - 22) / 2;
      g.round(this.explorePeople ? 11 + half : 11, 44, half, 15, 7, Theme.bg2());
      g.center("Posts · local", 11.0F + half / 2.0F, 47.0F, Theme.text(), 0.48F);
      g.center("People", 12.0F + half + half / 2.0F, 47.0F, Theme.text(), 0.48F);
      this.hit(10, 43, half, 17, () -> {
         this.explorePeople = false;
         this.searchField.placeholder = "Search loaded posts";
         this.searchField.focused = false;
         this.scroll = this.scrollTarget = 0.0F;
      });
      this.hit(11 + half, 43, half, 17, () -> {
         this.explorePeople = true;
         this.searchField.placeholder = "Find people";
         this.searchField.focused = false;
         this.scroll = this.scrollTarget = 0.0F;
      });
      if (!this.explorePeople) {
         List<GramClient.Post> all = this.localSearchActive ? this.localSearchResults : GramClient.everyone;
         int cols = G.W >= 260 ? 4 : 3;
         int cell = (G.W - cols + 1) / cols;
         int y = top - (int)this.scroll;
         g.clip(0, top, G.W, this.viewBottom - top);
         int i = 0;

         for (int row = 0; i < all.size(); row++) {
            if (cols == 3 && row % 3 == 1) {
               this.drawTile(g, all, i, 0, y, cell, cell);
               this.drawTile(g, all, i + 1, 0, y + cell + 1, cell, cell);
               this.drawTile(g, all, i + 2, cell + 1, y, cell * 2 + 1, cell * 2 + 1);
               y += cell * 2 + 2;
            } else {
               for (int c = 0; c < cols; c++) {
                  this.drawTile(g, all, i + c, c * (cell + 1), y, cell, cell);
               }

               y += cell + 1;
            }

            i += cols;
         }

         if (all.isEmpty()) {
            String empty = this.localSearchActive ? "No loaded posts match" : "Nothing to explore yet";
            g.center(empty, G.W / 2.0F, top + 40, Theme.sub(), 0.6F);
         }

         this.contentHeight = y + (int)this.scroll - top + 10;
         g.unclip();
      } else {
         int y = top + 4;
         g.clip(0, top, G.W, this.viewBottom - top);
         if (GramClient.searchResults.isEmpty()) {
            g.center(this.searchField.text.isBlank() ? "Find people by name" : "Press Enter to search", G.W / 2.0F, y + 30, Theme.sub(), 0.6F);
         }

         for (String[] u : GramClient.searchResults) {
            this.ringedFace(g, u[0], u[1], 12, y, 24);
            bold(g, u[1], 44.0F, y + 8, Theme.text(), 0.7F);
            this.hit(0, y - 2, G.W, 28, () -> this.openProfile(u[0]));
            y += 30;
         }
         this.contentHeight = y + (int)this.scroll - top + 10;
         g.unclip();
      }

      g.fill(0, 0, G.W, 43, Theme.bg());
      this.searchField.render(g, 10, 22, G.W - 20, 18, 0.7F);
   }

   static List<GramClient.Post> searchLoadedPosts(List<GramClient.Post> posts, String query) {
      if (posts == null || posts.isEmpty()) return List.of();
      String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
      return posts.stream()
         .filter(post -> post != null && (needle.isEmpty()
            || containsIgnoreCase(post.name, needle) || containsIgnoreCase(post.cap, needle)))
         .limit(200)
         .toList();
   }

   private static boolean containsIgnoreCase(String value, String needle) {
      return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
   }

   private void drawTile(G g, List<GramClient.Post> all, int i, int x, int y, int w, int h) {
      if (i < all.size() && this.visible(y, h)) {
         GramClient.Post p = all.get(i);
         DynImage img = GramClient.thumbnail(p.id);
         if (img != null) {
            g.cover(img.id, x, y, w, h, img.width(), img.height());
         } else {
            g.fill(x, y, w, h, Theme.bg2());
         }

         if (p.video != null) {
            g.image(Ids.of("textures/ui/reels.png"), x + w - 11, y + 3, 8.0F, 8.0F, 64, 64, -1);
         }

         this.listHit(x, y, w, h, () -> this.openPost(p));
      }
   }

   private void drawPick(G g) {
      List<Path> photos = Photos.list();
      int top = 40;
      this.viewTop = top;
      this.viewBottom = G.H;
      if (photos.isEmpty()) {
         g.center("No photos or videos yet", G.W / 2.0F, top + 40, Theme.sub(), 0.7F);
         this.button(g, "Open Camera", G.W / 2 - 40, top + 56, 80, 18, -16738826, -1, () -> Phone.get().open("camera"));
      } else {
         int cell = (G.W - 3) / 4;
         int y = top - (int)this.scroll;
         g.clip(0, top, G.W, G.H - top);

         for (int i = 0; i < photos.size(); i++) {
            Path p = photos.get(i);
            int x = i % 4 * (cell + 1);
            int cy = y + i / 4 * (cell + 1);
            if (this.visible(cy, cell)) {
               DynImage img = Images.file(p, 256);
               if (img != null) {
                  g.cover(img.id, x, cy, cell, cell, img.width(), img.height());
               } else {
                  g.fill(x, cy, cell, cell, Theme.bg2());
               }

               if (Video.isVideo(p)) {
                  long ms = Video.durationMs(p);
                  g.right(ms / 60000L + ":" + String.format("%02d", ms / 1000L % 60L), x + cell - 3, cy + cell - 9, -1, 0.45F);
               }

               this.hit(x, Math.max(cy, top), cell, cell, () -> {
                  this.picked = p;
                  this.caption.text = "";
                  this.view = GramApp.View.CAPTION;
               });
            }
         }

         this.contentHeight = (photos.size() + 3) / 4 * (cell + 1) + 10;
         g.unclip();
      }

      g.fill(0, 0, G.W, top, Theme.bg());
      g.text("×", 10.0F, 21.0F, Theme.text(), 1.2F);
      this.hit(0, 18, 30, 22, () -> this.tab(GramApp.View.FEED));
      g.center(this.asStory ? "Add to story" : "New post", G.W / 2.0F, 24.0F, Theme.text(), 0.75F);
   }

   private void drawCaption(G g) {
      int top = 44;
      int size = G.W - 40;
      if (this.picked != null && Video.isVideo(this.picked)) {
         if (this.preview == null || !this.preview.path.equals(this.picked)) {
            if (this.preview != null) {
               this.preview.close();
            }

            this.preview = new Video.Player(this.picked, false);
            this.preview.loop = true;
         }

         this.preview.update();
         g.fill(20, top, size, size, -16777216);
         this.preview.draw(g, 20.0F, top, size, size, true);
      } else {
         DynImage img = this.picked == null ? null : Images.file(this.picked, 1080);
         if (img != null) {
            g.cover(img.id, 20, top, size, size, img.width(), img.height());
         }
      }

      int y = top + size + 8;
      if (!this.asStory) {
         this.caption.render(g, 12, y, G.W - 24, 18, 0.65F);
      } else {
         g.text("Your story shows for 24 hours.", 12.0F, y + 4, Theme.sub(), 0.6F);
      }

      y += 24;
      g.hline(12, y, G.W - 24, Theme.line());
      g.text("Share to your story instead", 12.0F, y + 7, Theme.text(), 0.62F);
      this.storySw = this.storySw + ((this.asStory ? 1.0F : 0.0F) - this.storySw) * 0.3F;
      g.round(G.W - 38, y + 4, 26, 14, 7, this.storySw > 0.5F ? -13318311 : Theme.line());
      g.circle(Math.round(G.W - 31 + 12.0F * this.storySw), y + 11, 6, -1);
      this.hit(0, y, G.W, 22, () -> this.asStory = !this.asStory);
      this.button(g, "Share", 12, G.H - 42, G.W - 24, 20, -16738826, -1, () -> {
         if (this.picked != null) {
            GramClient.post(this.picked, this.caption.text.trim(), this.asStory);
            this.caption.focused = false;
            this.tab(GramApp.View.FEED);
            Sounds.play(Sounds.SEND);
         }
      });
      g.fill(0, 0, G.W, 40, Theme.bg());
      g.text("<", 8.0F, 22.0F, Theme.text(), 1.1F);
      this.hit(0, 18, 30, 20, () -> this.view = GramApp.View.PICK);
      g.center(this.asStory ? "Your story" : "New post", G.W / 2.0F, 24.0F, Theme.text(), 0.75F);
   }

   private void openStory(GramClient.StoryUser s) {
      if (!s.items.isEmpty()) {
         this.storyUser = s;
         this.storyIndex = 0;
         this.storyAt = this.storyOpenAt = System.currentTimeMillis();
         this.seenStories.add(s.uuid);
      }
   }

   private void drawStory(G g) {
      this.hits.clear();
      GramClient.StoryUser s = this.storyUser;
      // The story stands still while its Report sheet is open.
      long now = this.report != null ? this.reportAt : System.currentTimeMillis();
      GramClient.Post p = s.items.get(Math.min(this.storyIndex, s.items.size() - 1));
      long len = p.video != null && p.vms > 0L ? p.vms : 5000L;
      float t = (float)(now - this.storyAt) / (float)len;
      if (t >= 1.0F) {
         this.storyIndex++;
         this.storyAt = now;
         t = 0.0F;
         if (this.storyIndex >= s.items.size()) {
            this.storyUser = null;
            return;
         }

         p = s.items.get(this.storyIndex);
      }

      float open = Math.min(1.0F, (float)(now - this.storyOpenAt) / 260.0F);
      float e = 1.0F - (1.0F - open) * (1.0F - open) * (1.0F - open);
      Matrix3x2fStack pose = g.g.pose();
      pose.pushMatrix();
      float sc = 0.6F + 0.4F * e;
      pose.translate(G.W / 2.0F, G.H / 2.0F);
      pose.scale(sc, sc);
      pose.translate(-G.W / 2.0F, -G.H / 2.0F);
      g.fill(0, 0, G.W, G.H, (int)(e * 255.0F) << 24);
      boolean drew = false;
      if (p.video != null) {
         Video.Player pl = this.videoFor(p, true);
         if (pl != null && pl.image() != null) {
            pl.draw(g, 0.0F, 0.0F, G.W, G.H, false);
            drew = true;
         }
      }

      DynImage img = GramClient.image(p.id);
      if (!drew && img != null) {
         float k = Math.min((float)G.W / img.width(), (float)G.H / img.height());
         float w = img.width() * k;
         float h = img.height() * k;
         float z = 1.0F + 0.04F * t;
         g.image(img.id, (G.W - w * z) / 2.0F, (G.H - h * z) / 2.0F, w * z, h * z, img.width(), img.height());
      }

      int n = s.items.size();
      int gap = 2;
      int bw = (G.W - 16 - gap * (n - 1)) / n;

      for (int i = 0; i < n; i++) {
         int x = 8 + i * (bw + gap);
         g.round(x, 20, bw, 2, 1, 1728053247);
         float f = i < this.storyIndex ? 1.0F : (i == this.storyIndex ? t : 0.0F);
         if (f > 0.0F) {
            g.round(x, 20, Math.max(1, Math.round(bw * f)), 2, 1, -1);
         }
      }

      face(g, s.uuid, s.name, 8, 26, 16);
      bold(g, s.name, 28.0F, 27.0F, -1, 0.6F);
      g.text(shortAgo(p.ts), 32.0F + g.width(s.name, 0.6F, false), 27.0F, -1140850689, 0.55F);
      g.right("×", G.W - 10, 26.0F, -1, 1.1F);
      boolean reportable = canReport(p.by);
      if (reportable) {
         g.right("•••", G.W - 30, 28.0F, -1, 0.55F);
      }
      pose.popMatrix();
      this.hit(G.W - 26, 22, 26, 22, () -> this.storyUser = null);
      if (reportable) {
         String storyId = p.id;
         this.hit(G.W - 52, 22, 26, 22, () -> this.openReport(storyId, null));
      }
      this.hit(0, 44, G.W / 3, G.H, () -> {
         this.storyIndex = Math.max(0, this.storyIndex - 1);
         this.storyAt = System.currentTimeMillis();
      });
      this.hit(G.W / 3, 44, G.W - G.W / 3, G.H, () -> {
         this.storyIndex++;
         this.storyAt = System.currentTimeMillis();
         if (this.storyIndex >= s.items.size()) {
            this.storyUser = null;
         }
      });
   }

   private record ReportTarget(String postId, String commentId) {}

   private static boolean canReport(String author) {
      return author != null && !author.equals(me()) && RelayClient.get().reportsSupported();
   }

   private void openReport(String postId, String commentId) {
      this.report = new GramApp.ReportTarget(postId, commentId);
      this.reportSent = false;
      this.reportAt = System.currentTimeMillis();
      this.comment.focused = this.caption.focused = this.searchField.focused = false;
   }

   private void closeReport() {
      if (this.report == null) return;
      if (this.storyUser != null) {
         this.storyAt += System.currentTimeMillis() - this.reportAt;
      }
      this.report = null;
   }

   private void sendReport(GramClient.ReportReason reason) {
      GramApp.ReportTarget r = this.report;
      if (r != null && GramClient.report(r.postId(), r.commentId(), reason.id(), null)) {
         this.reportSent = true;
      } else {
         this.closeReport();
      }
   }

   private void drawReport(G g) {
      this.hits.clear();
      GramApp.ReportTarget r = this.report;
      float open = Math.min(1.0F, (float)(System.currentTimeMillis() - this.reportAt) / 220.0F);
      float e = 1.0F - (1.0F - open) * (1.0F - open) * (1.0F - open);
      List<GramClient.ReportReason> reasons = GramClient.REPORT_REASONS;
      int sheetH = this.reportSent ? 134 : 52 + reasons.size() * 22 + 10;
      int top = G.H - sheetH + Math.round((1.0F - e) * sheetH);
      g.fill(0, 0, G.W, G.H, (int)(e * 140.0F) << 24);
      g.round(0, top, G.W, sheetH + 12, 12, Theme.bg());
      g.round(G.W / 2 - 16, top + 6, 32, 3, 1, Theme.line());
      g.center("Report", G.W / 2.0F, top + 16, Theme.text(), 0.8F);
      g.center("Report", G.W / 2.0F + 0.35F, top + 16, Theme.text(), 0.8F);
      g.hline(0, top + 30, G.W, Theme.line());
      this.hit(0, 0, G.W, top, this::closeReport);
      this.hit(0, top, G.W, G.H - top, () -> {});
      if (this.reportSent) {
         g.circle(G.W / 2, top + 52, 12, BLUE);
         g.center("✓", G.W / 2.0F, top + 47, -1, 1.0F);
         g.center("Thanks for letting us know", G.W / 2.0F, top + 72, Theme.text(), 0.65F);
         g.center("Thanks for letting us know", G.W / 2.0F + 0.35F, top + 72, Theme.text(), 0.65F);
         g.center("A moderator will review it.", G.W / 2.0F, top + 84, Theme.sub(), 0.55F);
         this.button(g, "Done", 12, top + 102, G.W - 24, 20, BLUE, -1, this::closeReport);
      } else {
         String item = r.commentId() != null ? "comment" : "post";
         bold(g, "Why are you reporting this " + item + "?", 12.0F, top + 38, Theme.text(), 0.62F);
         int y = top + 52;
         for (GramClient.ReportReason reason : reasons) {
            g.text(reason.label(), 12.0F, y + 7, Theme.text(), 0.62F);
            g.right(">", G.W - 12, y + 7, Theme.sub(), 0.62F);
            g.hline(12, y + 21, G.W - 12, Theme.line());
            this.hit(0, y, G.W, 22, () -> this.sendReport(reason));
            y += 22;
         }
      }
   }

   private void openEdit() {
      this.view = GramApp.View.EDIT;
      this.editPick = null;
      this.zoom = this.zoomShown = 1.0F;
      this.fx = this.fy = this.fxShown = this.fyShown = 0.5F;
      this.scroll = this.scrollTarget = 0.0F;
      this.editAt = System.currentTimeMillis();
   }

   private void pickForPfp(Path p) {
      this.editPick = p;
      this.zoom = 1.0F;
      this.fx = this.fy = 0.5F;
      this.editAt = System.currentTimeMillis();
      Sounds.play(Sounds.TAP, 1.2F, 0.3F);
   }

   private void clampCrop(DynImage img) {
      if (img != null) {
         float w = img.width();
         float h = img.height();
         float s = Math.min(w, h) / this.zoom;
         float hx = s / 2.0F / w;
         float hy = s / 2.0F / h;
         this.fx = Math.max(hx, Math.min(1.0F - hx, this.fx));
         this.fy = Math.max(hy, Math.min(1.0F - hy, this.fy));
      }
   }

   private void drawEdit(G g) {
      int top = 40;
      String meName = Minecraft.getInstance().getUser().getName();
      DynImage img = this.editPick == null ? null : Images.file(this.editPick, 1080);
      this.clampCrop(img);
      this.zoomShown = this.zoomShown + (this.zoom - this.zoomShown) * 0.35F;
      this.fxShown = this.fxShown + (this.fx - this.fxShown) * 0.45F;
      this.fyShown = this.fyShown + (this.fy - this.fyShown) * 0.45F;
      this.cropS = G.W - 60;
      this.cropX = 30;
      this.cropY = top + 8;
      float in = Math.min(1.0F, (float)(System.currentTimeMillis() - this.editAt) / 220.0F);
      float e = 1.0F - (1.0F - in) * (1.0F - in) * (1.0F - in);
      if (img != null) {
         float w = img.width();
         float h = img.height();
         float s = Math.min(w, h) / this.zoomShown;
         float u0 = (this.fxShown * w - s / 2.0F) / w;
         float v0 = (this.fyShown * h - s / 2.0F) / h;
         g.fill(this.cropX, this.cropY, this.cropS, this.cropS, -16777216);
         float sc = 0.92F + 0.08F * e;
         float d = this.cropS * (1.0F - sc) / 2.0F;
         g.imageUV(img.id, this.cropX + d, this.cropY + d, this.cropS * sc, this.cropS * sc, u0, u0 + s / w, v0, v0 + s / h);
         g.image(MASK, this.cropX, this.cropY, this.cropS, this.cropS, 256, 256, (int)(176.0F * e) << 24 | Theme.bg() & 16777215);
         if (this.cropDrag) {
            for (int k = 1; k < 3; k++) {
               g.fill(this.cropX + this.cropS * k / 3, this.cropY, 1, this.cropS, 1442840575);
               g.fill(this.cropX, this.cropY + this.cropS * k / 3, this.cropS, 1, 1442840575);
            }
         }

         this.sliderX = this.cropX + 14;
         this.sliderW = this.cropS - 28;
         this.sliderY = this.cropY + this.cropS + 12;
         g.text("-", this.cropX + 2, this.sliderY - 4, Theme.sub(), 0.8F);
         g.right("+", this.cropX + this.cropS - 2, this.sliderY - 4, Theme.sub(), 0.8F);
         g.round(this.sliderX, this.sliderY - 1, this.sliderW, 3, 1, Theme.line());
         float f = (this.zoomShown - 1.0F) / 3.0F;
         g.round(this.sliderX, this.sliderY - 1, Math.max(3, Math.round(this.sliderW * f)), 3, 1, Theme.text());
         g.circle(Math.round(this.sliderX + this.sliderW * f), this.sliderY, this.zoomDrag ? 6 : 5, -1);
         g.circle(Math.round(this.sliderX + this.sliderW * f), this.sliderY, this.zoomDrag ? 5 : 4, Theme.dark() ? -1710614 : -1);
      } else {
         try {
            g.face(UUID.fromString(me()), meName, G.W / 2 - 34, this.cropY + 10, 68);
         } catch (Exception var16) {
         }

         g.center("Choose a photo or video below", G.W / 2.0F, this.cropY + 86, Theme.sub(), 0.55F);
         if (System.currentTimeMillis() - this.savedAt < 2200L) {
            g.center("Profile picture updated", G.W / 2.0F, this.cropY + 96, -13318311, 0.55F);
         }

         this.button(g, "Use Minecraft skin", G.W / 2 - 45, this.cropY + 108, 90, 15, Theme.field(), -16738826, () -> {
            Avatars.setMine(null);
            this.savedAt = System.currentTimeMillis();
            GramClient.profile(me());
         });
         this.sliderY = this.cropY + 124;
      }

      int gridTop = this.sliderY + 14;
      g.hline(0, gridTop - 4, G.W, Theme.line());
      List<Path> photos = Photos.list();
      this.viewTop = gridTop;
      this.viewBottom = G.H;
      int cell = (G.W - 3) / 4;
      int y = gridTop - (int)this.scroll;
      g.clip(0, gridTop, G.W, G.H - gridTop);

      for (int i = 0; i < photos.size(); i++) {
         Path p = photos.get(i);
         int x = i % 4 * (cell + 1);
         int cy = y + i / 4 * (cell + 1);
         if (this.visible(cy, cell)) {
            DynImage t = Images.file(p, 256);
            if (t != null) {
               g.cover(t.id, x, cy, cell, cell, t.width(), t.height());
            } else {
               g.fill(x, cy, cell, cell, Theme.bg2());
            }

            if (Video.isVideo(p)) {
               g.image(Ids.of("textures/ui/reels.png"), x + cell - 10, cy + 3, 7.0F, 7.0F, 64, 64, -1);
            }

            if (p.equals(this.editPick)) {
               g.fill(x, cy, cell, cell, 1728053247);
               g.circle(x + cell - 8, cy + cell - 8, 5, -1);
               g.circle(x + cell - 8, cy + cell - 8, 4, -16738826);
            }

            this.hit(x, Math.max(cy, gridTop), cell, cell, () -> this.pickForPfp(p));
         }
      }

      if (photos.isEmpty()) {
         g.center("No photos yet. Take one with the Camera.", G.W / 2.0F, gridTop + 20, Theme.sub(), 0.55F);
      }

      this.contentHeight = (photos.size() + 3) / 4 * (cell + 1) + 10;
      g.unclip();
      g.fill(0, 0, G.W, top, Theme.bg());
      g.text("Cancel", 8.0F, 24.0F, Theme.text(), 0.65F);
      this.hit(0, 18, 40, 22, this::back);
      g.center("Edit profile", G.W / 2.0F, 24.0F, Theme.text(), 0.75F);
      g.right("Done", G.W - 8, 24.0F, this.editPick == null ? -2013227530 : -16738826, 0.7F);
      this.hit(G.W - 40, 18, 40, 22, () -> {
         if (this.editPick == null) {
            this.back();
         } else {
            Avatars.setMine(this.editPick, this.zoom, this.fx, this.fy);
            Sounds.play(Sounds.SEND);
            Phone.get().notify("Instacraft", "Profile picture updated", null, "gram", null);
            GramClient.profile(me());
            this.view = GramApp.View.PROFILE;
         }
      });
      g.hline(0, top - 1, G.W, Theme.line());
   }

   @Override
   public boolean mouseClicked(double x, double y, int button) {
      if (this.report != null) {
         return super.mouseClicked(x, y, button);
      }

      if (this.view == GramApp.View.POST) {
         this.comment.click(x, y);
      }

      if (this.view == GramApp.View.CAPTION && !this.asStory) {
         this.caption.click(x, y);
      }

      if (this.view == GramApp.View.SEARCH) {
         this.searchField.click(x, y);
      }

      if (this.view == GramApp.View.REELS && this.storyUser == null && y < G.H - 44) {
         this.reelDragging = true;
         this.reelPressY = y;
         this.reelDrag = 0.0F;
      }

      if (this.view == GramApp.View.EDIT && this.editPick != null) {
         if (G.in(x, y, this.cropX, this.cropY, this.cropS, this.cropS)) {
            this.cropDrag = true;
            this.dragX = x;
            this.dragY = y;
            this.dragFx = this.fx;
            this.dragFy = this.fy;
            return true;
         }

         if (G.in(x, y, this.sliderX - 8, this.sliderY - 7, this.sliderW + 16, 14)) {
            this.zoomDrag = true;
            this.zoomAt(x);
            return true;
         }
      }

      return super.mouseClicked(x, y, button);
   }

   @Override
   public boolean mouseDragged(double x, double y, double dx, double dy) {
      if (this.cropDrag) {
         DynImage img = this.editPick == null ? null : Images.file(this.editPick, 1080);
         if (img != null) {
            float s = Math.min(img.width(), img.height()) / this.zoom;
            float k = s / this.cropS;
            this.fx = this.dragFx - (float)(x - this.dragX) * k / img.width();
            this.fy = this.dragFy - (float)(y - this.dragY) * k / img.height();
            this.clampCrop(img);
            this.fxShown = this.fx;
            this.fyShown = this.fy;
         }

         return true;
      } else if (this.zoomDrag) {
         this.zoomAt(x);
         return true;
      } else if (this.reelDragging) {
         this.reelDrag = (float)(y - this.reelPressY);
         super.mouseDragged(x, y, 0.0, 0.0);
         return true;
      } else {
         return super.mouseDragged(x, y, dx, dy);
      }
   }

   @Override
   public boolean mouseReleased(double x, double y, int button) {
      if (!this.cropDrag && !this.zoomDrag) {
         if (this.reelDragging) {
            this.reelDragging = false;
            float d = this.reelDrag;
            this.reelDrag = 0.0F;
            if (Math.abs(d) > 40.0F) {
               this.moveReel(d < 0.0F ? 1 : -1);
               this.cancelPress();
               return true;
            }

            if (Math.abs(d) < 5.0F && this.player != null) {
               boolean onButton = false;

               for (BaseApp.Hit h : this.hits) {
                  if (h.w() < G.W && G.in(x, y, h.x(), h.y(), h.w(), h.h())) {
                     onButton = true;
                  }
               }

               if (!onButton) {
                  long now = System.currentTimeMillis();
                  List<GramClient.Post> reels = GramClient.reels();
                  if (now - this.lastTap < 320L && this.reel < reels.size()) {
                     GramClient.Post p = reels.get(this.reel);
                     if (!p.liked) {
                        this.like(p, true);
                     }

                     this.heartPost = p.id;
                     this.heartAt = now;
                     this.lastTap = 0L;
                  } else {
                     this.lastTap = now;
                     this.player.toggle();
                  }

                  this.cancelPress();
                  return true;
               }
            }
         }

         return super.mouseReleased(x, y, button);
      } else {
         this.cropDrag = this.zoomDrag = false;
         return true;
      }
   }

   private void zoomAt(double x) {
      float f = (float)Math.max(0.0, Math.min(1.0, (x - this.sliderX) / Math.max(1, this.sliderW)));
      this.zoom = 1.0F + f * 3.0F;
   }

   @Override
   public boolean mouseScrolled(double x, double y, double amount) {
      if (this.report != null) {
         return true;
      }
      if (this.view == View.REELS && this.storyUser == null && amount != 0) {
         this.moveReel(amount < 0 ? 1 : -1);
         return true;
      }
      if (this.view == GramApp.View.EDIT && this.editPick != null && G.in(x, y, this.cropX, this.cropY, this.cropS, this.cropS)) {
         this.zoom = Math.max(1.0F, Math.min(4.0F, this.zoom + (float)amount * 0.25F));
         return true;
      } else {
         return super.mouseScrolled(x, y, amount);
      }
   }

   @Override
   public boolean keyPressed(int key, int mods) {
      if (this.report != null) {
         return false;
      } else if (this.comment.key(key, mods) || this.caption.key(key, mods)) {
         return true;
      } else if (this.view == View.SEARCH && !this.explorePeople && this.searchField.focused
         //? if >=26.2 {
         /*&& (key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) && this.searchField.text.isBlank()) {
         *///?} else {
         && (key == 257 || key == 335) && this.searchField.text.isBlank()) {
         //?}
         this.submitExploreSearch("");
         return true;
      } else if (this.searchField.key(key, mods)) {
         return true;
      } else {
         if (this.view == GramApp.View.REELS) {
            //? if >=26.2 {
            /*if (key == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN || key == com.mojang.blaze3d.platform.InputConstants.KEY_UP) {
               this.moveReel(key == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN ? 1 : -1);
            *///?} else {
            if (key == 264 || key == 265) {
               this.moveReel(key == 264 ? 1 : -1);
            //?}
               return true;
            }
         }

         return false;
      }
   }

   @Override
   public boolean charTyped(char c) {
      return this.comment.chr(c) || this.caption.chr(c) || this.searchField.chr(c);
   }

   public void testFeed() {
      this.view = GramApp.View.FEED;
      this.storyUser = null;
      this.tabAt = 0L;
   }

   public void testProfile(String uuid) {
      this.openProfile(uuid);
      this.tabAt = 0L;
   }

   public void testStory() {
      if (!GramClient.stories.isEmpty()) {
         this.openStory(GramClient.stories.get(0));
      }
   }

   public void testPost(GramClient.Post p) {
      this.opened = p;
      this.view = GramApp.View.POST;
   }

   public void testReels() {
      this.view = GramApp.View.REELS;
      this.tabAt = 0L;
      this.reel = 0;
      this.reelAnchor = null;
      this.reelSnapshot = null;
      this.resumeReel = true;
   }

   public void testExplore() {
      this.view = GramApp.View.SEARCH;
      this.tabAt = 0L;
   }

   public int testLocalSearchResultCount() {
      return this.localSearchResults.size();
   }

   public boolean testLocalSearchActive() {
      return this.localSearchActive;
   }

   public String testLocalSearchResultId(int index) {
      return this.localSearchResults.get(index).id;
   }

   public boolean testExplorePeople() {
      return this.explorePeople;
   }

   public void testEdit() {
      this.openEdit();
      this.editAt = 0L;
      List<Path> ph = Photos.images();
      if (!ph.isEmpty()) {
         this.editPick = ph.get(0);
         this.zoom = 1.6F;
         this.fx = 0.45F;
         this.fy = 0.5F;
      }
   }

   public void testEditDone() {
      if (this.editPick != null) {
         Avatars.setMine(this.editPick, this.zoom, this.fx, this.fy);
      }

      this.openProfileTest();
   }

   private void openProfileTest() {
      this.openProfile(me());
      this.tabAt = 0L;
   }

   private static enum View {
      FEED,
      SAVED,
      SEARCH,
      REELS,
      PICK,
      CAPTION,
      PROFILE,
      POST,
      EDIT;
   }
}
