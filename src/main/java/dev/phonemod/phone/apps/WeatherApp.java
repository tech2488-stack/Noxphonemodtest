package dev.phonemod.phone.apps;

import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.ui.G;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

public final class WeatherApp extends BaseApp {
   private static final String[] MOON = new String[]{
      "Full Moon", "Waning Gibbous", "Last Quarter", "Waning Crescent", "New Moon", "Waxing Crescent", "First Quarter", "Waxing Gibbous"
   };

   public WeatherApp() {
      super("weather", "Weather");
   }

   @Override
   public String description() {
      return "The weather where you are";
   }

   @Override
   public boolean lightStatusBar() {
      return true;
   }

   @Override
   public int splashColor() {
      return -12944427;
   }

   static int fahrenheit(float biome) {
      // Biome temperature is a climate index. Snow starts below 0.15.
      float t = Math.clamp(biome, -1F, 2F);
      return Math.round(t <= 0.8F ? 32 + (t - 0.15F) * 60 : 71 + (t - 0.8F) * 30);
   }

   public static WeatherApp.Now now() {
      return read();
   }

   private static WeatherApp.Now read() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null) {
         Level lv = mc.level;
         BlockPos pos = mc.player.blockPosition();
         Holder<Biome> biome = lv.getBiome(pos);
         String place = biome.unwrapKey().map(k -> pretty(k.identifier().getPath())).orElse("Somewhere");
         float t = biome.value().getBaseTemperature();
         float height = Math.max(0, pos.getY() - 80) * 0.00125F;
         int temp = fahrenheit(t - height);
         boolean rain = lv.isRaining();
         boolean thunder = lv.isThundering();
         boolean snow = rain && t - height < 0.15F;
         boolean dry = t > 1.5F;
         if (dry) {
            rain = false;
            snow = false;
            thunder = false;
         }

         String dim = lv.dimension().identifier().getPath();
         //? if >=26.2 {
         /*long dt = lv.getOverworldClockTime();
         *///?} else {
         long dt = lv.getDayTime();
         //?}
         double hour = (dt + 6000L) % 24000L / 1000.0;
         int moon = (int)(dt / 24000L % 8L);
         String cond = thunder ? "Thunderstorms" : (snow ? "Snow" : (rain ? "Rain" : (hour > 6.0 && hour < 18.5 ? "Sunny" : "Clear")));
         if (!dim.equals("overworld")) {
            cond = dim.equals("the_nether") ? "Scorching" : "Void";
            temp = dim.equals("the_nether") ? 140 : -20;
         }

         return new WeatherApp.Now(place, temp, cond, rain, thunder, snow, hour, dt / 24000L + 1L, moon, dim);
      } else {
         return new WeatherApp.Now("Nowhere", 70, "Clear", false, false, false, 12.0, 1L, 0, "overworld");
      }
   }

   private static String pretty(String id) {
      StringBuilder b = new StringBuilder();

      for (String w : id.split("_")) {
         if (!w.isEmpty()) {
            if (b.length() > 0) {
               b.append(' ');
            }

            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
         }
      }

      return b.toString();
   }

   private static int[] sky(double h, boolean rain, String dim) {
      if (dim.equals("the_nether")) {
         return new int[]{-11923954, -7722480};
      } else if (dim.equals("the_end")) {
         return new int[]{-15594978, -14017986};
      } else {
         int[] day = new int[]{-13731630, -8538644};
         int[] dusk = new int[]{-12895366, -1538726};
         int[] night = new int[]{-16315618, -15063728};
         int[] a;
         int[] b;
         float t;
         if (h >= 7.0 && h < 17.5) {
            a = day;
            b = day;
            t = 0.0F;
         } else if (h >= 17.5 && h < 19.0) {
            a = day;
            b = dusk;
            t = (float)((h - 17.5) / 1.5);
         } else if (h >= 19.0 && h < 20.5) {
            a = dusk;
            b = night;
            t = (float)((h - 19.0) / 1.5);
         } else if (h >= 4.5 && h < 5.5) {
            a = night;
            b = dusk;
            t = (float)(h - 4.5);
         } else if (h >= 5.5 && h < 7.0) {
            a = dusk;
            b = day;
            t = (float)((h - 5.5) / 1.5);
         } else {
            a = night;
            b = night;
            t = 0.0F;
         }

         int top = mix(a[0], b[0], t);
         int bot = mix(a[1], b[1], t);
         if (rain) {
            top = mix(top, -12959152, 0.6F);
            bot = mix(bot, -10853264, 0.6F);
         }

         return new int[]{top, bot};
      }
   }

   private static int mix(int a, int b, float t) {
      int r = (int)((a >> 16 & 0xFF) * (1.0F - t) + (b >> 16 & 0xFF) * t);
      int g = (int)((a >> 8 & 0xFF) * (1.0F - t) + (b >> 8 & 0xFF) * t);
      int bl = (int)((a & 0xFF) * (1.0F - t) + (b & 0xFF) * t);
      return 0xFF000000 | r << 16 | g << 8 | bl;
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      WeatherApp.Now n = read();
      int[] sky = sky(n.hour, n.rain, n.dim);

      for (int y = 0; y < G.H; y += 4) {
         g.fill(0, y, G.W, 4, mix(sky[0], sky[1], (float)y / G.H));
      }

      long ms = System.currentTimeMillis();
      boolean night = n.hour < 5.5 || n.hour > 19.5;
      if (night && !n.rain && n.dim.equals("overworld")) {
         for (int i = 0; i < 40; i++) {
            int sx = i * 73 % G.W;
            int sy = i * 131 % 170 + 4;
            int a = (int)(120.0 + 120.0 * Math.sin(ms / 600.0 + i));
            g.fill(sx, sy, 1, 1, Math.max(30, Math.min(255, a)) << 24 | 16777215);
         }
      }

      if (n.rain || n.snow) {
         for (int i = 0; i < 60; i++) {
            float speed = n.snow ? 0.02F : 0.18F;
            float fx = (i * 37 % G.W + (n.snow ? (float)Math.sin(ms / 900.0 + i) * 6.0F : -((float)ms * speed * 0.25F) % 40.0F)) % G.W;
            float fy = (i * 97 % G.H + (float)ms * speed) % G.H;
            if (n.snow) {
               g.fill(Math.round((fx + G.W) % G.W), Math.round(fy), 2, 2, -855638017);
            } else {
               g.fill(Math.round((fx + G.W) % G.W), Math.round(fy), 1, 6, -1999576833);
            }
         }

         if (n.thunder && ms / 100L % 47L == 0L) {
            g.fill(0, 0, G.W, G.H, 1442840575);
         }
      }

      int y = 40;
      g.center("MY LOCATION", G.W / 2.0F, y, -570425345, 0.5F);
      g.center(n.place, G.W / 2.0F, y + 8, -1, 1.1F);
      g.center(n.temp + "°F", G.W / 2.0F, y + 22, -1, 4.5F);
      g.center(n.cond, G.W / 2.0F, y + 66, -285212673, 0.8F);
      g.center("H:" + (n.temp + 6) + "°  L:" + (n.temp - 9) + "°", G.W / 2.0F, y + 77, -285212673, 0.7F);
      int cy = y + 96;
      this.card(g, cy, 62);
      g.text(nextChange(n), 18.0F, cy + 6, -570425345, 0.5F);
      g.hline(18, cy + 16, G.W - 36, 872415231);
      int cells = G.W >= 260 ? 9 : 6;
      int cw = (G.W - 32) / cells;

      for (int ix = 0; ix < cells; ix++) {
         double h = (Math.floor(n.hour) + ix) % 24.0;
         int cx = 16 + ix * cw + cw / 2;
         String lbl = ix == 0 ? "Now" : (Settings.get().use24h ? String.valueOf((int)h) : ((int)h % 12 == 0 ? 12 : (int)h % 12) + (h < 12.0 ? "AM" : "PM"));
         g.center(lbl, cx, cy + 21, -1, 0.5F);
         weatherIcon(g, cx, cy + 37, n, h);
         int temp = n.temp + (int)Math.round(4.0 * Math.sin((h - 9.0) / 24.0 * Math.PI * 2.0));
         g.center(temp + "°", cx, cy + 49, -1, 0.6F);
      }

      int dy = cy + 68;
      int half = (G.W - 28) / 2;
      this.smallCard(g, 10, dy, half, "MOON", MOON[n.moon], moonIcon(n.moon));
      this.smallCard(g, 18 + half, dy, half, "DAY", String.valueOf(n.day), null);
      int dy2 = dy + 50;
      int sunset = 18;
      int sunrise = 6;
      boolean up = n.hour >= sunrise && n.hour < sunset;
      this.smallCard(g, 10, dy2, half, up ? "SUNSET" : "SUNRISE", ClockApp.fmtTime(up ? 18 : 6, up ? 30 : 0), null);
      this.smallCard(g, 18 + half, dy2, half, "FEELS LIKE", n.temp + (n.rain ? -4 : 2) + "°", null);
      this.contentHeight = 0;
   }

   private void card(G g, int y, int h) {
      g.round(10, y, G.W - 20, h, 12, 855638016);
   }

   private void smallCard(G g, int x, int y, int w, String title, String value, int[] moon) {
      g.round(x, y, w, 44, 12, 855638016);
      g.text(title, x + 8, y + 6, -1140850689, 0.45F);
      g.text(value, x + 8, y + 18, -1, value.length() > 8 ? 0.7F : 1.2F);
      if (moon != null) {
         int cx = x + w - 14;
         int cy = y + 30;
         g.circle(cx, cy, 7, -12959926);
         g.circle(cx, cy, 7, -1514280);
         if (moon[0] != 0) {
            g.circle(cx + moon[0], cy, 7, -13946822);
         }
      }
   }

   private static int[] moonIcon(int phase) {
      int[] off = new int[]{0, 9, 7, 4, 1, -4, -7, -9};
      return new int[]{phase == 0 ? 0 : off[phase]};
   }

   private static String nextChange(WeatherApp.Now n) {
      if (!n.dim.equals("overworld")) {
         return n.dim.equals("the_nether") ? "No weather down here, just heat." : "Nothing changes in the End.";
      } else if (n.thunder) {
         return "Thunderstorms right now. Stay under cover.";
      } else if (n.snow) {
         return "Snow is falling here.";
      } else if (n.rain) {
         return "Rain right now.";
      } else {
         double toNight = n.hour < 18.5 ? 18.5 - n.hour : 24.0 - n.hour + 18.5;
         int realMin = (int)Math.round(toNight * 50.0 / 60.0);
         return n.hour >= 6.0 && n.hour < 18.5 ? "Clear. Mobs come out in about " + realMin + " min." : "Clear night. Watch for mobs.";
      }
   }

   public static void weatherIcon(G g, int cx, int cy, WeatherApp.Now n, double h) {
      boolean day = h >= 6.0 && h < 18.5;
      if (!n.rain && !n.snow) {
         if (day) {
            g.circle(cx, cy, 4, -10742);
         } else {
            g.circle(cx, cy, 4, -1514280);
            g.circle(cx + 2, cy - 1, 4, -15063728);
         }
      } else {
         cloud(g, cx, cy - 2, -1511692);

         for (int i = -1; i <= 1; i++) {
            g.fill(cx + i * 3, cy + 3, 1, n.snow ? 1 : 3, n.snow ? -1 : -10827526);
         }
      }
   }

   private static void cloud(G g, int cx, int cy, int c) {
      g.circle(cx - 3, cy + 1, 3, c);
      g.circle(cx + 1, cy - 1, 4, c);
      g.circle(cx + 4, cy + 1, 3, c);
      g.fill(cx - 5, cy + 1, 11, 3, c);
   }

   public record Now(String place, int temp, String cond, boolean rain, boolean thunder, boolean snow, double hour, long day, int moon, String dim) {
   }
}
