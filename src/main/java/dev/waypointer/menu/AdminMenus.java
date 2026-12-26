package dev.waypointer.menu;

import dev.waypointer.Settings;
import dev.waypointer.WaypointerPlugin;
import dev.waypointer.data.Waypoint;
import dev.waypointer.form.CustomForm;
import dev.waypointer.form.Form;
import dev.waypointer.form.Icon;
import dev.waypointer.form.ModalForm;
import dev.waypointer.form.SimpleForm;
import dev.waypointer.util.Text;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** "Waypoints Control Panel" for admins. */
public final class AdminMenus {

    private static final String[] DIMS = {"overworld", "nether", "end"};
    private static final String[] BUTTONS = {"teleport", "create", "explore", "manage", "preferences"};
    private static final String[] SOUNDS = {"countdown-tick", "teleport", "created", "cancelled", "click"};

    private final WaypointerPlugin plugin;
    private final Ui ui;

    public AdminMenus(WaypointerPlugin plugin, Ui ui) {
        this.plugin = plugin;
        this.ui = ui;
    }

    private Settings cfg() { return plugin.settings(); }
    private FileConfiguration raw() { return plugin.settings().raw(); }
    private PlayerMenus player() { return plugin.menus().playerMenus(); }

    private boolean check(Player p) {
        if (plugin.isAdmin(p)) return true;
        ui.send(p, "common.no-permission");
        return false;
    }

    /** All Control Panel forms re-check the admin status when they are used (they may stay open after a deop). */
    private void open(Player p, Form form) {
        plugin.forms().open(p, Form.guarded(form, () -> check(p)));
    }

    private void save(Player p) {
        if (cfg().broken()) {
            ui.send(p, "panel.config-broken");
            plugin.reloadAll();
            return;
        }
        cfg().save();
        plugin.reloadAll();
        ui.send(p, "panel.saved");
    }

    private Icon dimIcon(String dim) {
        return switch (dim) {
            case "nether" -> new Icon(Material.NETHERRACK, "textures/blocks/netherrack");
            case "end" -> new Icon(Material.END_STONE, "textures/blocks/end_stone");
            default -> new Icon(Material.GRASS_BLOCK, "textures/blocks/grass_side_carried");
        };
    }

    /** Reads an integer input, sends an error and returns null if invalid. */
    private Integer num(Player p, String input, String field, int min, int max) {
        Integer v = Ui.parseInt(input, min, max);
        if (v == null) ui.send(p, "panel.invalid-number", "field", Text.strip(field), "min", min, "max", max);
        return v;
    }

    // ================================================================== root
    public void panel(Player p) {
        if (!check(p)) return;
        int reports = plugin.store().reported().size();
        SimpleForm form = SimpleForm.builder()
                .title(ui.t(p, "panel.title"))
                .button(ui.btn(p, ui.t(p, "panel.config")), ui.icon(p, "preferences"), () -> config(p))
                .button(ui.btn(p, ui.t(p, "panel.reports", "count", reports)), ui.icon(p, "report"), () -> reports(p))
                .button(ui.btn(p, ui.t(p, "panel.featured")), ui.icon(p, "favorites"), () -> featured(p))
                .button(ui.btn(p, ui.t(p, "panel.players")), ui.icon(p, "visitors"), () -> players(p))
                .button(ui.btn(p, ui.t(p, "panel.open-menu")), ui.icon(p, "teleport"), () -> player().main(p))
                .build();
        open(p, form);
    }

    // ================================================================== addon config
    public void config(Player p) {
        if (!check(p)) return;
        SimpleForm form = SimpleForm.builder()
                .title(ui.t(p, "panel.config"))
                .button(ui.btn(p, ui.t(p, "config.general")), ui.icon(p, "preferences"), () -> general(p))
                .button(ui.btn(p, ui.t(p, "config.language")), ui.icon(p, "rename"), () -> language(p))
                .button(ui.btn(p, ui.t(p, "config.publishing")), ui.icon(p, "my-published"), () -> chooseDim(p, ui.t(p, "config.publishing"), d -> publishing(p, d)))
                .button(ui.btn(p, ui.t(p, "config.limits")), ui.icon(p, "republish"), () -> chooseDim(p, ui.t(p, "config.limits"), d -> limits(p, d)))
                .button(ui.btn(p, ui.t(p, "config.buttons")), ui.icon(p, "manage"), () -> chooseDim(p, ui.t(p, "config.buttons"), d -> buttons(p, d)))
                .button(ui.btn(p, ui.t(p, "config.effects")), new Icon(Material.BLAZE_POWDER, "textures/items/blaze_powder"), () -> effects(p))
                .button(ui.btn(p, ui.t(p, "config.sounds")), new Icon(Material.NOTE_BLOCK, "textures/blocks/noteblock"), () -> sounds(p))
                .button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> panel(p))
                .build();
        open(p, form);
    }

    private void chooseDim(Player p, String title, Consumer<String> next) {
        SimpleForm.Builder f = SimpleForm.builder().title(title).content(ui.t(p, "config.choose-dimension"));
        f.button(ui.btn(p, ui.dimensionName(p, "default")), ui.icon(p, "explore"), () -> next.accept("default"));
        for (String d : DIMS) f.button(ui.btn(p, ui.dimensionName(p, d)), dimIcon(d), () -> next.accept(d));
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> config(p));
        open(p, f.build());
    }

    private void general(Player p) {
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "config.general"))
                .toggle(ui.t(p, "config.give-first-join"), cfg().giveItemOnFirstJoin())
                .toggle(ui.t(p, "config.always-restore"), cfg().alwaysRestoreItem())
                .input(ui.t(p, "config.death-duration"), ui.t(p, "config.death-placeholder"), deathDurationText(p, cfg().deathPointMinutes()))
                .dropdown(ui.t(p, "config.dimension-mode"), List.of(ui.t(p, "config.dimension-all"),
                        ui.t(p, "config.dimension-own")),
                        cfg().dimensionMode().ordinal())
                .handler(r -> {
                    Integer minutes = Settings.parseDeathDuration(r.input(2));
                    if (minutes == null) {
                        ui.send(p, "config.death-invalid", "max", Settings.DEATH_MAX_MINUTES);
                        general(p);
                        return;
                    }
                    raw().set("general.give-item-on-first-join", r.toggle(0));
                    raw().set("general.always-restore-locked-item", r.toggle(1));
                    raw().set("general.dimension-mode", Settings.DimensionMode.values()[Math.min(r.dropdown(3), 1)].name());
                    raw().set("death-point.duration", minutes == Settings.DEATH_OFF ? "off"
                            : minutes == Settings.DEATH_UNLIMITED ? "unlimited" : (Object) minutes);
                    save(p);
                    config(p);
                })
                .build();
        open(p, form);
    }

    /** Current death point duration as shown in the input field: "5", "off"/"aus", "unlimited"/"unbegrenzt". */
    private String deathDurationText(Player p, int minutes) {
        if (minutes == Settings.DEATH_OFF) return ui.t(p, "config.word-off");
        if (minutes == Settings.DEATH_UNLIMITED) return ui.t(p, "config.word-unlimited");
        return String.valueOf(minutes);
    }

    private void language(Player p) {
        Map<String, String> langs = plugin.messages().languages();
        List<String> codes = new ArrayList<>(langs.keySet());
        List<String> names = new ArrayList<>(langs.values());
        int sel = Math.max(0, codes.indexOf(cfg().defaultLanguage()));
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "config.language"))
                .dropdown(ui.t(p, "config.default-language"), names, sel)
                .toggle(ui.t(p, "config.allow-language-change"), cfg().allowLanguageChange())
                .handler(r -> {
                    if (!codes.isEmpty()) raw().set("language.default", codes.get(Math.min(r.dropdown(0), codes.size() - 1)));
                    raw().set("language.allow-player-change", r.toggle(1));
                    save(p);
                    config(p);
                })
                .build();
        open(p, form);
    }

    private void publishing(Player p, String dim) {
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "config.publishing") + " §8- " + ui.dimensionName(p, dim))
                .toggle(ui.t(p, "config.pub-enabled"), cfg().dimBool(dim, "publishing.enabled", true))
                .input(ui.t(p, "config.pub-max"), "0-999", String.valueOf(cfg().dimInt(dim, "publishing.max-published", 3)))
                .input(ui.t(p, "config.pub-duration"), "7d 0h 0m", Ui.durationInput(cfg().dimInt(dim, "publishing.max-duration-minutes", 10080)))
                .input(ui.t(p, "config.pub-cooldown"), "0d 1h 0m", Ui.durationInput(cfg().dimInt(dim, "publishing.republish-cooldown-minutes", 60)))
                .handler(r -> {
                    Integer max = num(p, r.input(1), ui.t(p, "config.pub-max"), 0, 999);
                    long dur = Ui.parseMinutes(r.input(2));
                    long cd = Ui.parseMinutes(r.input(3));
                    if (max == null) { publishing(p, dim); return; }
                    if (dur <= 0 || cd < 0) { ui.send(p, "publish.invalid-duration"); publishing(p, dim); return; }
                    cfg().setDim(dim, "publishing.enabled", r.toggle(0));
                    cfg().setDim(dim, "publishing.max-published", max);
                    cfg().setDim(dim, "publishing.max-duration-minutes", (int) Math.min(Integer.MAX_VALUE, dur));
                    cfg().setDim(dim, "publishing.republish-cooldown-minutes", (int) Math.min(Integer.MAX_VALUE, cd));
                    save(p);
                    config(p);
                })
                .build();
        open(p, form);
    }

    private void limits(Player p, String dim) {
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "config.limits") + " §8- " + ui.dimensionName(p, dim))
                .input(ui.t(p, "config.limit"), "0-999", String.valueOf(cfg().dimInt(dim, "waypoint-limit", 10)))
                .input(ui.t(p, "config.teleport-countdown"), "0-999", String.valueOf(cfg().dimInt(dim, "teleport-countdown", 5)))
                .input(ui.t(p, "config.create-countdown"), "0-999", String.valueOf(cfg().dimInt(dim, "create-countdown", 15)))
                .input(ui.t(p, "config.teleport-cooldown"), "0-86400", String.valueOf(cfg().dimInt(dim, "teleport-cooldown", 0)))
                .handler(r -> {
                    Integer limit = num(p, r.input(0), ui.t(p, "config.limit"), 0, 999);
                    Integer tc = limit == null ? null : num(p, r.input(1), ui.t(p, "config.teleport-countdown"), 0, 999);
                    Integer cc = tc == null ? null : num(p, r.input(2), ui.t(p, "config.create-countdown"), 0, 999);
                    Integer cd = cc == null ? null : num(p, r.input(3), ui.t(p, "config.teleport-cooldown"), 0, 86400);
                    if (cd == null) { limits(p, dim); return; }
                    cfg().setDim(dim, "waypoint-limit", limit);
                    cfg().setDim(dim, "teleport-countdown", tc);
                    cfg().setDim(dim, "create-countdown", cc);
                    cfg().setDim(dim, "teleport-cooldown", cd);
                    save(p);
                    config(p);
                })
                .build();
        open(p, form);
    }

    private void buttons(Player p, String dim) {
        CustomForm.Builder f = CustomForm.builder().title(ui.t(p, "config.buttons") + " §8- " + ui.dimensionName(p, dim));
        for (String b : BUTTONS) f.toggle(ui.t(p, "main." + b), cfg().dimBool(dim, "buttons." + b, true));
        f.handler(r -> {
            for (int i = 0; i < BUTTONS.length; i++) cfg().setDim(dim, "buttons." + BUTTONS[i], r.toggle(i));
            save(p);
            config(p);
        });
        open(p, f.build());
    }

    // ------------------------------------------------------------------ effects / sounds
    private void effects(Player p) {
        List<String> modes = List.of("ACTIONBAR", "TITLE", "SUBTITLE");
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "config.effects"))
                .toggle(ui.t(p, "effects.particles"), cfg().particles())
                .toggle(ui.t(p, "effects.camera"), cfg().cameraEffects())
                .toggle(ui.t(p, "effects.fade"), cfg().purpleFade())
                .dropdown(ui.t(p, "effects.display"), List.of(ui.t(p, "effects.display-actionbar"), ui.t(p, "effects.display-title"), ui.t(p, "effects.display-subtitle")),
                        Math.max(0, modes.indexOf(cfg().countdownDisplay())))
                .input(ui.t(p, "effects.long-distance"), "150", String.valueOf(cfg().longDistanceThreshold()))
                .toggle(ui.t(p, "effects.cancel-damage"), cfg().cancelOnDamage())
                .handler(r -> {
                    Integer ld = num(p, r.input(4), ui.t(p, "effects.long-distance"), 1, 1_000_000);
                    if (ld == null) { effects(p); return; }
                    raw().set("effects.particles", r.toggle(0));
                    raw().set("effects.camera-effects", r.toggle(1));
                    raw().set("effects.purple-fade", r.toggle(2));
                    raw().set("effects.countdown-display", modes.get(Math.min(r.dropdown(3), 2)));
                    raw().set("effects.long-distance-threshold", ld);
                    raw().set("effects.cancel-on-damage", r.toggle(5));
                    save(p);
                    config(p);
                })
                .build();
        open(p, form);
    }

    private void sounds(Player p) {
        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "config.sounds"));
        for (String s : SOUNDS) {
            f.button(ui.btn(p, ui.t(p, "sounds." + s) + "\n§8" + raw().getString("sounds." + s + ".sound", "")),
                    new Icon(Material.NOTE_BLOCK, "textures/blocks/noteblock"), () -> soundForm(p, s));
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> config(p));
        open(p, f.build());
    }

    private void soundForm(Player p, String id) {
        String base = "sounds." + id + ".";
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "sounds." + id))
                .input(ui.t(p, "sounds.name"), "minecraft:block.note_block.hat", raw().getString(base + "sound", ""))
                .slider(ui.t(p, "sounds.volume"), 0.1f, 1.0f, 0.1f, (float) raw().getDouble(base + "volume", 1.0))
                .slider(ui.t(p, "sounds.pitch"), 0.1f, 5.0f, 0.1f, (float) raw().getDouble(base + "pitch", 1.0))
                .handler(r -> {
                    raw().set(base + "sound", r.input(0).trim());
                    raw().set(base + "volume", Math.round(r.slider(1) * 10) / 10.0);
                    raw().set(base + "pitch", Math.round(r.slider(2) * 10) / 10.0);
                    save(p);
                    cfg().playSound(p, id);
                    sounds(p);
                })
                .build();
        open(p, form);
    }

    // ================================================================== reports
    public void reports(Player p) {
        if (!check(p)) return;
        List<Waypoint> list = plugin.store().reported();
        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "reports.title"));
        if (list.isEmpty()) f.content(ui.t(p, "reports.none"));
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> panel(p));
        for (Waypoint w : list) {
            f.button(ui.btn(p, ui.t(p, "reports.entry", "count", w.reports().size(), "name", Text.strip(w.name()), "owner", w.ownerName())),
                    ui.icon(p, "reported"), () -> report(p, w));
        }
        open(p, f.build());
    }

    private void report(Player p, Waypoint w) {
        if (plugin.store().waypoint(w.id()) == null) { reports(p); return; }
        StringBuilder c = new StringBuilder(ui.wpName(w)).append('\n')
                .append(ui.t(p, "info.owner", "owner", w.ownerName())).append('\n')
                .append(ui.t(p, "reports.location", "world", w.world(), "coords", w.coordsText())).append('\n')
                .append(ui.t(p, w.isPublished() ? "reports.published" : "reports.not-published")).append("\n\n")
                .append(ui.t(p, "reports.reasons")).append('\n');
        List<Waypoint.Report> reps = w.reports();
        for (int i = Math.max(0, reps.size() - 15); i < reps.size(); i++) {
            Waypoint.Report r = reps.get(i);
            c.append("§7- §f").append(r.reporterName()).append("§7: ").append(r.reason()).append('\n');
        }
        SimpleForm form = SimpleForm.builder()
                .title(Text.strip(w.name()))
                .content(c.toString())
                .button(ui.btn(p, ui.t(p, "info.visit")), ui.icon(p, "visit"), () -> adminTeleport(p, w))
                .button(ui.btn(p, ui.t(p, "reports.delete")), ui.icon(p, "remove-favorite"), () -> {
                    w.reports().clear();
                    plugin.store().markDirty();
                    ui.send(p, "reports.deleted");
                    reports(p);
                })
                .button(ui.btn(p, ui.t(p, "reports.punish")), ui.icon(p, "blacklist"), () -> punish(p, w))
                .button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> reports(p))
                .build();
        open(p, form);
    }

    private void punish(Player p, Waypoint w) {
        UUID owner = w.owner();
        SimpleForm.Builder f = SimpleForm.builder()
                .title(ui.t(p, "reports.punish"))
                .content(ui.t(p, "punish.content", "owner", w.ownerName()));
        f.button(ui.btn(p, ui.t(p, "punish.unpublish")), ui.icon(p, "unpublish"), () -> {
            w.unpublish();
            w.reports().clear();
            plugin.store().markDirty();
            ui.send(p, "punish.done");
            reports(p);
        });
        f.button(ui.btn(p, ui.t(p, "punish.delete")), ui.icon(p, "delete"), () -> confirm(p, ui.t(p, "punish.delete"), () -> {
            plugin.store().remove(w);
            ui.send(p, "punish.done");
            reports(p);
        }, () -> punish(p, w)));
        if (owner != null) {
            f.button(ui.btn(p, ui.t(p, "punish.unpublish-all")), ui.icon(p, "unpublish"), () -> {
                for (Waypoint o : plugin.store().all()) if (owner.equals(o.owner())) { o.unpublish(); o.reports().clear(); }
                plugin.store().markDirty();
                ui.send(p, "punish.done");
                reports(p);
            });
            f.button(ui.btn(p, ui.t(p, "punish.delete-all")), ui.icon(p, "delete"), () -> confirm(p, ui.t(p, "punish.delete-all"), () -> {
                List<Waypoint> del = new ArrayList<>();
                for (Waypoint o : plugin.store().all()) if (owner.equals(o.owner())) del.add(o);
                for (Waypoint o : del) plugin.store().remove(o);
                ui.send(p, "punish.done");
                reports(p);
            }, () -> punish(p, w)));
        }
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> report(p, w));
        open(p, f.build());
    }

    private void confirm(Player p, String what, Runnable yes, Runnable no) {
        open(p, new ModalForm(ui.t(p, "confirm.title"), ui.t(p, "confirm.content", "action", what),
                ui.t(p, "confirm.yes"), ui.t(p, "delete.cancel"), ok -> (ok ? yes : no).run(), null));
    }

    private void adminTeleport(Player p, Waypoint w) {
        Location l = w.location();
        if (l == null) { ui.send(p, "teleport.world-missing"); return; }
        p.teleportAsync(l);
    }

    // ================================================================== featured
    public void featured(Player p) {
        if (!check(p)) return;
        List<Waypoint> list = plugin.store().featured(p.getWorld());
        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "featured.title"));
        if (list.isEmpty()) f.content(ui.t(p, "featured.none", "dimension", ui.dimensionName(p, p.getWorld())));
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> panel(p));
        f.button(ui.btn(p, ui.t(p, "featured.new")), ui.icon(p, "create"), () -> newFeatured(p));
        for (Waypoint w : list) f.button(ui.btn(p, ui.wpName(w)), ui.wpIcon(p, w), () -> featuredWaypoint(p, w));
        open(p, f.build());
    }

    private void newFeatured(Player p) {
        List<World> worlds = new ArrayList<>(plugin.getServer().getWorlds());
        List<String> worldNames = new ArrayList<>();
        for (World w : worlds) worldNames.add(w.getName() + " §8(" + Text.strip(ui.dimensionName(p, w)) + ")");
        Location l = p.getLocation();
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "featured.new"))
                .input(ui.t(p, "create.name-label"), ui.t(p, "featured.default-name"), ui.t(p, "featured.default-name"))
                .dropdown(ui.t(p, "create.icon-label"), ui.iconNames(), 0, ui.iconList())
                .input("X", "0", String.valueOf(l.getBlockX()))
                .input("Y", "64", String.valueOf(l.getBlockY()))
                .input("Z", "0", String.valueOf(l.getBlockZ()))
                .dropdown(ui.t(p, "featured.world"), worldNames, Math.max(0, worlds.indexOf(p.getWorld())))
                .handler(r -> {
                    String name = player().validName(p, r.input(0), ui.t(p, "featured.default-name"));
                    Double x = Ui.parseDouble(r.input(2)), y = Ui.parseDouble(r.input(3)), z = Ui.parseDouble(r.input(4));
                    if (name == null) { newFeatured(p); return; }
                    if (x == null || y == null || z == null) {
                        ui.send(p, "panel.invalid-number", "field", "X/Y/Z", "min", "-∞", "max", "∞");
                        newFeatured(p);
                        return;
                    }
                    World world = worlds.get(Math.min(r.dropdown(5), worlds.size() - 1));
                    Location loc = new Location(world, x + 0.5, y, z + 0.5, l.getYaw(), 0);
                    Waypoint w = Waypoint.create(null, "", name, ui.iconId(r.dropdown(1)), loc, Settings.dimensionKey(world));
                    plugin.store().add(w);
                    ui.send(p, "featured.created", "name", ui.wpName(w));
                    featured(p);
                })
                .build();
        open(p, form);
    }

    private void featuredWaypoint(Player p, Waypoint w) {
        if (plugin.store().waypoint(w.id()) == null) { featured(p); return; }
        SimpleForm form = SimpleForm.builder()
                .title(Text.strip(w.name()))
                .content(ui.wpName(w) + "\n" + ui.t(p, "manage.coords", "coords", w.coordsText())
                        + "\n" + ui.t(p, "info.stats-featured", "visits", w.visits(), "favorites", w.favoritedBy().size()))
                .button(ui.btn(p, ui.t(p, "info.visit")), ui.icon(p, "visit"), () -> adminTeleport(p, w))
                .button(ui.btn(p, ui.t(p, "manage.rename")), ui.icon(p, "rename"), () -> player().renameForm(p, w, () -> featuredWaypoint(p, w)))
                .button(ui.btn(p, ui.t(p, "featured.move-here")), ui.icon(p, "update-coords"), () -> {
                    w.setLocation(p.getLocation(), Settings.dimensionKey(p.getWorld()));
                    plugin.store().markDirty();
                    ui.send(p, "featured.moved");
                    featuredWaypoint(p, w);
                })
                .button(ui.btn(p, ui.t(p, "manage.delete")), ui.icon(p, "delete"),
                        () -> player().confirmDelete(p, w, () -> featured(p), () -> featuredWaypoint(p, w)))
                .button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> featured(p))
                .build();
        open(p, form);
    }

    // ================================================================== players
    public void players(Player p) {
        if (!check(p)) return;
        SimpleForm.Builder f = SimpleForm.builder().title(ui.t(p, "players.title"));
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> panel(p));
        for (Player target : plugin.getServer().getOnlinePlayers()) {
            int count = 0;
            for (Waypoint w : plugin.store().all()) if (target.getUniqueId().equals(w.owner())) count++;
            UUID id = target.getUniqueId();
            String name = target.getName();
            f.button(ui.btn(p, "§f" + name + "\n" + ui.t(p, "players.count", "count", count)),
                    new Icon(Material.PLAYER_HEAD, "textures/ui/icon_steve"), () -> playerWaypoints(p, id, name));
        }
        open(p, f.build());
    }

    private void playerWaypoints(Player p, UUID target, String name) {
        List<Waypoint> list = new ArrayList<>();
        for (Waypoint w : plugin.store().all()) if (target.equals(w.owner())) list.add(w);
        SimpleForm.Builder f = SimpleForm.builder().title(name);
        if (list.isEmpty()) f.content(ui.t(p, "players.none", "player", name));
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), () -> players(p));
        f.button(ui.btn(p, ui.t(p, "players.add-here", "player", name)), ui.icon(p, "create"), () -> addFor(p, target, name));
        for (Waypoint w : list) {
            f.button(ui.btn(p, ui.wpName(w) + "\n§8" + w.world() + " §7" + w.coordsText() + (w.isPublished() ? " " + ui.t(p, "players.published") : "")),
                    ui.wpIcon(p, w), () -> adminWaypoint(p, w, target, name));
        }
        open(p, f.build());
    }

    private void adminWaypoint(Player p, Waypoint w, UUID target, String name) {
        if (plugin.store().waypoint(w.id()) == null) { playerWaypoints(p, target, name); return; }
        Runnable back = () -> playerWaypoints(p, target, name);
        SimpleForm.Builder f = SimpleForm.builder()
                .title(Text.strip(w.name()))
                .content(ui.wpName(w) + "\n" + ui.t(p, "info.owner", "owner", name) + "\n"
                        + ui.t(p, "reports.location", "world", w.world(), "coords", w.coordsText()))
                .button(ui.btn(p, ui.t(p, "info.visit")), ui.icon(p, "visit"), () -> adminTeleport(p, w))
                .button(ui.btn(p, ui.t(p, "manage.rename")), ui.icon(p, "rename"), () -> player().renameForm(p, w, () -> adminWaypoint(p, w, target, name)));
        if (w.isPublished()) {
            f.button(ui.btn(p, ui.t(p, "punish.unpublish")), ui.icon(p, "unpublish"), () -> {
                w.unpublish();
                plugin.store().markDirty();
                adminWaypoint(p, w, target, name);
            });
        }
        f.button(ui.btn(p, ui.t(p, "manage.delete")), ui.icon(p, "delete"), () -> player().confirmDelete(p, w, back, () -> adminWaypoint(p, w, target, name)));
        f.button(ui.btn(p, ui.t(p, "common.back")), ui.icon(p, "back"), back);
        open(p, f.build());
    }

    private void addFor(Player p, UUID target, String name) {
        CustomForm form = CustomForm.builder()
                .title(ui.t(p, "players.add-here", "player", name))
                .input(ui.t(p, "create.name-label"), "waypoint", "")
                .dropdown(ui.t(p, "create.icon-label"), ui.iconNames(), 0, ui.iconList())
                .handler(r -> {
                    String wpName = player().validName(p, r.input(0), null);
                    if (wpName == null) { addFor(p, target, name); return; }
                    Waypoint w = Waypoint.create(target, name, wpName, ui.iconId(r.dropdown(1)), p.getLocation(),
                            Settings.dimensionKey(p.getWorld()));
                    plugin.store().add(w);
                    ui.send(p, "players.added", "name", ui.wpName(w), "player", name);
                    playerWaypoints(p, target, name);
                })
                .build();
        open(p, form);
    }
}
