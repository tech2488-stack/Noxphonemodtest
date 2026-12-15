package dev.phonemod.phone.apps;

import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.Sounds;
import dev.phonemod.phone.data.PhoneData;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.media.DynImage;
import dev.phonemod.phone.media.Images;
import dev.phonemod.phone.media.Photos;
import dev.phonemod.phone.media.Video;
import dev.phonemod.phone.net.Net;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.Theme;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class PhotosApp extends BaseApp {
   @Override
   public boolean takesAudioFocus() {
      return player != null && player.playing() && !player.muted() && player.hasSound();
   }

   private int openIndex = -1;
   private boolean sharing;
   private boolean confirmDelete;
   private boolean favoritesOnly;
   private boolean chrome = true;
   private float[] fromRect;
   private long heroStart;
   private boolean closing;
   private float swipe;
   private float swipeShown;
   private boolean swiping;
   private boolean panning;
   private double pressX;
   private double pressY;
   private double lastX;
   private double lastY;
   private long pressAt;
   private long lastTapAt;
   private float zoom = 1.0F;
   private float zoomShown = 1.0F;
   private float panX;
   private float panY;
   private final List<float[]> cellRects = new ArrayList<>();
   private List<Path> shownList = List.of();
   private float favAnim;
   private long heartPop;
   private Video.Player player;
   private int scrubY = -100;
   private boolean videoNow;
   private boolean scrubbing;
   private boolean scrubResume;

   public PhotosApp() {
      super("photos", "Photos");
   }

   @Override
   public String description() {
      return "Your camera roll";
   }

   @Override
   public boolean supportsLandscape() {
      return true;
   }

   @Override
   protected int pageDepth() {
      return this.sharing ? 1 : 0;
   }

   @Override
   protected Object pageKey() {
      return this.sharing;
   }

   @Override
   public boolean back() {
      if (this.sharing) {
         this.sharing = false;
         return true;
      } else if (this.openIndex >= 0) {
         this.closePhoto();
         return true;
      } else {
         return false;
      }
   }

   @Override
   public boolean lightStatusBar() {
      return this.openIndex >= 0 || Theme.dark();
   }

   @Override
   public boolean fullscreen() {
      return this.openIndex >= 0 && !this.chrome;
   }

   private List<Path> photos() {
      List<Path> all = Photos.list();
      if (!this.favoritesOnly) {
         return all;
      } else {
         List<Path> l = new ArrayList<>();

         for (Path p : all) {
            if (Settings.get().favorites.contains(p.getFileName().toString())) {
               l.add(p);
            }
         }

         return l;
      }
   }

   private void openPhoto(int i, float[] rect) {
      this.openIndex = i;
      this.fromRect = rect;
      this.heroStart = System.nanoTime();
      this.closing = false;
      this.confirmDelete = false;
      this.chrome = true;
      this.zoom = this.zoomShown = 1.0F;
      this.panX = this.panY = 0.0F;
      this.swipe = this.swipeShown = 0.0F;
   }

   private void closePhoto() {
      if (!this.closing) {
         if (this.player != null) {
            this.player.close();
            this.player = null;
         }

         this.closing = true;
         this.heroStart = System.nanoTime();
         this.zoom = 1.0F;
         this.panX = this.panY = 0.0F;
         this.fromRect = this.openIndex < this.cellRects.size() ? this.cellRects.get(this.openIndex) : null;
      }
   }

   private float heroT() {
      return Math.min(1.0F, (float)(System.nanoTime() - this.heroStart) / 1000000.0F / 320.0F);
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      this.shownList = this.photos();
      if (this.openIndex >= this.shownList.size()) {
         this.openIndex = this.shownList.isEmpty() ? -1 : this.shownList.size() - 1;
      }

      boolean overlay = this.openIndex >= 0;
      float t = this.heroT();
      float ease = 1.0F - (float)Math.pow(1.0F - t, 3.0);
      float showGrid = overlay ? (this.closing ? 1.0F : 1.0F - ease) : 1.0F;
      if (showGrid > 0.001F || !overlay) {
         this.drawGrid(g, overlay ? -1 : mx, overlay ? -1 : my);
      }

      if (overlay) {
         if (this.closing && t >= 1.0F) {
            this.openIndex = -1;
            this.closing = false;
            return;
         }

         float e = this.closing ? 1.0F - ease : ease;
         this.hits.clear();
         this.drawPhoto(g, e);
      }
   }

   private void drawGrid(G g, int mx, int my) {
      this.background(g);
      List<Path> photos = this.shownList;
      this.viewTop = 68;
      this.viewBottom = G.H - 6;
      int cols = G.W > G.H ? 5 : G.W >= 260 ? 4 : 3;
      int gap = 1;
      int cell = (G.W - (cols - 1) * gap) / cols;
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      this.cellRects.clear();
      int y = this.viewTop - (int)this.scroll;
      LocalDate lastDay = null;
      int col = 0;

      for (int i = 0; i < photos.size(); i++) {
         Path p = photos.get(i);
         LocalDate day = dayOf(p);
         if (day != null && !day.equals(lastDay)) {
            if (col != 0) {
               y += cell + gap;
               col = 0;
            }

            y += 4;
            g.text(dayLabel(day), 6.0F, y + 2, Theme.text(), 0.7F);
            y += 14;
            lastDay = day;
         }

         int x = col * (cell + gap);
         this.cellRects.add(new float[]{x, y, cell, cell});
         if (this.visible(y, cell)) {
            DynImage img = Images.file(p, 256);
            if (img != null) {
               g.cover(img.id, x, y, cell, cell, img.width(), img.height());
            } else {
               g.fill(x, y, cell, cell, Theme.bg2());
            }

            if (Video.isVideo(p)) {
               long ms = Video.durationMs(p);
               g.fill(x, y + cell - 12, cell, 12, 1426063360);
               g.right(ms / 60000L + ":" + String.format("%02d", ms / 1000L % 60L), x + cell - 3, y + cell - 9, -1, 0.5F);
            }

            if (Settings.get().favorites.contains(p.getFileName().toString())) {
               g.image(Ids.of("textures/ui/heart.png"), x + 3, y + cell - 11, 8.0F, 8.0F, 64, 64, -1);
            }

            int idx = i;
            float[] r = new float[]{x, y, cell, cell};
            this.hit(x, Math.max(y, this.viewTop), cell, cell, () -> this.openPhoto(idx, r));
         }

         if (++col == cols) {
            col = 0;
            y += cell + gap;
         }
      }

      if (col != 0) {
         y += cell + gap;
      }

      this.contentHeight = y + (int)this.scroll - this.viewTop + 8;
      g.unclip();
      g.fill(0, 0, G.W, this.viewTop, Theme.bg());
      g.text(this.favoritesOnly ? "Favorites" : "Library", 12.0F, 22.0F, Theme.text(), 1.6F);
      g.right(photos.size() + (photos.size() == 1 ? " photo" : " photos"), G.W - 10, 28.0F, Theme.sub(), 0.6F);
      int sx = 12;
      int sy = 48;
      int sw = G.W - 24;
      g.round(sx, sy, sw, 15, 7, Theme.field());
      float k = this.favAnim = this.favAnim + ((this.favoritesOnly ? 1.0F : 0.0F) - this.favAnim) * 0.3F;
      g.round(Math.round(sx + 1 + k * (sw / 2.0F - 1.0F)), sy + 1, sw / 2 - 1, 13, 6, Theme.dark() ? -10263706 : -1);
      g.center("All Photos", sx + sw / 4.0F, sy + 4, Theme.text(), 0.55F);
      g.center("Favorites", sx + sw * 3 / 4.0F, sy + 4, Theme.text(), 0.55F);
      this.hit(sx, sy, sw / 2, 15, () -> {
         this.favoritesOnly = false;
         this.scroll = this.scrollTarget = 0.0F;
      });
      this.hit(sx + sw / 2, sy, sw / 2, 15, () -> {
         this.favoritesOnly = true;
         this.scroll = this.scrollTarget = 0.0F;
      });
      g.hline(0, this.viewTop - 1, G.W, Theme.line());
      if (photos.isEmpty()) {
         g.center(this.favoritesOnly ? "No favorites yet" : "No photos yet", G.W / 2.0F, this.viewTop + 50, Theme.sub(), 0.8F);
         if (!this.favoritesOnly) {
            this.button(g, "Open Camera", G.W / 2 - 40, this.viewTop + 66, 80, 18, -16087809, -1, () -> Phone.get().open("camera"));
         }
      }
   }

   private static LocalDate dayOf(Path p) {
      String n = p.getFileName().toString();

      try {
         return LocalDate.parse(n.substring(0, 10));
      } catch (Exception var3) {
         return null;
      }
   }

   private static String dayLabel(LocalDate d) {
      LocalDate now = LocalDate.now();
      if (d.equals(now)) {
         return "Today";
      } else if (d.equals(now.minusDays(1L))) {
         return "Yesterday";
      } else {
         String s = d.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.getDefault())
            + ", "
            + d.getMonth().getDisplayName(TextStyle.SHORT, Locale.getDefault())
            + " "
            + d.getDayOfMonth();
         return d.getYear() == now.getYear() ? s : s + ", " + d.getYear();
      }
   }

   private void drawPhoto(G g, float e) {
      int bgA = Math.round(255.0F * e);
      g.fill(0, 0, G.W, G.H, bgA << 24);
      this.swipeShown = this.swipeShown + (this.swipe - this.swipeShown) * (this.swiping ? 0.7F : 0.28F);
      if (Math.abs(this.swipe - this.swipeShown) < 0.3F) {
         this.swipeShown = this.swipe;
      }

      this.zoomShown = this.zoomShown + (this.zoom - this.zoomShown) * 0.3F;
      if (Math.abs(this.zoom - this.zoomShown) < 0.002F) {
         this.zoomShown = this.zoom;
      }

      for (int k = -1; k <= 1; k++) {
         int idx = this.openIndex + k;
         if (idx >= 0 && idx < this.shownList.size()) {
            float off = k * (G.W + 12) + this.swipeShown;
            if (k == 0 || !(Math.abs(off) > G.W + 10)) {
               Path ip = this.shownList.get(idx);
               DynImage img = Images.file(ip, 1080);
               DynImage thumb = Images.file(ip, 256);
               DynImage use = img != null ? img : thumb;
               if (k == 0 && Video.isVideo(ip) && e >= 0.98F && !this.closing) {
                  if (this.player == null || !this.player.path.equals(ip)) {
                     if (this.player != null) {
                        this.player.close();
                     }

                     this.player = new Video.Player(ip);
                  }

                  this.player.update();
                  if (this.player.ready && this.player.image() != null) {
                     use = this.player.image();
                     this.videoNow = true;
                  }
               }

               if (use != null) {
                  float s = Math.min((float)G.W / use.width(), (float)(G.H - 40) / use.height());
                  float w = use.width() * s;
                  float h = use.height() * s;
                  float x = (G.W - w) / 2.0F + off;
                  float y = (G.H - h) / 2.0F;
                  if (k == 0) {
                     float z = this.zoomShown;
                     x = G.W / 2.0F - (G.W / 2.0F - x) * z + this.panX;
                     y = G.H / 2.0F - (G.H / 2.0F - y) * z + this.panY;
                     w *= z;
                     h *= z;
                     if (e < 1.0F && this.fromRect != null) {
                        float[] r = this.fromRect;
                        x = lerp(r[0], x, e);
                        y = lerp(r[1], y, e);
                        w = lerp(r[2], w, e);
                        h = lerp(r[3], h, e);
                     }
                  }

                  if (k == 0 && this.videoNow) {
                     this.player.draw(g, x, y, w, h, false);
                  } else {
                     g.image(use.id, x, y, w, h, use.width(), use.height());
                  }

                  if (k == 0) {
                     this.videoNow = false;
                  }
               }
            }
         }
      }

      if (!(e < 0.98F) && !this.closing) {
         Path cur = this.shownList.get(this.openIndex);
         boolean isVideo = Video.isVideo(cur);
         if (!isVideo && this.player != null) {
            this.player.close();
            this.player = null;
         }

         if (this.chrome) {
            if (isVideo && this.player != null && this.player.ready) {
               if (!this.player.playing()) {
                  g.circle(G.W / 2, G.H / 2, 18, -2013265920);
                  MusicApp.playIcon(g, G.W / 2 + 2, G.H / 2, 9, -1, true);
               }

               this.hit(G.W / 2 - 22, G.H / 2 - 22, 44, 44, this.player::toggle);
               int sy = G.H - 56;
               float f = this.player.durationMs() == 0L ? 0.0F : (float)this.player.position() / (float)this.player.durationMs();
               g.round(12, sy, G.W - 24, 3, 2, 1442840575);
               g.round(12, sy, Math.max(3, Math.round((G.W - 24) * f)), 3, 2, -1);
               g.text(fmt(this.player.position()), 12.0F, sy - 9, -855638017, 0.45F);
               g.right(fmt(this.player.durationMs()), G.W - 12, sy - 9, -855638017, 0.45F);
               this.scrubY = sy;
               this.hit(12, sy - 6, G.W - 24, 14, () -> {});
            } else {
               this.scrubY = -100;
            }

            g.fill(0, 0, G.W, 40, -872415232);
            g.text("<", 8.0F, 24.0F, -16087809, 1.1F);
            g.text("Library", 17.0F, 25.0F, -16087809, 0.8F);
            this.hit(0, 18, 70, 22, this::closePhoto);
            LocalDate d = dayOf(cur);
            if (d != null) {
               g.center(dayLabel(d), G.W / 2.0F, 22.0F, -1, 0.7F);
            }

            String name = cur.getFileName().toString();
            if (name.length() >= 19) {
               g.center(name.substring(11, 16).replace('-', ':'), G.W / 2.0F, 31.0F, -1426063361, 0.5F);
            }

            if (this.sharing) {
               this.drawShare(g);
            } else {
               int yx = G.H - 36;
               g.fill(0, yx - 6, G.W, 42, -872415232);
               boolean fav = Settings.get().favorites.contains(name);
               if (!isVideo) {
                  this.icon(g, "share", G.W * 1 / 8, yx + 6, -16087809, () -> this.sharing = true);
               }

               this.icon(g, fav ? "heart" : "heart_line", G.W * 3 / 8, yx + 6, fav ? -51361 : -16087809, () -> {
                  if (!Settings.get().favorites.remove(name)) {
                     Settings.get().favorites.add(name);
                  }

                  Settings.get().save();
                  this.heartPop = System.currentTimeMillis();
                  Sounds.play(Sounds.TAP, 1.3F, 0.4F);
               });
               if (!isVideo) {
                  this.icon(g, "wallpaper", G.W * 5 / 8, yx + 6, -16087809, () -> {
                     Settings sx = Settings.get();
                     sx.wallpaper = "p:" + cur.getFileName();
                     sx.save();
                     Phone.get().notify("Settings", "Wallpaper set", null, "settings", null);
                  });
               }

               this.icon(g, "trash", G.W * 7 / 8, yx + 6, -16087809, () -> this.confirmDelete = true);
               if (this.confirmDelete) {
                  g.fill(0, 0, G.W, G.H, 1711276032);
                  this.hit(0, 0, G.W, G.H, () -> this.confirmDelete = false);
                  int sy = G.H - 92;
                  g.round(8, sy, G.W - 16, 46, 12, -265540562);
                  g.center("This photo will be deleted.", G.W / 2.0F, sy + 8, -7434605, 0.55F);
                  g.hline(8, sy + 22, G.W - 16, -12961220);
                  g.center("Delete Photo", G.W / 2.0F, sy + 30, -50384, 0.8F);
                  this.hit(8, sy + 22, G.W - 16, 24, () -> {
                     Photos.delete(cur);
                     this.confirmDelete = false;
                     List<Path> now = this.photos();
                     if (now.isEmpty()) {
                        this.openIndex = -1;
                     } else {
                        this.openIndex = Math.min(this.openIndex, now.size() - 1);
                     }
                  });
                  g.round(8, sy + 50, G.W - 16, 24, 12, -265540562);
                  g.center("Cancel", G.W / 2.0F, sy + 58, -16087809, 0.8F);
                  this.hit(8, sy + 50, G.W - 16, 24, () -> this.confirmDelete = false);
               }
            }
         }
      } else {
         if (this.player != null) {
            this.player.close();
            this.player = null;
         }
      }
   }

   @Override
   public void onClose() {
      if (this.player != null) {
         this.player.close();
         this.player = null;
      }
   }

   private static String fmt(long ms) {
      return ms / 60000L + ":" + String.format("%02d", ms / 1000L % 60L);
   }

   private void icon(G g, String name, int cx, int cy, int color, Runnable r) {
      float s = 13.0F;
      if (name.startsWith("heart") && System.currentTimeMillis() - this.heartPop < 300L) {
         float t = (float)(System.currentTimeMillis() - this.heartPop) / 300.0F;
         s *= 1.0F + 0.35F * (float)Math.sin(t * Math.PI);
      }

      g.image(Ids.of("textures/ui/" + name + ".png"), cx - s / 2.0F, cy - s / 2.0F + 2.0F, s, s, 64, 64, color);
      this.hit(cx - 14, cy - 10, 28, 26, r);
   }

   private static float lerp(float a, float b, float t) {
      return a + (b - a) * t;
   }

   @Override
   public boolean mouseClicked(double x, double y, int button) {
      if (this.openIndex >= 0 && !this.sharing && !this.confirmDelete && !this.closing) {
         this.pressX = this.lastX = x;
         this.pressY = this.lastY = y;
         this.pressAt = System.currentTimeMillis();
         this.swiping = false;
         this.panning = false;
         if (this.player != null && this.chrome && Math.abs(y - this.scrubY) < 8.0) {
            this.scrubbing = true;
            this.scrubResume = this.player.playing();
            this.player.pause();
            this.player.seek((float)((x - 12.0) / (G.W - 24)));
            return true;
         } else {
            return super.mouseClicked(x, y, button);
         }
      } else {
         return super.mouseClicked(x, y, button);
      }
   }

   @Override
   public boolean mouseDragged(double x, double y, double dx, double dy) {
      if (this.openIndex < 0 || this.sharing || this.confirmDelete || this.closing) {
         return super.mouseDragged(x, y, dx, dy);
      } else if (this.scrubbing) {
         this.player.seek((float)((x - 12.0) / (G.W - 24)));
         return true;
      } else {
         double mx = x - this.lastX;
         double my = y - this.lastY;
         this.lastX = x;
         this.lastY = y;
         if (this.zoom > 1.01F) {
            this.panning = true;
            this.panX += (float)mx;
            this.panY += (float)my;
            return true;
         } else {
            if (!this.swiping && Math.abs(x - this.pressX) > 5.0) {
               this.swiping = true;
            }

            if (this.swiping) {
               float d = (float)(x - this.pressX);
               if (this.openIndex == 0 && d > 0.0F || this.openIndex == this.shownList.size() - 1 && d < 0.0F) {
                  d *= 0.35F;
               }

               this.swipe = d;
            } else if (y - this.pressY > 40.0) {
               this.closePhoto();
            }

            return true;
         }
      }
   }

   @Override
   public boolean mouseReleased(double x, double y, int button) {
      if (this.openIndex >= 0 && !this.sharing && !this.confirmDelete && !this.closing) {
         this.cancelPress();
         if (this.scrubbing) {
            this.scrubbing = false;
            if (this.scrubResume && this.player != null) {
               this.player.play();
            }

            return true;
         } else if (this.swiping) {
            this.swiping = false;
            float d = (float)(x - this.pressX);
            if (d < -50.0F && this.openIndex < this.shownList.size() - 1) {
               this.openIndex++;
               this.swipeShown = this.swipeShown + (G.W + 12);
            } else if (d > 50.0F && this.openIndex > 0) {
               this.openIndex--;
               this.swipeShown = this.swipeShown - (G.W + 12);
            }

            this.swipe = 0.0F;
            return true;
         } else if (this.panning) {
            this.panning = false;
            return true;
         } else {
            boolean tapped = Math.abs(x - this.pressX) + Math.abs(y - this.pressY) < 5.0;
            if (tapped) {
               for (int i = this.hits.size() - 1; i >= 0; i--) {
                  BaseApp.Hit h = this.hits.get(i);
                  if (G.in(x, y, h.x(), h.y(), h.w(), h.h())) {
                     h.action().run();
                     return true;
                  }
               }

               long now = System.currentTimeMillis();
               if (now - this.lastTapAt < 300L) {
                  this.zoom = this.zoom > 1.01F ? 1.0F : 2.2F;
                  this.panX = this.panY = 0.0F;
                  this.lastTapAt = 0L;
               } else {
                  this.lastTapAt = now;
                  this.chrome = !this.chrome;
               }
            }

            return true;
         }
      } else {
         return super.mouseReleased(x, y, button);
      }
   }

   @Override
   public boolean mouseScrolled(double x, double y, double amount) {
      if (this.openIndex >= 0 && !this.sharing) {
         this.zoom = Math.max(1.0F, Math.min(4.0F, this.zoom * (float)Math.pow(1.15, amount)));
         if (this.zoom <= 1.01F) {
            this.zoom = 1.0F;
            this.panX = this.panY = 0.0F;
         }

         return true;
      } else {
         return super.mouseScrolled(x, y, amount);
      }
   }

   @Override
   public boolean keyPressed(int key, int mods) {
      if (this.openIndex >= 0 && !this.sharing) {
         //? if >=26.2 {
         /*if (key == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT && this.openIndex < this.shownList.size() - 1) {
         *///?} else {
         if (key == 262 && this.openIndex < this.shownList.size() - 1) {
         //?}
            this.openIndex++;
            this.swipeShown = this.swipeShown + (G.W + 12);
            return true;
         }

         //? if >=26.2 {
         /*if (key == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT && this.openIndex > 0) {
         *///?} else {
         if (key == 263 && this.openIndex > 0) {
         //?}
            this.openIndex--;
            this.swipeShown = this.swipeShown - (G.W + 12);
            return true;
         }
      }

      return false;
   }

   public void openFirst() {
      if (!Photos.list().isEmpty()) {
         this.openPhoto(0, new float[]{0.0F, 86.0F, G.W / 3.0F, G.W / 3.0F});
      }
   }

   private void drawShare(G g) {
      int top = G.H / 2;
      g.fill(0, 0, G.W, G.H, 1426063360);
      g.round(0, top, G.W, G.H - top + 20, 14, Theme.bg2());
      g.text("Send to", 12.0F, top + 10, Theme.text(), 0.85F);
      g.right("Cancel", G.W - 12, top + 11, -16087809, 0.7F);
      this.hit(G.W - 50, top + 4, 50, 18, () -> this.sharing = false);
      int y = top + 26;
      List<PhoneData.Person> people = PhoneData.get().sortedContacts();
      if (people.isEmpty()) {
         g.center("No contacts yet", G.W / 2.0F, y + 20, Theme.sub(), 0.7F);
      }

      Path photo = this.shownList.get(this.openIndex);

      for (PhoneData.Person p : people) {
         if (y > G.H - 30) {
            break;
         }

         g.face(p.id(), p.name, 12, y, 18);
         g.text(p.name, 36.0F, y + 5, Theme.text(), 0.75F);
         String id = p.uuid;
         this.hit(0, y - 2, G.W, 22, () -> {
            Net.sendPhoto(id, photo);
            this.sharing = false;
            Phone.get().notify("Messages", "Photo sent to " + p.name, null, "messages", null);
         });
         y += 24;
      }
   }
}
