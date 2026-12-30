package dev.waypointer;

import dev.waypointer.form.Icon;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Typed access to config.yml. Per-dimension values: dimensions.<dim>.<path> falling back to dimensions.default.<path>. */
public final class Settings {

    /** ALL = every waypoint is shown/usable everywhere, WORLD = only waypoints of the current world/dimension. */
    public enum DimensionMode { ALL, WORLD }

    public record WaypointIcon(String id, String name, Icon icon) {}

    private final WaypointerPlugin plugin;
    private FileConfiguration cfg;
    private boolean broken;
    private List<WaypointIcon> waypointIcons = List.of();

    public Settings(WaypointerPlugin plugin) {
        this.plugin = plugin;
    }

    /** Current layout of config.yml. Bump it when a value has to be converted (not just added/changed). */
    static final int CONFIG_VERSION = 8;

    public void load() {
        plugin.saveDefaultConfig();
        if (plugin.updater().readStrict(new File(plugin.getDataFolder(), "config.yml")) == null) {
            // syntax error: run with the built-in defaults and never write the file (admin values stay in it)
            broken = true;
            cfg = plugin.updater().bundled("config.yml");
            loadIcons();
            return;
        }
        broken = false;
        plugin.reloadConfig();
        cfg = plugin.getConfig();
        // in-place update: convert old layouts, then add settings that are new in this version
        boolean converted = migrate();
        int added = plugin.updater().addMissing(cfg, plugin.updater().bundled("config.yml"));
        if (added > 0) plugin.getLogger().info("config.yml: " + added + " new setting(s) added.");
        if (converted || added > 0) plugin.saveConfig();
        loadIcons();
    }

    /**
     * Converts config.yml files of older versions (renamed/removed settings, changed defaults).
     * Each step only touches what it has to; values the admin changed on purpose are kept.
     * @return true if something changed
     */
    private boolean migrate() {
        int version = cfg.contains("config-version", true) ? cfg.getInt("config-version") : 1;
        if (version >= CONFIG_VERSION) return false;
        if (version < 2) {
            // new defaults: all dimensions, limit 10 - only if the old defaults were still set
            if ("WORLD".equalsIgnoreCase(cfg.getString("general.dimension-mode", ""))) {
                cfg.set("general.dimension-mode", "ALL");
                plugin.getLogger().info("config.yml: dimension-mode WORLD -> ALL (new default).");
            }
            if (cfg.contains("dimensions.default.waypoint-limit", true) && cfg.getInt("dimensions.default.waypoint-limit") == 5) {
                cfg.set("dimensions.default.waypoint-limit", 10);
                plugin.getLogger().info("config.yml: waypoint-limit 5 -> 10 (new default).");
            }
        }
        if (version < 3) {
            // costs and the "dimension type" mode were removed
            for (String dim : new String[]{"default", "overworld", "nether", "end"}) {
                cfg.set("dimensions." + dim + ".economy", null);
            }
            if ("ENVIRONMENT".equalsIgnoreCase(cfg.getString("general.dimension-mode", ""))) {
                cfg.set("general.dimension-mode", "WORLD");
            }
        }
        if (version < 4) {
            // death point: enabled + duration-minutes (+ cross-dimension, bedrock-refresh-seconds) -> duration
            if (!cfg.contains("death-point.duration", true)) {
                if (cfg.contains("death-point.enabled", true) && !cfg.getBoolean("death-point.enabled")) {
                    cfg.set("death-point.duration", "off");
                } else if (cfg.contains("death-point.duration-minutes", true)) {
                    Integer m = parseDeathDuration(String.valueOf(cfg.get("death-point.duration-minutes")));
                    cfg.set("death-point.duration", m == null ? 5 : m);
                }
            }
            for (String old : new String[]{"enabled", "duration-minutes", "cross-dimension", "bedrock-refresh-seconds"}) {
                cfg.set("death-point." + old, null);
            }
        }
        if (version < 6) {
            // the items are always movable inside the inventory and never removable:
            // lock mode and "players may unlock the item" were removed
            cfg.set("menu-item.lock-mode", null);
            cfg.set("general.allow-unlock-menu-item", null);
        }
        if (version < 7) {
            // new default 3 -> 5 public waypoints, only if the admin never changed it
            if (cfg.getInt("dimensions.default.publishing.max-published", -1) == 3) {
                cfg.set("dimensions.default.publishing.max-published", 5);
            }
            // public waypoints are created with a fixed duration (1 day, 7 days, unlimited);
            // no free duration and no republishing any more. Reports and blacklists were removed.
            ConfigurationSection dims = cfg.getConfigurationSection("dimensions");
            if (dims != null) for (String d : dims.getKeys(false)) {
                cfg.set("dimensions." + d + ".publishing.max-duration-minutes", null);
                cfg.set("dimensions." + d + ".publishing.republish-cooldown-minutes", null);
            }
            for (String icon : new String[]{"my-published", "publish-new", "report", "visitors", "blacklist",
                    "unpublish", "republish", "reported"}) {
                cfg.set("menu-icons." + icon, null);
            }
        }
        if (version < 8) {
            // "Explore public waypoints" is now part of "Teleport to waypoint" (no own main menu button)
            // Public waypoints were reachable via "explore": where it was effectively on and "teleport"
            // effectively off (own value or the default's), "teleport" is switched on. That also shows
            // the private list again - there is only one button for both now.
            java.util.Set<String> dims = new java.util.LinkedHashSet<>(List.of("default", "overworld", "nether", "end"));
            ConfigurationSection ds = cfg.getConfigurationSection("dimensions");
            if (ds != null) dims.addAll(ds.getKeys(false));
            // decide on the old values of all dimensions first, then write (the default affects the others)
            Map<String, Boolean> oldTeleport = new java.util.LinkedHashMap<>(), teleport = new java.util.LinkedHashMap<>();
            for (String d : dims) {
                boolean t = effectiveButton(d, "teleport");
                oldTeleport.put(d, t);
                teleport.put(d, t || effectiveButton(d, "explore"));
            }
            for (String d : dims) {
                String path = "dimensions." + d + ".buttons.teleport";
                boolean wanted = teleport.get(d);
                if (wanted && !oldTeleport.get(d)) {
                    plugin.getLogger().info("config.yml: \"teleport\" button switched on in " + d
                            + " - public waypoints are now reached through it.");
                }
                if (!"default".equals(d) && wanted == teleport.get("default") && !cfg.isSet(path)) continue; // inherits correctly
                cfg.set(path, wanted);
            }
            for (String d : dims) cfg.set("dimensions." + d + ".buttons.explore", null);
        }
        cfg.set("config-version", CONFIG_VERSION);
        plugin.getLogger().info("config.yml converted from version " + version + " to " + CONFIG_VERSION + ".");
        return true;
    }

    /** Button switch as it applies in a dimension: own value, else the default's, else on. */
    private boolean effectiveButton(String dim, String button) {
        String own = "dimensions." + dim + ".buttons." + button;
        if (cfg.isSet(own)) return cfg.getBoolean(own, true);
        return cfg.getBoolean("dimensions.default.buttons." + button, true);
    }

    public FileConfiguration raw() { return cfg; }

    /** True if config.yml has a syntax error - the built-in defaults are used and nothing is saved. */
    public boolean broken() { return broken; }

    public void save() {
        if (broken) {
            plugin.getLogger().warning("config.yml has an error - changes from the Control Panel are not saved.");
            return;
        }
        plugin.saveConfig();
    }

    // ---------------------------------------------------------------- general
    public boolean giveItemOnFirstJoin() { return cfg.getBoolean("general.give-item-on-first-join", true); }
    public boolean alwaysRestoreItem() { return cfg.getBoolean("general.always-restore-locked-item", true); }
    public int maxNameLength() { return clamp(cfg.getInt("general.max-name-length", 100), 1, 1000); }
    // ---------------------------------------------------------------- death point
    public static final int DEATH_OFF = 0, DEATH_UNLIMITED = -1, DEATH_MAX_MINUTES = 999;

    /** Death point duration: {@link #DEATH_OFF}, {@link #DEATH_UNLIMITED} or 1-999 minutes. */
    public int deathPointMinutes() {
        Object v = cfg.get("death-point.duration");
        Integer m = parseDeathDuration(v == null ? null : String.valueOf(v));
        return m == null ? 5 : m;
    }

    /**
     * "0"/"aus"/"off" = off, "unbegrenzt"/"unlimited" = no expiry, 1-999 = minutes. null = invalid.
     * (YAML turns an unquoted off/no into the boolean false - accepted as off too.)
     */
    public static Integer parseDeathDuration(String s) {
        if (s == null) return null;
        s = s.trim().toLowerCase(Locale.ROOT);
        switch (s) {
            case "0", "aus", "off", "false", "no", "nein", "disabled" -> { return DEATH_OFF; }
            case "unbegrenzt", "unlimited", "infinite", "-1", "\u221e" -> { return DEATH_UNLIMITED; }
            default -> { }
        }
        if (!s.matches("\\d{1,9}")) return null;
        int n = Integer.parseInt(s);
        return n >= 1 && n <= DEATH_MAX_MINUTES ? n : null;
    }

    public String chatItemCommand() { return cfg.getString("general.chat-item-command", "./waypoint-menu"); }

    public DimensionMode dimensionMode() {
        return enumValue(DimensionMode.class, cfg.getString("general.dimension-mode"), DimensionMode.ALL);
    }

    public String defaultLanguage() { return cfg.getString("language.default", "en"); }
    public boolean allowLanguageChange() { return cfg.getBoolean("language.allow-player-change", true); }

    // ---------------------------------------------------------------- items
    public Material menuItemMaterial() { return material(cfg.getString("menu-item.material"), Material.COMPASS); }
    public int menuItemModelData() { return cfg.getInt("menu-item.custom-model-data", 0); }
    public int menuItemSlot() { return clamp(cfg.getInt("menu-item.preferred-slot", 8), -1, 35); }

    public Material panelItemMaterial() { return material(cfg.getString("control-panel-item.material"), Material.RECOVERY_COMPASS); }
    public int panelItemModelData() { return cfg.getInt("control-panel-item.custom-model-data", 0); }
    public int panelItemSlot() { return clamp(cfg.getInt("control-panel-item.preferred-slot", 7), -1, 35); }

    // ---------------------------------------------------------------- dimensions
    /** "overworld", "nether" or "end" - the settings key of a world. */
    public static String dimensionKey(World world) {
        return switch (world.getEnvironment()) {
            case NETHER -> "nether";
            case THE_END -> "end";
            default -> "overworld";
        };
    }

    private String dimPath(String dimKey, String path) {
        String specific = "dimensions." + dimKey + "." + path;
        return cfg.contains(specific, true) ? specific : "dimensions.default." + path;
    }

    public boolean dimBool(World w, String path, boolean def) { return dimBool(dimensionKey(w), path, def); }
    public int dimInt(World w, String path, int def) { return dimInt(dimensionKey(w), path, def); }

    public boolean dimBool(String dim, String path, boolean def) { return cfg.getBoolean(dimPath(dim, path), def); }
    public int dimInt(String dim, String path, int def) { return cfg.getInt(dimPath(dim, path), def); }

    /**
     * Sets a per-dimension value. "default" changes the value for all dimensions; for a single
     * dimension an override is only stored while it differs from the default - so later changes of
     * the default still apply to every dimension that wasn't set differently.
     */
    public void setDim(String dimKey, String path, Object value) {
        String def = "dimensions.default." + path;
        if ("default".equals(dimKey)) {
            cfg.set(def, value);
            return;
        }
        Object defValue = cfg.get(def);
        boolean sameAsDefault = defValue != null && String.valueOf(defValue).equals(String.valueOf(value));
        cfg.set("dimensions." + dimKey + "." + path, sameAsDefault ? null : value);
    }

    public boolean buttonEnabled(World w, String button) { return dimBool(w, "buttons." + button, true); }
    public int waypointLimit(World w) { return clamp(dimInt(w, "waypoint-limit", 10), 0, 999); }
    public int teleportCountdown(World w) { return clamp(dimInt(w, "teleport-countdown", 5), 0, 999); }
    public int createCountdown(World w) { return clamp(dimInt(w, "create-countdown", 15), 0, 999); }
    public int teleportCooldown(World w) { return Math.max(0, dimInt(w, "teleport-cooldown", 0)); }
    public boolean publishingEnabled(World w) { return dimBool(w, "publishing.enabled", true); }
    public int maxPublished(World w) { return clamp(dimInt(w, "publishing.max-published", 5), 0, 999); }

    // ---------------------------------------------------------------- effects / sounds
    public boolean particles() { return cfg.getBoolean("effects.particles", true); }
    public boolean cameraEffects() { return cfg.getBoolean("effects.camera-effects", true); }
    public boolean purpleFade() { return cfg.getBoolean("effects.purple-fade", true); }
    public String countdownDisplay() { return cfg.getString("effects.countdown-display", "ACTIONBAR").toUpperCase(Locale.ROOT); }
    public int longDistanceThreshold() { return cfg.getInt("effects.long-distance-threshold", 150); }
    public double moveTolerance() { return cfg.getDouble("effects.move-tolerance", 0.5); }
    public boolean cancelOnDamage() { return cfg.getBoolean("effects.cancel-on-damage", false); }

    /** Plays a configured sound by its namespaced key (string based = version independent). */
    public void playSound(Player p, String id) {
        ConfigurationSection s = cfg.getConfigurationSection("sounds." + id);
        if (s == null) return;
        String key = s.getString("sound", "");
        if (key.isEmpty()) return;
        float vol = (float) Math.max(0.1, Math.min(1.0, s.getDouble("volume", 1.0)));
        float pitch = (float) Math.max(0.1, Math.min(5.0, s.getDouble("pitch", 1.0)));
        try {
            p.playSound(p.getLocation(), key, SoundCategory.MASTER, vol, pitch);
        } catch (Throwable ignored) {
            // unknown sound key -> silently ignore
        }
    }

    public int autosaveMinutes() { return Math.max(1, cfg.getInt("storage.autosave-minutes", 5)); }

    // ---------------------------------------------------------------- icons
    public Icon menuIcon(String id) {
        ConfigurationSection s = cfg.getConfigurationSection("menu-icons." + id);
        if (s == null) return Icon.NONE;
        return new Icon(material(s.getString("java"), Material.PAPER), s.getString("bedrock", ""));
    }

    private void loadIcons() {
        List<WaypointIcon> list = new ArrayList<>();
        for (Map<?, ?> m : cfg.getMapList("waypoint-icons")) {
            Object id = m.get("id");
            if (id == null) continue;
            Object name = m.get("name");
            Object java = m.get("java");
            Object bedrock = m.get("bedrock");
            list.add(new WaypointIcon(String.valueOf(id),
                    name == null ? String.valueOf(id) : String.valueOf(name),
                    new Icon(material(java == null ? null : String.valueOf(java), Material.PAPER),
                            bedrock == null ? "" : String.valueOf(bedrock))));
        }
        if (list.isEmpty()) list.add(new WaypointIcon("none", "No icon", Icon.NONE));
        waypointIcons = Collections.unmodifiableList(list);
    }

    public List<WaypointIcon> waypointIcons() { return waypointIcons; }

    public WaypointIcon waypointIcon(String id) {
        for (WaypointIcon i : waypointIcons) if (i.id().equalsIgnoreCase(id)) return i;
        return waypointIcons.get(0);
    }

    // ---------------------------------------------------------------- helpers
    /** Material lookup that never throws, so renamed/removed materials in future versions only fall back. */
    public static Material material(String name, Material fallback) {
        if (name == null || name.isBlank()) return fallback;
        Material m = Material.matchMaterial(name.trim());
        return (m == null || !m.isItem() || m.isAir()) ? fallback : m;
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String name, E def) {
        if (name == null) return def;
        try {
            return Enum.valueOf(type, name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return def;
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
