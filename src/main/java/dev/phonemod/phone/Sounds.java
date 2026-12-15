package dev.phonemod.phone;

import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.media.CustomTones;
import dev.phonemod.phone.net.Nearby;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class Sounds {
   public static final SoundEvent BEEP = of("beep");
   public static final SoundEvent CLOSE = of("close");
   public static final SoundEvent COIN = of("coin");
   public static final SoundEvent CONNECT = of("connect");
   public static final SoundEvent DIALING = of("dialing");
   public static final SoundEvent END = of("end");
   public static final SoundEvent KEY_DELETE = of("key_delete");
   public static final SoundEvent LOCK = of("lock");
   public static final SoundEvent NOTIFY = of("notify");
   public static final SoundEvent OPEN = of("open");
   public static final SoundEvent RECEIVE = of("receive");
   public static final SoundEvent RINGTONE = of("ringtone");
   public static final SoundEvent SEND = of("send");
   public static final SoundEvent SHUTTER = of("shutter");
   public static final SoundEvent SPARKLE = of("sparkle");
   public static final SoundEvent TAP = of("tap");
   public static final SoundEvent TOGGLE = of("toggle");
   public static final SoundEvent UNLOCK = of("unlock");
   //? if >=26.4 {
   /*public static final SoundInstance CUSTOM = SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(RINGTONE), 1.0F, 1.0F);
   *///?} else {
   public static final SoundInstance CUSTOM = SimpleSoundInstance.forUI(RINGTONE, 1.0F);
   //?}
   public static final String[][] RINGTONES = new String[][]{
      {"default", "Marimba (Default)"},
      {"13", "13"},
      {"cat", "Cat"},
      {"blocks", "Blocks"},
      {"chirp", "Chirp"},
      {"far", "Far"},
      {"mall", "Mall"},
      {"mellohi", "Mellohi"},
      {"stal", "Stal"},
      {"strad", "Strad"},
      {"ward", "Ward"},
      {"11", "11"},
      {"wait", "Wait"},
      {"pigstep", "Pigstep"},
      {"otherside", "Otherside"},
      {"5", "5"},
      {"relic", "Relic"},
      {"creator", "Creator"},
      {"creator_music_box", "Creator (Music Box)"},
      {"precipice", "Precipice"},
      {"tears", "Tears"},
      {"lava_chicken", "Lava Chicken"}
   };
   private static SoundInstance ringInst;

   private Sounds() {
   }

   private static SoundEvent of(String name) {
      return SoundEvent.createVariableRangeEvent(Ids.of(name));
   }

   public static void play(SoundEvent s) {
      play(s, 1.0F, 1.0F);
   }

   public static void play(SoundEvent s, float pitch, float volume) {
      start(s, pitch, volume);
   }

   public static SoundInstance start(SoundEvent s, float pitch, float volume) {
      if (!Settings.get().sounds) {
         return null;
      } else {
         volume *= Math.max(0.0F, Math.min(1.0F, Settings.get().volume));
         if (volume <= 0.01F) {
            return null;
         } else {
            try {
               //? if >=26.4 {
               /*SimpleSoundInstance inst = SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(s), pitch, volume);
               *///?} else {
               SimpleSoundInstance inst = SimpleSoundInstance.forUI(s, pitch, volume);
               //?}
               Minecraft.getInstance().getSoundManager().play(inst);
               if (s == NOTIFY || s == SEND || s == SHUTTER || s == LOCK || s == UNLOCK || s == BEEP || s == SPARKLE) {
                  Nearby.share(s, pitch, volume, null);
               }

               return inst;
            } catch (Throwable var4) {
               return null;
            }
         }
      }
   }

   public static SoundInstance startCustom(String id, float volume) {
      CustomTones.play(id, volume);
      return CUSTOM;
   }

   public static void stop(SoundInstance inst) {
      if (inst == CUSTOM) {
         CustomTones.stop();
      }

      if (inst != null && inst == ringInst) {
         ringInst = null;
         Nearby.shareStop("ring");
      }

      if (inst != CUSTOM) {
         if (inst != null) {
            try {
               Minecraft.getInstance().getSoundManager().stop(inst);
            } catch (Throwable var2) {
            }
         }
      }
   }

   public static void notifySound(float volume) {
      int dnd = Settings.get().dnd;
      if (dnd != 2) {
         play(NOTIFY, 1.0F, volume * (dnd == 1 ? 0.25F : 1.0F));
      }
   }

   public static String ringtoneName(String id) {
      if (CustomTones.isCustom(id)) {
         return CustomTones.name(id);
      } else {
         for (String[] r : RINGTONES) {
            if (r[0].equals(id)) {
               return r[1];
            }
         }

         return RINGTONES[0][1];
      }
   }

   public static SoundEvent ringtone(String id) {
      return id != null && !id.equals("default") ? SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("music_disc." + id)) : RINGTONE;
   }

   public static SoundInstance startRingtone() {
      return startRingtone(null);
   }

   public static String ringtoneFor(String uuid) {
      String id = uuid == null ? null : Settings.get().contactRingtones.get(uuid);
      if (CustomTones.isCustom(id) && !Files.exists(CustomTones.file(id))) {
         id = null;
      }

      return id != null ? id : Settings.get().ringtone;
   }

   public static SoundInstance startRingtone(String from) {
      int dnd = Settings.get().dnd;
      if (dnd == 2) {
         return null;
      } else {
         String id = ringtoneFor(from);
         float vol = dnd == 1 ? 0.25F : 0.9F;
         if (CustomTones.isCustom(id)) {
            ringInst = startCustom(id, vol);
            Nearby.share(RINGTONE, 1.0F, vol, "ring");
            return ringInst;
         } else {
            SoundEvent ev = ringtone(id);
            ringInst = start(ev, 1.0F, vol);
            if (ringInst != null) {
               Nearby.share(ev, 1.0F, vol, "ring");
            }

            return ringInst;
         }
      }
   }

   public static boolean playing(SoundInstance inst) {
      if (inst == CUSTOM) {
         return CustomTones.playing();
      } else {
         try {
            return inst != null && Minecraft.getInstance().getSoundManager().isActive(inst);
         } catch (Throwable var2) {
            return false;
         }
      }
   }

   public static void key(boolean delete) {
      if (Settings.get().keyClicks) {
         play(delete ? KEY_DELETE : TAP, 0.95F + (float)Math.random() * 0.1F, 0.6F);
      }
   }
}
