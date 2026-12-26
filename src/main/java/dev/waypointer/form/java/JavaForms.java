package dev.waypointer.form.java;

import dev.waypointer.WaypointerPlugin;
import dev.waypointer.form.CustomForm;
import dev.waypointer.form.Form;
import dev.waypointer.form.ModalForm;
import dev.waypointer.form.SimpleForm;
import dev.waypointer.util.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Renders forms as chest GUIs for Java players and handles all GUI events and chat input. */
public final class JavaForms implements Listener {

    private record PendingInput(Consumer<String> onValue, Runnable onCancel, long expiresAt) {}

    private final WaypointerPlugin plugin;
    private final Map<UUID, GuiHolder> open = new ConcurrentHashMap<>();
    private final Map<UUID, PendingInput> inputs = new ConcurrentHashMap<>();

    public JavaForms(WaypointerPlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    WaypointerPlugin plugin() {
        return plugin;
    }

    public void open(Player p, Form form) {
        GuiHolder holder = switch (form) {
            case SimpleForm f -> new SimpleGui(this, f);
            case CustomForm f -> new CustomGui(this, f);
            case ModalForm f -> new ModalGui(this, f);
        };
        show(p, holder);
    }

    /** Opens (or re-renders) a GUI. Re-rendering the open GUI with the same size updates it in place. */
    void show(Player p, GuiHolder holder) {
        inputs.remove(p.getUniqueId());
        GuiHolder previous = open.get(p.getUniqueId());
        Inventory before = holder.inventory;
        holder.render(p);
        if (previous == holder && holder.inventory == before) return; // updated in place
        if (previous != null) previous.transitioning = true;
        holder.transitioning = true; // the close event of the old view fires synchronously
        open.put(p.getUniqueId(), holder);
        p.openInventory(holder.getInventory());
        holder.transitioning = false;
    }

    /** True if this GUI is still the one the player has open. */
    boolean isOpen(Player p, GuiHolder holder) {
        return open.get(p.getUniqueId()) == holder;
    }

    /**
     * Closes every open chest GUI (plugin disable): otherwise players could take the display items
     * out of a GUI whose listener is gone.
     */
    public void closeAll() {
        for (UUID id : new ArrayList<>(open.keySet())) {
            Player p = plugin.getServer().getPlayer(id);
            if (p != null) closeQuietly(p);
        }
        open.clear();
        inputs.clear();
    }

    /** Closes our GUI (if any) without firing its onClose callback. */
    public void closeQuietly(Player p) {
        GuiHolder holder = open.remove(p.getUniqueId());
        if (holder != null) {
            holder.transitioning = true;
            p.closeInventory();
        }
    }

    /** Closes the GUI and asks the player to type a value in chat. */
    void promptChat(Player p, String label, String current, Consumer<String> onValue, Runnable onCancel) {
        closeQuietly(p);
        plugin.messages().send(p, "java-gui.input-prompt", "label", label);
        if (current != null && !current.isEmpty()) {
            plugin.messages().send(p, "java-gui.input-current", "value", current);
        }
        inputs.put(p.getUniqueId(), new PendingInput(onValue, onCancel, System.currentTimeMillis() + 120_000));
    }

    // ------------------------------------------------------------------ events

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        PendingInput pending = inputs.remove(e.getPlayer().getUniqueId());
        if (pending == null || System.currentTimeMillis() > pending.expiresAt()) return; // expired: normal chat
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (text.equalsIgnoreCase("cancel") || text.equalsIgnoreCase("abbrechen")) {
                pending.onCancel().run();
            } else {
                pending.onValue().accept(text);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getInventory();
        if (!(top.getHolder(false) instanceof GuiHolder holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != top) return;
        int slot = e.getSlot();
        ClickType click = e.getClick();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (open.get(p.getUniqueId()) == holder) holder.onClick(p, slot, click);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder(false) instanceof GuiHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder(false) instanceof GuiHolder holder)) return;
        if (!(e.getPlayer() instanceof Player p)) return;
        if (holder.transitioning) return;
        open.remove(p.getUniqueId(), holder);
        holder.transitioning = true;
        plugin.getServer().getScheduler().runTask(plugin, () -> holder.onClose(p));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        GuiHolder holder = open.remove(e.getPlayer().getUniqueId());
        if (holder != null) holder.transitioning = true;
        inputs.remove(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ item helpers

    static ItemStack item(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material == null ? Material.PAPER : material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.item(name == null || name.isEmpty() ? " " : name));
            if (lore != null && !lore.isEmpty()) {
                List<net.kyori.adventure.text.Component> l = new ArrayList<>(lore.size());
                for (String s : lore) l.add(Text.item(s));
                meta.lore(l);
            }
            meta.addItemFlags(ItemFlag.values());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    /** Splits a (multi-line) button text into name + wrapped lore. */
    static ItemStack textItem(Material material, String text, List<String> extraLore) {
        List<String> lines = Text.wrap(text, 40);
        String name = lines.isEmpty() ? " " : lines.get(0);
        List<String> lore = new ArrayList<>(lines.size() > 1 ? lines.subList(1, lines.size()) : List.of());
        if (extraLore != null) lore.addAll(extraLore);
        return item(material, name, lore);
    }

    static int rowsFor(int slotsNeeded) {
        return Math.max(1, Math.min(6, (slotsNeeded + 8) / 9));
    }
}
