package dev.phonemod.phone.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
//? if >=26.3 {
/*import com.mojang.renderpearl.api.commands.CommandEncoder;
*///?} else {
import com.mojang.blaze3d.systems.CommandEncoder;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.mixin.CameraAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

public final class SelfieCam {
   public static float FOV = 80.0F;
   public static float FORWARD = 0.85F;
   public static float SIDE = 0.2F;
   public static float DOWN = 0.06F;
   public static float ARM_DOWN = 0.45F;
   public static float ARM_OUT = -0.1F;
   public static float FRONT_FORWARD = 0.95F;
   public static float FRONT_DOWN = 0.04F;
   public static float FRONT_ARM_OUT = -0.45F;
   public static float FRONT_ARM_DOWN = 0.4F;
   public static float WIDE_STRETCH = 1.6F;
   private static boolean pass;
   private static long last;
   private static boolean warned;
   private static boolean failed;
   private static final long[] GAP = new long[]{80000000L, 48000000L, 30000000L};
   public static float passFov = 80.0F;
   /** Selfie pose of the current front pass, shared with the model so camera, head and arm agree. */
   public static boolean passFlat;
   public static double passPitch;
   /** Camera placement of the current pass in camera space at scale 1 (see {@link SelfiePose}). */
   public static SelfiePose.Shot passShot;
   /** Selfie framing in arrow steps: the head sits this many steps right/up of centre in the preview. */
   private static int frameX;
   private static int frameY;

   public static int frameX() {
      return frameX;
   }

   public static int frameY() {
      return frameY;
   }

   /** Moves the head {@code dx} steps right and {@code dy} steps up in the selfie preview; false at the limit. */
   public static boolean nudgeFrame(int dx, int dy) {
      int x = SelfiePose.clampFrame(frameX + dx);
      int y = SelfiePose.clampFrame(frameY + dy);
      boolean moved = x != frameX || y != frameY;
      frameX = x;
      frameY = y;
      return moved;
   }

   private static long lastBack;

   public static float focusAmount() {
      float f = Phone.get().focus;
      return Math.max(0.0F, Math.min(1.0F, f));
   }

   public static float armOut() {
      float f = focusAmount();
      return ARM_OUT + (FRONT_ARM_OUT - ARM_OUT) * f;
   }

   public static float armDown() {
      float f = focusAmount();
      return ARM_DOWN + (FRONT_ARM_DOWN - ARM_DOWN) * f;
   }

   private SelfieCam() {
   }

   public static boolean inPass() {
      return pass;
   }

   static boolean renderBack(GameRenderer gr, DeltaTracker delta, RenderTarget target, int pw, int ph, float fov) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && !pass) {
         long now = System.nanoTime();
         long gap = GAP[Settings.get().camQ()];
         if (now - lastBack < gap) {
            return true;
         } else {
            lastBack = now;

            //? if >=26.3 {
            /*Camera cam = gr.mainCamera();
            CameraAccessor acc = (CameraAccessor)cam;
            float oldFov = acc.phone$fov();
            try {
               passFov = fov;
               pass = true;
               acc.phone$setFov(fov);
               reextract(gr, delta);
               gr.renderLevel();
            } catch (Throwable var16) {
               failed = true;
               if (!warned) {
                  warned = true;
                  System.err.println("[phone] camera pass failed: " + var16);
                  var16.printStackTrace();
            *///?} else if >=26.2 {
            /*Camera cam = gr.mainCamera();
            CameraAccessor acc = (CameraAccessor)cam;
            float oldFov = acc.phone$fov();
            try {
               passFov = fov;
               pass = true;
               acc.phone$setFov(fov);
               reextract(gr, delta);
               gr.renderLevel(delta);
            } catch (Throwable var16) {
               failed = true;
               if (!warned) {
                  warned = true;
                  System.err.println("[phone] camera pass failed: " + var16);
                  var16.printStackTrace();
            *///?} else {
            label51: {
               boolean enc;
               try {
                  passFov = fov;
                  pass = true;
                  gr.renderLevel(delta);
                  break label51;
               } catch (Throwable var16) {
                  failed = true;
                  if (!warned) {
                     warned = true;
                     System.err.println("[phone] camera pass failed: " + var16);
                     var16.printStackTrace();
                  }

                  enc = false;
               } finally {
                  pass = false;
                  releaseClouds(mc);
            //?}
               }

               //? if >=26.2 {
               /*return false;
            } finally {
               pass = false;
               releaseClouds(mc);
               acc.phone$setFov(oldFov);
               try { reextract(gr, delta); } catch (Throwable ignored) {}
               *///?} else {
               return enc;
               //?}
            }

            //? if >=26.2 {
            /*RenderTarget main = mc.gameRenderer.mainRenderTarget();
            *///?} else {
            RenderTarget main = mc.getMainRenderTarget();
            //?}
            CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
            enc.copyTextureToTexture(main.getColorTexture(), target.getColorTexture(), 0, 0, 0, 0, 0, pw, ph);
            //? if >=26.2 {
            /*enc.clearColorAndDepthTextures(main.getColorTexture(), new org.joml.Vector4f(0.0F, 0.0F, 0.0F, 0.0F), main.getDepthTexture(), 1.0);
            *///?} else {
            enc.clearColorAndDepthTextures(main.getColorTexture(), 0, main.getDepthTexture(), 1.0);
            //?}
            return true;
         }
      } else {
         return false;
      }
   //? if >=26.3 {
   /*}

   /^*
    * Since 26.1 the world is drawn from a "render state" gathered before the frame. After moving the
    * camera, gather the camera's and the world's part again so the extra picture is really from there.
    ^/
   private static void reextract(GameRenderer gr, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      Camera cam = gr.mainCamera();
      float pt = delta.getGameTimeDeltaPartialTick(false);
      ((dev.phonemod.phone.mixin.GameRendererAccessor)gr).phone$extractCamera(delta, pt);
      mc.levelExtractor.extract(delta, cam, pt);
   *///?} else if >=26.2 <26.3 {
   /*}

   /^*
    * Since 26.1 the world is drawn from a "render state" gathered before the frame. After moving the
    * camera, gather the camera's and the world's part again so the extra picture is really from there.
    ^/
   private static void reextract(GameRenderer gr, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      Camera cam = gr.mainCamera();
      float pt = delta.getGameTimeDeltaPartialTick(false);
      ((dev.phonemod.phone.mixin.GameRendererAccessor)gr).phone$extractCamera(delta, pt, cam.getCameraEntityPartialTicks(delta));
      mc.levelExtractor.extract(delta, cam, pt);
   *///?}
   }

   /**
    * Gives the main view fresh cloud data after a phone pass. Clouds keep their offset from the camera in a ring of
    * three buffers that Minecraft advances only when a frame is shown, and a slot is written without waiting for the
    * GPU. The main view renders right after this pass in the same frame, so it overwrote the pass's offset before
    * the pass's clouds were drawn on some frames: the phone's clouds jumped between two places. Advancing the ring
    * here keeps the two apart; the ring's fences hold each slot until the draw that reads it has run.
    */
   private static void releaseClouds(Minecraft mc) {
      mc.levelRenderer.endFrame();
   }

   static void disablePass() {
      if (!failed) System.err.println("[phone] Camera target unavailable, using compatibility capture");
      failed = true;
   }

   static void resetBack() { lastBack = 0; }
   static void resetSelfie() { last = 0; }

   public static boolean usable() {
      return !failed && !Settings.get().cameraCompatibility && Shaders.secondaryPassSafe();
   }

   static boolean render(GameRenderer gr, DeltaTracker delta, RenderTarget target, int pw, int ph) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && !pass) {
         long now = System.nanoTime();
         long gap = GAP[Settings.get().camQ()];
         if (now - last < gap) {
            return true;
         } else {
            last = now;
            //? if >=26.2 {
            /*Camera cam = gr.mainCamera();
            *///?} else {
            Camera cam = gr.getMainCamera();
            //?}
            CameraAccessor acc = (CameraAccessor)cam;
            Vec3 oldPos = cam.position();
            float oldY = cam.yRot();
            float oldX = cam.xRot();
            boolean oldDetached = acc.phone$detached();
            //? if >=26.2 {
            /*float oldFov = acc.phone$fov();
            *///?}
            float pt = delta.getGameTimeDeltaPartialTick(false);

            label110: {
               boolean enc;
               try {
                  Vec3 eye = player.getEyePosition(pt);
                  float yaw = player.getViewYRot(pt);
                  double r = Math.toRadians(yaw);
                  Vec3 left = new Vec3(Math.cos(r), 0.0, Math.sin(r));
                  Pose pose = player.getPose();
                  boolean flat = player.isFallFlying() || pose == Pose.SWIMMING;
                  //? if >=26.4 {
                  /*float pitch = flat
                     ? Math.clamp(player.getViewXRot(pt), -50.0F, 50.0F)
                  *///?} else {
                  float pitch = flat
                     ? Mth.clamp(player.getViewXRot(pt), -50.0F, 50.0F)
                  //?}
                     : (float)SelfiePose.clampPitch(player.getViewXRot(pt));
                  double pr = Math.toRadians(pitch);
                  Vec3 fwd = new Vec3(-Math.sin(r) * Math.cos(pr), -Math.sin(pr), Math.cos(r) * Math.cos(pr));
                  Vec3 up = left.cross(fwd).normalize().scale(-1.0);
                  if (up.y < 0.0) {
                     up = up.scale(-1.0);
                  }

                  if (flat) {
                     Vec3 look = player.getViewVector(pt);
                     eye = player.getPosition(pt).add(look.scale(1.45 * player.getScale())).add(0.0, 0.25 * player.getScale(), 0.0);
                  }

                  float side = SelfieView.phoneLeft() ? 1.0F : -1.0F;
                  float s = player.getScale();
                  double t = System.currentTimeMillis() / 1000.0;
                  double shake = 0.006 * s;
                  float fz = focusAmount();
                  float fwdD = FORWARD + (FRONT_FORWARD - FORWARD) * fz;
                  float sideD = SIDE * (1.0F - fz);
                  float downD = DOWN + (FRONT_DOWN - DOWN) * fz;
                  Vec3 pos;
                  Vec3 aim;
                  if (flat) {
                     pos = eye.add(fwd.scale(fwdD * s))
                        .add(left.scale(side * sideD * s))
                        .add(up.scale(-downD * s))
                        .add(Math.sin(t * 1.7) * shake, Math.sin(t * 2.3) * shake, Math.cos(t * 1.3) * shake);
                     aim = eye.add(up.scale(-0.04 * s)).subtract(pos);
                  } else {
                     // orbit the head centre: the phone rises over the head when looking up and drops when looking down;
                     // arrow framing slides the phone in its own image plane
                     float fov = SelfieView.call && !SelfieView.camera ? 96.0F : FOV;
                     double aspect = SelfieView.width() / (double)Math.max(1, SelfieView.height());
                     SelfiePose.Shot shot = SelfiePose.shot(pitch, side * sideD, downD, fwdD, 1.0, frameX, frameY, fov, aspect);
                     double[] c = shot.pos();
                     double[] g = shot.target();
                     Vec3 hf = new Vec3(-Math.sin(r), 0.0, Math.cos(r));
                     Vec3 look = eye.add(left.scale(g[0] * s)).add(0.0, g[1] * s, 0.0).add(hf.scale(g[2] * s));
                     pos = eye.add(left.scale(c[0] * s)).add(0.0, c[1] * s, 0.0).add(hf.scale(c[2] * s))
                        .add(Math.sin(t * 1.7) * shake, Math.sin(t * 2.3) * shake, Math.cos(t * 1.3) * shake);
                     aim = look.subtract(pos);
                     passShot = shot;
                  }
                  passFlat = flat;
                  passPitch = pitch;
                  float camYaw = (float)Math.toDegrees(Math.atan2(-aim.x, aim.z));
                  float camPitch = (float)(-Math.toDegrees(Math.atan2(aim.y, Math.sqrt(aim.x * aim.x + aim.z * aim.z))));
                  acc.phone$setPosition(pos);
                  //? if >=26.4 {
                  /*acc.phone$setRotation(camYaw, Math.clamp(camPitch, -89.0F, 89.0F));
                  *///?} else {
                  acc.phone$setRotation(camYaw, Mth.clamp(camPitch, -89.0F, 89.0F));
                  //?}
                  acc.phone$setDetached(true);
                  passFov = SelfieView.call && !SelfieView.camera ? 96.0F : FOV;
                  pass = true;
                  //? if >=26.3 {
                  /*acc.phone$setFov(passFov);
                  reextract(gr, delta);
                  gr.renderLevel();
                  *///?} else if >=26.2 {
                  /*acc.phone$setFov(passFov);
                  reextract(gr, delta);
                  gr.renderLevel(delta);
                  *///?} else {
                  gr.renderLevel(delta);
                  //?}
                  break label110;
               } catch (Throwable var47) {
                  failed = true;
                  if (!warned) {
                     warned = true;
                     System.err.println("[phone] front camera failed, using the simple one: " + var47);
                     var47.printStackTrace();
                  }

                  enc = false;
               } finally {
                  pass = false;
                  releaseClouds(mc);
                  acc.phone$setPosition(oldPos);
                  acc.phone$setRotation(oldY, oldX);
                  acc.phone$setDetached(oldDetached);
                  //? if >=26.2 {
                  /*acc.phone$setFov(oldFov);
                  try { reextract(gr, delta); } catch (Throwable ignored) {}
                  *///?}
               }

               return enc;
            }

            //? if >=26.2 {
            /*RenderTarget var49 = mc.gameRenderer.mainRenderTarget();
            *///?} else {
            RenderTarget var49 = mc.getMainRenderTarget();
            //?}
            CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
            enc.copyTextureToTexture(var49.getColorTexture(), target.getColorTexture(), 0, 0, 0, 0, 0, pw, ph);
            //? if >=26.2 {
            /*enc.clearColorAndDepthTextures(var49.getColorTexture(), new org.joml.Vector4f(0.0F, 0.0F, 0.0F, 0.0F), var49.getDepthTexture(), 1.0);
            *///?} else {
            enc.clearColorAndDepthTextures(var49.getColorTexture(), 0, var49.getDepthTexture(), 1.0);
            //?}
            return true;
         }
      } else {
         return false;
      }
   }
}
