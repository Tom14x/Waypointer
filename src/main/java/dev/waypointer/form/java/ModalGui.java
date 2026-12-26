package dev.waypointer.form.java;

import dev.waypointer.form.ModalForm;
import dev.waypointer.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

/** Chest version of a Bedrock modal (yes/no) form. */
final class ModalGui extends GuiHolder {

    private static final int CONTENT = 4, BUTTON1 = 11, BUTTON2 = 15;

    private final JavaForms forms;
    private final ModalForm form;

    ModalGui(JavaForms forms, ModalForm form) {
        this.forms = forms;
        this.form = form;
    }

    @Override
    void render(Player p) {
        if (inventory == null) inventory = Bukkit.createInventory(this, 27, Text.comp(form.title()));
        inventory.clear();
        if (!Text.strip(form.content()).isBlank()) {
            inventory.setItem(CONTENT, JavaForms.textItem(Material.BOOK, form.content(), null));
        }
        inventory.setItem(BUTTON1, JavaForms.textItem(Material.LIME_CONCRETE, form.button1(), null));
        inventory.setItem(BUTTON2, JavaForms.textItem(Material.RED_CONCRETE, form.button2(), null));
    }

    @Override
    void onClick(Player p, int slot, ClickType click) {
        if (slot != BUTTON1 && slot != BUTTON2) return;
        forms.plugin().settings().playSound(p, "click");
        form.handler().accept(slot == BUTTON1);
        if (forms.isOpen(p, this)) forms.closeQuietly(p);
    }

    @Override
    void onClose(Player p) {
        form.onClose().run();
    }
}
