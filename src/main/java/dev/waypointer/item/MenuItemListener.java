package dev.waypointer.item;

import dev.waypointer.WaypointerPlugin;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps the locked menu item (and the admin Control Panel) in the inventory:
 * no dropping, no moving into containers / item frames / armor stands / crafting,
 * never dropped on death (works independent of keepInventory), restored on join/respawn.
 * Also opens the menus on use.
 */
public final class MenuItemListener implements Listener {

    private final WaypointerPlugin plugin;
    private final MenuItems items;
    private final Map<UUID, Long> lastUse = new ConcurrentHashMap<>();
    private final Set<UUID> restoreAfterDeath = ConcurrentHashMap.newKeySet();

    public MenuItemListener(WaypointerPlugin plugin, MenuItems items) {
        this.plugin = plugin;
        this.items = items;
    }

    /** Both plugin items are always protected: movable inside the own inventory, never removable. */
    private boolean protectedItem(Player p, ItemStack s) {
        return items.kind(s) != null;
    }

    private void later(Player p, boolean firstJoin) {
        plugin.getServer().getScheduler().runTask(plugin, () -> items.ensure(p, firstJoin));
    }

    // ------------------------------------------------------------------ use
    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack stack = e.getItem();
        MenuItems.Kind kind = items.kind(stack);
        if (kind == null) return;
        e.setCancelled(true);
        use(e.getPlayer(), kind);
    }

    private void use(Player p, MenuItems.Kind kind) {
        // fires for both hands and sometimes twice on Bedrock: debounce
        long now = System.currentTimeMillis();
        Long last = lastUse.get(p.getUniqueId());
        if (last != null && now - last < 350) return;
        lastUse.put(p.getUniqueId(), now);
        if (kind == MenuItems.Kind.MENU) {
            plugin.menus().openMain(p);
        } else if (plugin.isAdmin(p)) {
            plugin.menus().openControlPanel(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (items.isAny(e.getItemInHand())) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ drop / move
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrop(PlayerDropItemEvent e) {
        if (protectedItem(e.getPlayer(), e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        // never into the offhand (in both lock modes): there it could not be moved back
        if (protectedItem(e.getPlayer(), e.getMainHandItem()) || protectedItem(e.getPlayer(), e.getOffHandItem())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        ItemStack current = e.getCurrentItem();
        ItemStack cursor = e.getCursor();
        ItemStack hotbar = null;
        if (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) {
            hotbar = p.getInventory().getItem(e.getHotbarButton());
        } else if (e.getClick() == ClickType.SWAP_OFFHAND) {
            hotbar = p.getInventory().getItemInOffHand();
        }
        boolean curP = protectedItem(p, current), cursorP = protectedItem(p, cursor), hotbarP = protectedItem(p, hotbar);
        if (!curP && !cursorP && !hotbarP) return;

        // free movement inside the own storage slots (hotbar + inventory) only
        boolean clickedOwn = p.getInventory().equals(e.getClickedInventory());
        boolean storageSlot = clickedOwn && e.getSlot() >= 0 && e.getSlot() < 36;
        ClickType click = e.getClick();

        if ((curP && isBundle(cursor)) || (cursorP && isBundle(current))) { // no hiding it in a bundle
            e.setCancelled(true);
            return;
        }
        if (e.getClickedInventory() == null                       // click outside = drop
                || click == ClickType.DROP || click == ClickType.CONTROL_DROP
                || click == ClickType.CREATIVE
                || click == ClickType.SWAP_OFFHAND                // into the offhand
                || !storageSlot                                   // container, armor, offhand, crafting grid
                || (e.isShiftClick() && curP)) {                  // shift: into a container or an armor slot
            e.setCancelled(true);
        }
    }

    /** Bundles (all colours) by name, so it keeps working when new bundle items are added. */
    private static boolean isBundle(ItemStack s) {
        return s != null && s.getType().name().endsWith("BUNDLE");
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!protectedItem(p, e.getOldCursor())) return;
        int topSize = e.getInventory().getSize();
        boolean ownView = e.getInventory().getType() == InventoryType.CRAFTING;
        for (int raw : e.getRawSlots()) {
            // own view: 0-8 crafting/armor, 9-44 storage, 45 offhand; container view: < topSize = container
            boolean allowed = ownView ? (raw >= 9 && raw <= 44) : (raw >= topSize && raw < topSize + 36);
            if (!allowed) { e.setCancelled(true); return; }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack s : e.getInventory().getMatrix()) {
            if (items.isAny(s)) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityInteract(PlayerInteractEntityEvent e) {
        ItemStack hand = e.getHand() == EquipmentSlot.OFF_HAND
                ? e.getPlayer().getInventory().getItemInOffHand()
                : e.getPlayer().getInventory().getItemInMainHand();
        MenuItems.Kind kind = items.kind(hand);
        if (kind != null) {
            e.setCancelled(true); // item frames, allays, etc.
            use(e.getPlayer(), kind);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (items.isAny(e.getPlayerItem())) e.setCancelled(true);
    }

    /** Last line of defence (creative mode, plugins, full inventory on close): the item never exists as entity. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent e) {
        Item entity = e.getEntity();
        MenuItems.Kind kind = items.kind(entity.getItemStack());
        if (kind == null) return;
        e.setCancelled(true);
        for (Player p : plugin.getServer().getOnlinePlayers()) later(p, false);
    }

    /** Removes plugin items that ended up in a container (e.g. via creative inventory). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onCloseContainer(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        Inventory top = e.getInventory();
        if (top.getType() == InventoryType.CRAFTING || top.getType() == InventoryType.CREATIVE) {
            later(p, false);
            return;
        }
        if (top.getHolder(false) instanceof dev.waypointer.form.java.GuiHolder) return;
        ItemStack[] contents = top.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (protectedItem(p, contents[i])) top.setItem(i, null);
        }
        later(p, false);
    }

    // ------------------------------------------------------------------ death / respawn / join
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        // remember the slots so both items come back to the same place
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length && i < 36; i++) {
            if (items.isMenu(contents[i])) plugin.store().player(p).menuItemSlot(i);
            else if (items.isPanel(contents[i])) plugin.store().player(p).panelItemSlot(i);
        }
        plugin.store().markDirty();
        boolean hadMenu = e.getDrops().removeIf(items::isMenu);
        e.getDrops().removeIf(items::isPanel);
        if (hadMenu && !e.getKeepInventory()) restoreAfterDeath.add(p.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        boolean restore = restoreAfterDeath.remove(p.getUniqueId());
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (restore && !items.hasMenu(p)) items.giveMenu(p);
            items.ensure(p, false);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        later(e.getPlayer(), true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent e) {
        later(e.getPlayer(), false);
    }
}
