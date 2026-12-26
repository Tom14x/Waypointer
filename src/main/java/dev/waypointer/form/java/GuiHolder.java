package dev.waypointer.form.java;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Base of all chest GUIs. Identified via the inventory holder, so no InventoryView API is needed. */
public abstract class GuiHolder implements InventoryHolder {

    protected Inventory inventory;
    /** Set when the GUI is closed on purpose (opening another GUI / chat input) - then onClose is not fired. */
    boolean transitioning;

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /** Builds (or rebuilds) the inventory contents. */
    abstract void render(Player p);

    abstract void onClick(Player p, int slot, ClickType click);

    /** Player closed the GUI (ESC). */
    abstract void onClose(Player p);
}
