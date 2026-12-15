package dev.cjber.regionalresources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.cjber.regionalresources.world.RegionMath;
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
}
