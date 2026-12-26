package dev.waypointer.data;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Temporary waypoint at the place where a player died. Not a {@link Waypoint}: it is not stored
 * with the normal waypoints and never counts towards the waypoint limit. Only the time of death is
 * stored; the expiry is computed from the currently configured duration, so changing the duration
 * also applies to existing death points. Wall-clock time: the timer also runs while the player is
 * offline or the server restarts.
 */
public record DeathPoint(String world, double x, double y, double z, float yaw, float pitch, long diedAt) {

    public static DeathPoint of(Location l, long diedAt) {
        return new DeathPoint(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch(), diedAt);
    }

    /** null if the world is not loaded. */
    public Location location() {
        World w = Bukkit.getWorld(world);
        return w == null ? null : new Location(w, x, y, z, yaw, pitch);
    }

    /** Remaining milliseconds for the given duration in minutes (negative duration = unlimited). */
    public long remaining(int minutes) {
        if (minutes < 0) return Long.MAX_VALUE;
        return diedAt + minutes * 60_000L - System.currentTimeMillis();
    }

    public boolean expired(int minutes) {
        return remaining(minutes) <= 0;
    }

    void save(ConfigurationSection s) {
        s.set("world", world);
        s.set("x", x);
        s.set("y", y);
        s.set("z", z);
        s.set("yaw", yaw);
        s.set("pitch", pitch);
        s.set("died", diedAt);
    }

    static DeathPoint load(ConfigurationSection s) {
        if (s == null || !s.contains("world")) return null;
        return new DeathPoint(s.getString("world", ""), s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                (float) s.getDouble("yaw"), (float) s.getDouble("pitch"),
                s.contains("died") ? s.getLong("died") : s.getLong("until") - 5 * 60_000L); // "until" = previous version
    }
}
