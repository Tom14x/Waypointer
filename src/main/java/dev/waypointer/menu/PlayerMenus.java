package dev.waypointer.menu;

import dev.waypointer.Settings;
import dev.waypointer.WaypointerPlugin;
import dev.waypointer.data.DeathPoint;
import dev.waypointer.data.PlayerData;
import dev.waypointer.data.Waypoint;
import dev.waypointer.form.CustomForm;
import dev.waypointer.form.ModalForm;
import dev.waypointer.form.SimpleForm;
import dev.waypointer.teleport.Countdowns;
import dev.waypointer.util.Text;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Waypoints Menu, Create, Teleport, Manage, My preferences. */
public final class PlayerMenus {

    private final WaypointerPlugin plugin;
    private final Ui ui;

    public PlayerMenus(WaypointerPlugin plugin, Ui ui) {
        this.plugin = plugin;
        this.ui = ui;
    }

    private Settings cfg() { return plugin.settings(); }

    private boolean bypassLimit(Player p) { return p.hasPermission("waypointer.bypass.limit"); }

    // ================================================================== main
    public void main(Player p) {
        if (!p.hasPermission("waypointer.use")) {
            ui.send(p, "common.no-permission");
            return;
        }
        World w = p.getWorld();
        List<Waypoint> own = plugin.store().owned(p.getUniqueId(), w);
        int limit = cfg().waypointLimit(w);
        String dim = ui.dimensionName(p, w);

        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "main.title"));
        if (limit <= 0 && own.isEmpty()) {
            f.content(ui.t(p, "main.disabled-here", "dimension", dim));
        } else if (own.isEmpty()) {
            f.content(plugin.store().allDimensions() ? ui.t(p, "main.no-waypoints-any")
                    : ui.t(p, "main.no-waypoints", "dimension", dim));
        }
        boolean death = plugin.deathPoints().active(p) != null;
        if ((!own.isEmpty() || death) && cfg().buttonEnabled(w, "teleport")) {
            f.button(ui.btn(p, ui.t(p, "main.teleport")), ui.icon(p, "teleport"), () -> teleportList(p));
        }
        if (limit > 0 && cfg().buttonEnabled(w, "create")) {
            f.button(ui.btn(p, ui.t(p, "main.create") + ui.t(p, "common.count-suffix", "count", own.size(), "limit", limit)),
                    ui.icon(p, "create"), () -> create(p));
        }
        if (cfg().publishingEnabled(w) && cfg().buttonEnabled(w, "explore")) {
            f.button(ui.btn(p, ui.t(p, "main.explore")), ui.icon(p, "explore"), () -> plugin.menus().publicMenus().explore(p));
        }
        if (!own.isEmpty() && cfg().buttonEnabled(w, "manage")) {
            f.button(ui.btn(p, ui.t(p, "main.manage")), ui.icon(p, "manage"), () -> manageList(p));
        }
        if (cfg().buttonEnabled(w, "preferences")) {
            f.button(ui.btn(p, ui.t(p, "main.preferences")), ui.icon(p, "preferences"), () -> preferences(p));
        }
        plugin.forms().open(p, f.build());
    }

    // ================================================================== teleport
    public void teleportList(Player p) {
        List<Waypoint> own = plugin.store().owned(p.getUniqueId(), p.getWorld());
        if (own.isEmpty() && plugin.deathPoints().active(p) == null) { main(p); return; }
        plugin.forms().open(p, buildTeleportList(p));
    }

    /**
     * Death point (if any) first, then the own waypoints. The remaining time of the death point is
     * shown above the hotbar (DeathPoints), not in the menu - Bedrock forms can't update while open.
     */
    private SimpleForm buildTeleportList(Player p) {
        List<Waypoint> own = plugin.store().owned(p.getUniqueId(), p.getWorld());
        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "teleport.title"));
        DeathPoint dp = plugin.deathPoints().active(p);
        if (dp != null) {
            String where = ui.distance(p, dp.location());
            f.button(ui.btn(p, ui.t(p, "death.button") + "   " + where),
                    ui.icon(p, "death-point"), () -> teleportToDeathPoint(p));
        }
        for (Waypoint w : own) {
            f.button(ui.btn(p, ui.wpName(w) + "   " + ui.distance(p, w)), ui.wpIcon(p, w), () -> teleport(p, w, false));
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> main(p));
        return f.build();
    }

    /** Teleport to the temporary death point (same countdown and cooldown as a normal teleport). */
    public void teleportToDeathPoint(Player p) {
        DeathPoint dp = plugin.deathPoints().active(p);
        if (dp == null) {
            ui.send(p, "death.expired");
            teleportList(p);
            return;
        }
        Location dest = dp.location();
        if (dest == null) { ui.send(p, "teleport.world-missing"); return; }
        startTeleport(p, ui.t(p, "death.name"), dest, pl -> {});
    }

    /**
     * Teleport with countdown and cooldown. {@code visit} = public waypoint of another player
     * (counts the visit and checks the blacklist).
     */
    public void teleport(Player p, Waypoint w, boolean visit) {
        // forms can stay open for a long time: re-check that the waypoint still exists / is public
        if (plugin.store().waypoint(w.id()) == null || (visit && !visitable(p, w))) {
            ui.send(p, "info.gone");
            return;
        }
        Location dest = w.location();
        if (dest == null) { ui.send(p, "teleport.world-missing"); return; }
        if (!plugin.store().inScope(w, p.getWorld())) {
            ui.send(p, "teleport.wrong-dimension", "dimension", ui.dimensionName(p, w.dimension()));
            return;
        }
        if (visit && blacklisted(p, w)) return;
        startTeleport(p, ui.wpName(w), dest, pl -> {
            if (plugin.store().waypoint(w.id()) == null || (visit && !visitable(pl, w))) {
                ui.send(pl, "info.gone");
                return false;
            }
            return !(visit && blacklisted(pl, w));
        }, pl -> {
            if (visit && (w.owner() == null || !w.owner().equals(pl.getUniqueId()))) {
                w.recordVisit(pl.getUniqueId(), pl.getName());
            }
        });
    }

    /** Own waypoint, featured, or currently published. */
    private static boolean visitable(Player p, Waypoint w) {
        return p.getUniqueId().equals(w.owner()) || w.isFeatured() || w.isPublished();
    }

    /** Sends the message and records the blocked visit if the owner blacklisted the player. */
    private boolean blacklisted(Player p, Waypoint w) {
        if (w.owner() == null || w.owner().equals(p.getUniqueId())) return false;
        Waypoint.BlacklistEntry bl = w.blacklist().get(p.getUniqueId());
        if (bl == null) return false;
        w.recordBlockedVisit(p.getUniqueId(), p.getName());
        plugin.store().markDirty();
        ui.send(p, "info.blacklisted", "reason", bl.reason().isEmpty() ? "-" : bl.reason());
        return true;
    }

    /** Cooldown, countdown, teleport. */
    private void startTeleport(Player p, String name, Location dest, java.util.function.Consumer<Player> afterTeleport) {
        startTeleport(p, name, dest, pl -> true, afterTeleport);
    }

    /** @param stillAllowed checked again right before the teleport (the countdown takes a while) */
    private void startTeleport(Player p, String name, Location dest, java.util.function.Predicate<Player> stillAllowed,
                               java.util.function.Consumer<Player> afterTeleport) {
        PlayerData data = ui.data(p);
        int cooldown = cfg().teleportCooldown(p.getWorld());
        if (cooldown > 0 && !p.hasPermission("waypointer.bypass.cooldown")) {
            long left = data.lastTeleport() + cooldown * 1000L - System.currentTimeMillis();
            if (left > 0) {
                ui.send(p, "teleport.cooldown", "seconds", (left + 999) / 1000);
                return;
            }
        }
        plugin.countdowns().start(p, Countdowns.Kind.TELEPORT, name, cfg().teleportCountdown(p.getWorld()), dest,
                stillAllowed,
                pl -> {
                    ui.data(pl).lastTeleport(System.currentTimeMillis());
                    afterTeleport.accept(pl);
                    plugin.store().markDirty();
                });
    }

    // ================================================================== create
    private String defaultName(Player p, List<Waypoint> own) {
        for (int n = own.size() + 1; ; n++) {
            String candidate = ui.t(p, "create.name-default", "number", n);
            boolean taken = false;
            for (Waypoint w : own) if (Text.strip(w.name()).equalsIgnoreCase(Text.strip(candidate))) { taken = true; break; }
            if (!taken) return candidate;
        }
    }

    private boolean limitReached(Player p) {
        World world = p.getWorld();
        int limit = cfg().waypointLimit(world);
        int count = plugin.store().owned(p.getUniqueId(), world).size();
        if (limit <= 0 || (count >= limit && !bypassLimit(p))) {
            if (limit > 0 && plugin.store().allDimensions()) ui.send(p, "create.limit-reached-any", "limit", limit);
            else ui.send(p, "create.limit-reached", "limit", limit, "dimension", ui.dimensionName(p, world));
            return true;
        }
        return false;
    }

    public void create(Player p) {
        if (limitReached(p)) return;
        List<Waypoint> own = plugin.store().owned(p.getUniqueId(), p.getWorld());
        String def = defaultName(p, own);
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "create.title"))
                .input(ui.t(p, "create.name-label"), def, def)
                .dropdown(ui.t(p, "create.icon-label"), ui.iconNames(), 0, ui.iconList())
                .handler(r -> {
                    String name = validName(p, r.input(0), def);
                    if (name == null) return;
                    String icon = ui.iconId(r.dropdown(1));
                    startCreate(p, name, icon);
                })
                .build();
        plugin.forms().open(p, form);
    }

    /** null (and a message) if invalid. Empty = keep default. */
    String validName(Player p, String input, String def) {
        String name = input == null ? "" : Text.color(input.trim());
        if (Text.strip(name).isBlank()) name = def;
        if (name == null || Text.strip(name).isBlank()) {
            ui.send(p, "create.name-empty");
            return null;
        }
        if (Text.strip(name).length() > cfg().maxNameLength()) {
            ui.send(p, "create.name-too-long", "max", cfg().maxNameLength());
            return null;
        }
        return name;
    }

    private void startCreate(Player p, String name, String icon) {
        if (limitReached(p)) return;
        String shown = (name.startsWith("§") ? "" : "§5") + name;
        plugin.countdowns().start(p, Countdowns.Kind.CREATE, shown, cfg().createCountdown(p.getWorld()), null,
                pl -> !limitReached(pl),
                pl -> {
                    Waypoint w = Waypoint.create(pl.getUniqueId(), pl.getName(), name, icon, pl.getLocation(),
                            Settings.dimensionKey(pl.getWorld()));
                    plugin.store().add(w);
                });
    }

    // ================================================================== manage
    public void manageList(Player p) {
        List<Waypoint> own = plugin.store().owned(p.getUniqueId(), p.getWorld());
        if (own.isEmpty()) { main(p); return; }
        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "manage.title"));
        for (Waypoint w : own) {
            f.button(ui.btn(p, ui.wpName(w) + "   " + ui.distance(p, w)), ui.wpIcon(p, w), () -> manage(p, w));
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> main(p));
        plugin.forms().open(p, f.build());
    }

    public void manage(Player p, Waypoint w) {
        if (plugin.store().waypoint(w.id()) == null) { manageList(p); return; }
        SimpleForm form = SimpleForm.builder()
                .title(Text.strip(w.name()))
                .content(ui.wpName(w) + "\n" + ui.t(p, "manage.coords", "coords", w.coordsText()))
                .button(ui.btn(p, ui.t(p, "manage.rename")), ui.icon(p, "rename"), () -> renameForm(p, w, () -> manage(p, w)))
                .button(ui.btn(p, ui.t(p, "manage.update")), ui.icon(p, "update-coords"), () -> startUpdate(p, w))
                .button(ui.btn(p, ui.t(p, "manage.delete")), ui.icon(p, "delete"), () -> confirmDelete(p, w, () -> manageList(p), () -> manage(p, w)))
                .button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> manageList(p))
                .build();
        plugin.forms().open(p, form);
    }

    /** "Rename & change icon" - shared by players and admins. */
    public void renameForm(Player p, Waypoint w, Runnable after) {
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "manage.rename-title"))
                .input(ui.t(p, "create.name-label"), Text.strip(w.name()), w.name().replace('§', '&'))
                .dropdown(ui.t(p, "create.icon-label"), ui.iconNames(), ui.iconIndex(w.icon()), ui.iconList())
                .handler(r -> {
                    String name = validName(p, r.input(0), w.name());
                    if (name == null) return;
                    w.name(name);
                    w.icon(ui.iconId(r.dropdown(1)));
                    plugin.store().markDirty();
                    ui.send(p, "manage.renamed", "name", ui.wpName(w));
                    after.run();
                })
                .build();
        plugin.forms().open(p, form);
    }

    private void startUpdate(Player p, Waypoint w) {
        if (!plugin.store().inScope(w, p.getWorld())) {
            ui.send(p, "teleport.wrong-dimension", "dimension", ui.dimensionName(p, w.dimension()));
            return;
        }
        plugin.countdowns().start(p, Countdowns.Kind.UPDATE, ui.wpName(w), cfg().createCountdown(p.getWorld()), null,
                pl -> plugin.store().waypoint(w.id()) != null,
                pl -> {
                    w.setLocation(pl.getLocation(), Settings.dimensionKey(pl.getWorld()));
                    plugin.store().markDirty();
                });
    }

    public void confirmDelete(Player p, Waypoint w, Runnable afterDelete, Runnable cancel) {
        plugin.forms().open(p, new ModalForm(
                ui.t(p, "delete.title"),
                ui.t(p, "delete.content", "name", ui.wpName(w)),
                ui.t(p, "delete.confirm"),
                ui.t(p, "delete.cancel"),
                yes -> {
                    if (yes) {
                        plugin.store().remove(w);
                        ui.send(p, "delete.done", "name", ui.wpName(w));
                        afterDelete.run();
                    } else {
                        cancel.run();
                    }
                }, cancel));
    }

    // ================================================================== preferences
    public void preferences(Player p) {
        PlayerData d = ui.data(p);
        CustomForm.Builder f = CustomForm.builder().title(ui.t(p, "prefs.title"));
        List<String> langCodes = new ArrayList<>();
        int idx = 0, langIdx = -1;
        if (cfg().allowLanguageChange()) {
            Map<String, String> langs = plugin.messages().languages();
            List<String> names = new ArrayList<>();
            String current = plugin.messages().lang(p);
            int sel = 0;
            for (Map.Entry<String, String> e : langs.entrySet()) {
                if (e.getKey().equals(current)) sel = names.size();
                langCodes.add(e.getKey());
                names.add(e.getValue());
            }
            f.dropdown(ui.t(p, "prefs.language"), names, sel);
            langIdx = idx++;
        }
        f.toggle(ui.t(p, "prefs.sounds"), d.sounds());
        int soundsIdx = idx++;
        f.toggle(ui.t(p, "prefs.bold"), d.boldButtons());
        int boldIdx = idx++;
        f.toggle(ui.t(p, "prefs.slim"), d.slimButtons());
        int slimIdx = idx++;
        final int li = langIdx;
        f.handler(r -> {
            if (li >= 0 && !langCodes.isEmpty()) d.language(langCodes.get(Math.max(0, Math.min(r.dropdown(li), langCodes.size() - 1))));
            d.sounds(r.toggle(soundsIdx));
            d.boldButtons(r.toggle(boldIdx));
            d.slimButtons(r.toggle(slimIdx));
            plugin.store().markDirty();
            plugin.items().ensure(p, false); // language may have changed
            ui.send(p, "prefs.saved");
            main(p);
        });
        plugin.forms().open(p, f.build());
    }
}
