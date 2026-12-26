package dev.waypointer.data;

import dev.waypointer.Settings;
import dev.waypointer.WaypointerPlugin;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Keeps all waypoints and player data in memory and stores them in data.yml.
 * Serialisation happens on the main thread, the file write asynchronously (atomic replace).
 */
public final class DataStore {

    private final WaypointerPlugin plugin;
    private final File file;
    private final Map<UUID, Waypoint> waypoints = new LinkedHashMap<>();
    private final Map<UUID, PlayerData> players = new LinkedHashMap<>();
    /** Layout of data.yml written by this version. */
    private static final int DATA_VERSION = 1;

    private volatile boolean dirty;
    /** data.yml exists but could not be read: never overwrite it (all waypoints would be lost). */
    private boolean loadFailed;
    private final Object writeLock = new Object();
    /** Snapshots are numbered; an older snapshot never overwrites a newer one (async autosave vs. shutdown). */
    private long snapshotSeq, writtenSeq;

    public DataStore(WaypointerPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
    }

    // ------------------------------------------------------------ load / save
    public void load() {
        waypoints.clear();
        players.clear();
        loadFailed = false;
        if (!file.exists()) return;
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(file);
        } catch (Exception e) {
            loadFailed = true;
            plugin.getLogger().log(Level.SEVERE, "data.yml could not be read - waypoints are NOT loaded and the file"
                    + " will NOT be changed. Fix the YAML error and restart the server.", e);
            return;
        }
        int version = y.getInt("data-version", 1);
        if (version > DATA_VERSION) {
            plugin.getLogger().warning("data.yml was written by a newer version of the plugin (data-version " + version
                    + "). Unknown entries may be lost when it is saved.");
        }
        ConfigurationSection ws = y.getConfigurationSection("waypoints");
        if (ws != null) for (String k : ws.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                waypoints.put(id, Waypoint.load(id, ws.getConfigurationSection(k)));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Skipping broken waypoint " + k, e);
            }
        }
        ConfigurationSection ps = y.getConfigurationSection("players");
        if (ps != null) for (String k : ps.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                players.put(id, PlayerData.load(id, ps.getConfigurationSection(k)));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Skipping broken player entry " + k, e);
            }
        }
    }

    public void markDirty() { dirty = true; }

    /** @param async false on shutdown */
    public void save(boolean async) {
        if (loadFailed || (!dirty && async)) return;
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        y.set("data-version", DATA_VERSION);
        ConfigurationSection ws = y.createSection("waypoints");
        for (Waypoint w : waypoints.values()) w.save(ws.createSection(w.id().toString()));
        ConfigurationSection ps = y.createSection("players");
        for (PlayerData d : players.values()) d.save(ps.createSection(d.uuid().toString()));
        String text = y.saveToString();
        long seq = ++snapshotSeq;
        Runnable write = () -> writeFile(text, seq);
        if (async) plugin.getServer().getScheduler().runTaskAsynchronously(plugin, write);
        else write.run();
    }

    /** Writes via a temp file + atomic move, so a crash never leaves a half-written data.yml. */
    private void writeFile(String text, long seq) {
        synchronized (writeLock) {
            if (seq < writtenSeq) return; // a newer snapshot was already written
            File tmp = new File(file.getParentFile(), "data.yml.tmp");
            try {
                plugin.getDataFolder().mkdirs();
                Files.writeString(tmp.toPath(), text, StandardCharsets.UTF_8);
                try {
                    Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                writtenSeq = seq;
            } catch (IOException e) {
                dirty = true; // retried by the next autosave
                plugin.getLogger().log(Level.SEVERE, "Could not save data.yml", e);
            }
        }
    }

    // ------------------------------------------------------------ players
    public PlayerData player(Player p) {
        PlayerData d = players.computeIfAbsent(p.getUniqueId(), PlayerData::new);
        if (!p.getName().equals(d.name())) {
            d.name(p.getName());
            // player renamed: show the new name as owner of their waypoints
            for (Waypoint w : waypoints.values()) if (p.getUniqueId().equals(w.owner())) w.ownerName(p.getName());
            dirty = true;
        }
        return d;
    }

    // ------------------------------------------------------------ waypoints
    public Waypoint waypoint(UUID id) { return waypoints.get(id); }

    public void add(Waypoint w) { waypoints.put(w.id(), w); dirty = true; }

    public void remove(Waypoint w) {
        waypoints.remove(w.id());
        for (PlayerData d : players.values()) d.favorites().remove(w.id());
        dirty = true;
    }

    /** Key that decides which waypoints are visible together (dimension-mode in config.yml). */
    public String scopeKey(World world) {
        return switch (plugin.settings().dimensionMode()) {
            case ALL -> "all";
            case WORLD -> "w:" + world.getName();
        };
    }

    private String scopeKey(Waypoint w) {
        return switch (plugin.settings().dimensionMode()) {
            case ALL -> "all";
            case WORLD -> "w:" + w.world();
        };
    }

    /** True if waypoints of all dimensions are shown everywhere (dimension-mode ALL). */
    public boolean allDimensions() {
        return plugin.settings().dimensionMode() == Settings.DimensionMode.ALL;
    }

    public boolean inScope(Waypoint w, World world) {
        return scopeKey(w).equals(scopeKey(world));
    }

    /**
     * The player's own waypoints visible in the given world: those of this world first, then the
     * others (only with dimension-mode ALL), each in creation order.
     */
    public List<Waypoint> owned(UUID owner, World world) {
        List<Waypoint> here = new ArrayList<>(), other = new ArrayList<>();
        for (Waypoint w : waypoints.values()) {
            if (!owner.equals(w.owner()) || !inScope(w, world)) continue;
            (world.getName().equals(w.world()) ? here : other).add(w);
        }
        here.addAll(other);
        return here;
    }

    /** Published (not expired) waypoints in the world/dimension, most recently (re)published first. */
    public List<Waypoint> published(World world) {
        List<Waypoint> out = new ArrayList<>();
        for (Waypoint w : waypoints.values()) {
            if (!w.isFeatured() && w.isPublished() && inScope(w, world)) out.add(w);
        }
        out.sort(Comparator.comparingLong(Waypoint::lastRepublish).reversed());
        return out;
    }

    public List<Waypoint> publishedBy(UUID owner, World world) {
        List<Waypoint> out = new ArrayList<>();
        for (Waypoint w : owned(owner, world)) if (w.isPublished()) out.add(w);
        return out;
    }

    public List<Waypoint> featured(World world) {
        List<Waypoint> out = new ArrayList<>();
        for (Waypoint w : waypoints.values()) if (w.isFeatured() && inScope(w, world)) out.add(w);
        return out;
    }

    public List<Waypoint> reported() {
        List<Waypoint> out = new ArrayList<>();
        for (Waypoint w : waypoints.values()) if (w.isReported()) out.add(w);
        out.sort(Comparator.comparingInt((Waypoint w) -> w.reports().size()).reversed());
        return out;
    }

    public Iterable<Waypoint> all() { return waypoints.values(); }
}
