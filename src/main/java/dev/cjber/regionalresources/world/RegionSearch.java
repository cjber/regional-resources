package dev.cjber.regionalresources.world;

import dev.cjber.regionalresources.RegionalResources;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Nearest-region lookups shared by the find command and the prospector's compass. */
public final class RegionSearch {
  private RegionSearch() {}

  /** The nearest region locked to a resource, measured from the middle of that region. */
  public record Nearest(int regionX, int regionZ, int centreX, int centreZ, long distance) {
    public String bearing(BlockPos from) {
      return RegionMath.bearing((long) centreX - from.getX(), (long) centreZ - from.getZ());
    }
  }

  public static String dimensionOf(ServerLevel level) {
    return level.dimension().location().toString();
  }

  /** Configured resources that generate in the level's dimension, in config order. */
  public static List<ResourceConfig> resourcesIn(RegionalConfig config, ServerLevel level) {
    String dimension = dimensionOf(level);
    List<ResourceConfig> available = new ArrayList<>();
    for (ResourceConfig resource : config.resources) {
      if (resource.dimension.equals(dimension)) {
        available.add(resource);
      }
    }
    return available;
  }

  /** Returns null when no region of the resource lies within the radius, in regions. */
  public static Nearest nearest(
      ServerLevel level,
      RegionalConfig config,
      ResourceConfig resource,
      BlockPos from,
      int radius) {
    int target = config.resources.indexOf(resource);
    RegionMath.RegionKey origin =
        RegionMath.regionOf(
            Math.floorDiv(from.getX(), 16), Math.floorDiv(from.getZ(), 16), config.regionChunks);
    RegionMath.FoundRegion found =
        RegionMath.findNearest(
            level.getSeed(),
            config.salt,
            origin.x(),
            origin.z(),
            target,
            RegionalResources.weightedResources(config, dimensionOf(level)),
            config.emptyWeight,
            radius);
    if (found == null) {
      return null;
    }
    int centreX = RegionMath.regionCentre(found.regionX(), config.regionChunks);
    int centreZ = RegionMath.regionCentre(found.regionZ(), config.regionChunks);
    long dx = (long) centreX - from.getX();
    long dz = (long) centreZ - from.getZ();
    return new Nearest(
        found.regionX(),
        found.regionZ(),
        centreX,
        centreZ,
        Math.round(Math.sqrt((double) (dx * dx + dz * dz))));
  }
}
