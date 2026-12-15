package dev.phonemod.phone.render;

import dev.phonemod.phone.Phone;
import dev.phonemod.phone.Sounds;
import net.minecraft.client.Minecraft;
//? if >=26.2 {
/*import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.util.LightCoordsUtil;
*///?} else {
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
//?}
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class Flashlight {
   private static boolean on;
   private static volatile double[] beam;
   private static final double RANGE = 14.0;
   private static int lastBx = Integer.MIN_VALUE;
   private static int lastBy;
   private static int lastBz;
   private static int ticks;
   private static double lastDx;
   private static double lastDy;
   private static double lastDz;
   private static int[] lastArea;

   private Flashlight() {
   }

   public static boolean on() {
      return on;
   }

   public static boolean lit() {
      return on && Phone.get().mode() != Phone.Mode.AWAY;
   }

   public static void toggle() {
      on = !on;
      Sounds.play(Sounds.TAP, on ? 1.5F : 1.2F, 0.5F);
   }

   public static int levelAt(BlockPos pos) {
      double[] b = beam;
      if (b == null) {
         return 0;
      } else {
         double px = pos.getX() + 0.5 - b[0];
         double py = pos.getY() + 0.5 - b[1];
         double pz = pos.getZ() + 0.5 - b[2];
         double t = px * b[3] + py * b[4] + pz * b[5];
         if (!(t < -1.0) && !(t > 14.0)) {
            double ex = px - b[3] * t;
            double ey = py - b[4] * t;
            double ez = pz - b[5] * t;
            double perp = Math.sqrt(ex * ex + ey * ey + ez * ez);
            double radius = 1.3 + Math.max(0.0, t) * 0.33;
            if (perp > radius + 1.5) {
               return 0;
            } else {
               double l = 15.0 - Math.max(0.0, t) * 0.55 - Math.max(0.0, perp - radius * 0.5) * 2.2;
               return (int)Math.max(0L, Math.min(15L, Math.round(l)));
            }
         } else {
            return 0;
         }
      }
   }

   public static int brighten(int packed, int extra) {
      //? if >=26.2 {
      /*int block = LightCoordsUtil.block(packed);
      int sky = LightCoordsUtil.sky(packed);
      return extra > block ? LightCoordsUtil.pack(extra, sky) : packed;
      *///?} else {
      int block = LightTexture.block(packed);
      int sky = LightTexture.sky(packed);
      return extra > block ? LightTexture.pack(extra, sky) : packed;
      //?}
   }

   public static void tick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null && mc.levelRenderer != null) {
         boolean lit = lit();
         if (!lit) {
            if (beam != null) {
               beam = null;
               dirty(null);
            }
         } else {
            Vec3 eye = mc.player.getEyePosition();
            Vec3 dir = mc.player.getViewVector(1.0F);
            int bx = (int)Math.floor(eye.x);
            int by = (int)Math.floor(eye.y);
            int bz = (int)Math.floor(eye.z);
            boolean moved = bx != lastBx || by != lastBy || bz != lastBz || dir.x * lastDx + dir.y * lastDy + dir.z * lastDz < 0.985;
            ticks++;
            if (beam == null || moved && ticks >= 3) {
               ticks = 0;
               lastBx = bx;
               lastBy = by;
               lastBz = bz;
               lastDx = dir.x;
               lastDy = dir.y;
               lastDz = dir.z;
               beam = new double[]{eye.x, eye.y, eye.z, dir.x, dir.y, dir.z};
               int[] area = area(eye, dir);
               dirty(area);
            }
         }
      } else {
         beam = null;
      }
   }

   private static int[] area(Vec3 eye, Vec3 dir) {
      Vec3 end = eye.add(dir.scale(14.0));
      double r = 7.92;
      int x0 = (int)Math.floor((Math.min(eye.x, end.x) - r) / 16.0);
      int x1 = (int)Math.floor((Math.max(eye.x, end.x) + r) / 16.0);
      int y0 = (int)Math.floor((Math.min(eye.y, end.y) - r) / 16.0);
      int y1 = (int)Math.floor((Math.max(eye.y, end.y) + r) / 16.0);
      int z0 = (int)Math.floor((Math.min(eye.z, end.z) - r) / 16.0);
      int z1 = (int)Math.floor((Math.max(eye.z, end.z) + r) / 16.0);
      return new int[]{x0, y0, z0, x1, y1, z1};
   }

   private static void dirty(int[] area) {
      //? if >=26.2 {
      /*// 26.x: the world sections are marked for rebuilding on the level extractor
      LevelExtractor lr = Minecraft.getInstance().levelExtractor;
      *///?} else {
      LevelRenderer lr = Minecraft.getInstance().levelRenderer;
      //?}

      try {
         if (lastArea != null) {
            lr.setSectionRangeDirty(lastArea[0], lastArea[1], lastArea[2], lastArea[3], lastArea[4], lastArea[5]);
         }

         if (area != null) {
            lr.setSectionRangeDirty(area[0], area[1], area[2], area[3], area[4], area[5]);
         }
      } catch (Throwable var3) {
      }

      lastArea = area;
   }
}
