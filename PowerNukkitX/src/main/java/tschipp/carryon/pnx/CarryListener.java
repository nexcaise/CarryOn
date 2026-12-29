package tschipp.carryon.pnx;

import org.powernukkitx.Player;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.block.BlockBreakEvent;
import org.powernukkitx.event.entity.EntityDamageByEntityEvent;
import org.powernukkitx.event.entity.EntityDamageEvent;
import org.powernukkitx.event.player.PlayerDeathEvent;
import org.powernukkitx.event.player.PlayerInteractEntityEvent;
import org.powernukkitx.event.player.PlayerInteractEvent;
import org.powernukkitx.event.player.PlayerItemHeldEvent;
import org.powernukkitx.event.player.PlayerJoinEvent;
import org.powernukkitx.event.player.PlayerMoveEvent;
import org.powernukkitx.event.player.PlayerQuitEvent;
import org.powernukkitx.event.player.PlayerRespawnEvent;
import org.powernukkitx.level.GameRule;
import org.powernukkitx.math.BlockFace;

/**
 * Event wiring, mirroring the Java edition's Fabric/Forge CommonEvents:
 * right-click block/entity picks up or places, breaking/attacking is blocked
 * while carrying, carried objects drop on death, disconnect and suffocation.
 * Handlers run at HIGH priority with ignoreCancelled so protection plugins
 * that cancel these events keep the final say.
 */
public class CarryListener implements Listener {

    private final CarryConfig config;
    private final CarryManager manager;
    private final PickupHandler pickup;
    private final PlacementHandler placement;

    public CarryListener(CarryConfig config, CarryManager manager, PickupHandler pickup, PlacementHandler placement) {
        this.config = config;
        this.manager = manager;
        this.pickup = pickup;
        this.placement = placement;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK
                && event.getAction() != PlayerInteractEvent.Action.RIGHT_HOLD_BLOCK) {
            return;
        }
        if (event.getBlock() == null || event.getBlock().isAir() || event.getFace() == null) {
            return;
        }
        Player player = event.getPlayer();
        BlockFace face = event.getFace();
        CarryData data = manager.get(player);
        if (!data.isCarrying()) {
            if (pickup.tryPickUpBlock(player, event.getBlock())) {
                event.setCancelled();
            }
        } else {
            // While carrying, right-clicking a block always places (or needs
            // to fail silently) - never activate the clicked block instead.
            event.setCancelled();
            if (data.isCarrying(CarryData.CarryType.BLOCK)) {
                placement.tryPlaceBlock(player, event.getBlock(), face);
            } else {
                placement.tryPlaceEntity(player, event.getBlock(), face);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        Entity target = event.getEntity();
        Player player = event.getPlayer();
        if (manager.isCarrying(player)) {
            // Carrying something: an entity click always means stacking.
            // Falls through to pickup attempts for non-entity carriers.
            event.setCancelled();
            if (target != null && !target.hasTag(CarryManager.DISPLAY_TAG)) {
                CarryData data = manager.get(player);
                if (data.isCarrying(CarryData.CarryType.ENTITY) || data.isCarrying(CarryData.CarryType.PLAYER)) {
                    placement.tryStackEntity(player, target);
                }
            }
            return;
        }
        if (target == null || target.hasTag(CarryManager.DISPLAY_TAG)) {
            event.setCancelled();
            return;
        }
        if (pickup.tryPickupEntity(player, target)) {
            event.setCancelled();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        if (manager.isCarrying(player)) {
            event.setCancelled();
            player.getInventory().sendHeldItem(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!config.settings.hitWhileCarrying && manager.isCarrying(event.getPlayer())) {
            event.setCancelled();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttackByPlayer(EntityDamageByEntityEvent event) {
        if (config.settings.hitWhileCarrying) {
            return;
        }
        if (event.getDamager() instanceof Player damager && manager.isCarrying(damager)) {
            event.setCancelled();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!manager.isCarrying(player)) {
            return;
        }
        // Always drop when suffocating: the carrier cannot break free by hand.
        if (config.settings.dropCarriedWhenHit || event.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION) {
            placement.dropCarried(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        CarryData data = manager.get(player);
        if (!data.isCarrying()) {
            return;
        }
        boolean keepInventory = player.getLevel().getGameRules().getBoolean(GameRule.KEEP_INVENTORY);
        if (keepInventory && data.type != CarryData.CarryType.PLAYER) {
            manager.removeDisplay(data);
            data.keepInventoryPending = true;
            player.removeEffect(org.powernukkitx.entity.effect.EffectType.SLOWNESS);
            return;
        }
        placement.dropCarried(player);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        CarryData data = manager.get(player);
        if (data.isCarrying() && data.keepInventoryPending) {
            data.keepInventoryPending = false;
            manager.applySlowness(player, data);
            if (data.type != CarryData.CarryType.PLAYER) {
                manager.ensureDisplay(player, data);
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        manager.loadPlayer(player);
        CarryData data = manager.get(player);
        if (data.isCarrying() && data.type != CarryData.CarryType.PLAYER) {
            manager.applySlowness(player, data);
            manager.ensureDisplay(player, data);
        }
        manager.cleanupChunk(player.getChunk());
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        // If this player is being carried, free the carrier.
        Player carrier = manager.getCarrierOf(player);
        if (carrier != null) {
            manager.clearCarrying(carrier);
        }

        CarryData data = manager.get(player);
        if (data.isCarrying(CarryData.CarryType.PLAYER)) {
            // Put the carried player down before this player leaves.
            placement.dropCarried(player);
        } else if (data.isCarrying()) {
            // Block/entity carries are persisted; just remove the cosmetic copy.
            manager.removeDisplay(data);
            manager.savePlayer(player);
        }
        manager.forget(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (event.getMovementType() == PlayerMoveEvent.Type.ROTATE) {
            return;
        }
        Player player = event.getPlayer();
        if (manager.isCarryingPlayer(player) || manager.isVirtualStackHeld(player.getUniqueId())) {
            event.setCancelled();
        }
    }
}
