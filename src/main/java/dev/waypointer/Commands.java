package dev.waypointer;

import dev.waypointer.data.PlayerData;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.List;

/** /waypoints, /waypointmenu, /waypointsadmin and the chat shortcut "./waypoint-menu". */
public final class Commands implements CommandExecutor, TabCompleter, Listener {

    private final WaypointerPlugin plugin;

    public Commands(WaypointerPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase();
        if (name.equals("waypoints") && args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("waypointer.reload")) {
                sender.sendMessage(dev.waypointer.util.Text.comp(plugin.messages().get((Player) null, "common.no-permission")));
                return true;
            }
            plugin.reloadAll();
            sender.sendMessage(dev.waypointer.util.Text.comp(plugin.messages().get((Player) null, "admin.reloaded")));
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        switch (name) {
            case "waypoints" -> plugin.menus().openMain(p);
            case "waypointmenu" -> giveItem(p);
            case "waypointsadmin" -> toggleAdmin(p, args.length > 0 ? args[0].toLowerCase() : "");
            default -> { return false; }
        }
        return true;
    }

    private void giveItem(Player p) {
        if (!p.hasPermission("waypointer.use")) {
            plugin.messages().send(p, "common.no-permission");
            return;
        }
        if (plugin.items().hasMenu(p)) {
            plugin.messages().send(p, "item-cmd.already");
        } else if (plugin.items().giveMenu(p)) {
            plugin.messages().send(p, "item-cmd.given");
        } else {
            plugin.messages().send(p, "item-cmd.inventory-full");
        }
    }

    /** Like "/function sirobwaypoints_admin" in the original: toggles admin status. */
    private void toggleAdmin(Player p, String arg) {
        PlayerData d = plugin.store().player(p);
        boolean active = d.admin() && p.hasPermission(WaypointerPlugin.PERM_TOGGLE);
        boolean target = switch (arg) {
            case "on", "an", "true" -> true;
            case "off", "aus", "false" -> false;
            default -> !active;
        };
        if (target) {
            if (!p.hasPermission(WaypointerPlugin.PERM_TOGGLE)) {
                plugin.messages().send(p, "common.no-permission");
                return;
            }
            if (active) {
                plugin.messages().send(p, "admin.already-admin");
                return;
            }
            d.admin(true);
            plugin.store().markDirty();
            plugin.messages().send(p, "admin.became");
        } else {
            // giving up admin status is always allowed, even without permission
            if (d.admin()) {
                d.admin(false);
                plugin.store().markDirty();
                plugin.messages().send(p, "admin.removed");
            } else if (!p.hasPermission(WaypointerPlugin.PERM_ADMIN)) {
                plugin.messages().send(p, "admin.not-admin");
            }
            if (p.hasPermission(WaypointerPlugin.PERM_ADMIN)) plugin.messages().send(p, "admin.permanent");
        }
        plugin.items().ensure(p, false);
    }

    /** The original addon reacts to "./waypoint-menu" typed in chat. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        String trigger = plugin.settings().chatItemCommand();
        if (trigger == null || trigger.isBlank()) return;
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        if (!text.equalsIgnoreCase(trigger)) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> giveItem(p));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("waypoints") && args.length == 1 && sender.hasPermission("waypointer.reload")) {
            return "reload".startsWith(args[0].toLowerCase()) ? List.of("reload") : List.of();
        }
        if (command.getName().equalsIgnoreCase("waypointsadmin") && args.length == 1) {
            String a = args[0].toLowerCase();
            return List.of("on", "off").stream().filter(s -> s.startsWith(a)).toList();
        }
        return List.of();
    }
}
