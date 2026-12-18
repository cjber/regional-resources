package dev.cjber.regionalresources.config;

import java.util.ArrayList;
import java.util.List;

/** One configured resource that can claim a chunk region. */
public final class ResourceConfig {
  public String id = "";
  public String type = "ore";
  public String block = "";
  public String deepslateBlock = "";
  public double weight = 1.0;
  public int minY = -64;
  public int maxY = 64;
  public int clusterSize = 16;
  public int clustersPerChunk = 1;
  public List<String> replace = new ArrayList<>();
  public List<String> biomes = new ArrayList<>();

  /**
   * When true, an ore checks the biome list at the surface of each column. When false it checks the
   * 3D biome at the ore block's own position.
   */
  public boolean surfaceBiome = true;

  public boolean isOre() {
    return "ore".equals(type);
  }

  public boolean isCrop() {
    return "crop".equals(type);
  }
}
