package dev.phonemod.phone;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Type;
import dev.phonemod.phone.api.App;
import dev.phonemod.phone.apps.AppStoreApp;
import dev.phonemod.phone.apps.CalculatorApp;
import dev.phonemod.phone.apps.CameraApp;
import dev.phonemod.phone.apps.ClockApp;
import dev.phonemod.phone.apps.ContactsApp;
import dev.phonemod.phone.apps.GramApp;
import dev.phonemod.phone.apps.MessagesApp;
import dev.phonemod.phone.apps.MusicApp;
import dev.phonemod.phone.apps.NotesApp;
import dev.phonemod.phone.apps.PhoneApp;
import dev.phonemod.phone.apps.PhotosApp;
import dev.phonemod.phone.apps.SettingsApp;
import dev.phonemod.phone.apps.StatsApp;
import dev.phonemod.phone.apps.TasksApp;
import dev.phonemod.phone.apps.WeatherApp;
import dev.phonemod.phone.apps.WaypointsApp;
import dev.phonemod.phone.call.CallManager;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.media.MusicPlayer;
import dev.phonemod.phone.net.Nearby;
import dev.phonemod.phone.net.Net;
import dev.phonemod.phone.net.PhoneSeen;
import dev.phonemod.phone.net.RelayClient;
import dev.phonemod.phone.render.Flashlight;
import dev.phonemod.phone.render.PhoneHand;
import dev.phonemod.phone.render.PhoneLayer;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.PhoneRenderer;
import dev.phonemod.phone.ui.PhoneScreen;
import java.util.UUID;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=26.2 {
/*import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.RegistrationHelper;
*///?} else {
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper;
//?}
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping.Category;
//? if >=26.2 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
//?}
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import org.joml.Matrix3x2fStack;

public final class PhoneMod implements ClientModInitializer {
   public static KeyMapping PHONE_KEY;
   public static KeyMapping TALK_KEY;
   public static KeyMapping USE_KEY;
   public static KeyMapping CURSOR_KEY;
   public static KeyMapping POINTER_KEY;
   public static KeyMapping LANDSCAPE_KEY;
   private static final int[] HELD_KEYS = new int[]{
      InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT, InputConstants.KEY_UP, InputConstants.KEY_DOWN
   };
   /** Ticks each held key has been down (0 = up). A held key repeats after REPEAT_DELAY ticks, then every REPEAT_EVERY. */
   private static final int[] heldTicks = new int[HELD_KEYS.length];
   private static final int REPEAT_DELAY = 6;
   private static final int REPEAT_EVERY = 2;
   private static int statusTimer;
   private static int lastHurt;
   private static boolean wasInWorld;
   private static long ringShownAt;

   @Override
   public void onInitializeClient() {
      if (!Boolean.getBoolean("phone.disable")) {
         Category cat = Category.register(Ids.of("phone"));
         //? if >=26.3 {
         /*TALK_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.talk", Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), cat));
         PHONE_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.toggle", Type.KEYBOARD, com.mojang.blaze3d.platform.InputConstants.KEY_K, cat));
         USE_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.use", Type.KEYBOARD, com.mojang.blaze3d.platform.InputConstants.KEY_J, cat));
         CURSOR_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.cursor", Type.KEYBOARD, com.mojang.blaze3d.platform.InputConstants.KEY_LALT, cat));
         POINTER_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.pointer", Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), cat));
         LANDSCAPE_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.landscape", Type.KEYBOARD, com.mojang.blaze3d.platform.InputConstants.KEY_O, cat));
         *///?} else if >=26.2 {
         /*TALK_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.talk", Type.KEYSYM, InputConstants.UNKNOWN.getValue(), cat));
         PHONE_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.toggle", Type.KEYSYM, com.mojang.blaze3d.platform.InputConstants.KEY_K, cat));
         USE_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.use", Type.KEYSYM, com.mojang.blaze3d.platform.InputConstants.KEY_J, cat));
         CURSOR_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.cursor", Type.KEYSYM, com.mojang.blaze3d.platform.InputConstants.KEY_LALT, cat));
         POINTER_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.pointer", Type.KEYSYM, InputConstants.UNKNOWN.getValue(), cat));
         LANDSCAPE_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.phone.landscape", Type.KEYSYM, com.mojang.blaze3d.platform.InputConstants.KEY_O, cat));
         *///?} else {
         TALK_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.phone.talk", Type.KEYSYM, -1, cat));
         PHONE_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.phone.toggle", Type.KEYSYM, 75, cat));
         USE_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.phone.use", Type.KEYSYM, 74, cat));
         CURSOR_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.phone.cursor", Type.KEYSYM, 342, cat));
         POINTER_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.phone.pointer", Type.KEYSYM, -1, cat));
         LANDSCAPE_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.phone.landscape", Type.KEYSYM, 79, cat));
         //?}
         Phone p = Phone.get();
         p.register(new PhoneApp(false), false);
         p.register(new MessagesApp(), false);
         p.register(new CameraApp(), false);
         SettingsApp settings = new SettingsApp();
         p.register(settings, false);
         p.register(new PhoneApp(true), false);
         p.register(new ContactsApp(), false);
         p.register(new PhotosApp(), false);
         p.register(new AppStoreApp(), false);
         p.register(new ClockApp(), false);
         p.register(new WeatherApp(), false);
         p.register(new NotesApp(), false);
         p.register(new MusicApp(), false);
         p.register(new GramApp(), false);
         p.register(new dev.phonemod.phone.apps.SnapApp(), false);
         p.register(new CalculatorApp(), true);
         p.register(new TasksApp(), true);
         p.register(new dev.phonemod.phone.apps.VideosApp(), false);
         p.register(new dev.phonemod.phone.apps.DiscordApp(), true);
         p.register(new StatsApp(), true);
         p.register(new WaypointsApp(), true);
         RelayClient.get().setListener(f -> {
            PhoneSeen.handle(f);
            Nearby.handle(f);
            Net.handle(f);
         });
         ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> p.joined(handler));
         ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> p.leaveWorld());
         ClientLifecycleEvents.CLIENT_STARTED.register(mc -> RelayClient.get().start());
         ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            p.leaveWorld();
            settings.stopTest();
            dev.phonemod.phone.media.VoiceNotes.cancel();
            CallManager.get().relayLost();
            Settings.internet().cancel();
            dev.phonemod.phone.web.Web.closeExisting();
         });
         ClientTickEvents.END_CLIENT_TICK.register(PhoneMod::tick);
         //? if >=26.4 {
         /*HudElementRegistry.addLast(Ids.of("phone"), g -> renderHud(g, dev.phonemod.phone.render.PhoneScreenTexture.delta));
         HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, old -> g -> {
            if (!(Minecraft.getInstance().gui.screen() instanceof PhoneScreen)) {
               old.extractRenderState(g);
         *///?} else if >=26.2 {
         /*HudElementRegistry.addLast(Ids.of("phone"), PhoneMod::renderHud);
         HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, old -> (g, d) -> {
            if (!(Minecraft.getInstance().gui.screen() instanceof PhoneScreen)) {
               old.extractRenderState(g, d);
         *///?} else {
         HudElementRegistry.addLast(Ids.of("phone"), PhoneMod::renderHud);
         HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, old -> (g, d) -> {
            if (!(Minecraft.getInstance().screen instanceof PhoneScreen)) {
               old.render(g, d);
         //?}
            }
         });
         AutoTest.init();
         //? if >=26.2 {
         /*LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
         *///?} else {
         LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
         //?}
            if (renderer instanceof AvatarRenderer<?> avatar) {
               registerLayer(helper, avatar);
            }
         });
      }
   }

   private static void registerLayer(RegistrationHelper helper, AvatarRenderer<?> avatar) {
      helper.register(new PhoneLayer(avatar));
   }

   private static void tick(Minecraft mc) {
      Phone phone = Phone.get();
      ClockApp.globalTick();
      Flashlight.tick();
      if (phone.inWorld()) {
         wasInWorld = true;
         if (MusicPlayer.current() != null) {
            var app = phone.mode() == Phone.Mode.AWAY ? null : phone.current();
            MusicPlayer.focus(CallManager.get().busy() || dev.phonemod.phone.media.VoiceNotes.active()
               || app != null && app.takesAudioFocus());
         }
         MusicPlayer.tick();
      } else {
         if (wasInWorld) {
            wasInWorld = false;
            dev.phonemod.phone.media.VoiceNotes.stopPlaying();
         }
         if (MusicPlayer.current() != null) MusicPlayer.stop();
         if (CallManager.get().busy()) CallManager.get().hangUp();
      }
      if (mc.player != null) {
         int hurt = mc.player.hurtTime;
         if (hurt > lastHurt && phone.mode() != Phone.Mode.AWAY && Settings.get().putAwayWhenHit) {
            phone.putAway();
         }

         lastHurt = hurt;
      }

      while (PHONE_KEY.consumeClick()) {
         if (phone.mode() == Phone.Mode.AWAY) {
            phone.takeOut();
         } else {
            phone.putAway();
         }
      }

      while (LANDSCAPE_KEY.consumeClick()) {
         if (phone.mode() != Phone.Mode.AWAY) {
            phone.toggleLandscape();
         }
      }

      while (POINTER_KEY.consumeClick()) {
         Settings st = Settings.get();
         st.secondCursor = !st.secondCursor;
         st.save();
      }

      while (CURSOR_KEY.consumeClick()) {
         if (phone.mode() != Phone.Mode.AWAY) {
            phone.cursor();
         }
      }

      while (USE_KEY.consumeClick()) {
         if (!phone.inWorld()) continue;
         if (CallManager.get().state() == CallManager.State.INCOMING) {
            CallManager.get().answer();
         } else {
            phone.focus();
         }
      }

      //? if >=26.2 {
      /*if (phone.mode() == Phone.Mode.HELD && mc.gui.screen() == null) {
      *///?} else {
      if (phone.mode() == Phone.Mode.HELD && mc.screen == null) {
      //?}
         App app = phone.current();

         for (int i = 0; i < HELD_KEYS.length; i++) {
            //? if >=26.3 {
            /*boolean down = InputConstants.isKeyDown(HELD_KEYS[i]);
            *///?} else {
            boolean down = InputConstants.isKeyDown(mc.getWindow(), HELD_KEYS[i]);
            //?}
            int t = down ? ++heldTicks[i] : (heldTicks[i] = 0);
            boolean fire = t == 1 || t > REPEAT_DELAY && (t - REPEAT_DELAY - 1) % REPEAT_EVERY == 0;
            if (fire && app.wantsHeldKeys()) {
               app.heldKey(HELD_KEYS[i]);
            }
         }
      }

      if (CallManager.get().inCall()) {
         boolean down = false;
         if (mc.isWindowActive() && !TALK_KEY.isUnbound()) {
            //? if >=26.2 {
            /*if (mc.gui.screen() == null) {
            *///?} else {
            if (mc.screen == null) {
            //?}
               down = TALK_KEY.isDown();
            //? if >=26.3 {
            /*} else if (mc.gui.screen() instanceof PhoneScreen && !phone.current().typing()) {
               InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(TALK_KEY);
               down = key.getType() == Type.KEYBOARD && InputConstants.isKeyDown(key.getValue());
            *///?} else if >=26.2 {
            /*} else if (mc.gui.screen() instanceof PhoneScreen && !phone.current().typing()) {
               InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(TALK_KEY);
               down = key.getType() == Type.KEYSYM && InputConstants.isKeyDown(mc.getWindow(), key.getValue());
            *///?} else {
            } else if (mc.screen instanceof PhoneScreen && !phone.current().typing()) {
               InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(TALK_KEY);
               down = key.getType() == Type.KEYSYM && InputConstants.isKeyDown(mc.getWindow(), key.getValue());
            //?}
            }
         }
         CallManager.get().press(down);
      }
      CallManager.get().tick();
      phone.tick();
      dev.phonemod.phone.net.MediaClient.tick();
      dev.phonemod.phone.net.SnapClient.tick();
      PhoneSeen.tick();
      if (++statusTimer >= 100) {
         statusTimer = 0;
         String status = null;
         if (Settings.get().shareServer) {
            if (mc.getCurrentServer() != null) {
               status = "Playing on " + mc.getCurrentServer().ip;
            } else if (mc.hasSingleplayerServer()) {
               status = "Playing singleplayer";
            } else {
               status = "In the menus";
            }
         }

         RelayClient.get().setStatus(status);
      }
   }

   //? if >=26.2 {
   /*private static void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
   *///?} else {
   private static void renderHud(GuiGraphics g, DeltaTracker delta) {
   //?}
      Phone phone = Phone.get();
      if (!phone.inWorld()) return;
      if (!phone.visible() && phone.hudBanners().isEmpty() && CallManager.get().state() != CallManager.State.INCOMING) {
         ringShownAt = 0L;
         return;
      }
      if (PhoneHand.overlay()) {
         //? if >=26.4 {
         /*PhoneHand.renderFlat(g, delta == null ? 1.0F : delta.getGameTimeDeltaPartialTick(false));
         *///?} else {
         PhoneHand.renderFlat(g, delta.getGameTimeDeltaPartialTick(false));
         //?}
      }

      if (phone.mode() == Phone.Mode.AWAY) {
         PhoneRenderer.renderHudBanners(g);
      }

      incomingCallHud(g, g.guiWidth());
   }

   //? if >=26.2 {
   /*private static void incomingCallHud(GuiGraphicsExtractor gg, int w) {
   *///?} else {
   private static void incomingCallHud(GuiGraphics gg, int w) {
   //?}
      CallManager cm = CallManager.get();
      Phone phone = Phone.get();
      Matrix3x2fStack pose = gg.pose();
      long now = System.currentTimeMillis();
      if (cm.state() == CallManager.State.INCOMING && phone.mode() != Phone.Mode.FOCUS) {
         if (ringShownAt == 0L) {
            ringShownAt = now;
         }

         float t = Math.min(1.0F, (float)(now - ringShownAt) / 380.0F);
         float u = t - 1.0F;
         float e = 1.0F + 2.2F * u * u * u + 1.2F * u * u;
         int bw = Math.min(250, w - 20);
         int bh = 34;
         pose.pushMatrix();
         pose.translate(w / 2.0F - bw / 2.0F, 6.0F - (1.0F - e) * 50.0F);
         G g = new G(gg, 1.0F);
         g.round(0, 0, bw, bh, 17, -117440513);
         g.faceSquare(UUID.fromString(cm.peer()), cm.peerName(), 7, 5, 24);
         g.text(g.ellipsize(cm.peerName(), bw - 110, 0.9F), 38.0F, 7.0F, -16777216, 0.9F);
         g.text(
            (cm.video() ? "FaceTime Video" : "Phone Call") + " · " + USE_KEY.getTranslatedKeyMessage().getString() + " to answer",
            38.0F,
            20.0F,
            -9539981,
            0.55F
         );
         g.circle(bw - 52, bh / 2, 12, -50384);
         g.image(Ids.of("textures/ui/decline.png"), bw - 59, bh / 2 - 7, 14.0F, 14.0F, 64, 64);
         g.circle(bw - 22, bh / 2, 12, -13318311);
         g.image(Ids.of(cm.video() ? "textures/ui/camera.png" : "textures/ui/accept.png"), bw - 29, bh / 2 - 7, 14.0F, 14.0F, 64, 64);
         pose.popMatrix();
      } else {
         ringShownAt = 0L;
         if (phone.mode() == Phone.Mode.AWAY) {
            boolean live = cm.state() == CallManager.State.ACTIVE || cm.state() == CallManager.State.OUTGOING;
            boolean ended = cm.state() == CallManager.State.ENDED && now - cm.stateSince() < 2200L && cm.peer() != null;
            if (live || ended) {
               String label = ended ? "Call Ended" : (cm.state() == CallManager.State.ACTIVE ? fmtDur(cm) : "Calling");
               if (cm.inCall() && cm.micProblem() != null) label += " · " + cm.micProblem();
               String name = cm.peerName() == null ? "" : cm.peerName();
               G g = new G(gg, 1.0F);
               float ts = 0.8F;
               int textW = Math.round(g.width(label + "   " + name, ts, false));
               int pw = textW + 26;
               int ph = 15;
               float a = ended ? Math.max(0.0F, 1.0F - (float)Math.max(0L, now - cm.stateSince() - 1600L) / 600.0F) : 1.0F;
               int alpha = Math.round(a * 255.0F);
               int green = ended ? -50384 : -13318311;
               int pillC = alpha << 24 | (ended ? 15026253 : 3125836) & 16777215;
               int lineC = Math.round(alpha * 0.9F) << 24 | green & 16777215;
               int px = w / 2 - pw / 2;
               int py = 4;
               int lineW = Math.min(110, px - 10);
               if (lineW > 0) {
                  g.round(px - lineW - 4, py + ph / 2 - 1, lineW, 3, 1, lineC);
                  g.round(px + pw + 4, py + ph / 2 - 1, lineW, 3, 1, lineC);
               }

               g.round(px - 1, py - 1, pw + 2, ph + 2, 8, alpha << 24 | 3046714);
               g.round(px, py, pw, ph, 7, pillC);
               float pulse = ended ? 1.0F : 0.6F + 0.4F * (float)(0.5 + 0.5 * Math.sin(now / 300.0));
               g.circle(px + 9, py + ph / 2, 2, Math.round(alpha * pulse) << 24 | 16777215);
               g.text(label + "   " + name, px + 15, py + 4, alpha << 24 | 16777215, ts);
            }
         }
      }
   }

   private static String fmtDur(CallManager cm) {
      String d = cm.durationText();
      String[] p = d.split(":");

      try {
         int m = Integer.parseInt(p[0]);
         return String.format("%02d:%s", m, p[1]);
      } catch (Exception var4) {
         return d;
      }
   }
}
