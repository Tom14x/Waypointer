package dev.waypointer.item;

import dev.waypointer.WaypointerPlugin;
import dev.waypointer.data.PlayerData;
import dev.waypointer.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * Creates and recognises the two plugin items. They are tagged in the PersistentDataContainer
 * ("waypointer:item" = "menu" | "panel"), so renaming / other materials don't matter.
 */
public final class MenuItems {

    public enum Kind { MENU, PANEL }

    private final WaypointerPlugin plugin;
    private final NamespacedKey key;
    /** Tag of items created while the plugin was still called "MPWaypoints" - recognised and replaced. */
    private static final NamespacedKey LEGACY_KEY = NamespacedKey.fromString("mpwaypoints:item");

    public MenuItems(WaypointerPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "item");
    }

    public Kind kind(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return null;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return null;
        String v = meta.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (v == null) v = meta.getPersistentDataContainer().get(LEGACY_KEY, PersistentDataType.STRING);
        if ("menu".equals(v)) return Kind.MENU;
        if ("panel".equals(v)) return Kind.PANEL;
        return null;
    }

    public boolean isMenu(ItemStack s) { return kind(s) == Kind.MENU; }
    public boolean isPanel(ItemStack s) { return kind(s) == Kind.PANEL; }
    public boolean isAny(ItemStack s) { return kind(s) != null; }

    public ItemStack create(Player p, Kind kind) {
        boolean menu = kind == Kind.MENU;
        Material mat = menu ? plugin.settings().menuItemMaterial() : plugin.settings().panelItemMaterial();
        int cmd = menu ? plugin.settings().menuItemModelData() : plugin.settings().panelItemModelData();
        String name = plugin.messages().get(p, menu ? "item.menu-name" : "item.panel-name");
        List<String> loreText = plugin.messages().list(p, menu ? "item.menu-lore" : "item.panel-lore");

        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Text.item(name));
        List<Component> lore = new ArrayList<>();
        for (String l : loreText) lore.add(Text.item(l));
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.values());
        meta.setEnchantmentGlintOverride(true); // enchanted look without an actual enchantment
        if (cmd != 0) applyModelData(meta, cmd);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, menu ? "menu" : "panel");
        stack.setItemMeta(meta);
        return stack;
    }

    @SuppressWarnings("deprecation")
    private static void applyModelData(ItemMeta meta, int cmd) {
        try {
            meta.setCustomModelData(cmd);
        } catch (Throwable ignored) {
            // removed in some future version -> just no custom model
        }
    }

    /**
     * Makes sure the player has exactly the items they should have:
     * one menu item (if always-restore, or first join) and one panel item if admin.
     * Removes duplicates, refreshes outdated items (name/material/language) in place.
     */
    public void ensure(Player p, boolean firstJoinCheck) {
        if (!p.isOnline() || p.isDead()) return;
        PlayerData data = plugin.store().player(p);
        boolean wantMenu = p.hasPermission("waypointer.use")
                && (plugin.settings().alwaysRestoreItem()
                    || (firstJoinCheck && !data.receivedItem() && plugin.settings().giveItemOnFirstJoin()));
        boolean wantPanel = plugin.isAdmin(p);

        int menuSlot = sync(p, Kind.MENU, wantMenu, plugin.settings().menuItemSlot(), data.menuItemSlot());
        if (menuSlot >= 0) {
            if (data.menuItemSlot() != menuSlot || !data.receivedItem()) {
                data.menuItemSlot(menuSlot);
                data.receivedItem(true);
                plugin.store().markDirty();
            }
        }
        int panelSlot = sync(p, Kind.PANEL, wantPanel, plugin.settings().panelItemSlot(), data.panelItemSlot());
        if (panelSlot >= 0 && data.panelItemSlot() != panelSlot) {
            data.panelItemSlot(panelSlot);   // remembered, so it comes back to the same place after death
            plugin.store().markDirty();
        }
    }

    /** Gives an item on request (chat command). @return false if inventory full. */
    public boolean giveMenu(Player p) {
        int slot = sync(p, Kind.MENU, true, plugin.settings().menuItemSlot(), plugin.store().player(p).menuItemSlot());
        if (slot >= 0) {
            plugin.store().player(p).menuItemSlot(slot);
            plugin.store().player(p).receivedItem(true);
            plugin.store().markDirty();
        }
        return slot >= 0;
    }

    public boolean hasMenu(Player p) {
        return findSlots(p.getInventory(), Kind.MENU).size() > 0 || isMenu(p.getItemOnCursor());
    }

    /**
     * @param want   whether the player should have the item (if false, only duplicates are removed
     *               for MENU; PANEL items are removed completely for non-admins)
     * @return slot of the item, -1 if none
     */
    private int sync(Player p, Kind kind, boolean want, int preferredSlot, int lastSlot) {
        PlayerInventory inv = p.getInventory();
        List<Integer> slots = findSlots(inv, kind);
        boolean onCursor = kind(p.getItemOnCursor()) == kind;

        if (kind == Kind.PANEL && !want) {
            for (int s : slots) inv.setItem(s, null);
            if (onCursor) p.setItemOnCursor(null);
            return -1;
        }
        // remove duplicates (keep first)
        for (int i = 1; i < slots.size(); i++) inv.setItem(slots.get(i), null);
        if (!slots.isEmpty() && onCursor) { p.setItemOnCursor(null); onCursor = false; }

        if (!slots.isEmpty()) {
            int s = slots.get(0);
            ItemStack fresh = create(p, kind);
            ItemStack cur = inv.getItem(s);
            if (cur == null || cur.getType() != fresh.getType() || !java.util.Objects.equals(cur.getItemMeta(), fresh.getItemMeta())) {
                inv.setItem(s, fresh); // refresh outdated look (config/language changed)
            }
            return s;
        }
        if (onCursor || !want) return -1;

        int target = -1;
        for (int candidate : new int[]{lastSlot, preferredSlot}) {
            if (candidate >= 0 && candidate < 36 && isEmpty(inv.getItem(candidate))) { target = candidate; break; }
        }
        if (target < 0) {
            for (int i = 0; i < 36; i++) if (isEmpty(inv.getItem(i))) { target = i; break; }
        }
        if (target < 0) return -1; // inventory full - retried by the periodic check
        inv.setItem(target, create(p, kind));
        return target;
    }

    private List<Integer> findSlots(PlayerInventory inv, Kind kind) {
        List<Integer> out = new ArrayList<>();
        ItemStack[] contents = inv.getContents(); // storage + armor + offhand (0-40)
        for (int i = 0; i < contents.length; i++) {
            if (kind(contents[i]) == kind) out.add(i);
        }
        return out;
    }

    private static boolean isEmpty(ItemStack s) {
        return s == null || s.getType().isAir();
    }
}
