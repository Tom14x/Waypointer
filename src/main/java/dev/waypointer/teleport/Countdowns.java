package dev.waypointer.teleport;

import dev.waypointer.WaypointerPlugin;
import dev.waypointer.util.Text;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Countdowns for creating / updating waypoints and teleporting, like in the original:
 * the player has to stand still (and stay online), purple particles around him (visible for
 * everyone) and at the destination, popup text with the remaining seconds, and a purple
 * "camera" burst on teleport (stronger above the long-distance threshold).
 */
public final class Countdowns implements Listener {

    public enum Kind { CREATE, UPDATE, TELEPORT }

    private static final Color PURPLE = Color.fromRGB(190, 0, 255);
    private static final Color PINK = Color.fromRGB(255, 120, 255);

    private final class Running {
        final Player player;
        final Kind kind;
        final String name;
        final Location start;
        final Location destination; // TELEPORT only
        final Consumer<Player> onComplete;
        final Predicate<Player> atEnd;
        int remaining;
        int ticks;
        BukkitTask task;

        Running(Player player, Kind kind, String name, int seconds, Location destination,
                Predicate<Player> atEnd, Consumer<Player> onComplete) {
            this.atEnd = atEnd;
            this.player = player;
            this.kind = kind;
            this.name = name;
            this.start = player.getLocation();
            this.destination = destination;
            this.onComplete = onComplete;
            this.remaining = seconds;
        }
    }

    private final WaypointerPlugin plugin;
    private final Map<UUID, Running> running = new ConcurrentHashMap<>();

    public Countdowns(WaypointerPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isRunning(Player p) {
        return running.containsKey(p.getUniqueId());
    }

    /**
     * Starts a countdown. For TELEPORT the player is teleported to {@code destination} at the end,
     * then {@code onComplete} runs. For CREATE/UPDATE {@code onComplete} runs at the end (player's
     * location is the waypoint position). {@code atEnd} is checked right before (e.g. the waypoint
     * limit); returning false aborts silently (it should send its own message).
     */
    public void start(Player p, Kind kind, String name, int seconds, Location destination,
                      Predicate<Player> atEnd, Consumer<Player> onComplete) {
        cancel(p, null);
        if (p.hasPermission("waypointer.bypass.countdown")) seconds = 0;
        Running r = new Running(p, kind, name, seconds, destination, atEnd, onComplete);
        if (seconds <= 0) {
            finish(r, false); // 0 = instant, without particles / camera effects
            return;
        }
        running.put(p.getUniqueId(), r);
        showCountdown(r);
        tickSound(p);
        r.task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> tick(r), 5L, 5L);
    }

    /** @param reasonKey message key to send, or null for silent cancel */
    public void cancel(Player p, String reasonKey) {
        Running r = running.remove(p.getUniqueId());
        if (r == null) return;
        if (r.task != null) r.task.cancel();
        if (reasonKey != null && p.isOnline()) {
            plugin.messages().send(p, reasonKey);
            sound(p, "cancelled");
            p.sendActionBar(Text.comp(""));
        }
    }

    private void tick(Running r) {
        Player p = r.player;
        if (!p.isOnline() || running.get(p.getUniqueId()) != r) {
            cancel(p, null);
            return;
        }
        Location now = p.getLocation();
        if (now.getWorld() != r.start.getWorld() || now.distanceSquared(r.start) > Math.pow(plugin.settings().moveTolerance(), 2)) {
            cancel(p, "countdown.cancelled-moved");
            return;
        }
        r.ticks++;
        countdownParticles(r);
        if (r.ticks % 4 == 0) {
            r.remaining--;
            if (r.remaining <= 0) {
                running.remove(p.getUniqueId());
                r.task.cancel();
                finish(r, true);
                return;
            }
            showCountdown(r);
            tickSound(p);
        }
    }

    private void finish(Running r, boolean effects) {
        Player p = r.player;
        if (r.atEnd != null && !r.atEnd.test(p)) {
            p.sendActionBar(Text.comp(""));
            return;
        }
        if (r.kind != Kind.TELEPORT) {
            r.onComplete.accept(p);
            show(p, r.kind == Kind.CREATE ? "countdown.create-done" : "countdown.update-done", r.name, 0);
            sound(p, "created");
            if (effects && plugin.settings().particles()) burst(p.getLocation(), 40);
            return;
        }
        Location dest = r.destination;
        if (dest == null || dest.getWorld() == null) return;
        boolean far = p.getWorld() != dest.getWorld()
                || p.getLocation().distance(dest) > plugin.settings().longDistanceThreshold();
        if (effects) departureEffects(p, far);
        sound(p, "teleport");
        p.teleportAsync(dest).thenAccept(ok -> plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!ok || !p.isOnline()) return;
            show(p, "countdown.teleport-done", r.name, 0);
            sound(p, "teleport");
            if (effects) arrivalEffects(p, far);
            r.onComplete.accept(p);
        }));
    }

    // ------------------------------------------------------------------ display
    private void showCountdown(Running r) {
        String key = switch (r.kind) {
            case CREATE -> "countdown.creating";
            case UPDATE -> "countdown.updating";
            case TELEPORT -> "countdown.teleporting";
        };
        show(r.player, key, r.name, r.remaining);
    }

    private void show(Player p, String key, String name, int seconds) {
        String text = plugin.messages().get(p, key, "icon", "", "name", name, "seconds", seconds);
        String[] lines = text.split("\n", 2);
        switch (plugin.settings().countdownDisplay()) {
            case "TITLE" -> p.showTitle(Title.title(Text.comp(lines[0]), Text.comp(lines.length > 1 ? lines[1] : ""),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1300), Duration.ofMillis(250))));
            case "SUBTITLE" -> p.showTitle(Title.title(Text.comp(""), Text.comp(text.replace("\n", " §8¦ ")),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1300), Duration.ofMillis(250))));
            default -> p.sendActionBar(Text.comp(text.replace("\n", " §8¦ ")));
        }
    }

    // ------------------------------------------------------------------ sounds
    private void tickSound(Player p) {
        sound(p, "countdown-tick");
    }

    private void sound(Player p, String id) {
        if (plugin.store().player(p).sounds()) plugin.settings().playSound(p, id);
    }

    // ------------------------------------------------------------------ particles
    private void countdownParticles(Running r) {
        if (!plugin.settings().particles()) return;
        Location base = r.player.getLocation();
        spawn(base.getWorld(), Particle.WITCH, base.clone().add(0, 1, 0), 6, 0.5, 0.9, 0.5, 0.02, null);
        spawn(base.getWorld(), Particle.PORTAL, base.clone().add(0, 1, 0), 10, 0.4, 0.8, 0.4, 0.4, null);
        if (r.ticks % 2 == 0) {
            spawn(base.getWorld(), Particle.DUST, base.clone().add(0, 1, 0), 4, 0.6, 1.0, 0.6, 0,
                    new Particle.DustOptions(PURPLE, 1.6f));
        }
        if (r.destination != null && r.destination.getWorld() != null && r.ticks % 2 == 0) {
            Location d = r.destination.clone().add(0, 1, 0);
            spawn(d.getWorld(), Particle.WITCH, d, 6, 0.5, 0.9, 0.5, 0.02, null);
            spawn(d.getWorld(), Particle.DUST, d, 4, 0.5, 1.0, 0.5, 0, new Particle.DustOptions(PURPLE, 1.6f));
        }
    }

    private void departureEffects(Player p, boolean far) {
        if (plugin.settings().particles()) burst(p.getLocation(), far ? 120 : 70);
        if (plugin.settings().cameraEffects() && plugin.settings().purpleFade()) {
            // "purple fade": big purple particles right in front of the camera, only for this player
            Location eye = p.getEyeLocation();
            Location front = eye.clone().add(eye.getDirection().multiply(0.6));
            try {
                p.spawnParticle(Particle.DUST, front, far ? 160 : 90, 0.45, 0.35, 0.45, 0,
                        new Particle.DustOptions(PURPLE, 4.0f));
                p.spawnParticle(Particle.DUST, front, far ? 80 : 40, 0.6, 0.5, 0.6, 0,
                        new Particle.DustOptions(PINK, 3.0f));
            } catch (Throwable ignored) {}
        }
        if (plugin.settings().cameraEffects() && far) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 25, 0, false, false, false));
        }
    }

    private void arrivalEffects(Player p, boolean far) {
        if (plugin.settings().particles()) {
            Location l = p.getLocation().add(0, 1, 0);
            spawn(l.getWorld(), Particle.DUST, l, far ? 90 : 50, 0.5, 1.0, 0.5, 0, new Particle.DustOptions(PURPLE, 1.8f));
            spawn(l.getWorld(), Particle.REVERSE_PORTAL, l, far ? 80 : 40, 0.4, 0.9, 0.4, 0.05, null);
        }
        if (plugin.settings().cameraEffects() && plugin.settings().purpleFade()) {
            Location eye = p.getEyeLocation();
            Location front = eye.clone().add(eye.getDirection().multiply(0.6));
            try {
                p.spawnParticle(Particle.DUST, front, far ? 70 : 35, 0.6, 0.45, 0.6, 0, new Particle.DustOptions(PINK, 3.0f));
            } catch (Throwable ignored) {}
        }
    }

    private void burst(Location at, int count) {
        Location l = at.clone().add(0, 1, 0);
        spawn(l.getWorld(), Particle.DUST, l, count, 0.6, 1.0, 0.6, 0, new Particle.DustOptions(PURPLE, 2.2f));
        spawn(l.getWorld(), Particle.WITCH, l, count / 2, 0.5, 0.9, 0.5, 0.1, null);
    }

    /** Particle names change between versions now and then - never let that break a teleport. */
    private static <T> void spawn(World w, Particle particle, Location l, int count, double dx, double dy, double dz, double speed, T data) {
        if (w == null) return;
        try {
            if (data == null) w.spawnParticle(particle, l, count, dx, dy, dz, speed);
            else w.spawnParticle(particle, l, count, dx, dy, dz, speed, data);
        } catch (Throwable ignored) {}
    }

    // ------------------------------------------------------------------ events
    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        cancel(e.getPlayer(), null);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        cancel(e.getEntity(), null);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        cancel(e.getPlayer(), "countdown.cancelled-moved");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && plugin.settings().cancelOnDamage() && isRunning(p)) {
            cancel(p, "countdown.cancelled-damage");
        }
    }
}
