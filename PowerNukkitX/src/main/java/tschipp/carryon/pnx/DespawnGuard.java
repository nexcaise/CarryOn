package tschipp.carryon.pnx;

import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.entity.EntityDespawnEvent;

/**
 * Keeps cosmetic carry displays alive when their chunk unloads. Display
 * entities are never saved with their chunk, so a cancelled despawn simply
 * drops them from the world until they are re-pinned by the tick task or
 * cleaned up by {@link CarryManager#cleanupOrphanDisplays}.
 */
public class DespawnGuard implements Listener {

    @SuppressWarnings("unused")
    private final CarryManager manager;

    public DespawnGuard(CarryManager manager) {
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDespawn(EntityDespawnEvent event) {
        if (event.getEntity().hasTag(CarryManager.DISPLAY_TAG)) {
            event.setCancelled();
        }
    }
}
