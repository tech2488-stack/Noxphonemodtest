package dev.phonemod.phone.ui;

import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.PhoneMod;
import dev.phonemod.phone.api.App;
import dev.phonemod.phone.apps.CallApp;
import dev.phonemod.phone.call.CallManager;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.render.PhoneHand;
//? if >=26.2 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
//?}
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//? if >=26.4 {
/*import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiPipeline;
*///?} else {
import net.minecraft.client.renderer.RenderPipelines;
//?}
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;

public final class PhoneScreen extends Screen {
   private double pressX;
   private double pressY;
   private boolean pressOnBar;
   private boolean dragged;
   public static boolean mouseDown;

   public PhoneScreen() {
      super(Component.literal("Phone"));
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   //? if >=26.4 {
   /*public void extractBackground(GuiGraphicsExtractor g) {
   *///?} else if >=26.2 {
   /*public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
   *///?} else {
   public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
   //?}
   }

   @Override
   //? if >=26.4 {
   /*public void extractRenderState(GuiGraphicsExtractor g) {
      // 26.4: the mouse and frame time aren't passed in any more
      var win = this.minecraft.getWindow();
      int mouseX = (int)this.minecraft.mouseHandler.getScaledXPos(win);
      int mouseY = (int)this.minecraft.mouseHandler.getScaledYPos(win);
      DeltaTracker dt = dev.phonemod.phone.render.PhoneScreenTexture.delta;
      float partialTick = dt == null ? 1.0F : dt.getGameTimeDeltaPartialTick(false);
   *///?} else if >=26.2 {
   /*public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
   *///?} else {
   public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
   //?}
      if (this.minecraft.level == null) {
         Settings s = Settings.get();
         float k = Math.min((this.width - 12F) / G.screenW, (this.height - 12F) / G.screenH) * s.focusSize / 100F;
         float x0 = 6 + (this.width - 12 - G.screenW * k) * (100 + s.focusX) / 200F;
         float y0 = 6 + (this.height - 12 - G.screenH * k) * (100 + s.focusY) / 200F;
         PhoneHand.corners = new float[][]{{x0, y0}, {x0 + G.screenW * k, y0}, {x0 + G.screenW * k, y0 + G.screenH * k}, {x0, y0 + G.screenH * k}};
         double[] p = PhoneHand.toPhone(mouseX, mouseY);
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(x0, y0);
         PhoneRenderer.renderScreen(g, k, p == null ? -1 : (int)p[0], p == null ? -1 : (int)p[1], partialTick);
         pose.popMatrix();
      } else {
         double[] p = PhoneHand.toPhone(mouseX, mouseY);
         int nx = p == null ? -1 : (int)Math.floor(p[0]);
         int ny = p == null ? -1 : (int)Math.floor(p[1]);
         if (nx != PhoneHand.mouseX || ny != PhoneHand.mouseY) Phone.get().dirty();
         PhoneHand.mouseX = nx;
         PhoneHand.mouseY = ny;
         if (Settings.get().secondCursor) {
            double ms = this.minecraft.getWindow().getGuiScale();
            float size = (float)(22.0 / ms);
            g.blit(
               //? if >=26.4 {
               /*GuiPipeline.TEXTURED,
               *///?} else {
               RenderPipelines.GUI_TEXTURED,
               //?}
               Ids.of("textures/ui/cursor.png"),
               mouseX,
               mouseY,
               0.0F,
               0.0F,
               Math.max(4, Math.round(size)),
               Math.max(4, Math.round(size)),
               64,
               64,
               64,
               64
            );
         }
      }
   }

   private static double[] phone(double x, double y) {
      double[] p = PhoneHand.toPhone(x, y);
      return p == null ? new double[]{-1000.0, -1000.0} : p;
   }

   private static double unitsPerPixel() {
      float[][] c = PhoneHand.corners;
      if (c == null) {
         return 1.0;
      } else {
         double len = Math.hypot(c[1][0] - c[0][0], c[1][1] - c[0][1]);
         return len < 1.0 ? 1.0 : G.screenW / len;
      }
   }

   @Override
   public void removed() {
      PhoneHand.mouseY = -1;
      PhoneHand.mouseX = -1;
      Phone.get().unfocused();
   }

   @Override
   public void onClose() {
      Phone.get().unfocused();
      super.onClose();
   }

   //? if >=26.2 {
   /*/^*
    * The game's mouse buttons (SDL since 26.x: 1 left, 2 middle, 3 right, 4/5 side) as the phone's apps
    * count them (0 left, 1 right, 2 middle, 3/4 side).
    ^/
   public static int appButton(int button) {
      return switch (button) {
         case 1 -> 0;
         case 3 -> 1;
         case 2 -> 2;
         default -> button - 1;
      };
   }

   /^* the reverse of {@link #appButton}: a phone app's button number as the game's own ^/
   public static int gameButton(int button) {
      return switch (button) {
         case 0 -> 1;
         case 1 -> 3;
         case 2 -> 2;
         default -> button + 1;
      };
   }

   *///?}
   private App app() {
      return Phone.get().current();
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      Phone.get().dirty();
      mouseDown = true;
      double[] pp = phone(e.x(), e.y());
      double px = pp[0];
      double py = pp[1];
      this.pressX = px;
      this.pressY = py;
      this.dragged = false;
      if (!PhoneHand.over(e.x(), e.y())) {
         this.onClose();
         return true;
      //? if >=26.2 {
      /*} else if (appButton(e.button()) == 1) {
      *///?} else {
      } else if (e.button() == 1) {
      //?}
         Phone.get().back();
         return true;
      //? if >=26.2 {
      /*} else if (appButton(e.button()) == 3) {
      *///?} else {
      } else if (e.button() == 3) {
      //?}
         Phone.get().back();
         return true;
      } else {
         CallManager cm = CallManager.get();
         if (cm.busy()
            && Phone.get().current() != CallApp.INSTANCE
            && !Phone.get().locked()
            && py >= 2.0
            && py <= 22.0
            && px > G.W / 2.0F - 46.0F
            && px < G.W / 2.0F + 46.0F) {
            Phone.get().open(CallApp.INSTANCE);
            return true;
         } else {
            Phone.Banner b = PhoneRenderer.bannerAt(px, py);
            if (b != null) {
               Phone.get().dismissBanner(b);
               if (b.onClick != null) {
                  b.onClick.run();
               }

               return true;
            } else if (!Switcher.isOpen() && ControlCenter.mouseClicked(px, py)) {
               return true;
            } else {
               this.pressOnBar = py >= G.H - 14 && px > G.W / 2.0F - 50.0F && px < G.W / 2.0F + 50.0F;
               if (this.pressOnBar) {
                  return true;
               } else if (Switcher.isOpen()) {
                  Switcher.mouseClicked(px, py);
                  return true;
               } else {
                  //? if >=26.2 {
                  /*this.app().mouseClicked(px, py, appButton(e.button()));
                  *///?} else {
                  this.app().mouseClicked(px, py, e.button());
                  //?}
                  return true;
               }
            }
         }
      }
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      Phone.get().dirty();
      double[] pp = phone(e.x(), e.y());
      double px = pp[0];
      double py = pp[1];
      if (Math.abs(px - this.pressX) + Math.abs(py - this.pressY) > 4.0) {
         this.dragged = true;
      }

      if (ControlCenter.mouseDragged(px, py)) {
         return true;
      } else if (this.pressOnBar) {
         return true;
      } else if (Switcher.isOpen()) {
         Switcher.mouseDragged(px, py);
         return true;
      } else {
         double u = unitsPerPixel();
         this.app().mouseDragged(px, py, dx * u, dy * u);
         return true;
      }
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      Phone.get().dirty();
      mouseDown = false;
      double[] pp = phone(e.x(), e.y());
      double px = pp[0];
      double py = pp[1];
      if (ControlCenter.mouseReleased(px, py)) {
         return true;
      } else if (!this.pressOnBar) {
         if (Switcher.isOpen()) {
            Switcher.mouseReleased(px, py);
            return true;
         } else {
            //? if >=26.2 {
            /*this.app().mouseReleased(px, py, appButton(e.button()));
            *///?} else {
            this.app().mouseReleased(px, py, e.button());
            //?}
            return true;
         }
      } else {
         this.pressOnBar = false;
         if (Switcher.isOpen()) {
            Switcher.close(null);
         } else if (this.dragged && py < this.pressY - 20.0 && !Phone.get().locked()) {
            if (!Switcher.show()) {
               this.homeGesture();
            }
         } else if (!this.dragged || py < this.pressY - 20.0) {
            this.homeGesture();
         }

         return true;
      }
   }

   private void homeGesture() {
      Phone p = Phone.get();
      if (p.locked()) {
         p.unlock();
      } else {
         p.goHome();
      }
   }

   @Override
   public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
      Phone.get().dirty();
      double[] pp = phone(x, y);
      this.app().mouseScrolled(pp[0], pp[1], scrollY);
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      Phone.get().dirty();
      int key = e.key();
      if (PhoneMod.LANDSCAPE_KEY.matches(e) && !this.app().typing()) {
         Phone.get().toggleLandscape();
         return true;
      } else if (PhoneMod.POINTER_KEY.matches(e)) {
         Settings st = Settings.get();
         st.secondCursor = !st.secondCursor;
         st.save();
         return true;
      } else {
         App app = this.app();
         if (app.typing()) {
            if (app.keyPressed(key, e.modifiers())) {
               return true;
            //? if >=26.2 {
            /*} else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            *///?} else {
            } else if (key == 256) {
            //?}
               this.onClose();
               return true;
            } else {
               return true;
            }
         } else if (app.keyPressed(key, e.modifiers())) {
            return true;
         //? if >=26.2 {
         /*} else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
         *///?} else {
         } else if (key == 256) {
         //?}
            this.onClose();
            return true;
         //? if >=26.2 {
         /*} else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE) {
         *///?} else {
         } else if (key == 259) {
         //?}
            Phone.get().back();
            return true;
         //? if >=26.2 {
         /*} else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_HOME || key == com.mojang.blaze3d.platform.InputConstants.KEY_H) {
         *///?} else {
         } else if (key == 268 || key == 72) {
         //?}
            this.homeGesture();
            return true;
         } else if (PhoneMod.PHONE_KEY.matches(e)) {
            Phone.get().putAway();
            return true;
         } else if (PhoneMod.USE_KEY.matches(e)) {
            if (Phone.get().mode() == Phone.Mode.HELD) {
               Phone.get().focus();
            } else {
               this.onClose();
            }

            return true;
         } else if (PhoneMod.CURSOR_KEY.matches(e)) {
            this.onClose();
            return true;
         } else {
            return true;
         }
      }
   }

   @Override
   public boolean charTyped(CharacterEvent e) {
      Phone.get().dirty();
      int cp = e.codepoint();
      if (Character.isBmpCodePoint(cp)) {
         this.app().charTyped((char)cp);
      }

      return true;
   }
}
