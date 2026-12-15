package dev.phonemod.phone;

import dev.phonemod.phone.apps.SettingsApp;
import dev.phonemod.phone.apps.TasksChecks;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.voice.LocalAudioChecks;
import dev.phonemod.phone.voice.MicTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import net.minecraft.client.input.CharacterEvent;
import static dev.phonemod.phone.AutoTest.*;

public final class ButtonChecks {
   private static final Settings local = new Settings();
   private static final AtomicInteger played = new AtomicInteger();
   private static MicTest test;
   private static Path tasks;

   private static Object field(Object obj, String name, Object replacement) {
      try {
         var f = obj.getClass().getDeclaredField(name);
         f.setAccessible(true);
         if (replacement != null) f.set(obj, replacement);
         return f.get(obj);
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static void check(boolean ok, String label) {
      if (!ok) throw new AssertionError(label);
      System.out.println("[buttons] PASS " + label);
   }

   private static Settings.Suppression cycleTo(Settings.Suppression current, Settings.Suppression target) {
      Settings.Suppression[] modes = Settings.Suppression.values();
      while (current != target) {
         Settings.Suppression next = modes[(current.ordinal() + 1) % modes.length];
         step(null, mc -> {
            SettingsApp app = (SettingsApp)Phone.get().app("settings");
            click(mc, 70, app.testSuppressionRowY());
            check(Settings.get().suppressionMode() == next && !Settings.get().allowMic, "suppression " + next.label);
         }, null, 10, 0);
         current = next;
      }
      return current;
   }

   public static void register() {
      Settings s = Settings.get();
      Settings.Suppression originalMode = s.suppressionMode();
      step(null, mc -> Phone.get().open("settings"), null, 16, 0);
      step(null, mc -> Phone.get().current().mouseScrolled(90, 220, -40), null, 22, 0);
      step(null, mc -> click(mc, 80, 302), null, 14, 0);
      Settings.Suppression mode = cycleTo(originalMode, Settings.Suppression.PERFORMANCE);
      step("plus9_advanced", mc -> {
         SettingsApp app = (SettingsApp)Phone.get().app("settings");
         click(mc, 80, app.testMicrophoneRowY());
      }, null, 14, 0);
      step(null, mc -> {
         var app = Phone.get().current();
         MicTest original = (MicTest)field(app, "test", null);
         check(original != null && !original.canStart() && !Settings.get().allowMic, "open test with permission off");
         original.close();
         local.micSource = Settings.MicSource.INDEPENDENT;
         test = LocalAudioChecks.independent(local, (BooleanSupplier)field(original, "available", null), played);
         field(app, "test", test);
      }, null, 5, 0);
      step(null, mc -> {
         click(mc, 151, 141);
         check(test.mode() == null, "disabled meter");
         local.advancedSuppression = Settings.get().advancedSuppression;
         local.allowMic = true;
      }, null, 6, 0);
      step("plus9_meter", mc -> click(mc, 151, 141), null, 8, 0);
      step(null, mc -> {
         check(test.mode() == MicTest.Mode.METER && test.status().equals("Independent · nnnoiseless"), "meter with muted and disabled bridge");
         click(mc, 151, 141);
      }, null, 6, 0);
      step(null, mc -> {
         check(test.mode() == null, "stop meter");
         local.advancedSuppression = false;
         click(mc, 151, 163);
      }, null, 7, 0);
      step(null, mc -> {
         check(test.mode() == MicTest.Mode.MONITOR && played.get() != 0, "live monitor");
         click(mc, 151, 163);
      }, null, 6, 0);
      step(null, mc -> {
         check(test.mode() == null, "stop monitor");
         click(mc, 151, 240);
         check(test.mode() == null, "no playback without clip");
         click(mc, 151, 218);
      }, null, 10, 0);
      step(null, mc -> {
         check(test.mode() == MicTest.Mode.RECORD && test.recordedMs() > 0, "record");
         click(mc, 151, 218);
      }, null, 6, 0);
      step(null, mc -> {
         check(test.mode() == null && test.recordedMs() > 0, "stop recording");
         played.set(0);
         click(mc, 151, 240);
      }, null, 9, 0);
      step("plus8_audio", mc -> {
         check(played.get() != 0 && test.mode() == null && test.playbackLabel().equals("Noise-Suppressed Audio"), "noise-suppressed playback");
         played.set(0);
         click(mc, 151, 262);
      }, null, 9, 0);
      step(null, mc -> {
         check(played.get() == 3072 && test.mode() == null, "original audio playback");
         Phone.get().back();
         check(test.recordedMs() == 0 && !Settings.get().allowMic, "clip cleared and real permission off");
      }, null, 6, 0);
      mode = cycleTo(mode, Settings.Suppression.OFF);
      step(null, mc -> check(s.suppressionMode() == Settings.Suppression.OFF, "suppression off"), null, 6, 0);
      mode = cycleTo(mode, Settings.Suppression.BASIC);
      step(null, mc -> check(s.suppressionMode() == Settings.Suppression.BASIC, "basic selected"), null, 6, 0);
      mode = cycleTo(mode, originalMode);
      step(null, mc -> check(s.suppressionMode() == originalMode, "suppression restored"), null, 6, 0);
      step(null, mc -> {
         tasks = mc.gameDirectory.toPath().resolve("phone-autotest/tasks-" + System.nanoTime() + ".json");
         Phone.get().open(TasksChecks.empty(tasks));
      }, null, 15, 0);
      step(null, mc -> {
         click(mc, 153, 63);
         check(Phone.get().current().typing(), "empty Add focuses title");
         //? if >=26.2 {
         /*for (char c : "Test roof".toCharArray()) mc.gui.screen().charTyped(new CharacterEvent(c));
         *///?} else {
         for (char c : "Test roof".toCharArray()) mc.screen.charTyped(new CharacterEvent(c, 0));
         //?}
      }, null, 5, 0);
      step("plus3_tasks", mc -> click(mc, 153, 63), null, 12, 0);
      step(null, mc -> {
         try {
            check(!Phone.get().current().typing() && Files.readString(tasks).contains("Test roof"), "typed Add persisted");
            Files.delete(tasks);
         } catch (java.io.IOException e) {
            throw new AssertionError(e);
         }
         Phone.get().open("calculator");
      }, null, 15, 0);
      step("plus3_calc", mc -> {
         click(mc, 27, 210);
         click(mc, 153, 296);
         click(mc, 69, 296);
         click(mc, 153, 339);
         var app = Phone.get().current();
         check("9".equals(field(app, "display", null)) && "".equals(field(app, "conversion", null)), "Normal 7 + 2 = 9");
      }, null, 7, 0);
      step(null, mc -> {
         for (String expected : new String[]{"0 stacks + 9", "0 stacks + 9", "1", "72", ""}) {
            click(mc, 45, 122);
            check(expected.equals(field(Phone.get().current(), "conversion", null)), "mode " + expected);
         }
      }, null, 5, 0);
   }
}
