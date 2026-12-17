package dev.cjber.regionalresources.client;

import net.fabricmc.api.ClientModInitializer;

/** Client entrypoint; it only wires the development screenshot mode. */
public final class RegionalResourcesClient implements ClientModInitializer {
  @Override
  public void onInitializeClient() {
    ScreenshotMode.init();
  }
}
