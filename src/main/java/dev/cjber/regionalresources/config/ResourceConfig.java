package dev.cjber.regionalresources.config;

import java.util.ArrayList;
import java.util.List;

/** One configured resource that can claim a chunk region. */
public final class ResourceConfig {
  public static final String OVERWORLD = "minecraft:overworld";
  public static final String NETHER = "minecraft:the_nether";

  public String id = "";
  public String type = "ore";

  /** Dimension the resource generates in: minecraft:overworld or minecraft:the_nether. */
  public String dimension = OVERWORLD;

  public String block = "";
  public String deepslateBlock = "";
  public double weight = 1.0;
  public int minY = -64;
  public int maxY = 64;
  public int clusterSize = 16;
  public int clustersPerChunk = 1;
  public List<String> replace = new ArrayList<>();
  public List<String> biomes = new ArrayList<>();

  public boolean isOre() {
    return "ore".equals(type);
  }

  public boolean isCrop() {
    return "crop".equals(type);
  }
}
