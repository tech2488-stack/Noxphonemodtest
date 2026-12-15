package dev.phonemod.phone.ui;

import dev.phonemod.phone.Ids;
import dev.phonemod.phone.media.Avatars;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//? if >=26.4 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
*///?} else if >=26.2 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
//?}
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription.Resource;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

public final class G {
   public static final int PW = 180;
   public static final int PH = 380;
   public static int W = 180;
   public static int H = 380;
   private static final Identifier CIRCLE = Ids.of("textures/ui/circle.png");
   private static final Identifier MASK = Ids.of("textures/ui/corner_mask.png");
   private static final int[] OVERSAMPLE = new int[]{2, 3, 4, 5, 6, 8};
   private static final Style[] TEXT = new Style[OVERSAMPLE.length];
   private static final Style[] BOLD = new Style[OVERSAMPLE.length];
   private int sharp = 3;
   private static final float EMOJI = 9.5F;
   private static final float EMOJI_ADV = 10.5F;
   //? if >=26.2 {
   /*public final GuiGraphicsExtractor g;
   *///?} else {
   public final GuiGraphics g;
   //?}
   public final Font font;
   public final float scale;
   public static final String[] CLOCK_FONTS;
   public static final String[] CLOCK_FONT_NAMES;
   private static final Style[] CLOCK;

   public static int screenW = PW, screenH = PH, insetX, insetY, shortSide = PW;

   public static void layout(boolean landscape, boolean tablet, boolean responsive) {
      shortSide = tablet ? 270 : PW;
      screenW = landscape ? PH : shortSide;
      screenH = landscape ? shortSide : PH;
      int width = responsive ? shortSide : PW;
      W = landscape ? PH : width;
      H = landscape ? width : PH;
      insetX = (screenW - W) / 2;
      insetY = (screenH - H) / 2;
   }

   //? if >=26.2 {
   /*public G(GuiGraphicsExtractor g, float scale) {
   *///?} else {
   public G(GuiGraphics g, float scale) {
   //?}
      this.g = g;
      this.font = Minecraft.getInstance().font;
      this.scale = scale;
   }

   public void fill(int x, int y, int w, int h, int argb) {
      if (w > 0 && h > 0) {
         this.g.fill(x, y, x + w, y + h, argb);
      }
   }

   public void round(int x, int y, int w, int h, int r, int argb) {
      if (w > 0 && h > 0) {
         r = Math.min(r, Math.min(w, h) / 2);
         if (r <= 0) {
            this.fill(x, y, w, h, argb);
         } else {
            this.corner(x, y, r, 0, 0, argb);
            this.corner(x + w - r, y, r, 128, 0, argb);
            this.corner(x, y + h - r, r, 0, 128, argb);
            this.corner(x + w - r, y + h - r, r, 128, 128, argb);
            this.g.fill(x + r, y, x + w - r, y + h, argb);
            this.g.fill(x, y + r, x + r, y + h - r, argb);
            this.g.fill(x + w - r, y + r, x + w, y + h - r, argb);
         }
      }
   }

   public void roundCorners(float x, float y, float w, float h, float r, int argb) {
      Matrix3x2fStack pose = this.g.pose();
      float[][] at = new float[][]{{x, y, 0.0F, 0.0F}, {x + w - r, y, 128.0F, 0.0F}, {x, y + h - r, 0.0F, 128.0F}, {x + w - r, y + h - r, 128.0F, 128.0F}};

      for (float[] c : at) {
         pose.pushMatrix();
         pose.translate(c[0], c[1]);
         pose.scale(r / 128.0F, r / 128.0F);
         //? if >=26.4 {
         /*this.g.blit(GuiPipeline.TEXTURED, MASK, 0, 0, c[2], c[3], 128, 128, 128, 128, 256, 256, argb);
         *///?} else {
         this.g.blit(RenderPipelines.GUI_TEXTURED, MASK, 0, 0, c[2], c[3], 128, 128, 128, 128, 256, 256, argb);
         //?}
         pose.popMatrix();
      }
   }

   private void corner(int x, int y, int r, int u, int v, int argb) {
      //? if >=26.4 {
      /*this.g.blit(GuiPipeline.TEXTURED, CIRCLE, x, y, u, v, r, r, 128, 128, 256, 256, argb);
      *///?} else {
      this.g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE, x, y, u, v, r, r, 128, 128, 256, 256, argb);
      //?}
   }

   public void circle(int cx, int cy, int r, int argb) {
      if (r > 0) {
         //? if >=26.4 {
         /*this.g.blit(GuiPipeline.TEXTURED, CIRCLE, cx - r, cy - r, 0.0F, 0.0F, r * 2, r * 2, 256, 256, 256, 256, argb);
         *///?} else {
         this.g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE, cx - r, cy - r, 0.0F, 0.0F, r * 2, r * 2, 256, 256, 256, 256, argb);
         //?}
      }
   }

   public void hline(int x, int y, int w, int argb) {
      this.fill(x, y, w, 1, argb);
   }

   private Component run(String s, boolean bold) {
      return Component.literal(s).withStyle(bold ? BOLD[this.sharp] : TEXT[this.sharp]);
   }

   private void pickSharpness(float size) {
      double px = this.scale * size * Minecraft.getInstance().getWindow().getGuiScale();
      int best = 0;

      for (int i = 1; i < OVERSAMPLE.length; i++) {
         if (Math.abs(OVERSAMPLE[i] - px) < Math.abs(OVERSAMPLE[best] - px)) {
            best = i;
         }
      }

      this.sharp = best;
   }

   public int textWidth(String s) {
      return (int)Math.ceil(this.width(s, 1.0F, false));
   }

   public float width(String s, float size) {
      return this.width(s, size, size >= 1.2F);
   }

   public float width(String s, float size, boolean bold) {
      float w = 0.0F;
      StringBuilder runText = new StringBuilder();
      int i = 0;

      while (i < s.length()) {
         int cp = s.codePointAt(i);
         i += Character.charCount(cp);
         if (!Emoji.isJoiner(cp)) {
            Emoji.Entry e = cp > 255 ? Emoji.get(cp) : null;
            if (e != null) {
               if (!runText.isEmpty()) {
                  w += this.font.width(this.run(runText.toString(), bold));
                  runText.setLength(0);
               }

               w += 10.5F;
            } else {
               runText.appendCodePoint(cp);
            }
         }
      }

      if (!runText.isEmpty()) {
         w += this.font.width(this.run(runText.toString(), bold));
      }

      return w * size;
   }

   public void text(String s, int x, int y, int argb) {
      this.text(s, x, y, argb, 1.0F);
   }

   public void text(String s, float x, float y, int argb, float size) {
      this.draw(s, x, y, argb, size, size >= 1.2F);
   }

   public void bold(String s, float x, float y, int argb, float size) {
      this.draw(s, x, y, argb, size, true);
   }

   private void draw(String s, float x, float y, int argb, float size, boolean bold) {
      this.pickSharpness(size);
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(x, y);
      pose.scale(size, size);
      float cx = 0.0F;
      StringBuilder runText = new StringBuilder();
      int i = 0;

      while (i < s.length()) {
         int cp = s.codePointAt(i);
         i += Character.charCount(cp);
         if (!Emoji.isJoiner(cp)) {
            Emoji.Entry e = cp > 255 ? Emoji.get(cp) : null;
            if (e != null) {
               if (!runText.isEmpty()) {
                  cx += this.drawRun(runText, cx, argb, bold);
               }

               Emoji.draw(this, e, cx + 0.5F, -1.2F, 9.5F);
               cx += 10.5F;
            } else {
               runText.appendCodePoint(cp);
            }
         }
      }

      if (!runText.isEmpty()) {
         this.drawRun(runText, cx, argb, bold);
      }

      pose.popMatrix();
   }

   private float drawRun(StringBuilder sb, float cx, int argb, boolean bold) {
      Component c = this.run(sb.toString(), bold);
      sb.setLength(0);
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(cx, 0.0F);
      //? if >=26.2 {
      /*this.g.text(this.font, c, 0, 0, argb, false);
      *///?} else {
      this.g.drawString(this.font, c, 0, 0, argb, false);
      //?}
      pose.popMatrix();
      return this.font.width(c);
   }

   private static Component clockRun(String s, int font) {
      return Component.literal(s).withStyle(CLOCK[Math.max(0, Math.min(CLOCK.length - 1, font))]);
   }

   public float clockWidth(String s, int font, float size) {
      return this.font(clockRun(s, font)) * size;
   }

   private float font(Component c) {
      return this.font.width(c);
   }

   public void clockText(String s, float cx, float y, int argb, float size, int font) {
      Component c = clockRun(s, font);
      float w = this.font.width(c) * size;
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(cx - w / 2.0F, y);
      pose.scale(size, size);
      //? if >=26.2 {
      /*this.g.text(this.font, c, 0, 0, argb, false);
      *///?} else {
      this.g.drawString(this.font, c, 0, 0, argb, false);
      //?}
      pose.popMatrix();
   }

   public void center(String s, float cx, float y, int argb, float size) {
      this.text(s, cx - this.width(s, size) / 2.0F, y, argb, size);
   }

   public void right(String s, float rx, float y, int argb, float size) {
      this.text(s, rx - this.width(s, size), y, argb, size);
   }

   public String ellipsize(String s, int maxWidth, float size) {
      if (this.width(s, size) <= maxWidth) {
         return s;
      } else {
         String dots = "...";
         StringBuilder b = new StringBuilder();
         int i = 0;

         while (i < s.length()) {
            int cp = s.codePointAt(i);
            String next = b.toString() + new String(Character.toChars(cp));
            if (this.width(next + dots, size) > maxWidth) {
               break;
            }

            b.appendCodePoint(cp);
            i += Character.charCount(cp);
         }

         return b + dots;
      }
   }

   public List<String> wrap(String s, int maxWidth, float size) {
      List<String> lines = new ArrayList<>();

      for (String para : s.split("\n", -1)) {
         StringBuilder line = new StringBuilder();

         for (String word : para.split(" ", -1)) {
            String cand = line.isEmpty() ? word : line + " " + word;
            if (this.width(cand, size) <= maxWidth) {
               line.setLength(0);
               line.append(cand);
            } else {
               if (!line.isEmpty()) {
                  lines.add(line.toString());
                  line.setLength(0);
               }

               String w = word;

               while (this.width(w, size) > maxWidth && w.codePointCount(0, w.length()) > 1) {
                  int n = w.length();

                  while (n > 1 && this.width(w.substring(0, n), size) > maxWidth) {
                     n = w.offsetByCodePoints(n, -1);
                  }

                  lines.add(w.substring(0, n));
                  w = w.substring(n);
               }

               line.append(w);
            }
         }

         lines.add(line.toString());
      }

      return lines;
   }

   public void image(Identifier tex, float x, float y, float w, float h, int texW, int texH) {
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(x, y);
      pose.scale(w / texW, h / texH);
      //? if >=26.4 {
      /*this.g.blit(GuiPipeline.TEXTURED, tex, 0, 0, 0.0F, 0.0F, texW, texH, texW, texH);
      *///?} else {
      this.g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0.0F, 0.0F, texW, texH, texW, texH);
      //?}
      pose.popMatrix();
   }

   public void image(Identifier tex, float x, float y, float w, float h, int texW, int texH, int argb) {
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(x, y);
      pose.scale(w / texW, h / texH);
      //? if >=26.4 {
      /*this.g.blit(GuiPipeline.TEXTURED, tex, 0, 0, 0.0F, 0.0F, texW, texH, texW, texH, texW, texH, argb);
      *///?} else {
      this.g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0.0F, 0.0F, texW, texH, texW, texH, texW, texH, argb);
      //?}
      pose.popMatrix();
   }

   public void region(Identifier tex, float x, float y, float w, float h, int u, int v, int rw, int rh, int texW, int texH) {
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(x, y);
      pose.scale(w / rw, h / rh);
      //? if >=26.4 {
      /*this.g.blit(GuiPipeline.TEXTURED, tex, 0, 0, u, v, rw, rh, texW, texH);
      *///?} else {
      this.g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, u, v, rw, rh, texW, texH);
      //?}
      pose.popMatrix();
   }

   public void imageUV(Identifier tex, float x, float y, float w, float h, float u0, float u1, float v0, float v1) {
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(x, y);
      pose.scale(w / 1000.0F, h / 1000.0F);
      this.g.blit(tex, 0, 0, 1000, 1000, u0, u1, v0, v1);
      pose.popMatrix();
   }

   public void coverUV(Identifier tex, float x, float y, float w, float h, float texW, float texH, boolean flipV) {
      float s = Math.max(w / texW, h / texH);
      float du = (1.0F - w / s / texW) / 2.0F;
      float dv = (1.0F - h / s / texH) / 2.0F;
      float v1 = 1.0F - dv;
      this.imageUV(tex, x, y, w, h, du, 1.0F - du, flipV ? v1 : dv, flipV ? dv : v1);
   }

   public void cover(Identifier tex, int x, int y, int w, int h, int texW, int texH) {
      float sx = (float)w / texW;
      float sy = (float)h / texH;
      float s = Math.max(sx, sy);
      int rw = Math.round(w / s);
      int rh = Math.round(h / s);
      int u = (texW - rw) / 2;
      int v = (texH - rh) / 2;
      this.region(tex, x, y, w, h, u, v, rw, rh, texW, texH);
   }

   public void roundCover(Identifier tex, int x, int y, int w, int h, int texW, int texH, int r, int argb) {
      if (w > 0 && h > 0) {
         r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
         float s = Math.max((float)w / texW, (float)h / texH);
         int rw = Math.max(1, Math.round(w / s));
         int rh = Math.max(1, Math.round(h / s));
         float u = (texW - rw) / 2.0F;
         float v = (texH - rh) / 2.0F;
         this.clip(x, y + r, w, h - 2 * r);
         //? if >=26.4 {
         /*this.g.blit(GuiPipeline.TEXTURED, tex, x, y, u, v, w, h, rw, rh, texW, texH, argb);
         *///?} else {
         this.g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, rw, rh, texW, texH, argb);
         //?}
         this.unclip();

         for (int j = 0; j < r; j++) {
            float dy = r - j - 0.5F;
            int ix = Math.round(r - (float)Math.sqrt(Math.max(0.0F, r * r - dy * dy)));

            for (int row : new int[]{y + j, y + h - 1 - j}) {
               this.clip(x + ix, row, w - 2 * ix, 1);
               //? if >=26.4 {
               /*this.g.blit(GuiPipeline.TEXTURED, tex, x, y, u, v, w, h, rw, rh, texW, texH, argb);
               *///?} else {
               this.g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, rw, rh, texW, texH, argb);
               //?}
               this.unclip();
            }
         }
      }
   }

   public void face(UUID uuid, String name, int x, int y, int size) {
      Identifier pic = Avatars.round(uuid);
      if (pic == null) {
         int hue = name == null ? 0 : Math.abs(name.hashCode());
         int c = 0xFF000000 | Color.HSBtoRGB(hue % 360 / 360.0F, 0.45F, 0.75F);
         this.circle(x + size / 2, y + size / 2, size / 2, c);
         String ini = name != null && !name.isEmpty() ? name.substring(0, 1).toUpperCase() : "?";
         float ts = size / 13.0F;
         this.center(ini, x + size / 2.0F, y + size / 2.0F - 4.0F * ts, -1, ts);
      } else {
         this.image(pic, x, y, size, size, 128, 128);
      }
   }

   public void faceSquare(UUID uuid, String name, int x, int y, int size) {
      Identifier pic = Avatars.square(uuid);
      if (pic == null) {
         int hue = name == null ? 0 : Math.abs(name.hashCode());
         this.round(x, y, size, size, Math.max(2, size / 7), 0xFF000000 | Color.HSBtoRGB(hue % 360 / 360.0F, 0.45F, 0.75F));
         String ini = name != null && !name.isEmpty() ? name.substring(0, 1).toUpperCase() : "?";
         float ts = size / 13.0F;
         this.center(ini, x + size / 2.0F, y + size / 2.0F - 4.0F * ts, -1, ts);
      } else {
         this.image(pic, x, y, size, size, 128, 128);
      }
   }

   public void clip(int x, int y, int w, int h) {
      this.g.enableScissor(x, y, x + w, y + h);
   }

   public void unclip() {
      this.g.disableScissor();
   }

   public static boolean in(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && my >= y && mx < x + w && my < y + h;
   }

   static {
      for (int i = 0; i < OVERSAMPLE.length; i++) {
         TEXT[i] = Style.EMPTY;
         BOLD[i] = Style.EMPTY.withBold(true);
      }

      CLOCK_FONTS = new String[]{"classic", "thin", "light", "heavy", "condensed", "serif", "pixel"};
      CLOCK_FONT_NAMES = new String[]{"Classic", "Thin", "Light", "Heavy", "Tall", "Serif", "Pixel"};
      CLOCK = new Style[CLOCK_FONTS.length];

      for (int i = 0; i < CLOCK_FONTS.length; i++) {
         CLOCK[i] = CLOCK_FONTS[i].equals("pixel")
            ? Style.EMPTY
            : (CLOCK_FONTS[i].equals("classic") ? Style.EMPTY.withBold(true) : Style.EMPTY.withFont(new Resource(Ids.of("clock_" + CLOCK_FONTS[i]))));
      }
   }
}
