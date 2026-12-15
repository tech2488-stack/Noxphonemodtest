package dev.phonemod.phone.apps;

import com.mojang.blaze3d.platform.InputConstants;
import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.Sounds;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.media.DynImage;
import dev.phonemod.phone.media.Images;
import dev.phonemod.phone.media.Photos;
import dev.phonemod.phone.media.Video;
import dev.phonemod.phone.media.VoiceNotes;
import dev.phonemod.phone.media.ViewCapture;
import dev.phonemod.phone.render.BackView;
import dev.phonemod.phone.render.SelfieCam;
import dev.phonemod.phone.render.SelfieView;
import dev.phonemod.phone.ui.G;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;

public final class CameraApp extends BaseApp {
   private static final String[] MODES = new String[]{"PANORAMA", "MOMENTS", "VIDEO", "PHOTO", "SELFIE", "PORTRAIT"};
   private static final int PANORAMA = 0;
   private static final int MOMENTS = 1;
   private static final int VIDEO = 2;
   private static final int PHOTO = 3;
   private static final int SELFIE = 4;
   private static final int PORTRAIT = 5;
   private static final float[] BACK_ZOOM = new float[]{0.5F, 1.0F, 2.0F, 3.0F};
   private static final float[] FRONT_ZOOM = new float[]{0.7F, 1.0F};
   private static final String[] FILTERS = new String[]{"ORIGINAL", "VIVID", "WARM", "COOL", "MONO", "NOIR"};
   private static final String[] ASPECTS = new String[]{"4:3", "16:9", "1:1"};
   private static final int YELLOW = -10742;
   private ViewCapture.Feed feed;
   private final DynImage view = new DynImage("viewfinder", true);
   private volatile Images.Pixels pending;
   private int mode = 3;
   private float modeAnim = 3.0F;
   private boolean front;
   private int flash;
   private int timer;
   private int aspect;
   private int filter;
   private boolean night;
   private boolean live;
   private int backZoom = 1;
   private int frontZoom = 1;
   private float zoomShown = 1.0F;
   private volatile boolean saving;
   private long shotAt;
   private long thumbAt;
   private long countdownEnd;
   private long liveAt;
   private long filterAt;
   private long retinaUntil;
   private int burstLeft;
   private int burstDone;
   private long nextBurst;
   private float pressAnim;
   private float recAnim;
   private boolean shutterDown;
   private volatile long ratingAt;
   private volatile int stars;
   private volatile String caption = "";
   private int starsSounded;
   private double dragX0;
   private boolean swiping;
   private static final int TOP = 34;
   private String toastText = "";
   private int lastBeep = -1;

   @Override
   public boolean takesAudioFocus() { return true; }

   public CameraApp() {
      super("camera", "Camera");
   }

   @Override
   public boolean fullscreen() {
      return true;
   }

   @Override
   public int splashColor() {
      return -16777216;
   }

   @Override
   public boolean lightStatusBar() {
      return true;
   }

   private void onFrame(Images.Pixels px) {
      this.pending = px;
      if (Video.recording()) {
         int selected = this.filter;
         Video.frame(() -> selected == 0 ? px : filtered(px, selected));
      }
   }

   private boolean selfie() {
      return this.mode == 4 || this.front && (this.mode == 5 || this.mode == 1 || this.mode == 2);
   }

   @Override
   public void onOpen() {
      Settings settings = Settings.get();
      timer = settings.cameraTimer == 3 || settings.cameraTimer == 10 ? settings.cameraTimer : 0;
      backZoom = Math.clamp(settings.cameraZoom, 0, BACK_ZOOM.length - 1);
      int q = settings.camQ();
      if (this.feed == null) {
         this.feed = switch (q) {
            case 0 -> ViewCapture.open(540, 960, 20, this::onFrame);
            case 1 -> ViewCapture.open(720, 1280, 24, this::onFrame);
            default -> ViewCapture.open(1080, 1920, 30, this::onFrame);
         };
      }

      this.applyView();
   }

   @Override
   public void onClose() {
      ViewCapture.cancelPhoto();
      this.stopRecording();
      ViewCapture.close(this.feed);
      this.feed = null;
      SelfieView.camera = false;
      BackView.wanted = false;
      SelfieCam.FOV = 80.0F;
      this.countdownEnd = 0L;
      this.burstLeft = 0;
      this.saving = false;
      this.pending = null;
      this.view.release();
   }

   private void applyView() {
      SelfieView.camera = this.selfie();
      float z = this.zoom();
      if (this.selfie()) {
         SelfieCam.FOV = this.mode == 5 ? 62.0F : (z < 1.0F ? 96.0F : 80.0F);
         if (this.feed != null) {
            this.feed.crop = 1.0F;
         }
      } else {
         boolean own = SelfieCam.usable();
         BackView.wanted = own;
         if (own) {
            double base = Math.toRadians(Minecraft.getInstance().options.fov().get().intValue());
            BackView.fov = (float)Math.toDegrees(2.0 * Math.atan(Math.tan(base / 2.0) * this.crop()));
         }

         if (this.feed != null) {
            this.feed.crop = own ? 1.0F : this.crop();
         }
      }

      if (this.selfie()) {
         BackView.wanted = false;
      }
   }

   public void testVideoMode() {
      this.setMode(2);
   }

   public void testRecord() {
      this.toggleRecording();
   }

   public void setZoom(int idx) {
      if (this.selfie()) {
         this.frontZoom = idx;
      } else {
         this.backZoom = idx;
      }

      this.applyView();
   }

   private float zoom() {
      return this.selfie() ? FRONT_ZOOM[this.frontZoom] : BACK_ZOOM[this.backZoom] * (this.mode == 5 ? 1.5F : 1.0F);
   }

   private float crop() {
      return Math.min(1.0F, 0.5F / this.zoom());
   }

   private void setMode(int m) {
      if (m != this.mode && m >= 0 && m < MODES.length && !Video.recording()) {
         this.mode = m;
         if (m == 4) {
            this.front = true;
         }

         if (m == 3 || m == 0) {
            this.front = false;
         }

         this.burstLeft = 0;
         this.countdownEnd = 0L;
         Sounds.play(Sounds.TAP, 1.3F, 0.5F);
         this.applyView();
      }
   }

   private void flip() {
      if (this.mode != 0 && !Video.recording()) {
         if (this.mode == 3) {
            this.setMode(4);
         } else if (this.mode == 4) {
            this.setMode(3);
         } else {
            this.front = !this.front;
            this.applyView();
            Sounds.play(Sounds.TAP, 1.1F, 0.5F);
         }
      }
   }

   private int[] finder() {
      if (this.mode == 0) {
         return new int[]{0, 109, G.W, 90};
      } else if (this.mode == 2) {
         return new int[]{0, 34, G.W, 320};
      } else {
         return switch (this.aspect) {
            case 1 -> new int[]{0, 34, G.W, 320};
            case 2 -> {
               int side = Math.min(G.W, 240);
               yield new int[]{(G.W - side) / 2, 64, side, side};
            }
            default -> new int[]{0, 34, G.W, 240};
         };
      }
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      long now = System.currentTimeMillis();
      g.fill(0, 0, G.W, G.H, -16777216);
      Images.Pixels p = this.pending;
      if (p != null) {
         this.pending = null;
         this.view.set(filtered(p, this.filter).argb(), p.w(), p.h());
      }

      this.modeAnim = this.modeAnim + (this.mode - this.modeAnim) * 0.3F;
      if (Math.abs(this.mode - this.modeAnim) < 0.01F) {
         this.modeAnim = this.mode;
      }

      this.zoomShown = this.zoomShown + (this.zoom() - this.zoomShown) * 0.3F;
      this.tickBurstAndTimer(now);
      if (Video.recording() && Video.recordedMs() >= 45000L) {
         this.stopRecording();
      }

      int[] f = this.finder();
      int fx = f[0];
      int fy = f[1];
      int fw = f[2];
      int fh = f[3];
      if (this.mode == 0) {
         g.fill(0, 34, G.W, 240, -15987700);
      }

      g.clip(fx, fy, fw, fh);
      boolean sf = this.selfie();
      if (sf && SelfieView.ready()) {
         g.coverUV(SelfieView.ID, fx, fy, fw, fh, SelfieView.width(), SelfieView.height(), true);
         if (this.filter != 0) {
            g.fill(fx, fy, fw, fh, tint(this.filter));
         }
      } else if (sf || !this.view.ready()) {
         g.fill(fx, fy, fw, fh, -15658735);
         g.center("Waiting for camera", fx + fw / 2.0F, fy + fh / 2.0F, -1, 0.6F);
      } else if (this.mode == 0) {
         g.cover(this.view.id, fx, fy, fw, fh, this.view.width(), this.view.height());
      } else {
         g.cover(this.view.id, fx, fy, fw, fh, this.view.width(), this.view.height());
      }

      if (this.mode == 5) {
         this.vignette(g, fx, fy, fw, fh);
      }

      if (Settings.get().cameraGrid) {
         int gl = 587202559;
         g.fill(fx + fw / 3, fy, 1, fh, gl);
         g.fill(fx + 2 * fw / 3, fy, 1, fh, gl);
         g.fill(fx, fy + fh / 3, fw, 1, gl);
         g.fill(fx, fy + 2 * fh / 3, fw, 1, gl);
      }
      long since = now - this.shotAt;
      if (since < 90L) {
         g.fill(fx, fy, fw, fh, -16777216);
      } else if (since < 260L) {
         g.fill(fx, fy, fw, fh, (int)(255.0F * (1.0F - (float)(since - 90L) / 170.0F)) << 24);
      }

      if (since < 420L) {
         int a = (int)(255.0F * (1.0F - (float)since / 420.0F)) << 24;
         g.fill(fx, fy, fw, 1, a | 16777215);
         g.fill(fx, fy + fh - 1, fw, 1, a | 16777215);
         g.fill(fx, fy, 1, fh, a | 16777215);
         g.fill(fx + fw - 1, fy, 1, fh, a | 16777215);
      }

      this.overlays(g, fx, fy, fw, fh, now);
      this.zoomPills(g, fx, fy, fw, fh);
      g.unclip();
      if (this.mode == 0) {
         g.center("Move continuously when taking a Panorama.", G.W / 2.0F, fy - 20, -1, 0.45F);
         g.fill(G.W / 2 - 30, fy + fh / 2, 60, 1, -1426063361);
         g.circle(G.W / 2 - 30, fy + fh / 2, 3, -10742);
      }

      if (now < this.retinaUntil) {
         g.fill(0, 0, G.W, G.H, -117442320);
      }

      this.topBar(g, now);
      this.modeStrip(g);
      this.bottomRow(g, now);
   }

   private void topBar(G g, long now) {
      g.fill(0, 0, G.W, 34, -16777216);
      int cy = 22;

      String fl = switch (this.flash) {
         case 1 -> "cam_flash_on";
         case 2 -> "cam_flash_auto";
         default -> "cam_flash_off";
      };
      this.icon(g, fl, 14, cy, this.flash == 1 ? -10742 : -1, () -> {
         this.flash = (this.flash + 1) % 3;
         this.toast(this.flash == 0 ? "FLASH OFF" : (this.flash == 1 ? "FLASH ON" : "FLASH AUTO"));
      });
      this.icon(g, "cam_night", 34, cy, this.night ? -10742 : -1, () -> {
         this.night = !this.night;
         this.toast(this.night ? "NIGHT MODE ON" : "NIGHT MODE OFF");
      });
      this.icon(g, this.live ? "cam_live_on" : "cam_live", 54, cy, -1, () -> {
         this.live = !this.live;
         this.toast(this.live ? "LIVE" : "LIVE OFF");
      });
      this.icon(g, "cam_timer", G.W - 62, cy, this.timer > 0 ? -10742 : -1, () -> {
         this.timer = this.timer == 0 ? 3 : (this.timer == 3 ? 10 : 0);
         Settings.get().cameraTimer = timer;
         Settings.get().save();
         this.toast(this.timer == 0 ? "TIMER OFF" : this.timer + "s TIMER");
      });
      if (this.timer > 0) {
         g.text(this.timer + "s", G.W - 55, cy - 2, -10742, 0.45F);
      }

      String as = ASPECTS[this.aspect];
      g.round(G.W - 45, cy - 5, 18, 10, 3, 872415231);
      g.center(as, G.W - 36, cy - 2.5F, -1, 0.42F);
      this.hit(G.W - 47, cy - 9, 22, 18, () -> {
         this.aspect = (this.aspect + 1) % 3;
         Sounds.play(Sounds.TAP, 1.2F, 0.4F);
      });
      this.icon(g, "cam_filter", G.W - 16, cy, this.filter != 0 ? -10742 : -1, () -> {
         this.filter = (this.filter + 1) % FILTERS.length;
         this.toast(FILTERS[this.filter]);
      });
   }

   private void icon(G g, String name, int cx, int cy, int color, Runnable r) {
      g.image(Ids.of("textures/ui/" + name + ".png"), cx - 6, cy - 6, 12.0F, 12.0F, 64, 64, color);
      this.hit(cx - 9, cy - 9, 18, 18, () -> {
         r.run();
         Sounds.play(Sounds.TAP, 1.2F, 0.4F);
      });
   }

   private void toast(String s) {
      this.toastText = s;
      this.filterAt = System.currentTimeMillis();
   }

   private void overlays(G g, int fx, int fy, int fw, int fh, long now) {
      int cx = fx + fw / 2;
      if (this.mode == 5) {
         this.pill(g, "NATURAL LIGHT", cx, fy + 8, -10742, -1728053248);
      } else if (this.live && now - this.liveAt < 1200L) {
         this.pill(g, "LIVE", cx, fy + 8, -16777216, -10742);
      }

      if (now - this.filterAt < 1300L) {
         float a = Math.min(1.0F, (float)(1300L - (now - this.filterAt)) / 300.0F);
         this.pill(g, this.toastText, cx, fy + fh / 2 - 6, withAlpha(-1, a), withAlpha(-1728053248, a));
      }

      if (this.countdownEnd > now) {
         int left = (int)Math.ceil((this.countdownEnd - now) / 1000.0);
         float frac = (float)((this.countdownEnd - now) % 1000L) / 1000.0F;
         float sc = 2.6F + 1.2F * frac;
         g.center(String.valueOf(left), cx, fy + fh / 2.0F - 4.0F * sc, withAlpha(-1, 0.4F + 0.6F * frac), sc);
      }

      long r = now - this.ratingAt;
      if (this.ratingAt > 0L && r < 2800L) {
         float a = r < 200L ? (float)r / 200.0F : (r > 2400L ? (float)(2800L - r) / 400.0F : 1.0F);
         int w = 96;
         int h = 30;
         int x = cx - w / 2;
         int y = fy + 6;
         float pop = r < 200L ? 0.85F + 0.15F * ((float)r / 200.0F) : 1.0F;
         Matrix3x2fStack pose = g.g.pose();
         pose.pushMatrix();
         pose.translate(cx, y + h / 2.0F);
         pose.scale(pop, pop);
         pose.translate(-cx, -(y + h / 2.0F));
         g.round(x, y, w, h, 8, withAlpha(-1340861420, a));

         for (int i = 0; i < 3; i++) {
            boolean lit = i < this.stars && r > 250L + i * 220L;
            if (lit && this.starsSounded <= i) {
               this.starsSounded = i + 1;
               Sounds.play(Sounds.SPARKLE, 1.0F + i * 0.15F, 0.6F);
            }

            float grow = lit ? Math.min(1.0F, (float)(r - 250L - i * 220L) / 150.0F) : 0.0F;
            int sz = Math.round(10.0F + 3.0F * (float)Math.sin(Math.PI * grow));
            int col = lit ? withAlpha(-10742, a) : withAlpha(-9539986, a);
            int sx = cx - 18 + i * 18;
            g.image(Ids.of("textures/ui/cam_star.png"), sx - sz / 2.0F, y + 9 - sz / 2.0F, sz, sz, 64, 64, col);
         }

         g.center(this.caption, cx, y + 19, withAlpha(-2236963, a), 0.42F);
         pose.popMatrix();
      }
   }

   private void pill(G g, String text, int cx, int y, int fg, int bg) {
      int w = (int)(g.textWidth(text) * 0.45F) + 10;
      g.round(cx - w / 2, y, w, 10, 5, bg);
      g.center(text, cx, y + 2.5F, fg, 0.45F);
   }

   private void zoomPills(G g, int fx, int fy, int fw, int fh) {
      if (this.mode != 0) {
         float[] levels = this.selfie() ? FRONT_ZOOM : BACK_ZOOM;
         int sel = this.selfie() ? this.frontZoom : this.backZoom;
         int n = levels.length;
         int gap = 22;
         int y = Math.min(fy + fh, 274) - 16;
         int x0 = fx + fw / 2 - (n - 1) * gap / 2;
         g.round(x0 - 13, y - 9, (n - 1) * gap + 26, 18, 9, 855638016);

         for (int i = 0; i < n; i++) {
            int cx = x0 + i * gap;
            boolean on = i == sel;
            g.circle(cx, y, on ? 9 : 7, -2011160544);
            String t = on ? fmt(this.zoomShownFor(levels[i])) + "x" : fmt(levels[i]);
            g.center(t, cx, y - (on ? 2.5F : 2.0F), on ? -10742 : -1, on ? 0.5F : 0.42F);
            int idx = i;
            this.hit(cx - 10, y - 10, 20, 20, () -> {
               if (this.selfie()) {
                  this.frontZoom = idx;
               } else {
                  this.backZoom = idx;
               }

               Sounds.play(Sounds.TAP, 1.4F, 0.4F);
               this.applyView();
            });
         }
      }
   }

   private float zoomShownFor(float level) {
      return level;
   }

   private static String fmt(float z) {
      if (z < 1.0F) {
         return "." + Math.round(z * 10.0F);
      } else {
         return z == Math.round(z) ? String.valueOf(Math.round(z)) : String.valueOf(z);
      }
   }

   private void modeStrip(G g) {
      int y = 282;
      float scale = 0.5F;
      float[] cx = new float[MODES.length];
      float x = 0.0F;

      for (int i = 0; i < MODES.length; i++) {
         float w = g.textWidth(MODES[i]) * scale;
         if (i > 0) {
            x += 9.0F;
         }

         cx[i] = x + w / 2.0F;
         x += w;
      }

      int lo = (int)Math.floor(this.modeAnim);
      int hi = Math.min(MODES.length - 1, lo + 1);
      float at = cx[lo] + (cx[hi] - cx[lo]) * (this.modeAnim - lo);
      float off = G.W / 2.0F - at;

      for (int i = 0; i < MODES.length; i++) {
         float px = cx[i] + off;
         if (!(px < -40.0F) && !(px > G.W + 40)) {
            boolean on = i == this.mode;
            g.center(MODES[i], px, y, on ? -10742 : -1, scale);
            int idx = i;
            float w = g.textWidth(MODES[i]) * scale;
            this.hit(Math.round(px - w / 2.0F - 3.0F), y - 4, Math.round(w + 6.0F), 14, () -> this.setMode(idx));
         }
      }
   }

   private void bottomRow(G g, long now) {
      int cy = G.H - 50;
      List<Path> photos = Photos.list();
      float pop = Math.min(1.0F, (float)(now - this.thumbAt) / 250.0F);
      float ts = this.thumbAt == 0L ? 1.0F : 0.5F + 0.5F * (float)Math.sin(pop * Math.PI / 2.0) + 0.08F * (float)Math.sin(pop * Math.PI);
      int tsz = Math.round(30.0F * ts);
      int tx = 35 - tsz / 2;
      int ty = cy - tsz / 2;
      if (!photos.isEmpty()) {
         DynImage thumb = Images.file(photos.get(0), 192);
         g.round(tx - 1, ty - 1, tsz + 2, tsz + 2, 5, -14013910);
         if (thumb != null) {
            g.cover(thumb.id, tx, ty, tsz, tsz, thumb.width(), thumb.height());
         }

         this.hit(18, cy - 17, 34, 34, () -> Phone.get().open("photos"));
      } else {
         g.round(tx, ty, tsz, tsz, 5, -14013910);
      }

      this.pressAnim = this.pressAnim + ((this.shutterDown ? 1.0F : 0.0F) - this.pressAnim) * 0.45F;
      int cx = G.W / 2;
      g.circle(cx, cy, 22, -1);
      g.circle(cx, cy, 19, -16777216);
      if (this.mode == 2) {
         boolean rec = Video.recording();
         this.recAnim = this.recAnim + ((rec ? 1.0F : 0.0F) - this.recAnim) * 0.3F;
         int half = Math.round(17.0F - 9.0F * this.recAnim);
         int rad = Math.round(17.0F - 14.0F * this.recAnim);
         g.round(cx - half, cy - half, half * 2, half * 2, Math.max(2, rad), this.saving ? -7722460 : -50384);
      } else {
         int inner = Math.round(17.0F - 2.5F * this.pressAnim);
         int ic = !this.saving && this.countdownEnd <= now ? -1 : -4473925;
         g.circle(cx, cy, inner, ic);
      }

      if (this.burstLeft > 0) {
         g.center(String.valueOf(this.burstDone + 1), cx, cy - 3, -16777216, 0.6F);
      }

      this.hit(cx - 22, cy - 22, 44, 44, this::shutter);
      g.circle(G.W - 35, cy, 15, this.mode == 0 ? 419430399 : 872415231);
      g.image(Ids.of("textures/ui/flip.png"), G.W - 43, cy - 8, 16.0F, 16.0F, 64, 64, this.mode == 0 ? 1728053247 : -1);
      this.hit(G.W - 51, cy - 16, 32, 32, this::flip);
      if (Video.recording()) {
         long ms = Video.recordedMs();
         String t = String.format("%02d:%02d:%02d", ms / 3600000L, ms / 60000L % 60L, ms / 1000L % 60L);
         int pw = Math.round(g.width(t, 0.75F, false)) + 14;
         g.round(G.W / 2 - pw / 2, 10, pw, 14, 4, -50384);
         g.center(t, G.W / 2.0F, 14.0F, -1, 0.75F);
         boolean mic = VoiceNotes.videoMic();
         g.image(Ids.of(mic ? "textures/ui/msg_mic.png" : "textures/ui/muted.png"),
            G.W / 2 + pw / 2 + 4, 11, 12, 12, 64, 64, mic ? 0xFFFF9F0A : -1);
      }
   }

   private void shutter() {
      if (this.mode == 2) {
         this.toggleRecording();
      } else if (!this.saving && this.countdownEnd <= System.currentTimeMillis() && this.burstLeft <= 0) {
         if (this.timer > 0) {
            this.countdownEnd = System.currentTimeMillis() + this.timer * 1000L;
            this.lastBeep = -1;
         } else {
            this.begin();
         }
      }
   }

   private void toggleRecording() {
      if (Video.recording()) {
         this.stopRecording();
      } else {
         Video.start();
         Sounds.play(Sounds.BEEP, 1.6F, 0.5F);
      }
   }

   private void stopRecording() {
      if (Video.recording()) {
         Sounds.play(Sounds.BEEP, 1.2F, 0.5F);
         this.saving = true;
         Video.stop(path -> {
            this.saving = false;
            if (path != null) {
               this.thumbAt = System.currentTimeMillis();
            } else {
               Phone.get().notify("Camera", "Couldn't save the video", null, "camera", null);
            }
         });
      }
   }

   private void tickBurstAndTimer(long now) {
      if (this.countdownEnd > 0L) {
         if (now >= this.countdownEnd) {
            this.countdownEnd = 0L;
            this.begin();
         } else {
            int left = (int)Math.ceil((this.countdownEnd - now) / 1000.0);
            if (left != this.lastBeep) {
               this.lastBeep = left;
               Sounds.play(Sounds.BEEP, left <= 1 ? 1.3F : 1.0F, 0.6F);
            }
         }
      }

      if (this.burstLeft > 0 && !this.saving && now >= this.nextBurst) {
         this.burstLeft--;
         this.burstDone++;
         this.shootNow();
         this.nextBurst = now + 260L;
      }
   }

   private void begin() {
      if (this.mode == 1) {
         this.burstLeft = 3;
         this.burstDone = -1;
         this.nextBurst = 0L;
      } else {
         this.shootNow();
      }
   }

   private boolean dark() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level != null && mc.player != null ? mc.level.getMaxLocalRawBrightness(mc.player.blockPosition()) < 7 : false;
   }

   private void shootNow() {
      if (!this.saving) {
         this.saving = true;
         long now = System.currentTimeMillis();
         this.shotAt = now;
         if (this.live) {
            this.liveAt = now;
         }

         if (Settings.get().cameraSounds) Sounds.play(Sounds.SHUTTER);
         boolean useFlash = this.flash == 1 || this.flash == 2 && this.dark();
         if (useFlash && this.selfie()) {
            this.retinaUntil = now + 220L;
         }

         boolean sf = this.selfie();
         boolean subject = sf || this.subjectInView();
         int m = this.mode;
         int flt = this.filter;
         boolean nightOn = this.night;
         float z = this.zoom();
         float var10000;
         if (m == 0) {
            var10000 = 2.2F;
         } else {
            switch (this.aspect) {
               case 1:
                  var10000 = 0.5625F;
                  break;
               case 2:
                  var10000 = 1.0F;
                  break;
               default:
                  var10000 = 0.75F;
            }
         }

         float photoAspect = var10000;
         ViewCapture.takePhoto(photoAspect, !sf && !BackView.ready() ? this.crop() : 1.0F, px -> {
            try {
               Images.Pixels out = process(px, flt, nightOn, useFlash);
               this.rate(out, sf, subject, m, z);
               Photos.save(out);
               this.thumbAt = System.currentTimeMillis();
            } catch (Exception var13) {
               System.err.println("[phone] photo failed: " + var13);
            } finally {
               this.saving = false;
            }
         }, () -> this.saving = false);
      }
   }

   private boolean subjectInView() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null) {
         Vec3 eye = mc.player.getEyePosition();
         Vec3 look = mc.player.getLookAngle();

         for (Player o : mc.level.players()) {
            if (o != mc.player) {
               Vec3 d = o.getEyePosition().subtract(eye);
               double dist = d.length();
               if (!(dist > 32.0) && !(dist < 0.5) && d.normalize().dot(look) > Math.cos(Math.toRadians(16.0)) && mc.player.hasLineOfSight(o)) {
                  return true;
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private void rate(Images.Pixels p, boolean selfie, boolean subject, int m, float zoom) {
      long sum = 0L;
      int[] a = p.argb();
      int step = Math.max(1, a.length / 4000);
      int n = 0;

      for (int i = 0; i < a.length; i += step) {
         int c = a[i];
         sum += ((c >> 16 & 0xFF) * 299 + (c >> 8 & 0xFF) * 587 + (c & 0xFF) * 114) / 1000;
         n++;
      }

      float lum = (float)sum / Math.max(1, n) / 255.0F;
      String light = lum > 0.42F ? "Good light" : (lum > 0.22F ? "Okay light" : "Low light");
      String frame;
      if (m == 0) {
         frame = "Nice and wide";
      } else if (selfie || zoom >= 2.0F) {
         frame = "Nice and close";
      } else if (subject) {
         frame = "Great subject";
      } else {
         frame = "Nice framing";
      }

      int s = 1;
      if (lum > 0.42F) {
         s++;
      }

      if (selfie || subject || zoom >= 2.0F || m == 0) {
         s++;
      }

      this.stars = Math.min(3, s);
      this.caption = light + " · " + frame;
      this.starsSounded = 0;
      this.ratingAt = System.currentTimeMillis();
   }

   private static int withAlpha(int argb, float a) {
      int al = Math.round((argb >>> 24) * Math.max(0.0F, Math.min(1.0F, a)));
      return al << 24 | argb & 16777215;
   }

   private static int tint(int f) {
      return switch (f) {
         case 1 -> 419381344;
         case 2 -> 587176240;
         case 3 -> 573612287;
         case 4, 5 -> 1434484864;
         default -> 0;
      };
   }

   private void vignette(G g, int x, int y, int w, int h) {
      for (int i = 0; i < 10; i++) {
         int a = (int)(60.0F * (1.0F - i / 10.0F)) << 24;
         g.fill(x + i * 2, y + i * 2, w - i * 4, 2, a);
         g.fill(x + i * 2, y + h - i * 2 - 2, w - i * 4, 2, a);
         g.fill(x + i * 2, y + i * 2 + 2, 2, h - i * 4 - 4, a);
         g.fill(x + w - i * 2 - 2, y + i * 2 + 2, 2, h - i * 4 - 4, a);
      }
   }

   private static Images.Pixels filtered(Images.Pixels p, int f) {
      return f == 0 ? p : process(p, f, false, false);
   }

   static Images.Pixels process(Images.Pixels p, int f, boolean night, boolean flash) {
      if (f == 0 && !night && !flash) {
         return p;
      } else {
         int[] in = p.argb();
         int[] out = new int[in.length];
         float gain = (night ? 1.35F : 1.0F) * (flash ? 1.15F : 1.0F);

         for (int i = 0; i < in.length; i++) {
            int c = in[i];
            float r = (c >> 16 & 0xFF) / 255.0F;
            float gr = (c >> 8 & 0xFF) / 255.0F;
            float b = (c & 0xFF) / 255.0F;
            if (night) {
               r = (float)Math.pow(r, 0.8);
               gr = (float)Math.pow(gr, 0.8);
               b = (float)Math.pow(b, 0.8);
            }

            r *= gain;
            gr *= gain;
            b *= gain;
            float l = r * 0.299F + gr * 0.587F + b * 0.114F;
            switch (f) {
               case 1:
                  r = l + (r - l) * 1.4F;
                  gr = l + (gr - l) * 1.4F;
                  b = l + (b - l) * 1.4F;
                  r = (r - 0.5F) * 1.08F + 0.5F;
                  gr = (gr - 0.5F) * 1.08F + 0.5F;
                  b = (b - 0.5F) * 1.08F + 0.5F;
                  break;
               case 2:
                  r *= 1.08F;
                  gr *= 1.02F;
                  b *= 0.88F;
                  break;
               case 3:
                  r *= 0.9F;
                  gr *= 1.0F;
                  b *= 1.1F;
                  break;
               case 4:
                  b = l;
                  gr = l;
                  r = l;
                  break;
               case 5:
                  float v = (l - 0.5F) * 1.45F + 0.47F;
                  b = v;
                  gr = v;
                  r = v;
            }

            out[i] = 0xFF000000 | clamp(r) << 16 | clamp(gr) << 8 | clamp(b);
         }

         return new Images.Pixels(out, p.w(), p.h());
      }
   }

   private static int clamp(float v) {
      return Math.max(0, Math.min(255, Math.round(v * 255.0F)));
   }

   @Override
   public boolean mouseClicked(double x, double y, int button) {
      int[] f = this.finder();
      this.dragX0 = x;
      this.swiping = G.in(x, y, f[0], f[1], f[2], f[3]) || y > 274.0 && y < 296.0;
      int cx = G.W / 2;
      int cy = G.H - 50;
      this.shutterDown = (x - cx) * (x - cx) + (y - cy) * (y - cy) < 484.0;
      return super.mouseClicked(x, y, button);
   }

   @Override
   public boolean mouseDragged(double x, double y, double dx, double dy) {
      return super.mouseDragged(x, y, dx, dy);
   }

   @Override
   public boolean mouseReleased(double x, double y, int button) {
      this.shutterDown = false;
      if (this.swiping && Math.abs(x - this.dragX0) > 18.0) {
         this.swiping = false;
         this.setMode(this.mode + (x < this.dragX0 ? 1 : -1));
         super.mouseReleased(x, y, button);
         return true;
      } else {
         this.swiping = false;
         return super.mouseReleased(x, y, button);
      }
   }

   @Override
   public boolean wantsHeldKeys() {
      return this.mode == SELFIE;
   }

   @Override
   public void heldKey(int key) {
      if (this.mode == SELFIE) {
         this.frame(key);
      }
   }

   /** Arrow keys move the head that way in the selfie preview. */
   private boolean frame(int key) {
      if (key == InputConstants.KEY_LEFT) {
         SelfieCam.nudgeFrame(-1, 0);
      } else if (key == InputConstants.KEY_RIGHT) {
         SelfieCam.nudgeFrame(1, 0);
      } else if (key == InputConstants.KEY_UP) {
         SelfieCam.nudgeFrame(0, 1);
      } else if (key == InputConstants.KEY_DOWN) {
         SelfieCam.nudgeFrame(0, -1);
      } else {
         return false;
      }

      return true;
   }

   private static boolean shiftDown() {
      //? if >=26.3 {
      /*// 26.x: key state is read without a window handle
      return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
      *///?} else {
      var window = Minecraft.getInstance().getWindow();
      return InputConstants.isKeyDown(window, InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(window, InputConstants.KEY_RSHIFT);
      //?}
   }

   @Override
   public boolean keyPressed(int key, int mods) {
      //? if >=26.2 {
      /*if (key == com.mojang.blaze3d.platform.InputConstants.KEY_SPACE || key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN) {
      *///?} else {
      if (key == 32 || key == 257) {
      //?}
         this.shutter();
         return true;
      } else if (this.mode == SELFIE && !shiftDown() && this.frame(key)) {
         return true;
      } else if (key == InputConstants.KEY_LEFT) {
         this.setMode(this.mode - 1);
         return true;
      } else if (key == InputConstants.KEY_RIGHT) {
         this.setMode(this.mode + 1);
         return true;
      } else {
         return false;
      }
   }
}
