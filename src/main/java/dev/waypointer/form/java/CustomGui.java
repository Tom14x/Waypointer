package dev.waypointer.form.java;

import dev.waypointer.Messages;
import dev.waypointer.form.CustomForm;
import dev.waypointer.form.Icon;
import dev.waypointer.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Chest version of a Bedrock custom form. Each element is one item in form order:
 * label = sign, input = name tag (edited via chat), dropdown = cycles on click,
 * toggle = lime/gray dye, slider = +/- on left/right click. Bottom row: cancel + submit.
 */
final class CustomGui extends GuiHolder {

    private final JavaForms forms;
    private final CustomForm form;
    private final List<Object> values;
    private int cancelSlot, submitSlot;

    CustomGui(JavaForms forms, CustomForm form) {
        this.forms = forms;
        this.form = form;
        this.values = new ArrayList<>(form.defaults());
    }

    @Override
    void render(Player p) {
        int n = Math.min(form.elements().size(), 45);
        int rows = Math.min(6, JavaForms.rowsFor(n) + 1);
        if (inventory == null || inventory.getSize() != rows * 9) {
            inventory = Bukkit.createInventory(this, rows * 9, Text.comp(form.title()));
        } else {
            inventory.clear();
        }
        Messages msg = forms.plugin().messages();
        for (int i = 0; i < n; i++) {
            inventory.setItem(i, elementItem(p, msg, i));
        }
        cancelSlot = (rows - 1) * 9;
        submitSlot = rows * 9 - 1;
        inventory.setItem(cancelSlot, JavaForms.item(Material.BARRIER, msg.get(p, "common.cancel"), null));
        inventory.setItem(submitSlot, JavaForms.item(Material.LIME_CONCRETE, "§a" + Text.strip(msg.get(p, "common.submit")), null));
    }

    private org.bukkit.inventory.ItemStack elementItem(Player p, Messages msg, int i) {
        CustomForm.Element e = form.elements().get(i);
        Object v = values.get(i);
        return switch (e) {
            case CustomForm.Label l -> JavaForms.textItem(Material.OAK_SIGN, l.text(), null);
            case CustomForm.Input in -> {
                List<String> lore = new ArrayList<>();
                String val = (String) v;
                lore.add(msg.get(p, "java-gui.input-current", "value", val.isEmpty() ? "§8" + Text.strip(nz(in.placeholder())) : val));
                lore.add(msg.get(p, "java-gui.input-click"));
                yield JavaForms.textItem(Material.NAME_TAG, in.label(), lore);
            }
            case CustomForm.Dropdown d -> {
                int sel = (Integer) v;
                List<String> lore = new ArrayList<>();
                int from = Math.max(0, Math.min(sel - 6, d.options().size() - 13));
                int to = Math.min(d.options().size(), from + 13);
                if (from > 0) lore.add("§8...");
                for (int o = from; o < to; o++) {
                    lore.add((o == sel ? "§a▶ §f" : "§7  ") + d.options().get(o));
                }
                if (to < d.options().size()) lore.add("§8...");
                lore.add(msg.get(p, "java-gui.dropdown-hint"));
                Material mat = Material.HOPPER;
                if (d.icons() != null && sel < d.icons().size()) {
                    Icon icon = d.icons().get(sel);
                    if (icon != null && icon.java() != null) mat = icon.java();
                }
                yield JavaForms.textItem(mat, d.label(), lore);
            }
            case CustomForm.Toggle t -> {
                boolean on = (Boolean) v;
                yield JavaForms.textItem(on ? Material.LIME_DYE : Material.GRAY_DYE, t.label(),
                        List.of(msg.get(p, on ? "java-gui.toggle-on" : "java-gui.toggle-off"), msg.get(p, "java-gui.toggle-hint")));
            }
            case CustomForm.Slider s -> {
                float val = (Float) v;
                yield JavaForms.textItem(Material.REPEATER, s.label(),
                        List.of("§f" + fmt(val), msg.get(p, "java-gui.slider-hint", "step", fmt(s.step()))));
            }
        };
    }

    @Override
    void onClick(Player p, int slot, ClickType click) {
        if (slot == cancelSlot) {
            forms.closeQuietly(p);
            form.onClose().run();
            return;
        }
        if (slot == submitSlot) {
            forms.plugin().settings().playSound(p, "click");
            form.handler().accept(new CustomForm.Response(new ArrayList<>(values)));
            if (forms.isOpen(p, this)) forms.closeQuietly(p);
            return;
        }
        if (slot < 0 || slot >= form.elements().size() || slot >= 45) return;
        CustomForm.Element e = form.elements().get(slot);
        switch (e) {
            case CustomForm.Label l -> { return; }
            case CustomForm.Input in -> {
                forms.promptChat(p, Text.strip(in.label()), (String) values.get(slot),
                        value -> { values.set(slot, value); forms.show(p, this); },
                        () -> forms.show(p, this));
                return;
            }
            case CustomForm.Dropdown d -> {
                int size = d.options().size();
                if (size == 0) return;
                int sel = (Integer) values.get(slot);
                sel = click.isRightClick() ? (sel - 1 + size) % size : (sel + 1) % size;
                values.set(slot, sel);
            }
            case CustomForm.Toggle t -> values.set(slot, !(Boolean) values.get(slot));
            case CustomForm.Slider s -> {
                float step = s.step() <= 0 ? 1 : s.step();
                if (click.isShiftClick()) step *= 10;
                float val = (Float) values.get(slot) + (click.isRightClick() ? -step : step);
                values.set(slot, Math.max(s.min(), Math.min(s.max(), val)));
            }
        }
        forms.plugin().settings().playSound(p, "click");
        inventory.setItem(slot, elementItem(p, forms.plugin().messages(), slot));
    }

    @Override
    void onClose(Player p) {
        form.onClose().run();
    }

    private static String fmt(float f) {
        return f == Math.rint(f) ? String.valueOf((int) f) : String.format(Locale.ROOT, "%.2f", f);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
