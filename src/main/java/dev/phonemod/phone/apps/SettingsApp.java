package dev.phonemod.phone.apps;

import dev.phonemod.phone.Ids;
import dev.phonemod.phone.PhoneMod;
import dev.phonemod.phone.Sounds;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.data.Settings.Profile;
import dev.phonemod.phone.render.Shaders;
import dev.phonemod.phone.call.CallManager;
import dev.phonemod.phone.media.Video;
import dev.phonemod.phone.media.VoiceNotes;
import dev.phonemod.phone.voice.MicTest;
import dev.phonemod.phone.ui.PhoneScreen;
import dev.phonemod.phone.media.CustomTones;
import dev.phonemod.phone.media.DynImage;
import dev.phonemod.phone.media.Images;
import dev.phonemod.phone.media.Photos;
import dev.phonemod.phone.net.RelayClient;
import dev.phonemod.phone.ui.FilePicker;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.PhoneRenderer;
import dev.phonemod.phone.ui.TextField;
import dev.phonemod.phone.ui.Theme;
import dev.phonemod.phone.ui.Wallpapers;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import dev.phonemod.phone.voice.Microphone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.resources.sounds.SoundInstance;

public final class SettingsApp extends BaseApp {
   public static final int[] CASE_COLORS = new int[]{
      -2613206, -14935010, -855310, -13673517, -8699932, -13720497, -33098, -27392, -10742, -10827526, -7447749, -11858158
   };
   private static final String[] CAMERA_QUALITY = {"Low", "Medium", "High"};
   private long lastInput;

   public boolean settled(long now) {
      return switch (page) {
         case MAIN, CASE, PLACEMENT, RELAY, DEVICES, PERFORMANCE ->
            !saving && !moving(now) && now - lastInput > 1_500_000_000L;
         default -> false;
      };
   }

   private SettingsApp.Page page = SettingsApp.Page.MAIN;
   private final TextField relayField = new TextField("relay.example.net:25590");
   private String relayError;
   private boolean lockTarget;
   private int y;
   private int suppressionRowY;
   private int microphoneTestRowY;
   private final Map<String, Float> knobs = new HashMap<>();
   private SoundInstance preview;
   private Path cropSrc;
   private float zoom = 1.0F;
   private float fx = 0.5F;
   private float fy = 0.5F;
   private float zoomShown = 1.0F;
   private float fxShown = 0.5F;
   private float fyShown = 0.5F;
   private boolean cropDrag;
   private boolean zoomDrag;
   private double dragX;
   private double dragY;
   private float dragFx;
   private float dragFy;
   private int boxX;
   private int boxY;
   private int boxW;
   private int boxH;
   private int sliderX;
   private int sliderY;
   private int sliderW;
   private String importMsg;
   private long importMsgAt;
   private boolean saving;
   private MicTest test;
   private volatile List<String> devices;
   private volatile int scan;
   private boolean output;

   public SettingsApp() {
      super("settings", "Settings");
   }

   @Override
   public boolean typing() {
      return this.relayField.focused;
   }

   public boolean animates() {
      return !this.settled(System.nanoTime());
   }

   @Override
   protected int pageDepth() {
      return switch (this.page) {
         case MAIN -> 0;
         case CROP, DEVICES, TEST, DIAGNOSTICS, RELAY -> 2;
         default -> 1;
      };
   }

   public int testSuppressionRowY() {
      return this.suppressionRowY;
   }

   public int testMicrophoneRowY() {
      return this.microphoneTestRowY;
   }

   @Override
   protected Object pageKey() {
      return this.page;
   }

   @Override
   public boolean back() {
      this.relayField.focused = false;
      Sounds.stop(this.preview);
      this.preview = null;
      if (this.page == Page.DEVICES || this.page == Page.TEST || this.page == Page.DIAGNOSTICS) {
         this.stopTest();
         this.scan++;
         this.devices = null;
         this.page = Page.VOICE;
         this.scroll = this.scrollTarget = 0;
         return true;
      }
      if (this.page == SettingsApp.Page.CROP) {
         this.page = SettingsApp.Page.WALLPAPER;
         return true;
      } else if (this.page == Page.RELAY) {
         this.page = Page.DEVELOPER;
         return true;
      } else if (this.page != SettingsApp.Page.MAIN) {
         this.page = SettingsApp.Page.MAIN;
         this.scroll = this.scrollTarget = 0.0F;
         return true;
      } else {
         return false;
      }
   }

   @Override
   protected void press(double x, double y) {
      if (this.page == SettingsApp.Page.RELAY) {
         this.relayField.click(x, y);
      }
   }

   @Override
   public boolean keyPressed(int key, int mods) {
      return this.relayField.key(key, mods);
   }

   @Override
   public boolean charTyped(char c) {
      return this.relayField.chr(c);
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      g.fill(0, 0, G.W, G.H, Theme.bg2());
      switch (this.page) {
         case MAIN:
            this.drawMain(g);
            break;
         case PERFORMANCE:
            this.drawPerformance(g);
            break;
         case PLACEMENT:
            this.drawPlacement(g);
            break;
         case DEVICES:
            this.drawDevices(g);
            break;
         case TEST:
            this.drawTest(g);
            break;
         case DIAGNOSTICS:
            this.drawDiagnostics(g);
            break;
         case VOICE:
            this.drawVoice(g);
            break;
         case DEVELOPER:
            this.drawDeveloper(g);
            break;
         case RELAY:
            this.drawRelay(g);
            break;
         case WALLPAPER:
            this.drawWallpaper(g);
            break;
         case CASE:
            this.drawCase(g);
            break;
         case RINGTONE:
            this.drawRingtone(g);
            break;
         case CROP:
            this.drawCrop(g);
      }
   }

   private void group(G g, int rows) {
      g.round(10, this.y, G.W - 20, rows * 22, 8, Theme.card());
   }

   private void row(G g, int i, int rows, String icon, int iconBg, String label, String value, Runnable r) {
      int ry = this.y + i * 22;
      if (!visible(ry, 22)) return;
      g.round(16, ry + 4, 14, 14, 3, iconBg);
      if (icon != null) {
         g.image(Ids.of("textures/ui/" + icon + ".png"), 18.0F, ry + 6, 10.0F, 10.0F, 64, 64);
      }

      g.text(label, 36.0F, ry + 7, Theme.text(), 0.7F);
      if (value != null) {
         g.right(g.ellipsize(value, 60, 0.6F) + "  >", G.W - 16, ry + 8, Theme.sub(), 0.6F);
      }

      if (i < rows - 1) {
         g.hline(36, ry + 21, G.W - 46, Theme.line());
      }

      if (r != null) {
         this.listHit(10, ry, G.W - 20, 22, r);
      }
   }

   private void toggleRow(G g, int i, int rows, String icon, int iconBg, String label, Supplier<Boolean> get, Consumer<Boolean> set) {
      this.row(g, i, rows, icon, iconBg, label, null, () -> {
         set.accept(!get.get());
         Settings.get().save();
         Sounds.play(Sounds.TOGGLE);
      });
      int ry = this.y + i * 22;
      if (!visible(ry, 22)) return;
      boolean on = get.get();
      float a = this.knobs.getOrDefault(label, on ? 1.0F : 0.0F);
      a += ((on ? 1.0F : 0.0F) - a) * 0.3F;
      if (Math.abs((on ? 1.0F : 0.0F) - a) < 0.01F) {
         a = on ? 1.0F : 0.0F;
      }

      this.knobs.put(label, a);
      g.round(G.W - 40, ry + 5, 24, 13, 7, Theme.line());
      if (a > 0.0F) {
         g.round(G.W - 40, ry + 5, 24, 13, 7, (int)(a * 255.0F) << 24 | 3199320);
      }

      g.circle(Math.round(G.W - 34 + 12.0F * a), ry + 11, 5, -1);
   }

   private void stepRow(G g, int i, int rows, String icon, int iconBg, String label, String value, Runnable minus, Runnable plus) {
      this.row(g, i, rows, icon, iconBg, label, null, null);
      int ry = this.y + i * 22;
      if (!visible(ry, 22)) return;
      g.round(G.W - 70, ry + 4, 14, 14, 4, Theme.field());
      g.center("-", G.W - 63, ry + 7, -16087809, 0.8F);
      g.center(value, G.W - 43, ry + 8, Theme.sub(), 0.6F);
      g.round(G.W - 30, ry + 4, 14, 14, 4, Theme.field());
      g.center("+", G.W - 23, ry + 7, -16087809, 0.8F);
      this.listHit(G.W - 72, ry, 18, 22, () -> {
         minus.run();
         Settings.get().save();
      });
      this.listHit(G.W - 32, ry, 18, 22, () -> {
         plus.run();
         Settings.get().save();
      });
   }

   private void drawMain(G g) {
      Settings s = Settings.get();
      this.viewTop = 48;
      this.viewBottom = G.H - 6;
      this.y = this.viewTop + 6 - (int)this.scroll;
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      User user = Minecraft.getInstance().getUser();
      g.round(10, this.y, G.W - 20, 38, 8, Theme.card());
      g.face(user.getProfileId(), user.getName(), 16, this.y + 5, 28);
      g.text(user.getName(), 50.0F, this.y + 9, Theme.text(), 0.85F);
      RelayClient rc = RelayClient.get();
      g.text(g.ellipsize(rc.stateText(), G.W - 70, 0.55F), 50.0F, this.y + 21, rc.connected() ? -13577896 : -50384, 0.55F);
      this.y += 46;
      this.group(g, 3);
      this.toggleRow(g, 0, 3, "wifi", -16087809, "Local only", () -> s.offlineMode, this::localOnly);
      this.toggleRow(g, 1, 3, "globe", -13318311, "Share my server", () -> s.shareServer, v -> {
         if (v && s.offlineMode) {
            dev.phonemod.phone.Phone.get().notify("Settings", "Disable Local only first.", null, "settings", null);
            return;
         }
         s.shareServer = v;
         if (!v) {
            s.shareScreen = false;
            RelayClient.get().setStatus(null);
         }
      });
      this.toggleRow(g, 2, 3, "wallpaper", -16087809, "Nearby public screen", () -> s.shareScreen, v -> {
         if (v && (s.offlineMode || !s.shareServer)) {
            dev.phonemod.phone.Phone.get().notify("Settings", "Enable Share my server first.", null, "settings", null);
         } else {
            s.shareScreen = v;
         }
      });
      this.y += 76;
      this.group(g, 4);
      this.row(g, 0, 4, "wallpaper", -13455898, "Wallpaper", null, () -> {
         this.page = SettingsApp.Page.WALLPAPER;
         this.lockTarget = false;
         this.scroll = this.scrollTarget = 0.0F;
      });
      this.row(g, 1, 4, "case", PhoneModCase(s), "Phone Case", null, () -> {
         this.page = SettingsApp.Page.CASE;
         this.scroll = this.scrollTarget = 0.0F;
      });
      this.toggleRow(g, 2, 4, "moon", -10987818, "Dark Mode", () -> s.darkMode, v -> s.darkMode = v);
      this.toggleRow(g, 3, 4, "clock", -7434605, "24-Hour Time", () -> s.use24h, v -> s.use24h = v);
      this.y += 98;
      this.group(g, 4);
      this.toggleRow(g, 0, 4, "lock", -7434605, "Lock Screen", () -> s.lockScreen, v -> s.lockScreen = v);
      this.toggleRow(g, 1, 4, "hand", -27392, "Hold in right hand", () -> s.rightHand, v -> s.rightHand = v);
      this.toggleRow(g, 2, 4, "globe", -13318311, "Block YouTube ads", () -> s.blockYouTubeAds, v -> s.blockYouTubeAds = v);
      this.row(g, 3, 4, "size", -27392, "Size & Position", "", () -> {
         this.page = Page.PLACEMENT;
         this.scroll = this.scrollTarget = 0;
      });
      this.y += 98;
      this.group(g, 8);
      this.toggleRow(g, 0, 8, "bell", -50384, "Notify when put away", () -> s.notifyWhenAway, v -> s.notifyWhenAway = v);
      this.toggleRow(g, 1, 8, "sound", -53931, "Sounds", () -> s.sounds, v -> s.sounds = v);
      this.toggleRow(g, 3, 8, "sound", -7434605, "Keyboard Clicks", () -> s.keyClicks, v -> s.keyClicks = v);
      this.row(g, 4, 8, "bell", -53931, "Ringtone", Sounds.ringtoneName(s.ringtone), () -> {
         this.page = SettingsApp.Page.RINGTONE;
         this.scroll = this.scrollTarget = 0.0F;
      });

      this.row(g, 5, 8, "moon", -10593050, "Do Not Disturb", switch (s.dnd) {
         case 1 -> "Muffled";
         case 2 -> "Silent";
         default -> "Off";
      }, () -> {
         s.dnd = (s.dnd + 1) % 3;
         Settings.get().save();
         Sounds.play(Sounds.TOGGLE);
      });
      this.toggleRow(g, 6, 8, "bell", -27392, "Put Away When Hit", () -> s.putAwayWhenHit, v -> s.putAwayWhenHit = v);
      this.stepRow(
         g,
         2,
         8,
         "speaker",
         -13318311,
         "Call Volume",
         Math.round(s.callVolume * 100.0F) + "%",
         () -> s.callVolume = Math.max(0.2F, s.callVolume - 0.1F),
         () -> s.callVolume = Math.min(3.0F, s.callVolume + 0.1F)
      );
      this.row(g, 7, 8, "camera", -7434605, "Camera Quality", CAMERA_QUALITY[s.camQ()], () -> {
         s.cameraQuality = (s.camQ() + 2) % 3;
         Settings.get().save();
         Sounds.play(Sounds.TOGGLE);
      });
      this.y += 186;
      this.group(g, 6);
      this.toggleRow(g, 0, 6, "camera", -7434605, "Camera Grid", () -> s.cameraGrid, v -> s.cameraGrid = v);
      this.toggleRow(g, 1, 6, "camera", -7434605, "Shutter Sound", () -> s.cameraSounds, v -> s.cameraSounds = v);
      this.toggleRow(g, 2, 6, "msg_mic", -50384, "Record Audio", () -> s.videoAudio, v -> s.videoAudio = v);
      this.row(g, 3, 6, "camera", -7434605, "Video Quality", CAMERA_QUALITY[Math.clamp(s.videoPreset, 0, 2)], () -> {
         s.videoPreset = (Math.clamp(s.videoPreset, 0, 2) + 1) % 3;
         s.save();
      });
      this.row(g, 4, 6, "camera", -7434605, "Rear Zoom", switch (s.cameraZoom) {
         case 0 -> "0.5x";
         case 2 -> "2x";
         case 3 -> "3x";
         default -> "1x";
      }, () -> {
         s.cameraZoom = (Math.clamp(s.cameraZoom, 0, 3) + 1) % 4;
         s.save();
      });
      this.toggleRow(g, 5, 6, "camera", -7434605, "Safe Camera", () -> s.cameraCompatibility, v -> s.cameraCompatibility = v);
      this.y += 142;
      this.group(g, 1);
      this.row(g, 0, 1, "size", -16087809, "Performance", s.profile.label, this::openPerformance);
      this.y += 32;
      this.group(g, 1);
      this.row(g, 0, 1, "msg_mic", -50384, "Microphone", s.allowMic ? "On" : "Off", () -> {
         this.page = Page.VOICE;
         this.scroll = this.scrollTarget = 0;
      });
      this.y += 32;
      this.group(g, 1);
      this.row(g, 0, 1, "lock", -7434605, "Developer Options", "", () -> {
         this.page = Page.DEVELOPER;
         this.scroll = this.scrollTarget = 0;
      });
      this.y += 32;
      g.text("Take out / put away: " + PhoneMod.PHONE_KEY.getTranslatedKeyMessage().getString(), 16.0F, this.y, Theme.sub(), 0.55F);
      g.text("Use phone (cursor): " + PhoneMod.USE_KEY.getTranslatedKeyMessage().getString(), 16.0F, this.y + 9, Theme.sub(), 0.55F);
      g.text("Mouse without raising: " + PhoneMod.CURSOR_KEY.getTranslatedKeyMessage().getString(), 16.0F, this.y + 18, Theme.sub(), 0.55F);
      g.text("Back: Backspace or right-click.  Home: H", 16.0F, this.y + 27, Theme.sub(), 0.55F);
      g.text(
         "NoxPhone+  ·  Original by noxcoded",
         16.0F,
         this.y + 36,
         Theme.sub(),
         0.55F
      );
      this.y += 49;
      this.contentHeight = this.y + (int)this.scroll - this.viewTop;
      g.unclip();
      g.fill(0, 0, G.W, this.viewTop, Theme.bg2());
      g.text("Settings", 12.0F, 24.0F, Theme.text(), 1.6F);
   }

   @Override
   public void onClose() {
      this.stopTest();
      Sounds.stop(this.preview);
      this.preview = null;
   }

   private static final Profile[] PROFILES = Profile.values();

   public void openPerformance() {
      this.stopTest();
      this.page = Page.PERFORMANCE;
      this.scroll = this.scrollTarget = 0;
   }

   private void drawPerformance(G g) {
      this.bar(g, "Performance", "Settings", null);
      Settings s = Settings.get();
      this.viewTop = 48;
      this.contentHeight = 0;
      this.y = 54;
      this.group(g, PROFILES.length);
      for (Profile profile : PROFILES) {
         int index = profile.ordinal();
         int top = this.y + index * 22;
         g.text(profile.label, 18, top + 7, Theme.text(), 0.7F);
         if (s.profile == profile) g.right("✓", G.W - 18, top + 6, -16087809, 0.85F);
         if (index + 1 < PROFILES.length) g.hline(18, top + 21, G.W - 36, Theme.line());
         this.hit(10, top, G.W - 20, 22, () -> {
            if (s.profile != profile) {
               s.profile = profile;
               s.save();
            }
         });
      }
      this.y += PROFILES.length * 22 + 10;
      if (s.profile == Profile.CUSTOM) {
         this.group(g, 2);
         this.stepRow(g, 0, 2, "size", -16087809, "Max pixels", Integer.toString(s.phoneResolution),
            () -> s.phoneResolution = Math.max(760, s.phoneResolution - 190),
            () -> s.phoneResolution = Math.min(2280, s.phoneResolution + 190));
         this.stepRow(g, 1, 2, "clock", -7434605, "Max FPS", Integer.toString(s.phoneRefresh),
            () -> s.phoneRefresh = Math.max(15, s.phoneRefresh - 15),
            () -> s.phoneRefresh = Math.min(120, s.phoneRefresh + 15));
         this.y += 52;
      }
      Profile active = Shaders.profile(s);
      int fps = s.refresh(active);
      //? if >=26.2 {
      /*int pixels = s.resolution(active, Minecraft.getInstance().gameRenderer.mainRenderTarget().height);
      *///?} else {
      int pixels = s.resolution(active, Minecraft.getInstance().getMainRenderTarget().height);
      //?}
      this.group(g, 4);
      this.detail(g, "Game backend", Shaders.backend());
      this.detail(g, "Active profile", active.label);
      this.detail(g, "Phone limit", pixels + " px · " + (fps == 0 ? "Uncapped" : fps + " FPS"));
      this.detail(g, "Fallback", Shaders.fallback());
      this.y += 7;
      g.text("Installed optimization mods", 16, this.y, Theme.text(), 0.65F);
      this.y += 11;
      for (String line : g.wrap(Shaders.MODS, G.W - 32, 0.6F)) {
         g.text(line, 16, this.y, Theme.sub(), 0.6F);
         this.y += 9;
      }
   }

   private void drawPlacement(G g) {
      this.bar(g, "Placement", "Settings", null);
      Settings s = Settings.get();
      this.contentHeight = 0;
      g.text("FOCUSED", 16, 54, Theme.sub(), 0.6F);
      this.y = 66;
      this.group(g, 3);
      this.stepRow(g, 0, 3, "size", -27392, "Size", s.focusSize + "%",
         () -> s.focusSize = Math.max(55, s.focusSize - 5), () -> s.focusSize = Math.min(100, s.focusSize + 5));
      this.offsetRow(g, 1, "Horizontal", s.focusX, v -> s.focusX = v);
      this.offsetRow(g, 2, "Vertical", s.focusY, v -> s.focusY = v);
      g.text("HELD", 16, 146, Theme.sub(), 0.6F);
      this.y = 158;
      this.group(g, 3);
      this.stepRow(g, 0, 3, "size", -27392, "Size", Math.round(s.heldSize * 100) + "%",
         () -> s.heldSize = Math.max(0.6F, s.heldSize - 0.1F), () -> s.heldSize = Math.min(1.6F, s.heldSize + 0.1F));
      this.offsetRow(g, 1, "Horizontal", s.heldX, v -> s.heldX = v);
      this.offsetRow(g, 2, "Vertical", s.heldY, v -> s.heldY = v);
      this.y = 232;
      this.group(g, 1);
      this.toggleRow(g, 0, 1, "size", -27392, "Tablet", () -> s.tablet, value -> s.tablet = value);
      int top = 262;
      for (String line : g.wrap("Use + to move right or down. Reduce the size for more room to move above the hotbar.", G.W - 32, 0.6F)) {
         g.text(line, 16, top, Theme.sub(), 0.6F);
         top += 9;
      }
      this.button(g, "Reset placement", 10, top + 10, G.W - 20, 22, Theme.card(), -16087809, () -> {
         s.heldSize = 1;
         s.focusSize = 95;
         s.heldX = s.heldY = s.focusX = s.focusY = 0;
         s.save();
      });
   }

   private void offsetRow(G g, int i, String title, int value, Consumer<Integer> update) {
      this.stepRow(g, i, 3, "hand", -16087809, title, Integer.toString(value),
         () -> update.accept(Math.max(-100, value - 10)), () -> update.accept(Math.min(100, value + 10)));
   }

   private void drawVoice(G g) {
      this.bar(g, "Microphone", "Settings", null);
      this.contentHeight = 0;
      Settings s = Settings.get();
      this.viewTop = 48;
      this.viewBottom = G.H - 6;
      this.y = 54 - (int)this.scroll;
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      this.group(g, 1);
      this.toggleRow(g, 0, 1, "msg_mic", -50384, "Allow microphone", () -> s.allowMic, v -> s.allowMic = v);
      this.y += 28;
      g.text("Accepted calls, voice notes and video.", 14, this.y, Theme.sub(), 0.55F);
      this.y += 15;
      this.group(g, 3);
      this.row(g, 0, 3, "msg_mic", -16087809, "Source", switch (s.micSource) {
         case AUTO -> "Automatic";
         case INDEPENDENT -> "Independent";
         case SIMPLE_VC -> "Simple VC";
      }, () -> {
         s.micSource = Settings.MicSource.values()[(s.micSource.ordinal() + 1) % 3];
         s.save();
      });
      this.row(g, 1, 3, "sound", -13318311, "Calls", switch (s.talkMode) {
         case OPEN -> "Open mic";
         case PUSH_TO_TALK -> "Push to talk";
         case VOICE -> "Voice activated";
      }, () -> {
         s.talkMode = Settings.TalkMode.values()[(s.talkMode.ordinal() + 1) % 3];
         s.save();
      });
      this.stepRow(g, 2, 3, "sound", -7434605, "Gain", s.micGain + "%",
         () -> s.micGain = Math.max(10, s.micGain - 10), () -> s.micGain = Math.min(300, s.micGain + 10));
      this.y += 72;
      String hint = s.talkMode == Settings.TalkMode.PUSH_TO_TALK
         ? (PhoneMod.TALK_KEY.isUnbound() ? "Bind Push to talk in Controls." : "Hold " + PhoneMod.TALK_KEY.getTranslatedKeyMessage().getString() + " to talk.")
         : "Choose an input and output below.";
      g.text(g.ellipsize(hint, G.W - 28, 0.55F), 14, this.y, Theme.sub(), 0.55F);
      this.y += 14;
      this.group(g, 2);
      this.row(g, 0, 2, "msg_mic", -50384, "Input", s.micSource == Settings.MicSource.SIMPLE_VC
         ? "Simple VC" : s.inputDevice.isEmpty() ? "Default" : s.inputDevice,
         s.micSource == Settings.MicSource.SIMPLE_VC ? null : () -> this.scanDevices(false));
      this.row(g, 1, 2, "speaker", -16087809, "Output", s.outputDevice.isEmpty() ? "Default" : s.outputDevice,
         () -> this.scanDevices(true));
      this.y += 50;
      String info = switch (s.micSource) {
         case AUTO -> s.inputDevice.isEmpty() ? "Uses the default mic first. Falls back to Simple VC if available." : "Only your selected mic will be used.";
         case INDEPENDENT -> "Uses your input directly, even without server voice chat.";
         case SIMPLE_VC -> "Uses audio provided by Simple Voice Chat. Its talk controls apply.";
      };
      if ((s.suppressionMode() == Settings.Suppression.PERFORMANCE
            || s.suppressionMode() == Settings.Suppression.QUALITY
            || s.suppressionMode() == Settings.Suppression.MAXIMUM)
            && s.micSource != Settings.MicSource.SIMPLE_VC) {
         int gate = Math.clamp(s.speechGate, 0, 5);
         if (s.suppressionMode() == Settings.Suppression.PERFORMANCE) {
            this.group(g, 1);
            this.stepRow(g, 0, 1, "msg_mic", -13318311, "Speech gate", gate == 0 ? "Off" : Integer.toString(gate),
               () -> s.speechGate = Math.max(0, gate - 1), () -> s.speechGate = Math.min(5, gate + 1));
            this.y += 32;
         } else if (s.suppressionMode() == Settings.Suppression.MAXIMUM) {
            this.group(g, 2);
            this.stepRow(g, 0, 2, "msg_mic", -13318311, "Speech gate", gate == 0 ? "Off" : Integer.toString(gate),
               () -> s.speechGate = Math.max(0, gate - 1), () -> s.speechGate = Math.min(5, gate + 1));
            int limit = Math.clamp(s.deepFilterLimit, 6, 100);
            this.stepRow(g, 1, 2, "sound", -16087809, "Attenuation", limit + " dB",
               () -> s.deepFilterLimit = Math.max(6, limit - 6),
               () -> s.deepFilterLimit = Math.min(100, limit + 6));
            this.y += 54;
         } else {
            int limit = Math.clamp(s.deepFilterLimit, 6, 100);
            this.group(g, 1);
            this.stepRow(g, 0, 1, "sound", -16087809, "Attenuation", limit + " dB",
               () -> s.deepFilterLimit = Math.max(6, limit - 6),
               () -> s.deepFilterLimit = Math.min(100, limit + 6));
            this.y += 32;
         }
         for (String line : g.wrap(info, G.W - 28, 0.55F)) {
            g.text(line, 14, this.y, Theme.sub(), 0.55F);
            this.y += 9;
         }
         this.y += 6;
      } else {
         for (String line : g.wrap(info, G.W - 28, 0.55F)) {
            g.text(line, 14, this.y, Theme.sub(), 0.55F);
            this.y += 9;
         }
         this.y += 6;
      }
      this.suppressionRowY = this.y + 11;
      this.group(g, 2);
      this.row(g, 0, 2, "sound", -16087809, "Suppression", s.suppressionMode().label, () -> {
         if (!s.noiseSuppression) {
            s.noiseSuppression = true;
            s.advancedSuppression = s.deepFilterSuppression = s.maximumSuppression = false;
         } else if (!s.advancedSuppression) {
            s.advancedSuppression = true;
         } else if (!s.deepFilterSuppression) {
            s.deepFilterSuppression = true;
            s.maximumSuppression = false;
         } else if (!s.maximumSuppression) {
            s.maximumSuppression = true;
         } else {
            s.noiseSuppression = false;
            s.advancedSuppression = false;
            s.deepFilterSuppression = false;
            s.maximumSuppression = false;
         }
         s.save();
      });
      this.toggleRow(g, 1, 2, "msg_mic", -13318311, "Automatic gain", () -> s.autoGain, v -> s.autoGain = v);
      this.y += 52;
      this.group(g, 3);
      this.microphoneTestRowY = this.y + 11;
      this.row(g, 0, 3, "msg_mic", -50384, "Test microphone", "", () -> {
         this.page = Page.TEST;
         this.test = new MicTest(s, SettingsApp::canTest);
      });
      this.row(g, 1, 3, "speaker", -7434605, "Audio diagnostics", "", () -> this.page = Page.DIAGNOSTICS);
      this.toggleRow(g, 2, 3, "wifi", -16087809, "UDP next login", () -> s.callUdp, v -> s.callUdp = v);
      this.y += 74;
      this.contentHeight = this.y + (int)this.scroll - this.viewTop + 10;
      g.unclip();
   }

   private static boolean canTest() {
      return !CallManager.get().busy() && !VoiceNotes.recording() && !Video.recording();
   }

   public static int voiceControlRows(Settings s) {
      if (s.micSource == Settings.MicSource.SIMPLE_VC) return 0;
      return switch (s.suppressionMode()) {
         case MAXIMUM -> 2;
         case PERFORMANCE, QUALITY -> 1;
         default -> 0;
      };
   }

   public void stopTest() {
      if (this.page == Page.TEST) this.page = Page.VOICE;
      if (this.test != null) {
         this.test.close();
         this.test = null;
      }
   }

   @Override
   public void tick() {
      if (this.page == Page.TEST) {
         Minecraft mc = Minecraft.getInstance();
         //? if >=26.2 {
         /*if (!mc.isWindowActive() || !(mc.gui.screen() instanceof PhoneScreen) || !canTest()) {
         *///?} else {
         if (!mc.isWindowActive() || !(mc.screen instanceof PhoneScreen) || !canTest()) {
         //?}
            this.stopTest();
            this.page = Page.VOICE;
         }
      }
   }

   private void scanDevices(boolean output) {
      this.output = output;
      this.page = Page.DEVICES;
      this.scroll = this.scrollTarget = 0;
      this.devices = null;
      int id = ++this.scan;
      Thread.startVirtualThread(() -> {
         List<String> found;
         try {
            found = Microphone.devices(!output);
         } catch (RuntimeException unavailable) {
            found = List.of("");
         }
         if (this.scan == id) this.devices = found;
      });
   }

   private void drawDevices(G g) {
      Settings s = Settings.get();
      String current = this.output ? s.outputDevice : s.inputDevice;
      this.bar(g, this.output ? "Output" : "Input", "Mic", null);
      this.button(g, "Refresh", G.W - 49, 20, 44, 16, Theme.card(), -16087809, () -> this.scanDevices(this.output));
      List<String> names = this.devices;
      if (names == null) {
         g.center("Checking devices…", G.W / 2F, 65, Theme.sub(), 0.7F);
         return;
      }
      this.viewTop = 48;
      this.viewBottom = G.H - 12;
      this.y = this.viewTop + 4 - (int)this.scroll;
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      for (String name : names) {
         boolean selected = current.equals(name);
         List<String> lines = g.wrap(name.isEmpty() ? "System default" : name, G.W - 58, 0.65F);
         int height = 19 + lines.size() * 10;
         g.round(10, this.y, G.W - 20, height, 8, Theme.card());
         int top = this.y + 10;
         for (String line : lines) {
            g.text(line, 18, top, Theme.text(), 0.65F);
            top += 10;
         }
         if (selected) g.right("✓", G.W - 19, this.y + 9, -16087809, 0.85F);
         int start = Math.max(this.viewTop, this.y);
         int end = Math.min(this.viewBottom, this.y + height);
         if (end > start) this.hit(10, start, G.W - 20, end - start, () -> {
            if (this.output) s.outputDevice = name;
            else s.inputDevice = name;
            s.save();
            this.back();
         });
         this.y += height + 5;
      }
      if (!names.contains(current)) {
         g.text(g.ellipsize("Unavailable · " + current, G.W - 30, 0.6F), 15, this.y + 6, -50384, 0.6F);
         this.y += 15;
      }
      g.text("48 kHz · 16-bit mono", 15, this.y + 6, Theme.sub(), 0.6F);
      this.contentHeight = this.y + (int)this.scroll - this.viewTop + 24;
      g.unclip();
   }

   private void drawTest(G g) {
      this.bar(g, "Mic test", "Mic", null);
      MicTest t = this.test;
      if (t == null) return;
      this.y = 54;
      this.group(g, 3);
      for (int row = 0; row < 2; row++) {
         int y = 62 + row * 18;
         g.text(row == 0 ? "Original" : "Filtered", 18, y, Theme.text(), 0.65F);
         float level = row == 0 ? t.inputLevel() : t.level();
         for (int i = 0; i < 17; i++) {
            int color = i < 13 ? -13318311 : i < 16 ? 0xFFFF9F0A : -50384;
            g.round(60 + i * 6, y, 4, 9, 2, level * 17 > i ? color : Theme.field());
         }
      }
      g.text(g.ellipsize(t.status(), G.W - 36, 0.62F), 18, 102, Theme.sub(), 0.62F);
      MicTest.Mode mode = t.mode();
      boolean allowed = t.canStart();
      this.y = 130;
      this.group(g, 2);
      this.testRow(g, 0, "Level meter", MicTest.Mode.METER, allowed);
      this.testRow(g, 1, "Listen live", MicTest.Mode.MONITOR, allowed);
      this.y += 51;
      for (String line : g.wrap("Use headphones for live playback. Start with low volume.", G.W - 32, 0.6F)) {
         g.text(line, 16, this.y, Theme.sub(), 0.6F);
         this.y += 9;
      }
      this.y += 8;
      this.group(g, 3);
      this.testRow(g, 0, "Record 5 sec", MicTest.Mode.RECORD, allowed);
      this.testRow(g, 1, t.playbackLabel(), MicTest.Mode.PLAY, allowed && t.recordedMs() > 0);
      this.testRow(g, 2, "Original Audio", MicTest.Mode.ORIGINAL, allowed && t.recordedMs() > 0);
      this.y += 74;
      if (t.recordedMs() > 0) {
         int ms = t.recordedMs();
         g.text((mode == MicTest.Mode.RECORD ? "Recording " : "Clip · ") + ms / 1000 + "." + ms / 100 % 10 + " s",
            16, this.y, mode == MicTest.Mode.RECORD ? -50384 : Theme.text(), 0.7F);
         this.y += 14;
      }
      for (String line : g.wrap("Tests stay on this device. Leaving deletes the clip. Simple VC may still broadcast through its own controls.", G.W - 32, 0.6F)) {
         g.text(line, 16, this.y, Theme.sub(), 0.6F);
         this.y += 9;
      }
   }

   private void testRow(G g, int i, String label, MicTest.Mode mode, boolean allowed) {
      MicTest t = this.test;
      boolean on = t.mode() == mode;
      boolean enabled = allowed;
      int y = this.y + i * 22;
      g.text(label, 18, y + 7, on || enabled ? Theme.text() : Theme.sub(), mode == MicTest.Mode.PLAY ? 0.6F : 0.7F);
      g.right(on ? "Stop" : (mode == MicTest.Mode.PLAY || mode == MicTest.Mode.ORIGINAL) ? "Play" : "Start", G.W - 18, y + 7,
         on ? -50384 : enabled ? -16087809 : Theme.sub(), 0.7F);
      if (i == 0 || mode == MicTest.Mode.PLAY) g.hline(18, y + 21, G.W - 36, Theme.line());
      if (on || enabled) this.hit(10, y, G.W - 20, 22, () -> {
         if (on) t.stop();
         else t.start(mode);
      });
   }

   private void drawDiagnostics(G g) {
      this.bar(g, "Audio", "Mic", null);
      CallManager cm = CallManager.get();
      RelayClient relay = RelayClient.get();
      Settings s = Settings.get();
      this.y = 54;
      this.group(g, 7);
      int rtt = relay.roundTripMs();
      this.detail(g, "Relay", relay.state().name().toLowerCase(Locale.ROOT).replace('_', ' '));
      this.detail(g, "Relay RTT", rtt < 0 ? "—" : rtt + " ms");
      this.detail(g, "Call", cm.state().name().toLowerCase(Locale.ROOT));
      this.detail(g, "Mic", cm.micStatus());
      this.detail(g, "Suppression", cm.suppressionEngine());
      this.detail(g, "Send codec", relay.udpReady() ? "Opus 48k · UDP" : "Opus 48k · TCP");
      this.detail(g, "Play queue", cm.inCall() ? cm.bufferedMs() + " ms" : "—");
      this.y += 10;
      this.group(g, 2);
      this.detail(g, "Input", s.micSource == Settings.MicSource.SIMPLE_VC ? "Simple VC" : s.inputDevice.isEmpty() ? "Default" : s.inputDevice);
      this.detail(g, "Output", s.outputDevice.isEmpty() ? "Default" : s.outputDevice);
      this.y += 12;
      for (String line : g.wrap("Round trip measures the relay ping. The play queue holds 20 ms frames. Neither measures the full delay between players.", G.W - 32, 0.6F)) {
         g.text(line, 16, this.y, Theme.sub(), 0.6F);
         this.y += 9;
      }
   }

   private void detail(G g, String label, String value) {
      g.text(label, 17, this.y + 7, Theme.text(), 0.64F);
      g.right(g.ellipsize(value == null ? "Starting…" : value, 86, 0.6F), G.W - 17, this.y + 7, Theme.sub(), 0.6F);
      this.y += 22;
   }

   private void drawRingtone(G g) {
      this.bar(g, "Ringtone", "Settings", () -> {
         Sounds.stop(this.preview);
         this.preview = null;
         this.page = SettingsApp.Page.MAIN;
         this.scroll = this.scrollTarget = 0.0F;
      });
      this.viewTop = 42;
      this.viewBottom = G.H - 6;
      int yy = this.viewTop + 8 - (int)this.scroll;
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      Settings s = Settings.get();
      g.text("YOUR RINGTONES", 16.0F, yy, Theme.sub(), 0.45F);
      yy += 10;
      List<Path> mine = CustomTones.list();
      int rows = mine.size() + 2;
      g.round(10, yy, G.W - 20, rows * 20, 10, Theme.card());

      for (int i = 0; i < mine.size(); i++) {
         int ry = yy + i * 20;
         String id = CustomTones.id(mine.get(i));
         boolean on = id.equals(s.ringtone);
         if (on) {
            g.text("✓", 18.0F, ry + 6, -16087809, 0.75F);
         }

         String err = CustomTones.error(id);
         g.text(g.ellipsize(CustomTones.name(id), G.W - 70, 0.68F), 30.0F, ry + (err != null ? 3 : 6), Theme.text(), 0.68F);
         if (err != null) {
            g.text(err, 30.0F, ry + 12, -50384, 0.42F);
         } else if (this.preview == Sounds.CUSTOM && on && Sounds.playing(this.preview)) {
            MusicApp.bars(g, G.W - 30, ry + 6, -16087809);
         }

         g.hline(30, ry + 19, G.W - 40, Theme.line());
         this.listHit(10, ry, G.W - 20, 20, () -> {
            s.ringtone = id;
            s.save();
            Sounds.stop(this.preview);
            this.preview = Sounds.startCustom(id, 0.8F);
         });
      }

      int ryx = yy + mine.size() * 20;
      g.text(FilePicker.busy() ? "Choosing..." : "Add a Sound File...", 30.0F, ryx + 6, -16087809, 0.68F);
      g.hline(30, ryx + 19, G.W - 40, Theme.line());
      this.listHit(10, ryx, G.W - 20, 20, this::importRingtone);
      ryx += 20;
      g.text("Open Ringtones Folder", 30.0F, ryx + 6, -16087809, 0.68F);
      this.listHit(10, ryx, G.W - 20, 20, () -> FilePicker.reveal(CustomTones.dir()));
      yy += rows * 20 + 4;

      for (String l : g.wrap(
         this.importMsg != null && System.currentTimeMillis() - this.importMsgAt < 6000L
            ? this.importMsg
            : "MP4, M4A, MP3, WAV or OGG. The first 40 seconds play, over and over. Players near you hear the phone's usual ringtone.",
         G.W - 32,
         0.42F
      )) {
         g.text(l, 16.0F, yy, Theme.sub(), 0.42F);
         yy += 7;
      }

      yy += 8;
      g.text("TAP TO HEAR IT. MUSIC DISCS PLAY FROM THE START.", 16.0F, yy, Theme.sub(), 0.45F);
      yy += 10;
      String[][] list = Sounds.RINGTONES;
      g.round(10, yy, G.W - 20, list.length * 20, 10, Theme.card());

      for (int i = 0; i < list.length; i++) {
         int y2 = yy + i * 20;
         String idx = list[i][0];
         boolean onx = idx.equals(s.ringtone);
         if (onx) {
            g.text("✓", 18.0F, y2 + 6, -16087809, 0.75F);
         }

         g.text(list[i][1], 30.0F, y2 + 6, Theme.text(), 0.68F);
         if (i < list.length - 1) {
            g.hline(30, y2 + 19, G.W - 40, Theme.line());
         }

         this.listHit(10, y2, G.W - 20, 20, () -> {
            s.ringtone = idx;
            s.save();
            Sounds.stop(this.preview);
            this.preview = Sounds.start(Sounds.ringtone(idx), 1.0F, 0.8F);
         });
      }

      g.unclip();
      this.contentHeight = yy + (int)this.scroll - this.viewTop + list.length * 20 + 10;
   }

   private void importRingtone() {
      FilePicker.open("Choose a ringtone", new String[]{"*.mp4", "*.m4a", "*.mp3", "*.wav", "*.ogg"}, "Sound (MP4, M4A, MP3, WAV, OGG)", p -> {
         try {
            Path to = CustomTones.dir().resolve(p.getFileName().toString());
            Files.copy(p, to, StandardCopyOption.REPLACE_EXISTING);
            String id = CustomTones.id(to);
            Settings.get().ringtone = id;
            Settings.get().save();
            Sounds.stop(this.preview);
            this.preview = Sounds.startCustom(id, 0.8F);
         } catch (Exception var4) {
            this.importMsg = "Couldn't copy that file.";
            this.importMsgAt = System.currentTimeMillis();
         }
      }, () -> {
         this.importMsg = "Couldn't open a file window. Put sound files in the ringtones folder instead.";
         this.importMsgAt = System.currentTimeMillis();
         FilePicker.reveal(CustomTones.dir());
      });
   }

   private static int PhoneModCase(Settings s) {
      return s.caseColor | 0xFF000000;
   }

   private void localOnly(boolean enabled) {
      Settings s = Settings.get();
      s.offlineMode = enabled;
      if (enabled) {
         s.shareServer = s.shareScreen = false;
         Settings.internet().cancel();
         dev.phonemod.phone.web.Web.closeExisting();
         var videos = dev.phonemod.phone.Phone.get().app("videos");
         if (videos != null) videos.onClose();
         CallManager.get().relayLost();
      }
      RelayClient.get().reconnect();
      dev.phonemod.phone.Phone.get().dirty();
   }

   /** Developer Options: where the phone's backend (the relay) is chosen. */
   private void drawDeveloper(G g) {
      this.bar(g, "Developer Options", "Settings", null);
      Settings s = Settings.get();
      this.viewTop = 48;
      this.viewBottom = G.H - 6;
      this.contentHeight = 0;
      this.y = 54;
      g.text("BACKEND", 16.0F, this.y, Theme.sub(), 0.55F);
      this.y += 10;
      this.group(g, 1);
      this.row(g, 0, 1, "wifi", -16087809, "Relay Address", Settings.relayName(s.relay), this::openRelay);
      this.y += 30;
      RelayClient rc = RelayClient.get();
      g.text(g.ellipsize(rc.stateText(), G.W - 32, 0.55F), 16.0F, this.y, rc.connected() ? -13577896 : Theme.sub(), 0.55F);
   }

   /** Opens the relay address editor; with no relay chosen yet it starts from the default (NoxPhone+) relay. */
   private void openRelay() {
      String current = Settings.get().relay;
      this.page = Page.RELAY;
      this.relayField.text = current == null || current.isBlank() ? Settings.defaultRelay() : current;
      this.relayField.focused = true;
      this.relayError = null;
   }

   private void drawRelay(G g) {
      this.bar(g, "Relay Address", "Developer", null);
      int y = 52;
      g.text("ADDRESS", 16.0F, y, Theme.sub(), 0.55F);
      this.relayField.render(g, 10, y + 9, G.W - 20, 18, 0.75F);
      this.button(g, "Save and connect", 10, y + 34, G.W - 20, 18, -16087809, -1, () -> {
         String address = this.relayField.text.trim();
         try {
            if (!address.isEmpty()) dev.phonemod.phone.net.RelayEndpoint.parse(address);
         } catch (IllegalArgumentException invalid) {
            relayError = "Use host:port or tls://host:port";
            return;
         }
         Settings settings = Settings.get();
         if (!address.equals(settings.relay)) {
            settings.relayRestartRequired = true;
            RelayClient.get().reconnect();
            CallManager.get().relayLost();
            settings.shareServer = settings.shareScreen = false;
            settings.relay = address;
         }
         localOnly(address.isEmpty());
         Settings.get().save();
         relayError = null;
         this.relayField.focused = false;
      });
      this.button(g, "Use default", 10, y + 56, G.W - 20, 18, Theme.field(), Theme.text(), () -> {
         this.relayField.text = Settings.defaultRelay();
         this.relayField.focused = true;
         relayError = null;
      });
      RelayClient rc = RelayClient.get();
      g.text(g.ellipsize(relayError == null ? rc.stateText() : relayError, G.W - 32, 0.6F), 16.0F, y + 81,
         relayError == null && rc.connected() ? -13577896 : Theme.sub(), 0.6F);
      int ty = y + 97;
      for (String l : g.wrap("The default is the NoxPhone+ relay, nox.ender.best. Enter another relay's address to use that one instead, for example relay.example.net. An address without tls:// tries a verified TLS connection first, and uses the unencrypted legacy connection only if that relay does not offer TLS. Local only disables phone network features. Address changes take effect after restarting Minecraft.", G.W - 32, 0.55F)) {
         g.text(l, 16.0F, ty, Theme.sub(), 0.55F);
         ty += 8;
      }
   }

   private void drawWallpaper(G g) {
      Settings s = Settings.get();
      this.viewTop = 64;
      this.viewBottom = G.H - 6;
      int cw = (G.W - 20 - 8) / 3;
      int ch = Math.round(cw * 2.1F);
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      int y = this.viewTop + 4 - (int)this.scroll;
      g.round(10, y, G.W - 20, 18, 8, -16087809);
      g.center(FilePicker.busy() ? "Choosing..." : "Import a Picture...", G.W / 2.0F, y + 5.5F, -1, 0.8F);
      if (y + 18 > this.viewTop) {
         this.listHit(10, y, G.W - 20, 18, this::importWallpaper);
      }

      y += 24;
      List<Path> mine = Wallpapers.custom();
      if (!mine.isEmpty()) {
         g.text("YOUR WALLPAPERS", 12.0F, y, Theme.sub(), 0.55F);
         y += 10;

         for (int i = 0; i < mine.size(); i++) {
            int x = 10 + i % 3 * (cw + 4);
            int yy = y + i / 3 * (ch + 4);
            Path f = mine.get(i);
            String ref = "f:" + f.getFileName();
            if (yy < this.viewBottom && yy + ch > this.viewTop) {
               Wallpapers.draw(g, ref, x, yy, cw, ch);
               if (ref.equals(this.current(s))) {
                  g.round(x + cw - 12, yy + 4, 8, 8, 4, -16087809);
               }

               this.listHit(x, yy, cw, ch, () -> this.set(s, ref));
               g.circle(x + 7, yy + 7, 5, -1442840576);
               g.center("×", x + 7, yy + 3.5F, -1, 0.6F);
               this.listHit(x, yy, 14, 14, () -> {
                  try {
                     Files.deleteIfExists(f);
                  } catch (Exception var4x) {
                  }

                  if (ref.equals(s.wallpaper)) {
                     s.wallpaper = "w:meadow";
                  }

                  if (ref.equals(s.lockWallpaper)) {
                     s.lockWallpaper = "same";
                  }

                  s.save();
               });
            }
         }

         y += (mine.size() + 2) / 3 * (ch + 4) + 4;
      }

      g.text("BUILT-IN", 12.0F, y, Theme.sub(), 0.55F);
      y += 10;
      List<String> ids = Wallpapers.BUILT_IN;

      for (int ix = 0; ix < ids.size(); ix++) {
         int x = 10 + ix % 3 * (cw + 4);
         int yy = y + ix / 3 * (ch + 14);
         String ref = "w:" + ids.get(ix);
         Wallpapers.draw(g, ref, x, yy, cw, ch);
         if (ref.equals(this.current(s))) {
            g.round(x + cw - 12, yy + 4, 8, 8, 4, -16087809);
         }

         g.center(Wallpapers.label(ids.get(ix)), x + cw / 2.0F, yy + ch + 3, Theme.sub(), 0.55F);
         this.listHit(x, yy, cw, ch, () -> this.set(s, ref));
      }

      y += (ids.size() + 2) / 3 * (ch + 14) + 4;
      List<Path> photos = Photos.images();
      g.text("YOUR PHOTOS", 12.0F, y, Theme.sub(), 0.55F);
      y += 10;
      if (photos.isEmpty()) {
         g.text("Take photos with the Camera app", 12.0F, y, Theme.sub(), 0.55F);
         y += 12;
      }

      for (int ix = 0; ix < photos.size(); ix++) {
         int x = 10 + ix % 3 * (cw + 4);
         int yy = y + ix / 3 * (ch + 4);
         if (yy <= this.viewBottom && yy + ch >= this.viewTop) {
            DynImage img = Images.file(photos.get(ix), 256);
            if (img != null) {
               g.cover(img.id, x, yy, cw, ch, img.width(), img.height());
            } else {
               g.fill(x, yy, cw, ch, Theme.line());
            }

            String ref = "p:" + photos.get(ix).getFileName();
            if (ref.equals(this.current(s))) {
               g.round(x + cw - 12, yy + 4, 8, 8, 4, -16087809);
            }

            this.listHit(x, yy, cw, ch, () -> this.set(s, ref));
         }
      }

      y += (photos.size() + 2) / 3 * (ch + 4);
      this.contentHeight = y + (int)this.scroll - this.viewTop + 10;
      g.unclip();
      this.bar(g, "Wallpaper", "Settings", null);
      if (this.importMsg != null && System.currentTimeMillis() - this.importMsgAt < 6000L) {
         g.round(10, G.H - 40, G.W - 20, 30, 8, -300147682);
         List<String> ls = g.wrap(this.importMsg, G.W - 36, 0.5F);

         for (int ixx = 0; ixx < ls.size() && ixx < 3; ixx++) {
            g.text(ls.get(ixx), 18.0F, G.H - 35 + ixx * 7, -1, 0.5F);
         }
      }

      g.fill(0, 41, G.W, 22, Theme.bg2());
      String[] tabs = new String[]{"Home Screen", "Lock Screen"};

      for (int ixx = 0; ixx < 2; ixx++) {
         boolean sel = ixx == 1 == this.lockTarget;
         int x = 10 + ixx * ((G.W - 20) / 2);
         g.round(x, 45, (G.W - 20) / 2 - 2, 14, 5, sel ? Theme.card() : Theme.bg2());
         g.center(tabs[ixx], x + (G.W - 20) / 4.0F, 48.5F, sel ? Theme.text() : Theme.sub(), 0.6F);
         boolean lt = ixx == 1;
         this.hit(x, 45, (G.W - 20) / 2, 14, () -> this.lockTarget = lt);
      }
   }

   private void importWallpaper() {
      FilePicker.open("Choose a wallpaper", new String[]{"*.png", "*.jpg", "*.jpeg"}, "Pictures (PNG, JPG)", p -> {
         this.cropSrc = p;
         this.zoom = this.zoomShown = 1.0F;
         this.fx = this.fy = this.fxShown = this.fyShown = 0.5F;
         this.page = SettingsApp.Page.CROP;
      }, () -> {
         this.importMsg = "Couldn't open a file window. Put pictures in the wallpapers folder instead.";
         this.importMsgAt = System.currentTimeMillis();
         FilePicker.reveal(Wallpapers.dir());
      });
   }

   private float[] cropRect(DynImage img, float z, float cx, float cy) {
      float w = img.width();
      float h = img.height();
      float a = 0.47368422F;
      float bw = w / h > a ? h * a : w;
      float bh = w / h > a ? h : w / a;
      bw /= z;
      bh /= z;
      float hx = bw / 2.0F / w;
      float hy = bh / 2.0F / h;
      cx = Math.max(hx, Math.min(1.0F - hx, cx));
      cy = Math.max(hy, Math.min(1.0F - hy, cy));
      return new float[]{cx - hx, cy - hy, cx + hx, cy + hy};
   }

   private void drawCrop(G g) {
      DynImage img = this.cropSrc == null ? null : Images.file(this.cropSrc, 1600);
      g.fill(0, 0, G.W, G.H, -16777216);
      this.boxH = G.H - 18 - 96;
      this.boxW = Math.round(this.boxH * 180 / 380.0F);
      this.boxX = (G.W - this.boxW) / 2;
      this.boxY = 42;
      if (img == null) {
         g.center("Loading...", G.W / 2.0F, G.H / 2.0F, -1426063361, 0.7F);
      } else {
         float[] r = this.cropRect(img, this.zoom, this.fx, this.fy);
         this.fx = (r[0] + r[2]) / 2.0F;
         this.fy = (r[1] + r[3]) / 2.0F;
         this.zoomShown = this.zoomShown + (this.zoom - this.zoomShown) * 0.35F;
         this.fxShown = this.fxShown + (this.fx - this.fxShown) * 0.45F;
         this.fyShown = this.fyShown + (this.fy - this.fyShown) * 0.45F;
         float[] rs = this.cropRect(img, this.zoomShown, this.fxShown, this.fyShown);
         g.imageUV(img.id, this.boxX, this.boxY, this.boxW, this.boxH, rs[0], rs[2], rs[1], rs[3]);
         g.roundCorners(this.boxX, this.boxY, this.boxW, this.boxH, 10.0F, -16777216);
         g.center(
            LocalDate.now().getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.getDefault()), G.W / 2.0F, this.boxY + this.boxH * 0.1F, -1711276033, 0.5F
         );
         g.clockText(PhoneRenderer.time(), G.W / 2.0F, this.boxY + this.boxH * 0.13F, -1711276033, 2.4F, Settings.get().lockFont);
         if (this.cropDrag) {
            for (int k = 1; k < 3; k++) {
               g.fill(this.boxX + this.boxW * k / 3, this.boxY, 1, this.boxH, 1157627903);
               g.fill(this.boxX, this.boxY + this.boxH * k / 3, this.boxW, 1, 1157627903);
            }
         }

         this.sliderX = 30;
         this.sliderW = G.W - 60;
         this.sliderY = this.boxY + this.boxH + 12;
         g.text("-", 18.0F, this.sliderY - 4, -1426063361, 0.8F);
         g.right("+", G.W - 18, this.sliderY - 4, -1426063361, 0.8F);
         g.round(this.sliderX, this.sliderY - 1, this.sliderW, 3, 1, -12040118);
         float f = (this.zoomShown - 1.0F) / 3.0F;
         g.round(this.sliderX, this.sliderY - 1, Math.max(3, Math.round(this.sliderW * f)), 3, 1, -1);
         g.circle(Math.round(this.sliderX + this.sliderW * f), this.sliderY, this.zoomDrag ? 6 : 5, -1);
         int by = this.sliderY + 12;
         int bw = (G.W - 28) / 3;
         String[] labels = new String[]{"Lock Screen", "Home Screen", "Both"};

         for (int i = 0; i < 3; i++) {
            int which = i;
            this.button(g, this.saving ? "..." : labels[i], 10 + i * (bw + 4), by, bw, 18, i == 2 ? -16087809 : -12961220, -1, () -> this.saveWallpaper(which));
         }

         g.fill(0, 0, G.W, 38, -16777216);
         g.text("Cancel", 10.0F, 23.0F, -1, 0.65F);
         this.hit(0, 18, 44, 20, () -> this.page = SettingsApp.Page.WALLPAPER);
         g.center("Move and Scale", G.W / 2.0F, 23.0F, -1, 0.7F);
      }
   }

   private void saveWallpaper(int which) {
      if (!this.saving && this.cropSrc != null) {
         DynImage img = Images.file(this.cropSrc, 1600);
         if (img != null) {
            float[] r = this.cropRect(img, this.zoom, this.fx, this.fy);
            Path src = this.cropSrc;
            this.saving = true;
            Images.WORKER.submit(() -> {
               try {
                  BufferedImage full = Images.decode(Files.readAllBytes(src));
                  int W = 1080;
                  int H = 2280;
                  BufferedImage out = new BufferedImage(W, H, 1);
                  Graphics2D g2 = out.createGraphics();
                  g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                  g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                  int sx0 = Math.round(r[0] * full.getWidth());
                  int sy0 = Math.round(r[1] * full.getHeight());
                  int sx1 = Math.round(r[2] * full.getWidth());
                  int sy1 = Math.round(r[3] * full.getHeight());
                  g2.drawImage(full, 0, 0, W, H, sx0, sy0, sx1, sy1, null);
                  g2.dispose();
                  String name = "wallpaper_" + System.currentTimeMillis() + ".png";
                  ImageIO.write(out, "png", Wallpapers.dir().resolve(name).toFile());
                  Minecraft.getInstance().execute(() -> {
                     Settings s = Settings.get();
                     String ref = "f:" + name;
                     if (which != 1) {
                        s.lockWallpaper = ref;
                     }

                     if (which != 0) {
                        s.wallpaper = ref;
                     }

                     if (which == 2) {
                        s.lockWallpaper = "same";
                     }

                     s.save();
                     this.saving = false;
                     this.page = SettingsApp.Page.WALLPAPER;
                     Sounds.play(Sounds.TAP, 1.2F, 0.4F);
                  });
               } catch (Exception var14) {
                  System.err.println("[phone] wallpaper: " + var14);
                  Minecraft.getInstance().execute(() -> {
                     this.saving = false;
                     this.importMsg = "That picture couldn't be read.";
                     this.importMsgAt = System.currentTimeMillis();
                     this.page = SettingsApp.Page.WALLPAPER;
                  });
               }
            });
         }
      }
   }

   @Override
   public boolean mouseClicked(double x, double y, int button) {
      this.lastInput = System.nanoTime();
      if (this.page == SettingsApp.Page.CROP && this.cropSrc != null) {
         if (G.in(x, y, this.boxX, this.boxY, this.boxW, this.boxH)) {
            this.cropDrag = true;
            this.dragX = x;
            this.dragY = y;
            this.dragFx = this.fx;
            this.dragFy = this.fy;
            return true;
         }

         if (G.in(x, y, this.sliderX - 8, this.sliderY - 7, this.sliderW + 16, 14)) {
            this.zoomDrag = true;
            this.zoomAt(x);
            return true;
         }
      }

      return super.mouseClicked(x, y, button);
   }

   @Override
   public boolean mouseDragged(double x, double y, double dx, double dy) {
      this.lastInput = System.nanoTime();
      if (this.cropDrag) {
         DynImage img = Images.file(this.cropSrc, 1600);
         if (img != null) {
            float[] r = this.cropRect(img, this.zoom, this.fx, this.fy);
            this.fx = this.dragFx - (float)(x - this.dragX) / this.boxW * (r[2] - r[0]);
            this.fy = this.dragFy - (float)(y - this.dragY) / this.boxH * (r[3] - r[1]);
            this.fxShown = this.fx;
            this.fyShown = this.fy;
         }

         return true;
      } else if (this.zoomDrag) {
         this.zoomAt(x);
         return true;
      } else {
         return super.mouseDragged(x, y, dx, dy);
      }
   }

   @Override
   public boolean mouseReleased(double x, double y, int button) {
      this.lastInput = System.nanoTime();
      if (!this.cropDrag && !this.zoomDrag) {
         return super.mouseReleased(x, y, button);
      } else {
         this.cropDrag = this.zoomDrag = false;
         return true;
      }
   }

   @Override
   public boolean mouseScrolled(double x, double y, double amount) {
      this.lastInput = System.nanoTime();
      if (this.page == SettingsApp.Page.CROP) {
         this.zoom = Math.max(1.0F, Math.min(4.0F, this.zoom + (float)amount * 0.25F));
         return true;
      } else {
         return super.mouseScrolled(x, y, amount);
      }
   }

   private void zoomAt(double x) {
      this.zoom = 1.0F + 3.0F * (float)Math.max(0.0, Math.min(1.0, (x - this.sliderX) / Math.max(1, this.sliderW)));
   }

   public void testCrop(Path p) {
      this.cropSrc = p;
      this.zoom = 1.3F;
      this.fx = 0.45F;
      this.fy = 0.5F;
      this.page = SettingsApp.Page.CROP;
   }

   public void testWallpaper(float sc) {
      this.page = SettingsApp.Page.WALLPAPER;
      this.lockTarget = false;
      this.scroll = this.scrollTarget = sc;
   }

   public void testRingtones() {
      this.page = SettingsApp.Page.RINGTONE;
      this.scroll = this.scrollTarget = 0.0F;
   }

   private String current(Settings s) {
      if (!this.lockTarget) {
         return s.wallpaper;
      } else {
         return "same".equals(s.lockWallpaper) ? s.wallpaper : s.lockWallpaper;
      }
   }

   private void set(Settings s, String ref) {
      if (this.lockTarget) {
         s.lockWallpaper = ref;
      } else {
         s.wallpaper = ref;
      }

      s.save();
   }

   private void drawCase(G g) {
      this.bar(g, "Phone Case", "Settings", null);
      Settings s = Settings.get();
      int y = 58;
      g.text("Pick a colour. Your phone updates right away.", 12.0F, y, Theme.sub(), 0.55F);
      y += 14;
      int size = 30;
      int gap = 12;

      for (int i = 0; i < CASE_COLORS.length; i++) {
         int x = 18 + i % 4 * (size + gap);
         int yy = y + i / 4 * (size + gap);
         boolean sel = (s.caseColor | 0xFF000000) == CASE_COLORS[i];
         if (sel) {
            g.circle(x + size / 2, yy + size / 2, size / 2 + 3, -16087809);
         }

         g.circle(x + size / 2, yy + size / 2, size / 2, CASE_COLORS[i]);
         int c = CASE_COLORS[i];
         this.hit(x, yy, size, size, () -> {
            s.caseColor = c;
            s.save();
         });
      }
   }

   private static enum Page {
      MAIN,
      DEVELOPER,
      RELAY,
      VOICE,
      DEVICES,
      PLACEMENT,
      PERFORMANCE,
      TEST,
      DIAGNOSTICS,
      WALLPAPER,
      CASE,
      RINGTONE,
      CROP;
   }
}
