package dev.cjber.regionalresources.command;

import com.mojang.brigadier.CommandDispatcher;
import dev.cjber.regionalresources.RegionalResources;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import dev.cjber.regionalresources.world.RegionMath;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

public final class RegionalCommands {
  private RegionalCommands() {}

  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    dispatcher.register(
        Commands.literal("regional_resources")
            .then(
                Commands.literal("reload")
                    .requires(source -> source.hasPermission(2))
                    .executes(context -> {
                      boolean reloaded = RegionalResources.reloadConfig();
                      context
                          .getSource()
                          .sendSuccess(
                              () ->
                                  Component.literal(
                                      reloaded
                                          ? "Regional Resources config reloaded."
                                          : "Regional Resources config failed to load; keeping the previous config."),
                              false);
                      return reloaded ? 1 : 0;
                    }))
            .then(
                Commands.literal("info")
                    .executes(context -> {
                      CommandSourceStack source = context.getSource();
                      ServerLevel level = source.getLevel();
                      BlockPos pos = BlockPos.containing(source.getPosition());
                      int chunkX = Math.floorDiv(pos.getX(), 16);
                      int chunkZ = Math.floorDiv(pos.getZ(), 16);
                      RegionalConfig config = RegionalResources.config();
                      RegionMath.RegionKey region =
                          RegionMath.regionOf(chunkX, chunkZ, config.regionChunks);
                      int selected =
                          RegionMath.selectResource(
                              level.getSeed(),
                              config.salt,
                              region.x(),
                              region.z(),
                              RegionalResources.weightedResources(config),
                              config.emptyWeight);
                      String resource = "none";
                      if (selected >= 0 && selected < config.resources.size()) {
                        ResourceConfig chosen = config.resources.get(selected);
                        resource = chosen.id + " (" + chosen.type + ")";
                      }
                      String message =
                          "Chunk "
                              + chunkX
                              + ", "
                              + chunkZ
                              + " is in region "
                              + region.x()
                              + ", "
                              + region.z()
                              + " with resource: "
                              + resource
                              + ".";
                      source.sendSuccess(() -> Component.literal(message), false);
                      return 1;
                    })));
  }
}
