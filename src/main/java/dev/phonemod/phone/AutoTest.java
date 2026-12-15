package dev.phonemod.phone;

import com.google.gson.JsonObject;
import dev.phonemod.phone.api.App;
import dev.phonemod.phone.apps.CallApp;
import dev.phonemod.phone.apps.CameraApp;
import dev.phonemod.phone.apps.ClockApp;
import dev.phonemod.phone.apps.ContactsApp;
import dev.phonemod.phone.apps.GramApp;
import dev.phonemod.phone.apps.LockApp;
import dev.phonemod.phone.apps.MessagesApp;
import dev.phonemod.phone.apps.MusicApp;
import dev.phonemod.phone.apps.NotesApp;
import dev.phonemod.phone.apps.PhotosApp;
import dev.phonemod.phone.apps.SettingsApp;
import dev.phonemod.phone.call.CallManager;
import dev.phonemod.phone.data.PhoneData;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.media.CustomTones;
import dev.phonemod.phone.media.MusicPlayer;
import dev.phonemod.phone.media.NowPlaying;
import dev.phonemod.phone.media.Photos;
import dev.phonemod.phone.media.Video;
import dev.phonemod.phone.media.VoiceNotes;
import dev.phonemod.phone.net.Frames;
import dev.phonemod.phone.net.GramClient;
import dev.phonemod.phone.net.Net;
import dev.phonemod.phone.net.RelayClient;
import dev.phonemod.phone.render.Flashlight;
import dev.phonemod.phone.render.PhoneHand;
import dev.phonemod.phone.render.PhoneLayer;
import dev.phonemod.phone.render.SelfieView;
import dev.phonemod.phone.render.Shaders;
import dev.phonemod.phone.ui.ControlCenter;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.Switcher;
import io.github.jaredmdobson.concentus.OpusApplication;
import io.github.jaredmdobson.concentus.OpusDecoder;
import io.github.jaredmdobson.concentus.OpusEncoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.WorldTypeEntry;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

public final class AutoTest {
   private static final List<AutoTest.Step> STEPS = new ArrayList<>();
   private static int index = -1;
   private static int waited;
   private static int tickCount;
   private static boolean started;
   private static final String BOB = "069a79f4-44e9-4726-a5be-fca90e38aaf5";
   private static int waitedAfter;

   private AutoTest() {
   }

   public static void init() {
      if (!net.fabricmc.loader.api.FabricLoader.getInstance().isDevelopmentEnvironment()) return;
      if (System.getenv("PHONE_AUTOTEST") != null) {
         boolean buttons = "plus3".equals(System.getenv("PHONE_AUTOTEST"));
         boolean perf = "plus4".equals(System.getenv("PHONE_AUTOTEST"));
         boolean plus = perf || buttons || "plus".equals(System.getenv("PHONE_AUTOTEST"));
         if (plus && (!net.fabricmc.loader.api.FabricLoader.getInstance().isDevelopmentEnvironment()
            || !"127.0.0.1:1".equals(Settings.get().relay) || Settings.get().allowMic)) return;
         log("enabled");
         step(null, mc -> {
            mc.options.renderDistance().set(4);
            if (!plus) { Settings.get().relay = "127.0.0.1:25590"; Settings.get().offlineMode = false; }
            Settings.get().caseColor = -2613206;
            Settings.get().wallpaper = "w:meadow";
            RelayClient.get().reconnect();
            //? if >=26.2 {
            /*CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(new TitleScreen()));
         }, mc -> mc.gui.screen() instanceof CreateWorldScreen, 40, 3600);
            *///?} else {
            CreateWorldScreen.openFresh(mc, () -> mc.setScreen(new TitleScreen()));
         }, mc -> mc.screen instanceof CreateWorldScreen, 40, 3600);
            //?}
         step(null, mc -> {
            //? if >=26.2 {
            /*CreateWorldScreen cws = (CreateWorldScreen)mc.gui.screen();
            *///?} else {
            CreateWorldScreen cws = (CreateWorldScreen)mc.screen;
            //?}
            WorldCreationUiState ui = cws.getUiState();

            boolean normal = perf && ("terrain".equals(System.getenv("PHONE_CHECK")) || "hub".equals(System.getenv("PHONE_CHECK")));
            for (WorldTypeEntry e : ui.getNormalPresetList()) {
               if (!normal && e.preset() != null && e.preset().is(WorldPresets.FLAT)) {
                  ui.setWorldType(e);
               }
            }

            for (WorldTypeEntry ex : ui.getAltPresetList()) {
               if (!normal && ex.preset() != null && ex.preset().is(WorldPresets.FLAT)) {
                  ui.setWorldType(ex);
               }
            }

            ui.setGameMode(SelectedGameMode.CREATIVE);
            press(cws, "selectWorld.create");
         //? if >=26.2 {
         /*}, mc -> mc.level != null && mc.player != null && mc.gui.screen() == null, 100, 18000);
         *///?} else {
         }, mc -> mc.level != null && mc.player != null && mc.screen == null, 100, 18000);
         //?}
         step("30_world", mc -> {
            mc.player.setYRot(200.0F);
            mc.player.setXRot(5.0F);
         }, null, 20, 0);
         if (plus) {
            step("plus_held", mc -> {
               Phone.get().takeOut();
               Phone.get().unlock();
               Phone.get().goHome();
            }, null, 25, 0);
            step("plus_home", mc -> Phone.get().focus(), null, 24, 0);
            if (buttons || perf) {
               try {
                  Class.forName(perf ? "dev.phonemod.phone.PerformanceChecks" : "dev.phonemod.phone.ButtonChecks").getMethod("register").invoke(null);
               } catch (ReflectiveOperationException e) {
                  throw new IllegalStateException(e);
               }
               ClientTickEvents.END_CLIENT_TICK.register(AutoTest::tick);
               return;
            }
            step("plus_store", mc -> Phone.get().open("appstore"), null, 24, 0);
            step("plus_calc", mc -> {
               Phone.get().open("calculator");
               for (char ch : "128+1=".toCharArray()) Phone.get().current().charTyped(ch);
            }, null, 24, 0);
            step(null, mc -> Phone.get().open("tasks"), null, 24, 0);
            step("plus_tasks", mc -> {
               if (!Files.exists(mc.gameDirectory.toPath().resolve("phone/tasks.json"))) {
                  for (String title : List.of("Collect oak logs", "Build a bridge", "Light the path")) {
                     click(mc, 60, 62);
                     for (char ch : title.toCharArray()) Phone.get().current().charTyped(ch);
                     //? if >=26.2 {
                     /*Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0);
                     *///?} else {
                     Phone.get().current().keyPressed(257, 0);
                     //?}
                  }
               }
            }, null, 24, 0);
            step(null, mc -> Phone.get().open("settings"), null, 20, 0);
            step("plus_settings", mc -> Phone.get().current().mouseScrolled(90, 220, -40), null, 25, 0);
            step("plus_mic", mc -> click(mc, 80, 302), null, 25, 0);
            step("plus_input", mc -> click(mc, 80, 194), null, 25, 0);
            step(null, mc -> Phone.get().back(), null, 15, 0);
            step("plus_output", mc -> click(mc, 80, 216), null, 25, 0);
            step(null, mc -> Phone.get().back(), null, 15, 0);
            step("plus_test", mc -> click(mc, 80, 320), null, 25, 0);
            step(null, mc -> Phone.get().back(), null, 15, 0);
            step("plus_diagnostics", mc -> click(mc, 80, 342), null, 25, 0);
            step(null, mc -> Phone.get().back(), null, 15, 0);
            step(null, mc -> Phone.get().back(), null, 15, 0);
            step("plus_placement", mc -> click(mc, 80, 329), null, 25, 0);
            step("plus_third", mc -> {
               Phone.get().goHome();
               //? if >=26.2 {
               /*mc.gui.setScreen(null);
               *///?} else {
               mc.setScreen(null);
               //?}
               mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }, null, 24, 0);
            ClientTickEvents.END_CLIENT_TICK.register(AutoTest::tick);
         } else if ("sodium".equals(System.getenv("PHONE_AUTOTEST"))) {
            step("S1_held", mc -> {
               Phone.get().takeOut();
               Phone.get().unlock();
               Phone.get().goHome();
            }, null, 30, 0);
            step("S2_focus", mc -> Phone.get().focus(), null, 25, 0);
            step("S3_camera", mc -> Phone.get().open("camera"), null, 35, 0);
            step("S4_zoom3x", mc -> ((CameraApp)Phone.get().current()).setZoom(3), null, 25, 0);
            step("S5_selfie", mc -> {
               ((CameraApp)Phone.get().current()).setZoom(1);
               click(mc, G.W - 35, G.H - 50);
            }, null, 40, 0);
            step("S6_third", mc -> {
               Phone.get().goHome();
               //? if >=26.2 {
               /*mc.gui.setScreen(null);
               *///?} else {
               mc.setScreen(null);
               //?}
               mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }, null, 25, 0);
            step(null, mc -> log("sodium run ok, selfie ready=" + SelfieView.ready()), null, 2, 0);
            ClientTickEvents.END_CLIENT_TICK.register(AutoTest::tick);
         } else {
            step(null, mc -> Net.addContact("Notch"), mc -> PhoneData.get().contacts.containsKey("069a79f4-44e9-4726-a5be-fca90e38aaf5"), 40, 600);
            step("31_held_lock", mc -> Phone.get().takeOut(), null, 30, 0);
            step("32_held_home", mc -> {
               Phone.get().unlock();
               Phone.get().goHome();
            }, null, 15, 0);
            step(null, mc -> Phone.get().open("messages"), null, 5, 0);
            step("33_held_messages", mc -> MessagesApp.INSTANCE.openThread("069a79f4-44e9-4726-a5be-fca90e38aaf5"), null, 20, 0);
            step(null, mc -> {
               Settings.get().installed.add("railrunners");
               Phone.get().open("railrunners");
            }, null, 10, 0);
            //? if >=26.2 {
            /*step("34_held_railrunners", mc -> Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_UP, 0), null, 40, 0);
            *///?} else {
            step("34_held_railrunners", mc -> Phone.get().current().keyPressed(265, 0), null, 40, 0);
            //?}
            step("35_raising", mc -> {
               Phone.get().goHome();
               Phone.get().focus();
            }, null, 3, 0);
            step("36_focus_home", mc -> {}, null, 20, 0);
            step("36d_focus_panel", mc -> {
               App h = Phone.get().current();
               h.mouseClicked(90.0, 30.0, 0);
               h.mouseDragged(90.0, 120.0, 0.0, 80.0);
               h.mouseDragged(90.0, 190.0, 0.0, 70.0);
               h.mouseReleased(90.0, 190.0, 0);
            }, null, 15, 0);
            step("36d2_dnd_tap", mc -> {
               App h = Phone.get().current();
               h.mouseClicked(90.0, 128.0, 0);
               h.mouseReleased(90.0, 128.0, 0);
            }, null, 8, 0);
            step(null, mc -> {
               Phone.get().current().back();
               Settings.get().dnd = 0;
            }, null, 10, 0);
            step(null, mc -> {
               Phone.get().open("settings");
               Phone.get().open("photos");
               Phone.get().goHome();
            }, null, 15, 0);
            step("36c_switcher", mc -> Switcher.show(), null, 15, 0);
            step(null, mc -> Switcher.close(null), null, 15, 0);
            step("36e_home_drag", mc -> {
               App h = Phone.get().current();
               h.mouseClicked(40.0, 120.0, 0);
               h.mouseDragged(110.0, 125.0, 70.0, 5.0);
            }, null, 2, 0);
            step(null, mc -> Phone.get().current().mouseReleased(110.0, 125.0, 0), null, 10, 0);
            step("36a_open_anim", mc -> Phone.get().open("photos"), null, 3, 0);
            step("36a2_close_anim", mc -> Phone.get().goHome(), null, 3, 0);
            step(null, mc -> {}, null, 10, 0);
            step(null, mc -> Phone.get().goHome(), null, 5, 0);
            step("36b_click_messages", mc -> click(mc, 69.0, G.H - 35), null, 15, 0);
            step(null, mc -> log("after click, open app = " + Phone.get().current().id()), null, 1, 0);
            step(null, mc -> {
               Phone.get().goHome();
               //? if >=26.2 {
               /*mc.gui.setScreen(null);
               *///?} else {
               mc.setScreen(null);
               //?}
            }, null, 15, 0);
            step(null, mc -> Phone.get().cursor(), null, 10, 0);
            step("36c_cursor_click_settings", mc -> click(mc, 151.0, G.H - 35), null, 15, 0);
            step(null, mc -> log("after cursor click, open app = " + Phone.get().current().id() + ", mode = " + Phone.get().mode()), null, 1, 0);
            step(null, mc -> {
               Phone.get().goHome();
               Phone.get().focus();
            }, null, 20, 0);
            step("37_focus_messages", mc -> {
               Phone.get().open("messages");
               MessagesApp.INSTANCE.openThread("069a79f4-44e9-4726-a5be-fca90e38aaf5");
               MessagesApp.INSTANCE.openEmoji();
            }, null, 25, 0);
            step("37a_typing", mc -> {
               PhoneData.get().thread("069a79f4-44e9-4726-a5be-fca90e38aaf5", null).typingUntil = System.currentTimeMillis() + 5000L;
               MessagesApp.INSTANCE.back();
               MessagesApp.INSTANCE.openThread("069a79f4-44e9-4726-a5be-fca90e38aaf5");
            }, null, 20, 0);
            step(null, mc -> {
               VoiceNotes.LEVELS.addAll(List.of(0.1F, 0.4F, 0.8F, 0.5F, 0.9F, 0.3F, 0.6F, 0.2F, 0.7F, 0.4F, 0.8F, 0.3F));
               VoiceNotes.fakeRecording(true);
            }, null, 6, 0);
            step("37c_voice_rec", mc -> {}, null, 2, 0);
            step(null, mc -> VoiceNotes.fakeRecording(false), null, 2, 0);
            step("37b_dark_corner", mc -> {
               Settings.get().darkMode = true;
               Settings.get().caseColor = -8699932;
               Phone.get().goHome();
            }, null, 15, 0);
            step(null, mc -> {
               Settings.get().darkMode = false;
               Settings.get().caseColor = -2613206;
            }, null, 1, 0);
            step("38_focus_camera", mc -> Phone.get().open("camera"), null, 30, 0);
            step("38a_camera_shot", mc -> Phone.get().current().keyPressed(32, 0), null, 16, 0);
            step("38b_camera_selfie", mc -> click(mc, G.W - 35, G.H - 50), null, 40, 0);
            step("38w_selfie_wide", mc -> ((CameraApp)Phone.get().current()).setZoom(0), null, 20, 0);
            step(null, mc -> ((CameraApp)Phone.get().current()).setZoom(1), null, 5, 0);
            step("38t_selfie_turn", mc -> mc.player.setYRot(mc.player.getYRot() + 50.0F), null, 15, 0);
            step(null, mc -> mc.player.setYRot(mc.player.getYRot() - 50.0F), null, 3, 0);
            //? if >=26.2 {
            /*step("38u_selfie_held", mc -> mc.gui.setScreen(null), null, 25, 0);
            *///?} else {
            step("38u_selfie_held", mc -> mc.setScreen(null), null, 25, 0);
            //?}
            step(null, mc -> Phone.get().focus(), null, 20, 0);
            step("38b1_third_person_ref", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT), null, 10, 0);
            step(null, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON), null, 5, 0);
            step("38b2_selfie_shot", mc -> Phone.get().current().keyPressed(32, 0), null, 20, 0);
            //? if >=26.2 {
            /*step("38b3_portrait", mc -> Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT, 0), null, 25, 0);
            *///?} else {
            step("38b3_portrait", mc -> Phone.get().current().keyPressed(262, 0), null, 25, 0);
            //?}
            step(null, mc -> log("selfie ready = " + SelfieView.ready()), null, 1, 0);
            step("38c_shaders_back_camera", mc -> {
               //? if >=26.2 {
               /*Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_LEFT, 0);
               Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_LEFT, 0);
               *///?} else {
               Phone.get().current().keyPressed(263, 0);
               Phone.get().current().keyPressed(263, 0);
               //?}
               Shaders.fake = true;
            }, null, 30, 0);
            //? if >=26.2 {
            /*step("38d_shaders_held_camera", mc -> mc.gui.setScreen(null), null, 25, 0);
            *///?} else {
            step("38d_shaders_held_camera", mc -> mc.setScreen(null), null, 25, 0);
            //?}
            step("38e_shaders_home", mc -> {
               Phone.get().goHome();
               Phone.get().focus();
            }, null, 25, 0);
            step(null, mc -> {
               Shaders.fake = false;
               CallManager.get().call("069a79f4-44e9-4726-a5be-fca90e38aaf5", "Notch", true);
            }, mc -> CallManager.get().state() == CallManager.State.ACTIVE, 20, 600);
            step("38f_facetime_back", mc -> click(mc, G.W / 2 + 40, G.H - 52), null, 40, 0);
            step("38g_facetime_selfie", mc -> CallManager.get().flip(), null, 60, 0);
            step(null, mc -> CallManager.get().hangUp(), null, 50, 0);
            step(null, mc -> Phone.get().open("camera"), null, 5, 0);
            step("39_held_blue", mc -> {
               Phone.get().goHome();
               //? if >=26.2 {
               /*mc.gui.setScreen(null);
               *///?} else {
               mc.setScreen(null);
               //?}
               Settings.get().caseColor = -13673517;
            }, null, 25, 0);
            step("39a_arm_held", mc -> {}, null, 8, 0);
            step("39b_arm_focus", mc -> Phone.get().focus(), null, 20, 0);
            //? if >=26.2 {
            /*step(null, mc -> mc.gui.setScreen(null), null, 20, 0);
            *///?} else {
            step(null, mc -> mc.setScreen(null), null, 20, 0);
            //?}
            step(null, mc -> {
               Phone.get().goHome();
               Phone.get().focus();
            }, null, 20, 0);
            step("50_control_center", mc -> {
               ControlCenter.mouseClicked(150.0, 5.0);
               ControlCenter.mouseDragged(150.0, 120.0);
               ControlCenter.mouseDragged(150.0, 220.0);
               ControlCenter.mouseReleased(150.0, 220.0);
            }, null, 25, 0);
            step("50b_flashlight", mc -> Flashlight.toggle(), null, 10, 0);
            step(null, mc -> ControlCenter.close(), null, 15, 0);
            step(null, mc -> {
               //? if >=26.2 {
               /*mc.gui.setScreen(null);
               *///?} else {
               mc.setScreen(null);
               //?}
               Phone.get().goHome();
               Flashlight.toggle();
               mc.player.connection.sendCommand("time set 18000");
               mc.player.setXRot(35.0F);
            }, null, 40, 0);
            step("50c_night_no_light", mc -> {}, null, 2, 0);
            step("50d_night_flashlight", mc -> Flashlight.toggle(), null, 40, 0);
            step(null, mc -> {
               Flashlight.toggle();
               mc.player.connection.sendCommand("time set 1000");
               mc.player.setXRot(5.0F);
               Phone.get().focus();
            }, null, 30, 0);
            step("51_notes", mc -> {
               ((NotesApp)Phone.get().app("notes")).demo();
               Phone.get().open("notes");
            }, null, 25, 0);
            step("52_note_edit", mc -> ((NotesApp)Phone.get().app("notes")).openDemo(), null, 20, 0);
            step("53_clock_world", mc -> {
               Phone.get().goHome();
               Phone.get().open("clock");
            }, null, 25, 0);
            step("54_clock_alarms", mc -> {
               ClockApp.demo();
               ((ClockApp)Phone.get().app("clock")).showTab(1);
            }, null, 15, 0);
            step("55_stopwatch", mc -> ((ClockApp)Phone.get().app("clock")).showTab(2), null, 15, 0);
            step("56_timer", mc -> ((ClockApp)Phone.get().app("clock")).showTab(3), null, 15, 0);
            step("57_weather", mc -> {
               Phone.get().goHome();
               Phone.get().open("weather");
            }, null, 25, 0);
            step("58_photos", mc -> {
               Phone.get().goHome();
               Phone.get().open("photos");
            }, null, 25, 0);
            step("59_photo", mc -> ((PhotosApp)Phone.get().app("photos")).openFirst(), null, 25, 0);
            step("60_reactions", mc -> {
               Phone.get().goHome();
               Phone.get().open("messages");
               MessagesApp.INSTANCE.openThread("069a79f4-44e9-4726-a5be-fca90e38aaf5");
               PhoneData.Thread t = PhoneData.get().thread("069a79f4-44e9-4726-a5be-fca90e38aaf5", null);
               if (!t.messages.isEmpty()) {
                  PhoneData.Message first = t.messages.get(0);
                  first.reactions = new HashMap<>();
                  first.reactions.put("069a79f4-44e9-4726-a5be-fca90e38aaf5", "❤️");
                  first.reactions.put("me", "\ud83d\ude02");
                  PhoneData.Message r = new PhoneData.Message();
                  r.id = "test-reply";
                  r.mine = true;
                  r.text = "same lol";
                  r.ts = System.currentTimeMillis();
                  r.replyTo = first.id;
                  t.messages.add(r);
                  MessagesApp.INSTANCE.testReply(first);
               }
            }, null, 30, 0);
            step("61_tapback_menu", mc -> MessagesApp.INSTANCE.testMenu(), null, 15, 0);
            step("62_group", mc -> {
               MessagesApp.INSTANCE.back();
               MessagesApp.INSTANCE.back();
               String gid = Net.newGroup("Base Crew", List.of("069a79f4-44e9-4726-a5be-fca90e38aaf5", "11111111-2222-3333-4444-555555555555"));
               PhoneData.Thread t = PhoneData.get().thread(gid, null);
               PhoneData.Message a = new PhoneData.Message();
               a.id = "g1";
               a.from = "069a79f4-44e9-4726-a5be-fca90e38aaf5";
               a.fromName = "Notch";
               a.text = "who has the elytra";
               a.ts = System.currentTimeMillis() - 5000L;
               t.messages.add(a);
               PhoneData.Message b = new PhoneData.Message();
               b.id = "g2";
               b.from = "11111111-2222-3333-4444-555555555555";
               b.fromName = "Steve";
               b.text = "not me";
               b.ts = System.currentTimeMillis() - 3000L;
               t.messages.add(b);
               PhoneData.Message c = new PhoneData.Message();
               c.id = "g3";
               c.mine = true;
               c.text = "me :)";
               c.ts = System.currentTimeMillis();
               t.messages.add(c);
               MessagesApp.INSTANCE.openThread(gid);
            }, null, 25, 0);
            step("63_messages_list", mc -> MessagesApp.INSTANCE.back(), null, 20, 0);
            step("64_lock_swipe", mc -> {
               Phone.get().goHome();
               Phone.get().lock();
               LockApp.drag = 120.0F;
            }, null, 20, 0);
            step(null, mc -> {
               LockApp.drag = 0.0F;
               Phone.get().unlock();
            }, null, 15, 0);
            step("65_settings_quality", mc -> {
               Phone.get().goHome();
               Phone.get().open("settings");
            }, null, 20, 0);
            step(null, mc -> {
               //? if >=26.2 {
               /*mc.gui.setScreen(null);
               *///?} else {
               mc.setScreen(null);
               //?}
               Phone.get().goHome();
            }, null, 10, 0);
            step(null, mc -> {
               //? if >=26.2 {
               /*mc.gui.setScreen(null);
               *///?} else {
               mc.setScreen(null);
               //?}
               Phone.get().putAway();
            }, null, 20, 0);
            step("70_ring_hud", mc -> fakeCall("ring", "c1"), null, 25, 0);
            step("71_ring_phone", mc -> {
               Phone.get().takeOut();
               Phone.get().unlock();
               Phone.get().focus();
               Phone.get().open(CallApp.INSTANCE);
            }, null, 30, 0);
            step("72_call_active", mc -> {
               CallManager.get().answer();
               fakeCall("answered", "c1");
            }, null, 30, 0);
            step("72b_volume", mc -> click(mc, G.W / 2 + 40, G.H - 52), null, 15, 0);
            step("72c_f5_cam_off", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK), null, 15, 0);
            step(null, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON), null, 5, 0);
            step("72d_call_island", mc -> Phone.get().goHome(), null, 15, 0);
            step("73_call_pill", mc -> {
               //? if >=26.2 {
               /*mc.gui.setScreen(null);
               *///?} else {
               mc.setScreen(null);
               //?}
               Phone.get().putAway();
            }, null, 40, 0);
            step("74_call_ended_pill", mc -> fakeCall("hangup", "c1"), null, 8, 0);
            step(null, mc -> {}, null, 60, 0);
            step(null, mc -> fakeCall("ring", "c2"), null, 10, 0);
            step(null, mc -> {
               CallManager.get().answer();
               fakeCall("answered", "c2");
            }, null, 10, 0);
            step(null, mc -> {
               Phone.get().takeOut();
               Phone.get().focus();
               Phone.get().goHome();
               Phone.get().open("notes");
            }, null, 25, 0);
            step("75_call_ended_screen", mc -> fakeCall("hangup", "c2"), null, 20, 0);
            step(null, mc -> {}, null, 60, 0);
            step("76_perf_focus", mc -> {
               Phone.get().goHome();
               Phone.get().open("settings");
            }, null, 25, 0);
            //? if >=26.2 {
            /*step("77_perf_held", mc -> mc.gui.setScreen(null), null, 20, 0);
            *///?} else {
            step("77_perf_held", mc -> mc.setScreen(null), null, 20, 0);
            //?}
            step(null, mc -> {
               Phone.get().focus();
               Phone.get().goHome();
            }, null, 20, 0);
            step(null, mc -> Phone.get().open("notes"), null, 10, 0);
            step(null, mc -> {
               Phone.get().goHome();
               Phone.get().open("weather");
            }, null, 10, 0);
            step("78_switcher", mc -> {
               Phone.get().goHome();
               Switcher.show();
            }, null, 30, 0);
            step("78b_switcher_closing", mc -> Switcher.close(Phone.get().recents().size() > 1 ? Phone.get().recents().get(1) : null), null, 4, 0);
            step(null, mc -> {}, null, 20, 0);
            step("100_music_playing", mc -> {
               Phone.get().focus();
               Phone.get().goHome();
               Phone.get().open("music");
               ((MusicApp)Phone.get().app("music")).testNowPlaying();
            }, null, 40, 0);
            step("101_music_library", mc -> Phone.get().back(), null, 25, 0);
            step("102_cc_music", mc -> {
               ControlCenter.mouseClicked(150.0, 5.0);
               ControlCenter.mouseDragged(150.0, 220.0);
               ControlCenter.mouseReleased(150.0, 220.0);
            }, null, 25, 0);
            step(null, mc -> ControlCenter.close(), null, 15, 0);
            step("103_lock_music", mc -> {
               Phone.get().goHome();
               Phone.get().lock();
            }, null, 25, 0);
            step(null, mc -> {
               Phone.get().unlock();
               MusicPlayer.stop();
            }, null, 15, 0);
            step(null, mc -> {
               Phone.get().goHome();
               Phone.get().open("gram");
            }, null, 20, 0);
            step(null, mc -> {
               List<Path> ph = Photos.images();
               if (!ph.isEmpty()) {
                  GramClient.post(ph.get(0), "golden hour at spawn", false);
               }
            }, null, 60, 0);
            step(null, mc -> GramClient.refresh(), null, 60, 0);
            step("104_gram_live", mc -> ((GramApp)Phone.get().app("gram")).testFeed(), null, 20, 0);
            step(null, mc -> log("gram feed: following=" + GramClient.following.size() + " everyone=" + GramClient.everyone.size()), null, 1, 0);
            step("105_gram_demo", mc -> {
               String me = mc.getUser().getProfileId() == null ? "069a79f4-44e9-4726-a5be-fca90e38aaf5" : mc.getUser().getProfileId().toString();
               GramClient.demo(me, mc.getUser().getName(), "069a79f4-44e9-4726-a5be-fca90e38aaf5", "Notch");
               List<Path> ph = Photos.images();
               if (!ph.isEmpty()) {
                  GramClient.demoImage("demo0-0000-0000", ph.get(0));
                  GramClient.demoImage("demo1-0000-0000", ph.get(ph.size() - 1));
               }

               ((GramApp)Phone.get().app("gram")).testFeed();
            }, null, 20, 0);
            step("106_gram_story", mc -> ((GramApp)Phone.get().app("gram")).testStory(), null, 30, 0);
            step("107_gram_profile", mc -> {
               Phone.get().back();
               String me = mc.getUser().getProfileId() == null ? "069a79f4-44e9-4726-a5be-fca90e38aaf5" : mc.getUser().getProfileId().toString();
               ((GramApp)Phone.get().app("gram")).testProfile(me);
            }, null, 25, 0);
            step("108_gram_post", mc -> ((GramApp)Phone.get().app("gram")).testPost(GramClient.following.get(0)), null, 25, 0);
            step(null, mc -> {
               Phone.get().goHome();
               Phone.get().open("camera");
            }, null, 30, 0);
            step(null, mc -> ((CameraApp)Phone.get().current()).testVideoMode(), null, 15, 0);
            step(null, mc -> ((CameraApp)Phone.get().current()).testRecord(), null, 30, 0);
            step("109_recording", mc -> mc.player.setYRot(mc.player.getYRot() + 40.0F), null, 30, 0);
            step(null, mc -> ((CameraApp)Phone.get().current()).testRecord(), null, 40, 0);
            step("110_photos_video", mc -> {
               Phone.get().goHome();
               Phone.get().open("photos");
            }, null, 30, 0);
            step("111_video_playing", mc -> ((PhotosApp)Phone.get().app("photos")).openFirst(), null, 30, 0);
            step(null, mc -> {
               Phone.get().back();
               Phone.get().goHome();
            }, null, 20, 0);
            step(null, mc -> {
               Path v = firstVideo();
               log("video file: " + v);
               if (v != null) {
                  Net.sendVideo("069a79f4-44e9-4726-a5be-fca90e38aaf5", v);
               }
            }, null, 80, 0);
            step("112_msg_video", mc -> {
               Phone.get().open("messages");
               MessagesApp.INSTANCE.openThread("069a79f4-44e9-4726-a5be-fca90e38aaf5");
               PhoneData.Thread t = PhoneData.get().thread("069a79f4-44e9-4726-a5be-fca90e38aaf5", null);
               PhoneData.Message lm = t.messages.get(t.messages.size() - 1);
               log("video msg state=" + lm.state + " error=" + lm.error + " video=" + lm.video + " image=" + lm.image);
            }, null, 30, 0);
            step(null, mc -> {
               Path v = firstVideo();
               if (v != null) {
                  GramClient.post(v, "first reel", false);
               }
            }, null, 100, 0);
            step(null, mc -> {
               Phone.get().goHome();
               Phone.get().open("gram");
               GramClient.refresh();
            }, null, 60, 0);
            step(null, mc -> {
               log("reels: " + GramClient.reels().size());

               for (PhoneData.Message m : PhoneData.get().thread("069a79f4-44e9-4726-a5be-fca90e38aaf5", null).messages) {
                  if (m.videoMs > 0L) {
                     log("video msg state=" + m.state + " error=" + m.error + " video=" + m.video);
                  }
               }
            }, null, 1, 0);
            step("113_instacraft_feed", mc -> ((GramApp)Phone.get().app("gram")).testFeed(), null, 60, 0);
            step("114_reels", mc -> ((GramApp)Phone.get().app("gram")).testReels(), null, 80, 0);
            step("115_explore", mc -> ((GramApp)Phone.get().app("gram")).testExplore(), null, 30, 0);
            step("116_edit_pfp", mc -> ((GramApp)Phone.get().app("gram")).testEdit(), null, 30, 0);
            step("117_new_pfp", mc -> ((GramApp)Phone.get().app("gram")).testEditDone(), null, 50, 0);
            step(null, mc -> Phone.get().goHome(), null, 20, 0);
            step("80_landscape_photos", mc -> {
               Phone.get().goHome();
               Phone.get().open("photos");
               Phone.get().toggleLandscape();
            }, null, 30, 0);
            step("81_landscape_photo", mc -> ((PhotosApp)Phone.get().app("photos")).openFirst(), null, 25, 0);
            step("82_landscape_notes", mc -> {
               Phone.get().goHome();
               Phone.get().open("notes");
            }, null, 30, 0);
            //? if >=26.2 {
            /*step("83_landscape_held", mc -> mc.gui.setScreen(null), null, 25, 0);
            *///?} else {
            step("83_landscape_held", mc -> mc.setScreen(null), null, 25, 0);
            //?}
            step("84_landscape_tap", mc -> Phone.get().focus(), null, 25, 0);
            step(null, mc -> click(mc, 60.0, 50.0), null, 15, 0);
            step("85_landscape_after_tap", mc -> {}, null, 2, 0);
            step(null, mc -> Phone.get().toggleLandscape(), null, 25, 0);
            step(null, mc -> {
               //? if >=26.2 {
               /*mc.gui.setScreen(null);
               *///?} else {
               mc.setScreen(null);
               //?}
               Phone.get().goHome();
            }, null, 10, 0);
            step("118_home_widgets", mc -> {
               Phone.get().focus();
               Phone.get().goHome();
               Phone.get().home.testDone();
            }, null, 30, 0);
            step("119_home_edit", mc -> {
               List<String> w = Settings.get().homeWidgets;
               w.clear();
               w.addAll(List.of("music:m", "photos:s", "calendar:m", "clock:s", "weather:s"));
               Phone.get().home.testEdit();
            }, null, 30, 0);
            step("120_widget_gallery", mc -> Phone.get().home.testGallery(), null, 25, 0);
            step("121_home_widgets2", mc -> Phone.get().home.testDone(), null, 30, 0);
            step("121b_home_page2", mc -> Phone.get().home.testPage(1), null, 20, 0);
            step(null, mc -> Phone.get().home.testPage(0), null, 5, 0);
            step("122_lock_custom", mc -> {
               Phone.get().lock();
               Phone.get().lock.testCustomize(0);
            }, null, 25, 0);
            step("123_lock_fonts", mc -> Phone.get().lock.testCustomize(1), null, 25, 0);
            step("124_lock_widget_sheet", mc -> Phone.get().lock.testCustomize(2), null, 25, 0);
            step("125_lock_thin", mc -> {
               Settings.get().lockFont = 1;
               Settings.get().lockColor = -11812;
               Settings.get().lockWidgets = new ArrayList<>(List.of("weather", "alarm", "date"));
               Phone.get().lock.testDone();
            }, null, 25, 0);
            step("125b_lock_tall", mc -> {
               Settings.get().lockFont = 4;
               Settings.get().lockColor = -1;
            }, null, 15, 0);
            step("125c_lock_serif", mc -> Settings.get().lockFont = 5, null, 15, 0);
            step(null, mc -> {
               Settings.get().lockFont = 0;
               Phone.get().unlock();
               Phone.get().goHome();
            }, null, 15, 0);
            step(null, mc -> {
               for (String n : new String[]{"tone.mp4", "tone.mp3", "tone.ogg"}) {
                  try {
                     Path src = Path.of("..", "testdata", n);
                     Path to = CustomTones.dir().resolve(n.replace("tone", "My Tone " + n.substring(5, 8).toUpperCase()));
                     Files.copy(src, to, StandardCopyOption.REPLACE_EXISTING);
                     CustomTones.Pcm pcm = CustomTones.decode(to);
                     log("ringtone " + n + ": " + pcm.rate() + " Hz, " + pcm.channels() + " ch, " + pcm.ms() + " ms");
                  } catch (Throwable var8) {
                     log("ringtone " + n + " FAILED: " + var8);
                  }
               }

               Settings.get().ringtone = "custom:My Tone MP4.mp4";
               Phone.get().unlock();
               Phone.get().goHome();
               Phone.get().open("settings");
               ((SettingsApp)Phone.get().app("settings")).testRingtones();
            }, null, 30, 0);
            step("128_ringtones", mc -> {}, null, 5, 0);
            step("129_contact_tone", mc -> {
               Settings.get().contactRingtones.put("069a79f4-44e9-4726-a5be-fca90e38aaf5", "custom:My Tone MP3.mp3");
               Phone.get().goHome();
               Phone.get().open("contacts");
               ((ContactsApp)Phone.get().app("contacts")).testTone("069a79f4-44e9-4726-a5be-fca90e38aaf5");
            }, null, 30, 0);
            step("130a_wallpaper_scrolled", mc -> {
               Phone.get().goHome();
               Phone.get().open("settings");
               ((SettingsApp)Phone.get().app("settings")).testWallpaper(30.0F);
            }, null, 30, 0);
            step("130_wallpaper_crop", mc -> {
               Phone.get().goHome();
               Phone.get().open("settings");
               List<Path> ph = Photos.images();
               if (!ph.isEmpty()) {
                  ((SettingsApp)Phone.get().app("settings")).testCrop(ph.get(0));
               }
            }, null, 30, 0);
            step(null, mc -> {
               Settings.get().ringtone = "default";
               Phone.get().goHome();
            }, null, 10, 0);
            step("131_music_spotify", mc -> {
               NowPlaying.testFake();
               Phone.get().goHome();
               Phone.get().open("music");
            }, null, 40, 0);
            step("132_cc_spotify", mc -> {
               Phone.get().goHome();
               ControlCenter.mouseClicked(150.0, 5.0);
               ControlCenter.mouseDragged(150.0, 120.0);
               ControlCenter.mouseDragged(150.0, 220.0);
               ControlCenter.mouseReleased(150.0, 220.0);
            }, null, 25, 0);
            step("133_lock_spotify", mc -> {
               ControlCenter.close();
               Phone.get().lock();
            }, null, 25, 0);
            step(null, mc -> {
               Phone.get().unlock();
               Phone.get().goHome();
            }, null, 5, 0);
            step(
               null,
               mc -> {
                  try {
                     OpusEncoder enc = new OpusEncoder(48000, 1, OpusApplication.OPUS_APPLICATION_VOIP);
                     enc.setBitrate(40000);
                     enc.setUseInbandFEC(true);
                     OpusDecoder dec = new OpusDecoder(48000, 1);
                     int bytes = 0;
                     double err = 0.0;
                     double sig = 0.0;
                     short[] in = new short[960];
                     short[] out = new short[5760];
                     byte[] pkt = new byte[1275];

                     for (int f = 0; f < 50; f++) {
                        for (int i = 0; i < 960; i++) {
                           in[i] = (short)(8000.0 * Math.sin(2764.601535159018 * (f * 960 + i) / 48000.0));
                        }

                        int n = enc.encode(in, 0, 960, pkt, 0, pkt.length);
                        bytes += n;
                        int m = dec.decode(pkt, 0, n, out, 0, 5760, false);
                        if (f > 10) {
                           for (int i = 0; i < m; i++) {
                              sig += (double)in[i] * in[i];
                           }
                        }

                        if (f > 10) {
                           double e = 0.0;

                           for (int i = 0; i < m; i++) {
                              e += (double)out[i] * out[i];
                           }

                           err += e;
                        }
                     }

                     int plc = dec.decode(null, 0, 0, out, 0, 960, false);
                     log(
                        "opus: "
                           + bytes * 8 / 1000
                           + " kbit/s, energy in/out "
                           + Math.round(Math.sqrt(sig))
                           + "/"
                           + Math.round(Math.sqrt(err))
                           + ", concealment "
                           + plc
                           + " samples"
                     );
                  } catch (Throwable var17) {
                     log("opus FAILED: " + var17);
                  }
               },
               null,
               1,
               0
            );
            step("126_phone_back", mc -> {
               //? if >=26.2 {
               /*mc.gui.setScreen(null);
               *///?} else {
               mc.setScreen(null);
               //?}
               PhoneHand.SHOW_BACK = 180.0F;
            }, null, 20, 0);
            step("127_phone_back_angle", mc -> PhoneHand.SHOW_BACK = 145.0F, null, 10, 0);
            step(null, mc -> PhoneHand.SHOW_BACK = 0.0F, null, 5, 0);
            step("40_look_down", mc -> mc.player.setXRot(50.0F), null, 10, 0);
            step("41_third_person", mc -> {
               mc.player.setXRot(5.0F);
               mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }, null, 20, 0);
            step("41b_third_person_use", mc -> {
               mc.player.setYRot(mc.player.getYRot() + 40.0F);
               Phone.get().focus();
            }, null, 20, 0);
            step("41c_use_facing_camera", mc -> PhoneLayer.UPRIGHT = 90.0F, null, 8, 0);
            step(null, mc -> PhoneLayer.UPRIGHT = -90.0F, null, 1, 0);
            //? if >=26.2 {
            /*step(null, mc -> mc.gui.setScreen(null), null, 2, 0);
            *///?} else {
            step(null, mc -> mc.setScreen(null), null, 2, 0);
            //?}
            step(null, mc -> {
               mc.options.setCameraType(CameraType.FIRST_PERSON);
               Phone.get().putAway();
               Net.sendText("069a79f4-44e9-4726-a5be-fca90e38aaf5", "ping me");
            }, mc -> !Phone.get().hudBanners().isEmpty(), 8, 400);
            step("42_hud_banner", mc -> {}, null, 2, 0);
            step("43_put_away", mc -> {}, null, 100, 0);
            ClientTickEvents.END_CLIENT_TICK.register(AutoTest::tick);
         }
      }
   }

   static void step(String shot, Consumer<Minecraft> action, Predicate<Minecraft> until, int ticks, int timeout) {
      STEPS.add(new AutoTest.Step(shot, action, until, ticks, timeout));
   }

   static void click(Minecraft mc, double px, double py) {
      double[] g = PhoneHand.toGui(px, py);
      //? if >=26.2 {
      /*if (g != null && mc.gui.screen() != null) {
      *///?} else {
      if (g != null && mc.screen != null) {
      //?}
         log("click phone (" + px + "," + py + ") -> gui (" + (int)g[0] + "," + (int)g[1] + ")");
         //? if >=26.2 {
         /*MouseButtonEvent ev = new MouseButtonEvent(g[0], g[1], new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
         mc.gui.screen().mouseClicked(ev, false);
         mc.gui.screen().mouseReleased(ev);
         *///?} else {
         MouseButtonEvent ev = new MouseButtonEvent(g[0], g[1], new MouseButtonInfo(0, 0));
         mc.screen.mouseClicked(ev, false);
         mc.screen.mouseReleased(ev);
         //?}
      } else {
         log("click: phone not on screen");
      }
   }

   private static void press(Screen screen, String key) {
      for (GuiEventListener child : screen.children()) {
         if (child instanceof AbstractButton b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals(key)) {
            //? if >=26.4 {
            /*b.onPress(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0, 0, false));
            *///?} else if >=26.2 {
            /*b.onPress(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0, 0));
            *///?} else {
            b.onPress(new KeyEvent(257, 0, 0));
            //?}
            log("pressed " + key);
            return;
         }
      }

      log("button not found: " + key);
   }

   private static void fakeCall(String type, String id) {
      JsonObject o = new JsonObject();
      o.addProperty("t", type);
      o.addProperty("callId", id);
      o.addProperty("from", "069a79f4-44e9-4726-a5be-fca90e38aaf5");
      o.addProperty("fromName", "Notch");
      o.addProperty("video", true);
      CallManager.get().handle(new Frames.Frame(o, new byte[0]));
   }

   private static Path firstVideo() {
      for (Path p : Photos.list()) {
         if (Video.isVideo(p)) {
            return p;
         }
      }

      return null;
   }

   private static void log(String s) {
      System.out.println("[phone-autotest] " + s);
   }

   private static void tick(Minecraft mc) {
      tickCount++;
      if (!started) {
         //? if >=26.2 {
         /*if (mc.gui.overlay() == null && mc.gui.screen() != null && tickCount >= 100) {
         *///?} else {
         if (mc.getOverlay() == null && mc.screen != null && tickCount >= 100) {
         //?}
            started = true;
            next(mc);
         }
      } else if (index < STEPS.size()) {
         AutoTest.Step s = STEPS.get(index);
         waited++;
         if (s.until != null && !s.until.test(mc)) {
            if (waited > s.timeout) {
               String message = "timed out at step " + index;
               log("FAIL " + message);
               throw new AssertionError(message);
            }
         } else {
            if (s.until != null && s.ticksLeft() > 0) {
            }

            if (waitedAfter < s.ticks) {
               waitedAfter++;
            } else {
               if (s.name != null) {
                  shot(mc, s.name);
               }

               next(mc);
            }
         }
      }
   }

   private static void next(Minecraft mc) {
      index++;
      waited = 0;
      waitedAfter = 0;
      if (index >= STEPS.size()) {
         finish(mc);
      } else {
         AutoTest.Step s = STEPS.get(index);
         log("step " + index + (s.name != null ? " (" + s.name + ")" : ""));
         s.action.accept(mc);
      }
   }

   private static void shot(Minecraft mc, String name) {
      Path dir = mc.gameDirectory.toPath().resolve("phone-autotest");

      try {
         Files.createDirectories(dir);
      } catch (Exception var4) {
      }

      //? if >=26.2 {
      /*Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), img -> {
      *///?} else {
      Screenshot.takeScreenshot(mc.getMainRenderTarget(), img -> {
      //?}
         try {
            img.writeToFile(dir.resolve(name + ".png"));
            log("saved " + name);
         } catch (Exception var7) {
            log("save failed " + var7);
         } finally {
            img.close();
         }
      });
   }

   private static void finish(Minecraft mc) {
      index = STEPS.size();
      log("done");
      new Thread(() -> {
         try {
            Thread.sleep(3000L);
         } catch (InterruptedException var2) {
         }

         mc.execute(mc::stop);
      }).start();
   }

   private record Step(String name, Consumer<Minecraft> action, Predicate<Minecraft> until, int ticks, int timeout) {
      int ticksLeft() {
         return this.ticks;
      }
   }
}
