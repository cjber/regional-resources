package dev.cjber.regionalresources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.cjber.regionalresources.world.RegionMath;
import dev.cjber.regionalresources.world.RegionMath.FoundRegion;
import dev.cjber.regionalresources.world.RegionMath.RegionKey;
import dev.cjber.regionalresources.world.RegionMath.WeightedResource;
import java.util.List;
import org.junit.jupiter.api.Test;

class RegionMathTest {
  private static final List<WeightedResource> TWO =
      List.of(new WeightedResource("iron", 1.0), new WeightedResource("copper", 1.0));

  @Test
  void regionCoordinatesGroupChunks() {
    assertEquals(new RegionKey(0, 0), RegionMath.regionOf(0, 0, 8));
    assertEquals(new RegionKey(0, 0), RegionMath.regionOf(7, 7, 8));
    assertEquals(new RegionKey(1, 0), RegionMath.regionOf(8, 0, 8));
    assertEquals(new RegionKey(-1, -1), RegionMath.regionOf(-1, -1, 8));
    assertEquals(new RegionKey(-1, 0), RegionMath.regionOf(-8, 0, 8));
    assertEquals(new RegionKey(0, -1), RegionMath.regionOf(3, -3, 4));
    assertEquals(new RegionKey(3, -3), RegionMath.regionOf(3, -3, 1));
  }

  @Test
  void selectionIsDeterministicForASeed() {
    int first = RegionMath.selectResource(42L, 7L, 3, -2, TWO, 0.0);
    for (int i = 0; i < 20; i++) {
      assertEquals(first, RegionMath.selectResource(42L, 7L, 3, -2, TWO, 0.0));
    }
    assertTrue(first >= 0 && first < TWO.size());
  }

  @Test
  void seedAndSaltChangeSelection() {
    boolean changed = false;
    for (int x = 0; x < 16 && !changed; x++) {
      int a = RegionMath.selectResource(42L, 0L, x, 0, TWO, 0.0);
      int b = RegionMath.selectResource(43L, 0L, x, 0, TWO, 0.0);
      int c = RegionMath.selectResource(42L, 1L, x, 0, TWO, 0.0);
      if (a != b || a != c) {
        changed = true;
      }
    }
    assertTrue(changed);
  }

  @Test
  void bothResourcesGetRegions() {
    boolean sawIron = false;
    boolean sawCopper = false;
    for (int x = 0; x < 64; x++) {
      int selected = RegionMath.selectResource(123L, 0L, x, x, TWO, 0.0);
      sawIron |= selected == 0;
      sawCopper |= selected == 1;
    }
    assertTrue(sawIron);
    assertTrue(sawCopper);
  }

  @Test
  void zeroWeightResourcesAndNoResourcesGiveEmptyRegions() {
    for (int x = 0; x < 16; x++) {
      assertEquals(0, RegionMath.selectResource(1L, 2L, x, x, List.of(TWO.get(0)), 0.0));
      assertEquals(
          -1,
          RegionMath.selectResource(1L, 2L, x, x, List.of(new WeightedResource("zero", 0.0)), 1.0));
    }
    assertEquals(-1, RegionMath.selectResource(1L, 2L, 0, 0, List.of(), 0.0));
    assertEquals(-1, RegionMath.selectResource(1L, 2L, 0, 0, List.of(), 0.0));
  }

  @Test
  void randomSeedsDependOnEveryInput() {
    long base = RegionMath.randomSeed(1L, 2L, 3, 4, "iron", "ore-0");
    assertEquals(base, RegionMath.randomSeed(1L, 2L, 3, 4, "iron", "ore-0"));
    assertNotEquals(base, RegionMath.randomSeed(2L, 2L, 3, 4, "iron", "ore-0"));
    assertNotEquals(base, RegionMath.randomSeed(1L, 3L, 3, 4, "iron", "ore-0"));
    assertNotEquals(base, RegionMath.randomSeed(1L, 2L, 4, 4, "iron", "ore-0"));
    assertNotEquals(base, RegionMath.randomSeed(1L, 2L, 3, 5, "iron", "ore-0"));
    assertNotEquals(base, RegionMath.randomSeed(1L, 2L, 3, 4, "gold", "ore-0"));
    assertNotEquals(base, RegionMath.randomSeed(1L, 2L, 3, 4, "iron", "ore-1"));
  }

  @Test
  void unitDoubleStaysInRangeAndVaries() {
    double first = RegionMath.unitDouble(99L);
    assertTrue(first >= 0.0 && first < 1.0);
    assertNotEquals(first, RegionMath.unitDouble(100L));
  }

  @Test
  void findNearestReturnsOriginWhenItMatches() {
    List<WeightedResource> one = List.of(new WeightedResource("iron", 1.0));
    FoundRegion found = RegionMath.findNearest(11L, 3L, -4, 6, 0, one, 0.0, 0);
    assertNotNull(found);
    assertEquals(-4, found.regionX());
    assertEquals(6, found.regionZ());
    assertEquals(0, found.resourceIndex());
  }

  @Test
  void findNearestFindsTheClosestMatchingRegion() {
    int originX = -7;
    int originZ = 5;
    int radius = 24;
    FoundRegion found = RegionMath.findNearest(42L, 7L, originX, originZ, 1, TWO, 0.0, radius);
    assertNotNull(found);
    assertEquals(1, RegionMath.selectResource(42L, 7L, found.regionX(), found.regionZ(), TWO, 0.0));
    assertTrue(found.regionX() >= originX - radius && found.regionX() <= originX + radius);
    assertTrue(found.regionZ() >= originZ - radius && found.regionZ() <= originZ + radius);
    long bestDistance = distanceSquared(originX, originZ, found.regionX(), found.regionZ());
    int foundDx = found.regionX() - originX;
    int foundDz = found.regionZ() - originZ;
    for (int dx = -radius; dx <= radius; dx++) {
      for (int dz = -radius; dz <= radius; dz++) {
        int selected = RegionMath.selectResource(42L, 7L, originX + dx, originZ + dz, TWO, 0.0);
        if (selected != 1) {
          continue;
        }
        long distance = (long) dx * dx + (long) dz * dz;
        assertTrue(
            distance >= bestDistance,
            "found " + found + " but a closer match is at " + dx + "," + dz);
        if (distance == bestDistance) {
          assertTrue(
              dx > foundDx || (dx == foundDx && dz >= foundDz),
              "found "
                  + found
                  + " but an equal match with smaller coordinates is at "
                  + dx
                  + ","
                  + dz);
        }
      }
    }
  }

  @Test
  void findNearestRespectsRadiusAndTargetContract() {
    int originX = 0;
    int originZ = 0;
    int originSelection = RegionMath.selectResource(5L, 9L, originX, originZ, TWO, 0.0);
    int other = originSelection == 0 ? 1 : 0;
    assertNull(RegionMath.findNearest(5L, 9L, originX, originZ, other, TWO, 0.0, 0));
    assertNull(RegionMath.findNearest(5L, 9L, originX, originZ, -1, TWO, 0.0, 4));
    assertNull(RegionMath.findNearest(5L, 9L, originX, originZ, 2, TWO, 0.0, 4));
    assertNull(RegionMath.findNearest(5L, 9L, originX, originZ, 0, TWO, 0.0, -1));
    List<WeightedResource> withZero =
        List.of(new WeightedResource("iron", 1.0), new WeightedResource("ghost", 0.0));
    assertNull(RegionMath.findNearest(5L, 9L, originX, originZ, 1, withZero, 0.0, 8));
    assertNull(RegionMath.findNearest(5L, 9L, originX, originZ, 0, null, 0.0, 8));
  }

  @Test
  void findNearestIsDeterministicAndHandlesEmptyRegions() {
    FoundRegion first = RegionMath.findNearest(77L, 1L, 2, -3, 0, TWO, 1.0, 16);
    FoundRegion second = RegionMath.findNearest(77L, 1L, 2, -3, 0, TWO, 1.0, 16);
    assertEquals(first, second);
    assertNotNull(first);
    for (int x = 0; x < 64; x++) {
      for (int z = 0; z < 64; z++) {
        assertEquals(-1, RegionMath.selectResource(5L, 5L, x, z, List.of(), 0.0));
      }
    }
    assertNull(RegionMath.findNearest(5L, 5L, 0, 0, 0, List.of(), 0.0, 4));
  }

  @Test
  void bearingNamesTheCompassPoint() {
    assertEquals("north", RegionMath.bearing(0, -100));
    assertEquals("north_east", RegionMath.bearing(100, -100));
    assertEquals("east", RegionMath.bearing(100, 0));
    assertEquals("south_east", RegionMath.bearing(100, 100));
    assertEquals("south", RegionMath.bearing(0, 100));
    assertEquals("south_west", RegionMath.bearing(-100, 100));
    assertEquals("west", RegionMath.bearing(-100, 0));
    assertEquals("north_west", RegionMath.bearing(-100, -100));
    assertEquals("here", RegionMath.bearing(0, 0));
  }

  @Test
  void bearingRoundsToTheNearestPoint() {
    assertEquals("north", RegionMath.bearing(20, -100));
    assertEquals("north_east", RegionMath.bearing(50, -100));
    assertEquals("east", RegionMath.bearing(100, -20));
  }

  @Test
  void regionCentreIsHalfARegionFromItsEdge() {
    assertEquals(64, RegionMath.regionCentre(0, 8));
    assertEquals(192, RegionMath.regionCentre(1, 8));
    assertEquals(-64, RegionMath.regionCentre(-1, 8));
  }

  private static long distanceSquared(int x1, int z1, int x2, int z2) {
    long dx = x2 - x1;
    long dz = z2 - z1;
    return dx * dx + dz * dz;
  }
}
