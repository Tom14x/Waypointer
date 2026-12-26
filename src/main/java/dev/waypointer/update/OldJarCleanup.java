package dev.waypointer.update;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.logging.Level;

/**
 * Removes jars of older versions of this plugin from the plugins folder, so that replacing the jar
 * (even under a different file name) never leaves two copies behind:
 * <ul>
 *   <li>other jars with the same plugin name and an OLDER version</li>
 *   <li>the jar of the predecessor "MPWaypoints" (recognised by name + main class)</li>
 * </ul>
 * Foreign plugins are never touched. Copies with the same or a newer version are only reported -
 * so the running jar itself can never be deleted, even if Paper runs it from a remapped copy.
 */
public final class OldJarCleanup {

    private static final String LEGACY_NAME = "MPWaypoints";
    private static final String LEGACY_MAIN = "dev.mpwaypoints.WaypointsPlugin";

    private final JavaPlugin plugin;

    public OldJarCleanup(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /** Disables the predecessor "MPWaypoints" if it is running next to this plugin. */
    public static void disableLegacyPlugin(JavaPlugin plugin) {
        Plugin legacy = plugin.getServer().getPluginManager().getPlugin(LEGACY_NAME);
        if (legacy != null && legacy.isEnabled() && LEGACY_MAIN.equals(legacy.getPluginMeta().getMainClass())) {
            plugin.getServer().getPluginManager().disablePlugin(legacy);
            plugin.getLogger().warning("Disabled the old plugin " + LEGACY_NAME + " (replaced by " + plugin.getName() + ").");
        }
    }

    public void run() {
        File folder = plugin.getDataFolder().getParentFile(); // plugins/
        File[] jars = folder == null ? null : folder.listFiles((d, n) -> n.toLowerCase().endsWith(".jar"));
        if (jars == null) return;
        String ownVersion = plugin.getPluginMeta().getVersion();
        for (File jar : jars) {
            YamlConfiguration desc = describe(jar);
            if (desc == null) continue;
            String name = desc.getString("name", "");
            String version = desc.getString("version", "0");
            if (LEGACY_NAME.equals(name) && LEGACY_MAIN.equals(desc.getString("main", ""))) {
                delete(jar, name + " " + version);
            } else if (plugin.getName().equals(name)) {
                int cmp = compare(version, ownVersion);
                if (cmp < 0) {
                    delete(jar, name + " " + version);
                } else if (cmp > 0) {
                    plugin.getLogger().warning("plugins/" + jar.getName() + " contains a newer version (" + version
                            + ") than the running one (" + ownVersion + ") - remove the older jar.");
                }
                // same version: that's the running jar (or an identical copy) - leave it alone
            }
        }
    }

    private void delete(File jar, String what) {
        if (jar.delete()) {
            plugin.getLogger().info("Removed old jar plugins/" + jar.getName() + " (" + what + ").");
        } else {
            jar.deleteOnExit();
            plugin.getLogger().warning("Old jar plugins/" + jar.getName() + " (" + what
                    + ") could not be deleted now - it will be removed when the server stops.");
        }
    }

    /** plugin.yml of a jar, null if it has none or can't be read. */
    private YamlConfiguration describe(File jar) {
        try (JarFile jf = new JarFile(jar)) {
            JarEntry e = jf.getJarEntry("plugin.yml");
            if (e == null) return null;
            try (Reader r = new InputStreamReader(jf.getInputStream(e), StandardCharsets.UTF_8)) {
                return YamlConfiguration.loadConfiguration(r);
            }
        } catch (Exception ex) {
            plugin.getLogger().log(Level.FINE, "Could not read " + jar, ex);
            return null;
        }
    }

    /** Compares versions like 1.2.10 numerically; non-numeric suffixes (-SNAPSHOT+abc) are ignored. */
    static int compare(String a, String b) {
        String[] x = core(a).split("\\."), y = core(b).split("\\.");
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            long p = i < x.length && !x[i].isEmpty() ? parse(x[i]) : 0;
            long q = i < y.length && !y[i].isEmpty() ? parse(y[i]) : 0;
            if (p != q) return Long.compare(p, q);
        }
        return 0;
    }

    /** "1.2.3-SNAPSHOT+abc" -> "1.2.3" */
    private static String core(String v) {
        return v == null ? "0" : v.trim().replaceAll("[^0-9.].*$", "");
    }

    private static long parse(String s) {
        try {
            return Long.parseLong(s.length() > 18 ? s.substring(0, 18) : s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
