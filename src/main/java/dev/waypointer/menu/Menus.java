package dev.waypointer.menu;

import dev.waypointer.WaypointerPlugin;
import org.bukkit.entity.Player;

/** Entry point of all menus. */
public final class Menus {

    private final PlayerMenus playerMenus;
    private final PublicMenus publicMenus;
    private final AdminMenus adminMenus;

    public Menus(WaypointerPlugin plugin) {
        Ui ui = new Ui(plugin);
        this.playerMenus = new PlayerMenus(plugin, ui);
        this.publicMenus = new PublicMenus(plugin, ui);
        this.adminMenus = new AdminMenus(plugin, ui);
    }

    public void openMain(Player p) { playerMenus.main(p); }
    public void openControlPanel(Player p) { adminMenus.panel(p); }

    public PlayerMenus playerMenus() { return playerMenus; }
    public PublicMenus publicMenus() { return publicMenus; }
}
