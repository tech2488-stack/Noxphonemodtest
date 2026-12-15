package dev.phonemod.phone.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import dev.phonemod.phone.Ids;
import dev.phonemod.phone.ui.G;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public final class PhoneMesh {
   private static final Identifier WHITE = Ids.of("textures/entity/phone.png");
   private static final float WU = 0.12F;
   private static final float WV = 0.5F;

   private PhoneMesh() {
   }

   static float[][] outline(float w, float h, float r, int seg) {
      float[][] pts = new float[seg * 4 + 4][];
      int n = 0;
      float hx = w / 2.0F - r;
      float hy = h / 2.0F - r;
      float[][] centres = new float[][]{{hx, -hy}, {hx, hy}, {-hx, hy}, {-hx, -hy}};

      for (int c = 0; c < 4; c++) {
         for (int i = 0; i <= seg; i++) {
            double a = Math.toRadians(-90 + c * 90 + i * 90.0 / seg);
            pts[n++] = new float[]{centres[c][0] + (float)Math.cos(a) * r, centres[c][1] + (float)Math.sin(a) * r};
         }
      }

      return pts;
   }

   public static void draw(
      PoseStack ps,
      SubmitNodeCollector collector,
      int light,
      float w,
      float depth,
      int caseColor,
      Identifier screen,
      float u0,
      float v0,
      float u1,
      float v1,
      boolean bright
   ) {
      draw(ps, collector, light, w, depth, caseColor, screen, u0, v0, u1, v1, bright, false);
   }

   public static void draw(
      PoseStack ps,
      SubmitNodeCollector collector,
      int light,
      float w,
      float depth,
      int caseColor,
      Identifier screen,
      float u0,
      float v0,
      float u1,
      float v1,
      boolean bright,
      boolean sideways
   ) {
      float s = w / (G.shortSide + 18F);
      float h = 398.0F * s;
      float zf = depth / 2.0F;
      float zb = -depth / 2.0F;
      int caseC = caseColor | 0xFF000000;
      int side = shade(caseC, 0.78F);
      int back = shade(caseC, 0.9F);
      int button = shade(caseC, 0.62F);
      float[][] outer = outline(w, h, 4.0F * s, 4);
      float bw = w - 10.0F * s;
      float bh = h - 10.0F * s;
      float[][] bezel = outline(bw, bh, Math.max(0.5F, -1.0F) * s, 4);
      //? if >=26.2 {
      /*collector.submitCustomGeometry(ps, RenderTypes.entityCutout(WHITE), (pose, vc) -> {
      *///?} else {
      collector.submitCustomGeometry(ps, RenderTypes.entityCutoutNoCull(WHITE), (pose, vc) -> {
      //?}
         fan(pose, vc, outer, zf, caseC, light, 0.0F, 0.0F, 1.0F, false);
         fan(pose, vc, bezel, zf + 8.0E-4F, -16053492, light, 0.0F, 0.0F, 1.0F, false);
         fan(pose, vc, outer, zb, back, light, 0.0F, 0.0F, -1.0F, true);
         PhoneBack.draw(pose, vc, w, h, zb, -1, depth, caseC, 4.0F * s, light);

         for (int i = 0; i < outer.length; i++) {
            float[] a = outer[i];
            float[] b = outer[(i + 1) % outer.length];
            float nx = b[1] - a[1];
            float ny = -(b[0] - a[0]);
            float len = (float)Math.sqrt(nx * nx + ny * ny);
            if (!(len < 1.0E-6F)) {
               nx /= len;
               ny /= len;
               v(pose, vc, a[0], a[1], zf, side, light, nx, ny, 0.0F);
               v(pose, vc, a[0], a[1], zb, side, light, nx, ny, 0.0F);
               v(pose, vc, b[0], b[1], zb, side, light, nx, ny, 0.0F);
               v(pose, vc, b[0], b[1], zf, side, light, nx, ny, 0.0F);
            }
         }

         float bx = w / 2.0F;
         float bz0 = -depth * 0.25F;
         float bz1 = depth * 0.25F;
         float bt = 0.004F;
         box(pose, vc, -bx - bt, h * 0.22F, bz0, -bx, h * 0.3F, bz1, button, light);
         box(pose, vc, -bx - bt, h * 0.1F, bz0, -bx, h * 0.19F, bz1, button, light);
         box(pose, vc, bx, h * 0.12F, bz0, bx + bt, h * 0.26F, bz1, button, light);
      });
      float sx = G.shortSide * s / 2.0F;
      float sy = 380.0F * s / 2.0F;
      float z = zf + 0.0016F;
      int sl = bright ? 15728880 : light;
      float[][] round = outline(2.0F * sx, 2.0F * sy, 1.0F * s, 4);
      RenderType screenType = Shaders.active() ? RenderTypes.entitySolid(screen) : RenderTypes.text(screen);
      collector.submitCustomGeometry(ps, screenType, (pose, vc) -> {
         float cu = (u0 + u1) / 2.0F;
         float cv = (v0 + v1) / 2.0F;

         for (int i = 0; i < round.length; i++) {
            float[] a = round[i];
            float[] b = round[(i + 1) % round.length];
            sv(pose, vc, 0.0F, 0.0F, z, cu, cv, sl);
            float[] ta = tex(a, sx, sy, u0, v0, u1, v1, sideways);
            float[] tb = tex(b, sx, sy, u0, v0, u1, v1, sideways);
            sv(pose, vc, a[0], a[1], z, ta[0], ta[1], sl);
            sv(pose, vc, b[0], b[1], z, tb[0], tb[1], sl);
            sv(pose, vc, b[0], b[1], z, tb[0], tb[1], sl);
         }
      });
   }

   private static float[] tex(float[] p, float sx, float sy, float u0, float v0, float u1, float v1, boolean sideways) {
      float sN = (p[0] + sx) / (2.0F * sx);
      float tN = (sy - p[1]) / (2.0F * sy);
      float iu = sideways ? tN : sN;
      float iv = sideways ? 1.0F - sN : tN;
      return new float[]{u0 + iu * (u1 - u0), v0 + iv * (v1 - v0)};
   }

   private static float uAt(float x, float sx, float u0, float u1) {
      return u0 + (x + sx) / (2.0F * sx) * (u1 - u0);
   }

   private static float vAt(float y, float sy, float v0, float v1) {
      return v0 + (sy - y) / (2.0F * sy) * (v1 - v0);
   }

   private static void sv(Pose pose, VertexConsumer vc, float x, float y, float z, float u, float v, int light) {
      vc.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 0.0F, 1.0F);
   }

   public static float[][] screenCorners(float w, float depth) {
      float s = w / (G.shortSide + 18F);
      float sx = G.shortSide * s / 2.0F;
      float sy = 380.0F * s / 2.0F;
      float z = depth / 2.0F;
      return new float[][]{{-sx, sy, z}, {sx, sy, z}, {sx, -sy, z}, {-sx, -sy, z}};
   }

   public static float height(float w) {
      return w * 398.0F / (G.shortSide + 18F);
   }

   private static void fan(Pose pose, VertexConsumer vc, float[][] pts, float z, int color, int light, float nx, float ny, float nz, boolean reverse) {
      for (int i = 0; i < pts.length; i++) {
         float[] a = pts[i];
         float[] b = pts[(i + 1) % pts.length];
         if (reverse) {
            float[] t = a;
            a = b;
            b = t;
         }

         v(pose, vc, 0.0F, 0.0F, z, color, light, nx, ny, nz);
         v(pose, vc, a[0], a[1], z, color, light, nx, ny, nz);
         v(pose, vc, b[0], b[1], z, color, light, nx, ny, nz);
         v(pose, vc, b[0], b[1], z, color, light, nx, ny, nz);
      }
   }

   private static void box(Pose pose, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, int c, int light) {
      quad(pose, vc, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, c, light, 0.0F, 0.0F, 1.0F);
      quad(pose, vc, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, c, light, 0.0F, 0.0F, -1.0F);
      quad(pose, vc, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, c, light, -1.0F, 0.0F, 0.0F);
      quad(pose, vc, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, c, light, 1.0F, 0.0F, 0.0F);
      quad(pose, vc, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, c, light, 0.0F, 1.0F, 0.0F);
      quad(pose, vc, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, c, light, 0.0F, -1.0F, 0.0F);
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
      int c,
      int light,
      float nx,
      float ny,
      float nz
   ) {
      v(pose, vc, ax, ay, az, c, light, nx, ny, nz);
      v(pose, vc, bx, by, bz, c, light, nx, ny, nz);
      v(pose, vc, cx, cy, cz, c, light, nx, ny, nz);
      v(pose, vc, dx, dy, dz, c, light, nx, ny, nz);
   }

   private static void v(Pose pose, VertexConsumer vc, float x, float y, float z, int color, int light, float nx, float ny, float nz) {
      vc.addVertex(pose, x, y, z).setColor(color).setUv(0.12F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
   }

   static int shade(int c, float f) {
      int r = Math.min(255, (int)((c >> 16 & 0xFF) * f));
      int g = Math.min(255, (int)((c >> 8 & 0xFF) * f));
      int b = Math.min(255, (int)((c & 0xFF) * f));
      return 0xFF000000 | r << 16 | g << 8 | b;
   }
}
