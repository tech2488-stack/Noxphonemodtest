package dev.phonemod.phone.ui;

import dev.phonemod.phone.Sounds;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

public final class TextField {
   public String text = "";
   public String placeholder;
   public boolean focused;
   public int maxLength = 500;
   public Consumer<String> onSubmit = s -> {};
   private int x;
   private int y;
   private int w;
   private int h;
   public int rightPad;

   public TextField(String placeholder) {
      this.placeholder = placeholder;
   }

   public void render(G g, int x, int y, int w, int h, float size) {
      this.x = x;
      this.y = y;
      this.w = w;
      this.h = h;
      g.round(x, y, w, h, h / 2, Theme.field());
      if (this.focused) {
         g.round(x, y, w, h, h / 2, 571114751);
      }

      int tx = x + 8;
      int ty = (int)(y + (h - 8.0F * size) / 2.0F);
      int inner = w - 16 - this.rightPad;
      if (this.text.isEmpty() && !this.focused) {
         g.text(g.ellipsize(this.placeholder, inner, size), tx, ty, Theme.sub(), size);
      } else {
         String shown = this.text;

         while (shown.length() > 0 && g.width(shown, size, false) > inner - 4) {
            shown = shown.substring(shown.offsetByCodePoints(0, 1));
         }

         g.text(shown, tx, ty, Theme.text(), size);
         if (this.focused && System.currentTimeMillis() / 500L % 2L == 0L) {
            int cx = (int)(tx + g.width(shown, size, false) + 1.0F);
            g.fill(cx, ty - 1, 1, (int)(9.0F * size) + 1, -16087809);
         }
      }
   }

   public boolean click(double mx, double my) {
      this.focused = G.in(mx, my, this.x, this.y, this.w, this.h);
      return this.focused;
   }

   public boolean key(int key, int mods) {
      if (!this.focused) {
         return false;
      } else {
         //? if >=26.2 {
         /*boolean ctrl = (mods & com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL) != 0 || (mods & com.mojang.blaze3d.platform.InputConstants.MOD_SUPER) != 0;
         *///?} else {
         boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
         //?}
         switch (key) {
            //? if >=26.2 {
            /*case com.mojang.blaze3d.platform.InputConstants.KEY_A:
            *///?} else {
            case 65:
            //?}
               if (ctrl) {
                  this.text = "";
                  return true;
               }

               return true;
            //? if >=26.2 {
            /*case com.mojang.blaze3d.platform.InputConstants.KEY_V:
            *///?} else {
            case 86:
            //?}
               if (ctrl) {
                  String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                  if (clip != null) {
                     this.insert(clip.replace("\n", " "));
                  }

                  return true;
               }

               return true;
            //? if >=26.2 {
            /*case com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE:
            *///?} else {
            case 256:
            //?}
               this.focused = false;
               return true;
            //? if >=26.2 {
            /*case com.mojang.blaze3d.platform.InputConstants.KEY_RETURN:
            case com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER:
            *///?} else {
            case 257:
            case 335:
            //?}
               if (!this.text.isBlank()) {
                  this.onSubmit.accept(this.text.trim());
               }

               return true;
            //? if >=26.2 {
            /*case com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE:
            *///?} else {
            case 259:
            //?}
               if (!this.text.isEmpty()) {
                  Sounds.key(true);
               }

               if (ctrl) {
                  String t = this.text.stripTrailing();
                  int i = t.lastIndexOf(32);
                  this.text = i < 0 ? "" : t.substring(0, i + 1);
               } else if (!this.text.isEmpty()) {
                  int cut = this.text.offsetByCodePoints(this.text.length(), -1);

                  while (cut > 0 && Emoji.isJoiner(this.text.codePointBefore(cut))) {
                     cut = this.text.offsetByCodePoints(cut, -1);
                  }

                  this.text = this.text.substring(0, cut);
               }

               return true;
            default:
               return true;
         }
      }
   }

   public boolean chr(char c) {
      if (!this.focused) {
         return false;
      } else if (c >= ' ' && c != 127) {
         Sounds.key(false);
         this.insert(String.valueOf(c));
         return true;
      } else {
         return true;
      }
   }

   public void insert(String s) {
      this.text = this.text + s;
      if (this.text.length() > this.maxLength) {
         this.text = this.text.substring(0, this.text.offsetByCodePoints(0, Math.min(this.text.codePointCount(0, this.text.length()), this.maxLength)));
      }
   }
}
