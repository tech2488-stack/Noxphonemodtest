package dev.phonemod.phone.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.phonemod.phone.data.Settings;
import java.lang.reflect.Method;
import java.util.StringJoiner;
import net.fabricmc.loader.api.FabricLoader;

public final class Shaders {
   private static final FabricLoader LOADER = FabricLoader.getInstance();
   private static final boolean VULKAN = LOADER.isModLoaded("vulkanmod");
   private static String deviceBackend;
   private static boolean vulkanBackend;
   private static final FramePace pace = new FramePace();
   private static final boolean IRIS = LOADER.isModLoaded("iris");
   public static final String MODS = detected();

   private static String detected() {
      StringJoiner mods = new StringJoiner(", ");
      if (LOADER.isModLoaded("sodium")) mods.add("Sodium");
      if (IRIS) mods.add("Iris");
      if (VULKAN) mods.add("VulkanMod");
      if (LOADER.isModLoaded("immediatelyfast")) mods.add("ImmediatelyFast");
      if (LOADER.isModLoaded("nvidium")) mods.add("Nvidium");
      if (LOADER.isModLoaded("distanthorizons")) mods.add("Distant Horizons");
      if (LOADER.isModLoaded("modernfix")) mods.add("ModernFix");
      if (LOADER.isModLoaded("lithium")) mods.add("Lithium");
      if (LOADER.isModLoaded("ferritecore")) mods.add("FerriteCore");
      if (LOADER.isModLoaded("entityculling")) mods.add("Entity Culling");
      return mods.length() == 0 ? "None detected" : mods.toString();
   }

   public static String backend() {
      try {
         if (deviceBackend == null) {
            //? if >=26.2 {
            /*String name = RenderSystem.getDevice().getDeviceInfo().backendName();
            *///?} else {
            String name = RenderSystem.getDevice().getBackendName();
            //?}
            if (name == null || name.isBlank()) return "Unknown";
            deviceBackend = name;
            vulkanBackend = name.toLowerCase(java.util.Locale.ROOT).contains("vulkan");
         }
         return deviceBackend;
      } catch (RuntimeException | LinkageError unavailable) {
         return "Unknown";
      }
   }

   /** Secondary world rendering is not verified on Vulkan. Keep the normal capture fallback. */
   public static boolean secondaryPassSafe() {
      backend();
      if (VULKAN || vulkanBackend || active()) return false;
      return !IRIS || api != null;
   }

   public static String fallback() {
      if (PhoneHand.overlay()) return "Flat overlay";
      if (!SelfieCam.usable()) return "Simple camera";
      return IRIS && api == null ? "Iris API unavailable" : "None";
   }

   static void frame(long now) {
      pace.sample(now);
   }

   public static Settings.Profile profile(Settings s) {
      if (s.profile != Settings.Profile.AUTOMATIC) return s.profile;
      if (deviceBackend == null) backend();
      return s.effectiveProfile(vulkanBackend || pace.slow || IRIS && active());
   }

   private static Object api;
   private static Method inUse;
   private static boolean tried;
   public static boolean fake;

   private Shaders() {
   }

   public static boolean active() {
      if (fake) {
         return true;
      } else {
         if (!tried) {
            tried = true;
            if (IRIS) {
               try {
                  Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                  api = c.getMethod("getInstance").invoke(null);
                  inUse = c.getMethod("isShaderPackInUse");
               } catch (Throwable var2) {
                  api = null;
               }
            }
         }

         if (api == null) {
            return false;
         } else {
            try {
               return (Boolean)inUse.invoke(api);
            } catch (Throwable var1) {
               return false;
            }
         }
      }
   }
}
