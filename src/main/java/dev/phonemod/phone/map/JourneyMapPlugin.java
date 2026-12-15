package dev.phonemod.phone.map;

import java.util.ArrayList;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;

public final class JourneyMapPlugin implements IClientPlugin {
   public String getModId() { return "phone"; }

   public void initialize(IClientAPI api) {
      TerrainMap.tiles = (level, x, z, callback) -> api.requestMapTile(getModId(), level.dimension(),
         //? if >=26.2 {
         /*journeymap.api.v2.common.Context.MapType.Day,
         *///?} else {
         journeymap.api.v2.client.display.Context.MapType.Day,
         //?}
         new net.minecraft.world.level.ChunkPos(x, z), new net.minecraft.world.level.ChunkPos(x + 11, z + 11),
         null, 0, false, image -> {
            int[] pixels = null;
            try (image) {
               if (image != null && image.getWidth() == 192 && image.getHeight() == 192) {
                  int[] data = new int[192 * 192];
                  for (int j = 0; j < 192; j++)
                     for (int i = 0; i < 192; i++) data[j * 192 + i] = image.getPixel(i, j);
                  pixels = data;
               }
            } finally {
               callback.accept(pixels);
            }
         });
      TerrainMap.markers = level -> {
         var result = new ArrayList<TerrainMap.Marker>();
         String dimension = level.dimension().identifier().toString();
         for (var pin : api.getAllWaypoints(level.dimension())) {
            if (!pin.isEnabled() || !pin.showOnMap() || !dimension.equals(pin.getPrimaryDimension())) continue;
            String label = pin.showLabel() ? pin.getName() : "JourneyMap";
            if (label == null || label.length() > 64 || label.chars().anyMatch(Character::isISOControl)) continue;
            result.add(new TerrainMap.Marker(label, pin.getX(), pin.getY(), pin.getZ()));
            if (result.size() == 128) break;
         }
         return result;
      };
   }
}
