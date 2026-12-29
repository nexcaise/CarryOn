package tschipp.carryon.pnx;

import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.BlockFallable;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.entity.effect.Effect;
import org.powernukkitx.entity.effect.EffectType;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.format.IChunk;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.nbt.tag.CompoundTag;
import org.powernukkitx.utils.Config;
import org.powernukkitx.utils.ItemHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Runtime store for carried objects, display entities, virtual entity stacks
 * and persistence across restarts. All access happens on the main plugin
 * thread (event handlers and the repeating tick task).
 */
public class CarryManager {

    public static final String DISPLAY_TAG = "carryon_display";

    private final CarryOnPNXPlugin plugin;
    private final CarryConfig config;
    private final Map<UUID, CarryData> carrying = new HashMap<>();
    private final Map<UUID, VirtualStack> stacks = new HashMap<>();
    private final Map<UUID, Integer> lastActionTicks = new HashMap<>();
    private Config dataConfig;
    private PlacementHandler placementHandler;

    public CarryManager(CarryOnPNXPlugin plugin, CarryConfig config) {
        this.plugin = plugin;
        this.config = config;
    }

    public void setPlacementHandler(PlacementHandler placementHandler) {
        this.placementHandler = placementHandler;
    }

    // ------------------------------------------------------------------
    // Persistence (plugins/CarryOn/carried-data.yml)
    // ------------------------------------------------------------------

    public void loadPersisted() {
        File file = new File(plugin.getDataFolder(), "carried-data.yml");
        dataConfig = new Config(file, Config.YAML);
        for (String key : dataConfig.getSection("players").getKeys(false)) {
            String encoded = dataConfig.getString("players." + key);
            if (encoded == null || encoded.isEmpty()) {
                continue;
            }
            try {
                UUID uuid = UUID.fromString(key);
                byte[] bytes = Base64.getDecoder().decode(encoded);
                CompoundTag tag = Item.parseCompoundTag(bytes);
                if (tag == null) {
                    continue;
                }
                CarryData data = CarryData.fromCompoundTag(tag);
                if (data.isCarrying()) {
                    carrying.put(uuid, data);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Ignoring corrupted carried-data entry for " + key + ": " + e.getMessage());
            }
        }
        // PLAYER entries reference a live player and cannot survive a restart.
        carrying.values().removeIf(d -> d.type == CarryData.CarryType.PLAYER);
    }

    /** Loads a single player's persisted carry data if it is not loaded yet. */
    public void loadPlayer(Player player) {
        if (dataConfig == null || carrying.containsKey(player.getUniqueId())) {
            return;
        }
        String encoded = dataConfig.getString("players." + player.getUniqueId());
        if (encoded == null || encoded.isEmpty()) {
            return;
        }
        try {
            CompoundTag tag = Item.parseCompoundTag(Base64.getDecoder().decode(encoded));
            if (tag == null) {
                return;
            }
            CarryData data = CarryData.fromCompoundTag(tag);
            if (data.isCarrying() && data.type != CarryData.CarryType.PLAYER) {
                carrying.put(player.getUniqueId(), data);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Ignoring corrupted carried-data for " + player.getName() + ": " + e.getMessage());
        }
    }

    public void cleanupChunk(IChunk chunk) {
        if (chunk == null) {
            return;
        }
        for (Entity entity : new ArrayList<>(chunk.getEntities().values())) {
            if (entity.hasTag(DISPLAY_TAG)) {
                removeEntity(entity);
            }
        }
    }

    public void savePlayer(Player player) {
        if (dataConfig == null) {
            return;
        }
        CarryData data = carrying.get(player.getUniqueId());
        if (data == null) {
            dataConfig.remove("players." + player.getUniqueId());
        } else {
            byte[] bytes = Item.AIR.writeCompoundTag(data.toCompoundTag());
            dataConfig.set("players." + player.getUniqueId(), Base64.getEncoder().encodeToString(bytes));
        }
        dataConfig.save();
    }

    // ------------------------------------------------------------------
    // Carrying state
    // ------------------------------------------------------------------

    public CarryData get(Player player) {
        CarryData data = carrying.get(player.getUniqueId());
        return data != null ? data : new CarryData();
    }

    public boolean isCarrying(Player player) {
        CarryData data = carrying.get(player.getUniqueId());
        return data != null && data.isCarrying();
    }

    public boolean isCarryingPlayer(Player player) {
        // true if this player is currently being carried by someone else
        for (CarryData data : carrying.values()) {
            if (data.type == CarryData.CarryType.PLAYER && player.getUniqueId().equals(data.carriedPlayerUuid)) {
                return true;
            }
        }
        return false;
    }

    public Player getCarrierOf(Player carried) {
        for (Map.Entry<UUID, CarryData> entry : carrying.entrySet()) {
            CarryData data = entry.getValue();
            if (data.type == CarryData.CarryType.PLAYER && carried.getUniqueId().equals(data.carriedPlayerUuid)) {
                return Server.getInstance().getOnlinePlayers().get(entry.getKey());
            }
        }
        return null;
    }

    public Player findPlayer(UUID uuid) {
        return uuid == null ? null : Server.getInstance().getOnlinePlayers().get(uuid);
    }

    public void setCarrying(Player player, CarryData data) {
        data.selectedSlot = player.getInventory().getHeldItemIndex();
        carrying.put(player.getUniqueId(), data);
        touchAction(player);
        applySlowness(player, data);
        savePlayer(player);
    }

    /** Clears the carried object without placing it (used by /carryon clear). */
    public void clearCarrying(Player player) {
        CarryData data = carrying.remove(player.getUniqueId());
        if (data != null) {
            removeDisplay(data);
        }
        touchAction(player);
        player.removeEffect(EffectType.SLOWNESS);
        savePlayer(player);
    }

    public void touchAction(Player player) {
        int tick = player.getLevel().getTick();
        lastActionTicks.put(player.getUniqueId(), tick);
        CarryData data = carrying.get(player.getUniqueId());
        if (data != null) {
            data.lastActionTick = tick;
        }
    }

    public int lastActionTick(Player player) {
        Integer tick = lastActionTicks.get(player.getUniqueId());
        return tick != null ? tick : Integer.MIN_VALUE;
    }

    public boolean isOnCooldown(Player player) {
        int cooldown = Math.max(0, config.settings.actionCooldownTicks);
        if (cooldown == 0) {
            return false;
        }
        long elapsed = (long) player.getLevel().getTick() - lastActionTick(player);
        return elapsed < cooldown;
    }

    public Map<UUID, CarryData> allCarrying() {
        return carrying;
    }

    public void forget(UUID uuid) {
        lastActionTicks.remove(uuid);
    }

    // ------------------------------------------------------------------
    // Slowness (mirrors upstream CarryOnCommon.potionLevel)
    // ------------------------------------------------------------------

    public void applySlowness(Player player, CarryData data) {
        if (player.isCreative() && !config.settings.slownessInCreative) {
            return;
        }
        int amplifier = potionLevel(player, data);
        if (amplifier <= 0) {
            return;
        }
        Effect existing = player.getEffect(EffectType.SLOWNESS);
        if (existing != null && existing.getAmplifier() >= amplifier) {
            return;
        }
        Effect effect = Effect.get(EffectType.SLOWNESS);
        if (effect == null) {
            return;
        }
        effect.setAmplifier(amplifier);
        effect.setInfinite();
        effect.setVisible(false);
        effect.setAmbient(true);
        player.addEffect(effect);
    }

    public int potionLevel(Player player, CarryData data) {
        CarryConfig.Settings s = config.settings;
        if (data.type == CarryData.CarryType.PLAYER) {
            return 1;
        }
        if (data.type == CarryData.CarryType.ENTITY) {
            // Size is stored implicitly in the entity NBT only through its
            // identifier; use the display/live dimensions when available.
            double width = 1.0;
            double height = 1.0;
            if (data.displayEntity != null) {
                width = data.displayEntity.getWidth();
                height = data.displayEntity.getHeight();
            }
            int i = 1;
            if (s.heavyEntities) {
                i = (int) (width * height * relativeScale(player.getScale()));
            }
            i = (int) (i * s.entitySlownessMultiplier);
            return Math.min(i, 4);
        }
        if (data.type == CarryData.CarryType.BLOCK) {
            int i = 1;
            if (s.heavyTiles) {
                i = data.nbtSize() / 500;
            }
            i = (int) (i * s.blockSlownessMultiplier);
            return Math.min(Math.max(i, 1), 4);
        }
        return 0;
    }

    private double relativeScale(float playerScale) {
        if (!config.settings.relativePlayerScale || playerScale <= 0) {
            return 1.0;
        }
        double factor = 1.0 / playerScale;
        return factor * factor;
    }

    // ------------------------------------------------------------------
    // Tick handling
    // ------------------------------------------------------------------

    public void onTick() {
        // Validate carriers, pin carried players / display entities, keep slowness up.
        List<UUID> toDrop = new ArrayList<>();
        for (Map.Entry<UUID, CarryData> entry : new ArrayList<>(carrying.entrySet())) {
            UUID uuid = entry.getKey();
            CarryData data = entry.getValue();
            Player player = findPlayer(uuid);
            if (player == null || !player.isOnline()) {
                continue; // handled by the quit event / next login
            }
            if (player.isSpectator() && placementHandler != null) {
                toDrop.add(uuid);
                continue;
            }
            if (data.type == CarryData.CarryType.PLAYER) {
                Player carried = findPlayer(data.carriedPlayerUuid);
                if (carried == null || !carried.isOnline() || !carried.isAlive() || carried.getLevel() != player.getLevel()) {
                    toDrop.add(uuid);
                    continue;
                }
                pinCarriedPlayer(player, carried);
            } else {
                ensureDisplay(player, data);
            }
            if (!player.hasEffect(EffectType.SLOWNESS)) {
                applySlowness(player, data);
            }
        }
        for (UUID uuid : toDrop) {
            Player player = findPlayer(uuid);
            if (player != null && placementHandler != null) {
                placementHandler.dropCarried(player);
            } else {
                carrying.remove(uuid);
            }
        }
        tickStacks();
    }

    public void pinCarriedPlayer(Player carrier, Player carried) {
        Vector3 base = carrier.getVector3();
        Vector3 pos = new Vector3(base.x, base.y + carrier.getHeight() * 0.9, base.z);
        double carriedYaw = carried.getLocation().getYaw();
        carried.setPositionAndRotation(pos, carriedYaw, 0, carriedYaw);
        carried.setMotion(new Vector3(0, 0, 0));
        carried.resetFallDistance();
    }

    public Vector3 displayPosition(Player player) {
        Vector3 base = player.getVector3();
        return new Vector3(base.x, base.y + player.getHeight() + 0.05, base.z);
    }

    // ------------------------------------------------------------------
    // Display entities (cosmetic copies above the carrier's head)
    // ------------------------------------------------------------------

    public void ensureDisplay(Player player, CarryData data) {
        if (!config.settings.displayEntities) {
            return;
        }
        Entity display = data.displayEntity;
        if (display != null && !display.isClosed() && display.isAlive()) {
            pinDisplay(player, data, display);
            return;
        }
        data.displayEntity = null;
        if (data.displaySpawnFailed) {
            return;
        }
        try {
            Entity spawned = spawnDisplay(player, data);
            if (spawned != null) {
                data.displayEntity = spawned;
                pinDisplay(player, data, spawned);
            }
        } catch (Exception e) {
            data.displaySpawnFailed = true;
            plugin.getLogger().warning("Could not create display entity for " + player.getName() + ": " + e.getMessage());
        }
    }

    private void pinDisplay(Player player, CarryData data, Entity display) {
        Vector3 pos = displayPosition(player);
        // A falling block display must never touch the ground, or it would
        // turn back into a real block (EntityFallingBlock converts on
        // onGround regardless of BreakOnGround, which only drops items
        // instead). In low ceilings there is no room above the head: hide
        // it instead. The next tick retries spawning a fresh display once
        // the player has moved into open space.
        if (display instanceof org.powernukkitx.entity.item.EntityFallingBlock) {
            Block below = player.getLevel().getBlock(pos.getFloorX(), pos.getFloorY() - 1, pos.getFloorZ());
            if (below != null && !below.canBeReplaced()) {
                removeEntity(display);
                data.displayEntity = null;
                return;
            }
        }
        double yaw = player.getLocation().getYaw();
        display.setPositionAndRotation(pos, yaw, 0);
        display.setMotion(new Vector3(0, 0, 0));
    }

    private Entity spawnDisplay(Player player, CarryData data) {
        Vector3 pos = displayPosition(player);
        Level level = player.getLevel();
        IChunk chunk = level.getChunk(player.getFloorX() >> 4, player.getFloorZ() >> 4);
        if (chunk == null) {
            return null;
        }
        Entity display = null;
        if (data.type == CarryData.CarryType.BLOCK && data.blockState != null) {
            Block block = data.blockState.toBlock();
            if (block instanceof BlockFallable) {
                display = createItemDisplay(chunk, pos, data);
            } else {
                CompoundTag nbt = Entity.getDefaultNBT(pos);
                nbt.putCompound("Block", CompoundTag.fromNetwork(data.blockState.getBlockStateTag()));
                nbt.putBoolean("BreakOnGround", false);
                nbt.putBoolean("BreakOnLava", false);
                display = Entity.createEntity("minecraft:falling_block", chunk, nbt);
            }
        } else if (data.type == CarryData.CarryType.ENTITY && data.entityNbt != null && data.entityIdentifier != null) {
            CompoundTag nbt = data.entityNbt.copy();
            CompoundTag defaults = Entity.getDefaultNBT(pos);
            nbt.putList("Pos", defaults.getList("Pos", org.powernukkitx.nbt.tag.DoubleTag.class));
            nbt.putList("Motion", defaults.getList("Motion", org.powernukkitx.nbt.tag.DoubleTag.class));
            nbt.putList("Rotation", defaults.getList("Rotation", org.powernukkitx.nbt.tag.FloatTag.class));
            display = Entity.createEntity(data.entityIdentifier, chunk, nbt);
            if (display != null) {
                display.setImmobile(true);
                display.setInvulnerable(true);
            }
        }
        if (display != null) {
            display.setCanBeSavedWithChunk(false);
            display.addTag(DISPLAY_TAG);
            display.spawnToAll();
        }
        return display;
    }

    private Entity createItemDisplay(IChunk chunk, Vector3 pos, CarryData data) {
        Item item = data.blockState.toItem();
        if (item == null || item.isNull()) {
            return null;
        }
        if (data.blockEntityNbt != null) {
            item.setCustomBlockData(data.blockEntityNbt.copy());
        }
        CompoundTag nbt = Entity.getDefaultNBT(pos);
        nbt.putCompound("Item", ItemHelper.write(item));
        nbt.putBoolean("DisplayOnly", true);
        nbt.putBoolean("ShouldDespawn", false);
        nbt.putBoolean("Mergeable", false);
        EntityItem entityItem = new EntityItem(chunk, nbt);
        entityItem.setDisplayOnly(true);
        entityItem.setPickupDelay(1000000);
        return entityItem;
    }

    public void removeDisplay(CarryData data) {
        Entity display = data.displayEntity;
        data.displayEntity = null;
        removeEntity(display);
    }

    /** Removes an entity even if another plugin cancels its despawn event. */
    public static void removeEntity(Entity entity) {
        if (entity == null || entity.isClosed()) {
            return;
        }
        try {
            entity.close();
        } catch (Exception ignored) {
            // fall through to the forced removal below
        }
        if (!entity.isClosed()) {
            try {
                entity.despawnFromAll();
            } catch (Exception ignored) {
            }
            try {
                if (entity.getChunk() != null) {
                    entity.getChunk().removeEntity(entity);
                }
            } catch (Exception ignored) {
            }
            try {
                if (entity.getLevel() != null) {
                    entity.getLevel().removeEntity(entity);
                }
            } catch (Exception ignored) {
            }
        }
    }

    /** Removes leftover display entities (e.g. after a crash) in a level's loaded chunks. */
    public void cleanupOrphanDisplays(Level level) {
        for (IChunk chunk : level.getChunks().values()) {
            for (Entity entity : new ArrayList<>(chunk.getEntities().values())) {
                if (entity.hasTag(DISPLAY_TAG)) {
                    removeEntity(entity);
                }
            }
        }
    }

    public void removeAllDisplays() {
        for (CarryData data : carrying.values()) {
            removeDisplay(data);
        }
        for (VirtualStack stack : stacks.values()) {
            if (!stack.mounted) {
                stack.held.setImmobile(false);
            }
        }
        stacks.clear();
    }

    // ------------------------------------------------------------------
    // Virtual entity stacking
    // ------------------------------------------------------------------

    public static class VirtualStack {
        public Entity held;
        public Entity base;
        public UUID carrierUuid;
        public boolean mounted;
    }

    public void addVirtualStack(Entity held, Entity base, UUID carrierUuid, boolean mounted) {
        VirtualStack stack = new VirtualStack();
        stack.held = held;
        stack.base = base;
        stack.carrierUuid = carrierUuid;
        stack.mounted = mounted;
        stacks.put(held.getUniqueId(), stack);
    }

    public boolean isVirtualStackHeld(UUID entityUuid) {
        return stacks.containsKey(entityUuid);
    }

    public List<VirtualStack> allStacks() {
        return new ArrayList<>(stacks.values());
    }

    /**
     * Number of entities stacked on top of (or riding) the given entity,
     * following mounted passengers and virtual stacks. Used for the
     * max-entity-stack-limit check.
     */
    public int getStackHeight(Entity entity) {
        int count = 0;
        Entity current = entity;
        while (current != null && count < 64) {
            Entity next = null;
            if (!current.getPassengers().isEmpty()) {
                next = current.getPassengers().get(0);
            } else {
                for (VirtualStack stack : stacks.values()) {
                    if (stack.base == current) {
                        next = stack.held;
                        break;
                    }
                }
            }
            if (next == null || next == current) {
                break;
            }
            count++;
            current = next;
        }
        return count;
    }

    private void tickStacks() {
        Iterator<Map.Entry<UUID, VirtualStack>> it = stacks.entrySet().iterator();
        while (it.hasNext()) {
            VirtualStack stack = it.next().getValue();
            Entity held = stack.held;
            Entity base = stack.base;
            if (held.isClosed() || !held.isAlive() || base.isClosed() || !base.isAlive()) {
                if (held.isAlive() && !held.isClosed() && !stack.mounted) {
                    held.setImmobile(false);
                }
                it.remove();
                continue;
            }
            if (stack.mounted) {
                if (held.getRiding() != base) {
                    it.remove(); // dismounted by someone else; leave it alone
                }
                continue;
            }
            Vector3 basePos = base.getVector3();
            Vector3 pos = new Vector3(basePos.x, basePos.y + base.getHeight(), basePos.z);
            held.setPositionAndRotation(pos, base.getLocation().getYaw(), 0);
            held.setMotion(new Vector3(0, 0, 0));
        }
    }
}
