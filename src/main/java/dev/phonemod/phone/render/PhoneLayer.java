package dev.phonemod.phone.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import dev.phonemod.phone.Ids;
import dev.phonemod.phone.net.Nearby;
import dev.phonemod.phone.net.PhoneSeen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;

public final class PhoneLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   private static final Identifier TEX = Ids.of("textures/entity/phone.png");
   public static float UPRIGHT = -90.0F;
   public static boolean FLIP_HELD = false;
   public static boolean FLIP_USE = true;
   public static boolean MIRROR_HELD = false;
   public static boolean MIRROR_USE = true;

   public PhoneLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   public void submit(PoseStack ps, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
      PhoneSeen.Holding h = PhoneSeen.forEntity(state.id);
      if (h != null && !state.isInvisible) {
         boolean left = state.mainArm == HumanoidArm.RIGHT;
         ModelPart arm = left ? this.getParentModel().leftArm : this.getParentModel().rightArm;
         ps.pushPose();
         arm.translateAndRotate(ps);
         float p = 0.05F;
         float cx = left ? 1.0F : -1.0F;
         boolean lit = h.state() == 2;
         float hw = 3.1F;
         float hh = 6.2F;
         float th = 0.75F;
         ps.translate(cx * p, 13.125F * p, -2.75F * p);
         //? if >=26.3 {
         /*ps.rotate(Axis.XP.rotationDegrees(UPRIGHT));
         *///?} else {
         ps.mulPose(Axis.XP.rotationDegrees(UPRIGHT));
         //?}
         float x0 = -hw * p;
         float x1 = hw * p;
         float y0 = -hh * p;
         float y1 = hh * p;
         float z0 = -th * p;
         float z1 = 0.0F;
         int caseColor = h.caseColor() | 0xFF000000;
         collector.submitCustomGeometry(ps, RenderTypes.entityCutout(TEX), (pose, vc) -> {
            box(pose, vc, x0, y0, z0, x1, y1, z1, caseColor, lit, light);
            PhoneBack.draw(pose, vc, x1 - x0, y1 - y0, z1, 1, z1 - z0, caseColor, 0.6F * p, light);
         });
         Identifier scr = null;
         boolean flip = false;
         Minecraft mc = Minecraft.getInstance();
         if (mc.player == null || !mc.player.getUUID().equals(h.uuid())) {
            scr = Nearby.screen(h.uuid());
         } else if (PhoneScreenTexture.get().ready()) {
            scr = PhoneScreenTexture.ID;
            flip = PhoneScreenTexture.flipV;
         }

         if (scr != null) {
            float in = 0.32F * p;
            float z = z0 - 0.02F * p;
            float sx0 = x0 + in;
            float sx1 = x1 - in;
            float sy0 = y0 + in;
            float sy1 = y1 - in;
            boolean fl = flip ^ FLIP_USE;
            boolean mirror = MIRROR_USE;
            boolean own = scr == PhoneScreenTexture.ID;
            float vm = own ? PhoneScreenTexture.vMax : 1.0F;
            float um = own ? PhoneScreenTexture.uMax : 1.0F;
            float top = own ? PhoneScreenTexture.vTop : 1.0F;
            float bot = own ? PhoneScreenTexture.vBottom : 0.0F;
            float tv0 = fl ? top : bot;
            float tv1 = fl ? bot : top;
            float tu0 = mirror ? um : 0.0F;
            float tu1 = mirror ? 0.0F : um;
            collector.submitCustomGeometry(ps, RenderTypes.entitySolid(scr), (pose, vc) -> {
               v(pose, vc, sx0, sy1, z, -1, tu0, tv1, 15728880, 0.0F, 0.0F, -1.0F);
               v(pose, vc, sx1, sy1, z, -1, tu1, tv1, 15728880, 0.0F, 0.0F, -1.0F);
               v(pose, vc, sx1, sy0, z, -1, tu1, tv0, 15728880, 0.0F, 0.0F, -1.0F);
               v(pose, vc, sx0, sy0, z, -1, tu0, tv0, 15728880, 0.0F, 0.0F, -1.0F);
            });
         }

         ps.popPose();
      }
   }

   private static void box(Pose pose, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, int caseColor, boolean lit, int light) {
      int white = -1;
      float su0 = lit ? 0.75F : 0.5F;
      float su1 = lit ? 1.0F : 0.75F;
      quad(pose, vc, x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0, 0.0F, 0.0F, -1.0F, white, su0, su1, lit ? 15728880 : light);
      quad(pose, vc, x1, y1, z1, x0, y1, z1, x0, y0, z1, x1, y0, z1, 0.0F, 0.0F, 1.0F, caseColor, 0.0F, 0.5F, light);
      quad(pose, vc, x0, y1, z1, x0, y1, z0, x0, y0, z0, x0, y0, z1, -1.0F, 0.0F, 0.0F, caseColor, 0.0F, 0.5F, light);
      quad(pose, vc, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0, 1.0F, 0.0F, 0.0F, caseColor, 0.0F, 0.5F, light);
      quad(pose, vc, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0.0F, 1.0F, 0.0F, caseColor, 0.0F, 0.5F, light);
      quad(pose, vc, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0.0F, -1.0F, 0.0F, caseColor, 0.0F, 0.5F, light);
   }

   private static void quad(
      Pose pose,
      VertexConsumer vc,
      float ax,
      float ay,
      float az,
      float bx,
      float by,
      float bz,
      float cx,
      float cy,
      float cz,
      float dx,
      float dy,
      float dz,
      float nx,
      float ny,
      float nz,
      int color,
      float u0,
      float u1,
      int light
   ) {
      v(pose, vc, ax, ay, az, color, u0, 0.0F, light, nx, ny, nz);
      v(pose, vc, bx, by, bz, color, u1, 0.0F, light, nx, ny, nz);
      v(pose, vc, cx, cy, cz, color, u1, 1.0F, light, nx, ny, nz);
      v(pose, vc, dx, dy, dz, color, u0, 1.0F, light, nx, ny, nz);
   }

   private static void v(Pose pose, VertexConsumer vc, float x, float y, float z, int color, float u, float v, int light, float nx, float ny, float nz) {
      vc.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
   }
}
