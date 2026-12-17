package dev.cjber.regionalresources.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.cjber.regionalresources.RegionalResources;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import dev.cjber.regionalresources.world.RegionMath;
import dev.cjber.regionalresources.world.RegionSearch;
import dev.cjber.regionalresources.world.RegionalFeature;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

public final class RegionalCommands {
  public static final int DEFAULT_FIND_RADIUS = 32;

  private RegionalCommands() {}

  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    dispatcher.register(
        Commands.literal("regional_resources")
            .then(
                Commands.literal("reload")
                    .requires(source -> source.hasPermission(2))
                    .executes(context -> reload(context)))
            .then(Commands.literal("info").executes(context -> info(context)))
            .then(
                Commands.literal("find")
                    .then(
                        Commands.argument("resource", StringArgumentType.word())
                            .suggests((context, builder) -> {
                              for (ResourceConfig resource : RegionalResources.config().resources) {
                                builder.suggest(resource.id);
                              }
                              return builder.buildFuture();
                            })
                            .executes(context ->
                                find(
                                    context,
                                    Math.min(
                                        DEFAULT_FIND_RADIUS,
                                        RegionalResources.config().maxFindRadius)))
                            .then(
                                Commands.argument("radius", IntegerArgumentType.integer(1))
                                    .executes(context ->
                                        find(
                                            context,
                                            IntegerArgumentType.getInteger(context, "radius")))))));
  }

  private static int reload(CommandContext<CommandSourceStack> context) {
    boolean reloaded = RegionalResources.reloadConfig();
    if (reloaded) {
      int count = RegionalResources.config().resources.size();
      context
          .getSource()
          .sendSuccess(
              () ->
                  Component.translatableWithFallback(
                      "commands.regionalresources.reload.success",
                      "Regional Resources config reloaded with %s resources.",
                      count),
              false);
      return 1;
    }
    context
        .getSource()
        .sendSuccess(
            () ->
                Component.translatableWithFallback(
                    "commands.regionalresources.reload.failed",
                    "Regional Resources config failed to load; keeping the previous config."),
            false);
    return 0;
  }

  private static int info(CommandContext<CommandSourceStack> context) {
    CommandSourceStack source = context.getSource();
    ServerLevel level = source.getLevel();
    BlockPos pos = BlockPos.containing(source.getPosition());
    int chunkX = Math.floorDiv(pos.getX(), 16);
    int chunkZ = Math.floorDiv(pos.getZ(), 16);
    RegionalConfig config = RegionalResources.config();
    RegionMath.RegionKey region = RegionMath.regionOf(chunkX, chunkZ, config.regionChunks);
    int selected =
        RegionMath.selectResource(
            level.getSeed(),
            config.salt,
            region.x(),
            region.z(),
            RegionalResources.weightedResources(config, RegionSearch.dimensionOf(level)),
            config.emptyWeight);
    Component resource =
        selected >= 0 && selected < config.resources.size()
            ? resourceLabel(config.resources.get(selected))
            : Component.translatableWithFallback("commands.regionalresources.none", "none");
    boolean allowed =
        selected < 0
            || selected >= config.resources.size()
            || biomeAllows(level, chunkX, chunkZ, config.resources.get(selected));
    String key =
        allowed ? "commands.regionalresources.info" : "commands.regionalresources.info.restricted";
    String fallback =
        allowed
            ? "Chunk %s, %s is in region %s, %s with resource: %s."
            : "Chunk %s, %s is in region %s, %s with resource: %s (does not generate in this biome).";
    Component message =
        Component.translatableWithFallback(
            key, fallback, chunkX, chunkZ, region.x(), region.z(), resource);
    source.sendSuccess(() -> message, false);
    return 1;
  }

  private static int find(CommandContext<CommandSourceStack> context, int radius) {
    CommandSourceStack source = context.getSource();
    String resourceId = StringArgumentType.getString(context, "resource");
    RegionalConfig config = RegionalResources.config();
    ResourceConfig chosen = null;
    for (ResourceConfig resource : config.resources) {
      if (resource.id.equals(resourceId)) {
        chosen = resource;
        break;
      }
    }
    if (chosen == null) {
      List<String> ids = new ArrayList<>();
      for (ResourceConfig resource : config.resources) {
        ids.add(resource.id);
      }
      String configured = ids.isEmpty() ? "none" : String.join(", ", ids);
      source.sendFailure(
          Component.translatableWithFallback(
              "commands.regionalresources.find.unknown",
              "Unknown resource %s. Configured resources: %s.",
              resourceId,
              configured));
      return 0;
    }
    ServerLevel level = source.getLevel();
    if (!chosen.dimension.equals(RegionSearch.dimensionOf(level))) {
      source.sendFailure(
          Component.translatableWithFallback(
              "commands.regionalresources.find.dimension",
              "%s does not generate in this dimension.",
              chosen.id));
      return 0;
    }
    if (radius > config.maxFindRadius) {
      source.sendFailure(
          Component.translatableWithFallback(
              "commands.regionalresources.find.radius",
              "The search radius is capped at %s regions on this server.",
              config.maxFindRadius));
      return 0;
    }
    BlockPos pos = BlockPos.containing(source.getPosition());
    RegionSearch.Nearest nearest = RegionSearch.nearest(level, config, chosen, pos, radius);
    Component label = resourceLabel(chosen);
    if (nearest == null) {
      source.sendFailure(
          Component.translatableWithFallback(
              "commands.regionalresources.find.none",
              "No %s region within %s regions of here.",
              label,
              radius));
      return 0;
    }
    source.sendSuccess(
        () ->
            Component.translatableWithFallback(
                "commands.regionalresources.find.found",
                "Nearest %s is in region %s, %s around block %s, %s (%s blocks away).",
                label,
                nearest.regionX(),
                nearest.regionZ(),
                nearest.centreX(),
                nearest.centreZ(),
                nearest.distance()),
        false);
    return 1;
  }

  private static boolean biomeAllows(
      ServerLevel level, int chunkX, int chunkZ, ResourceConfig resource) {
    if (resource.biomes == null || resource.biomes.isEmpty()) {
      return true;
    }
    int sampleX = chunkX * 16 + 8;
    int sampleZ = chunkZ * 16 + 8;
    int sampleY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, sampleX, sampleZ);
    Holder<Biome> biome = level.getBiome(new BlockPos(sampleX, sampleY, sampleZ));
    return RegionalFeature.biomeAllowed(biome, resource.biomes);
  }

  private static Component resourceLabel(ResourceConfig resource) {
    return Component.translatableWithFallback(
        "commands.regionalresources.resource", "%s (%s)", resource.id, resource.type);
  }
}
