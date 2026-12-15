package dev.phonemod.phone.data;

import java.io.InputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Settings {
   private static volatile Settings instance;
   private int privacyVersion;
   private transient boolean backupPending;
   public volatile String relay = "";
   public volatile boolean offlineMode;
   private String legacyRelay;
   private transient String relayScope = "";
   public transient volatile boolean relayRestartRequired;

   public String relayScope() { return relayScope; }

   /** Short label for a relay address: the default (NoxPhone+) relay, or the address itself. */
   public static String relayName(String address) {
      if (address == null || address.isBlank()) return "Not set";
      String preset = defaultRelay();
      if (!preset.isEmpty() && dev.phonemod.phone.net.RelayEndpoint.same(address, preset)) return "Default";
      return address;
   }

   public boolean relayAllowed() { return !offlineMode && !relayRestartRequired; }
   public String relayFile(String base, String extension) {
      return base + (relayScope.isEmpty() ? "" : "-" + relayScope) + extension;
   }
   public boolean darkMode = false;
   public String wallpaper = "w:meadow";
   public String lockWallpaper = "same";
   public int caseColor = -2613206;
   public boolean lockScreen = true;
   public boolean use24h = false;
   public boolean rightHand = false;
   public boolean tablet;
   public float heldSize = 1.0F;
   public int focusSize = 95;
   public int focusX, focusY, heldX, heldY;
   public boolean notifyWhenAway = true;
   public boolean sounds = true;
   public boolean keyClicks = true;
   public int dnd = 0;
   public String ringtone = "default";
   public transient boolean performance = false;
   public Profile profile = Profile.AUTOMATIC;
   public int phoneResolution = 1520;
   public int phoneRefresh = 60;
   public int cameraQuality = 2;
   public boolean cameraGrid = true;
   public boolean cameraCompatibility;
   public boolean cameraSounds = true;
   public boolean videoAudio = true;
   public boolean blockYouTubeAds = true;
   public int cameraTimer;
   public int cameraZoom = 1;
   public int videoPreset = 2;
   public boolean putAwayWhenHit = true;
   public boolean secondCursor = false;
   public volatile boolean callUdp;
   public volatile float callVolume = 1.0F;
   public volatile boolean allowMic;
   public volatile MicSource micSource = MicSource.AUTO;
   public volatile TalkMode talkMode = TalkMode.OPEN;
   public volatile String inputDevice = "";
   public volatile String outputDevice = "";
   public volatile int micGain = 100;
   public volatile boolean noiseSuppression = true;
   public volatile boolean advancedSuppression;
   public volatile boolean deepFilterSuppression;
   public volatile boolean maximumSuppression;
   public volatile int deepFilterLimit = 100;
   public volatile int speechGate;

   public enum Suppression {
      OFF("Off"), BASIC("Basic"), PERFORMANCE("Performance"), QUALITY("Quality"), MAXIMUM("Maximum");

      public final String label;

      Suppression(String label) {
         this.label = label;
      }
   }

   public Suppression suppressionMode() {
      if (!noiseSuppression) return Suppression.OFF;
      if (maximumSuppression && deepFilterSuppression) return Suppression.MAXIMUM;
      if (deepFilterSuppression) return Suppression.QUALITY;
      return advancedSuppression ? Suppression.PERFORMANCE : Suppression.BASIC;
   }
   public volatile boolean autoGain;

   public enum Profile {
      AUTOMATIC("Automatic"), PERFORMANCE("Performance"), BALANCED("Balanced"), QUALITY("Quality"), CUSTOM("Custom");

      public final String label;

      Profile(String label) {
         this.label = label;
      }
   }

   public Profile effectiveProfile(boolean heavyRenderer) {
      return profile != Profile.AUTOMATIC ? profile : heavyRenderer ? Profile.PERFORMANCE : Profile.BALANCED;
   }

   public int refresh(Profile active) {
      return switch (active) {
         case PERFORMANCE -> 30;
         case QUALITY -> 0;
         case CUSTOM -> Math.clamp(phoneRefresh, 15, 120);
         default -> 60;
      };
   }

   public int resolution(Profile active, int height) {
      int nativeHeight = Math.clamp(height, 380, 1140);
      return switch (active) {
         case PERFORMANCE -> Math.clamp(nativeHeight * 3 / 2, 760, 1140);
         case QUALITY -> nativeHeight * 2;
         case CUSTOM -> Math.min(nativeHeight * 2, Math.clamp(phoneResolution, 760, 2280));
         default -> Math.min(nativeHeight * 2, 1710);
      };
   }

   public enum MicSource { AUTO, INDEPENDENT, SIMPLE_VC }
   public enum TalkMode { OPEN, PUSH_TO_TALK, VOICE }
   public float volume = 1.0F;
   public float brightness = 1.0F;
   public volatile boolean shareServer;
   public volatile boolean shareScreen;
   public boolean showFps = false;
   public Set<String> installed = new HashSet<>();
   public Set<String> favorites = new HashSet<>();
   public Set<String> musicFavorites = new HashSet<>();
   public List<String> musicHistory = new ArrayList<>();
   public List<Integer> recentEmoji = new ArrayList<>();
   public Map<String, String> contactRingtones = new HashMap<>();
   public int lockFont = 0;
   public int lockColor = -1;
   public List<String> lockWidgets = new ArrayList<>(List.of("weather"));
   public List<String> homeWidgets = new ArrayList<>(List.of("clock:s", "weather:s"));

   public int camQ() {
      return Math.max(0, Math.min(2, this.cameraQuality));
   }

   private static final class Internet {
      static final dev.phonemod.phone.media.RemoteFetch FETCH = new dev.phonemod.phone.media.RemoteFetch(() -> !get().offlineMode);
   }

   public static dev.phonemod.phone.media.RemoteFetch internet() { return Internet.FETCH; }

   public static Settings get() {
      Settings s = instance;
      return s == null ? load() : s;
   }

   // Fresh installs are neutral and local-only. Legacy deserialization keeps user preferences.
   static Settings fresh() {
      Settings s = new Settings();
      s.offlineMode = true;
      s.cameraQuality = s.videoPreset = 1;
      return s;
   }

   private static synchronized Settings load() {
      if (instance == null) {
         Path file = Json.dir().resolve("settings.json");
         Settings instance = Json.read(file, Settings.class, null);
         if (instance == null) {
            instance = fresh();
         }

         instance.migrate(file);
         instance.validateAudio();
         if (instance.profile == null) instance.profile = Profile.AUTOMATIC;
         instance.phoneResolution = Math.clamp(instance.phoneResolution, 760, 2280);
         instance.phoneRefresh = Math.clamp(instance.phoneRefresh, 15, 120);
         if (instance.installed == null) {
            instance.installed = new HashSet<>();
         }

         if (instance.favorites == null) {
            instance.favorites = new HashSet<>();
         }

         if (instance.recentEmoji == null) {
            instance.recentEmoji = new ArrayList<>();
         }

         if (instance.contactRingtones == null) {
            instance.contactRingtones = new HashMap<>();
         }

         if (instance.lockWidgets == null) {
            instance.lockWidgets = new ArrayList<>();
         }

         if (instance.homeWidgets == null) {
            instance.homeWidgets = new ArrayList<>();
         }

         instance.lockWidgets.removeIf("battery"::equals);
         instance.homeWidgets.removeIf(widget -> "battery".equals(widget) || widget != null && widget.startsWith("battery:"));

         if (instance.lockColor == 0) {
            instance.lockColor = -1;
         }

         if (instance.relay == null) instance.relay = "";
         boolean newScope = instance.legacyRelay == null;
         if (newScope) instance.legacyRelay = instance.relay;
         instance.relayScope = dev.phonemod.phone.net.RelayEndpoint.scope(instance.relay, instance.legacyRelay);
         Settings.instance = instance;
         if (newScope) instance.save();
      }

      return instance;
   }

   void migrate(Path file) {
      if (privacyVersion < 1) {
         shareServer = shareScreen = false;
         privacyVersion = 1;
         backupPending = !backup(file);
      }

      if (musicFavorites == null) musicFavorites = new HashSet<>();
      if (musicHistory == null) musicHistory = new ArrayList<>();
      if (musicHistory.size() > 20) musicHistory = new ArrayList<>(musicHistory.subList(0, 20));
   }

   private static boolean backup(Path file) {
      Path copy = file.resolveSibling("settings.pre-plus.json");
      if (!Files.exists(file) || Files.isRegularFile(copy)) return true;
      try {
         Files.copy(file, copy);
         return true;
      } catch (IOException e) {
         System.err.println("[phone] Settings backup failed. Changes are in memory only.");
         return false;
      }
   }

   void validateAudio() {
      if (this.micSource == null || this.talkMode == null) {
         this.allowMic = false;
         this.micSource = MicSource.AUTO;
         this.talkMode = TalkMode.OPEN;
      }
      if (this.inputDevice == null) this.inputDevice = "";
      if (this.outputDevice == null) this.outputDevice = "";
      this.heldSize = Float.isFinite(this.heldSize) ? Math.clamp(this.heldSize, 0.6F, 1.6F) : 1F;
      this.focusSize = Math.clamp(this.focusSize, 55, 100);
      this.focusX = Math.clamp(this.focusX, -100, 100);
      this.focusY = Math.clamp(this.focusY, -100, 100);
      this.heldX = Math.clamp(this.heldX, -100, 100);
      this.heldY = Math.clamp(this.heldY, -100, 100);
      this.micGain = Math.clamp(this.micGain, 10, 300);
      this.speechGate = Math.clamp(this.speechGate, 0, 5);
      this.deepFilterLimit = Math.clamp(this.deepFilterLimit, 6, 100);
      this.callVolume = Math.clamp(this.callVolume, 0.2F, 3.0F);
   }

   public void save() {
      Path file = Json.dir().resolve("settings.json");
      if (backupPending && !backup(file)) return;
      backupPending = false;
      Json.writeAsync(file, this);
   }

   private static final class Default {
      static final String ADDRESS = readDefaultRelay();
   }

   /**
    * The NoxPhone+ relay (assets/phone/default_relay.txt): the default offered in Developer Options > Backend > Relay
    * Address. Typing just its host name also reaches it (see RelayEndpoint.parse).
    */
   public static String defaultRelay() {
      return Default.ADDRESS;
   }

   private static String readDefaultRelay() {
      try {
         String var1;
         try (InputStream in = Settings.class.getResourceAsStream("/assets/phone/default_relay.txt")) {
            if (in == null) {
               return "";
            }

            var1 = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
         }

         return var1;
      } catch (Exception var5) {
         return "";
      }
   }
}
