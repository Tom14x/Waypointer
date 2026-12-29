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
    /**
     * Layout of data.yml written by this version.
     * 1 = up to 1.1.x (private waypoints that could be published), 2 = private and public waypoints.
     */
    private static final int DATA_VERSION = 2;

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
        boolean legacy = version < 2;
        File backup = null;
        if (legacy) {
            // own name for every conversion run, so an older kept backup is never mixed up with this one
            backup = new File(file.getParentFile(), "data.yml.backup-v1");
            if (backup.exists()) backup = new File(file.getParentFile(), "data.yml.backup-v1-" + System.currentTimeMillis());
            try {
                Files.copy(file.toPath(), backup.toPath());
            } catch (IOException e) {
                // without a backup the old file must not be touched: work in memory only, never save
                loadFailed = true;
                plugin.getLogger().log(Level.SEVERE, "Could not create " + backup.getName() + " - data.yml is NOT converted"
                        + " and will NOT be changed (changes in the game are not saved). Fix the cause and restart.", e);
            }
        }
        int skipped = 0;
        Map<UUID, UUID> splitIds = new LinkedHashMap<>(); // old published waypoint -> its new public copy
        ConfigurationSection ws = y.getConfigurationSection("waypoints");
        if (ws != null) for (String k : ws.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                ConfigurationSection sec = ws.getConfigurationSection(k);
                Waypoint w = Waypoint.load(id, sec);
                waypoints.put(id, w);
                if (legacy) {
                    Waypoint pub = Waypoint.splitLegacyPublished(w, sec);
                    if (pub != null) {
                        waypoints.put(pub.id(), pub);
                        splitIds.put(id, pub.id());
                    }
                }
            } catch (Exception e) {
                skipped++;
                plugin.getLogger().log(Level.WARNING, "Skipping broken waypoint " + k, e);
            }
        }
        ConfigurationSection ps = y.getConfigurationSection("players");
        if (ps != null) for (String k : ps.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                players.put(id, PlayerData.load(id, ps.getConfigurationSection(k)));
            } catch (Exception e) {
                skipped++;
                plugin.getLogger().log(Level.WARNING, "Skipping broken player entry " + k, e);
            }
        }
        if (legacy && !loadFailed) {
            try {
                convertLegacy(splitIds);
            } catch (RuntimeException e) {
                loadFailed = true;
                plugin.getLogger().log(Level.SEVERE, "Converting data.yml failed - the file is NOT changed.", e);
            }
        }
        // favourites of waypoints that no longer exist (e.g. deleted while the server was down)
        for (PlayerData d : players.values()) {
            if (d.favorites().removeIf(f -> waypoints.get(f) == null || !waypoints.get(f).isListed())) dirty = true;
        }
        if (legacy && !loadFailed) {
            try {
                finishConversion(backup, skipped);
            } catch (RuntimeException e) {
                loadFailed = true; // never write a half converted state
                plugin.getLogger().log(Level.SEVERE, "Converting data.yml failed - the file is NOT changed (changes in"
                        + " the game are not saved). The original is also kept as " + backup.getName() + ".", e);
            }
        } else {
            purgeExpired();
        }
    }

    /**
     * Writes the converted data.yml right away and checks it. Only if everything went fine (no broken
     * entries, file written and readable with all waypoints) the backup is deleted again; otherwise
     * it stays and the log says why.
     */
    private void finishConversion(File backup, int skipped) {
        purgeExpired();
        dirty = true;
        String problem = null;
        if (skipped > 0) {
            problem = skipped + " broken entr" + (skipped == 1 ? "y was" : "ies were") + " skipped";
        } else if (!save(false)) {
            problem = "the converted file could not be written";
        } else {
            try {
                YamlConfiguration check = new YamlConfiguration();
                check.load(file);
                ConfigurationSection cw = check.getConfigurationSection("waypoints");
                ConfigurationSection cp = check.getConfigurationSection("players");
                int count = cw == null ? 0 : cw.getKeys(false).size();
                int playerCount = cp == null ? 0 : cp.getKeys(false).size();
                if (check.getInt("data-version") != DATA_VERSION || count != waypoints.size() || playerCount != players.size()) {
                    problem = "the written file does not match (" + count + "/" + waypoints.size() + " waypoints, "
                            + playerCount + "/" + players.size() + " players)";
                }
            } catch (Exception e) {
                problem = "the written file can't be read: " + e.getMessage();
            }
        }
        if (problem == null) {
            if (backup.delete()) {
                plugin.getLogger().info("Conversion verified, " + backup.getName() + " deleted.");
            } else {
                plugin.getLogger().warning("Conversion verified, but " + backup.getName() + " could not be deleted.");
            }
        } else {
            plugin.getLogger().warning("Check the conversion of data.yml: " + problem + ". The original file is kept as "
                    + backup.getName() + ".");
        }
    }

    /**
     * Conversion from data-version 1: published waypoints were split into the private waypoint and a
     * public copy (see Waypoint#splitLegacyPublished); favourites now point to the public copy.
     * Writing and checking: see finishConversion.
     */
    private void convertLegacy(Map<UUID, UUID> splitIds) {
        // private waypoints have no statistics any more (old publication that already ended)
        for (Waypoint w : waypoints.values()) {
            if (w.isPrivate()) w.clearStats();
        }
        for (PlayerData d : players.values()) {
            List<UUID> favs = new ArrayList<>(d.favorites());
            d.favorites().clear();
            for (UUID f : favs) {
                UUID mapped = splitIds.getOrDefault(f, f);
                Waypoint w = waypoints.get(mapped);
                if (w != null && w.isListed()) d.favorites().add(mapped); // private waypoints can't be favourites
            }
        }
        plugin.getLogger().info("data.yml converted to data-version " + DATA_VERSION + ": " + splitIds.size()
                + " published waypoint(s) split into a private and a public waypoint.");
        dirty = true;
    }

    /**
     * Deletes public waypoints whose time is up (called on load and every minute).
     * @return the removed waypoints
     */
    public List<Waypoint> purgeExpired() {
        List<Waypoint> gone = new ArrayList<>();
        for (Waypoint w : waypoints.values()) if (w.isExpired()) gone.add(w);
        for (Waypoint w : gone) remove(w);
        return gone;
    }

    public void markDirty() { dirty = true; }

    /**
     * @param async false on shutdown
     * @return synchronous save: true if the file was written; asynchronous: always false
     */
    public boolean save(boolean async) {
        if (loadFailed || (!dirty && async)) return false;
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        y.set("data-version", DATA_VERSION);
        ConfigurationSection ws = y.createSection("waypoints");
        for (Waypoint w : waypoints.values()) w.save(ws.createSection(w.id().toString()));
        ConfigurationSection ps = y.createSection("players");
        for (PlayerData d : players.values()) d.save(ps.createSection(d.uuid().toString()));
        String text = y.saveToString();
        long seq = ++snapshotSeq;
        if (async) {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> writeFile(text, seq));
            return false;
        }
        return writeFile(text, seq);
    }

    /** Writes via a temp file + atomic move, so a crash never leaves a half-written data.yml. */
    private boolean writeFile(String text, long seq) {
        synchronized (writeLock) {
            if (seq < writtenSeq) return true; // a newer snapshot was already written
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
                return true;
            } catch (IOException e) {
                dirty = true; // retried by the next autosave
                plugin.getLogger().log(Level.SEVERE, "Could not save data.yml", e);
                return false;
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
     * The player's own private waypoints visible in the given world: those of this world first, then
     * the others (only with dimension-mode ALL), each in creation order.
     */
    public List<Waypoint> owned(UUID owner, World world) {
        return own(owner, world, false);
    }

    /** The player's own public (not expired) waypoints, same order as {@link #owned}. */
    public List<Waypoint> ownedPublic(UUID owner, World world) {
        return own(owner, world, true);
    }

    private List<Waypoint> own(UUID owner, World world, boolean pub) {
        List<Waypoint> here = new ArrayList<>(), other = new ArrayList<>();
        for (Waypoint w : waypoints.values()) {
            if (!owner.equals(w.owner()) || w.isPublic() != pub || w.isExpired() || !inScope(w, world)) continue;
            (world.getName().equals(w.world()) ? here : other).add(w);
        }
        here.addAll(other);
        return here;
    }

    /** Public (not expired) waypoints of all players in the world/dimension, newest first. */
    public List<Waypoint> published(World world) {
        List<Waypoint> out = new ArrayList<>();
        for (Waypoint w : waypoints.values()) {
            if (w.isPublic() && !w.isExpired() && inScope(w, world)) out.add(w);
        }
        out.sort(Comparator.comparingLong(Waypoint::created).reversed());
        return out;
    }

    public List<Waypoint> featured(World world) {
        List<Waypoint> out = new ArrayList<>();
        for (Waypoint w : waypoints.values()) if (w.isFeatured() && inScope(w, world)) out.add(w);
        return out;
    }

    public Iterable<Waypoint> all() { return waypoints.values(); }
}
