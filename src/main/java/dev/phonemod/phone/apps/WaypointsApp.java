package dev.phonemod.phone.apps;

import com.google.gson.reflect.TypeToken;
import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.map.TerrainMap;
import dev.phonemod.phone.map.XaeroPins;
import net.minecraft.client.multiplayer.ClientLevel;
import dev.phonemod.phone.data.Json;
import dev.phonemod.phone.data.PhoneData;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.TextField;
import dev.phonemod.phone.ui.Theme;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

public final class WaypointsApp extends BaseApp {
   private static final int MAX_WAYPOINTS = 128;
   private final TextField name = new TextField("Waypoint name");
   private TerrainMap map;
   private ClientLevel world;
   private String dimension, currentDimension;
   private Waypoint selected;
   private List<Waypoint> externalPins = List.of();

   private void toggleExternalPins() {
      selected = null;
      if (!externalPins.isEmpty()) {
         externalPins = List.of();
         return;
      }
      if (world == null || world != Minecraft.getInstance().level) return;
      try {
         var pins = new ArrayList<Waypoint>();
         List<TerrainMap.Marker> markers = new ArrayList<>();
         if (TerrainMap.markers != null) markers.addAll(TerrainMap.markers.apply(world));
         if (XaeroPins.xaeroInstalled()) {
            try { markers.addAll(XaeroPins.pins()); }
            catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
               feedback("Xaero unavailable");
               if (markers.isEmpty()) return;
            }
         }
         for (var p : markers) {
            Waypoint pin = new Waypoint(p.name(), p.x(), p.y(), p.z(), currentDimension, 0);
            pin.session = new java.lang.ref.WeakReference<>(Minecraft.getInstance().getConnection());
            pins.add(pin);
         }
         externalPins = pins;
         if (pins.isEmpty()) feedback("No visible mod pins");
      } catch (RuntimeException | LinkageError e) {
         feedback("JourneyMap unavailable");
      }
   }

   private void toggleStorage() {
      Minecraft mc = Minecraft.getInstance();
      var server = mc.getSingleplayerServer();
      if (map == null || server == null || world == null || world != mc.level || mc.player == null) return;
      if (map.remembering()) {
         map.forget();
         return;
      }
      var path = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
      map.remember(Json.dir().resolve("terrain"), mc.player.getUUID() + "|" + path.toAbsolutePath().normalize()
         + "|" + server.overworld().getSeed() + "|" + currentDimension, path);
   }
   private boolean panning, allPins, hub;
   private double drawnX, drawnZ;
   private float drawnYaw;

   @Override
   public boolean animates() {
      if (moving(System.nanoTime()) || panning) return true;
      if (map == null || hub || !currentDimension.equals(dimension)) return false;
      var player = Minecraft.getInstance().player;
      return map.needsUpload() || player == null || player.getX() != drawnX || player.getZ() != drawnZ || player.getYRot() != drawnYaw;
   }
   private int hubRows;

   private void toggleHub() {
      hub = !hub;
      scroll = scrollTarget = 0;
      panning = false;
   }

   private void drawHub(G g, Minecraft mc) {
      this.button(g, "Map", 10, 23, 34, 17, Theme.field(), -16087809, this::toggleHub);
      g.center("Server Hub", G.W / 2F, 25, Theme.text(), 0.95F);
      g.round(10, 48, G.W - 20, 38, 8, Theme.card());
      var server = mc.getCurrentServer();
      String title = server == null ? "Local world" : server.name;
      g.text(g.ellipsize(title, G.W - 38, 0.8F), 18, 55, Theme.text(), 0.8F);
      int count = mc.player.connection.getOnlinePlayers().size();
      g.text(g.ellipsize(dimensionName(currentDimension) + " · " + count + " listed", G.W - 38, 0.6F), 18, 71, Theme.sub(), 0.6F);
      g.text("Find My", 12, 96, Theme.text(), 1F);
      g.text("Online contacts · no locations shared", 12, 111, Theme.sub(), 0.55F);
      viewTop = 124;
      viewBottom = G.H - 30;
      int y = viewTop - (int)scroll;
      int rows = 0;
      g.clip(0, viewTop, G.W, viewBottom - viewTop);
      for (var person : PhoneData.get().sortedContacts()) {
         if (!person.online) continue;
         String status = person.status == null || person.status.isBlank() ? "Online · no shared status" : person.status;
         if (y + 32 > viewTop && y < viewBottom) {
            g.round(10, y, G.W - 20, 32, 7, Theme.card());
            g.face(id(person.uuid), person.name, 14, y + 5, 22);
            g.text(g.ellipsize(person.name == null ? "Contact" : person.name, G.W - 66, 0.7F), 42, y + 6, Theme.text(), 0.7F);
            g.text(g.ellipsize(status, G.W - 66, 0.6F), 42, y + 19, Theme.sub(), 0.6F);
            int top = Math.max(y, viewTop);
            hit(10, top, G.W - 20, Math.min(y + 32, viewBottom) - top, () -> {
               if (!person.online || PhoneData.get().contacts.get(person.uuid) != person) return;
               Phone.get().open("messages");
               MessagesApp.INSTANCE.openThread(person.uuid);
            });
         }
         rows++;
         y += 36;
      }
      hubRows = rows;
      contentHeight = rows * 36;
      if (rows == 0) g.center("No contacts online", G.W / 2F, viewTop + 12, Theme.sub(), 0.7F);
      g.unclip();
   }

   static java.util.UUID id(String value) {
      try {
         return java.util.UUID.fromString(value);
      } catch (RuntimeException e) {
         return null;
      }
   }
   private double startX, startZ;
   private Path file;
   private List<Waypoint> waypoints;
   private String feedback;
   private long feedbackAt;

   @Override
   public boolean supportsLandscape() {
      return true;
   }

   @Override
   public boolean supportsTablet() {
      return true;
   }

   public WaypointsApp() {
      super("waypoints", "Maps");
      this.name.maxLength = 40;
   }

   @Override
   public Identifier icon() {
      return Ids.of("textures/app/maps.png");
   }

   @Override
   public String description() {
      return "Explore loaded terrain and save or copy coordinates locally.";
   }

   @Override
   public String developer() {
      return "NoxPhone+";
   }

   @Override
   public String category() {
      return "Utilities";
   }

   @Override
   public List<String> permissions() {
      return List.of("Loaded terrain (local)", "Optional single-player tiles", "Shared contact status (Hub)", "Minecraft coordinates (explicit save)", "Clipboard (explicit copy)");
   }

   @Override
   public void onOpen() {
      if (this.waypoints == null) this.load(Json.dir().resolve("waypoints.json"));
   }

   void load(Path path) {
      this.file = path;
      this.waypoints = normalize(Json.read(path, (new TypeToken<List<Waypoint>>() {}).getType(), new ArrayList<>()));
   }

   static List<Waypoint> normalize(List<Waypoint> waypoints) {
      if (waypoints == null) return new ArrayList<>();
      waypoints.removeIf(w -> !validWaypoint(w));
      if (waypoints.size() > MAX_WAYPOINTS) waypoints.subList(MAX_WAYPOINTS, waypoints.size()).clear();
      return waypoints;
   }

   private static boolean validWaypoint(Waypoint waypoint) {
      return waypoint != null && waypoint.name != null && !waypoint.name.isBlank()
         && waypoint.name.codePointCount(0, waypoint.name.length()) <= 40
         && waypoint.name.chars().noneMatch(Character::isISOControl)
         && waypoint.dimension != null && !waypoint.dimension.isBlank() && waypoint.dimension.length() <= 256
         && waypoint.dimension.chars().noneMatch(Character::isISOControl);
   }

   @Override
   public boolean typing() {
      return this.name.focused;
   }

   @Override
   protected void press(double x, double y) {
      if (map == null) this.name.click(x, y);
      else if (!hub && y >= 70 && y < G.H - 44) {
         panning = true;
         startX = map.x;
         startZ = map.z;
      }
   }

   @Override
   public boolean charTyped(char c) {
      return this.name.chr(c);
   }

   @Override
   public boolean keyPressed(int key, int mods) {
      //? if >=26.2 {
      /*if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE && this.name.focused) {
      *///?} else {
      if (key == 256 && this.name.focused) {
      //?}
         this.name.focused = false;
         return true;
      }
      return this.name.key(key, mods);
   }

   private void saveWaypoint() {
      if (this.waypoints == null) this.onOpen();
      if (this.waypoints.size() >= MAX_WAYPOINTS) {
         Phone.get().notify("Waypoints", "Waypoint limit reached", null, "waypoints", null);
         return;
      }

      String title = waypointName(this.name.text, this.waypoints.size() + 1);
      if (title == null) {
         this.feedback("Waypoint name must be 40 characters or less");
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) {
         Phone.get().notify("Waypoints", "Join a world to save your location", null, "waypoints", null);
         return;
      }

      BlockPos pos = mc.player.blockPosition();
      this.waypoints.add(0, new Waypoint(title, pos.getX(), pos.getY(), pos.getZ(),
         mc.level.dimension().identifier().toString(), System.currentTimeMillis()));
      this.waypoints.getFirst().session = new java.lang.ref.WeakReference<>(mc.getConnection());
      this.name.text = "";
      this.name.focused = false;
      this.scroll = this.scrollTarget = 0.0F;
      this.save();
      this.feedback("Waypoint saved locally");
   }

   static String waypointName(String value, int number) {
      if (value == null || value.isBlank()) return "Waypoint " + number;
      String title = value.strip();
      if (title.codePointCount(0, title.length()) > 40 || title.chars().anyMatch(Character::isISOControl)) return null;
      return title;
   }

   static String coordinates(Waypoint waypoint) {
      return waypoint.x + ", " + waypoint.y + ", " + waypoint.z;
   }

   private void save() {
      Json.writeAsync(this.file, this.waypoints);
   }

   private void remove(int index) {
      this.waypoints.remove(index);
      this.save();
      this.feedback("Waypoint removed");
   }

   private void copy(Waypoint waypoint) {
      Minecraft.getInstance().keyboardHandler.setClipboard(coordinates(waypoint));
      this.feedback("Coordinates copied");
   }

   private void copyConverted(Waypoint waypoint) {
      String converted = convertedCoordinates(waypoint);
      if (converted == null) return;
      Minecraft.getInstance().keyboardHandler.setClipboard(converted);
      this.feedback("Converted coordinates copied");
   }

   private void feedback(String message) {
      this.feedback = message;
      this.feedbackAt = System.currentTimeMillis();
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      this.background(g);
      if (Phone.get().current() != this) return;
      if (this.waypoints == null) this.onOpen();
      if (map != null) {
         drawMap(g);
         return;
      }
      this.button(g, "Map", G.W - 85, 22, 38, 17, Theme.field(), -16087809, this::openMap);
      g.text("Waypoints", 12.0F, 25.0F, Theme.text(), 1.45F);
      g.right(this.waypoints.size() + "/" + MAX_WAYPOINTS, G.W - 12, 29.0F, Theme.sub(), 0.55F);
      this.name.render(g, 10, 46, G.W - 62, 20, 0.7F);
      this.hit(10, 46, G.W - 62, 20, () -> this.name.focused = true);
      this.button(g, "Save", G.W - 46, 46, 36, 20, -16738826, -1, this::saveWaypoint);

      this.viewTop = 76;
      this.viewBottom = G.H - 38;
      int y = this.viewTop - (int)this.scroll;
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      if (this.waypoints.isEmpty()) {
         g.center("No waypoints yet", G.W / 2.0F, this.viewTop + 52, Theme.sub(), 0.8F);
         g.center("Save a location from your world.", G.W / 2.0F, this.viewTop + 66, Theme.sub(), 0.55F);
      }

      for (int i = 0; i < this.waypoints.size(); i++) {
         int rowY = y + i * 60;
         if (rowY >= this.viewBottom) break;
         if (rowY + 56 <= this.viewTop) continue;
         Waypoint waypoint = this.waypoints.get(i);
         g.round(10, rowY, G.W - 20, 56, 8, Theme.card());
         g.text(g.ellipsize(waypoint.name, G.W - 66, 0.7F), 18.0F, rowY + 7, Theme.text(), 0.7F);
         String where = dimensionName(waypoint.dimension);
         String relative = relative(waypoint);
         g.text(g.ellipsize(relative == null ? where : where + " · " + relative, G.W - 66, 0.5F), 18.0F, rowY + 20, Theme.sub(), 0.5F);
         g.text(g.ellipsize("XYZ " + coordinates(waypoint), G.W - 66, 0.55F), 18.0F, rowY + 31, Theme.sub(), 0.55F);
         String converted = conversionLabel(waypoint);
         g.text(g.ellipsize(converted, G.W - 66, 0.48F), 18.0F, rowY + 43, Theme.sub(), 0.48F);
         g.center("×", G.W - 23.0F, rowY + 15.0F, Theme.sub(), 0.9F);
         int index = i;
         this.hit(10, rowY, G.W - 46, 36, () -> this.copy(waypoint));
         if (convertedCoordinates(waypoint) != null) this.hit(10, rowY + 36, G.W - 46, 20, () -> this.copyConverted(waypoint));
         this.hit(G.W - 34, rowY, 24, 56, () -> this.remove(index));
      }

      this.contentHeight = this.waypoints.size() * 60;
      g.unclip();
      String footer = this.feedback != null && System.currentTimeMillis() - this.feedbackAt < 2200L
         ? this.feedback : "Tap coordinates to copy · stored locally";
      g.center(g.ellipsize(footer, G.W - 20, 0.5F), G.W / 2.0F, G.H - 25.0F, Theme.sub(), 0.5F);
   }

   private void openMap() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null) return;
      name.focused = false;
      world = mc.level;
      currentDimension = world.dimension().identifier().toString();
      map = new TerrainMap(new TerrainMap.Surface());
      locate();
   }

   private void locate() {
      var player = Minecraft.getInstance().player;
      if (player == null) return;
      selected = null;
      dimension = currentDimension;
      map.center(player.getX(), player.getZ());
      panning = false;
   }

   private void closeMap() {
      if (map != null) map.close();
      selected = null;
      externalPins = List.of();
      map = null;
      world = null;
      if (hub) toggleHub();
      panning = allPins = false;
   }

   @Override
   public void onClose() {
      closeMap();
   }

   @Override
   public boolean back() {
      if (map == null) return false;
      if (hub) toggleHub();
      else closeMap();
      return true;
   }

   @Override
   public void tick() {
      if (map == null) return;
      if (world != Minecraft.getInstance().level) closeMap();
      else if (!hub && currentDimension.equals(dimension)) map.tick(world);
   }

   @Override
   public boolean mouseDragged(double x, double y, double dx, double dy) {
      if (!panning || map == null) return super.mouseDragged(x, y, dx, dy);
      map.center(startX - (x - this.pressX()) / map.scale, startZ - (y - this.pressY()) / map.scale);
      return true;
   }

   @Override
   public boolean mouseReleased(double x, double y, int button) {
      if (panning) {
         panning = false;
         if (Math.abs(x - this.pressX()) + Math.abs(y - this.pressY()) <= 3) {
            selected = null;
            return super.mouseReleased(x, y, button);
         }
         this.cancelPress();
         return true;
      }
      return super.mouseReleased(x, y, button);
   }

   @Override
   public boolean mouseScrolled(double x, double y, double amount) {
      if (map == null || hub) return super.mouseScrolled(x, y, amount);
      if (amount != 0 && !panning) map.zoom(amount > 0 ? 1 : -1, x - G.W / 2, y - (G.H + 26) / 2);
      return true;
   }

   private void tab(G g, String id, String label, int x, int width) {
      boolean active = dimension.equals(id);
      g.round(x, 45, width, 19, 6, active ? -16087809 : Theme.field());
      g.center(label, x + width / 2F, 52, active ? -1 : Theme.text(), G.W == 180 ? 0.56F : 0.75F);
      this.hit(x, 45, width, 19, () -> {
         if (id.equals(dimension)) return;
         selected = null;
         dimension = id;
         if (id.equals(currentDimension)) locate();
         else map.center(0, 0);
      });
   }

   private void drawMap(G g) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != world || mc.player == null) {
         closeMap();
         return;
      }
      if (hub) {
         drawHub(g, mc);
         return;
      }
      this.viewTop = 70;
      this.viewBottom = G.H - 44;
      this.contentHeight = 0;
      this.button(g, "List", 10, 23, 34, 17, Theme.field(), -16087809, this::closeMap);
      if (mc.getSingleplayerServer() != null && dimension.equals(currentDimension)) {
         this.button(g, map.remembering() ? "Erase tiles" : "Save tiles", G.W / 2 - 34, 23, 68, 17, Theme.field(), -16087809, this::toggleStorage);
      } else g.center("Maps", G.W / 2F, 25, Theme.text(), 1F);
      this.button(g, "Me", G.W - 44, 23, 34, 17, Theme.field(), -16087809, this::locate);
      int w = (G.W - 68) / 3;
      tab(g, "minecraft:overworld", "Overworld", 4, w + 6);
      tab(g, "minecraft:the_nether", "Nether", 13 + w, w);
      tab(g, "minecraft:the_end", "End", 16 + w * 2, w - 6);
      this.button(g, allPins ? "All pins" : "Session", G.W - 54, 45, 50, 19, Theme.field(), -16087809, () -> { selected = null; allPins = !allPins; });
      int cx = G.W / 2, cy = (this.viewTop + this.viewBottom) / 2;
      boolean here = dimension.equals(currentDimension);
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      g.fill(0, this.viewTop, G.W, this.viewBottom - this.viewTop, TerrainMap.UNKNOWN);
      if (here) {
         map.draw(g, cx, cy);
         grid(g, cx, cy);
      }
      if (!here || isNether(dimension)) g.center(here ? "Visited ground only" : "Terrain unavailable", cx, this.viewTop + 6, -1, 0.6F);
      String legacy = dimension.startsWith("minecraft:") ? dimension.substring(10) : dimension;
      for (int i = 0; i < waypoints.size() + externalPins.size(); i++) {
         Waypoint pin = i < waypoints.size() ? waypoints.get(i) : externalPins.get(i - waypoints.size());
         if (!dimension.equals(pin.dimension) && !legacy.equals(pin.dimension)) continue;
         if (!allPins && (pin.session == null || pin.session.get() != mc.getConnection())) continue;
         int px = cx + (int)Math.round((pin.x + 0.5 - map.x) * map.scale);
         int py = cy + (int)Math.round((pin.z + 0.5 - map.z) * map.scale);
         if (px < 0 || px > G.W || py < this.viewTop || py >= this.viewBottom) continue;
         this.listHit(px - 7, py - 8, 15, 16, () -> selected = pin);
         g.circle(px, py, 4, -1);
         g.circle(px, py, 3, i < waypoints.size() ? 0xffed4355 : 0xffffab23);
         g.center(g.ellipsize(pin.name, 80, 0.6F), px, py - 17, -1, 0.6F);
      }
      if (here) {
         drawnX = mc.player.getX();
         drawnZ = mc.player.getZ();
         drawnYaw = mc.player.getYRot();
         int px = cx + (int)Math.round((drawnX - map.x) * map.scale);
         int py = cy + (int)Math.round((drawnZ - map.z) * map.scale);
         double angle = Math.toRadians(drawnYaw);
         g.round(px - 7, py - 7, 14, 14, 2, 0xff1676ef);
         //? if >=26.2 {
         /*net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g.g, mc.player.getSkin(), px - 5, py - 5, 10);
         *///?} else {
         net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g.g, mc.player.getSkin(), px - 5, py - 5, 10);
         //?}
         g.circle(px - (int)Math.round(10 * Math.sin(angle)), py + (int)Math.round(10 * Math.cos(angle)), 2, -1);
      }
      if (map.loadingTiles()) g.center("Loading saved terrain...", cx, this.viewTop + 32, -1, 0.6F);
      int tools = this.viewBottom - 22;
      if (selected != null) {
         this.button(g, "Hub", 10, tools, 34, 17, Theme.field(), -16087809, this::toggleHub);
         this.button(g, "Center", 48, tools, 48, 17, Theme.field(), -16087809, () -> map.center(selected.x + 0.5, selected.z + 0.5));
         this.button(g, "Copy", 100, tools, 40, 17, Theme.field(), -16087809, () -> this.copy(selected));
      } else {
         this.button(g, "Hub", G.W - 43, tools, 38, 17, Theme.field(), -16087809, this::toggleHub);
         if (here && (TerrainMap.markers != null || XaeroPins.xaeroInstalled()))
            this.button(g, externalPins.isEmpty() ? "Mod pins" : "Hide pins", 5, tools, 44, 17, Theme.field(), -16087809, this::toggleExternalPins);
         if (here && TerrainMap.tiles != null && mc.getSingleplayerServer() != null && world.dimension() == net.minecraft.world.level.Level.OVERWORLD)
            this.button(g, map.tileLabel(), 52, tools, 50, 17, Theme.field(), -16087809, () -> map.toggleTile(world));
      }
      if (feedback != null && System.currentTimeMillis() - feedbackAt < 2200L)
         g.center(feedback, cx, this.viewTop + 18, -1, 0.6F);
      g.unclip();
      int y = G.H - 38;
      this.button(g, "-", 10, y, 24, 19, Theme.field(), Theme.text(), () -> map.zoom(-1, 0, 0));
      this.button(g, "+", G.W - 34, y, 24, 19, Theme.field(), Theme.text(), () -> map.zoom(1, 0, 0));
      String label = selected == null
         ? (int)Math.floor(map.x) + ", " + (int)Math.floor(map.z) + " · " + (map.scale >= 1 ? Integer.toString((int)map.scale) : Float.toString(map.scale)) + "x"
         : pinLabel(selected);
      g.center(g.ellipsize(label, G.W - 74, 0.55F), cx, y + 6, Theme.text(), 0.55F);
   }

   /** 16-block reference grid; skipped when zooming out would make it denser than the labels. */
   private void grid(G g, int cx, int cy) {
      int step = (int)(16 * map.scale);
      if (step < 24) return;
      int color = 0x28606060;
      double halfX = G.W / 2.0 / map.scale, halfZ = (this.viewBottom - this.viewTop) / 2.0 / map.scale;
      for (int b = (int)Math.floor((map.x - halfX) / 16) * 16; b <= map.x + halfX; b += 16) {
         int px = cx + (int)Math.round((b - map.x) * map.scale);
         if (px >= 0 && px < G.W) g.fill(px, this.viewTop, 1, this.viewBottom - this.viewTop, color);
      }
      for (int b = (int)Math.floor((map.z - halfZ) / 16) * 16; b <= map.z + halfZ; b += 16) {
         int py = cy + (int)Math.round((b - map.z) * map.scale);
         if (py >= this.viewTop && py < this.viewBottom) g.fill(0, py, G.W, 1, color);
      }
   }

   private static String pinLabel(Waypoint waypoint) {
      String relative = relative(waypoint);
      return relative == null
         ? waypoint.name + " " + coordinates(waypoint)
         : waypoint.name + " · " + relative + " · " + coordinates(waypoint);
   }

   /** Distance and direction from the player, or null when the waypoint is in another dimension. */
   static String relative(Waypoint waypoint) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) return null;
      String here = mc.level.dimension().identifier().toString();
      if (!waypoint.dimension.equals(here)
         && !waypoint.dimension.equals(here.startsWith("minecraft:") ? here.substring(10) : here)) return null;
      double dx = waypoint.x + 0.5 - mc.player.getX();
      double dz = waypoint.z + 0.5 - mc.player.getZ();
      return distance(dx, dz) + " " + bearing(dx, dz);
   }

   static String distance(double dx, double dz) {
      return StatsApp.distance(Math.round(Math.hypot(dx, dz) * 100.0));
   }

   private static final String[] COMPASS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

   static String bearing(double dx, double dz) {
      return COMPASS[(int)Math.floorMod(Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45.0), 8L)];
   }

   static String conversionLabel(Waypoint waypoint) {
      Coordinates target = convert(waypoint);
      if (target != null) return dimensionName(target.dimension) + " XYZ " + coordinates(target.x, target.y, target.z);
      return isNether(waypoint.dimension) ? "Conversion out of range" : "No dimension conversion";
   }

   static String convertedCoordinates(Waypoint waypoint) {
      Coordinates target = convert(waypoint);
      return target == null ? null : coordinates(target.x, target.y, target.z);
   }

   private static Coordinates convert(Waypoint waypoint) {
      if (waypoint.dimension.equals("overworld") || waypoint.dimension.equals("minecraft:overworld")) {
         return new Coordinates(Math.floorDiv(waypoint.x, 8), waypoint.y, Math.floorDiv(waypoint.z, 8), "the_nether");
      }
      if (isNether(waypoint.dimension)) {
         try {
            return new Coordinates(Math.multiplyExact(waypoint.x, 8), waypoint.y, Math.multiplyExact(waypoint.z, 8), "overworld");
         } catch (ArithmeticException e) {
            return null;
         }
      }
      return null;
   }

   private static boolean isNether(String dimension) {
      return dimension.equals("the_nether") || dimension.equals("minecraft:the_nether");
   }

   private static String coordinates(int x, int y, int z) {
      return x + ", " + y + ", " + z;
   }

   static String dimensionName(String dimension) {
      return switch (dimension) {
         case "overworld", "minecraft:overworld" -> "Overworld";
         case "the_nether", "minecraft:the_nether" -> "The Nether";
         case "the_end", "minecraft:the_end" -> "The End";
         default -> dimension.replace(':', ' ').replace('_', ' ');
      };
   }

   public static final class Waypoint {
      public String name;
      public int x;
      public int y;
      public int z;
      public String dimension;
      public long createdAt;
      private transient java.lang.ref.WeakReference<Object> session;

      public Waypoint() {}

      Waypoint(String name, int x, int y, int z, String dimension, long createdAt) {
         this.name = name;
         this.x = x;
         this.y = y;
         this.z = z;
         this.dimension = dimension;
         this.createdAt = createdAt;
      }
   }

   record Coordinates(int x, int y, int z, String dimension) {}
}
