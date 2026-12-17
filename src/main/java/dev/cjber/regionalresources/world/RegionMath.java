package dev.cjber.regionalresources.world;

import java.util.List;

/** Deterministic region assignment and per-chunk random seeds. Free of Minecraft types. */
public final class RegionMath {
  private RegionMath() {}

  public record RegionKey(int x, int z) {}

  public record WeightedResource(String id, double weight) {}

  public record FoundRegion(int regionX, int regionZ, int resourceIndex) {}

  public static RegionKey regionOf(int chunkX, int chunkZ, int regionChunks) {
    int size = Math.max(1, regionChunks);
    return new RegionKey(Math.floorDiv(chunkX, size), Math.floorDiv(chunkZ, size));
  }

  /**
   * Picks the resource index locked to a region, or -1 for an empty region. Deterministic for a
   * given world seed, salt, region and resource weights.
   */
  public static int selectResource(
      long worldSeed,
      long salt,
      int regionX,
      int regionZ,
      List<WeightedResource> resources,
      double emptyWeight) {
    double total = Math.max(0.0, emptyWeight);
    for (WeightedResource resource : resources) {
      if (resource != null && Double.isFinite(resource.weight()) && resource.weight() > 0) {
        total += resource.weight();
      }
    }
    if (total <= 0.0) {
      return -1;
    }
    long seed = mix(worldSeed ^ 0x9E3779B97F4A7C15L, salt, regionX, regionZ, 0);
    double roll = unitDouble(seed) * total;
    if (roll < emptyWeight) {
      return -1;
    }
    double cursor = emptyWeight;
    for (int i = 0; i < resources.size(); i++) {
      WeightedResource resource = resources.get(i);
      if (resource == null || !Double.isFinite(resource.weight()) || resource.weight() <= 0) {
        continue;
      }
      cursor += resource.weight();
      if (roll < cursor) {
        return i;
      }
    }
    return -1;
  }

  /**
   * Finds the nearest region assigned to the resource at targetIndex, scanning at most maxRadius
   * regions in each direction from the origin region. Ties prefer the smaller region x, then the
   * smaller region z. Returns null when no matching region is inside the radius.
   */
  public static FoundRegion findNearest(
      long worldSeed,
      long salt,
      int originRegionX,
      int originRegionZ,
      int targetIndex,
      List<WeightedResource> resources,
      double emptyWeight,
      int maxRadius) {
    if (resources == null || targetIndex < 0 || targetIndex >= resources.size() || maxRadius < 0) {
      return null;
    }
    FoundRegion best = null;
    long bestDistance = Long.MAX_VALUE;
    for (int dx = -maxRadius; dx <= maxRadius; dx++) {
      for (int dz = -maxRadius; dz <= maxRadius; dz++) {
        long distance = (long) dx * dx + (long) dz * dz;
        if (distance > bestDistance) {
          continue;
        }
        if (best != null && distance == bestDistance) {
          int bestDx = best.regionX() - originRegionX;
          int bestDz = best.regionZ() - originRegionZ;
          if (dx > bestDx || (dx == bestDx && dz >= bestDz)) {
            continue;
          }
        }
        int selected =
            selectResource(
                worldSeed, salt, originRegionX + dx, originRegionZ + dz, resources, emptyWeight);
        if (selected == targetIndex) {
          best = new FoundRegion(originRegionX + dx, originRegionZ + dz, selected);
          bestDistance = distance;
        }
      }
    }
    return best;
  }

  public static final List<String> BEARINGS =
      List.of(
          "north", "north_east", "east", "south_east", "south", "south_west", "west", "north_west");

  /**
   * Compass point of an offset, where north is negative z and east is positive x. Returns "here"
   * for a zero offset.
   */
  public static String bearing(long dx, long dz) {
    if (dx == 0 && dz == 0) {
      return "here";
    }
    double degrees = Math.toDegrees(Math.atan2((double) dx, (double) -dz));
    int sector = (int) Math.round(degrees / 45.0);
    return BEARINGS.get(Math.floorMod(sector, 8));
  }

  /** Block coordinate of the middle of a region along one axis. */
  public static int regionCentre(int region, int regionChunks) {
    int size = Math.max(1, regionChunks) * 16;
    return region * size + size / 2;
  }

  /** Seed for one cluster inside a chunk, independent of cluster order and config order. */
  public static long randomSeed(
      long worldSeed, long salt, int chunkX, int chunkZ, String resourceId, String purpose) {
    long seed = mix(worldSeed, salt, chunkX, chunkZ, 1);
    seed = mix(seed, fnv1a(resourceId), 0, 0, 2);
    seed = mix(seed, fnv1a(purpose), 0, 0, 3);
    return seed;
  }

  public static double unitDouble(long seed) {
    long value = mix(seed, 0L, 0, 0, 4);
    return (value >>> 11) * 0x1.0p-53;
  }

  public static long mix(long a, long b, int x, int z, int round) {
    long h = a ^ 0x9E3779B97F4A7C15L;
    h = splitmix(h ^ b);
    h = splitmix(h ^ ((long) x * 0xBF58476D1CE4E5B9L));
    h = splitmix(h ^ ((long) z * 0x94D049BB133111EBL));
    h = splitmix(h ^ round);
    return h;
  }

  private static long splitmix(long value) {
    long z = value + 0x9E3779B97F4A7C15L;
    z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
    z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
    return z ^ (z >>> 31);
  }

  private static long fnv1a(String text) {
    long hash = 0xCBF29CE484222325L;
    for (int i = 0; i < text.length(); i++) {
      hash ^= text.charAt(i);
      hash *= 0x100000001B3L;
    }
    return hash;
  }
}
