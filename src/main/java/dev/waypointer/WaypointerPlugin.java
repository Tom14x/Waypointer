package dev.waypointer;

import dev.waypointer.data.DataStore;
import dev.waypointer.form.FormService;
import dev.waypointer.item.MenuItemListener;
import dev.waypointer.item.MenuItems;
import dev.waypointer.menu.Menus;
import dev.waypointer.teleport.Countdowns;
import dev.waypointer.teleport.DeathPoints;
import dev.waypointer.update.OldJarCleanup;
import dev.waypointer.update.YamlUpdater;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class WaypointerPlugin extends JavaPlugin {

    private Settings settings;
    private Messages messages;
    private DataStore store;
    private FormService forms;
    private MenuItems items;
    private Menus menus;
    private Countdowns countdowns;
    private DeathPoints deathPoints;
    private YamlUpdater updater;
    private org.bukkit.scheduler.BukkitTask autosaveTask;

    @Override
    public void onEnable() {
        // the predecessor "MPWaypoints" must not run next to this plugin (and must have saved its data
        // before its folder is taken over)
        OldJarCleanup.disableLegacyPlugin(this);
        migrateOldDataFolder();
        updater = new YamlUpdater(this);
        updater.deleteObsoleteFolder(".defaults"); // created by a development build, no longer used
        settings = new Settings(this);
        settings.load();
        messages = new Messages(this);
        messages.load();
        store = new DataStore(this);
        store.load();

        forms = new FormService(this);
        forms.init();
        items = new MenuItems(this);
        countdowns = new Countdowns(this);
        menus = new Menus(this);
        getServer().getPluginManager().registerEvents(countdowns, this);
        deathPoints = new DeathPoints(this);
        getServer().getPluginManager().registerEvents(deathPoints, this);
        deathPoints.start();

        getServer().getPluginManager().registerEvents(new MenuItemListener(this, items), this);
        Commands commands = new Commands(this);
        getServer().getPluginManager().registerEvents(commands, this);
        for (String c : new String[]{"waypoints", "waypointmenu", "waypointsadmin"}) {
            PluginCommand pc = getCommand(c);
            if (pc != null) {
                pc.setExecutor(commands);
                pc.setTabCompleter(commands);
            }
        }

        // Keep items consistent (covers /clear, creative tricks, full inventories ...)
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player p : getServer().getOnlinePlayers()) {
                revalidateAdmin(p);
                items.ensure(p, false);
            }
        }, 40L, 40L);
        // public waypoints are deleted when their time is up
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (dev.waypointer.data.Waypoint w : store.purgeExpired()) {
                Player owner = w.owner() == null ? null : getServer().getPlayer(w.owner());
                if (owner != null) messages.send(owner, "public.expired", "name", (w.name().startsWith("§") ? "" : "§5") + w.name() + "§r");
            }
        }, 1200L, 1200L);
        scheduleAutosave();

        // after all plugins are enabled: remove jars of older versions / the predecessor MPWaypoints
        getServer().getScheduler().runTask(this, () -> new OldJarCleanup(this).run());

        // players already online after /reload
        for (Player p : getServer().getOnlinePlayers()) items.ensure(p, true);
    }

    /** Takes over config, messages and waypoints from the time the plugin was called "MPWaypoints". */
    private void migrateOldDataFolder() {
        java.io.File folder = getDataFolder();
        java.io.File old = new java.io.File(folder.getParentFile(), "MPWaypoints");
        if (folder.exists() || !old.isDirectory()) return;
        if (old.renameTo(folder)) {
            getLogger().info("Moved old data folder plugins/MPWaypoints to plugins/" + folder.getName() + ".");
        } else {
            getLogger().warning("Could not move plugins/MPWaypoints - please rename it to plugins/" + folder.getName() + " manually.");
        }
    }

    @Override
    public void onDisable() {
        if (forms != null) forms.closeAll();
        if (store != null) {
            store.markDirty();
            store.save(false);
        }
    }

    private void scheduleAutosave() {
        if (autosaveTask != null) autosaveTask.cancel();
        long ticks = settings.autosaveMinutes() * 60L * 20L;
        autosaveTask = getServer().getScheduler().runTaskTimer(this, () -> store.save(true), ticks, ticks);
    }

    public void reloadAll() {
        settings.load();
        messages.load();
        scheduleAutosave();
        for (Player p : getServer().getOnlinePlayers()) items.ensure(p, false);
    }

    public static final String PERM_ADMIN = "waypointer.admin";
    public static final String PERM_TOGGLE = "waypointer.admin.toggle";

    /**
     * Permanent admins have {@code waypointer.admin}; the stored flag (set via /waypointsadmin)
     * only counts while the player still has {@code waypointer.admin.toggle} (default: op).
     */
    public boolean isAdmin(Player p) {
        return p.hasPermission(PERM_ADMIN) || (store.player(p).admin() && p.hasPermission(PERM_TOGGLE));
    }

    /** Clears the stored admin flag once the player lost the toggle permission (e.g. after /deop). */
    public void revalidateAdmin(Player p) {
        var d = store.player(p);
        if (d.admin() && !p.hasPermission(PERM_TOGGLE)) {
            d.admin(false);
            store.markDirty();
            if (!p.hasPermission(PERM_ADMIN)) messages.send(p, "admin.revoked");
        }
    }

    public Settings settings() { return settings; }
    public Messages messages() { return messages; }
    public DataStore store() { return store; }
    public FormService forms() { return forms; }
    public MenuItems items() { return items; }
    public Menus menus() { return menus; }
    public Countdowns countdowns() { return countdowns; }
    public DeathPoints deathPoints() { return deathPoints; }
    public YamlUpdater updater() { return updater; }
}
