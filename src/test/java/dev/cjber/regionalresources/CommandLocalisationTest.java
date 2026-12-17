package dev.cjber.regionalresources;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class CommandLocalisationTest {
  private static final List<String> COMMAND_KEYS =
      List.of(
          "commands.regionalresources.info",
          "commands.regionalresources.info.restricted",
          "commands.regionalresources.reload.success",
          "commands.regionalresources.reload.failed",
          "commands.regionalresources.find.found",
          "commands.regionalresources.find.none",
          "commands.regionalresources.find.unknown",
          "commands.regionalresources.find.dimension",
          "commands.regionalresources.find.radius",
          "item.regionalresources.prospectors_compass",
          "item.regionalresources.prospectors_compass.tuned",
          "item.regionalresources.prospectors_compass.found",
          "item.regionalresources.prospectors_compass.none",
          "item.regionalresources.prospectors_compass.no_resources",
          "item.regionalresources.prospectors_compass.tooltip",
          "item.regionalresources.prospectors_compass.untuned",
          "direction.regionalresources.north",
          "direction.regionalresources.north_east",
          "direction.regionalresources.east",
          "direction.regionalresources.south_east",
          "direction.regionalresources.south",
          "direction.regionalresources.south_west",
          "direction.regionalresources.west",
          "direction.regionalresources.north_west",
          "direction.regionalresources.here",
          "commands.regionalresources.resource",
          "commands.regionalresources.none");

  @Test
  void everyCommandMessageHasAnEnglishTranslation() throws Exception {
    try (InputStream stream =
        CommandLocalisationTest.class.getResourceAsStream(
            "/assets/regionalresources/lang/en_us.json")) {
      assertNotNull(stream, "en_us.json is on the classpath");
      JsonObject lang =
          JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
              .getAsJsonObject();
      for (String key : COMMAND_KEYS) {
        assertTrue(lang.has(key), "en_us.json has " + key);
        assertFalse(lang.get(key).getAsString().isBlank(), key + " is not empty");
      }
    }
  }
}
