package tschipp.carryon.pnx;

import org.powernukkitx.Player;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockEntityHolder;
import org.powernukkitx.blockentity.BlockEntity;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.entity.item.EntityAreaEffectCloud;
import org.powernukkitx.entity.item.EntityFireworksRocket;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.entity.item.EntityPainting;
import org.powernukkitx.entity.item.EntityXpOrb;
import org.powernukkitx.entity.projectile.EntityProjectile;
import org.powernukkitx.event.block.BlockPlaceEvent;
import org.powernukkitx.item.Item;
import org.powernukkitx.item.ItemBlock;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Sound;
import org.powernukkitx.level.format.IChunk;
import org.powernukkitx.math.BlockFace;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.nbt.tag.CompoundTag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Placement logic, ported from the Java edition's PlacementHandler.
 * Blocks are placed through the vanilla {@link Block#place} path with a
 * virtual (never-in-inventory) block item that carries the stored block
 * entity NBT, so per-block facing, chest pairing and protection-plugin
 * vetoes via {@link BlockPlaceEvent} behave exactly like normal placement.
 * If placement is refused the object stays carried - it is never lost or
 * duplicated.
 */
public class PlacementHandler {

    private final CarryOnPNXPlugin plugin;
    private final CarryConfig config;
    private final CarryManager manager;
    private final ListHandler lists;

    public PlacementHandler(CarryOnPNXPlugin plugin, CarryConfig config, CarryManager manager, ListHandler lists) {
        this.plugin = plugin;
        this.config = config;
        this.manager = manager;
        this.lists = lists;
    }

    // ------------------------------------------------------------------
    // Block placement (right-click a block face while carrying a block)
    // ------------------------------------------------------------------

    public boolean tryPlaceBlock(Player player, Block clicked, BlockFace face) {
        CarryData data = manager.get(player);
        if (!data.isCarrying(CarryData.CarryType.BLOCK)) {
            return false;
        }
        if (manager.isOnCooldown(player)) {
            return false;
        }
        if (!player.getInventory().getItemInMainHand().isNull()) {
            return false;
        }
        Level level = player.getLevel();
        Block targetPos = clicked.canBeReplaced() ? clicked : clicked.getSide(face);
        if (!level.isYInRange(targetPos.getFloorY())) {
            failSound(player);
            return false;
        }
        Block dest = level.getBlock(targetPos);
        if (!dest.canBeReplaced() && !dest.getId().equals(data.blockState.getIdentifier())) {
            failSound(player);
            return false;
        }
        boolean placed = placeBlockAt(player, targetPos, clicked, face, data, true);
        if (!placed) {
            failSound(player);
            return false;
        }
        String name = data.blockState.toBlock().getName();
        manager.clearCarrying(player);
        level.addSound(targetPos, Sound.RANDOM_POP, 1.0f, 0.8f);
        player.sendActionBar(plugin.getMessages().get("placed-block", name));
        return true;
    }

    /**
     * Places the carried block at {@code targetPos} through the vanilla
     * placement path. Returns false (keeping the block carried) when the
     * position is obstructed or a protection plugin vetoes the placement.
     */
    boolean placeBlockAt(Player player, Block targetPos, Block clicked, BlockFace face, CarryData data, boolean fireEvent) {
        Level level = player.getLevel();
        Block hand = data.blockState.toBlock();
        hand.position(targetPos);

        ItemBlock item = new ItemBlock(hand);
        if (data.blockEntityNbt != null) {
            item.setCustomBlockData(data.blockEntityNbt.copy());
        }

        if (!hand.canPassThrough() && hand.getBoundingBox() != null) {
            int realCount = 0;
            for (Entity e : level.getCollidingEntities(hand.getBoundingBox())) {
                if (e instanceof EntityProjectile || e instanceof EntityItem || e instanceof EntityXpOrb
                        || e instanceof EntityAreaEffectCloud || e instanceof EntityFireworksRocket
                        || e instanceof EntityPainting || e == player
                        || (e instanceof Player p && p.isSpectator())
                        || e.hasTag(CarryManager.DISPLAY_TAG)) {
                    continue;
                }
                realCount++;
            }
            if (realCount > 0) {
                return false;
            }
        }

        Block replaced = level.getBlock(targetPos);
        if (fireEvent) {
            BlockPlaceEvent event = new BlockPlaceEvent(player, hand, replaced, clicked, item);
            plugin.getServer().getPluginManager().callEvent(event);
            if (event.isCancelled()) {
                return false;
            }
        }

        boolean placed;
        try {
            placed = hand.place(item, replaced, clicked, face, 0.5, 0.5, 0.5, player);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to place carried block " + hand.getId() + ": " + e.getMessage());
            placed = false;
        }
        if (!placed) {
            Block now = level.getBlock(targetPos);
            if (now != null && !now.isAir() && now.getId().equals(data.blockState.getIdentifier())) {
                level.setBlock(targetPos, replaced, true, true);
            }
            return false;
        }

        // Some Block.place implementations create an empty block entity and
        // ignore item block data (e.g. beacon). Restore the stored data if
        // no block entity was created at all.
        if (data.blockEntityNbt != null) {
            Block placedBlock = level.getBlock(targetPos);
            if (placedBlock instanceof BlockEntityHolder && level.getBlockEntity(placedBlock) == null) {
                try {
                    ((BlockEntityHolder) placedBlock).createBlockEntity(data.blockEntityNbt.copy());
                } catch (Exception e) {
                    plugin.getLogger().warning("Could not restore block entity data at "
                            + placedBlock.getLocationHash() + ": " + e.getMessage());
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------
    // Entity placement (right-click a block while carrying an entity/player)
    // ------------------------------------------------------------------

    public boolean tryPlaceEntity(Player player, Block clicked, BlockFace face) {
        CarryData data = manager.get(player);
        if (!data.isCarrying(CarryData.CarryType.ENTITY) && !data.isCarrying(CarryData.CarryType.PLAYER)) {
            return false;
        }
        if (manager.isOnCooldown(player)) {
            return false;
        }
        Level level = player.getLevel();
        Block targetPos = clicked.canBeReplaced() ? clicked : clicked.getSide(face);
        if (!level.isYInRange(targetPos.getFloorY())) {
            failSound(player);
            return false;
        }
        Block dest = level.getBlock(targetPos);
        if (!dest.canBeReplaced()) {
            failSound(player);
            return false;
        }
        Vector3 pos = new Vector3(targetPos.getFloorX() + 0.5, targetPos.getFloorY(), targetPos.getFloorZ() + 0.5);

        if (data.isCarrying(CarryData.CarryType.PLAYER)) {
            Player carried = manager.findPlayer(data.carriedPlayerUuid);
            if (carried == null || !carried.isOnline()) {
                manager.clearCarrying(player);
                return false;
            }
            String carriedName = carried.getName();
            manager.clearCarrying(player);
            carried.setPositionAndRotation(pos, carried.getLocation().getYaw(), carried.getLocation().getPitch(), carried.getLocation().getHeadYaw());
            carried.resetFallDistance();
            player.sendActionBar(plugin.getMessages().get("placed-player", carriedName));
            return true;
        }

        Entity entity = spawnCarriedEntity(level, pos, data);
        if (entity == null) {
            failSound(player);
            return false;
        }
        String name = PickupHandler.prettyName(data.entityIdentifier);
        manager.clearCarrying(player);
        level.addSound(pos, Sound.RANDOM_POP, 1.0f, 0.8f);
        player.sendActionBar(plugin.getMessages().get("placed-entity", name));
        return true;
    }

    Entity spawnCarriedEntity(Level level, Vector3 pos, CarryData data) {
        if (data.entityNbt == null || data.entityIdentifier == null) {
            return null;
        }
        CompoundTag nbt = data.entityNbt.copy();
        CompoundTag defaults = Entity.getDefaultNBT(pos);
        nbt.putList("Pos", defaults.getList("Pos", org.powernukkitx.nbt.tag.DoubleTag.class));
        nbt.putList("Motion", defaults.getList("Motion", org.powernukkitx.nbt.tag.DoubleTag.class));
        IChunk chunk = level.getChunk((int) Math.floor(pos.x) >> 4, (int) Math.floor(pos.z) >> 4, true);
        if (chunk == null) {
            return null;
        }
        Entity entity;
        try {
            entity = Entity.createEntity(data.entityIdentifier, chunk, nbt);
        } catch (Exception e) {
            plugin.getLogger().warning("Could not recreate carried entity " + data.entityIdentifier + ": " + e.getMessage());
            return null;
        }
        if (entity == null) {
            return null;
        }
        entity.spawnToAll();
        return entity;
    }

    // ------------------------------------------------------------------
    // Stacking (right-click an entity while carrying an entity/player)
    // ------------------------------------------------------------------

    public boolean tryStackEntity(Player player, Entity clicked) {
        CarryConfig.Settings s = config.settings;
        if (!s.stackableEntities) {
            return false;
        }
        CarryData data = manager.get(player);
        if (!data.isCarrying(CarryData.CarryType.ENTITY) && !data.isCarrying(CarryData.CarryType.PLAYER)) {
            return false;
        }
        if (manager.isOnCooldown(player)) {
            return false;
        }
        if (clicked == null || clicked == player || clicked.isClosed() || !clicked.isAlive()
                || clicked.hasTag(CarryManager.DISPLAY_TAG)) {
            return false;
        }

        Entity root = clicked;
        int guard = 0;
        while (root.getRiding() != null && guard++ < 64) {
            root = root.getRiding();
        }
        Entity top = clicked;
        guard = 0;
        while (guard++ < 64) {
            Entity next = topPassengerOf(top);
            if (next == null || next == top) {
                break;
            }
            top = next;
        }

        if (manager.getStackHeight(root) >= Math.max(1, s.maxEntityStackLimit) - 1) {
            failSound(player);
            return true;
        }
        if (!lists.isStackingPermitted(top, s)) {
            failSound(player);
            return true;
        }

        if (data.isCarrying(CarryData.CarryType.PLAYER)) {
            Player carried = manager.findPlayer(data.carriedPlayerUuid);
            if (carried == null || !carried.isOnline()) {
                manager.clearCarrying(player);
                return true;
            }
            manager.clearCarrying(player);
            Vector3 topPos = top.getVector3();
            carried.setPositionAndRotation(new Vector3(topPos.x, topPos.y + top.getHeight(), topPos.z),
                    carried.getLocation().getYaw(), 0, carried.getLocation().getYaw());
            manager.addVirtualStack(carried, top, player.getUniqueId(), false);
            player.sendActionBar(plugin.getMessages().get("stacked", carried.getName()));
            return true;
        }

        Level level = player.getLevel();
        Vector3 topPos = top.getVector3();
        Vector3 spawnPos = new Vector3(topPos.x, topPos.y + top.getHeight() + 1.0, topPos.z);
        Entity held = spawnCarriedEntity(level, spawnPos, data);
        if (held == null) {
            failSound(player);
            return true;
        }

        if (s.entitySizeMattersStacking) {
            double heldArea = held.getWidth() * held.getHeight();
            double topArea = top.getWidth() * top.getHeight();
            if (heldArea > topArea) {
                CarryManager.removeEntity(held);
                failSound(player);
                return true;
            }
        }

        boolean mounted = false;
        try {
            mounted = top.mountEntity(held);
        } catch (Exception ignored) {
            mounted = false;
        }
        if (!mounted) {
            held.setImmobile(true);
            held.setPositionAndRotation(new Vector3(topPos.x, topPos.y + top.getHeight(), topPos.z),
                    top.getLocation().getYaw(), 0);
        }
        manager.addVirtualStack(held, top, player.getUniqueId(), mounted);
        String name = PickupHandler.prettyName(data.entityIdentifier);
        manager.clearCarrying(player);
        level.addSound(topPos, Sound.RANDOM_POP, 1.0f, 1.2f);
        player.sendActionBar(plugin.getMessages().get("stacked", name));
        return true;
    }

    private Entity topPassengerOf(Entity entity) {
        if (!entity.getPassengers().isEmpty()) {
            return entity.getPassengers().get(0);
        }
        // Virtual stacks are not visible through getPassengers().
        for (CarryManager.VirtualStack stack : manager.allStacks()) {
            if (stack.base == entity) {
                return stack.held;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Dropping (death, disconnect, spectator, /carryon place)
    // ------------------------------------------------------------------

    public void dropCarried(Player player) {
        CarryData data = manager.get(player);
        if (!data.isCarrying()) {
            return;
        }
        Level level = player.getLevel();
        if (data.isCarrying(CarryData.CarryType.BLOCK)) {
            Block dest = findFreeBlockPosition(player);
            boolean placed = false;
            if (dest != null) {
                Block below = dest.getSide(BlockFace.DOWN);
                placed = placeBlockAt(player, dest, below, BlockFace.UP, data, false);
            }
            if (!placed) {
                Item item = data.blockState.toItem();
                if (item != null && !item.isNull()) {
                    if (data.blockEntityNbt != null) {
                        item.setCustomBlockData(data.blockEntityNbt.copy());
                    }
                    Vector3 pos = player.getVector3();
                    level.dropItem(new Vector3(pos.x, pos.y + 0.5, pos.z), item);
                }
            }
        } else if (data.isCarrying(CarryData.CarryType.ENTITY)) {
            Vector3 pos = findFreeEntityPosition(player);
            Entity entity = spawnCarriedEntity(level, pos, data);
            if (entity == null) {
                plugin.getLogger().warning("Carried entity " + data.entityIdentifier + " could not be placed for " + player.getName());
            }
        } else if (data.isCarrying(CarryData.CarryType.PLAYER)) {
            Player carried = manager.findPlayer(data.carriedPlayerUuid);
            if (carried != null && carried.isOnline()) {
                Vector3 pos = findFreeEntityPosition(player);
                carried.setPositionAndRotation(pos, carried.getLocation().getYaw(), carried.getLocation().getPitch(), carried.getLocation().getHeadYaw());
                carried.resetFallDistance();
            }
        }
        manager.clearCarrying(player);
    }

    private Block findFreeBlockPosition(Player player) {
        Level level = player.getLevel();
        Block center = level.getBlock(player.getFloorX(), player.getFloorY(), player.getFloorZ());
        List<Block> candidates = new ArrayList<>();
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    int x = center.getFloorX() + dx;
                    int y = center.getFloorY() + dy;
                    int z = center.getFloorZ() + dz;
                    if (level.isYInRange(y)) {
                        candidates.add(level.getBlock(x, y, z));
                    }
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(b -> player.getVector3().distanceSquared(new Vector3(b.getFloorX() + 0.5, b.getFloorY() + 0.5, b.getFloorZ() + 0.5))));
        for (Block candidate : candidates) {
            if (candidate.canBeReplaced()) {
                return candidate;
            }
        }
        return null;
    }

    private Vector3 findFreeEntityPosition(Player player) {
        Level level = player.getLevel();
        Block center = level.getBlock(player.getFloorX(), player.getFloorY(), player.getFloorZ());
        List<Block> candidates = new ArrayList<>();
        for (int dy = -1; dy <= 2; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    int x = center.getFloorX() + dx;
                    int y = center.getFloorY() + dy;
                    int z = center.getFloorZ() + dz;
                    if (level.isYInRange(y)) {
                        candidates.add(level.getBlock(x, y, z));
                    }
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(b -> player.getVector3().distanceSquared(new Vector3(b.getFloorX() + 0.5, b.getFloorY(), b.getFloorZ() + 0.5))));
        for (Block candidate : candidates) {
            if (candidate.canBeReplaced()) {
                return new Vector3(candidate.getFloorX() + 0.5, candidate.getFloorY(), candidate.getFloorZ() + 0.5);
            }
        }
        Vector3 pos = player.getVector3();
        return new Vector3(pos.x, pos.y, pos.z);
    }

    private void failSound(Player player) {
        player.getLevel().addSound(player.getVector3(), Sound.LIQUID_LAVAPOP, 0.5f, 0.5f);
    }
}
