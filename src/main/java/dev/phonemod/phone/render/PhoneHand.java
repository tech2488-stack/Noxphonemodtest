package dev.phonemod.phone.render;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.media.ViewCapture;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.PhoneRenderer;
import net.minecraft.client.Minecraft;
//? if >=26.2 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
//?}
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class PhoneHand {
   public static int mouseX = -1;
   public static int mouseY = -1;
   public static volatile float[][] corners;
   public static float HELD_X = -0.36F;
   public static float HELD_Y = -0.12F;
   public static float HELD_Z = -0.66F;
   public static float HELD_YAW = 16.0F;
   public static float HELD_PITCH = -7.0F;
   public static float HELD_ROLL = 6.0F;
   public static float WIDTH = 0.28F;
   public static float DEPTH = 0.032F;
   public static float SHOW_BACK = 0.0F;
   public static float ARM_X = 0.0F;
   public static float ARM_Y = 0.06F;
   public static float ARM_Z = -0.04F;
   public static float STRETCH = 1.7F;
   public static float OTHER_X = 0.04F;
   public static float OTHER_Y = 0.06F;
   public static float OTHER_Z = -0.04F;
   private static final PhonePlacement placement = new PhonePlacement();

   private PhoneHand() {
   }

   public static boolean render(AbstractClientPlayer player, InteractionHand hand, float pt, PoseStack ps, SubmitNodeCollector collector, int light) {
      Phone phone = Phone.get();
      if (!phone.inWorld() || !phone.visible() && phone.outPrev <= 0.002F) {
         corners = null;
         return false;
      }
      Settings set = Settings.get();
      HumanoidArm arm = set.rightHand ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
      InteractionHand phoneHand = player.getMainArm() == arm ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
      if (hand != phoneHand) {
         return renderOther(player, hand, pt, ps, collector, light, arm);
      } else {
         float out = phone.outPrev + (phone.out - phone.outPrev) * pt;
         if (out <= 0.002F) {
            corners = null;
            return false;
         } else {
            boolean flat = overlay();
            float focus = phone.focusPrev + (phone.focus - phone.focusPrev) * pt;
            float e = Math.max(0.0F, focus);
            float o = Math.min(1.04F, out);
            float f = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
            float swingTilt = (phone.focus - phone.focusPrev) * 38.0F + (phone.out - phone.outPrev) * 22.0F;
            float w = WIDTH * set.heldSize * ((G.shortSide + 18F) / 198F);
            float h = PhoneMesh.height(w);
            float landT = Math.clamp(phone.landPrev + (phone.land - phone.landPrev) * pt, 0F, 1.05F);
            float heldX = f > 0.0F ? -HELD_X : HELD_X;
            float yaw = lerp(-f * HELD_YAW, 0.0F, e);
            float pitch = lerp(HELD_PITCH, 0.0F, e) - (1.0F - o) * 30.0F + swingTilt;
            float roll = lerp(f * HELD_ROLL, 0.0F, e);
            Minecraft mc = Minecraft.getInstance();
            Window win = mc.getWindow();
            int bottom = mc.gameMode != null && mc.gameMode.canHurtPlayer() ? 52 : 31;
            float mix = Math.min(1, e);
            placement.fit(win.getGuiScaledWidth(), win.getGuiScaledHeight(), bottom, w, h, DEPTH,
               yaw, pitch, roll + landT * 90F, mix, set.focusSize, heldX, HELD_Y, HELD_Z,
               lerp(set.heldX, set.focusX, mix), lerp(set.heldY, set.focusY, mix));
            ps.pushPose();
            ps.translate(placement.x, placement.y - (1.0F - o) * 0.6F, placement.z);
            //? if >=26.3 {
            /*ps.rotate(Axis.YP.rotationDegrees(yaw));
            ps.rotate(Axis.XP.rotationDegrees(pitch));
            ps.rotate(Axis.ZP.rotationDegrees(roll));
            *///?} else {
            ps.mulPose(Axis.YP.rotationDegrees(yaw));
            ps.mulPose(Axis.XP.rotationDegrees(pitch));
            ps.mulPose(Axis.ZP.rotationDegrees(roll));
            //?}
            ps.pushPose();
            //? if >=26.3 {
            /*ps.rotate(Axis.ZP.rotationDegrees(-f * HELD_ROLL));
            ps.rotate(Axis.XP.rotationDegrees(-HELD_PITCH));
            ps.rotate(Axis.YP.rotationDegrees(f * HELD_YAW));
            *///?} else {
            ps.mulPose(Axis.ZP.rotationDegrees(-f * HELD_ROLL));
            ps.mulPose(Axis.XP.rotationDegrees(-HELD_PITCH));
            ps.mulPose(Axis.YP.rotationDegrees(f * HELD_YAW));
            //?}
            ps.translate(-heldX - f * ARM_X, -HELD_Y + ARM_Y, -HELD_Z + ARM_Z);
            drawArm(player, ps, collector, light, arm, STRETCH);
            ps.popPose();
            if (landT > 0.0F) {
               //? if >=26.3 {
               /*ps.rotate(Axis.ZP.rotationDegrees(landT * 90.0F));
               *///?} else {
               ps.mulPose(Axis.ZP.rotationDegrees(landT * 90.0F));
               //?}
            }

            boolean ready = PhoneScreenTexture.get().ready();
            float vm = PhoneScreenTexture.vMax;
            float um = PhoneScreenTexture.uMax;
            float v0 = PhoneScreenTexture.vTop;
            float v1 = PhoneScreenTexture.vBottom;
            if (SHOW_BACK > 0.0F) {
               ps.pushPose();
               //? if >=26.3 {
               /*ps.rotate(Axis.YP.rotationDegrees(SHOW_BACK));
               *///?} else {
               ps.mulPose(Axis.YP.rotationDegrees(SHOW_BACK));
               //?}
            }

            if (!flat) {
               PhoneMesh.draw(
                  ps,
                  collector,
                  light,
                  w,
                  DEPTH,
                  set.caseColor,
                  ready ? PhoneScreenTexture.ID : Ids.of("textures/entity/phone.png"),
                  ready ? 0.0F : 0.5F,
                  ready ? v0 : 0.0F,
                  ready ? um : 0.75F,
                  ready ? v1 : 1.0F,
                  true,
                  ready && PhoneScreenTexture.sideways
               );
            }

            if (SHOW_BACK > 0.0F) {
               ps.popPose();
            }

            float[][] cs = project(ps.last().pose(), PhoneMesh.screenCorners(w, DEPTH));
            corners = PhoneScreenTexture.sideways ? new float[][]{cs[1], cs[2], cs[3], cs[0]} : cs;
            ps.popPose();
            return true;
         }
      }
   }

   public static boolean overlay() {
      return Phone.get().visible() && ViewCapture.worldFeed() && Shaders.active();
   }

   //? if >=26.2 {
   /*public static void renderFlat(GuiGraphicsExtractor gg, float pt) {
   *///?} else {
   public static void renderFlat(GuiGraphics gg, float pt) {
   //?}
      float[][] c = corners;
      if (c != null) {
         Settings set = Settings.get();
         int W = G.screenW;
         int H = G.screenH;
         int CASE = 5;
         int BEZEL = 4;
         float exX = (c[1][0] - c[0][0]) / W;
         float exY = (c[1][1] - c[0][1]) / W;
         float eyX = (c[3][0] - c[0][0]) / H;
         float eyY = (c[3][1] - c[0][1]) / H;
         float k = (float)Math.sqrt(exX * exX + exY * exY);
         if (!(k < 1.0E-4F)) {
            Matrix3x2fStack pose = gg.pose();
            pose.pushMatrix();
            pose.mul(new Matrix3x2f(exX, exY, eyX, eyY, c[0][0], c[0][1]));
            G g = new G(gg, k);
            int in = CASE + BEZEL;
            int caseColor = set.caseColor | 0xFF000000;
            g.round(-in, -in, W + 2 * in, H + 2 * in, Math.round(4.0F), caseColor);
            g.fill(-BEZEL, -BEZEL, W + 2 * BEZEL, H + 2 * BEZEL, -16053492);
            pose.pushMatrix();
            pose.scale(1.0F / k, 1.0F / k);
            PhoneRenderer.renderScreen(gg, k, mouseX, mouseY, pt);
            pose.popMatrix();
            pose.popMatrix();
         }
      }
   }

   private static boolean renderOther(
      AbstractClientPlayer player, InteractionHand hand, float pt, PoseStack ps, SubmitNodeCollector collector, int light, HumanoidArm phoneArm
   ) {
      Phone phone = Phone.get();
      if (!player.getItemInHand(hand).isEmpty()) {
         return false;
      } else {
         float out = phone.outPrev + (phone.out - phone.outPrev) * pt;
         if (out <= 0.002F) {
            return false;
         } else {
            float focus = phone.focusPrev + (phone.focus - phone.focusPrev) * pt;
            float e = Math.max(0.0F, focus);
            HumanoidArm arm = phoneArm.getOpposite();
            float f = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
            float o = Math.min(1.04F, out);
            ps.pushPose();
            ps.translate(0.0F, -o * 0.7F - e * 0.6F, 0.0F);
            drawArm(player, ps, collector, light, arm, 1.0F);
            ps.popPose();
            return true;
         }
      }
   }

   private static void drawArm(AbstractClientPlayer player, PoseStack ps, SubmitNodeCollector collector, int light, HumanoidArm arm, float stretch) {
      if (!player.isInvisible()) {
         float f = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
         ps.translate(f * 0.64000005F, -0.6F, -0.71999997F);
         //? if >=26.3 {
         /*ps.rotate(Axis.YP.rotationDegrees(f * 45.0F));
         *///?} else {
         ps.mulPose(Axis.YP.rotationDegrees(f * 45.0F));
         //?}
         ps.translate(f * -1.0F, 3.6F, 3.5F);
         //? if >=26.3 {
         /*ps.rotate(Axis.ZP.rotationDegrees(f * 120.0F));
         ps.rotate(Axis.XP.rotationDegrees(200.0F));
         ps.rotate(Axis.YP.rotationDegrees(f * -135.0F));
         *///?} else {
         ps.mulPose(Axis.ZP.rotationDegrees(f * 120.0F));
         ps.mulPose(Axis.XP.rotationDegrees(200.0F));
         ps.mulPose(Axis.YP.rotationDegrees(f * -135.0F));
         //?}
         ps.translate(f * 5.6F, 0.0F, 0.0F);
         if (stretch != 1.0F) {
            ps.translate(0.0F, -(stretch - 1.0F) * 0.5F, 0.0F);
            ps.scale(1.0F, stretch, 1.0F);
         }

         Minecraft mc = Minecraft.getInstance();
         //? if >=26.2 {
         /*AvatarRenderer<?> renderer = (AvatarRenderer<?>)mc.getEntityRenderDispatcher().getRenderer(player);
         *///?} else {
         AvatarRenderer<?> renderer = mc.getEntityRenderDispatcher().getPlayerRenderer(player);
         //?}
         Identifier skin = player.getSkin().body().texturePath();
         if (arm == HumanoidArm.RIGHT) {
            //? if >=26.4 {
            /*renderer.submitRightHand(ps, collector, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
            *///?} else {
            renderer.renderRightHand(ps, collector, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
            //?}
         } else {
            //? if >=26.4 {
            /*renderer.submitLeftHand(ps, collector, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
            *///?} else {
            renderer.renderLeftHand(ps, collector, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
            //?}
         }
      }
   }

   private static float[][] project(Matrix4f pose, float[][] pts) {
      Minecraft mc = Minecraft.getInstance();
      float gw = mc.getWindow().getGuiScaledWidth();
      float gh = mc.getWindow().getGuiScaledHeight();
      float aspect = (float)mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
      float fy = 1.0F / (float)Math.tan(Math.toRadians(35.0));
      Matrix4f full = new Matrix4f(RenderSystem.getModelViewStack()).mul(pose);
      float[][] out = new float[pts.length][];

      for (int i = 0; i < pts.length; i++) {
         Vector4f v = full.transform(new Vector4f(pts[i][0], pts[i][1], pts[i][2], 1.0F));
         float zz = Math.max(0.01F, -v.z);
         float nx = v.x / zz * fy / aspect;
         float ny = v.y / zz * fy;
         out[i] = new float[]{(nx + 1.0F) / 2.0F * gw, (1.0F - ny) / 2.0F * gh};
      }

      return out;
   }

   private static double[] homography(float[][] c) {
      double x0 = c[0][0];
      double y0 = c[0][1];
      double x1 = c[1][0];
      double y1 = c[1][1];
      double x2 = c[2][0];
      double y2 = c[2][1];
      double x3 = c[3][0];
      double y3 = c[3][1];
      double dx1 = x1 - x2;
      double dx2 = x3 - x2;
      double dx3 = x0 - x1 + x2 - x3;
      double dy1 = y1 - y2;
      double dy2 = y3 - y2;
      double dy3 = y0 - y1 + y2 - y3;
      double den = dx1 * dy2 - dx2 * dy1;
      double g = (dx3 * dy2 - dx2 * dy3) / den;
      double h = (dx1 * dy3 - dx3 * dy1) / den;
      return new double[]{x1 - x0 + g * x1, x3 - x0 + h * x3, x0, y1 - y0 + g * y1, y3 - y0 + h * y3, y0, g, h, 1.0};
   }

   public static double[] toGui(double px, double py) {
      float[][] c = corners;
      if (c == null) {
         return null;
      } else {
         double[] m = homography(c);
         double u = (px + G.insetX) / G.screenW;
         double v = (py + G.insetY) / G.screenH;
         double w = m[6] * u + m[7] * v + m[8];
         return new double[]{(m[0] * u + m[1] * v + m[2]) / w, (m[3] * u + m[4] * v + m[5]) / w};
      }
   }

   public static double[] toPhone(double gx, double gy) {
      float[][] c = corners;
      if (c == null) {
         return null;
      } else {
         double[] m = homography(c);
         double a = m[0];
         double b = m[1];
         double cc = m[2];
         double d = m[3];
         double e = m[4];
         double f = m[5];
         double g = m[6];
         double h = m[7];
         double i = m[8];
         double A = e * i - f * h;
         double B = -(d * i - f * g);
         double C = d * h - e * g;
         double D = -(b * i - cc * h);
         double E = a * i - cc * g;
         double F = -(a * h - b * g);
         double Gm = b * f - cc * e;
         double H = -(a * f - cc * d);
         double I = a * e - b * d;
         double det = a * A + b * B + cc * C;
         if (Math.abs(det) < 1.0E-12) {
            return null;
         } else {
            double u = (A * gx + D * gy + Gm) / det;
            double v = (B * gx + E * gy + H) / det;
            double w = (C * gx + F * gy + I) / det;
            return Math.abs(w) < 1.0E-12 ? null : new double[]{u / w * G.screenW - G.insetX, v / w * G.screenH - G.insetY};
         }
      }
   }

   public static boolean over(double gx, double gy) {
      double[] p = toPhone(gx, gy);
      return p != null && p[0] > -14.0 && p[1] > -14.0 && p[0] < G.W + 14 && p[1] < G.H + 14;
   }

   private static float lerp(float a, float b, float t) {
      return a + (b - a) * t;
   }
}
