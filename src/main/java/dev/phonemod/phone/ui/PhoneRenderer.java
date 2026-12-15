package dev.phonemod.phone.ui;

import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.api.App;
import dev.phonemod.phone.apps.CallApp;
import dev.phonemod.phone.apps.LockApp;
import dev.phonemod.phone.call.CallManager;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.net.RelayClient;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
//? if >=26.2 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
//?}
import org.joml.Matrix3x2fStack;

public final class PhoneRenderer {
   public static final int BEZEL = 4;
   public static final int CASE = 5;
   public static final float OUTER_R = 4.0F;
   public static final float SCREEN_R = 1.0F;
   public static final int OUT_W = 198;
   public static final int OUT_H = 398;

   private PhoneRenderer() {
   }

   //? if >=26.2 {
   /*public static void renderScreen(GuiGraphicsExtractor gg, float k, int mx, int my, float pt) {
   *///?} else {
   public static void renderScreen(GuiGraphics gg, float k, int mx, int my, float pt) {
   //?}
      renderScreen(gg, k, mx, my, pt, false);
   }

   //? if >=26.2 {
   /*public static void renderScreen(GuiGraphicsExtractor gg, float k, int mx, int my, float pt, boolean turned) {
   *///?} else {
   public static void renderScreen(GuiGraphics gg, float k, int mx, int my, float pt, boolean turned) {
   //?}
      Matrix3x2fStack pose = gg.pose();
      pose.pushMatrix();
      pose.scale(k, k);
      if (turned) {
         pose.translate(G.shortSide, 0.0F);
         pose.rotate((float) (Math.PI / 2));
      }

      pose.translate(G.insetX, G.insetY);
      drawScreen(new G(gg, k), mx, my, pt);
      pose.popMatrix();
   }

   private static void drawScreen(G g, int mx, int my, float pt) {
      Phone phone = Phone.get();
      App app = phone.current();
      g.clip(0, 0, G.W, G.H);
      g.fill(0, 0, G.W, G.H, -16777216);
      float oa = phone.openAnimPrev + (phone.openAnim - phone.openAnimPrev) * pt;
      Matrix3x2fStack pose = g.g.pose();
      pose.pushMatrix();
      if (oa < 1.0F) {
         float e = 1.0F - (1.0F - oa) * (1.0F - oa);
         float s = 0.9F + 0.1F * e;
         pose.translate(G.W / 2.0F, G.H / 2.0F);
         pose.scale(s, s);
         pose.translate(-G.W / 2.0F, -G.H / 2.0F);
      }

      try {
         float ap = phone.animProgress();
         if (Switcher.isOpen()) {
            Switcher.render(g, pt);
         } else if (phone.anim == Phone.Anim.OPEN && app == phone.animApp) {
            zoomApp(g, phone, app, ease(ap), mx, my, pt);
         } else if (phone.anim == Phone.Anim.CLOSE && app == phone.home && phone.animApp != null) {
            zoomApp(g, phone, phone.animApp, 1.0F - ease(ap), mx, my, pt);
         } else if (phone.anim == Phone.Anim.UNLOCK) {
            float e = Phone.unlockFrom + (1.0F - Phone.unlockFrom) * ease(ap);
            scaled(g, 1.12F - 0.12F * e, () -> app.render(g, mx, my, pt));
            pose.pushMatrix();
            pose.translate(0.0F, -e * G.H);
            phone.lock.render(g, -1, -1, pt);
            pose.popMatrix();
         } else if (app == phone.lock && LockApp.shown() > 0.5F) {
            float e = Math.min(1.0F, LockApp.shown() / G.H);
            scaled(g, 1.12F - 0.12F * e, () -> phone.home.render(g, -1, -1, pt));
            app.render(g, mx, my, pt);
         } else {
            app.render(g, mx, my, pt);
         }
      } catch (Throwable var12) {
         g.fill(0, 0, G.W, G.H, -13631488);
         g.text("App crashed:", 8, 40, -1);
         int yy = 52;

         for (String l : g.wrap(String.valueOf(var12), G.W - 16, 0.7F)) {
            g.text(l, 8.0F, yy, -21846, 0.7F);
            yy += 8;
         }
      }

      pose.popMatrix();
      ControlCenter.render(g, pt);
      if (!app.fullscreen() || ControlCenter.active()) {
         statusBar(g, app.lightStatusBar() || ControlCenter.active());
      }

      island(g);
      if (app != phone.lock) {
         banners(g);
      }

      g.round(G.W / 2 - 34, G.H - 7, 68, 3, 2, !app.lightStatusBar() && app != phone.home && app != phone.lock ? -16777216 : -1);
      g.unclip();
      float br = Settings.get().brightness;
      if (br < 0.99F) {
         g.fill(0, 0, G.W, G.H, (int)((1.0F - br) * 200.0F) << 24);
      }

      cornerMask(g, 0, 0, G.W, G.H, Math.round(1.0F), -16053492);
   }

   private static float ease(float t) {
      return 1.0F - (float)Math.pow(1.0F - t, 3.2);
   }

   private static void scaled(G g, float s, Runnable draw) {
      Matrix3x2fStack pose = g.g.pose();
      pose.pushMatrix();
      pose.translate(G.W / 2.0F, G.H / 2.0F);
      pose.scale(s, s);
      pose.translate(-G.W / 2.0F, -G.H / 2.0F);
      draw.run();
      pose.popMatrix();
   }

   private static void zoomApp(G g, Phone phone, App app, float e, int mx, int my, float pt) {
      scaled(g, 1.0F + 0.1F * e, () -> phone.home.render(g, -1, -1, pt));
      g.fill(0, 0, G.W, G.H, (int)(e * 70.0F) << 24);
      if (e >= 0.985F) {
         app.render(g, -1, -1, pt);
      } else {
         float[] r = phone.animRect != null ? phone.animRect : new float[]{G.W / 2.0F - 17.0F, G.H / 2.0F - 17.0F, 34.0F, 34.0F};
         float x = lerp(r[0], 0.0F, e);
         float y = lerp(r[1], 0.0F, e);
         float w = lerp(r[2], G.W, e);
         float h = lerp(r[3], G.H, e);
         int rad = Math.round(Math.min(lerp(8.0F, 1.0F, e), Math.min(w, h) / 2.0F));
         g.round(Math.round(x), Math.round(y), Math.max(1, Math.round(w)), Math.max(1, Math.round(h)), rad, app.splashColor());
         float ia = Math.max(0.0F, Math.min(1.0F, 1.15F - e * 1.6F));
         if (ia > 0.0F) {
            float is = Math.min(Math.min(w, h), 34.0F * (1.0F + e));
            g.image(app.icon(), x + w / 2.0F - is / 2.0F, y + h / 2.0F - is / 2.0F, is, is, 128, 128, (int)(ia * 255.0F) << 24 | 16777215);
         }
      }
   }

   private static float lerp(float a, float b, float t) {
      return a + (b - a) * t;
   }

   private static void cornerMask(G g, int x, int y, int w, int h, int r, int color) {
      for (int i = 0; i < r; i++) {
         double dy = r - i - 0.5;
         int inset = (int)Math.round(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
         if (inset > 0) {
            g.fill(x, y + i, inset, 1, color);
            g.fill(x + w - inset, y + i, inset, 1, color);
            g.fill(x, y + h - i - 1, inset, 1, color);
            g.fill(x + w - inset, y + h - i - 1, inset, 1, color);
         }
      }
   }

   private static void island(G g) {
      CallManager cm = CallManager.get();
      if (cm.busy() && cm.state() != CallManager.State.ENDED && !(Phone.get().current() instanceof CallApp)) {
         int x0 = 40;
         int w = 70;
         g.round(x0, 5, w, 13, 7, -16777216);
         g.circle(x0 + 9, 11, 3, cm.sharingScreen() ? 0xffff453a : cm.capturing() ? 0xFFFF9F0A : -13577896);
         g.right(cm.sharingScreen() ? "Sharing" : cm.inCall() ? cm.durationText() : "Calling", x0 + w - 6, 8.0F, -13577896, 0.6F);
      }
   }

   private static final DateTimeFormatter CLOCK_12 = DateTimeFormatter.ofPattern("h:mm");
   private static final DateTimeFormatter CLOCK_24 = DateTimeFormatter.ofPattern("H:mm");
   private static int lastMinute = -1;
   private static String clockText;

   public static String time() {
      LocalTime t = LocalTime.now();
      boolean full = Settings.get().use24h;
      int minute = t.getHour() * 60 + t.getMinute() + (full ? 1440 : 0);
      if (minute != lastMinute) {
         clockText = t.format(full ? CLOCK_24 : CLOCK_12);
         lastMinute = minute;
      }
      return clockText;
   }

   private static void statusBar(G g, boolean light) {
      int c = light ? -1 : -16777216;
      Matrix3x2fStack pose = g.g.pose();
      pose.pushMatrix();
      pose.translate(0.0F, 1.5F);
      g.text(time(), 15.0F, 7.5F, c, 0.75F);
      int x = G.W + 2;
      boolean online = RelayClient.get().connected();
      int wc = online ? c : c & 16777215 | 1426063360;
      int wx = x - 24;
      g.fill(wx + 3, 14, 2, 1, wc);
      g.fill(wx + 2, 12, 4, 1, wc);
      g.fill(wx + 1, 10, 6, 1, wc);
      g.fill(wx, 8, 8, 1, wc);
      if (Settings.get().dnd != 0) {
         g.image(Ids.of("textures/ui/moon.png"), x - 52, 7.0F, 9.0F, 9.0F, 64, 64, light ? -1 : -10593050);
      }

      int sx = x - 38;

      for (int i = 0; i < 4; i++) {
         g.fill(sx + i * 3, 14 - i * 2, 2, 1 + i * 2, c);
      }

      pose.popMatrix();
   }

   private static void banners(G g) {
      List<Phone.Banner> list = Phone.get().banners();
      int y = 24;

      for (Phone.Banner b : list) {
         float age = b.age();
         float t = Math.min(1.0F, age / 0.45F);
         float u = t - 1.0F;
         float slide = 1.0F + 2.2F * u * u * u + 1.2F * u * u;
         float leave = (float)b.duration / 1000.0F - age;
         if (leave < 0.3F) {
            float q = Math.max(0.0F, leave / 0.3F);
            slide = q * q * (3.0F - 2.0F * q);
         }

         int by = Math.round(y - (1.0F - slide) * 60.0F);
         drawBanner(g, b, 6, by, G.W - 12);
         y += 40;
      }
   }

   public static void drawBanner(G g, Phone.Banner b, int x, int y, int w) {
      g.round(x, y, w, 36, 10, Theme.dark() ? -265277389 : -218827530);
      if (b.face != null) {
         g.face(b.face, b.title, x + 7, y + 7, 22);
      } else if (b.appId != null && Phone.get().app(b.appId) != null) {
         g.image(Phone.get().app(b.appId).icon(), x + 7, y + 7, 22.0F, 22.0F, 128, 128);
      }

      int tc = Theme.dark() ? -1 : -16777216;
      g.text(g.ellipsize(b.title, w - 70, 0.75F), x + 35, y + 8, tc, 0.75F);
      g.right("now", x + w - 7, y + 8, Theme.sub(), 0.6F);
      g.text(g.ellipsize(b.body, w - 44, 0.7F), x + 35, y + 20, Theme.dark() ? -3355444 : -13421773, 0.7F);
   }

   public static Phone.Banner bannerAt(double px, double py) {
      int y = 24;

      for (Phone.Banner b : Phone.get().banners()) {
         if (G.in(px, py, 6, y, G.W - 12, 36)) {
            return b;
         }

         y += 40;
      }

      return null;
   }

   //? if >=26.2 {
   /*public static void renderHudBanners(GuiGraphicsExtractor gg) {
   *///?} else {
   public static void renderHudBanners(GuiGraphics gg) {
   //?}
      List<Phone.Banner> list = Phone.get().hudBanners();
      if (!list.isEmpty()) {
         Matrix3x2fStack pose = gg.pose();
         pose.pushMatrix();
         float s = 0.9F;
         pose.translate(4.0F, 4.0F);
         pose.scale(s, s);
         G g = new G(gg, s);
         int y = 0;

         for (Phone.Banner b : list) {
            float age = b.age();
            float slide = Math.min(1.0F, age * 5.0F);
            float leave = (float)b.duration / 1000.0F - age;
            if (leave < 0.25F) {
               slide = Math.max(0.0F, leave * 4.0F);
            }

            int bx = (int)(-(1.0F - slide) * 190.0F);
            drawBanner(g, b, bx, y, 170);
            y += 40;
         }

         pose.popMatrix();
      }
   }

   public static int darken(int argb, float f) {
      int r = (int)((argb >> 16 & 0xFF) * f);
      int gr = (int)((argb >> 8 & 0xFF) * f);
      int b = (int)((argb & 0xFF) * f);
      return 0xFF000000 | r << 16 | gr << 8 | b;
   }
}
