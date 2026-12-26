package dev.waypointer;

import dev.waypointer.update.YamlUpdater;
import dev.waypointer.util.Text;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/**
 * Multi-language texts.
 * <ul>
 *   <li>The texts are built into the jar ({@code messages.yml} resource), so a new version brings
 *       its texts along without touching any file.</li>
 *   <li>{@code plugins/Waypointer/messages.yml} only contains the texts the admin changed or added
 *       (own languages). It starts as an empty template with instructions.</li>
 *   <li>{@code messages-reference.yml} is a generated copy of all built-in texts to look keys up.</li>
 * </ul>
 * Lookup per language: own text, then built-in text. Languages: player language, default language, en.
 */
public final class Messages {

    private static final String FILE = "messages.yml";
    private static final String REFERENCE = "messages-reference.yml";
    private static final String TEMPLATE = "messages-template.yml";
    private static final String FORMAT_KEY = "messages-format";

    private final WaypointerPlugin plugin;
    private YamlConfiguration own = new YamlConfiguration();
    private YamlConfiguration bundled = new YamlConfiguration();
    private Map<String, String> languages = Map.of();

    public Messages(WaypointerPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        YamlUpdater up = plugin.updater();
        bundled = up.bundled(FILE);
        File f = new File(plugin.getDataFolder(), FILE);
        if (!f.exists()) up.writeIfChanged(TEMPLATE, f);
        YamlConfiguration read = up.readStrict(f);
        if (read == null) {
            own = new YamlConfiguration();          // syntax error: built-in texts only, file untouched
        } else if (isFullCopy(read)) {
            convertFullCopy(up, f, read);
            own = YamlConfiguration.loadConfiguration(f);
        } else {
            own = read;
        }
        up.writeIfChanged(FILE, new File(plugin.getDataFolder(), REFERENCE));
        warnUnknownKeys();
        languages = collectLanguages();
    }

    /**
     * Versions before the first GitHub release (1.0) copied ALL texts into messages.yml. Recognised by the missing format marker plus
     * (nearly) all built-in English keys - a small hand-written file without marker is not one.
     */
    private boolean isFullCopy(YamlConfiguration y) {
        if (y.contains(FORMAT_KEY)) return false;
        ConfigurationSection en = bundled.getConfigurationSection("en");
        if (en == null) return false;
        int total = 0, present = 0;
        for (String key : en.getKeys(true)) {
            if (en.isConfigurationSection(key)) continue;
            total++;
            if (y.contains("en." + key)) present++;
        }
        return total > 0 && present * 2 > total;
    }

    /**
     * Backs the full copy up and replaces it by the template; own languages (sections the plugin
     * doesn't ship) are carried over. Its built-in texts are outdated and are not kept.
     */
    private void convertFullCopy(YamlUpdater up, File f, YamlConfiguration old) {
        up.backup(f);
        YamlConfiguration fresh = new YamlConfiguration();
        try (InputStream in = plugin.getResource(TEMPLATE);
             Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            fresh.load(r);
        } catch (Exception e) {
            fresh.set(FORMAT_KEY, 2);
        }
        int kept = 0;
        for (String lang : old.getKeys(false)) {
            if (bundled.contains(lang) || !old.isConfigurationSection(lang)) continue;
            ConfigurationSection sec = old.getConfigurationSection(lang);
            for (String key : sec.getKeys(true)) {
                if (!sec.isConfigurationSection(key)) fresh.set(lang + "." + key, sec.get(key));
            }
            kept++;
        }
        try {
            fresh.save(f);
            plugin.getLogger().info("messages.yml: built-in texts are now read from the plugin; the file only holds own texts"
                    + (kept > 0 ? " (" + kept + " own language(s) kept)." : "."));
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not write messages.yml", e);
        }
    }

    /** Own texts for built-in languages whose key doesn't exist (typo or removed in this version). */
    private void warnUnknownKeys() {
        for (String lang : own.getKeys(false)) {
            if (!bundled.isConfigurationSection(lang)) continue;
            ConfigurationSection sec = own.getConfigurationSection(lang);
            if (sec == null) continue;
            for (String key : sec.getKeys(true)) {
                if (!sec.isConfigurationSection(key) && !bundled.contains(lang + "." + key)) {
                    plugin.getLogger().warning("messages.yml: unknown text '" + lang + "." + key + "' is ignored.");
                }
            }
        }
    }

    /** Language codes with display names: built-in languages first, then own ones. */
    public Map<String, String> languages() {
        return languages;
    }

    private Map<String, String> collectLanguages() {
        Map<String, String> out = new LinkedHashMap<>();
        for (YamlConfiguration src : new YamlConfiguration[]{bundled, own}) {
            for (String key : src.getKeys(false)) {
                if (out.containsKey(key) || !src.isConfigurationSection(key)) continue;
                out.put(key, Text.color(raw(key, "language-name", key)));
            }
        }
        return java.util.Collections.unmodifiableMap(out);
    }

    public String lang(Player p) {
        String l = plugin.store().player(p).language();
        return (l == null || l.isEmpty() || !languages.containsKey(l)) ? defaultLang() : l;
    }

    private String defaultLang() {
        return plugin.settings().defaultLanguage();
    }

    public String get(Player p, String key) {
        return get(p == null ? defaultLang() : lang(p), key);
    }

    public String get(String lang, String key) {
        for (String l : new String[]{lang, defaultLang(), "en"}) {
            String v = raw(l, key, null);
            if (v != null) return Text.color(v);
        }
        return key;
    }

    public String get(Player p, String key, Object... kv) {
        return Text.format(get(p, key), toMap(kv));
    }

    public List<String> list(Player p, String key) {
        String lang = p == null ? defaultLang() : lang(p);
        for (String l : new String[]{lang, defaultLang(), "en"}) {
            String path = l + "." + key;
            if (own.isList(path)) return color(own.getStringList(path));
            if (bundled.isList(path)) return color(bundled.getStringList(path));
        }
        return List.of();
    }

    public void send(Player p, String key, Object... kv) {
        String msg = get(p, key, kv);
        if (!msg.isEmpty()) p.sendMessage(Text.comp(msg));
    }

    /** Own text, else built-in text, else def. */
    private String raw(String lang, String key, String def) {
        String path = lang + "." + key;
        String v = own.getString(path);
        if (v == null) v = bundled.getString(path);
        return v != null ? v : def;
    }

    private static List<String> color(List<String> in) {
        List<String> out = new ArrayList<>(in.size());
        for (String s : in) out.add(Text.color(s));
        return out;
    }

    public static Map<String, Object> toMap(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }
}
