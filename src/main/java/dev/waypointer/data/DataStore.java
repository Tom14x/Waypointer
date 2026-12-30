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
     * <ul>
     *   <li>1 = up to 1.1.x: all player waypoints private, optionally "published" for a while</li>
     *   <li>2 = 1.2.0: private and public waypoints; its conversion from 1 split a published waypoint
     *       into the private one plus a public copy (with the remaining time)</li>
     *   <li>3 = since 1.2.1: like 2, but a converted published waypoint is only public, without time limit</li>
     * </ul>
     * A new optional field that older versions can simply ignore (e.g. "public-since" in 1.2.2, falls
     * back to "created") doesn't need a new number - only a change of meaning or layout does.
     */
    private static final int DATA_VERSION = 3;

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
        if (!file.exists()) return;                       // fresh install: first save writes DATA_VERSION
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(file);
        } catch (Exception e) {
            loadFailed = true;
            plugin.getLogger().log(Level.SEVERE, "data.yml could not be read - waypoints are NOT loaded and the file"
                    + " will NOT be changed. Fix the YAML error and restart the server.", e);
            return;
        }
        if (y.getKeys(false).isEmpty()) return;           // empty file: nothing to load or convert
        if (y.contains("waypoints") && !y.isConfigurationSection("waypoints")
                || y.contains("players") && !y.isConfigurationSection("players")) {
            loadFailed = true;
            plugin.getLogger().severe("data.yml has an unexpected structure (waypoints/players) - it is NOT loaded"
                    + " and will NOT be changed. Fix the file and restart the server.");
            return;
        }
        int version = dataVersion(y);
        if (version > DATA_VERSION) {
            // written by a newer plugin version (downgrade): saving would drop its new data
            loadFailed = true;
            plugin.getLogger().severe("data.yml was written by a newer version of the plugin (data-version " + version
                    + ", this version knows " + DATA_VERSION + "). It is loaded read-only and NOT saved - install the"
                    + " newer version again.");
        }
        boolean convert = version < DATA_VERSION;
        File backup = convert ? createBackup(version) : null;   // null if that failed -> loadFailed

        // ---- read entries (each in the layout of its version), remember the file order
        int skippedWaypoints = 0, skippedPlayers = 0;
        Map<UUID, ConfigurationSection> raw = new LinkedHashMap<>();
        ConfigurationSection ws = y.getConfigurationSection("waypoints");
        int sourceWaypoints = ws == null ? 0 : ws.getKeys(false).size();
        if (ws != null) for (String k : ws.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                ConfigurationSection sec = ws.getConfigurationSection(k);
                waypoints.put(id, Waypoint.load(id, sec));
                raw.put(id, sec);
            } catch (Exception e) {
                skippedWaypoints++;
                plugin.getLogger().log(Level.WARNING, "Skipping broken waypoint " + k, e);
            }
        }
        ConfigurationSection ps = y.getConfigurationSection("players");
        int sourcePlayers = ps == null ? 0 : ps.getKeys(false).size();
        if (ps != null) for (String k : ps.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                players.put(id, PlayerData.load(id, ps.getConfigurationSection(k)));
            } catch (Exception e) {
                skippedPlayers++;
                plugin.getLogger().log(Level.WARNING, "Skipping broken player entry " + k, e);
            }
        }

        // ---- convert older layouts once (in memory; written and verified below)
        int removedByMigration = 0;
        if (convert && !loadFailed) {
            try {
                removedByMigration = migrate(version, raw);
            } catch (RuntimeException e) {
                loadFailed = true; // never write a half converted state
                plugin.getLogger().log(Level.SEVERE, "Converting data.yml failed - the file is NOT changed (changes in"
                        + " the game are not saved). The original is also kept as " + backup.getName() + ".", e);
            }
        }
        // favourites of waypoints that no longer exist or aren't public (e.g. deleted while the server was down)
        for (PlayerData d : players.values()) {
            if (d.favorites().removeIf(f -> waypoints.get(f) == null || !waypoints.get(f).isListed())) dirty = true;
        }
        int purged = purgeExpired().size();
        if (convert && !loadFailed) {
            int expectedWaypoints = sourceWaypoints - skippedWaypoints - removedByMigration - purged;
            int expectedPlayers = sourcePlayers - skippedPlayers;
            finishConversion(backup, skippedWaypoints + skippedPlayers, expectedWaypoints, expectedPlayers);
        }
    }

    /**
     * data-version of the file. 1.1 always wrote "data-version: 1"; a file without it is treated as 1,
     * unless its entries already have the newer "public" field (hand-edited) - then it is not converted.
     */
    private int dataVersion(YamlConfiguration y) {
        if (y.isInt("data-version")) return Math.max(1, y.getInt("data-version"));
        ConfigurationSection ws = y.getConfigurationSection("waypoints");
        if (ws != null) for (String k : ws.getKeys(false)) {
            if (ws.isSet(k + ".public")) {
                plugin.getLogger().warning("data.yml has no data-version but already uses the current layout - not converted.");
                return DATA_VERSION;
            }
        }
        return 1;
    }

    /**
     * Converts an older layout to DATA_VERSION, one step per old version - so a jump over several
     * releases runs every needed step, a single update only its own. A future format change:
     * DATA_VERSION + 1 and one more step at the end ({@code if (from < N) ...}) that works on the
     * already converted data in memory.
     * @param raw the entries as read from the file (for fields only older layouts have)
     * @return number of waypoints removed by the conversion
     */
    private int migrate(int from, Map<UUID, ConfigurationSection> raw) {
        int removed = 0;
        if (from < 2) {
            // 1 (up to 1.1) -> 3: published waypoints become public without time limit, all others
            // private. This already gives the meaning of layout 3, so the 2 -> 3 repair is not needed.
            int madePublic = 0;
            for (Map.Entry<UUID, ConfigurationSection> e : raw.entrySet()) {
                Waypoint w = waypoints.get(e.getKey());
                if (w != null && w.convertLegacy(e.getValue())) madePublic++;
            }
            plugin.getLogger().info("data.yml: " + madePublic
                    + " published waypoint(s) are now public waypoints without time limit, all others private.");
        } else if (from < 3) {
            // 2 (1.2.0) -> 3: undo the split of 1.2.0 (not after step 1: that already gives layout 3)
            removed = mergeSplitCopies(new ArrayList<>(raw.keySet()));
            plugin.getLogger().info("data.yml: " + removed + " waypoint(s) that 1.2.0 had split into a private"
                    + " waypoint and a public copy are now only public, without time limit.");
        }
        // Future steps: each one its own "if (from < N) { ... }" here - NOT "else if" - so that it also
        // runs for files that went through the steps above (jumps over several versions).
        // if (from < 4) { ... }
        plugin.getLogger().info("data.yml converted from data-version " + from + " to " + DATA_VERSION + ".");
        return removed;
    }

    /** Backup before a conversion; own name per run. null (and loadFailed) if it can't be created. */
    private File createBackup(int version) {
        String base = "data.yml.backup-v" + version;
        File backup = new File(file.getParentFile(), base);
        if (backup.exists()) backup = new File(file.getParentFile(), base + "-" + System.currentTimeMillis());
        try {
            Files.copy(file.toPath(), backup.toPath());
            return backup;
        } catch (IOException e) {
            // without a backup the old file must not be touched: work in memory only, never save
            loadFailed = true;
            plugin.getLogger().log(Level.SEVERE, "Could not create " + backup.getName() + " - data.yml is NOT converted"
                    + " and will NOT be changed (changes in the game are not saved). Fix the cause and restart.", e);
            return null;
        }
    }

    /**
     * Writes the converted data.yml right away and checks it against what was expected from the old
     * file. Only if everything went fine the backup is deleted again; otherwise it stays and the log
     * says why.
     */
    private void finishConversion(File backup, int skipped, int expectedWaypoints, int expectedPlayers) {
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
                if (check.getInt("data-version") != DATA_VERSION || count != expectedWaypoints || playerCount != expectedPlayers) {
                    problem = "the written file does not match (" + count + "/" + expectedWaypoints + " waypoints, "
                            + playerCount + "/" + expectedPlayers + " players)";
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
     * data-version 2 (1.2.0) turned a published waypoint into the private waypoint plus a public copy
     * with the same owner, name, icon and exact position, stored directly after it. Since 1.2.1 such a
     * waypoint is only public and without time limit: the private twin is removed, the copy becomes
     * unlimited (also if its old time is already up). Public waypoints the players created themselves
     * in 1.2.0 were appended at the end and never directly follow an identical private one, so they
     * stay as they are.
     * @param order waypoint ids in file order
     * @return number of merged pairs (= removed private twins)
     */
    private int mergeSplitCopies(List<UUID> order) {
        int merged = 0;
        for (int i = 0; i + 1 < order.size(); i++) {
            Waypoint priv = waypoints.get(order.get(i));
            Waypoint pub = waypoints.get(order.get(i + 1));
            if (priv == null || pub == null || !pub.isSplitCopyOf(priv)) continue;
            remove(priv);
            pub.publicDuration(Waypoint.UNLIMITED);
            merged++;
            i++; // the copy can't be the private part of another pair
        }
        return merged;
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

    /** Own private waypoint becomes public for the given duration. */
    public void makePublic(Waypoint w, long durationMillis) {
        w.makePublic(durationMillis);
        dirty = true;
    }

    /** Own public waypoint becomes private; it disappears from the favourites of all players. */
    public void makePrivate(Waypoint w) {
        w.makePrivate();
        for (PlayerData d : players.values()) d.favorites().remove(w.id());
        dirty = true;
    }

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

    /** Public (not expired) waypoints of all players in the world/dimension, most recently made public first. */
    public List<Waypoint> published(World world) {
        List<Waypoint> out = new ArrayList<>();
        for (Waypoint w : waypoints.values()) {
            if (w.isPublic() && !w.isExpired() && inScope(w, world)) out.add(w);
        }
        out.sort(Comparator.comparingLong(Waypoint::publicSince).reversed());
        return out;
    }

    public List<Waypoint> featured(World world) {
        List<Waypoint> out = new ArrayList<>();
        for (Waypoint w : waypoints.values()) if (w.isFeatured() && inScope(w, world)) out.add(w);
        return out;
    }

    public Iterable<Waypoint> all() { return waypoints.values(); }
}
