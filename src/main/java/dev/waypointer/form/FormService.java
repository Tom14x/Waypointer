package dev.waypointer.form;

import dev.waypointer.WaypointerPlugin;
import dev.waypointer.form.bedrock.FloodgateForms;
import dev.waypointer.form.java.JavaForms;
import org.bukkit.entity.Player;

import java.util.logging.Level;

/** Opens a {@link Form} natively on Bedrock (Floodgate) or as chest GUI on Java. */
public final class FormService {

    private final WaypointerPlugin plugin;
    private final JavaForms javaForms;
    private FloodgateForms bedrock; // null = Floodgate not installed

    public FormService(WaypointerPlugin plugin) {
        this.plugin = plugin;
        this.javaForms = new JavaForms(plugin);
    }

    public void init() {
        javaForms.register();
        var fg = plugin.getServer().getPluginManager().getPlugin("floodgate");
        if (fg == null || !fg.isEnabled()) {
            plugin.getLogger().info("Floodgate not found - all players get the Java chest GUI.");
            return;
        }
        try {
            bedrock = new FloodgateForms(plugin);
            plugin.getLogger().info("Floodgate found - Bedrock players get native forms.");
        } catch (Throwable t) {
            bedrock = null;
            plugin.getLogger().log(Level.WARNING, "Floodgate API could not be used - falling back to chest GUI for everyone.", t);
        }
    }

    public boolean isBedrock(Player p) {
        if (bedrock == null) return false;
        try {
            return bedrock.isBedrock(p.getUniqueId());
        } catch (Throwable t) {
            return false;
        }
    }

    /** Closes all open chest GUIs (plugin disable). */
    public void closeAll() {
        javaForms.closeAll();
    }

    /** Must be called on the main thread. */
    public void open(Player p, Form form) {
        if (!p.isOnline()) return;
        if (isBedrock(p)) {
            try {
                // Bedrock players can't see a form while an inventory is open.
                javaForms.closeQuietly(p);
                if (bedrock.send(p, form)) return;
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Sending Bedrock form failed - using chest GUI.", t);
            }
        }
        javaForms.open(p, form);
    }
}
