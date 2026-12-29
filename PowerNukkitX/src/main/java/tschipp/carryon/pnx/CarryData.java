package tschipp.carryon.pnx;

import org.powernukkitx.block.BlockState;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.nbt.tag.CompoundTag;
import org.powernukkitx.utils.ItemHelper;

import java.util.UUID;

/**
 * Everything needed to put a picked-up block or entity back into the world:
 * the block state plus block entity NBT, or the entity identifier plus its
 * full NBT - the same information the Java edition stores in its
 * CarryOnData attachment. Players are not serialized; a carried player is a
 * live player entity that is pinned above the carrier instead.
 */
public class CarryData {

    public enum CarryType {
        BLOCK,
        ENTITY,
        PLAYER,
        INVALID
    }

    public CarryType type = CarryType.INVALID;
    // BLOCK
    public BlockState blockState;
    public CompoundTag blockEntityNbt;
    // ENTITY
    public String entityIdentifier;
    public CompoundTag entityNbt;
    // PLAYER
    public UUID carriedPlayerUuid;
    // Shared bookkeeping
    public int selectedSlot;
    public int lastActionTick = Integer.MIN_VALUE;
    // Transient runtime state (never persisted)
    public Entity displayEntity;
    public boolean displaySpawnFailed;
    public boolean keepInventoryPending;

    public boolean isCarrying() {
        return type != CarryType.INVALID;
    }

    public boolean isCarrying(CarryType wanted) {
        return type == wanted;
    }

    public static CarryData forBlock(BlockState state, CompoundTag blockEntityNbt, int selectedSlot) {
        CarryData data = new CarryData();
        data.type = CarryType.BLOCK;
        data.blockState = state;
        data.blockEntityNbt = blockEntityNbt;
        data.selectedSlot = selectedSlot;
        return data;
    }

    public static CarryData forEntity(String identifier, CompoundTag entityNbt, int selectedSlot) {
        CarryData data = new CarryData();
        data.type = CarryType.ENTITY;
        data.entityIdentifier = identifier;
        data.entityNbt = entityNbt;
        data.selectedSlot = selectedSlot;
        return data;
    }

    public static CarryData forPlayer(UUID carriedPlayer, int selectedSlot) {
        CarryData data = new CarryData();
        data.type = CarryType.PLAYER;
        data.carriedPlayerUuid = carriedPlayer;
        data.selectedSlot = selectedSlot;
        return data;
    }

    public CompoundTag toCompoundTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("type", type.name());
        tag.putInt("selectedSlot", selectedSlot);
        if (type == CarryType.BLOCK && blockState != null) {
            tag.putCompound("blockState", CompoundTag.fromNetwork(blockState.getBlockStateTag()));
            if (blockEntityNbt != null) {
                tag.putCompound("blockEntity", blockEntityNbt.copy());
            }
        } else if (type == CarryType.ENTITY && entityNbt != null) {
            tag.putString("entityIdentifier", entityIdentifier);
            tag.putCompound("entity", entityNbt.copy());
        } else if (type == CarryType.PLAYER && carriedPlayerUuid != null) {
            tag.putString("carriedPlayer", carriedPlayerUuid.toString());
        }
        return tag;
    }

    public static CarryData fromCompoundTag(CompoundTag tag) {
        CarryData data = new CarryData();
        try {
            data.type = CarryType.valueOf(tag.getString("type"));
        } catch (Exception e) {
            data.type = CarryType.INVALID;
            return data;
        }
        data.selectedSlot = tag.getInt("selectedSlot");
        if (data.type == CarryType.BLOCK) {
            if (!tag.containsCompound("blockState")) {
                data.type = CarryType.INVALID;
                return data;
            }
            data.blockState = ItemHelper.getBlockStateHelper(tag.getCompound("blockState"));
            if (tag.containsCompound("blockEntity")) {
                data.blockEntityNbt = tag.getCompound("blockEntity").copy();
            }
            if (data.blockState == null) {
                data.type = CarryType.INVALID;
            }
        } else if (data.type == CarryType.ENTITY) {
            if (!tag.containsCompound("entity")) {
                data.type = CarryType.INVALID;
                return data;
            }
            data.entityIdentifier = tag.getString("entityIdentifier");
            data.entityNbt = tag.getCompound("entity").copy();
            if (data.entityIdentifier == null || data.entityIdentifier.isEmpty()) {
                data.type = CarryType.INVALID;
            }
        } else if (data.type == CarryType.PLAYER) {
            // Carried players are live entities; a persisted PLAYER entry only
            // exists between pickup and place and is dropped on restart.
            String uuid = tag.getString("carriedPlayer");
            if (uuid != null) {
                try {
                    data.carriedPlayerUuid = UUID.fromString(uuid);
                } catch (IllegalArgumentException ignored) {
                    data.type = CarryType.INVALID;
                }
            } else {
                data.type = CarryType.INVALID;
            }
        }
        return data;
    }

    public void clear() {
        type = CarryType.INVALID;
        blockState = null;
        blockEntityNbt = null;
        entityIdentifier = null;
        entityNbt = null;
        carriedPlayerUuid = null;
        displayEntity = null;
        displaySpawnFailed = false;
        keepInventoryPending = false;
    }

    /** Approximate "heaviness" of the stored NBT, used for slowness (mirrors upstream). */
    public int nbtSize() {
        return toCompoundTag().toString().length();
    }
}
