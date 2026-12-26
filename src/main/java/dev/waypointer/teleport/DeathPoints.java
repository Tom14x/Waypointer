package dev.waypointer.teleport;

import dev.waypointer.Settings;
import dev.waypointer.WaypointerPlugin;
import dev.waypointer.data.DeathPoint;
import dev.waypointer.data.PlayerData;
import dev.waypointer.menu.Ui;
import dev.waypointer.util.Text;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Temporary "death point" waypoint: set where the player died, shown at the top of
 * "Teleport to waypoint" and usable from every dimension. Never counted towards the waypoint limit.
 * A new death replaces the previous death point.
 * <p>
 * Duration (config "death-point.duration"): off, 1-999 minutes or unlimited. With a time limit the
 * remaining time is shown above the hotbar (like the teleport countdown); unlimited has no timer and
 * the death point stays until the next death.
 */
public final class DeathPoints implements Listener {

    private final WaypointerPlugin plugin;
    /** Players that currently see the timer above the hotbar (to clear it once when it ends). */
    private final Set<UUID> showing = new HashSet<>();

    public DeathPoints(WaypointerPlugin plugin) {
        this.plugin = plugin;
    }

    /** Starts the once-per-second hotbar timer. */
    public void start() {
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : plugin.getServer().getOnlinePlayers()) tick(p);
        }, 20L, 20L);
    }

    /** The player's death point if it exists and has not expired (expired ones are deleted). */
    public DeathPoint active(Player p) {
        int minutes = plugin.settings().deathPointMinutes();
        if (minutes == Settings.DEATH_OFF) return null;
        PlayerData d = plugin.store().player(p);
        DeathPoint dp = d.deathPoint();
        if (dp == null) return null;
        if (dp.expired(minutes)) {
            d.deathPoint(null);
            plugin.store().markDirty();
            return null;
        }
        return dp;
    }

    private void tick(Player p) {
        int minutes = plugin.settings().deathPointMinutes();
        DeathPoint dp = minutes > 0 ? active(p) : null;
        // the teleport countdown uses the same place - it has priority
        boolean barBusy = plugin.countdowns().isRunning(p)
                && "ACTIONBAR".equals(plugin.settings().countdownDisplay());
        if (dp != null && !p.isDead()) {
            if (!barBusy) {
                p.sendActionBar(Text.comp(plugin.messages().get(p, "death.actionbar",
                        "time", Ui.clock(dp.remaining(minutes)))));
            }
            showing.add(p.getUniqueId());
        } else if (showing.remove(p.getUniqueId()) && !barBusy) {
            p.sendActionBar(Text.comp(""));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (plugin.settings().deathPointMinutes() == Settings.DEATH_OFF || !p.hasPermission("waypointer.use")) return;
        Location loc = safe(p.getLocation());
        // no safe spot (End void): no death point - and the previous one is outdated now
        plugin.store().player(p).deathPoint(loc == null ? null : DeathPoint.of(loc, System.currentTimeMillis()));
        plugin.store().markDirty();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || active(p) == null) return;
            int minutes = plugin.settings().deathPointMinutes();
            if (minutes < 0) plugin.messages().send(p, "death.saved-unlimited");
            else plugin.messages().send(p, "death.saved", "minutes", minutes);
        }, 2L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        showing.remove(e.getPlayer().getUniqueId());
    }

    /**
     * Death in the void: use the highest block at that position instead (null if there is none,
     * e.g. above the End void - then no death point is created).
     */
    private static Location safe(Location l) {
        World w = l.getWorld();
        if (w == null) return null;
        if (l.getY() >= w.getMinHeight()) return l.clone();
        int top = w.getHighestBlockYAt(l.getBlockX(), l.getBlockZ());
        if (top <= w.getMinHeight() && w.getBlockAt(l.getBlockX(), top, l.getBlockZ()).getType().isAir()) return null;
        Location out = l.clone();
        out.setY(top + 1);
        return out;
    }
}
