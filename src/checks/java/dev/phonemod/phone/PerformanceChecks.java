package dev.phonemod.phone;

import com.sun.management.OperatingSystemMXBean;
import com.sun.management.ThreadMXBean;
import dev.phonemod.phone.render.PhoneScreenTexture;
import java.lang.management.ManagementFactory;
import java.util.Locale;
import dev.phonemod.phone.apps.AppStoreApp;
import dev.phonemod.phone.apps.GramApp;
import dev.phonemod.phone.apps.MessagesApp;
import dev.phonemod.phone.apps.SettingsApp;
import dev.phonemod.phone.apps.StatsApp;
import dev.phonemod.phone.map.TerrainMap;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.apps.WaypointsApp;
import dev.phonemod.phone.media.Video;
import dev.phonemod.phone.media.MusicPlayer;
import dev.phonemod.phone.net.GramClient;
import dev.phonemod.phone.net.MediaClient;
import dev.phonemod.phone.data.Json;
import dev.phonemod.phone.data.PhoneData;
import java.nio.file.Files;
import java.nio.file.Path;
import com.google.gson.JsonObject;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.data.Settings.Profile;
import static dev.phonemod.phone.AutoTest.*;

public final class PerformanceChecks {
   private static final OperatingSystemMXBean CPU = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
   private static final ThreadMXBean THREADS = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);
   private static long start, cpu, allocated;
   private static int frames, passes;

   private static int passes() {
      try {
         var f = PhoneScreenTexture.class.getDeclaredField("frameNo");
         f.setAccessible(true);
         return f.getInt(null);
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static void sample(String label) {
      step(null, mc -> {
         frames = 0;
         passes = passes();
         allocated = THREADS.getCurrentThreadAllocatedBytes();
         cpu = CPU.getProcessCpuTime();
         start = System.nanoTime();
         System.out.println("[perf] start " + label);
      }, null, 100, 0);
      step(null, mc -> {
         double secs = (System.nanoTime() - start) / 1e9;
         double cores = (CPU.getProcessCpuTime() - cpu) / 1e9 / secs;
         double mb = (THREADS.getCurrentThreadAllocatedBytes() - allocated) / 1048576.0 / secs;
         var heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
         System.out.printf(Locale.ROOT, "[perf] %s %.1fs %dx%d %.1f FPS %.2f ms %.2f CPU cores %.1f MiB/s render thread allocated %d MiB heap used %d screen passes%n",
            //? if >=26.2 {
            /*label, secs, mc.gameRenderer.mainRenderTarget().width, mc.gameRenderer.mainRenderTarget().height, frames / secs, secs * 1000 / frames,
            *///?} else {
            label, secs, mc.getMainRenderTarget().width, mc.getMainRenderTarget().height, frames / secs, secs * 1000 / frames,
            //?}
            cores, mb, heap.getUsed() / 1048576, passes() - passes);
      }, null, 1, 0);
   }

   private static void check(boolean ok, String label) {
      if (!ok) throw new AssertionError(label);
      System.out.println("[perf] PASS " + label);
   }

   private static Video.Player player() {
      try {
         var field = GramApp.class.getDeclaredField("player");
         field.setAccessible(true);
         return (Video.Player)field.get(Phone.get().app("gram"));
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static String draftInput() {
      try {
         var field = MessagesApp.class.getDeclaredField("input");
         field.setAccessible(true);
         return ((dev.phonemod.phone.ui.TextField)field.get(MessagesApp.INSTANCE)).text;
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static dev.phonemod.phone.ui.TextField storeSearch() {
      try {
         var field = AppStoreApp.class.getDeclaredField("search");
         field.setAccessible(true);
         return (dev.phonemod.phone.ui.TextField)field.get(Phone.get().app("appstore"));
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static String storeCategory() {
      try {
         var field = AppStoreApp.class.getDeclaredField("category");
         field.setAccessible(true);
         return (String)field.get(Phone.get().app("appstore"));
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static String storeDetailsId() {
      try {
         var field = AppStoreApp.class.getDeclaredField("selected");
         field.setAccessible(true);
         dev.phonemod.phone.api.App app = (dev.phonemod.phone.api.App)field.get(Phone.get().app("appstore"));
         return app == null ? null : app.id();
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static String gramView() {
      try {
         var field = GramApp.class.getDeclaredField("view");
         field.setAccessible(true);
         return field.get(Phone.get().app("gram")).toString();
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static boolean savedBookmarkExists(String id) {
      try {
         Path bookmarks = Json.dir().resolve("gram-bookmarks.json");
         return Files.exists(bookmarks) && Files.readString(bookmarks).contains(id);
      } catch (java.io.IOException e) {
         throw new AssertionError(e);
      }
   }

   private static boolean savedWaypointExists(String name) {
      try {
         Path waypoints = Json.dir().resolve("waypoints.json");
         return Files.exists(waypoints) && Files.readString(waypoints).contains(name);
      } catch (java.io.IOException e) {
         throw new AssertionError(e);
      }
   }

   private static String savedWaypointCoordinates() {
      try {
         Path waypoints = Json.dir().resolve("waypoints.json");
         WaypointsApp.Waypoint[] saved = Json.GSON.fromJson(Files.readString(waypoints), WaypointsApp.Waypoint[].class);
         return saved[0].x + ", " + saved[0].y + ", " + saved[0].z;
      } catch (java.io.IOException e) {
         throw new AssertionError(e);
      }
   }

   private static String savedNetherCoordinates() {
      try {
         Path waypoints = Json.dir().resolve("waypoints.json");
         WaypointsApp.Waypoint[] saved = Json.GSON.fromJson(Files.readString(waypoints), WaypointsApp.Waypoint[].class);
         return Math.floorDiv(saved[0].x, 8) + ", " + saved[0].y + ", " + Math.floorDiv(saved[0].z, 8);
      } catch (java.io.IOException e) {
         throw new AssertionError(e);
      }
   }

   private static boolean waypointInMemory(String name) {
      try {
         var field = WaypointsApp.class.getDeclaredField("waypoints");
         field.setAccessible(true);
         return ((java.util.List<?>)field.get(Phone.get().app("waypoints"))).stream()
            .anyMatch(value -> name.equals(((WaypointsApp.Waypoint)value).name));
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static Object mapField(String name) {
      try {
         var field = dev.phonemod.phone.apps.WaypointsApp.class.getDeclaredField(name);
         field.setAccessible(true);
         return field.get(Phone.get().current());
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static Object musicField(String name) {
      try {
         var field = dev.phonemod.phone.apps.MusicApp.class.getDeclaredField(name);
         field.setAccessible(true);
         return field.get(Phone.get().current());
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static void setMusicField(String name, Object value) {
      try {
         var field = dev.phonemod.phone.apps.MusicApp.class.getDeclaredField(name);
         field.setAccessible(true);
         field.set(Phone.get().current(), value);
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static void setSearch(String text) {
      ((dev.phonemod.phone.ui.TextField)musicField("search")).text = text;
   }

   private static int searchLibrarySize() {
      try {
         var method = dev.phonemod.phone.apps.MusicApp.class.getDeclaredMethod("library");
         method.setAccessible(true);
         return ((java.util.List<?>)method.invoke(Phone.get().current())).size();
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static Object waypoint(boolean legacy) {
      try {
         var type = Class.forName("dev.phonemod.phone.apps.WaypointsApp$Waypoint");
         var make = type.getDeclaredConstructor(String.class, int.class, int.class, int.class, String.class, long.class);
         make.setAccessible(true);
         var mc = net.minecraft.client.Minecraft.getInstance();
         String dimension = mc.level.dimension().identifier().toString();
         if (legacy && dimension.startsWith("minecraft:")) dimension = dimension.substring(10);
         return make.newInstance("Pin", mc.player.getBlockX() + 100, mc.player.getBlockY(), mc.player.getBlockZ(), dimension, 0L);
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static String waypointRelative(boolean legacy) {
      try {
         Object waypoint = waypoint(legacy);
         var relative = WaypointsApp.class.getDeclaredMethod("relative", waypoint.getClass());
         relative.setAccessible(true);
         return (String)relative.invoke(null, waypoint);
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static void selectPin() {
      try {
         var field = WaypointsApp.class.getDeclaredField("selected");
         field.setAccessible(true);
         field.set(Phone.get().current(), waypoint(false));
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static boolean statsLoaded() {
      try {
         var field = StatsApp.class.getDeclaredField("snapshot");
         field.setAccessible(true);
         var values = (String[])field.get(Phone.get().app("stats"));
         return values != null && values.length == 20 && !values[0].equals("—");
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static String statsSession() {
      try {
         var field = StatsApp.class.getDeclaredField("sessionLine");
         field.setAccessible(true);
         return (String)field.get(Phone.get().app("stats"));
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   private static final String[] SEED_CONTACTS = {"11111111-1111-4111-8111-111111111111", "22222222-2222-4222-8222-222222222222", "33333333-3333-4333-8333-333333333333"};

   /** Local-only contacts so the hub rendering is checked with presence, a shared status and an offline entry. */
   private static void seedContacts() {
      var contacts = PhoneData.get().contacts;
      var alex = new PhoneData.Person(SEED_CONTACTS[0], "Alex");
      alex.online = true;
      alex.status = "Building a base";
      var blair = new PhoneData.Person(SEED_CONTACTS[1], "Blair");
      blair.online = true;
      var casey = new PhoneData.Person(SEED_CONTACTS[2], "Casey");
      contacts.put(alex.uuid, alex);
      contacts.put(blair.uuid, blair);
      contacts.put(casey.uuid, casey);
   }

   private static void dropContacts() {
      var data = PhoneData.get();
      for (String id : SEED_CONTACTS) data.contacts.remove(id);
      data.save();
   }

   private static void fixture(String id) {
      try (var out = new ZipOutputStream(Files.newOutputStream(MediaClient.cached(id), java.nio.file.StandardOpenOption.CREATE_NEW))) {
         out.putNextEntry(new ZipEntry("info.json"));
         out.write("{\"ms\":2000,\"t\":[0,1000]}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
         var image = new java.awt.image.BufferedImage(90, 160, java.awt.image.BufferedImage.TYPE_INT_RGB);
         for (int i = 0; i < 2; i++) {
            var g = image.createGraphics();
            g.setColor(i == 0 ? java.awt.Color.BLUE : java.awt.Color.CYAN);
            g.fillRect(0, 0, 90, 160);
            g.dispose();
            out.putNextEntry(new ZipEntry("f" + i + ".jpg"));
            out.write(dev.phonemod.phone.media.Images.jpeg(image, 0.85F));
         }
      } catch (java.io.IOException e) {
         throw new AssertionError(e);
      }
   }

   private static Video.Player first;

   private static void measureConversation() {
      try {
         var app = Phone.get().app("messages");
         var measure = app.getClass().getDeclaredMethod("measure", G.class, String.class);
         measure.setAccessible(true);
         var field = app.getClass().getDeclaredField("bubbles");
         field.setAccessible(true);
         var cache = (java.util.Map<?, ?>)field.get(app);
         G g = new G(null, 1F);
         String[] texts = new String[200];
         for (int i = 0; i < texts.length; i++) texts[i] = "Meet at the river near the bridge, marker " + i;
         for (int pass = 0; pass < 3; pass++) {
            long start = System.nanoTime();
            for (int frame = 0; frame < 10; frame++) {
               if (pass != 2) cache.clear();
               for (String text : texts) measure.invoke(app, g, text);
            }
            System.out.println("[perf] 200 texts pass " + pass + " us/frame " + (System.nanoTime() - start) / 10000);
         }
         check(cache.size() == 200, "warm bubble cache");
         cache.clear();
      } catch (ReflectiveOperationException e) {
         throw new AssertionError(e);
      }
   }

   public static void register() {
      if ("recovery".equals(System.getenv("PHONE_CHECK"))) {
         step(null, mc -> Phone.get().open("settings"), null, 60, 0);
         step(null, mc -> passes = passes(), null, 100, 0);
         step("recovery_settings", mc -> {
            int updates = passes() - passes;
            check(updates <= 7 && updates >= 3, "settled Settings passes in 100 ticks " + updates);
            passes = passes();
            Phone.get().dirty();
         }, null, 5, 0);
         step(null, mc -> {
            check(passes() > passes, "invalidated Settings repaints");
            MusicPlayer.play(MusicPlayer.SONGS.getFirst(), MusicPlayer.SONGS);
            check(MusicPlayer.current() != null, "phone music started");
            //? if >=26.2 {
            /*mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            *///?} else {
            mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            //?}
         }, null, 5, 0);
         step(null, mc -> {
            check(!Phone.get().visible() && MusicPlayer.current() == null, "menu hides phone and stops its music");
            //? if >=26.2 {
            /*mc.gui.setScreen(null);
            *///?} else {
            mc.setScreen(null);
            //?}
            check(Phone.get().inWorld(), "gameplay restores phone eligibility");
            Phone.get().takeOut();
         }, null, 25, 0);
         step(null, mc -> {
            check(Phone.get().visible(), "phone can reopen after menu");
            Phone.get().open("stats");
         }, null, 45, 0);
         step("recovery_statistics", mc -> {
            check(statsLoaded(), "Statistics loaded from gameplay");
            check(!Settings.get().lockWidgets.contains("battery")
               && Settings.get().homeWidgets.stream().noneMatch(w -> w.startsWith("battery:")), "obsolete battery widgets removed");
         }, null, 6, 0);
         step(null, mc -> {
            MusicPlayer.play(MusicPlayer.SONGS.getFirst(), MusicPlayer.SONGS);
            Phone.get().leaveWorld();
            check(!Phone.get().visible() && MusicPlayer.current() == null, "session exit clears phone and music");
         }, null, 5, 0);
         return;
      }
      if ("hub".equals(System.getenv("PHONE_CHECK"))) {
         String id = java.util.UUID.randomUUID().toString();
         step(null, mc -> {
            fixture(id);
            first = new Video.Player(MediaClient.cached(id), false);
            Phone.get().open("waypoints");
         }, mc -> first.ready, 20, 120);
         step(null, mc -> {
            check(first.image() != null && first.playing(), "video image ready before playback");
            first.close();
            try { Files.deleteIfExists(MediaClient.cached(id)); } catch (java.io.IOException e) { throw new AssertionError(e); }
            check(TerrainMap.tiles == null, "standalone without JourneyMap");
            TerrainMap.tiles = (level, x, z, callback) -> {
               int[] tile = new int[192 * 192];
               java.util.Arrays.fill(tile, 0xff2879ab);
               callback.accept(tile);
            };
            click(mc, 112, 30);
         }, null, 32, 0);
         step("hub_terrain", mc -> {
            var map = (TerrainMap)mapField("map");
            check(map.chunkLookups() <= 2496 && map.chunkLookups() > 0, "surface lookup budget");
            String relative = waypointRelative(false);
            check("99 m E".equals(relative) || "100 m E".equals(relative), "waypoint distance and bearing " + relative);
            check(waypointRelative(true) != null, "waypoint legacy dimension match");
            click(mc, 75, G.H - 57);
            check(map.tileLabel().equals("Hide tile"), "synthetic tile callback");
         }, null, 6, 0);
         step(null, mc -> {
            click(mc, 75, G.H - 57);
            check(((TerrainMap)mapField("map")).tileLabel().equals("JM tile"), "release synthetic tile");
            TerrainMap.tiles = null;
            click(mc, G.W - 24, G.H - 57);
         }, null, 8, 0);
         step("hub_phone", mc -> check(Boolean.TRUE.equals(mapField("hub")), "hub opens"), null, 6, 0);
         step(null, mc -> Settings.get().tablet = true, null, 16, 0);
         step(null, mc -> Phone.get().toggleLandscape(), null, 18, 0);
         step("hub_tablet", mc -> check(G.W == 380 && Boolean.TRUE.equals(mapField("hub")), "landscape hub"), null, 6, 0);
         step(null, mc -> {
            click(mc, 24, 31);
            check(Boolean.FALSE.equals(mapField("hub")), "hub returns to map");
            Phone.get().toggleLandscape();
            Settings.get().tablet = false;
            Phone.get().goHome();
         }, null, 10, 0);
         step(null, mc -> {
            seedContacts();
            Phone.get().open("waypoints");
         }, null, 20, 0);
         step(null, mc -> click(mc, 112, 30), null, 20, 0);
         step(null, mc -> click(mc, G.W - 24, G.H - 57), null, 10, 0);
         step("hub_contacts", mc -> {
            check(Integer.valueOf(2).equals(mapField("hubRows")), "online contacts listed");
         }, null, 6, 0);
         step(null, mc -> {
            dropContacts();
            Phone.get().goHome();
         }, null, 8, 0);
         step(null, mc -> {
            Settings.get().musicFavorites.add("cat");
            Phone.get().open("music");
         }, null, 20, 0);
         step(null, mc -> click(mc, G.W - 30, 28), null, 8, 0);
         step("music_favorites", mc -> {
            check(Settings.get().musicFavorites.contains("cat"), "favorite disc filter");
         }, null, 6, 0);
         step(null, mc -> click(mc, G.W - 45, 133), null, 8, 0);
         step("music_favorites_empty", mc -> {
            check(Settings.get().musicFavorites.isEmpty(), "heart toggles favorite");
         }, null, 8, 0);
         step("music_search", mc -> {
            setMusicField("filter", 0);
            setSearch("cat");
            check(searchLibrarySize() == 1, "search filters the disc list");
         }, null, 6, 0);
         step(null, mc -> {
            setSearch("");
            check(searchLibrarySize() == MusicPlayer.SONGS.size(), "clearing the query restores the library");
            MusicPlayer.shuffle = false;
            MusicPlayer.play(MusicPlayer.SONGS.get(0), MusicPlayer.SONGS);
            setMusicField("showQueue", true);
         }, null, 8, 0);
         step("music_queue", mc -> {
            check(MusicPlayer.queue().size() > 1, "queue rows rendered");
            click(mc, G.W - 20, 85);
         }, null, 6, 0);
         step(null, mc -> {
            check(MusicPlayer.queue().get(1) == MusicPlayer.SONGS.get(0), "queue row moved down");
            MusicPlayer.stop();
            setMusicField("showQueue", false);
            setMusicField("filter", 3);
         }, null, 8, 0);
         step("music_recent", mc -> {
            check(Settings.get().musicHistory.contains("13"), "playback history recorded");
         }, null, 6, 0);
         step(null, mc -> Phone.get().open("stats"), null, 40, 0);
         step("stats_session", mc -> {
            check(statsLoaded(), "session statistics rendered");
            check(statsSession() != null, "session summary available");
         }, null, 6, 0);
         step(null, mc -> Phone.get().open("waypoints"), null, 20, 0);
         step(null, mc -> click(mc, 112, 30), null, 20, 0);
         step(null, mc -> selectPin(), null, 8, 0);
         step("pin_selected", mc -> check(mapField("selected") != null, "selected pin actions"), null, 6, 0);
         step(null, mc -> {
            Settings.get().tablet = true;
            Phone.get().open("music");
         }, null, 20, 0);
         step("music_tablet", mc -> check(G.W == 270, "tablet music layout"), null, 6, 0);
         step(null, mc -> Phone.get().open("stats"), null, 40, 0);
         step("stats_tablet", mc -> check(G.W == 270 && statsLoaded() && statsSession() != null, "tablet session layout"), null, 6, 0);
         step(null, mc -> {
            Settings.get().tablet = false;
            Phone.get().goHome();
         }, null, 10, 0);
         return;
      }
      if ("terrain".equals(System.getenv("PHONE_CHECK"))) {
         step("terrain_list", mc -> {
            measureConversation();
            Phone.get().open("waypoints");
         }, null, 25, 0);
         step(null, mc -> click(mc, 112, 30), null, 40, 0);
         step("terrain_normal", mc -> {
            var map = (TerrainMap)mapField("map");
            var palette = new java.util.HashSet<Integer>();
            for (int i = -90; i < 90; i++)
               for (int j = -90; j < 90; j++) palette.add(map.colorAt(mc.player.getBlockX() + i, mc.player.getBlockZ() + j));
            check(palette.size() > 4, "normal terrain palette " + palette.size());
            check(map.chunkLookups() <= 2496, "normal world chunk lookups " + map.chunkLookups());
         }, null, 10, 0);
         step(null, mc -> {
            Phone.get().goHome();
            Settings.get().tablet = true;
         }, null, 16, 0);
         step(null, mc -> Phone.get().open("stats"), null, 40, 0);
         step("tablet_travel", mc -> check(statsLoaded() && G.W == 270, "travel statistics"), null, 6, 0);
         step(null, mc -> Settings.get().tablet = false, null, 4, 0);
         return;
      }
      System.out.println("[perf] pid " + ProcessHandle.current().pid());
      //? if >=26.4 {
      /*HudElementRegistry.addLast(Ids.of("perf_check"), g -> frames++);
      *///?} else {
      HudElementRegistry.addLast(Ids.of("perf_check"), (g, delta) -> frames++);
      //?}
      step(null, mc -> Phone.get().putAway(), null, 60, 0);
      sample("closed");
      step(null, mc -> {
         Phone.get().focus();
         Phone.get().unlock();
         Phone.get().open("settings");
      }, null, 43, 0);
      sample("settings");
      Settings s = Settings.get();
      int resolution = s.phoneResolution;
      int refresh = s.phoneRefresh;
      Profile original = s.profile;
      step(null, mc -> s.profile = Profile.PERFORMANCE, null, 20, 0);
      sample("performance");
      step(null, mc -> {
         s.profile = Profile.AUTOMATIC;
         Phone.get().current().mouseScrolled(90, 220, -40);
      }, null, 25, 0);
      step("plus5_profiles", mc -> {
         click(mc, 80, 273);
         System.out.println("[perf] Backend " + dev.phonemod.phone.render.Shaders.backend()
            + " · installed " + dev.phonemod.phone.render.Shaders.MODS + " · fallback " + dev.phonemod.phone.render.Shaders.fallback());
      }, null, 20, 0);
      for (Profile profile : Profile.values()) {
         step(null, mc -> {
            click(mc, 80, 65 + profile.ordinal() * 22);
            check(s.profile == profile, profile.label);
         }, null, 9, 0);
      }
      step("plus5_custom", mc -> {
         click(mc, 117, 185);
         click(mc, 117, 207);
         check(s.phoneResolution == Math.max(760, resolution - 190) && s.phoneRefresh == Math.max(15, refresh - 15), "custom controls");
      }, null, 16, 0);
      step(null, mc -> {
         s.profile = original;
         s.phoneResolution = resolution;
         s.phoneRefresh = refresh;
         s.save();
         Phone.get().back();
      }, null, 14, 0);
      step(null, mc -> Phone.get().current().mouseScrolled(90, 220, -40), null, 24, 0);
      step(null, mc -> click(mc, 80, 302), null, 16, 0);
      step("plus5_mic", mc -> {
         Settings.Suppression[] modes = Settings.Suppression.values();
         int mode = s.suppressionMode().ordinal();
         Settings.Suppression next = modes[(mode + 1) % modes.length];
         click(mc, 70, ((SettingsApp)Phone.get().app("settings")).testSuppressionRowY());
         check(s.suppressionMode() == next && !s.allowMic, "suppression " + next.label);
      }, null, 10, 0);
      Settings.Suppression[] modes = Settings.Suppression.values();
      int nextMode = (s.suppressionMode().ordinal() + 2) % modes.length;
      for (int i = 1; i < Settings.Suppression.values().length; i++) {
         Settings.Suppression expected = modes[nextMode];
         nextMode = (nextMode + 1) % modes.length;
         step(null, mc -> {
            click(mc, 70, ((SettingsApp)Phone.get().app("settings")).testSuppressionRowY());
            check(s.suppressionMode() == expected && !s.allowMic, "suppression " + expected.label);
         }, null, 10, 0);
      }
      String draftId = java.util.UUID.randomUUID().toString();
      String draftText = "Unsent local draft";
      step(null, mc -> {
         PhoneData.get().thread(draftId, "Draft contact").draft = "";
         PhoneData.get().save();
         Phone.get().open("messages");
         MessagesApp.INSTANCE.openThread(draftId);
         for (char c : draftText.toCharArray()) Phone.get().current().charTyped(c);
      }, null, 36, 0);
      step("plus5_draft", mc -> {
         PhoneData.Thread t = PhoneData.get().thread(draftId, null);
         check(draftText.equals(t.draft), "draft autosaved");
         MessagesApp.INSTANCE.back();
         check(PhoneData.get().sortedThreads().contains(t), "draft-only conversation listed");
      }, null, 12, 0);
      step(null, mc -> {
         try {
            Path account = Json.dir("accounts").resolve(mc.getUser().getProfileId() + ".json");
            JsonObject saved = Json.GSON.fromJson(Files.readString(account), JsonObject.class);
            String text = saved.getAsJsonObject("threads").getAsJsonObject(draftId).get("draft").getAsString();
            check(draftText.equals(text), "draft persisted");
         } catch (java.io.IOException e) {
            throw new AssertionError(e);
         }
         MessagesApp.INSTANCE.openThread(draftId);
         check(draftText.equals(draftInput()), "draft restored");
         MessagesApp.INSTANCE.back();
         PhoneData.get().threads.remove(draftId);
         PhoneData.get().save();
      }, null, 8, 0);
      step(null, mc -> Phone.get().open("appstore"), null, 20, 0);
      step(null, mc -> {
         click(mc, 80, 48);
         for (char c : "calculator".toCharArray()) Phone.get().current().charTyped(c);
         check(storeSearch().text.equals("calculator") && Phone.get().current().typing(), "App Store search input");
      }, null, 10, 0);
      step("plus6_store_search", mc -> {
         //? if >=26.2 {
         /*Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_A, com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL);
         *///?} else {
         Phone.get().current().keyPressed(65, 2);
         //?}
         for (char c : "task".toCharArray()) Phone.get().current().charTyped(c);
         click(mc, dev.phonemod.phone.ui.G.W - 22, 68);
         check(storeSearch().text.equals("task") && !storeCategory().equals("All"), "App Store category and search filters");
      }, null, 12, 0);
      step(null, mc -> {
         click(mc, 80, 48);
         //? if >=26.2 {
         /*Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_A, com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL);
         *///?} else {
         Phone.get().current().keyPressed(65, 2);
         //?}
         for (char c : "waypoints".toCharArray()) Phone.get().current().charTyped(c);
         click(mc, dev.phonemod.phone.ui.G.W - 22, 68);
      }, null, 12, 0);
      step(null, mc -> click(mc, 60, 98), null, 20, 0);
      step("plus10_store_details", mc -> check("waypoints".equals(storeDetailsId()), "App Store permission details opened"), null, 8, 0);
      step(null, mc -> Phone.get().back(), null, 10, 0);
      String pinnedThreadId = java.util.UUID.randomUUID().toString();
      step(null, mc -> {
         PhoneData data = PhoneData.get();
         PhoneData.Thread thread = data.thread(pinnedThreadId, "Pinned chat fixture");
         PhoneData.Message message = new PhoneData.Message();
         message.ts = System.currentTimeMillis() + 60000L;
         message.text = "Pin fixture";
         thread.messages.add(message);
         data.save();
         Phone.get().open("messages");
      }, null, 20, 0);
      step("plus10_messages_pin", mc -> {
         click(mc, dev.phonemod.phone.ui.G.W - 25, 100);
         PhoneData data = PhoneData.get();
         PhoneData.Thread thread = data.threads.get(pinnedThreadId);
         check(thread != null && thread.pinned && data.sortedThreads().get(0) == thread, "message chat pin toggled and sorted first");
      }, null, 8, 0);
      step(null, mc -> {
         PhoneData data = PhoneData.get();
         data.threads.remove(pinnedThreadId);
         data.save();
         Phone.get().goHome();
      }, null, 10, 0);
      String waypointName = "Client-" + java.util.UUID.randomUUID().toString().substring(0, 8);
      step(null, mc -> Phone.get().open("waypoints"), null, 20, 0);
      step(null, mc -> {
         click(mc, 60, 54);
         for (char c : waypointName.toCharArray()) Phone.get().current().charTyped(c);
         click(mc, dev.phonemod.phone.ui.G.W - 27, 54);
      }, null, 10, 0);
      step("plus8_waypoints", mc -> check(savedWaypointExists(waypointName), "waypoint captured from the local test world and persisted"), null, 10, 0);
      step(null, mc -> click(mc, 112, 30), null, 32, 0);
      step("terrain_phone", mc -> {
         var map = (TerrainMap)mapField("map");
         check(map != null && map.scale == 3, "map opened");
         check(map.colorAt(mc.player.getBlockX(), mc.player.getBlockZ()) != TerrainMap.UNKNOWN, "surface sampled from loaded chunk");
         check(map.colorAt(29999999, 29999999) == TerrainMap.UNKNOWN, "unknown terrain hidden");
         click(mc, G.W - 20, G.H - 29);
      }, null, 6, 0);
      step(null, mc -> {
         var map = (TerrainMap)mapField("map");
         check(map.scale == 4, "zoom button");
         check(map.chunkLookups() > 0 && map.chunkLookups() <= 2496, "chunk lookups " + map.chunkLookups());
         click(mc, G.W / 2, (G.H + 26) / 2);
         check(mapField("selected") != null, "marker tap");
         click(mc, G.W / 2, 30);
         check(map.remembering(), "local terrain opt-in");
         var app = Phone.get().current();
         double start = map.x;
         app.mouseClicked(90, 145, 0);
         app.mouseDragged(130, 145, 40, 0);
         app.mouseReleased(130, 145, 0);
         check(map.x == start - 10, "map drag");
         click(mc, 66, 54);
      }, null, 6, 0);
      step(null, mc -> {
         check("minecraft:the_nether".equals(mapField("dimension")), "dimension switch");
         click(mc, G.W - 27, 31);
         Settings.get().tablet = true;
      }, null, 14, 0);
      step("terrain_tablet", mc -> {}, null, 4, 0);
      step(null, mc -> {
         check(G.W == 270 && Math.abs(((TerrainMap)mapField("map")).x - mc.player.getX()) < 0.1, "tablet center");
         Phone.get().toggleLandscape();
      }, null, 18, 0);
      step("terrain_landscape", mc -> {}, null, 4, 0);
      step(null, mc -> {
         check(G.W == 380 && G.H == 270, "tablet landscape");
         click(mc, 25, 30);
      }, null, 6, 0);
      step(null, mc -> {
         check(mapField("map") == null, "landscape list and map disposal");
         Phone.get().toggleLandscape();
         Settings.get().tablet = false;
      }, null, 18, 0);
      step(null, mc -> click(mc, 70, 97), null, 8, 0);
      step(null, mc -> check(savedWaypointCoordinates().equals(mc.keyboardHandler.getClipboard()), "waypoint copy uses the saved coordinates"), null, 1, 0);
      step(null, mc -> click(mc, 70, 121), null, 8, 0);
      step(null, mc -> check(savedNetherCoordinates().equals(mc.keyboardHandler.getClipboard()), "waypoint copy uses converted Nether coordinates"), null, 1, 0);
      step(null, mc -> click(mc, dev.phonemod.phone.ui.G.W - 22, 91), mc -> !waypointInMemory(waypointName), 0, 40);
      step(null, mc -> {}, mc -> !savedWaypointExists(waypointName), 0, 100);
      step(null, mc -> {
         check(!savedWaypointExists(waypointName), "waypoint removal persisted");
         Phone.get().goHome();
      }, null, 1, 0);
      step(null, mc -> Phone.get().open("music"), null, 16, 0);
      step(null, mc -> {
         check(MusicPlayer.owned() == MusicPlayer.owned(), "reused disc list");
         ((dev.phonemod.phone.apps.MusicApp)Phone.get().current()).testNowPlaying();
      }, null, 12, 0);
      step(null, mc -> {
         click(mc, 50, 314);
         check(MusicPlayer.shuffle && MusicPlayer.queue().getFirst() == MusicPlayer.current(), "shuffle keeps active song");
      }, null, 6, 0);
      step(null, mc -> {
         click(mc, 50, 314);
         check(!MusicPlayer.shuffle && MusicPlayer.queue().equals(MusicPlayer.SONGS), "restore original order");
         click(mc, 90, 314);
      }, null, 16, 0);
      step("astra_queue", mc -> {
         click(mc, 72, 87);
         check(MusicPlayer.current() == MusicPlayer.SONGS.getFirst(), "select first queue row");
         MusicPlayer.stop();
         Phone.get().goHome();
      }, null, 12, 0);
      step(null, mc -> Settings.get().tablet = true, null, 16, 0);
      step("tablet_home", mc -> {}, null, 4, 0);
      step(null, mc -> Phone.get().open("music"), null, 16, 0);
      step(null, mc -> ((dev.phonemod.phone.apps.MusicApp)Phone.get().current()).testNowPlaying(), null, 14, 0);
      step("tablet_music", mc -> check(G.W == 270, "tablet music"), null, 4, 0);
      step(null, mc -> {
         MusicPlayer.stop();
         Phone.get().goHome();
      }, null, 10, 0);
      step(null, mc -> Phone.get().open("stats"), null, 40, 0);
      step("plus9_stats", mc -> {
         check(statsLoaded() && G.W == 270, "tablet player statistics rendered");
      }, null, 5, 0);
      step(null, mc -> {
         Settings.get().tablet = false;
      }, null, 8, 0);
      step(null, mc -> Phone.get().goHome(), null, 10, 0);
      String prefix = java.util.UUID.randomUUID().toString();
      step(null, mc -> {
         fixture(prefix + "0");
         fixture(prefix + "2");
         GramClient.feedAt = System.currentTimeMillis();
         for (int i = 0; i < 3; i++) {
            var p = new GramClient.Post();
            p.id = p.video = prefix + i;
            p.by = "fixture";
            p.name = "Local test";
            p.cap = i == 0 ? "Moon base" : "Redstone door";
            GramClient.everyone.add(p);
         }
         GramClient.following.clear();
         var saved = new GramClient.Post();
         saved.id = prefix + "saved";
         saved.by = "fixture";
         saved.name = "Local saved";
         saved.cap = "Saved local fixture";
         saved.ts = System.currentTimeMillis();
         GramClient.following.add(saved);
         GramClient.posts.put(saved.id, saved);
         Phone.get().open("gram");
         ((GramApp)Phone.get().current()).testFeed();
      }, null, 36, 0);
      step(null, mc -> Phone.get().current().mouseScrolled(80, 200, -6), null, 8, 0);
      step(null, mc -> {
         GramApp app = (GramApp)Phone.get().current();
         int y = app.testBookmarkRowY();
         check(y >= 42 && y < dev.phonemod.phone.ui.G.H - 44, "feed bookmark button rendered");
         click(mc, dev.phonemod.phone.ui.G.W - 15, y);
      }, null, 12, 0);
      step("plus7_bookmarks_open", mc -> click(mc, dev.phonemod.phone.ui.G.W - 37, 25), null, 20, 0);
      step(null, mc -> {
         check("SAVED".equals(gramView()) && savedBookmarkExists(prefix + "saved"), "saved post persisted and opened");
         ((GramApp)Phone.get().current()).testReloadBookmarks();
      }, null, 8, 0);
      step("plus7_bookmarks", mc -> {
         GramApp app = (GramApp)Phone.get().current();
         int y = app.testBookmarkRowY();
         check(y >= 40 && y < dev.phonemod.phone.ui.G.H - 10, "bookmark restored from disk and rendered");
      }, null, 6, 0);
      step(null, mc -> {
         GramApp app = (GramApp)Phone.get().current();
         int y = app.testBookmarkRowY();
         click(mc, dev.phonemod.phone.ui.G.W - 15, y);
      }, null, 12, 0);
      step(null, mc -> {
         check(!savedBookmarkExists(prefix + "saved"), "saved post removal persisted");
         Phone.get().back();
      }, null, 12, 0);
      step(null, mc -> click(mc, 54, dev.phonemod.phone.ui.G.H - 26), null, 14, 0);
      step(null, mc -> {
         click(mc, 60, 30);
         //? if >=26.2 {
         /*Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_A, com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL);
         *///?} else {
         Phone.get().current().keyPressed(65, 2);
         //?}
         for (char c : "moon".toCharArray()) Phone.get().current().charTyped(c);
         //? if >=26.2 {
         /*Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0);
         *///?} else {
         Phone.get().current().keyPressed(257, 0);
         //?}
      }, null, 12, 0);
      step("plus10_instacraft_search", mc -> {
         GramApp app = (GramApp)Phone.get().current();
         check(app.testLocalSearchResultCount() == 1
            && (prefix + "0").equals(app.testLocalSearchResultId(0)), "local loaded-post search result");
      }, null, 8, 0);
      step(null, mc -> {
         GramApp app = (GramApp)Phone.get().current();
         //? if >=26.2 {
         /*Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_A, com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL);
         Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0);
         *///?} else {
         Phone.get().current().keyPressed(65, 2);
         Phone.get().current().keyPressed(257, 0);
         //?}
         check(!app.testLocalSearchActive(), "empty local query restores loaded feed");
         click(mc, 130, 51);
         check(app.testExplorePeople(), "people search remains a separate mode");
         click(mc, 50, 51);
         check(!app.testExplorePeople(), "return to local post search mode");
         app.testFeed();
         GramClient.following.removeIf(post -> post.id.equals(prefix + "saved"));
         GramClient.posts.remove(prefix + "saved");
         app.testReels();
      }, null, 18, 0);
      step(null, mc -> {
         first = player();
         check(first != null && first.image() != null && first.playing(), "local reel plays");
         //? if >=26.2 {
         /*Phone.get().current().keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_DOWN, 0);
         *///?} else {
         Phone.get().current().keyPressed(264, 0);
         //?}
      }, null, 24, 0);
      step("plus6_retry", mc -> {
         check(!first.ready && !first.playing() && first.image() == null, "old reel released");
         check("Offline".equals(MediaClient.problem(prefix + "1")), "offline feedback");
         fixture(prefix + "1");
      }, null, 6, 0);
      step(null, mc -> click(mc, 90, 186), null, 26, 0);
      step(null, mc -> {
         check(player() != null && player().playing() && player().image() != null, "retry opens cached reel");
         Phone.get().current().mouseScrolled(80, 100, -1);
      }, null, 26, 0);
      step(null, mc -> {
         check(player() != null && player().playing() && player().path.equals(MediaClient.cached(prefix + "2")), "third reel via wheel");
         Phone.get().goHome();
      }, null, 18, 0);
      step(null, mc -> {
         check(player() == null, "reels closed");
         Phone.get().open("gram");
      }, null, 24, 0);
      step(null, mc -> {
         first = player();
         check(first != null && first.playing(), "reopened reel");
         Phone.get().leaveWorld();
         Phone.get().focus();
         check(!Phone.get().visible() && Phone.get().mode() == Phone.Mode.AWAY, "blocked outside session");
      }, null, 12, 0);
      step(null, mc -> {
         check(!first.ready && !first.playing() && first.image() == null && player() == null, "world cleanup");
         Phone.get().joined(mc.getConnection());
         Phone.get().takeOut();
         check(Phone.get().visible(), "restored after join");
         Phone.get().putAway();
         try {
            for (int i = 0; i < 3; i++) Files.deleteIfExists(MediaClient.cached(prefix + i));
         } catch (java.io.IOException e) {
            throw new AssertionError(e);
         }
      }, null, 2, 0);
   }
}
