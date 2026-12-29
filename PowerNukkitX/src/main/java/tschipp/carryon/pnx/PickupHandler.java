package tschipp.carryon.pnx;

import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockEntityHolder;
import org.powernukkitx.block.BlockID;
import org.powernukkitx.blockentity.BlockEntity;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.entity.item.EntityFallingBlock;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.entity.item.EntityXpOrb;
import org.powernukkitx.entity.mob.EntityMob;
import org.powernukkitx.entity.projectile.EntityProjectile;
import org.powernukkitx.event.block.BlockBreakEvent;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.nbt.tag.CompoundTag;

import java.util.ArrayList;

/**
 * Pickup logic, ported from the Java edition's PickupHandler.
 * Differences imposed by Bedrock/PowerNukkitX:
 * <ul>
 *   <li>The rebindable client keybind cannot exist server-side; sneaking
 *       ({@link Player#isSneaking()}) is the carry signal instead, matching
 *       the Java default of Left Shift.</li>
 *   <li>Scripts and custom pickup conditions are Java-edition features and
 *       are not part of this port (see README).</li>
 *   <li>A carried player cannot use the riding system (players are not
 *       rideable vehicles in Bedrock), so they are pinned above the carrier
 *       by the tick task instead.</li>
 * </ul>
 */
public class PickupHandler {

    private final CarryOnPNXPlugin plugin;
    private final CarryConfig config;
    private final CarryManager manager;
    private final ListHandler lists;

    public PickupHandler(CarryOnPNXPlugin plugin, CarryConfig config, CarryManager manager, ListHandler lists) {
        this.plugin = plugin;
        this.config = config;
        this.manager = manager;
        this.lists = lists;
    }

    public boolean canCarryGeneral(Player player) {
        CarryConfig.Settings s = config.settings;
        if (!player.getInventory().getItemInMainHand().isNull() || !player.getInventory().getItemInOffhand().isNull()) {
            return false;
        }
        if (manager.isCarrying(player)) {
            return false;
        }
        if (s.requireSneakToPickup && !player.isSneaking()) {
            return false;
        }
        if (player.isSpectator() || player.isAdventure()) {
            return false;
        }
        if (manager.isOnCooldown(player)) {
            return false;
        }
        return true;
    }

    private boolean isBlockInDistance(Player player, Block block) {
        double maxDistance = effectiveMaxDistance(player);
        Vector3 center = new Vector3(block.getFloorX() + 0.5, block.getFloorY() + 0.5, block.getFloorZ() + 0.5);
        return player.getVector3().distanceSquared(center) < maxDistance * maxDistance;
    }

    private boolean isEntityInDistance(Player player, Entity entity) {
        double maxDistance = effectiveMaxDistance(player);
        return player.getVector3().distanceSquared(entity.getVector3()) < maxDistance * maxDistance;
    }

    private double effectiveMaxDistance(Player player) {
        double maxDistance = config.settings.maxDistance;
        if (config.settings.scaleDistance && player.isCreative()) {
            maxDistance *= 13.0 / 7.0;
        }
        return maxDistance;
    }

    private double relativeScale(Player player) {
        if (!config.settings.relativePlayerScale) {
            return 1.0;
        }
        float scale = player.getScale();
        if (scale <= 0) {
            return 1.0;
        }
        return 1.0 / scale;
    }

    // ------------------------------------------------------------------
    // Blocks
    // ------------------------------------------------------------------

    public boolean tryPickUpBlock(Player player, Block block) {
        if (block == null || block.isAir()) {
            return false;
        }
        if (!isBlockInDistance(player, block)) {
            return false;
        }
        if (!canCarryGeneral(player)) {
            return false;
        }
        Level level = player.getLevel();
        if (!level.isYInRange(block.getFloorY())) {
            return false;
        }

        if (!lists.isPermitted(block, config.settings)) {
            return false;
        }

        boolean hasBlockEntityHolder = block instanceof BlockEntityHolder;
        if (!hasBlockEntityHolder && !config.settings.pickupAllBlocks) {
            return false;
        }

        if (block.getHardness() == -1 && !player.isCreative() && !config.settings.pickupUnbreakableBlocks) {
            return false;
        }

        CompoundTag blockEntityNbt = null;
        if (hasBlockEntityHolder) {
            BlockEntity blockEntity = level.getBlockEntity(block);
            if (blockEntity != null) {
                blockEntityNbt = blockEntity.getCleanedNBT();
                if (blockEntityNbt != null && blockEntityNbt.containsString("Lock")) {
                    String lock = blockEntityNbt.getString("Lock");
                    if (lock != null && !lock.isEmpty()) {
                        return false;
                    }
                }
            }
        }

        // Let protection plugins veto the pickup, like upstream's break callback.
        BlockBreakEvent breakEvent = new BlockBreakEvent(player, block, player.getInventory().getItemInMainHand(), Item.EMPTY_ARRAY, false);
        plugin.getServer().getPluginManager().callEvent(breakEvent);
        if (breakEvent.isCancelled()) {
            return false;
        }

        CarryData data = CarryData.forBlock(block.getBlockState(), blockEntityNbt, player.getInventory().getHeldItemIndex());
        level.setBlock(block, Block.get(BlockID.AIR), true, true);
        // setBlock removes the invalidated block entity; make sure nothing is left behind.
        BlockEntity leftover = level.getBlockEntity(block);
        if (leftover != null) {
            leftover.close();
        }

        manager.setCarrying(player, data);
        level.addSound(block, org.powernukkitx.level.Sound.RANDOM_POP, 1.0f, 0.5f);
        player.sendActionBar(plugin.getMessages().get("picked-block", block.getName()));
        return true;
    }

    // ------------------------------------------------------------------
    // Entities
    // ------------------------------------------------------------------

    public boolean tryPickupEntity(Player player, Entity entity) {
        if (entity == null || entity == player) {
            return false;
        }
        if (entity instanceof Player) {
            return tryPickupPlayer(player, (Player) entity);
        }
        if (!isEntityInDistance(player, entity)) {
            return false;
        }
        if (!canCarryGeneral(player)) {
            return false;
        }
        if (entity.isClosed() || !entity.isAlive()) {
            return false;
        }
        if (entity.hasTag(CarryManager.DISPLAY_TAG) || manager.isVirtualStackHeld(entity.getUniqueId())) {
            return false;
        }
        if (!isPickupableEntityKind(entity)) {
            return false;
        }

        String ownerName = entity.getOwnerName();
        if (entity.isTamed() && ownerName != null && !ownerName.isEmpty() && !ownerName.equalsIgnoreCase(player.getName())) {
            return false;
        }

        if (!lists.isPermitted(entity, config.settings)) {
            boolean babyException = config.settings.allowBabies && entity.isBaby();
            if (!babyException) {
                return false;
            }
        }

        if (!player.isCreative()) {
            if (!config.settings.pickupHostileMobs && entity instanceof EntityMob) {
                return false;
            }
            double scale = relativeScale(player);
            if (config.settings.maxEntityHeight < entity.getHeight() * scale
                    || config.settings.maxEntityWidth < entity.getWidth() * scale) {
                return false;
            }
        }

        entity.saveNBT();
        CompoundTag entityNbt = entity.getNbt() == null ? null : entity.getNbt().copy();
        if (entityNbt == null) {
            return false;
        }
        String identifier = entity.getIdentifier();

        // Detach from vehicles/passengers before removing the entity.
        if (entity.getRiding() != null) {
            entity.getRiding().dismountEntity(entity);
        }
        for (Entity passenger : new ArrayList<>(entity.getPassengers())) {
            entity.dismountEntity(passenger);
        }

        CarryManager.removeEntity(entity);
        if (!entity.isClosed()) {
            // Removal was prevented (e.g. a despawn event was cancelled);
            // abort instead of duplicating the entity.
            return false;
        }

        CarryData data = CarryData.forEntity(identifier, entityNbt, player.getInventory().getHeldItemIndex());
        manager.setCarrying(player, data);
        player.sendActionBar(plugin.getMessages().get("picked-entity", prettyName(identifier)));
        return true;
    }

    private boolean isPickupableEntityKind(Entity entity) {
        // Transient entities that cannot meaningfully be carried, mirroring
        // the upstream entity blacklist.
        if (entity instanceof EntityItem || entity instanceof EntityXpOrb
                || entity instanceof EntityProjectile || entity instanceof EntityFallingBlock) {
            return false;
        }
        if (entity instanceof org.powernukkitx.entity.EntityHanging) {
            return false;
        }
        return true;
    }

    public boolean tryPickupPlayer(Player player, Player other) {
        CarryConfig.Settings s = config.settings;
        if (!s.pickupPlayers) {
            return false;
        }
        if (!isEntityInDistance(player, other)) {
            return false;
        }
        if (!canCarryGeneral(player)) {
            return false;
        }
        if (other.isSpectator() || manager.isCarryingPlayer(other) || manager.isCarrying(other)) {
            return false;
        }
        if (!player.isCreative() && other.isCreative()) {
            return false;
        }
        if (other.getRiding() != null) {
            other.getRiding().dismountEntity(other);
        }

        CarryData data = CarryData.forPlayer(other.getUniqueId(), player.getInventory().getHeldItemIndex());
        manager.setCarrying(player, data);
        manager.pinCarriedPlayer(player, other);
        player.sendActionBar(plugin.getMessages().get("picked-player", other.getName()));
        other.sendActionBar(plugin.getMessages().get("picked-player", player.getName()));
        return true;
    }

    static String prettyName(String identifier) {
        if (identifier == null) {
            return "entity";
        }
        String path = identifier.contains(":") ? identifier.split(":", 2)[1] : identifier;
        StringBuilder result = new StringBuilder();
        for (String part : path.split("_")) {
            if (!part.isEmpty()) {
                if (result.length() > 0) {
                    result.append(' ');
                }
                result.append(Character.toUpperCase(part.charAt(0)));
                if (part.length() > 1) {
                    result.append(part.substring(1));
                }
            }
        }
        return result.toString();
    }

}
