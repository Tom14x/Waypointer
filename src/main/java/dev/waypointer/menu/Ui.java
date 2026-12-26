package dev.waypointer.menu;

import dev.waypointer.Settings;
import dev.waypointer.WaypointerPlugin;
import dev.waypointer.data.PlayerData;
import dev.waypointer.data.Waypoint;
import dev.waypointer.form.Icon;
import dev.waypointer.util.Text;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared formatting helpers for all menus. */
public final class Ui {

    private static final Pattern DURATION = Pattern.compile("(\\d+)\\s*([dhm])", Pattern.CASE_INSENSITIVE);
    private static final Pattern COLOR = Pattern.compile("(§[0-9a-fA-F])");

    private final WaypointerPlugin plugin;

    public Ui(WaypointerPlugin plugin) {
        this.plugin = plugin;
    }

    public String t(Player p, String key, Object... kv) {
        return plugin.messages().get(p, key, kv);
    }

    public void send(Player p, String key, Object... kv) {
        plugin.messages().send(p, key, kv);
    }

    /** Button text, bold if the player enabled "Bold buttons font". */
    public String btn(Player p, String text) {
        if (!plugin.store().player(p).boldButtons()) return text;
        return "§l" + COLOR.matcher(text).replaceAll("$1§l");
    }

    /** Menu icon; "Slim buttons font" hides the button images for compact buttons. */
    public Icon icon(Player p, String id) {
        Icon i = plugin.settings().menuIcon(id);
        return slim(p) ? new Icon(i.java(), "") : i;
    }

    public Icon wpIcon(Player p, Waypoint w) {
        if (w.isReported()) return icon(p, "reported");
        Settings.WaypointIcon wi = plugin.settings().waypointIcon(w.icon());
        Icon i = wi.icon();
        if (!i.hasBedrockImage() && "none".equals(wi.id())) {
            i = new Icon(i.java(), ""); // "No icon"
        }
        return slim(p) ? new Icon(i.java(), "") : i;
    }

    private boolean slim(Player p) {
        return plugin.store().player(p).slimButtons();
    }

    /** Waypoint name as shown in lists: purple by default, grey when reported. */
    public String wpName(Waypoint w) {
        if (w.isReported()) return "§7" + Text.strip(w.name());
        String n = w.name();
        return (n.startsWith("§") ? "" : "§5") + n + "§r";
    }

    public String dimensionName(Player p, World w) {
        return t(p, "dimension." + Settings.dimensionKey(w));
    }

    public String dimensionName(Player p, String dimKey) {
        return t(p, "dimension." + dimKey);
    }

    /** "15m ↗" - distance and direction relative to where the player looks. */
    public String distance(Player p, Waypoint w) {
        return distance(p, w.location());
    }

    /** "   (Nether)" if the waypoint is in another world than the player, otherwise "". */
    public String otherDimension(Player p, Waypoint w) {
        if (w.world() == null || w.world().equals(p.getWorld().getName())) return "";
        return "   " + t(p, "common.other-dimension", "dimension", dimensionName(p, w.dimension()));
    }

    /** Distance + direction, or "(Nether)" if the location is in another world. */
    public String distance(Player p, Location loc) {
        if (loc == null) return "";
        if (loc.getWorld() != p.getWorld()) return t(p, "common.other-dimension", "dimension", dimensionName(p, loc.getWorld()));
        Location me = p.getLocation();
        double dx = loc.getX() - me.getX(), dz = loc.getZ() - me.getZ();
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz + Math.pow(loc.getY() - me.getY(), 2)));
        String[] arrows = t(p, "common.direction-arrows").split(",");
        String arrow = "";
        if (arrows.length == 8 && dist > 1) {
            double target = Math.toDegrees(Math.atan2(-dx, dz));   // Minecraft yaw of the direction
            double rel = ((target - me.getYaw()) % 360 + 360 + 22.5) % 360;
            arrow = " " + arrows[(int) (rel / 45) % 8].trim();
        }
        return t(p, "common.distance", "distance", dist) + arrow;
    }

    public PlayerData data(Player p) {
        return plugin.store().player(p);
    }

    // ------------------------------------------------------------------ durations / numbers
    /** 6d 23h 59m / 2h 5m / 14m */
    public static String duration(long millis) {
        long totalMin = Math.max(0, millis) / 60_000L;
        long d = totalMin / 1440, h = (totalMin % 1440) / 60, m = totalMin % 60;
        if (d > 0) return d + "d " + h + "h " + m + "m";
        if (h > 0) return h + "h " + m + "m";
        return m + "m";
    }

    /** 4:59 - remaining time of short timers. */
    public static String clock(long millis) {
        long s = Math.max(0, (millis + 999) / 1000);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    public static String durationInput(long minutes) {
        return (minutes / 1440) + "d " + ((minutes % 1440) / 60) + "h " + (minutes % 60) + "m";
    }

    /** Parses "7d 0h 30m", "2h", "90" (= minutes). Returns minutes, or -1 if invalid. */
    public static long parseMinutes(String s) {
        if (s == null) return -1;
        s = s.trim();
        if (s.isEmpty() || s.length() > 40) return -1;
        try {
            if (s.matches("\\d+")) return Long.parseLong(s);
            Matcher m = DURATION.matcher(s);
            long total = 0;
            boolean any = false;
            while (m.find()) {
                any = true;
                long v = Long.parseLong(m.group(1));
                total = Math.addExact(total, switch (m.group(2).toLowerCase(Locale.ROOT)) {
                    case "d" -> Math.multiplyExact(v, 1440L);
                    case "h" -> Math.multiplyExact(v, 60L);
                    default -> v;
                });
            }
            return any ? total : -1;
        } catch (ArithmeticException | NumberFormatException e) {
            return -1; // absurdly large number
        }
    }

    /** Integer in [min,max] or null. */
    public static Integer parseInt(String s, int min, int max) {
        try {
            int v = Integer.parseInt(s.trim());
            return (v < min || v > max) ? null : v;
        } catch (Exception e) {
            return null;
        }
    }

    public static Double parseDouble(String s) {
        try {
            return Double.parseDouble(s.trim().replace(',', '.'));
        } catch (Exception e) {
            return null;
        }
    }

    public List<String> iconNames() {
        List<String> out = new ArrayList<>();
        for (Settings.WaypointIcon i : plugin.settings().waypointIcons()) out.add(i.name());
        return out;
    }

    public List<Icon> iconList() {
        List<Icon> out = new ArrayList<>();
        for (Settings.WaypointIcon i : plugin.settings().waypointIcons()) out.add(i.icon());
        return out;
    }

    public int iconIndex(String id) {
        List<Settings.WaypointIcon> list = plugin.settings().waypointIcons();
        for (int i = 0; i < list.size(); i++) if (list.get(i).id().equalsIgnoreCase(id)) return i;
        return 0;
    }

    public String iconId(int index) {
        List<Settings.WaypointIcon> list = plugin.settings().waypointIcons();
        return list.get(Math.max(0, Math.min(index, list.size() - 1))).id();
    }
}
