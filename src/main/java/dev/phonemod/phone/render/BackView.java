package dev.phonemod.phone.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;

public final class BackView {
   public static volatile boolean wanted;
   public static volatile float fov = 70.0F;
   private static TextureTarget target;
   private static boolean valid;

   private BackView() {
   }

   public static boolean active() {
      return wanted && SelfieCam.usable() && Minecraft.getInstance().level != null;
   }

   public static boolean ready() {
      return active() && valid && target != null;
   }

   public static RenderTarget target() {
      return target;
   }

   static void update(GameRenderer gr, DeltaTracker delta) {
      valid = false;
      try {
         render(gr, delta);
      } catch (RuntimeException | LinkageError e) {
         SelfieCam.disablePass();
      }
   }

   private static void render(GameRenderer gr, DeltaTracker delta) {
      //? if >=26.2 {
      /*RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
      *///?} else {
      RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
      //?}
      if (target == null || target.width != main.width || target.height != main.height) {
         valid = false;
         if (target != null) {
            target.destroyBuffers();
            target = null;
         }

         SelfieCam.resetBack();
         //? if >=26.3 {
         /*target = new TextureTarget("Phone back camera", main.width, main.height, com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM, null);
         *///?} else if >=26.2 {
         /*target = new TextureTarget("Phone back camera", main.width, main.height, false, com.mojang.blaze3d.GpuFormat.RGBA8_UNORM);
         *///?} else {
         target = new TextureTarget("Phone back camera", main.width, main.height, false);
         //?}
      }

      valid = SelfieCam.renderBack(gr, delta, target, main.width, main.height, fov);
   }
}
