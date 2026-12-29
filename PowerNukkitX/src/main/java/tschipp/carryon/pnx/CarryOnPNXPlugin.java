package tschipp.carryon.pnx;

import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.plugin.PluginBase;

/**
 * CarryOn for PowerNukkitX - a port of the CarryOn mod (tschipp/carryon)
 * by Tschipp, licensed under the GNU LGPLv3. See README.md in this folder.
 *
 * On Bedrock there are no client keybinds or clientbound packets, so the
 * carry key is replaced by sneaking (Shift on most mappings) combined with
 * an empty-hand right-click, and the carried object is visualized with a
 * server-side display entity pinned above the carrier's head.
 */
public class CarryOnPNXPlugin extends PluginBase {

    private CarryConfig carryConfig;
    private Messages messages;
    private CarryManager manager;
    private PickupHandler pickupHandler;
    private PlacementHandler placementHandler;
    private CommandCarryOn commandHandler;

    @Override
    public void onLoad() {
        saveDefaultConfig();
    }

    @Override
    public void onEnable() {
        messages = new Messages(getConfig().getString("language", "en"));
        carryConfig = CarryConfig.load(getConfig());
        ListHandler lists = new ListHandler();
        lists.init(carryConfig);
        manager = new CarryManager(this, carryConfig);
        manager.loadPersisted();
        pickupHandler = new PickupHandler(this, carryConfig, manager, lists);
        placementHandler = new PlacementHandler(this, carryConfig, manager, lists);
        manager.setPlacementHandler(placementHandler);

        getServer().getPluginManager().registerEvents(new CarryListener(carryConfig, manager, pickupHandler, placementHandler), this);
        // The /carryon command is declared in plugin.yml, so PowerNukkitX has
        // already registered a PluginCommand for it that delegates to
        // onCommand() below. Registering another command with the same label
        // here would only get the fallback label "carryon:carryon".
        commandHandler = new CommandCarryOn(this, manager, placementHandler);

        // Display entities are not saved with their chunk (disabled through
        // setCanBeSavedWithChunk(false)), so this only sweeps up strays left
        // behind by crashes or forcible shutdowns. Cancelling every despawn
        // of a display entity keeps it alive across chunk unloads.
        getServer().getPluginManager().registerEvents(new DespawnGuard(manager), this);

        // Remove leftover display entities from already loaded levels.
        // Display entities are not saved with their chunk, so this only
        // sweeps up strays left behind by crashes or forcible shutdowns.
        for (org.powernukkitx.level.Level level : getServer().getLevels().values()) {
            manager.cleanupOrphanDisplays(level);
        }

        getServer().getScheduler().scheduleRepeatingTask(this, () -> manager.onTick(), 1);
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.removeAllDisplays();
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (commandHandler == null) {
            return false;
        }
        return commandHandler.execute(sender, label, args);
    }

    public Messages getMessages() {
        return messages;
    }
}
