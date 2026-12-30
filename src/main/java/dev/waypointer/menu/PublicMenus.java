package dev.waypointer.menu;

import dev.waypointer.Settings;
import dev.waypointer.WaypointerPlugin;
import dev.waypointer.data.PlayerData;
import dev.waypointer.data.Waypoint;
import dev.waypointer.form.SimpleForm;
import dev.waypointer.util.Text;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Public waypoints ("Teleport to waypoint" -> public), My favorites, Waypoint info. */
public final class PublicMenus {

    private final WaypointerPlugin plugin;
    private final Ui ui;

    public PublicMenus(WaypointerPlugin plugin, Ui ui) {
        this.plugin = plugin;
        this.ui = ui;
    }

    private Settings cfg() { return plugin.settings(); }
    private PlayerMenus player() { return plugin.menus().playerMenus(); }

    /** "Teleports: 3 · Favorites: 1 · Public for: 6d 23h" (featured waypoints don't expire). */
    String stats(Player p, Waypoint w) {
        if (w.isFeatured()) return ui.t(p, "info.stats-featured", "visits", w.visits(), "favorites", w.favoritedBy().size());
        return ui.t(p, "info.stats", "visits", w.visits(), "favorites", w.favoritedBy().size(), "time", ui.remaining(p, w));
    }

    // ================================================================== public list
    public void explore(Player p) {
        World world = p.getWorld();
        if (!cfg().publishingEnabled(world)) { player().teleportBack(p); return; }
        List<Waypoint> featured = plugin.store().featured(world);
        List<Waypoint> published = plugin.store().published(world);
        List<Waypoint> favorites = favorites(p);

        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "explore.title"));
        if (featured.isEmpty() && published.isEmpty()) {
            f.content(plugin.store().allDimensions() ? ui.t(p, "explore.empty-any")
                    : ui.t(p, "explore.empty", "dimension", ui.dimensionName(p, world)));
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> player().teleportBack(p));
        if (!favorites.isEmpty()) {
            f.button(ui.btn(p, ui.t(p, "explore.favorites", "count", favorites.size())), ui.icon(p, "favorites"), () -> favoritesMenu(p));
        }
        for (Waypoint w : featured) {
            f.button(ui.btn(p, ui.t(p, "explore.featured-prefix") + ui.wpName(w) + ui.otherDimension(p, w)), ui.wpIcon(p, w), () -> info(p, w, () -> explore(p)));
        }
        for (Waypoint w : published) {
            f.button(ui.btn(p, ui.wpName(w) + ui.otherDimension(p, w)), ui.wpIcon(p, w), () -> info(p, w, () -> explore(p)));
        }
        plugin.forms().open(p, f.build());
    }

    /** Favourites that are currently visitable in this world/dimension. */
    private List<Waypoint> favorites(Player p) {
        List<Waypoint> out = new ArrayList<>();
        for (UUID id : ui.data(p).favorites()) {
            Waypoint w = plugin.store().waypoint(id);
            if (w != null && w.isListed() && plugin.store().inScope(w, p.getWorld())) out.add(w);
        }
        return out;
    }

    public void favoritesMenu(Player p) {
        List<Waypoint> favs = favorites(p);
        if (favs.isEmpty()) { explore(p); return; }
        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "favorites.title"));
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> explore(p));
        for (Waypoint w : favs) {
            f.button(ui.btn(p, ui.wpName(w) + ui.otherDimension(p, w)), ui.wpIcon(p, w), () -> info(p, w, () -> favoritesMenu(p)));
        }
        plugin.forms().open(p, f.build());
    }

    // ================================================================== info
    /** Name, creator, teleports - "Visit waypoint", "Add to / Remove from favorites", back. */
    public void info(Player p, Waypoint w, Runnable back) {
        if (plugin.store().waypoint(w.id()) == null || !w.isListed()) {
            ui.send(p, "info.gone");
            back.run();
            return;
        }
        PlayerData d = ui.data(p);
        String content = ui.wpName(w) + '\n'
                + (w.isFeatured() ? ui.t(p, "info.featured") : ui.t(p, "info.owner", "owner", w.ownerName())) + '\n'
                + stats(p, w);

        SimpleForm.Builder f = SimpleForm.builder().title(Text.strip(w.name())).content(content);
        f.button(ui.btn(p, ui.t(p, "info.visit")), ui.icon(p, "visit"), () -> player().teleport(p, w, true));
        if (d.favorites().contains(w.id())) {
            f.button(ui.btn(p, ui.t(p, "info.remove-favorite")), ui.icon(p, "remove-favorite"), () -> {
                d.favorites().remove(w.id()); // also allowed if the waypoint is gone
                w.favoritedBy().remove(p.getUniqueId());
                plugin.store().markDirty();
                info(p, w, back);
            });
        } else {
            f.button(ui.btn(p, ui.t(p, "info.add-favorite")), ui.icon(p, "add-favorite"), () -> {
                if (plugin.store().waypoint(w.id()) == null || !w.isListed()) { info(p, w, back); return; } // form was open too long
                d.favorites().add(w.id());
                w.favoritedBy().add(p.getUniqueId());
                plugin.store().markDirty();
                info(p, w, back);
            });
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), back);
        plugin.forms().open(p, f.build());
    }
}
