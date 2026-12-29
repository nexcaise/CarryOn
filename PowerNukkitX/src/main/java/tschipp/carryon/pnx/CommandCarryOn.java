package tschipp.carryon.pnx;

import org.powernukkitx.Player;
import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.plugin.PluginLogger;

/**
 * /carryon command, ported from the Java edition's CommandCarryOn (with the
 * scripting subcommand dropped, as scripts are not supported by this port).
 */
public class CommandCarryOn extends Command {

    private final CarryOnPNXPlugin plugin;
    private final CarryManager manager;
    private final PlacementHandler placement;

    public CommandCarryOn(CarryOnPNXPlugin plugin, CarryManager manager, PlacementHandler placement) {
        super("carryon", "CarryOn commands", "/carryon [debug|clear|place] [player]");
        this.plugin = plugin;
        this.manager = manager;
        this.placement = placement;
        this.setPermission("carryon.command");
        this.usageMessage = "/carryon [debug|clear|place] [player]";
    }

    @Override
    public boolean execute(CommandSender sender, String commandLabel, String[] args) {
        if (!testPermission(sender)) {
            return true;
        }
        Player playerArg = null;
        if (args.length >= 2) {
            playerArg = plugin.getServer().getPlayerExact(args[1]);
            if (playerArg == null) {
                sender.sendMessage(plugin.getMessages().get("player-not-found", args[1]));
                return true;
            }
        }

        if (args.length == 0) {
            sender.sendMessage(plugin.getMessages().get("command-help"));
            return true;
        }

        String subcommand = args[0].toLowerCase();
        switch (subcommand) {
            case "debug": {
                if (!sender.hasPermission("carryon.admin")) {
                    sender.sendMessage(plugin.getMessages().get("no-permission"));
                    return true;
                }
                if (playerArg != null) {
                    debug(sender, playerArg);
                } else if (sender instanceof Player player) {
                    debug(sender, player);
                } else {
                    sender.sendMessage(plugin.getMessages().get("command-help"));
                }
                return true;
            }
            case "clear": {
                Player target = playerArg != null ? playerArg : (sender instanceof Player p ? p : null);
                if (playerArg != null && !(sender instanceof Player s && s == playerArg) && !sender.hasPermission("carryon.admin")) {
                    sender.sendMessage(plugin.getMessages().get("no-permission"));
                    return true;
                }
                if (target == null) {
                    sender.sendMessage(plugin.getMessages().get("command-help"));
                    return true;
                }
                int cleared = 0;
                if (manager.isCarrying(target)) {
                    placement.dropCarried(target);
                    cleared = 1;
                }
                sender.sendMessage(plugin.getMessages().get("cleared", cleared));
                return true;
            }
            case "place": {
                if (!sender.hasPermission("carryon.admin")) {
                    sender.sendMessage(plugin.getMessages().get("no-permission"));
                    return true;
                }
                Player target = playerArg != null ? playerArg : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(plugin.getMessages().get("command-help"));
                    return true;
                }
                int placed = 0;
                if (manager.isCarrying(target)) {
                    placement.dropCarried(target);
                    placed = 1;
                }
                sender.sendMessage(plugin.getMessages().get("placed", placed));
                return true;
            }
            default:
                sender.sendMessage(plugin.getMessages().get("command-help"));
                return true;
        }
    }

    private void debug(CommandSender sender, Player target) {
        CarryData data = manager.get(target);
        String result;
        if (!data.isCarrying()) {
            result = "(not carrying)";
        } else if (data.type == CarryData.CarryType.BLOCK) {
            result = data.blockState + " :: " + (data.blockEntityNbt == null ? "null" : data.blockEntityNbt);
        } else if (data.type == CarryData.CarryType.ENTITY) {
            result = data.entityIdentifier + " :: " + data.entityNbt;
        } else {
            result = "player " + data.carriedPlayerUuid;
        }
        sender.sendMessage(plugin.getMessages().get("debug-info", target.getName(), result));

        if (plugin.getDataFolder() != null) {
            PluginLogger logger = plugin.getLogger();
            logger.info("CarryOn debug for " + target.getName() + ": " + result);
        }
    }
}
