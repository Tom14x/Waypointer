package dev.waypointer.update;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;

/**
 * Helpers for updating the files in the plugin folder in place when the jar is replaced by a newer
 * version. No hidden state: values the admin set are never overwritten here, only missing keys are
 * added. Conversions (renamed/removed keys, changed defaults) are explicit steps in
 * {@code Settings#migrate} driven by {@code config-version}.
 */
public final class YamlUpdater {

    private final JavaPlugin plugin;

    public YamlUpdater(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Reads a YAML file strictly. @return null if the file has a syntax error (the error is logged);
     * Bukkit's loadConfiguration would silently return an empty config instead.
     */
    public YamlConfiguration readStrict(File file) {
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(file);
            return y;
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, file.getName() + " has an error and is NOT used or changed."
                    + " Built-in defaults are used until it is fixed (then /waypoints reload).", e);
            return null;
        }
    }

    /** The bundled version of a resource from the jar (empty if missing). */
    public YamlConfiguration bundled(String resource) {
        try (InputStream in = plugin.getResource(resource)) {
            if (in == null) return new YamlConfiguration();
            try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return YamlConfiguration.loadConfiguration(r);
            }
        } catch (IOException e) {
            return new YamlConfiguration();
        }
    }

    /**
     * Adds every key of {@code bundled} that is missing in {@code target}, with its comments.
     * Existing values are never changed.
     *
     * @return number of added keys (the caller saves the file if > 0)
     */
    public int addMissing(FileConfiguration target, YamlConfiguration bundled) {
        int added = 0;
        for (String key : bundled.getKeys(true)) {
            if (target.contains(key, true) || parentIsValue(target, key)) continue;
            if (bundled.isConfigurationSection(key)) {
                if (isEmptySection(bundled, key)) {        // e.g. "nether: {}"
                    target.createSection(key);
                    copyComments(bundled, target, key);
                    added++;
                }
                continue;                                   // non-empty sections come with their keys
            }
            target.set(key, bundled.get(key));
            copyComments(bundled, target, key);
            added++;
        }
        return added;
    }

    /**
     * Writes a resource from the jar to {@code target} if the file is missing or its content differs
     * (generated reference files that are not meant to be edited).
     */
    public void writeIfChanged(String resource, File target) {
        try (InputStream in = plugin.getResource(resource)) {
            if (in == null) return;
            byte[] bytes = in.readAllBytes();
            if (target.isFile() && Arrays.equals(bytes, Files.readAllBytes(target.toPath()))) return;
            Files.createDirectories(target.getParentFile().toPath());
            Files.write(target.toPath(), bytes);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not write " + target, e);
        }
    }

    private static boolean isEmptySection(YamlConfiguration cfg, String key) {
        ConfigurationSection s = cfg.getConfigurationSection(key);
        return s != null && s.getKeys(false).isEmpty();
    }

    /** True if an ancestor of key is a plain value in target (then the key can't be added). */
    private static boolean parentIsValue(FileConfiguration target, String key) {
        int i = key.lastIndexOf('.');
        while (i > 0) {
            String parent = key.substring(0, i);
            if (target.contains(parent, true) && !target.isConfigurationSection(parent)) return true;
            i = parent.lastIndexOf('.');
        }
        return false;
    }

    private static void copyComments(YamlConfiguration from, FileConfiguration to, String key) {
        try {
            List<String> c = from.getComments(key);
            if (!c.isEmpty()) to.setComments(key, c);
            List<String> inline = from.getInlineComments(key);
            if (!inline.isEmpty()) to.setInlineComments(key, inline);
        } catch (Throwable ignored) {
            // comment API not available - the values are what matters
        }
    }
}
