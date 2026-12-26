package dev.waypointer.data;

import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Per-player state: preferences, admin flag, favourites, item bookkeeping. */
public final class PlayerData {

    private final UUID uuid;
    private String name = "";
    private String language = "";      // "" = server default
    private boolean sounds = true;
    private boolean boldButtons = false;
    private boolean slimButtons = false;
    private boolean admin = false;
    private boolean receivedItem = false;
    private int menuItemSlot = -1;     // last known slot, restored after death
    private int panelItemSlot = -1;    // same for the admin Control Panel item
    private long lastTeleport = 0;
    private final Set<UUID> favorites = new LinkedHashSet<>();
    private DeathPoint deathPoint;     // null = none

    public PlayerData(UUID uuid) {
        this.uuid = uuid;
    }

    public UUID uuid() { return uuid; }
    public String name() { return name; }
    public void name(String n) { this.name = n; }
    public String language() { return language; }
    public void language(String l) { this.language = l; }
    public boolean sounds() { return sounds; }
    public void sounds(boolean b) { this.sounds = b; }
    public boolean boldButtons() { return boldButtons; }
    public void boldButtons(boolean b) { this.boldButtons = b; }
    public boolean slimButtons() { return slimButtons; }
    public void slimButtons(boolean b) { this.slimButtons = b; }
    public boolean admin() { return admin; }
    public void admin(boolean b) { this.admin = b; }
    public boolean receivedItem() { return receivedItem; }
    public void receivedItem(boolean b) { this.receivedItem = b; }
    public int menuItemSlot() { return menuItemSlot; }
    public void menuItemSlot(int s) { this.menuItemSlot = s; }
    public int panelItemSlot() { return panelItemSlot; }
    public void panelItemSlot(int s) { this.panelItemSlot = s; }
    public long lastTeleport() { return lastTeleport; }
    public void lastTeleport(long t) { this.lastTeleport = t; }
    public Set<UUID> favorites() { return favorites; }
    /** Raw value, may already be expired - use DeathPoints#active. */
    public DeathPoint deathPoint() { return deathPoint; }
    public void deathPoint(DeathPoint d) { this.deathPoint = d; }

    void save(ConfigurationSection s) {
        s.set("name", name);
        s.set("language", language);
        s.set("sounds", sounds);
        s.set("bold-buttons", boldButtons);
        s.set("slim-buttons", slimButtons);
        s.set("admin", admin);
        s.set("received-item", receivedItem);
        s.set("menu-item-slot", menuItemSlot);
        s.set("panel-item-slot", panelItemSlot);
        s.set("last-teleport", lastTeleport);
        s.set("favorites", favorites.stream().map(UUID::toString).toList());
        if (deathPoint != null) deathPoint.save(s.createSection("death-point"));
    }

    static PlayerData load(UUID uuid, ConfigurationSection s) {
        PlayerData d = new PlayerData(uuid);
        d.name = s.getString("name", "");
        d.language = s.getString("language", "");
        d.sounds = s.getBoolean("sounds", true);
        d.boldButtons = s.getBoolean("bold-buttons", false);
        d.slimButtons = s.getBoolean("slim-buttons", false);
        d.admin = s.getBoolean("admin", false);
        d.receivedItem = s.getBoolean("received-item", false);
        d.menuItemSlot = s.getInt("menu-item-slot", -1);
        d.panelItemSlot = s.getInt("panel-item-slot", -1);
        d.lastTeleport = s.getLong("last-teleport", 0);
        for (String f : s.getStringList("favorites")) {
            try { d.favorites.add(UUID.fromString(f)); } catch (IllegalArgumentException ignored) {}
        }
        DeathPoint dp = DeathPoint.load(s.getConfigurationSection("death-point"));
        d.deathPoint = dp;
        return d;
    }
}
