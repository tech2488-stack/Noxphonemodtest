package dev.phonemod.phone.apps;

import com.google.gson.reflect.TypeToken;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.Sounds;
import dev.phonemod.phone.data.Json;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.PhoneRenderer;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;

public final class ClockApp extends BaseApp {
   private static final int ORANGE = -24822;
   private static final int GREEN = -13577896;
   private static final int RED = -47814;
   private static final int DARKBTN = -13421770;
   private ClockApp.Tab tab = ClockApp.Tab.WORLD;
   private static List<ClockApp.Alarm> alarms;
   private static long swStart;
   private static long swAcc;
   private static final List<Long> laps = new ArrayList<>();
   private static long timerEnd;
   private static long timerLeft;
   private static long timerTotal = 300000L;
   private static boolean timerPaused;
   private static long ringingUntil;
   private static long lastBeep;
   private static String ringingWhat;
   private boolean editing;
   private ClockApp.Alarm editAlarm;
   private boolean editNew;
   private final Map<ClockApp.Alarm, Float> knobs = new HashMap<>();

   public ClockApp() {
      super("clock", "Clock");
   }

   @Override
   public String description() {
      return "Alarms, stopwatch and timer";
   }

   @Override
   public boolean lightStatusBar() {
      return true;
   }

   @Override
   public int splashColor() {
      return -16777216;
   }

   @Override
   protected int pageDepth() {
      return this.editing ? 1 : 0;
   }

   @Override
   protected Object pageKey() {
      return this.tab + ":" + this.editing;
   }

   @Override
   public boolean back() {
      if (this.editing) {
         this.editing = false;
         return true;
      } else {
         return false;
      }
   }

   private static List<ClockApp.Alarm> alarms() {
      if (alarms == null) {
         alarms = Json.read(Json.dir().resolve("alarms.json"), (new TypeToken<List<ClockApp.Alarm>>() {}).getType(), null);
         if (alarms == null) {
            alarms = new ArrayList<>();
         }
      }

      return alarms;
   }

   private static void saveAlarms() {
      Json.writeAsync(Json.dir().resolve("alarms.json"), new ArrayList<>(alarms()));
   }

   public static String nextAlarm() {
      LocalTime t = LocalTime.now();
      int now = t.getHour() * 60 + t.getMinute();
      ClockApp.Alarm best = null;
      int bestD = Integer.MAX_VALUE;

      for (ClockApp.Alarm a : alarms()) {
         if (a.on) {
            int d = (a.hour * 60 + a.minute - now + 1440) % 1440;
            if (d == 0) {
               d = 1440;
            }

            if (d < bestD) {
               bestD = d;
               best = a;
            }
         }
      }

      return best == null ? null : fmtTime(best.hour, best.minute);
   }

   private static long alarmSecond;

   public static void globalTick() {
      long now = System.currentTimeMillis();
      if (timerEnd != 0L && !timerPaused && now >= timerEnd) {
         timerEnd = 0L;
         ring("Timer", "Timer Done");
      }

      if (alarmSecond != now / 1000L) {
         alarmSecond = now / 1000L;
         if (!alarms().isEmpty()) {
            LocalTime t = LocalTime.now();
            for (ClockApp.Alarm a : alarms()) {
               if (a.on && a.hour == t.getHour() && a.minute == t.getMinute() && now - a.firedAt > 70000L) {
                  a.firedAt = now;
                  ring("Alarm", a.label + " • " + fmtTime(a.hour, a.minute));
               }
            }
         }
      }

      if (ringingUntil > now && now - lastBeep > 260L) {
         lastBeep = now;
         long phase = now / 260L % 6L;
         if (phase < 4L) {
            Sounds.play(Sounds.BEEP, phase % 2L == 0L ? 1.6F : 1.35F, 0.9F);
         }
      }
   }

   private static void ring(String what, String body) {
      ringingWhat = what;
      ringingUntil = System.currentTimeMillis() + 30000L;
      Phone.get().notify("Clock", body + " — tap to stop", null, "clock", ClockApp::stopRinging);
   }

   public static boolean ringing() {
      return ringingUntil > System.currentTimeMillis();
   }

   public static void stopRinging() {
      ringingUntil = 0L;
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      g.fill(0, 0, G.W, G.H, -16777216);
      if (ringing()) {
         this.drawRinging(g);
      } else if (this.editing) {
         this.drawEditAlarm(g);
      } else {
         switch (this.tab) {
            case WORLD:
               this.drawWorld(g);
               break;
            case ALARM:
               this.drawAlarms(g);
               break;
            case STOPWATCH:
               this.drawStopwatch(g);
               break;
            case TIMER:
               this.drawTimer(g);
         }

         this.drawTabs(g);
      }
   }

   private void drawTabs(G g) {
      int y = G.H - 34;
      g.fill(0, y, G.W, 34, -267316975);
      g.hline(0, y, G.W, -13882322);
      String[] names = new String[]{"World Clock", "Alarms", "Stopwatch", "Timers"};
      int w = G.W / 4;

      for (int i = 0; i < 4; i++) {
         boolean on = this.tab.ordinal() == i;
         int cx = i * w + w / 2;
         int c = on ? -24822 : -7434605;
         drawTabIcon(g, i, cx, y + 10, c);
         g.center(names[i], cx, y + 20, c, 0.42F);
         int idx = i;
         this.hit(i * w, y, w, 34, () -> {
            this.tab = ClockApp.Tab.values()[idx];
            this.scroll = this.scrollTarget = 0.0F;
         });
      }
   }

   private static void drawTabIcon(G g, int i, int cx, int cy, int c) {
      switch (i) {
         case 0:
            g.circle(cx, cy, 5, c);
            g.circle(cx, cy, 4, -15658735);
            g.fill(cx - 4, cy, 9, 1, c);
            g.fill(cx, cy - 4, 1, 9, c);
            break;
         case 1:
            g.circle(cx, cy, 5, c);
            g.circle(cx, cy, 4, -15658735);
            g.fill(cx, cy - 3, 1, 3, c);
            g.fill(cx, cy, 3, 1, c);
            g.fill(cx - 5, cy - 6, 2, 2, c);
            g.fill(cx + 4, cy - 6, 2, 2, c);
            break;
         case 2:
            g.circle(cx, cy + 1, 5, c);
            g.circle(cx, cy + 1, 4, -15658735);
            g.fill(cx, cy - 2, 1, 3, c);
            g.fill(cx - 1, cy - 6, 3, 2, c);
            break;
         default:
            g.circle(cx, cy, 5, c);
            g.circle(cx, cy, 4, -15658735);
            g.fill(cx, cy - 4, 1, 4, c);
      }
   }

   private void drawWorld(G g) {
      g.text("World Clock", 12.0F, 26.0F, -1, 1.6F);
      Minecraft mc = Minecraft.getInstance();
      int cx = G.W / 2;
      int cy = 118;
      int r = 52;
      //? if >=26.2 {
      /*long dt = mc.level != null ? mc.level.getOverworldClockTime() : 6000L;
      *///?} else {
      long dt = mc.level != null ? mc.level.getDayTime() : 6000L;
      //?}
      double hours = (dt + 6000L) % 24000L / 1000.0;
      g.circle(cx, cy, r, -14935010);

      for (int i = 0; i < 60; i++) {
         double a = i * Math.PI / 30.0;
         int len = i % 5 == 0 ? 5 : 2;

         for (int k = 0; k < len; k++) {
            int px = (int)Math.round(cx + Math.sin(a) * (r - 3 - k));
            int py = (int)Math.round(cy - Math.cos(a) * (r - 3 - k));
            g.fill(px, py, 1, 1, i % 5 == 0 ? -1 : -7434605);
         }
      }

      for (int i = 1; i <= 12; i++) {
         double a = i * Math.PI / 6.0;
         g.center(String.valueOf(i), (float)(cx + Math.sin(a) * (r - 13)), (float)(cy - Math.cos(a) * (r - 13)) - 3.0F, -1, 0.55F);
      }

      hand(g, cx, cy, hours % 12.0 / 12.0 * Math.PI * 2.0, r * 0.5, -1, 2);
      hand(g, cx, cy, hours % 1.0 * Math.PI * 2.0, r * 0.78, -1, 1);
      g.circle(cx, cy, 2, -24822);
      g.center("Minecraft time", cx, cy + r + 6, -7434605, 0.55F);
      int y = cy + r + 22;
      row(g, y, "Today", "Your time", PhoneRenderer.time());
      //? if >=26.2 {
      /*long day = mc.level != null ? mc.level.getOverworldClockTime() / 24000L + 1L : 1L;
      *///?} else {
      long day = mc.level != null ? mc.level.getDayTime() / 24000L + 1L : 1L;
      //?}
      int h = (int)hours;
      int m = (int)((hours - h) * 60.0);
      row(g, y + 40, "Day " + day, mc.level != null && mc.level.isRaining() ? "In this world • Raining" : "In this world", fmtTime(h, m));
      this.contentHeight = 0;
   }

   private static void hand(G g, int cx, int cy, double ang, double len, int c, int w) {
      for (double t = 0.0; t <= len; t += 0.5) {
         int px = (int)Math.round(cx + Math.sin(ang) * t);
         int py = (int)Math.round(cy - Math.cos(ang) * t);
         g.fill(px - (w - 1) / 2, py - (w - 1) / 2, w, w, c);
      }
   }

   private static void row(G g, int y, String small, String name, String time) {
      g.hline(12, y - 4, G.W - 24, -13882322);
      g.text(small, 12.0F, y, -7434605, 0.55F);
      g.text(name, 12.0F, y + 9, -1, 0.9F);
      g.right(time, G.W - 12, y + 3, -1, 1.8F);
   }

   static String fmtTime(int h, int m) {
      if (Settings.get().use24h) {
         return String.format("%d:%02d", h, m);
      } else {
         int hh = h % 12 == 0 ? 12 : h % 12;
         return String.format("%d:%02d %s", hh, m, h < 12 ? "AM" : "PM");
      }
   }

   private void drawAlarms(G g) {
      g.text("Alarms", 12.0F, 40.0F, -1, 1.6F);
      g.right("+", G.W - 12, 20.0F, -24822, 1.6F);
      this.hit(G.W - 30, 18, 30, 20, () -> {
         this.editAlarm = new ClockApp.Alarm();
         LocalTime tx = LocalTime.now().plusMinutes(1L);
         this.editAlarm.hour = tx.getHour();
         this.editAlarm.minute = tx.getMinute();
         this.editNew = true;
         this.editing = true;
      });
      this.viewTop = 62;
      this.viewBottom = G.H - 34;
      int y = this.viewTop - (int)this.scroll;
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      List<ClockApp.Alarm> list = alarms();
      if (list.isEmpty()) {
         g.center("No Alarms", G.W / 2.0F, this.viewTop + 60, -7434605, 0.9F);
      }

      for (ClockApp.Alarm a : list) {
         g.hline(12, y, G.W - 24, -13882322);
         int c = a.on ? -1 : -7434605;
         String t = fmtTime(a.hour, a.minute);
         String num = t.contains(" ") ? t.substring(0, t.indexOf(32)) : t;
         g.text(num, 12.0F, y + 6, c, 2.6F);
         if (t.contains(" ")) {
            g.text(t.substring(t.indexOf(32) + 1), 14 + Math.round(g.width(num, 2.6F, true)), y + 18, c, 0.9F);
         }

         g.text(a.label, 12.0F, y + 31, c, 0.6F);
         float k = this.knob(a);
         g.round(G.W - 40, y + 16, 26, 15, 8, !a.on && !(k > 0.01F) ? -13027011 : blend(-13027011, -13577896, k));
         g.circle(Math.round(G.W - 33 + 11.0F * k), y + 23, 6, -1);
         this.hit(G.W - 46, Math.max(y + 10, this.viewTop), 40, 26, () -> {
            a.on = !a.on;
            saveAlarms();
            Sounds.play(Sounds.TOGGLE);
         });
         this.hit(0, Math.max(y, this.viewTop), G.W - 50, 44, () -> {
            this.editAlarm = a;
            this.editNew = false;
            this.editing = true;
         });
         y += 46;
      }

      this.contentHeight = list.size() * 46 + 10;
      g.unclip();
   }

   private float knob(ClockApp.Alarm a) {
      float v = this.knobs.getOrDefault(a, a.on ? 1.0F : 0.0F);
      v += ((a.on ? 1.0F : 0.0F) - v) * 0.3F;
      if (Math.abs((a.on ? 1.0F : 0.0F) - v) < 0.01F) {
         v = a.on ? 1.0F : 0.0F;
      }

      this.knobs.put(a, v);
      return v;
   }

   private static int blend(int a, int b, float t) {
      int r = (int)((a >> 16 & 0xFF) + ((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * t);
      int gg = (int)((a >> 8 & 0xFF) + ((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * t);
      int bb = (int)((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
      return 0xFF000000 | r << 16 | gg << 8 | bb;
   }

   private void drawEditAlarm(G g) {
      ClockApp.Alarm a = this.editAlarm;
      g.fill(0, 0, G.W, G.H, -14935010);
      g.text("Cancel", 10.0F, 24.0F, -24822, 0.75F);
      this.hit(0, 18, 50, 20, () -> this.editing = false);
      g.center(this.editNew ? "Add Alarm" : "Edit Alarm", G.W / 2.0F, 24.0F, -1, 0.8F);
      g.right("Save", G.W - 10, 24.0F, -24822, 0.75F);
      this.hit(G.W - 50, 18, 50, 20, () -> {
         if (this.editNew) {
            alarms().add(a);
         }

         alarms().sort((x, yx) -> x.hour * 60 + x.minute - (yx.hour * 60 + yx.minute));
         a.on = true;
         saveAlarms();
         this.editing = false;
      });
      int cy = 108;
      this.stepper(
         g,
         G.W / 2 - 42,
         cy,
         String.format("%02d", Settings.get().use24h ? a.hour : (a.hour % 12 == 0 ? 12 : a.hour % 12)),
         () -> a.hour = (a.hour + 23) % 24,
         () -> a.hour = (a.hour + 1) % 24
      );
      g.center(":", G.W / 2.0F, cy - 9, -1, 2.4F);
      this.stepper(g, G.W / 2 + 42, cy, String.format("%02d", a.minute), () -> a.minute = (a.minute + 59) % 60, () -> a.minute = (a.minute + 1) % 60);
      if (!Settings.get().use24h) {
         g.round(G.W / 2 - 30, cy + 46, 60, 18, 9, -13421770);
         g.center(a.hour < 12 ? "AM" : "PM", G.W / 2.0F, cy + 51, -1, 0.7F);
         this.hit(G.W / 2 - 30, cy + 46, 60, 18, () -> a.hour = (a.hour + 12) % 24);
      }

      int y = cy + 80;
      g.round(10, y, G.W - 20, 22, 10, -13882322);
      g.text("Label", 18.0F, y + 7, -1, 0.7F);
      String[] labels = new String[]{"Alarm", "Wake up", "Farm run", "Raid", "Bed"};
      g.right(a.label + "  >", G.W - 18, y + 7, -7434605, 0.65F);
      this.hit(10, y, G.W - 20, 22, () -> {
         int i = Arrays.asList(labels).indexOf(a.label);
         a.label = labels[(i + 1) % labels.length];
      });
      if (!this.editNew) {
         g.round(10, y + 30, G.W - 20, 22, 10, -13882322);
         g.center("Delete Alarm", G.W / 2.0F, y + 37, -47814, 0.75F);
         this.hit(10, y + 30, G.W - 20, 22, () -> {
            alarms().remove(a);
            saveAlarms();
            this.editing = false;
         });
      }
   }

   private void stepper(G g, int cx, int cy, String value, Runnable minus, Runnable plus) {
      g.center("▲", cx, cy - 34, -7434605, 0.8F);
      this.hit(cx - 18, cy - 42, 36, 22, () -> {
         plus.run();
         Sounds.play(Sounds.TAP, 1.6F, 0.3F);
      });
      g.center(value, cx, cy - 14, -1, 3.2F);
      g.center("▼", cx, cy + 22, -7434605, 0.8F);
      this.hit(cx - 18, cy + 16, 36, 22, () -> {
         minus.run();
         Sounds.play(Sounds.TAP, 1.6F, 0.3F);
      });
   }

   private static long swElapsed() {
      return swAcc + (swStart != 0L ? System.currentTimeMillis() - swStart : 0L);
   }

   private static String fmtSw(long ms) {
      return String.format("%02d:%02d.%02d", ms / 60000L, ms / 1000L % 60L, ms / 10L % 100L);
   }

   private void drawStopwatch(G g) {
      long el = swElapsed();
      g.center(fmtSw(el), G.W / 2.0F, 84.0F, -1, 3.4F);
      boolean running = swStart != 0L;
      int by = 148;
      this.roundButton(g, 40, by, running ? "Lap" : "Reset", -13421770, -1, el > 0L || running, () -> {
         if (running) {
            laps.add(0, swElapsed());
         } else {
            swAcc = 0L;
            laps.clear();
         }
      });
      this.roundButton(g, G.W - 40, by, running ? "Stop" : "Start", running ? -12970220 : -15848941, running ? -47814 : -13577896, true, () -> {
         if (running) {
            swAcc = swElapsed();
            swStart = 0L;
         } else {
            swStart = System.currentTimeMillis();
         }
      });
      int y = by + 34;
      long prev = 0L;
      List<Long> l = new ArrayList<>(laps);
      if (running || el > 0L) {
         g.hline(12, y, G.W - 24, -13882322);
         g.text("Lap " + (l.size() + 1), 14.0F, y + 6, -1, 0.7F);
         g.right(fmtSw(el - (l.isEmpty() ? 0L : l.get(0))), G.W - 14, y + 6, -1, 0.7F);
         y += 20;
      }

      for (int i = 0; i < l.size() && y < G.H - 50; i++) {
         long split = l.get(i) - (i + 1 < l.size() ? l.get(i + 1) : 0L);
         g.hline(12, y, G.W - 24, -13882322);
         g.text("Lap " + (l.size() - i), 14.0F, y + 6, -1, 0.7F);
         g.right(fmtSw(split), G.W - 14, y + 6, -1, 0.7F);
         y += 20;
      }
   }

   private void roundButton(G g, int cx, int cy, String label, int bg, int fg, boolean enabled, Runnable r) {
      g.circle(cx, cy, 22, bg);
      g.circle(cx, cy, 20, -16777216);
      g.circle(cx, cy, 19, bg);
      g.center(label, cx, cy - 3, enabled ? fg : -7434605, 0.7F);
      if (enabled) {
         this.hit(cx - 22, cy - 22, 44, 44, () -> {
            r.run();
            Sounds.play(Sounds.TAP, 1.2F, 0.4F);
         });
      }
   }

   private static long timerRemaining() {
      if (timerEnd == 0L) {
         return timerPaused ? timerLeft : timerTotal;
      } else {
         return timerPaused ? timerLeft : Math.max(0L, timerEnd - System.currentTimeMillis());
      }
   }

   private void drawTimer(G g) {
      boolean active = timerEnd != 0L || timerPaused;
      int cx = G.W / 2;
      int cy = 114;
      if (!active) {
         g.text("Timers", 12.0F, 26.0F, -1, 1.6F);
         long mins = timerTotal / 60000L;
         long secs = timerTotal / 1000L % 60L;
         this.stepper(
            g,
            cx - 40,
            cy,
            String.format("%02d", mins),
            () -> timerTotal = Math.max(0L, timerTotal - 60000L),
            () -> timerTotal = Math.min(5940000L, timerTotal + 60000L)
         );
         g.center(":", cx, cy - 9, -1, 2.4F);
         this.stepper(
            g,
            cx + 40,
            cy,
            String.format("%02d", secs),
            () -> timerTotal = timerTotal % 60000L >= 5000L ? timerTotal - 5000L : timerTotal - timerTotal % 60000L + 55000L,
            () -> timerTotal = timerTotal % 60000L < 55000L ? timerTotal + 5000L : timerTotal - timerTotal % 60000L
         );
         g.center("min", cx - 40, cy + 36, -7434605, 0.55F);
         g.center("sec", cx + 40, cy + 36, -7434605, 0.55F);
      } else {
         long left = timerRemaining();
         float frac = timerTotal <= 0L ? 0.0F : (float)left / (float)timerTotal;
         int r = 56;

         for (int i = 0; i < 180; i++) {
            double a = i / 180.0 * Math.PI * 2.0;
            boolean lit = i / 180.0F < frac;
            int px = (int)Math.round(cx + Math.sin(a) * r);
            int py = (int)Math.round(cy - Math.cos(a) * r);
            g.circle(px, py, 2, lit ? -24822 : -13882322);
         }

         long s = (left + 999L) / 1000L;
         g.center(String.format("%d:%02d", s / 60L, s % 60L), cx, cy - 10, -1, 2.6F);
      }

      int by = 198;
      this.roundButton(g, 40, by, "Cancel", -13421770, -1, active, () -> {
         timerEnd = 0L;
         timerPaused = false;
      });
      boolean running = timerEnd != 0L && !timerPaused;
      this.roundButton(
         g,
         G.W - 40,
         by,
         running ? "Pause" : (active ? "Resume" : "Start"),
         running ? -12965362 : -15848941,
         running ? -24822 : -13577896,
         timerTotal > 0L,
         () -> {
            if (running) {
               timerLeft = timerRemaining();
               timerPaused = true;
            } else if (timerPaused) {
               timerEnd = System.currentTimeMillis() + timerLeft;
               timerPaused = false;
            } else {
               timerEnd = System.currentTimeMillis() + timerTotal;
            }
         }
      );
   }

   private void drawRinging(G g) {
      long t = System.currentTimeMillis();
      float pulse = 0.5F + 0.5F * (float)Math.sin(t / 180.0);
      g.center(ringingWhat == null ? "Alarm" : ringingWhat, G.W / 2.0F, 90.0F, -1, 1.6F);
      g.center(PhoneRenderer.time(), G.W / 2.0F, 120.0F, -1, 3.2F);
      int r = Math.round(34.0F + pulse * 4.0F);
      g.circle(G.W / 2, G.H - 90, r, -24822);
      g.center("Stop", G.W / 2.0F, G.H - 94, -16777216, 1.0F);
      this.hit(G.W / 2 - 40, G.H - 130, 80, 80, ClockApp::stopRinging);
   }

   public void showTab(int i) {
      this.tab = ClockApp.Tab.values()[i];
      this.editing = false;
   }

   public static void demo() {
      if (alarms().isEmpty()) {
         ClockApp.Alarm a = new ClockApp.Alarm();
         a.hour = 7;
         a.minute = 30;
         a.label = "Wake up";
         alarms().add(a);
         ClockApp.Alarm b = new ClockApp.Alarm();
         b.hour = 21;
         b.minute = 0;
         b.label = "Farm run";
         b.on = false;
         alarms().add(b);
      }

      swStart = System.currentTimeMillis() - 83450L;
      laps.clear();
      laps.add(41200L);
      laps.add(20100L);
      timerTotal = 180000L;
      timerEnd = System.currentTimeMillis() + 100000L;
   }

   public static final class Alarm {
      public int hour = 7;
      public int minute = 0;
      public boolean on = true;
      public String label = "Alarm";
      public transient long firedAt;
   }

   private static enum Tab {
      WORLD,
      ALARM,
      STOPWATCH,
      TIMER;
   }
}
