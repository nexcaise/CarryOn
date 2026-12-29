package tschipp.carryon.pnx;

import org.powernukkitx.utils.Config;

import java.util.Collections;
import java.util.List;

/**
 * Server settings of the Bedrock port. Keys and defaults mirror the Java
 * edition's {@code carryon-common} config (CarryConfig.Common.Settings).
 */
public class CarryConfig {

    public static class Settings {
        public double maxDistance = 2.5;
        public boolean scaleDistance = true;
        public double maxEntityWidth = 1.5;
        public double maxEntityHeight = 2.5;
        public boolean relativePlayerScale = true;
        public double blockSlownessMultiplier = 1.0;
        public double entitySlownessMultiplier = 1.0;
        public int maxEntityStackLimit = 10;
        public boolean heavyTiles = true;
        public boolean pickupAllBlocks = false;
        public boolean slownessInCreative = true;
        public boolean pickupHostileMobs = false;
        public boolean heavyEntities = true;
        public boolean allowBabies = false;
        public boolean useWhitelistBlocks = false;
        public boolean useWhitelistEntities = false;
        public boolean useWhitelistStacking = false;
        public boolean hitWhileCarrying = false;
        public boolean dropCarriedWhenHit = false;
        public boolean stackableEntities = true;
        public boolean entitySizeMattersStacking = true;
        public boolean pickupPlayers = true;
        public boolean pickupUnbreakableBlocks = false;
        // PowerNukkitX adaptation (no client keybinds on Bedrock).
        public boolean requireSneakToPickup = true;
        public int actionCooldownTicks = 8;
        public boolean displayEntities = true;
    }

    public final Settings settings = new Settings();

    public List<String> allowedEntities = Collections.emptyList();
    public List<String> allowedBlocks = Collections.emptyList();
    public List<String> allowedStacking = Collections.emptyList();
    public List<String> forbiddenTiles = Collections.emptyList();
    public List<String> forbiddenEntities = Collections.emptyList();
    public List<String> forbiddenStacking = Collections.emptyList();

    public static CarryConfig load(Config config) {
        CarryConfig carryConfig = new CarryConfig();
        Settings s = carryConfig.settings;
        s.maxDistance = config.getDouble("settings.max-distance", s.maxDistance);
        s.scaleDistance = config.getBoolean("settings.scale-distance", s.scaleDistance);
        s.maxEntityWidth = config.getDouble("settings.max-entity-width", s.maxEntityWidth);
        s.maxEntityHeight = config.getDouble("settings.max-entity-height", s.maxEntityHeight);
        s.relativePlayerScale = config.getBoolean("settings.relative-player-scale", s.relativePlayerScale);
        s.blockSlownessMultiplier = config.getDouble("settings.block-slowness-multiplier", s.blockSlownessMultiplier);
        s.entitySlownessMultiplier = config.getDouble("settings.entity-slowness-multiplier", s.entitySlownessMultiplier);
        s.maxEntityStackLimit = config.getInt("settings.max-entity-stack-limit", s.maxEntityStackLimit);
        s.heavyTiles = config.getBoolean("settings.heavy-tiles", s.heavyTiles);
        s.pickupAllBlocks = config.getBoolean("settings.pickup-all-blocks", s.pickupAllBlocks);
        s.slownessInCreative = config.getBoolean("settings.slowness-in-creative", s.slownessInCreative);
        s.pickupHostileMobs = config.getBoolean("settings.pickup-hostile-mobs", s.pickupHostileMobs);
        s.heavyEntities = config.getBoolean("settings.heavy-entities", s.heavyEntities);
        s.allowBabies = config.getBoolean("settings.allow-babies", s.allowBabies);
        s.useWhitelistBlocks = config.getBoolean("settings.use-whitelist-blocks", s.useWhitelistBlocks);
        s.useWhitelistEntities = config.getBoolean("settings.use-whitelist-entities", s.useWhitelistEntities);
        s.useWhitelistStacking = config.getBoolean("settings.use-whitelist-stacking", s.useWhitelistStacking);
        s.hitWhileCarrying = config.getBoolean("settings.hit-while-carrying", s.hitWhileCarrying);
        s.dropCarriedWhenHit = config.getBoolean("settings.drop-carried-when-hit", s.dropCarriedWhenHit);
        s.stackableEntities = config.getBoolean("settings.stackable-entities", s.stackableEntities);
        s.entitySizeMattersStacking = config.getBoolean("settings.entity-size-matters-stacking", s.entitySizeMattersStacking);
        s.pickupPlayers = config.getBoolean("settings.pickup-players", s.pickupPlayers);
        s.pickupUnbreakableBlocks = config.getBoolean("settings.pickup-unbreakable-blocks", s.pickupUnbreakableBlocks);
        s.requireSneakToPickup = config.getBoolean("settings.require-sneak-to-pickup", s.requireSneakToPickup);
        s.actionCooldownTicks = config.getInt("settings.action-cooldown-ticks", s.actionCooldownTicks);
        s.displayEntities = config.getBoolean("settings.display-entities", s.displayEntities);

        carryConfig.allowedEntities = config.getStringList("whitelist.allowed-entities");
        carryConfig.allowedBlocks = config.getStringList("whitelist.allowed-blocks");
        carryConfig.allowedStacking = config.getStringList("whitelist.allowed-stacking");
        carryConfig.forbiddenTiles = config.getStringList("blacklist.forbidden-tiles");
        carryConfig.forbiddenEntities = config.getStringList("blacklist.forbidden-entities");
        carryConfig.forbiddenStacking = config.getStringList("blacklist.forbidden-stacking");
        return carryConfig;
    }
}
