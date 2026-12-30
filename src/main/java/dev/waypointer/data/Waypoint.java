package dev.waypointer.data;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A waypoint. Three kinds:
 * <ul>
 *   <li>private - owner set, {@code public} false: only in the owner's private list ("Teleport to waypoint")</li>
 *   <li>public  - owner set, {@code public} true: in the public list ("Teleport to waypoint") for everyone,
 *       until "public-until" (0 = unlimited); deleted when it expires. "public-since" = when it
 *       became public (only the latest time, missing in older data = "created")</li>
 *   <li>featured - no owner (created by admins), always in the public list</li>
 * </ul>
 */
public final class Waypoint {

    /** publicUntil value of a public waypoint that never expires. */
    public static final long UNLIMITED = 0L;

    private final UUID id;
    private UUID owner;          // null = featured waypoint
    private String ownerName;
    private String name;
    private String icon;
    private String world;        // world name
    private String dimension;    // overworld / nether / end
    private double x, y, z;
    private float yaw, pitch;
    private long created;

    private boolean isPublic;
    private long publicUntil;    // only for public waypoints, UNLIMITED = never expires
    private long publicSince;    // only for public waypoints: when it became public (0 = unknown -> created)
    private int visits;          // teleports of other players
    private final Set<UUID> favoritedBy = new LinkedHashSet<>();

    public Waypoint(UUID id) {
        this.id = id;
    }

    public static Waypoint create(UUID owner, String ownerName, String name, String icon, Location loc, String dimension) {
        Waypoint w = new Waypoint(UUID.randomUUID());
        w.owner = owner;
        w.ownerName = ownerName;
        w.name = name;
        w.icon = icon;
        w.setLocation(loc, dimension);
        w.created = System.currentTimeMillis();
        return w;
    }

    /** @param durationMillis how long it stays public, {@link #UNLIMITED} = forever */
    public static Waypoint createPublic(UUID owner, String ownerName, String name, String icon, Location loc,
                                        String dimension, long durationMillis) {
        Waypoint w = create(owner, ownerName, name, icon, loc, dimension);
        w.isPublic = true;
        w.publicUntil = durationMillis == UNLIMITED ? UNLIMITED : w.created + durationMillis;
        w.publicSince = w.created;
        return w;
    }

    // ------------------------------------------------------------ location
    public void setLocation(Location loc, String dimension) {
        this.world = loc.getWorld() == null ? "" : loc.getWorld().getName();
        this.dimension = dimension;
        this.x = loc.getX();
        this.y = loc.getY();
        this.z = loc.getZ();
        this.yaw = loc.getYaw();
        this.pitch = loc.getPitch();
    }

    /** null if the world is not loaded. */
    public Location location() {
        World w = Bukkit.getWorld(world);
        return w == null ? null : new Location(w, x, y, z, yaw, pitch);
    }

    public String coordsText() {
        return (int) Math.floor(x) + ", " + (int) Math.floor(y) + ", " + (int) Math.floor(z);
    }

    // ------------------------------------------------------------ kind
    public boolean isFeatured() { return owner == null; }
    public boolean isPublic() { return isPublic && owner != null; }
    public boolean isPrivate() { return !isPublic && owner != null; }
    public boolean isUnlimited() { return publicUntil == UNLIMITED; }

    /** Public waypoint whose time is up (removed by the DataStore). */
    public boolean isExpired() {
        return isPublic() && !isUnlimited() && publicUntil <= System.currentTimeMillis();
    }

    /** Shown in the public list: featured, or public and not expired. */
    public boolean isListed() {
        return isFeatured() || (isPublic() && !isExpired());
    }

    public long remainingMillis() {
        return isUnlimited() ? Long.MAX_VALUE : Math.max(0, publicUntil - System.currentTimeMillis());
    }

    public void countVisit() { visits++; }

    /**
     * True if this public waypoint is the copy that 1.2.0's conversion made of {@code priv}: same
     * owner, name, icon, world and exact position/rotation, created when it was published (not before).
     * Copies always had a time limit (1.1 had no unlimited publishing), so an unlimited one isn't a copy.
     */
    boolean isSplitCopyOf(Waypoint priv) {
        return isPublic() && !isUnlimited() && priv.isPrivate() && owner.equals(priv.owner)
                && name.equals(priv.name) && icon.equals(priv.icon) && world.equals(priv.world)
                && x == priv.x && y == priv.y && z == priv.z && yaw == priv.yaw && pitch == priv.pitch
                && created >= priv.created;
    }

    /** Public waypoint: new duration from now on, {@link #UNLIMITED} = forever. */
    public void publicDuration(long durationMillis) {
        if (!isPublic) return;
        publicUntil = durationMillis == UNLIMITED ? UNLIMITED : System.currentTimeMillis() + durationMillis;
    }

    /** Private -> public for the given duration ({@link #UNLIMITED} = forever). */
    void makePublic(long durationMillis) {
        if (isFeatured()) return;
        isPublic = true;
        publicSince = System.currentTimeMillis(); // replaces any earlier time - only the latest one is kept
        publicDuration(durationMillis);
    }

    /** Public -> private: no longer listed, teleport count and favourites are gone. */
    void makePrivate() {
        if (isFeatured()) return;
        isPublic = false;
        publicUntil = 0;
        publicSince = 0;
        clearStats();
    }

    void clearStats() {
        visits = 0;
        favoritedBy.clear();
    }

    // ------------------------------------------------------------ getters / setters
    public UUID id() { return id; }
    public UUID owner() { return owner; }
    public String ownerName() { return ownerName; }
    public void ownerName(String n) { this.ownerName = n; }
    public String name() { return name; }
    public void name(String n) { this.name = n; }
    public String icon() { return icon; }
    public void icon(String i) { this.icon = i; }
    public String world() { return world; }
    public String dimension() { return dimension; }
    /** When this public waypoint became public (sort order of the public list). */
    public long publicSince() { return publicSince > 0 ? publicSince : created; }
    public int visits() { return visits; }
    public Set<UUID> favoritedBy() { return favoritedBy; }

    // ------------------------------------------------------------ YAML
    void save(ConfigurationSection s) {
        s.set("owner", owner == null ? null : owner.toString());
        s.set("owner-name", ownerName);
        s.set("name", name);
        s.set("icon", icon);
        s.set("world", world);
        s.set("dimension", dimension);
        s.set("x", x);
        s.set("y", y);
        s.set("z", z);
        s.set("yaw", (double) yaw);
        s.set("pitch", (double) pitch);
        s.set("created", created);
        s.set("public", isPublic);
        if (isPublic) {
            s.set("public-until", publicUntil);
            if (publicSince > 0) s.set("public-since", publicSince);
        }
        s.set("visits", visits);
        s.set("favorited-by", favoritedBy.stream().map(UUID::toString).toList());
    }

    static Waypoint load(UUID id, ConfigurationSection s) {
        Waypoint w = new Waypoint(id);
        String o = s.getString("owner");
        w.owner = (o == null || o.isEmpty()) ? null : UUID.fromString(o);
        w.ownerName = s.getString("owner-name", "");
        w.name = s.getString("name", "waypoint");
        w.icon = s.getString("icon", "none");
        w.world = s.getString("world", "");
        w.dimension = s.getString("dimension", "overworld");
        w.x = s.getDouble("x");
        w.y = s.getDouble("y");
        w.z = s.getDouble("z");
        w.yaw = (float) s.getDouble("yaw");
        w.pitch = (float) s.getDouble("pitch");
        w.created = s.getLong("created");
        w.isPublic = s.getBoolean("public", false);
        w.publicUntil = s.getLong("public-until", UNLIMITED);
        w.publicSince = w.isPublic ? Math.max(0, s.getLong("public-since", 0)) : 0;
        w.visits = s.getInt("visits");
        for (String u : s.getStringList("favorited-by")) {
            try { w.favoritedBy.add(UUID.fromString(u)); } catch (IllegalArgumentException ignored) { }
        }
        return w;
    }

    /**
     * Conversion from data-version 1 (up to 1.1.x) to 3: every player waypoint was private and could additionally be
     * "published" for a while. A waypoint that is published right now becomes a public waypoint
     * without time limit (same id, so favourites keep working; the player can change the duration
     * under "Manage my waypoints"). All others stay private and lose the old statistics.
     * @return true if it became public
     */
    boolean convertLegacy(ConfigurationSection s) {
        if (owner == null) return false; // featured waypoints stay as they are
        long publishedAt = s.getLong("published-at");
        long until = s.getLong("published-until");
        if (publishedAt > 0 && until > System.currentTimeMillis()) {
            isPublic = true;
            publicUntil = UNLIMITED;
            publicSince = publishedAt;
            return true;
        }
        isPublic = false;
        clearStats(); // teleports / favourites of an old publication that already ended
        return false;
    }
}
