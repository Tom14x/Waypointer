package dev.waypointer.menu;

import dev.waypointer.Settings;
import dev.waypointer.WaypointerPlugin;
import dev.waypointer.data.PlayerData;
import dev.waypointer.data.Waypoint;
import dev.waypointer.form.CustomForm;
import dev.waypointer.form.ModalForm;
import dev.waypointer.form.SimpleForm;
import dev.waypointer.util.Text;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Explore public waypoints, Waypoint info, My favorites, My published waypoints, Publish, Visitors, Report. */
public final class PublicMenus {

    private final WaypointerPlugin plugin;
    private final Ui ui;

    public PublicMenus(WaypointerPlugin plugin, Ui ui) {
        this.plugin = plugin;
        this.ui = ui;
    }

    private Settings cfg() { return plugin.settings(); }
    private PlayerMenus player() { return plugin.menus().playerMenus(); }

    private String stats(Player p, Waypoint w) {
        return w.isFeatured()
                ? ui.t(p, "info.stats-featured", "visits", w.visits(), "favorites", w.favoritedBy().size())
                : ui.t(p, "info.stats", "visits", w.visits(), "favorites", w.favoritedBy().size(), "time", Ui.duration(w.remainingMillis()));
    }

    // ================================================================== explore
    public void explore(Player p) {
        World world = p.getWorld();
        if (!cfg().publishingEnabled(world)) { player().main(p); return; }
        List<Waypoint> featured = plugin.store().featured(world);
        List<Waypoint> published = plugin.store().published(world);
        List<Waypoint> favorites = favorites(p);
        int mine = plugin.store().publishedBy(p.getUniqueId(), world).size();

        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "explore.title"));
        if (featured.isEmpty() && published.isEmpty()) {
            f.content(plugin.store().allDimensions() ? ui.t(p, "explore.empty-any")
                    : ui.t(p, "explore.empty", "dimension", ui.dimensionName(p, world)));
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> player().main(p));
        if (!favorites.isEmpty()) {
            f.button(ui.btn(p, ui.t(p, "explore.favorites", "count", favorites.size())), ui.icon(p, "favorites"), () -> favoritesMenu(p));
        }
        f.button(ui.btn(p, ui.t(p, "explore.my-published") + ui.t(p, "common.count-suffix", "count", mine, "limit", cfg().maxPublished(world))),
                ui.icon(p, "my-published"), () -> myPublished(p));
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
            if (w != null && (w.isFeatured() || w.isPublished()) && plugin.store().inScope(w, p.getWorld())) out.add(w);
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
    public void info(Player p, Waypoint w, Runnable back) {
        if (plugin.store().waypoint(w.id()) == null || (!w.isFeatured() && !w.isPublished())) {
            ui.send(p, "info.gone");
            back.run();
            return;
        }
        PlayerData d = ui.data(p);
        boolean own = p.getUniqueId().equals(w.owner());
        StringBuilder content = new StringBuilder();
        content.append(ui.wpName(w)).append('\n');
        content.append(w.isFeatured() ? ui.t(p, "info.featured") : ui.t(p, "info.owner", "owner", w.ownerName())).append('\n');
        content.append(stats(p, w));
        if (w.isReported()) content.append("\n\n").append(ui.t(p, "info.reported-warning", "count", w.reports().size()));

        SimpleForm.Builder f = SimpleForm.builder().title(Text.strip(w.name())).content(content.toString());
        f.button(ui.btn(p, ui.t(p, "info.visit")), ui.icon(p, "visit"), () -> player().teleport(p, w, true));
        if (d.favorites().contains(w.id())) {
            f.button(ui.btn(p, ui.t(p, "info.remove-favorite")), ui.icon(p, "remove-favorite"), () -> {
                d.favorites().remove(w.id());
                w.favoritedBy().remove(p.getUniqueId());
                plugin.store().markDirty();
                info(p, w, back);
            });
        } else {
            f.button(ui.btn(p, ui.t(p, "info.add-favorite")), ui.icon(p, "add-favorite"), () -> {
                d.favorites().add(w.id());
                w.favoritedBy().add(p.getUniqueId());
                plugin.store().markDirty();
                info(p, w, back);
            });
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), back);
        boolean alreadyReported = w.reports().stream().anyMatch(r -> r.reporter().equals(p.getUniqueId()));
        if (!own && !w.isFeatured() && !alreadyReported) {
            f.button(ui.btn(p, ui.t(p, "info.report")), ui.icon(p, "report"), () -> report(p, w, () -> info(p, w, back)));
        }
        plugin.forms().open(p, f.build());
    }

    public void report(Player p, Waypoint w, Runnable after) {
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "report.title"))
                .label(ui.wpName(w) + "\n" + ui.t(p, "report.label"))
                .input(ui.t(p, "report.reason"), ui.t(p, "report.placeholder"), "")
                .handler(r -> {
                    String reason = Text.strip(r.input(1)).trim();
                    if (reason.isEmpty()) {
                        ui.send(p, "report.empty");
                        report(p, w, after);
                        return;
                    }
                    if (reason.length() > 200) reason = reason.substring(0, 200);
                    w.reports().add(new Waypoint.Report(p.getUniqueId(), p.getName(), reason, System.currentTimeMillis()));
                    plugin.store().markDirty();
                    ui.send(p, "report.sent");
                    for (Player admin : plugin.getServer().getOnlinePlayers()) {
                        if (plugin.isAdmin(admin)) ui.send(admin, "report.admin-notify", "name", ui.wpName(w), "player", p.getName());
                    }
                    after.run();
                })
                .build();
        plugin.forms().open(p, form);
    }

    // ================================================================== my published
    public void myPublished(Player p) {
        World world = p.getWorld();
        List<Waypoint> mine = plugin.store().publishedBy(p.getUniqueId(), world);
        int limit = cfg().maxPublished(world);
        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "published.title"));
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> explore(p));
        f.button(ui.btn(p, ui.t(p, "published.publish-new") + ui.t(p, "common.count-suffix", "count", mine.size(), "limit", limit)),
                ui.icon(p, "publish-new"), () -> publishNew(p));
        for (Waypoint w : mine) {
            f.button(ui.btn(p, ui.wpName(w) + "\n" + stats(p, w)), ui.wpIcon(p, w), () -> published(p, w));
        }
        plugin.forms().open(p, f.build());
    }

    public void published(Player p, Waypoint w) {
        if (plugin.store().waypoint(w.id()) == null || !w.isPublished()) { myPublished(p); return; }
        StringBuilder content = new StringBuilder(ui.wpName(w)).append('\n').append(stats(p, w));
        if (w.isReported()) content.append("\n\n").append(ui.t(p, "info.reported-warning", "count", w.reports().size()));
        SimpleForm form = SimpleForm.builder()
                .title(Text.strip(w.name()))
                .content(content.toString())
                .button(ui.btn(p, ui.t(p, "published.republish")), ui.icon(p, "republish"), () -> publishForm(p, w, true))
                .button(ui.btn(p, ui.t(p, "published.visitors", "count", w.visitors().size())), ui.icon(p, "visitors"), () -> visitors(p, w))
                .button(ui.btn(p, ui.t(p, "published.unpublish")), ui.icon(p, "unpublish"), () -> confirmUnpublish(p, w))
                .button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> myPublished(p))
                .build();
        plugin.forms().open(p, form);
    }

    private void confirmUnpublish(Player p, Waypoint w) {
        plugin.forms().open(p, new ModalForm(
                ui.t(p, "unpublish.title"),
                ui.t(p, "unpublish.content", "name", ui.wpName(w)),
                ui.t(p, "unpublish.confirm"),
                ui.t(p, "delete.cancel"),
                yes -> {
                    if (yes) {
                        w.unpublish();
                        plugin.store().markDirty();
                        ui.send(p, "unpublish.done", "name", ui.wpName(w));
                        myPublished(p);
                    } else {
                        published(p, w);
                    }
                }, null));
    }

    private boolean publishLimitReached(Player p) {
        World world = p.getWorld();
        int limit = cfg().maxPublished(world);
        int count = plugin.store().publishedBy(p.getUniqueId(), world).size();
        if (limit <= 0 || (count >= limit && !p.hasPermission("waypointer.bypass.limit"))) {
            if (limit > 0 && plugin.store().allDimensions()) ui.send(p, "publish.limit-reached-any", "limit", limit);
            else ui.send(p, "publish.limit-reached", "limit", limit, "dimension", ui.dimensionName(p, world));
            return true;
        }
        return false;
    }

    public void publishNew(Player p) {
        if (publishLimitReached(p)) return;
        List<Waypoint> candidates = new ArrayList<>();
        for (Waypoint w : plugin.store().owned(p.getUniqueId(), p.getWorld())) if (!w.isPublished()) candidates.add(w);
        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "publish.select-title"));
        if (candidates.isEmpty()) f.content(ui.t(p, "publish.none"));
        for (Waypoint w : candidates) {
            f.button(ui.btn(p, ui.wpName(w)), ui.wpIcon(p, w), () -> publishForm(p, w, false));
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> myPublished(p));
        plugin.forms().open(p, f.build());
    }

    /** "Publish waypoint": how long it stays published (default = dimension maximum). */
    public void publishForm(Player p, Waypoint w, boolean republish) {
        World world = p.getWorld();
        if (republish && !p.hasPermission("waypointer.bypass.cooldown")) {
            long cd = cfg().republishCooldownMinutes(world) * 60_000L;
            long left = w.lastRepublish() + cd - System.currentTimeMillis();
            if (left > 0) {
                ui.send(p, "publish.cooldown", "time", Ui.duration(left + 59_999));
                return;
            }
        }
        long max = cfg().maxPublishMinutes(world);
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "publish.title"))
                .label(ui.wpName(w))
                .label(ui.t(p, "publish.how-long"))
                .input(ui.t(p, "publish.format"), Ui.durationInput(max), Ui.durationInput(max))
                .handler(r -> {
                    long minutes = Ui.parseMinutes(r.input(2));
                    if (minutes <= 0) {
                        ui.send(p, "publish.invalid-duration");
                        publishForm(p, w, republish);
                        return;
                    }
                    if (minutes > max) {
                        minutes = max;
                        ui.send(p, "publish.clamped", "time", Ui.duration(max * 60_000L));
                    }
                    if (!w.isPublished() && publishLimitReached(p)) return;
                    if (plugin.store().waypoint(w.id()) == null) return;
                    w.publish(minutes * 60_000L);
                    plugin.store().markDirty();
                    ui.send(p, republish ? "publish.republished" : "publish.done", "name", ui.wpName(w), "time", Ui.duration(minutes * 60_000L));
                    myPublished(p);
                })
                .build();
        plugin.forms().open(p, form);
    }

    // ================================================================== visitors
    public void visitors(Player p, Waypoint w) {
        List<Map.Entry<UUID, Waypoint.Visitor>> list = new ArrayList<>(w.visitors().entrySet());
        // blacklisted players that never visited also show up
        for (Map.Entry<UUID, Waypoint.BlacklistEntry> b : w.blacklist().entrySet()) {
            if (!w.visitors().containsKey(b.getKey())) {
                list.add(Map.entry(b.getKey(), new Waypoint.Visitor(b.getValue().name(), 0, 0, 0)));
            }
        }
        list.sort(Comparator.comparingLong((Map.Entry<UUID, Waypoint.Visitor> e) -> e.getValue().lastVisit()).reversed());
        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "visitors.title"));
        if (list.isEmpty()) f.content(ui.t(p, "visitors.none"));
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> published(p, w));
        for (Map.Entry<UUID, Waypoint.Visitor> e : list) {
            Waypoint.Visitor v = e.getValue();
            boolean bl = w.blacklist().containsKey(e.getKey());
            String line2 = ui.t(p, "visitors.line", "visits", v.visits(),
                    "ago", v.lastVisit() == 0 ? "-" : Ui.duration(System.currentTimeMillis() - v.lastVisit()));
            String text = (bl ? ui.t(p, "visitors.blacklisted-prefix") : "§f") + v.name() + "\n" + line2;
            f.button(ui.btn(p, text), bl ? ui.icon(p, "blacklist") : ui.icon(p, "visitors"), () -> visitor(p, w, e.getKey()));
        }
        plugin.forms().open(p, f.build());
    }

    public void visitor(Player p, Waypoint w, UUID who) {
        Waypoint.Visitor v = w.visitors().get(who);
        Waypoint.BlacklistEntry bl = w.blacklist().get(who);
        String name = v != null ? v.name() : (bl != null ? bl.name() : "?");
        StringBuilder c = new StringBuilder("§f").append(name).append('\n');
        if (v != null) {
            c.append(ui.t(p, "visitors.detail", "visits", v.visits(),
                    "ago", v.lastVisit() == 0 ? "-" : Ui.duration(System.currentTimeMillis() - v.lastVisit()),
                    "blocked", v.blockedVisits()));
        }
        if (bl != null) c.append("\n\n").append(ui.t(p, "visitors.blacklisted-reason", "reason", bl.reason().isEmpty() ? "-" : bl.reason()));
        SimpleForm.Builder f = SimpleForm.builder().title(Text.strip(name)).content(c.toString());
        if (bl == null) {
            f.button(ui.btn(p, ui.t(p, "visitors.add-blacklist")), ui.icon(p, "blacklist"), () -> blacklistForm(p, w, who, name));
        } else {
            f.button(ui.btn(p, ui.t(p, "visitors.remove-blacklist")), ui.icon(p, "remove-favorite"), () -> {
                w.blacklist().remove(who);
                plugin.store().markDirty();
                ui.send(p, "visitors.removed", "player", name);
                visitor(p, w, who);
            });
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> visitors(p, w));
        plugin.forms().open(p, f.build());
    }

    private void blacklistForm(Player p, Waypoint w, UUID who, String name) {
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "visitors.blacklist-title"))
                .label(ui.t(p, "visitors.blacklist-label", "player", name))
                .input(ui.t(p, "visitors.reason"), ui.t(p, "visitors.reason-placeholder"), "")
                .handler(r -> {
                    String reason = Text.strip(r.input(1)).trim();
                    if (reason.length() > 100) reason = reason.substring(0, 100);
                    w.blacklist().put(who, new Waypoint.BlacklistEntry(name, reason, System.currentTimeMillis()));
                    plugin.store().markDirty();
                    ui.send(p, "visitors.added", "player", name);
                    visitor(p, w, who);
                })
                .build();
        plugin.forms().open(p, form);
    }
}
