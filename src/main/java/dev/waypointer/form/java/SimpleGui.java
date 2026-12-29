package dev.waypointer.form.java;

import dev.waypointer.form.SimpleForm;
import dev.waypointer.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Chest version of a Bedrock action form: content text as book item in the top row,
 * one item per button in form order, paging if there are more buttons than fit.
 */
final class SimpleGui extends GuiHolder {

    private final JavaForms forms;
    private final SimpleForm form;
    private final Map<Integer, Integer> slotToButton = new HashMap<>();
    private int page;
    private int prevSlot = -1, nextSlot = -1;

    SimpleGui(JavaForms forms, SimpleForm form) {
        this.forms = forms;
        this.form = form;
    }

    @Override
    void render(Player p) {
        if (form.javaSlots() != null) { renderFixed(); return; }
        boolean hasContent = !Text.strip(form.content()).isBlank();
        int contentRows = hasContent ? 1 : 0;
        int total = form.buttons().size();
        int capacityNoNav = (6 - contentRows) * 9;
        boolean paged = total > capacityNoNav;
        int perPage = paged ? (5 - contentRows) * 9 : capacityNoNav;
        int pages = Math.max(1, (total + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        int from = page * perPage;
        int onPage = Math.max(0, Math.min(perPage, total - from));

        int buttonRows = Math.max(1, (onPage + 8) / 9);
        int rows = Math.min(6, contentRows + buttonRows + (paged ? 1 : 0));
        if (inventory == null || inventory.getSize() != rows * 9) {
            inventory = Bukkit.createInventory(this, rows * 9, Text.comp(form.title()));
        } else {
            inventory.clear();
        }
        slotToButton.clear();
        prevSlot = nextSlot = -1;

        if (hasContent) {
            inventory.setItem(4, JavaForms.textItem(Material.BOOK, form.content(), null));
        }
        int start = contentRows * 9;
        for (int i = 0; i < onPage; i++) {
            SimpleForm.Button b = form.buttons().get(from + i);
            int slot = start + i;
            inventory.setItem(slot, JavaForms.textItem(b.icon().java(), b.text(), null));
            slotToButton.put(slot, from + i);
        }
        if (paged) {
            var msg = forms.plugin().messages();
            String pageInfo = msg.get(p, "java-gui.page", "page", page + 1, "pages", pages);
            int navRow = (rows - 1) * 9;
            if (page > 0) {
                prevSlot = navRow;
                inventory.setItem(prevSlot, JavaForms.item(Material.ARROW, msg.get(p, "java-gui.previous-page"), List.of(pageInfo)));
            }
            if (page < pages - 1) {
                nextSlot = navRow + 8;
                inventory.setItem(nextSlot, JavaForms.item(Material.ARROW, msg.get(p, "java-gui.next-page"), List.of(pageInfo)));
            }
            inventory.setItem(navRow + 4, JavaForms.item(Material.PAPER, pageInfo, null));
        }
    }

    /** Fixed layout (e.g. the two big choices "private | public"): content book in the top row. */
    private void renderFixed() {
        int rows = form.javaRows();
        if (inventory == null || inventory.getSize() != rows * 9) {
            inventory = Bukkit.createInventory(this, rows * 9, Text.comp(form.title()));
        } else {
            inventory.clear();
        }
        slotToButton.clear();
        prevSlot = nextSlot = -1;
        if (!Text.strip(form.content()).isBlank()) {
            inventory.setItem(4, JavaForms.textItem(Material.BOOK, form.content(), null));
        }
        int[] slots = form.javaSlots();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] < 0 || slots[i] >= rows * 9) continue;
            SimpleForm.Button b = form.buttons().get(i);
            inventory.setItem(slots[i], JavaForms.textItem(b.icon().java(), b.text(), null));
            slotToButton.put(slots[i], i);
        }
    }

    @Override
    void onClick(Player p, int slot, ClickType click) {
        if (slot == prevSlot) { page--; forms.show(p, this); return; }
        if (slot == nextSlot) { page++; forms.show(p, this); return; }
        Integer idx = slotToButton.get(slot);
        if (idx == null) return;
        forms.plugin().settings().playSound(p, "click");
        form.buttons().get(idx).action().run();
        // Like a Bedrock form: if the action didn't open another menu, this one closes.
        if (forms.isOpen(p, this)) forms.closeQuietly(p);
    }

    @Override
    void onClose(Player p) {
        form.onClose().run();
    }
}
