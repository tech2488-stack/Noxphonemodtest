package dev.phonemod.phone.data;

import dev.phonemod.phone.apps.SettingsApp;

public class SettingsChecks {
   public static void run() throws Exception {
      Settings fresh=Settings.fresh();
      assert fresh.offlineMode && fresh.relay.isEmpty() && !fresh.relayAllowed();
      assert !fresh.allowMic && !fresh.shareServer && !fresh.shareScreen && !fresh.callUdp && !fresh.showFps;
      assert fresh.profile == Settings.Profile.AUTOMATIC && fresh.cameraQuality==1 && fresh.videoPreset==1;
      assert fresh.inputDevice.isEmpty() && fresh.outputDevice.isEmpty() && fresh.installed.isEmpty();
      System.out.println("PASS clean release defaults, local-only, microphone and sharing opt-in");
      // Developer Options > Backend > Relay Address offers the NoxPhone+ relay as the default; any other relay can be typed
      assert Settings.defaultRelay().equals("tls://nox.ender.best:25600") && Settings.relayName(Settings.defaultRelay()).equals("Default");
      assert Settings.relayName("nox.ender.best").equals("Default") && Settings.relayName("Nox.Ender.Best").equals("Default");
      assert Settings.relayName("nox.ender.best:25590").equals("nox.ender.best:25590") && Settings.relayName("").equals("Not set");
      assert Settings.relayName("relay.example.net").equals("relay.example.net");
      Settings neverSet = Json.GSON.fromJson("{\"offlineMode\":true,\"relay\":\"\"}", Settings.class);
      assert neverSet.relay.isEmpty() && neverSet.offlineMode && !neverSet.relayAllowed();
      System.out.println("PASS NoxPhone+ relay offered as the default; no relay is chosen for the player");
      var path = java.nio.file.Files.createTempDirectory("phone-settings");
      var file = path.resolve("settings.json");
      String legacy = "{\"shareServer\":true,\"darkMode\":true}";
      java.nio.file.Files.writeString(file, legacy);
      Settings migrated = Json.GSON.fromJson(legacy, Settings.class);
      migrated.migrate(file);
      assert !migrated.shareServer && !migrated.shareScreen && migrated.darkMode;
      assert java.nio.file.Files.readString(path.resolve("settings.pre-plus.json")).equals(legacy);
      migrated.shareServer = true;
      Settings saved = Json.GSON.fromJson(Json.GSON.toJson(migrated), Settings.class);
      saved.migrate(file);
      assert saved.shareServer;
      java.nio.file.Files.delete(file);
      java.nio.file.Files.delete(path.resolve("settings.pre-plus.json"));
      java.nio.file.Files.delete(path);
      Settings old = Json.GSON.fromJson("{\"darkMode\":true,\"installed\":[\"addon\"]}", Settings.class);
      old.validateAudio();
      assert !old.offlineMode && old.relayAllowed();
      old.offlineMode = true;
      assert !old.relayAllowed();
      Settings localOnly = Json.GSON.fromJson(Json.GSON.toJson(old), Settings.class);
      assert localOnly.offlineMode && !localOnly.relayAllowed();
      old.offlineMode = false;
      old.relayRestartRequired = true;
      assert !old.relayAllowed() && !Json.GSON.fromJson(Json.GSON.toJson(old), Settings.class).relayRestartRequired;
      old.relayRestartRequired = false;
      assert !old.allowMic && old.micSource == Settings.MicSource.AUTO && old.talkMode == Settings.TalkMode.OPEN;
      assert old.darkMode && old.installed.contains("addon");
      Settings legacyMusic = Json.GSON.fromJson("{\"musicFavorites\":null,\"musicHistory\":null}", Settings.class);
      assert legacyMusic.musicFavorites == null && legacyMusic.musicHistory == null;
      legacyMusic.migrate(file);
      assert legacyMusic.musicFavorites != null && legacyMusic.musicFavorites.isEmpty();
      assert legacyMusic.musicHistory != null && legacyMusic.musicHistory.isEmpty();
      old.allowMic = true;
      old.inputDevice = "test";
      Settings copy = Json.GSON.fromJson(Json.GSON.toJson(old), Settings.class);
      assert copy.allowMic && copy.inputDevice.equals("test");
      assert copy.suppressionMode() == Settings.Suppression.BASIC;
      copy.advancedSuppression = true;
      assert copy.suppressionMode() == Settings.Suppression.PERFORMANCE;
      copy.deepFilterSuppression = true;
      assert copy.suppressionMode() == Settings.Suppression.QUALITY;
      copy.maximumSuppression = true;
      assert copy.suppressionMode() == Settings.Suppression.MAXIMUM;
      assert SettingsApp.voiceControlRows(copy) == 2;
      copy.deepFilterSuppression = true;
      copy.maximumSuppression = false;
      assert SettingsApp.voiceControlRows(copy) == 1;
      copy.micSource = Settings.MicSource.SIMPLE_VC;
      assert SettingsApp.voiceControlRows(copy) == 0;
      copy.talkMode = null;
      copy.micGain = 800;
      copy.speechGate = 99;
      copy.deepFilterLimit = 300;
      copy.validateAudio();
      assert !copy.allowMic && copy.micGain == 300;
      assert copy.speechGate == 5;
      assert copy.deepFilterLimit == 100;
      System.out.println("PASS legacy settings, round trip and invalid modes");
      Settings display = Json.GSON.fromJson("{\"battery\":0,\"lowPower\":true,\"noiseSuppression\":false}", Settings.class);
      var fields = Json.GSON.toJsonTree(display).getAsJsonObject();
      assert !fields.has("battery") && !fields.has("lowPower") && !display.noiseSuppression;
      assert display.profile == Settings.Profile.AUTOMATIC;
      assert display.effectiveProfile(false) == Settings.Profile.BALANCED;
      assert display.effectiveProfile(true) == Settings.Profile.PERFORMANCE;
      for (Settings.Profile profile : Settings.Profile.values()) {
         display.profile = profile;
         if (profile != Settings.Profile.AUTOMATIC) assert display.effectiveProfile(true) == profile;
         for (int height : new int[]{240, 480, 720, 1080, 2160}) {
            int edge = display.resolution(profile, height);
            assert edge >= 760 && edge <= 2280;
         }
      }
      display.phoneResolution = 1330;
      display.phoneRefresh = 45;
      Settings custom = Json.GSON.fromJson(Json.GSON.toJson(display), Settings.class);
      assert custom.profile == Settings.Profile.CUSTOM && custom.refresh(custom.profile) == 45;
      assert custom.resolution(custom.profile, 1080) == 1330;
      assert custom.refresh(Settings.Profile.QUALITY) == 0 && custom.resolution(Settings.Profile.QUALITY, 2160) == 2280;
      assert custom.refresh(Settings.Profile.PERFORMANCE) == 30 && custom.resolution(Settings.Profile.PERFORMANCE, 1080) == 1140;
      assert custom.refresh(Settings.Profile.BALANCED) == 60 && custom.resolution(Settings.Profile.BALANCED, 1080) == 1710;
      System.out.println("PASS static battery, suppression opt-out, automatic renderer policy, profiles and custom persistence");
   }
}
