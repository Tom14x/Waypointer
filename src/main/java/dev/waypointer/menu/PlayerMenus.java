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
        List<Waypoint> ownPublic = plugin.store().ownedPublic(p.getUniqueId(), w);
        boolean canCreate = cfg().waypointLimit(w) > 0 || publicAllowed(w);
        String dim = ui.dimensionName(p, w);

        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "main.title"));
        if (!canCreate && own.isEmpty() && ownPublic.isEmpty()) {
            f.content(ui.t(p, "main.disabled-here", "dimension", dim));
        } else if (own.isEmpty() && ownPublic.isEmpty()) {
            f.content(plugin.store().allDimensions() ? ui.t(p, "main.no-waypoints-any")
                    : ui.t(p, "main.no-waypoints", "dimension", dim));
        }
        // 1. teleport: own private waypoints (+ death point) or the public waypoints of everybody
        boolean death = plugin.deathPoints().active(p) != null;
        if ((!own.isEmpty() || death || cfg().publishingEnabled(w)) && cfg().buttonEnabled(w, "teleport")) {
            f.button(ui.btn(p, ui.t(p, "main.teleport")), ui.icon(p, "teleport"), () -> teleportChoice(p));
        }
        // 2. create a private or a public waypoint
        if (canCreate && cfg().buttonEnabled(w, "create")) {
            f.button(ui.btn(p, ui.t(p, "main.create")), ui.icon(p, "create"), () -> createChoice(p));
        }
        if ((!own.isEmpty() || !ownPublic.isEmpty()) && cfg().buttonEnabled(w, "manage")) {
            f.button(ui.btn(p, ui.t(p, "main.manage")), ui.icon(p, "manage"), () -> manageChoice(p));
        }
        if (cfg().buttonEnabled(w, "preferences")) {
            f.button(ui.btn(p, ui.t(p, "main.preferences")), ui.icon(p, "preferences"), () -> preferences(p));
        }
        plugin.forms().open(p, f.build());
    }

    // ================================================================== teleport
    /** "Teleport to waypoint": own private waypoints (left) or all public waypoints (right). */
    public void teleportChoice(Player p) {
        World w = p.getWorld();
        if (!cfg().publishingEnabled(w)) { teleportList(p); return; } // no public waypoints here: no choice
        int own = plugin.store().owned(p.getUniqueId(), w).size() + (plugin.deathPoints().active(p) != null ? 1 : 0);
        int pub = plugin.store().featured(w).size() + plugin.store().published(w).size();
        SimpleForm form = SimpleForm.builder()
                .title(ui.t(p, "teleport.choose-title"))
                .button(ui.btn(p, ui.t(p, "teleport.private", "count", own)), ui.icon(p, "private"), () -> teleportList(p))
                .button(ui.btn(p, ui.t(p, "teleport.public", "count", pub)), ui.icon(p, "public"),
                        () -> plugin.menus().publicMenus().explore(p))
                .button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> main(p))
                .javaLayout(3, CHOICE_SLOTS)
                .build();
        plugin.forms().open(p, form);
    }

    /** Back from a teleport list: to the choice, or to the main menu if there is no choice. */
    public void teleportBack(Player p) {
        if (cfg().publishingEnabled(p.getWorld())) teleportChoice(p);
        else main(p);
    }

    public void teleportList(Player p) {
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
        if (own.isEmpty() && dp == null) f.content(ui.t(p, "manage.none-private"));
        if (dp != null) {
            String where = ui.distance(p, dp.location());
            f.button(ui.btn(p, ui.t(p, "death.button") + "   " + where),
                    ui.icon(p, "death-point"), () -> teleportToDeathPoint(p));
        }
        for (Waypoint w : own) {
            f.button(ui.btn(p, ui.wpName(w) + "   " + ui.distance(p, w)), ui.wpIcon(p, w), () -> teleport(p, w, false));
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> teleportBack(p));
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
     * Teleport with countdown and cooldown. {@code visit} = public or featured waypoint
     * (teleports of other players are counted).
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
        startTeleport(p, ui.wpName(w), dest, pl -> {
            if (plugin.store().waypoint(w.id()) == null || (visit && !visitable(pl, w))) {
                ui.send(pl, "info.gone");
                return false;
            }
            return true;
        }, pl -> {
            if (visit && !pl.getUniqueId().equals(w.owner())) w.countVisit();
        });
    }

    /** Own private waypoint, or featured / public and not expired. */
    private static boolean visitable(Player p, Waypoint w) {
        return w.isListed() || (w.isPrivate() && p.getUniqueId().equals(w.owner()));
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
    /** Java chest: 3 rows, the two choices in the middle row (left private, right public), back below. */
    private static final int[] CHOICE_SLOTS = {11, 15, 22};

    private boolean publicAllowed(World w) {
        return cfg().publishingEnabled(w) && cfg().maxPublished(w) > 0;
    }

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

    private boolean publicLimitReached(Player p) {
        World world = p.getWorld();
        int limit = publicAllowed(world) ? cfg().maxPublished(world) : 0;
        int count = plugin.store().ownedPublic(p.getUniqueId(), world).size();
        if (limit <= 0 || (count >= limit && !bypassLimit(p))) {
            if (limit > 0 && plugin.store().allDimensions()) ui.send(p, "create.public-limit-reached-any", "limit", limit);
            else ui.send(p, "create.public-limit-reached", "limit", limit, "dimension", ui.dimensionName(p, world));
            return true;
        }
        return false;
    }

    /** "Create new waypoint": private (left) or public (right). */
    public void createChoice(Player p) {
        World w = p.getWorld();
        int limit = cfg().waypointLimit(w);
        if (!publicAllowed(w)) { create(p); return; }       // public waypoints switched off: no choice
        if (limit <= 0) { createPublic(p); return; }          // private ones switched off here
        int own = plugin.store().owned(p.getUniqueId(), w).size();
        int pub = plugin.store().ownedPublic(p.getUniqueId(), w).size();
        SimpleForm form = SimpleForm.builder()
                .title(ui.t(p, "create.choose-title"))
                .button(ui.btn(p, ui.t(p, "create.private") + ui.t(p, "common.count-suffix", "count", own, "limit", limit)
                        + "\n" + ui.t(p, "create.private-hint")), ui.icon(p, "private"), () -> create(p))
                .button(ui.btn(p, ui.t(p, "create.public") + ui.t(p, "common.count-suffix", "count", pub, "limit", cfg().maxPublished(w))
                        + "\n" + ui.t(p, "create.public-hint")), ui.icon(p, "public"), () -> createPublic(p))
                .button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> main(p))
                .javaLayout(3, CHOICE_SLOTS)
                .build();
        plugin.forms().open(p, form);
    }

    /** Private waypoint: name and icon. */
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
                    startCreate(p, name, ui.iconId(r.dropdown(1)), -1);
                })
                .build();
        plugin.forms().open(p, form);
    }

    /** Selectable durations of a public waypoint (minutes, 0 = unlimited) - index = dropdown entry. */
    private static final long[] PUBLIC_DURATIONS = {24 * 60L, 7 * 24 * 60L, 0L};

    private List<String> durationNames(Player p) {
        return List.of(ui.t(p, "create.duration-1d"), ui.t(p, "create.duration-7d"), ui.t(p, "create.duration-unlimited"));
    }

    /** Public waypoint: name, icon and how long it stays public (1 day, 7 days, unlimited). */
    public void createPublic(Player p) {
        if (publicLimitReached(p)) return;
        List<Waypoint> own = plugin.store().ownedPublic(p.getUniqueId(), p.getWorld());
        String def = defaultName(p, own);
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "create.public-title"))
                .input(ui.t(p, "create.name-label"), def, def)
                .dropdown(ui.t(p, "create.icon-label"), ui.iconNames(), 0, ui.iconList())
                .dropdown(ui.t(p, "create.duration-label"), durationNames(p), 1)
                .handler(r -> {
                    String name = validName(p, r.input(0), def);
                    if (name == null) return;
                    int d = Math.max(0, Math.min(r.dropdown(2), PUBLIC_DURATIONS.length - 1));
                    startCreate(p, name, ui.iconId(r.dropdown(1)), PUBLIC_DURATIONS[d]);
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

    /** @param publicMinutes -1 = private waypoint, 0 = public without time limit, otherwise public for that long */
    private void startCreate(Player p, String name, String icon, long publicMinutes) {
        boolean pub = publicMinutes >= 0;
        java.util.function.Predicate<Player> full = pl -> pub ? publicLimitReached(pl) : limitReached(pl);
        if (full.test(p)) return;
        String shown = (name.startsWith("§") ? "" : "§5") + name;
        plugin.countdowns().start(p, Countdowns.Kind.CREATE, shown, cfg().createCountdown(p.getWorld()), null,
                pl -> !full.test(pl),
                pl -> {
                    String dim = Settings.dimensionKey(pl.getWorld());
                    Waypoint w = pub
                            ? Waypoint.createPublic(pl.getUniqueId(), pl.getName(), name, icon, pl.getLocation(), dim,
                                    publicMinutes == 0 ? Waypoint.UNLIMITED : publicMinutes * 60_000L)
                            : Waypoint.create(pl.getUniqueId(), pl.getName(), name, icon, pl.getLocation(), dim);
                    plugin.store().add(w);
                });
    }

    // ================================================================== manage
    /** "Manage my waypoints": private (left) or public (right), same layout as "Create new waypoint". */
    public void manageChoice(Player p) {
        World w = p.getWorld();
        List<Waypoint> own = plugin.store().owned(p.getUniqueId(), w);
        List<Waypoint> pub = plugin.store().ownedPublic(p.getUniqueId(), w);
        if (own.isEmpty() && pub.isEmpty()) { main(p); return; }
        SimpleForm form = SimpleForm.builder()
                .title(ui.t(p, "manage.choose-title"))
                .button(ui.btn(p, ui.t(p, "manage.private", "count", own.size())), ui.icon(p, "private"), () -> manageList(p, false))
                .button(ui.btn(p, ui.t(p, "manage.public", "count", pub.size())), ui.icon(p, "public"), () -> manageList(p, true))
                .button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> main(p))
                .javaLayout(3, CHOICE_SLOTS)
                .build();
        plugin.forms().open(p, form);
    }

    public void manageList(Player p, boolean pub) {
        List<Waypoint> list = pub ? plugin.store().ownedPublic(p.getUniqueId(), p.getWorld())
                : plugin.store().owned(p.getUniqueId(), p.getWorld());
        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, pub ? "manage.public-title" : "manage.title"));
        if (list.isEmpty()) f.content(ui.t(p, pub ? "manage.none-public" : "manage.none-private"));
        for (Waypoint w : list) {
            String line = ui.wpName(w) + "   " + ui.distance(p, w);
            if (pub) line += "\n" + ui.t(p, "manage.public-time", "time", ui.remaining(p, w));
            f.button(ui.btn(p, line), ui.wpIcon(p, w), () -> manage(p, w));
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> manageChoice(p));
        plugin.forms().open(p, f.build());
    }

    /**
     * Private and public: rename & icon, update coordinates, convert (make public / make private,
     * owner only), delete; public additionally the duration.
     */
    public void manage(Player p, Waypoint w) {
        boolean pub = w.isPublic();
        Runnable list = () -> manageList(p, pub);
        if (plugin.store().waypoint(w.id()) == null || w.isExpired()) { list.run(); return; }
        String content = ui.wpName(w) + "\n" + ui.t(p, "manage.coords", "coords", w.coordsText());
        if (pub) content += "\n" + plugin.menus().publicMenus().stats(p, w);
        SimpleForm.Builder f = SimpleForm.builder()
                .title(Text.strip(w.name()))
                .content(content)
                .button(ui.btn(p, ui.t(p, "manage.rename")), ui.icon(p, "rename"), () -> renameForm(p, w, () -> manage(p, w)));
        if (pub) f.button(ui.btn(p, ui.t(p, "manage.duration")), ui.icon(p, "duration"), () -> durationForm(p, w));
        f.button(ui.btn(p, ui.t(p, "manage.update")), ui.icon(p, "update-coords"), () -> startUpdate(p, w));
        if (isOwner(p, w)) { // only the owner converts (this menu only lists own waypoints anyway)
            if (pub && cfg().waypointLimit(p.getWorld()) > 0) {
                f.button(ui.btn(p, ui.t(p, "manage.make-private")), ui.icon(p, "private"), () -> confirmPrivate(p, w));
            } else if (!pub && publicAllowed(p.getWorld())) {
                f.button(ui.btn(p, ui.t(p, "manage.make-public")), ui.icon(p, "public"), () -> makePublicForm(p, w));
            }
        }
        f.button(ui.btn(p, ui.t(p, "manage.delete")), ui.icon(p, "delete"), () -> confirmDelete(p, w, list, () -> manage(p, w)))
                .button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), list);
        plugin.forms().open(p, f.build());
    }

    /** New duration of a public waypoint, same choices as when creating it; counts from now. */
    private void durationForm(Player p, Waypoint w) {
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "manage.duration-title"))
                .dropdown(ui.t(p, "create.duration-label"), durationNames(p),
                        w.isUnlimited() ? 2 : w.remainingMillis() <= 24 * 3_600_000L ? 0 : 1)
                .handler(r -> {
                    if (plugin.store().waypoint(w.id()) == null || !w.isPublic() || w.isExpired()) { // form was open too long
                        ui.send(p, "info.gone");
                        manageList(p, true);
                        return;
                    }
                    long minutes = PUBLIC_DURATIONS[Math.max(0, Math.min(r.dropdown(0), PUBLIC_DURATIONS.length - 1))];
                    w.publicDuration(minutes == 0 ? Waypoint.UNLIMITED : minutes * 60_000L);
                    plugin.store().markDirty();
                    ui.send(p, "manage.duration-saved", "name", ui.wpName(w), "time", ui.remaining(p, w));
                    manage(p, w);
                })
                .build();
        plugin.forms().open(p, form);
    }

    private static boolean isOwner(Player p, Waypoint w) {
        return p.getUniqueId().equals(w.owner());
    }

    /**
     * Private -> public: asks for the duration (same choices as when creating). Limits as when
     * creating (world the player is in - the list only shows waypoints visible there).
     */
    private void makePublicForm(Player p, Waypoint w) {
        if (!isOwner(p, w)) return;
        if (publicLimitReached(p)) { manage(p, w); return; }
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "manage.make-public-title"))
                .dropdown(ui.t(p, "create.duration-label"), durationNames(p), 1)
                .handler(r -> {
                    if (!isOwner(p, w)) return;
                    if (plugin.store().waypoint(w.id()) == null || !w.isPrivate()) { // form was open too long
                        ui.send(p, "info.gone");
                        manageList(p, false);
                        return;
                    }
                    if (publicLimitReached(p)) { manage(p, w); return; } // another one was made public meanwhile
                    long minutes = PUBLIC_DURATIONS[Math.max(0, Math.min(r.dropdown(0), PUBLIC_DURATIONS.length - 1))];
                    plugin.store().makePublic(w, minutes == 0 ? Waypoint.UNLIMITED : minutes * 60_000L);
                    ui.send(p, "manage.duration-saved", "name", ui.wpName(w), "time", ui.remaining(p, w));
                    manage(p, w);
                })
                .build();
        plugin.forms().open(p, form);
    }

    /** Public -> private, after a confirmation (teleport count and favourites are lost). */
    private void confirmPrivate(Player p, Waypoint w) {
        if (!isOwner(p, w)) return;
        if (limitReached(p)) { manage(p, w); return; }
        plugin.forms().open(p, new ModalForm(
                ui.t(p, "manage.private-title"),
                ui.t(p, "manage.private-content", "name", ui.wpName(w)),
                ui.t(p, "manage.private-confirm"),
                ui.t(p, "delete.cancel"),
                yes -> {
                    if (!yes) { manage(p, w); return; }
                    if (!isOwner(p, w)) return;
                    if (plugin.store().waypoint(w.id()) == null || !w.isPublic() || w.isExpired()) {
                        ui.send(p, "info.gone");
                        manageList(p, true);
                        return;
                    }
                    if (limitReached(p)) { manage(p, w); return; }
                    plugin.store().makePrivate(w);
                    ui.send(p, "manage.made-private", "name", ui.wpName(w));
                    manage(p, w);
                }, () -> manage(p, w)));
    }

    /** "Rename & change icon" - shared by players and admins. */
    public void renameForm(Player p, Waypoint w, Runnable after) {
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "manage.rename-title"))
                .input(ui.t(p, "create.name-label"), Text.strip(w.name()), w.name().replace('§', '&'))
                .dropdown(ui.t(p, "create.icon-label"), ui.iconNames(), ui.iconIndex(w.icon()), ui.iconList())
                .handler(r -> {
                    if (plugin.store().waypoint(w.id()) == null || w.isExpired()) { // form was open too long
                        ui.send(p, "info.gone");
                        after.run();
                        return;
                    }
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
        if (plugin.store().waypoint(w.id()) == null || w.isExpired()) { ui.send(p, "info.gone"); return; }
        if (!plugin.store().inScope(w, p.getWorld())) {
            ui.send(p, "teleport.wrong-dimension", "dimension", ui.dimensionName(p, w.dimension()));
            return;
        }
        plugin.countdowns().start(p, Countdowns.Kind.UPDATE, ui.wpName(w), cfg().createCountdown(p.getWorld()), null,
                pl -> {
                    if (plugin.store().waypoint(w.id()) != null && !w.isExpired()) return true;
                    ui.send(pl, "info.gone"); // deleted or expired during the countdown
                    return false;
                },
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
