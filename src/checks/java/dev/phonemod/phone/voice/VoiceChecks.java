package dev.phonemod.phone.voice;

import dev.phonemod.phone.call.CallChecks;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.data.SettingsChecks;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import javax.sound.sampled.*;

public class VoiceChecks {
   private static final short[] SILENCE = new short[960];
   private static final short[] LOUD = new short[960];

   static {
      for (int i = 0; i < 960; i++) LOUD[i] = (short)(i % 2 == 0 ? -9000 : 9000);
   }

   static void await(BooleanSupplier condition) throws Exception {
      long end = System.nanoTime() + 3_000_000_000L;
      while (!condition.getAsBoolean()) {
         if (System.nanoTime() > end) throw new AssertionError("Timeout");
         Thread.sleep(5);
      }
   }

   static class Fixture implements AutoCloseable {
      final Settings s = new Settings();
      final AtomicInteger sent = new AtomicInteger();
      final AtomicInteger opens = new AtomicInteger();
      final AtomicInteger live = new AtomicInteger();
      final AtomicInteger loud = new AtomicInteger();
      volatile boolean busy, denied, stalled, failed, tone;
      volatile boolean authorized = true;
      final Microphone mic = new Microphone(s, true, () -> authorized, pcm -> {
         if (pcm[0] != 0) loud.incrementAndGet();
         sent.incrementAndGet();
      }, this::open);
      final Thread worker = new Thread(mic::run);

      TargetDataLine open(String device) throws LineUnavailableException {
         opens.incrementAndGet();
         if (denied) throw new SecurityException();
         if (busy) throw new LineUnavailableException();
         live.incrementAndGet();
         return (TargetDataLine)Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{TargetDataLine.class},
            (obj, method, args) -> switch (method.getName()) {
               case "close" -> live.decrementAndGet();
               case "isControlSupported" -> false;
               case "isOpen" -> true;
               case "available" -> stalled ? 0 : 1920;
               case "read" -> {
                  if (failed) throw new IllegalStateException();
                  java.util.concurrent.locks.LockSupport.parkNanos(20_000_000L);
                  if (tone) {
                     byte[] data = (byte[])args[0];
                     for (int i = 1; i < 1920; i += 2) data[i] = (byte)(i % 4 == 1 ? 12 : -12);
                  }
                  yield 1920;
               }
               default -> throw new AssertionError(method.getName());
            });
      }

      void start() {
         worker.setDaemon(true);
         worker.start();
      }

      void pump(short[] samples, int count) throws Exception {
         for (int i = 0; i < count; i++) {
            VoiceBridge.micAudio(samples);
            Thread.sleep(20);
         }
      }

      public void close() throws Exception {
         mic.stop();
         worker.interrupt();
         worker.join(500);
         assert !worker.isAlive() && live.get() == 0;
         VoiceBridge.mute(false);
         VoiceBridge.disable(false);
      }
   }

   public static void main(String[] args) throws Exception {
      if (!VoiceChecks.class.desiredAssertionStatus()) throw new AssertionError("Assertions disabled");
      dev.phonemod.phone.data.PhoneDataChecks.run();
      SettingsChecks.run();
      LocalAudioChecks.run();
      NeuralChecks.run();
      dev.phonemod.phone.render.PlacementChecks.run();
      dev.phonemod.lab.ChecklistChecks.run();
      CallChecks.run();
      dev.phonemod.phone.call.GroupAudioChecks.run();
      dev.phonemod.phone.call.GroupRosterChecks.run();
      dev.phonemod.phone.call.OpusPacketBufferChecks.run();
      dev.phonemod.phone.apps.CalculatorChecks.run();
      dev.phonemod.phone.apps.RainbetChecks.run();
      dev.phonemod.phone.net.EmeraldTransferChecks.run();
      dev.phonemod.phone.apps.AppStoreChecks.run();
      dev.phonemod.phone.apps.GramBookmarkChecks.run();
      dev.phonemod.phone.apps.GramSearchChecks.run();
      dev.phonemod.phone.apps.ReelNavigationChecks.run();
      dev.phonemod.phone.apps.TasksChecks.run();
      dev.phonemod.phone.apps.StatsChecks.run();
      dev.phonemod.phone.apps.WaypointsChecks.run();
      dev.phonemod.phone.web.BrowserChecks.run();
      dev.phonemod.phone.net.NetworkChecks.run();
      dev.phonemod.phone.net.RelayEndpointChecks.run();
      dev.phonemod.phone.media.RemoteFetchChecks.run();
      dev.phonemod.lab.GroupConsentChecks.run();
      dev.phonemod.lab.GroupRouteChecks.run();
      dev.phonemod.lab.FixedGroupChecks.run();
      dev.phonemod.phone.net.MessageGuardChecks.run();
      dev.phonemod.phone.net.SnapChecks.run();
      dev.phonemod.phone.media.ReelChecks.run();
      dev.phonemod.phone.media.VideoArchiveChecks.run();
      dev.phonemod.phone.media.VideoFramePlanChecks.run();
      dev.phonemod.phone.media.MediaLimitChecks.run();
      dev.phonemod.phone.media.MusicChecks.run();
      try (Fixture f = new Fixture()) {
         f.start();
         f.pump(LOUD, 4);
         assert f.opens.get() == 0 && f.sent.get() == 0;
         f.s.allowMic = true;
         await(() -> f.sent.get() >= 2);
         f.pump(LOUD, 12);
         assert f.opens.get() == 1 && f.loud.get() == 0;
         BooleanSupplier queued = f.mic.permission();
         f.mic.mute(true);
         await(() -> f.live.get() == 0);
         int count = f.sent.get();
         f.pump(LOUD, 5);
         assert f.sent.get() == count;
         f.mic.mute(false);
         await(() -> f.sent.get() > count);
         assert !queued.getAsBoolean();
         f.authorized = false;
         await(() -> !f.worker.isAlive());
      }
      System.out.println("PASS no permission, independent without events, competing sources, mute and disconnect");
      try (Fixture f = new Fixture()) {
         f.s.allowMic = true;
         f.busy = true;
         f.start();
         await(() -> f.opens.get() == 1);
         f.pump(SILENCE, 35);
         assert f.sent.get() > 20 && f.opens.get() == 1;
         f.busy = false;
         await(() -> f.live.get() == 1);
         f.pump(LOUD, 6);
         assert f.loud.get() == 0;
         f.failed = true;
         await(() -> f.live.get() == 0);
         f.failed = false;
         await(() -> f.live.get() == 1);
      }
      System.out.println("PASS busy input, valid silence, bridge starvation, device failure and recovery");
      try (Fixture f = new Fixture()) {
         f.s.allowMic = true;
         f.s.micSource = Settings.MicSource.SIMPLE_VC;
         f.s.talkMode = Settings.TalkMode.PUSH_TO_TALK;
         f.start();
         f.pump(LOUD, 4);
         assert f.sent.get() == 0;
         f.mic.press(true);
         f.pump(null, 3);
         f.pump(new short[0], 2);
         f.pump(new short[959], 2);
         f.mic.press(true);
         assert f.sent.get() == 0;
         f.pump(LOUD, 5);
         assert f.sent.get() > 0;
         Thread.sleep(350);
         int expired = f.sent.get();
         f.pump(LOUD, 3);
         assert f.sent.get() == expired;
         f.mic.press(true);
         f.pump(LOUD, 4);
         assert f.sent.get() > expired;
         VoiceBridge.mute(true);
         int count = f.sent.get();
         f.pump(LOUD, 5);
         assert f.sent.get() == count;
         VoiceBridge.mute(false);
         f.mic.press(false);
         f.pump(LOUD, 4);
         assert f.sent.get() == count && f.opens.get() == 0;
         f.s.talkMode = Settings.TalkMode.VOICE;
         f.pump(SILENCE, 5);
         assert f.sent.get() == count;
         f.pump(LOUD, 5);
         assert f.sent.get() > count;
         f.pump(SILENCE, 15);
         count = f.sent.get();
         f.pump(SILENCE, 4);
         assert f.sent.get() == count;
      }
      System.out.println("PASS Simple VC only, malformed input, PTT, mute and voice activation");
      try (Fixture f = new Fixture()) {
         f.s.allowMic = true;
         f.denied = true;
         f.start();
         f.pump(LOUD, 8);
         assert f.sent.get() == 0 && f.opens.get() == 1;
         f.denied = false;
         f.busy = true;
         f.s.inputDevice = "pinned";
         f.pump(LOUD, 10);
         assert f.sent.get() == 0;
         f.busy = false;
         f.s.micSource = Settings.MicSource.INDEPENDENT;
         f.stalled = true;
         await(() -> f.live.get() == 1);
         int attempts = f.opens.get();
         await(() -> f.opens.get() > attempts);
         f.stalled = false;
         await(() -> f.sent.get() > 0);
         VoiceBridge.disable(true);
         await(() -> f.live.get() == 0);
         f.s.allowMic = false;
         VoiceBridge.disable(false);
         f.pump(LOUD, 5);
         assert f.live.get() == 0;
      }
      System.out.println("PASS permission denial, pinned device, stalled input, disable and revocation");
      try (Fixture first = new Fixture(); Fixture second = new Fixture()) {
         first.s.allowMic = second.s.allowMic = true;
         first.start();
         await(() -> first.sent.get() >= 2);
         second.start();
         Thread.sleep(100);
         assert second.opens.get() == 0 && second.sent.get() == 0;
         first.mic.stop();
         await(() -> second.sent.get() >= 2);
         assert first.live.get() == 0 && second.live.get() == 1;
         BooleanSupplier pending = second.mic.permission();
         second.s.inputDevice = "replacement";
         await(() -> second.opens.get() == 2);
         assert !pending.getAsBoolean();
      }
      System.out.println("PASS exclusive capture ownership, handoff and stale frame rejection");
   }
}
