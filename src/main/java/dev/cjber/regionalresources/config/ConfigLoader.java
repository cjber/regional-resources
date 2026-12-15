package dev.cjber.regionalresources.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

/** Reads and writes config/regional-resources.json. */
public final class ConfigLoader {
  public static final String FILE_NAME = "regional-resources.json";
  private static final Gson GSON =
      new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

  private ConfigLoader() {}

  public static RegionalConfig parse(String json) {
    RegionalConfig config = GSON.fromJson(json, RegionalConfig.class);
    if (config == null) {
      throw new JsonParseException("Config is empty");
    }
    config.normalize();
    return config;
  }

  public static String toJson(RegionalConfig config) {
    return GSON.toJson(config) + System.lineSeparator();
  }
}
