package dev.phonemod.phone.net;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
//? if >=26.3 {
/*import com.mojang.renderpearl.api.textures.GpuTexture;
*///?} else {
import com.mojang.blaze3d.textures.GpuTexture;
//?}
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.media.DynImage;
import dev.phonemod.phone.media.Images;
import dev.phonemod.phone.media.ViewCapture;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

public final class Nearby {
   private static final int SW = 108;
   private static final int SH = 228;
   private static final Map<UUID, Nearby.Screen> SCREENS = new ConcurrentHashMap<>();
   private static final Map<String, SoundInstance> PLAYING = new ConcurrentHashMap<>();
   private static TextureTarget readback;
   private static volatile boolean busy;
   private static long lastSent;

   private Nearby() {
   }

   public static Identifier screen(UUID who) {
      Nearby.Screen s = who == null ? null : SCREENS.get(who);
      return Settings.get().shareServer && RelayClient.get().connected() && s != null && System.currentTimeMillis() - s.at <= 4000L && s.img.ready() ? s.img.id : null;
   }

   private static boolean anyoneNear() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null) {
         for (Player p : mc.level.players()) {
            if (p != mc.player && p.distanceToSqr(mc.player) < 1024.0) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public static void afterScreen(GpuTexture tex, int w, int h) {
      if (!safeAppScreen()) return;
      var calls=dev.phonemod.phone.call.CallManager.get();
      var ticket=calls.screenTicket();
      boolean nearby=safeScreen() && anyoneNear();
      boolean group=ticket!=null && safeGroupScreen();
      if (!nearby && !group) return;
      long session = RelayClient.get().sessionId();
      long now = System.currentTimeMillis();
      int gap = Settings.get().performance ? 600 : 300;
      if (!busy && now - lastSent >= gap && RelayClient.get().connected()) {
         lastSent = now;

         try {
            if (readback == null || readback.width != w || readback.height != h) {
               if (readback != null) {
                  readback.destroyBuffers();
               }

               //? if >=26.3 {
               /*readback = new TextureTarget("Phone screen share", w, h, com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM, null);
               *///?} else if >=26.2 {
               /*readback = new TextureTarget("Phone screen share", w, h, false, com.mojang.blaze3d.GpuFormat.RGBA8_UNORM);
               *///?} else {
               readback = new TextureTarget("Phone screen share", w, h, false);
               //?}
            }

            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(tex, readback.getColorTexture(), 0, 0, 0, 0, 0, w, h);
            busy = true;
            Screenshot.takeScreenshot(readback, image -> Images.WORKER.submit(() -> {
               try {
                  Images.Pixels px = ViewCapture.sample(image, 108, 228);
                  byte[] jpg = Images.jpeg(Images.fromPixels(px.argb(), px.w(), px.h()), 0.6F);
                  Minecraft.getInstance().execute(() -> {
                     if (group && safeGroupScreen() && calls.screenTicketValid(ticket)) calls.sendGroupScreen(ticket,jpg);
                     if (nearby && RelayClient.get().activeSession(session) && safeScreen() && anyoneNear()) {
                        RelayClient.get().send(RelayClient.msg("pscreen"), jpg,
                           () -> Settings.get().shareScreen && Settings.get().shareServer && RelayClient.get().activeSession(session));
                     }
                  });
               } catch (Exception var6) {
               } finally {
                  image.close();
                  busy = false;
               }
            }));
         } catch (Throwable var7) {
            busy = false;
         }
      }
   }

   private static boolean safeScreen() {
      return Settings.get().shareScreen && Settings.get().shareServer && RelayClient.get().connected() && safeAppScreen();
   }
   private static boolean safeGroupScreen() {
      if (!safeAppScreen()) return false;
      String id=Phone.get().current().id();
      return id.equals("calculator") || id.equals("clock");
   }
   private static boolean safeAppScreen() {
      Phone phone = Phone.get();
      var app = phone.current();
      // Never send notifications, private apps, or lock-screen widgets to nearby viewers.
      return phone.inWorld() && phone.mode()!=Phone.Mode.AWAY && !phone.settling()
         && !dev.phonemod.phone.ui.ControlCenter.active() && !dev.phonemod.phone.ui.Switcher.isOpen()
         && app != null && phone.banners().isEmpty() && phone.hudBanners().isEmpty()
         && switch (app.id()) { case "calculator", "clock", "weather" -> true; default -> false; };
   }

   public static void share(SoundEvent s, float pitch, float volume, String key) {
      if (Settings.get().shareServer && RelayClient.get().connected() && Minecraft.getInstance().level != null && anyoneNear()) {
         JsonObject o = RelayClient.msg("psound");
         o.addProperty("id", s.location().toString());
         o.addProperty("p", pitch);
         o.addProperty("v", volume);
         if (key != null) {
            o.addProperty("k", key);
         }

         RelayClient.get().send(o, null);
      }
   }

   public static void shareStop(String key) {
      if (RelayClient.get().connected()) {
         JsonObject o = RelayClient.msg("psound_stop");
         o.addProperty("k", key);
         RelayClient.get().send(o, null);
      }
   }

   public static void handle(Frames.Frame f) {
      String var1 = f.type();
      switch (var1) {
         case "pscreen":
            UUID who = uuid(f.str("uuid"));
            if (who == null || !Settings.get().shareServer || !near(who)) break;
            long session = RelayClient.get().sessionId();
            byte[] data = f.data();
            Images.WORKER.submit(() -> {
               try {
                  Images.Pixels px = Images.pixels(Images.decode(data, 512));
                  Minecraft.getInstance().execute(() -> {
                     if (!RelayClient.get().activeSession(session) || !Settings.get().shareServer || !near(who)) return;
                     Nearby.Screen s = SCREENS.get(who);
                     DynImage img = s != null ? s.img : new DynImage("pscreen_" + who.toString().substring(0, 8), true);
                     img.set(px.argb(), px.w(), px.h());
                     SCREENS.put(who, new Nearby.Screen(img, System.currentTimeMillis()));
                  });
               } catch (Exception var3x) {
               }
            });
            break;
         case "psound":
            Minecraft.getInstance()
               .execute(
                  () -> {
                     Minecraft mc = Minecraft.getInstance();
                     if (mc.level != null && Settings.get().sounds && Settings.get().shareServer && RelayClient.get().connected()) {
                        UUID soundWho = uuid(f.str("uuid"));
                        if (soundWho == null || !near(soundWho)) return;
                        Player p = mc.level.getPlayerByUUID(soundWho);
                        if (p != null && p != mc.player) {
                           try {
                              SoundEvent ev = SoundEvent.createVariableRangeEvent(Identifier.parse(f.str("id")));
                              float vol = f.json().has("v") ? f.json().get("v").getAsFloat() : 1.0F;
                              float pitch = f.json().has("p") ? f.json().get("p").getAsFloat() : 1.0F;
                              if (!Float.isFinite(vol) || !Float.isFinite(pitch)) return;
                              vol = Math.clamp(vol, 0f, 1f);
                              pitch = Math.clamp(pitch, 0.5f, 2f);
                              SoundInstance inst = new EntityBoundSoundInstance(
                                 ev, SoundSource.PLAYERS, Math.min(0.75F, vol * 0.75F), pitch, p, p.getRandom().nextLong()
                              );
                              String key = f.str("k");
                              if (key != null) {
                                 SoundInstance old = PLAYING.remove(f.str("uuid") + key);
                                 if (old != null) {
                                    mc.getSoundManager().stop(old);
                                 }

                                 PLAYING.put(f.str("uuid") + key, inst);
                              }

                              mc.getSoundManager().play(inst);
                           } catch (Exception var9) {
                           }
                        }
                     }
                  }
               );
            break;
         case "psound_stop":
            UUID stopped = uuid(f.str("uuid"));
            Minecraft.getInstance().execute(() -> {
               if (stopped == null) return;
               SoundInstance old = PLAYING.remove(stopped + f.str("k"));
               if (old != null) {
                  Minecraft.getInstance().getSoundManager().stop(old);
               }
            });
            break;
         case "disconnected":
            SCREENS.values().forEach(screen -> screen.img.release());
            SCREENS.clear();
            PLAYING.values().forEach(Minecraft.getInstance().getSoundManager()::stop);
            PLAYING.clear();
      }
   }

   private static boolean near(UUID id) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null) return false;
      Player player = mc.level.getPlayerByUUID(id);
      return player != null && player != mc.player && player.distanceToSqr(mc.player) < 1024.0;
   }

   private static boolean visible() {
      return Phone.get().visible();
   }

   private static UUID uuid(String value) {
      if (value == null) return null;
      try {
         return UUID.fromString(value);
      } catch (IllegalArgumentException malformed) {
         return null;
      }
   }

   private record Screen(DynImage img, long at) {
   }
}
