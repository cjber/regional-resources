package dev.cjber.regionalresources.item;

import dev.cjber.regionalresources.RegionalResources;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import dev.cjber.regionalresources.world.RegionSearch;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

/**
 * Finds the nearest region locked to a chosen resource. Sneak and use to pick the resource, use to
 * read the direction and distance. While held, it draws the borders of the region the player is in.
 */
public final class ProspectorsCompassItem extends Item {
  private static final String TARGET_KEY = "regionalresources_target";
  private static final int COOLDOWN_TICKS = 20;
  private static final int BORDER_PERIOD_TICKS = 10;
  private static final int BORDER_REACH = 24;
  private static final int BORDER_HALF_LENGTH = 16;
  private static final DustParticleOptions BORDER_PARTICLE =
      new DustParticleOptions(new Vector3f(0.95f, 0.7f, 0.2f), 1.2f);

  public ProspectorsCompassItem(Properties properties) {
    super(properties);
  }

  /** The resource id the compass is tuned to, or an empty string. */
  public static String target(ItemStack stack) {
    CustomData data = stack.get(DataComponents.CUSTOM_DATA);
    return data == null ? "" : data.copyTag().getString(TARGET_KEY);
  }

  public static void setTarget(ItemStack stack, String id) {
    CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(TARGET_KEY, id));
  }

  /**
   * The resource after the current one in the list, wrapping round; the first when the current id
   * is not in the list.
   */
  public static ResourceConfig next(List<ResourceConfig> available, String currentId) {
    int current = -1;
    for (int i = 0; i < available.size(); i++) {
      if (available.get(i).id.equals(currentId)) {
        current = i;
      }
    }
    return available.get((current + 1) % available.size());
  }

  @Override
  public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
    ItemStack stack = player.getItemInHand(hand);
    if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
      prospect(serverLevel, serverPlayer, stack);
      serverPlayer.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
    }
    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
  }

  private static void prospect(ServerLevel level, ServerPlayer player, ItemStack stack) {
    RegionalConfig config = RegionalResources.config();
    List<ResourceConfig> available = RegionSearch.resourcesIn(config, level);
    if (available.isEmpty()) {
      message(
          player,
          Component.translatableWithFallback(
              "item.regionalresources.prospectors_compass.no_resources",
              "No resources are configured for this dimension."));
      return;
    }
    String targetId = target(stack);
    ResourceConfig current = null;
    for (ResourceConfig resource : available) {
      if (resource.id.equals(targetId)) {
        current = resource;
      }
    }
    if (current == null || player.isShiftKeyDown()) {
      ResourceConfig tuned = next(available, targetId);
      setTarget(stack, tuned.id);
      message(
          player,
          Component.translatableWithFallback(
              "item.regionalresources.prospectors_compass.tuned", "Tuned to %s.", tuned.id));
      return;
    }
    BlockPos from = player.blockPosition();
    RegionSearch.Nearest nearest =
        RegionSearch.nearest(level, config, current, from, config.maxFindRadius);
    if (nearest == null) {
      message(
          player,
          Component.translatableWithFallback(
              "item.regionalresources.prospectors_compass.none",
              "No %s region within %s regions of here.",
              current.id,
              config.maxFindRadius));
      return;
    }
    String bearing = nearest.bearing(from);
    message(
        player,
        Component.translatableWithFallback(
            "item.regionalresources.prospectors_compass.found",
            "%s region %s, %s: %s blocks %s",
            current.id,
            nearest.regionX(),
            nearest.regionZ(),
            nearest.distance(),
            Component.translatableWithFallback(
                "direction.regionalresources." + bearing, bearing.replace('_', '-'))));
  }

  private static void message(ServerPlayer player, Component text) {
    player.displayClientMessage(text, true);
  }

  @Override
  public void inventoryTick(
      ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
    if ((isSelected || slotId == Inventory.SLOT_OFFHAND)
        && level instanceof ServerLevel serverLevel
        && entity instanceof ServerPlayer player
        && level.getGameTime() % BORDER_PERIOD_TICKS == 0) {
      drawBorders(serverLevel, player, RegionalResources.config().regionChunks);
    }
  }

  /** Dust along the edges of the player's region that are within reach. */
  private static void drawBorders(ServerLevel level, ServerPlayer player, int regionChunks) {
    int size = Math.max(1, regionChunks) * 16;
    int minX = Math.floorDiv(player.getBlockX(), size) * size;
    int minZ = Math.floorDiv(player.getBlockZ(), size) * size;
    for (int edge : new int[] {minX, minX + size}) {
      if (Math.abs(player.getX() - edge) <= BORDER_REACH) {
        for (int along = -BORDER_HALF_LENGTH; along <= BORDER_HALF_LENGTH; along += 2) {
          int z = player.getBlockZ() + along;
          if (z >= minZ && z <= minZ + size) {
            borderColumn(level, player, edge, z);
          }
        }
      }
    }
    for (int edge : new int[] {minZ, minZ + size}) {
      if (Math.abs(player.getZ() - edge) <= BORDER_REACH) {
        for (int along = -BORDER_HALF_LENGTH; along <= BORDER_HALF_LENGTH; along += 2) {
          int x = player.getBlockX() + along;
          if (x >= minX && x <= minX + size) {
            borderColumn(level, player, x, edge);
          }
        }
      }
    }
  }

  private static void borderColumn(ServerLevel level, ServerPlayer player, double x, double z) {
    for (int dy = -2; dy <= 4; dy += 2) {
      level.sendParticles(
          player, BORDER_PARTICLE, false, x, player.getY() + dy, z, 1, 0.0, 0.0, 0.0, 0.0);
    }
  }

  @Override
  public void appendHoverText(
      ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
    String id = target(stack);
    tooltip.add(
        id.isEmpty()
            ? Component.translatable("item.regionalresources.prospectors_compass.untuned")
            : Component.translatable("item.regionalresources.prospectors_compass.tooltip", id));
  }
}
