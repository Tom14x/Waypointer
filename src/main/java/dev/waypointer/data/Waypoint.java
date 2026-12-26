package dev.waypointer.data;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** A waypoint. Featured waypoints (created by admins) have no owner. */
public final class Waypoint {

    public record Visitor(String name, int visits, long lastVisit, int blockedVisits) {}
    public record BlacklistEntry(String name, String reason, long since) {}
    public record Report(UUID reporter, String reporterName, String reason, long time) {}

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

    // publishing
    private long publishedAt;    // 0 = not published
    private long publishedUntil;
    private long lastRepublish;
    private int visits;
    private final Set<UUID> favoritedBy = new LinkedHashSet<>();
    private final Map<UUID, Visitor> visitors = new LinkedHashMap<>();
    private final Map<UUID, BlacklistEntry> blacklist = new LinkedHashMap<>();
    private final List<Report> reports = new ArrayList<>();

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

    // ------------------------------------------------------------ publishing
    public boolean isPublished() {
        return publishedAt > 0 && publishedUntil > System.currentTimeMillis();
    }

    public void publish(long durationMillis) {
        long now = System.currentTimeMillis();
        if (publishedAt == 0 || !isPublished()) publishedAt = now;
        lastRepublish = now;
        publishedUntil = now + durationMillis;
    }

    public void unpublish() {
        publishedAt = 0;
        publishedUntil = 0;
    }

    public long remainingMillis() {
        return Math.max(0, publishedUntil - System.currentTimeMillis());
    }

    public boolean isReported() {
        return !reports.isEmpty();
    }

    public void recordVisit(UUID visitor, String visitorName) {
        visits++;
        Visitor old = visitors.get(visitor);
        visitors.put(visitor, new Visitor(visitorName, old == null ? 1 : old.visits() + 1,
                System.currentTimeMillis(), old == null ? 0 : old.blockedVisits()));
    }

    public void recordBlockedVisit(UUID visitor, String visitorName) {
        Visitor old = visitors.get(visitor);
        visitors.put(visitor, new Visitor(visitorName, old == null ? 0 : old.visits(),
                old == null ? 0 : old.lastVisit(), (old == null ? 0 : old.blockedVisits()) + 1));
    }

    // ------------------------------------------------------------ getters / setters
    public UUID id() { return id; }
    public UUID owner() { return owner; }
    public boolean isFeatured() { return owner == null; }
    public String ownerName() { return ownerName; }
    public void ownerName(String n) { this.ownerName = n; }
    public String name() { return name; }
    public void name(String n) { this.name = n; }
    public String icon() { return icon; }
    public void icon(String i) { this.icon = i; }
    public String world() { return world; }
    public String dimension() { return dimension; }
    public long lastRepublish() { return lastRepublish; }
    public int visits() { return visits; }
    public Set<UUID> favoritedBy() { return favoritedBy; }
    public Map<UUID, Visitor> visitors() { return visitors; }
    public Map<UUID, BlacklistEntry> blacklist() { return blacklist; }
    public List<Report> reports() { return reports; }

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
        s.set("published-at", publishedAt);
        s.set("published-until", publishedUntil);
        s.set("last-republish", lastRepublish);
        s.set("visits", visits);
        s.set("favorited-by", favoritedBy.stream().map(UUID::toString).toList());
        ConfigurationSection vs = s.createSection("visitors");
        visitors.forEach((u, v) -> {
            ConfigurationSection e = vs.createSection(u.toString());
            e.set("name", v.name());
            e.set("visits", v.visits());
            e.set("last", v.lastVisit());
            e.set("blocked", v.blockedVisits());
        });
        ConfigurationSection bl = s.createSection("blacklist");
        blacklist.forEach((u, b) -> {
            ConfigurationSection e = bl.createSection(u.toString());
            e.set("name", b.name());
            e.set("reason", b.reason());
            e.set("since", b.since());
        });
        List<Map<String, Object>> rep = new ArrayList<>();
        for (Report r : reports) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("reporter", r.reporter().toString());
            m.put("reporter-name", r.reporterName());
            m.put("reason", r.reason());
            m.put("time", r.time());
            rep.add(m);
        }
        s.set("reports", rep);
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
        w.publishedAt = s.getLong("published-at");
        w.publishedUntil = s.getLong("published-until");
        w.lastRepublish = s.getLong("last-republish");
        w.visits = s.getInt("visits");
        for (String u : s.getStringList("favorited-by")) w.favoritedBy.add(UUID.fromString(u));
        ConfigurationSection vs = s.getConfigurationSection("visitors");
        if (vs != null) for (String k : vs.getKeys(false)) {
            ConfigurationSection e = vs.getConfigurationSection(k);
            if (e == null) continue;
            w.visitors.put(UUID.fromString(k), new Visitor(e.getString("name", ""), e.getInt("visits"), e.getLong("last"), e.getInt("blocked")));
        }
        ConfigurationSection bl = s.getConfigurationSection("blacklist");
        if (bl != null) for (String k : bl.getKeys(false)) {
            ConfigurationSection e = bl.getConfigurationSection(k);
            if (e == null) continue;
            w.blacklist.put(UUID.fromString(k), new BlacklistEntry(e.getString("name", ""), e.getString("reason", ""), e.getLong("since")));
        }
        for (Map<?, ?> m : s.getMapList("reports")) {
            Object rep = m.get("reporter");
            if (rep == null) continue;
            Object rn = m.get("reporter-name");
            Object rs = m.get("reason");
            Object t = m.get("time");
            w.reports.add(new Report(UUID.fromString(String.valueOf(rep)),
                    rn == null ? "" : String.valueOf(rn),
                    rs == null ? "" : String.valueOf(rs),
                    t instanceof Number n ? n.longValue() : 0L));
        }
        return w;
    }
}
