package dev.phonemod.phone.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
//? if >=26.3 {
/*import com.mojang.renderpearl.api.commands.CommandEncoder;
*///?} else if >=26.2 {
/*import com.mojang.blaze3d.systems.CommandEncoder;
*///?} else {
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
//? if >=26.3 {
/*import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.GpuFormat;
*///?} else if >=26.2 {
/*import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.GpuFormat;
*///?} else {
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
//?}
import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.api.App;
import dev.phonemod.phone.call.CallManager;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.ui.ControlCenter;
import dev.phonemod.phone.ui.Switcher;
//? if <26.2 {
import dev.phonemod.phone.mixin.GameRendererAccessor;
//?}
import dev.phonemod.phone.net.Nearby;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.PhoneRenderer;
import java.util.ArrayDeque;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
//? if >=26.2 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.state.GuiRenderState;
//?}
import net.minecraft.client.renderer.GameRenderer;
//? if >=26.2 <26.4 {
/*import net.minecraft.client.renderer.texture.AbstractTexture;
*///?} else if <26.2 {
import net.minecraft.client.renderer.fog.FogRenderer.FogMode;
import net.minecraft.client.renderer.texture.AbstractTexture;
//?}
import net.minecraft.resources.Identifier;

//? if >=26.4 {
/*public final class PhoneScreenTexture {
   private GpuTexture texture;
   private GpuTextureView textureView;
   /^* 26.4's texture manager only loads textures through providers: this one points at our texture ^/
   private final dev.phonemod.phone.media.TexHandle handle = new dev.phonemod.phone.media.TexHandle();
   /^* the frame's timing (26.4's screens and HUD elements don't get it) ^/
   public static volatile DeltaTracker delta;
*///?} else {
public final class PhoneScreenTexture extends AbstractTexture {
//?}
   public static final Identifier ID = Ids.of("dyn/phone_screen");
   private static PhoneScreenTexture instance;
   public static boolean flipV = true;
   private int w;
   private int h;
   public static volatile float uMax = 1.0F;
   public static volatile float vMax = 1.0F;
   public static volatile float vTop = 1.0F;
   public static volatile float vBottom = 0.0F;
   public static volatile boolean sideways;
   private final ArrayDeque<Object[]> retired = new ArrayDeque<>();
   private static int frameNo;
   private static boolean warned;
   private static long nextUpdate, staticUntil;
   private static int lastResolution, lastScale;
   private static Settings.Profile lastProfile;
   private static RenderTarget portraitTarget;
   private static RenderTarget landscapeTarget;
   private static volatile RenderTarget passTarget;
   private static volatile int passScale = 1;

   private PhoneScreenTexture() {
   }

   public static PhoneScreenTexture get() {
      if (instance == null) {
         instance = new PhoneScreenTexture();
         //? if >=26.4 {
         /*instance.handle.register(ID);
         *///?} else {
         Minecraft.getInstance().getTextureManager().register(ID, instance);
         //?}
      }

      return instance;
   }

   public boolean ready() {
      return this.texture != null;
   }

   static int capacity(int pixels) {
      return (pixels + 63) & ~63;
   }

   private void ensure(int width, int height) {
      while (!this.retired.isEmpty() && (Integer)this.retired.peek()[2] < frameNo - 3) {
         Object[] r = this.retired.poll();

         try {
            ((GpuTextureView)r[0]).close();
            ((GpuTexture)r[1]).close();
         } catch (Throwable var6) {
         }
      }

      if (this.texture == null || this.w != width || this.h != height) {
         int nw = width;
         int nh = height;
         if (this.texture != null) {
            this.retired.add(new Object[]{this.textureView, this.texture, frameNo});
         }

         //? if >=26.2 {
         /*var device = RenderSystem.getDevice();
         this.texture = device.createTexture(() -> "Phone screen", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING,
            GpuFormat.RGBA8_UNORM, nw, nh, 1, 1);
         *///?} else {
         GpuDevice device = RenderSystem.getDevice();
         this.texture = device.createTexture(() -> "Phone screen", 7, TextureFormat.RGBA8, nw, nh, 1, 1);
         //?}
         this.textureView = device.createTextureView(this.texture);
         //? if >=26.4 {
         /*this.handle.view = this.textureView;
         this.handle.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
         *///?} else {
         this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
         //?}
         this.w = nw;
         this.h = nh;
      }

      uMax = (float)width / this.w;
      vMax = (float)height / this.h;
   }

   public static void update(GameRenderer gameRenderer, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         Phone phone = Phone.get();
         if (!phone.inWorld()) {
            nextUpdate = staticUntil = 0;
            return;
         }
         boolean selfie = SelfieView.active();
         boolean back = !selfie && BackView.active();
         if (!phone.visible() && !selfie && !back) {
            nextUpdate = staticUntil = 0;
            return;
         }
         int oldWidth = G.W, oldScreen = G.screenW;
         G.layout(phone.landscapeUI(), Settings.get().tablet, phone.current().supportsTablet());
         if (oldWidth != G.W || oldScreen != G.screenW || sideways != (G.W > G.H)) nextUpdate = staticUntil = 0;
         sideways = G.W > G.H;
         try {
            if (selfie) SelfieView.update(gameRenderer, delta);
            else if (back) BackView.update(gameRenderer, delta);
         } catch (RuntimeException | LinkageError unavailable) {
            SelfieView.invalidate();
            SelfieCam.disablePass();
         }

         if (Phone.get().visible() && !PhoneHand.overlay()) {
            try {
               PhoneScreenTexture tex = get();
               Settings settings = Settings.get();
               long now = System.nanoTime();
               if (settings.profile == Settings.Profile.AUTOMATIC) Shaders.frame(now);
               Settings.Profile profile = Shaders.profile(settings);
               App cur = phone.current();
               boolean animating = selfie || back || phone.settling() || cur != null && (cur.animates() || cur.typing())
                  || ControlCenter.active() || Switcher.isOpen() || !phone.banners().isEmpty() || !phone.hudBanners().isEmpty()
                  || CallManager.get().busy();
               int guiScale0 = mc.getWindow().getGuiScale();
               //? if >=26.2 {
               /*int th0 = settings.resolution(profile, mc.gameRenderer.mainRenderTarget().height);
               *///?} else {
               int th0 = settings.resolution(profile, mc.getMainRenderTarget().height);
               //?}
               boolean dirty = phone.takeDirty() || th0 != lastResolution || guiScale0 != lastScale;
               int fps = settings.refresh(profile);
               if (animating) {
                  staticUntil = 0;
                  if (fps > 0) {
                     long interval = 1_000_000_000L / fps;
                     if (tex.ready() && profile == lastProfile && now < nextUpdate && th0 == lastResolution && guiScale0 == lastScale) return;
                     nextUpdate = nextUpdate > 0 && now >= nextUpdate && now - nextUpdate < interval
                        ? nextUpdate + interval : now + interval;
                  } else {
                     nextUpdate = 0;
                  }
               } else if (!dirty && tex.ready() && profile == lastProfile && now < staticUntil) {
                  // Static screen: repaint only when invalidated, with a 1 Hz safety net for unmarked changes.
                  return;
               } else {
                  staticUntil = now + 1_000_000_000L;
                  nextUpdate = 0;
               }
               lastProfile = profile;
               frameNo++;

               lastResolution = th0;
               lastScale = guiScale0;
               int p = guiScale0 * 2;
               float k = (float)th0 / (380 * p);
               int tw = (int)Math.floor(G.screenW * k * p);
               int th = (int)Math.floor(G.screenH * k * p);
               if (th < 20 || tw < 20) {
                  return;
               }

               tex.ensure(capacity(tw), capacity(th));
               uMax = (float)tw / tex.w;
               vMax = (float)th / tex.h;
               RenderTarget target = target(sideways, tw, th);
               CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
               //? if >=26.2 {
               /*enc.clearColorAndDepthTextures(target.getColorTexture(), new org.joml.Vector4f(0.0F, 0.0F, 0.0F, 1.0F), target.getDepthTexture(), 1.0);
               GuiRenderState state = PhoneGui.state();
               *///?} else {
               enc.clearColorAndDepthTextures(target.getColorTexture(), -16777216, target.getDepthTexture(), 1.0);
               GameRendererAccessor acc = (GameRendererAccessor)gameRenderer;
               GuiRenderState state = acc.phone$guiRenderState();
               //?}
               state.reset();
               try {
                  //? if >=26.2 {
                  /*GuiGraphicsExtractor gg = new GuiGraphicsExtractor(mc, state, -1, -1);
                  *///?} else {
                  GuiGraphics gg = new GuiGraphics(mc, state, -1, -1);
                  //?}
                  float pt = delta.getGameTimeDeltaPartialTick(false);
                  PhoneRenderer.renderScreen(gg, k, PhoneHand.mouseX, PhoneHand.mouseY, pt, false);
                  passTarget = target;
                  passScale = p;
                  //? if >=26.2 {
                  /*// the GUI renderer sizes its picture from the window: make it the phone's target for this draw
                  var win = gameRenderer.gameRenderState().windowRenderState;
                  int ow = win.width;
                  int oh = win.height;
                  int os = win.guiScale;
                  win.width = target.width;
                  win.height = target.height;
                  win.guiScale = p;
                  try {
                     PhoneGui.renderer(gameRenderer).render();
                  } finally {
                     win.width = ow;
                     win.height = oh;
                     win.guiScale = os;
                  }
                  *///?} else {
                  acc.phone$guiRenderer().render(acc.phone$fogRenderer().getBuffer(FogMode.NONE));
                  //?}
               } finally {
                  passTarget = null;
                  state.reset();
               }

               enc.copyTextureToTexture(target.getColorTexture(), tex.texture, 0, 0, 0, 0, 0, tw, th);
               vTop = flipV ? (float)th / tex.h : 0.0F;
               vBottom = flipV ? 0.0F : (float)th / tex.h;
               if (!sideways) {
                  Nearby.afterScreen(tex.texture, tw, th);
               }
            } catch (Throwable var25) {
               if (!warned) {
                  warned = true;
                  System.err.println("[phone] screen texture failed: " + var25);
                  var25.printStackTrace();
               }
            }
         }
      }
   }

   public static RenderTarget passTarget() {
      return passTarget;
   }

   public static int passScale() {
      return passScale;
   }

   private static RenderTarget target(boolean landscape, int w, int h) {
      RenderTarget t = landscape ? landscapeTarget : portraitTarget;
      if (t == null) {
         //? if >=26.3 {
         /*t = new TextureTarget("Phone screen (" + (landscape ? "landscape" : "portrait") + ")", w, h, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
         *///?} else if >=26.2 {
         /*t = new TextureTarget("Phone screen (" + (landscape ? "landscape" : "portrait") + ")", w, h, true, GpuFormat.RGBA8_UNORM);
         *///?} else {
         t = new TextureTarget("Phone screen (" + (landscape ? "landscape" : "portrait") + ")", w, h, true);
         //?}
         if (landscape) {
            landscapeTarget = t;
         } else {
            portraitTarget = t;
         }
      } else if (t.width != w || t.height != h) {
         t.resize(w, h);
      }

      return t;
   }
}
