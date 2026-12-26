package dev.waypointer.form.bedrock;

import dev.waypointer.form.CustomForm;
import dev.waypointer.form.Form;
import dev.waypointer.form.Icon;
import dev.waypointer.form.ModalForm;
import dev.waypointer.form.SimpleForm;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.geysermc.cumulus.response.CustomFormResponse;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The ONLY class that touches Floodgate/Cumulus. It is loaded only if Floodgate is installed
 * (see FormService), so the plugin also runs without Floodgate.
 * Cumulus callbacks arrive on a network thread and are moved to the main thread.
 */
public final class FloodgateForms {

    private final Plugin plugin;
    private final FloodgateApi api;

    public FloodgateForms(Plugin plugin) {
        this.plugin = plugin;
        this.api = FloodgateApi.getInstance();
    }

    public boolean isBedrock(UUID uuid) {
        return api.isFloodgatePlayer(uuid);
    }

    /** @return false if the form could not be sent (caller falls back to the Java GUI). */
    public boolean send(Player player, Form form) {
        org.geysermc.cumulus.form.Form built = switch (form) {
            case SimpleForm f -> simple(f);
            case CustomForm f -> custom(f);
            case ModalForm f -> modal(f);
        };
        return api.sendForm(player.getUniqueId(), built);
    }

    private void sync(Runnable r) {
        if (!plugin.isEnabled()) return;
        plugin.getServer().getScheduler().runTask(plugin, r);
    }

    private org.geysermc.cumulus.form.Form simple(SimpleForm f) {
        var b = org.geysermc.cumulus.form.SimpleForm.builder()
                .title(f.title())
                .content(f.content());
        for (SimpleForm.Button btn : f.buttons()) {
            Icon icon = btn.icon();
            if (icon != null && icon.hasBedrockImage()) {
                b.button(btn.text(), icon.bedrockIsUrl() ? FormImage.Type.URL : FormImage.Type.PATH, icon.bedrock());
            } else {
                b.button(btn.text());
            }
        }
        List<SimpleForm.Button> buttons = f.buttons();
        b.validResultHandler(resp -> {
            int id = resp.clickedButtonId();
            if (id >= 0 && id < buttons.size()) sync(buttons.get(id).action());
        });
        b.closedOrInvalidResultHandler(() -> sync(f.onClose()));
        return b.build();
    }

    private org.geysermc.cumulus.form.Form custom(CustomForm f) {
        var b = org.geysermc.cumulus.form.CustomForm.builder().title(f.title());
        for (CustomForm.Element e : f.elements()) {
            switch (e) {
                case CustomForm.Label l -> b.label(l.text());
                case CustomForm.Input in -> b.input(in.label(), nz(in.placeholder()), nz(in.def()));
                case CustomForm.Dropdown d -> b.dropdown(d.label(), d.options(), Math.max(0, Math.min(d.def(), d.options().size() - 1)));
                case CustomForm.Toggle t -> b.toggle(t.label(), t.def());
                case CustomForm.Slider s -> b.slider(s.label(), s.min(), s.max(), s.step(), s.def());
            }
        }
        List<CustomForm.Element> elements = f.elements();
        b.validResultHandler(resp -> {
            List<Object> values = read(elements, resp);
            sync(() -> f.handler().accept(new CustomForm.Response(values)));
        });
        b.closedOrInvalidResultHandler(() -> sync(f.onClose()));
        return b.build();
    }

    /** Response values are indexed by component index (labels included). */
    private static List<Object> read(List<CustomForm.Element> elements, CustomFormResponse resp) {
        List<Object> values = new ArrayList<>(elements.size());
        for (int i = 0; i < elements.size(); i++) {
            values.add(switch (elements.get(i)) {
                case CustomForm.Label l -> null;
                case CustomForm.Input in -> nz(resp.asInput(i));
                case CustomForm.Dropdown d -> resp.asDropdown(i);
                case CustomForm.Toggle t -> resp.asToggle(i);
                case CustomForm.Slider s -> resp.asSlider(i);
            });
        }
        return values;
    }

    private org.geysermc.cumulus.form.Form modal(ModalForm f) {
        return org.geysermc.cumulus.form.ModalForm.builder()
                .title(f.title())
                .content(f.content())
                .button1(f.button1())
                .button2(f.button2())
                .validResultHandler(resp -> sync(() -> f.handler().accept(resp.clickedFirst())))
                .closedOrInvalidResultHandler(() -> sync(f.onClose()))
                .build();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
