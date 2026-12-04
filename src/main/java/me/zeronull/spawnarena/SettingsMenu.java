package me.zeronull.spawnarena;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

/**
 * /arenasettings (also from clicking the warning on joining a queue): each player's own arena settings, one item each,
 * clicked to switch on or off. All are kept with the player.
 * <ul>
 *   <li>the warning about lost inventories, shown on joining a queue;</li>
 *   <li>other players' win announcements in chat (as /arenawins, passed on through the proxy);</li>
 *   <li>arena alert sounds: the countdown, a bot match starting, a free-for-all kill, a sumo arena shrinking (not the
 *   game's own sounds, such as hits);</li>
 *   <li>duel requests from other players (as /arenaduel toggle).</li>
 * </ul>
 */
public final class SettingsMenu implements InventoryHolder {
    private static final NamespacedKey HIDE_QUEUE_WARNING = new NamespacedKey(SpawnArena.INSTANCE, "hide_queue_warning");
    private static final NamespacedKey MUTE_SOUNDS = new NamespacedKey(SpawnArena.INSTANCE, "mute_arena_sounds");
    private static final int SLOT_WARNING = 10, SLOT_WINS = 12, SLOT_SOUNDS = 14, SLOT_DUELS = 16, SLOT_CLOSE = 22;

    private final Inventory inventory;

    private SettingsMenu(final Player viewer) {
        this.inventory = Bukkit.createInventory(this, 27, mm("<dark_gray>Arena Settings"));
        final ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < this.inventory.getSize(); i++)
            this.inventory.setItem(i, filler);
        this.inventory.setItem(SLOT_CLOSE, item(Material.BARRIER, "<red>Close", List.of()));
        this.fill(viewer);
    }

    private void fill(final Player viewer) {
        this.inventory.setItem(SLOT_WARNING, toggle(Material.PAPER, "Queue Warning", wantsQueueWarning(viewer),
                List.of("<gray>The warning about lost", "<gray>inventories when you", "<gray>join a queue.")));
        this.inventory.setItem(SLOT_WINS, toggle(Material.GOLD_INGOT, "Win Messages", WinMessagePrefs.wantsWinMessages(viewer),
                List.of("<gray>Other players' arena wins", "<gray>in chat. Your own, and", "<gray>those near an arena,", "<gray>always show.")));
        this.inventory.setItem(SLOT_SOUNDS, toggle(Material.NOTE_BLOCK, "Arena Sounds", wantsSounds(viewer),
                List.of("<gray>The countdown, a bot", "<gray>match starting, a kill in", "<gray>a free-for-all, a sumo", "<gray>arena shrinking.")));
        this.inventory.setItem(SLOT_DUELS, toggle(Material.IRON_SWORD, "Duel Requests", DuelManager.acceptsRequests(viewer),
                List.of("<gray>Other players challenging", "<gray>you with /arenaduel.")));
    }

    public static void open(final Player player) {
        Threads.entity(player, () -> player.openInventory(new SettingsMenu(player).getInventory()));
    }

    @Override
    public @NotNull Inventory getInventory() {
        return this.inventory;
    }

    // ── The settings ──

    /** Whether they're shown the lost-inventory warning on joining a queue. */
    public static boolean wantsQueueWarning(final Player player) {
        return !player.getPersistentDataContainer().has(HIDE_QUEUE_WARNING, PersistentDataType.BYTE);
    }

    /** Whether they hear the arena's alert sounds (see {@link #cue}). */
    public static boolean wantsSounds(final Player player) {
        return !player.getPersistentDataContainer().has(MUTE_SOUNDS, PersistentDataType.BYTE);
    }

    /** An arena alert sound, to this player alone, unless they've turned them off. */
    public static void cue(final Player player, final Sound sound, final float volume, final float pitch) {
        if (wantsSounds(player))
            player.playSound(player.getLocation(), sound, volume, pitch);
    }

    private static void flip(final Player player, final NamespacedKey key) {
        if (player.getPersistentDataContainer().has(key, PersistentDataType.BYTE))
            player.getPersistentDataContainer().remove(key);
        else
            player.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
    }

    // ── Items ──

    private static ItemStack toggle(final Material material, final String name, final boolean on, final List<String> about) {
        final List<String> lore = new ArrayList<>(about);
        lore.add("");
        lore.add(on ? "<gray>Now: <green><bold>ON" : "<gray>Now: <red><bold>OFF");
        lore.add(on ? "<yellow>Click to turn off" : "<yellow>Click to turn on");
        final ItemStack item = item(material, (on ? "<green>" : "<red>") + "<bold>" + name, lore);
        if (on) {
            final ItemMeta meta = item.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack item(final Material material, final String name, final List<String> lore) {
        final ItemStack item = new ItemStack(material);
        final ItemMeta meta = item.getItemMeta();
        meta.displayName(mm(name));
        final List<Component> lines = new ArrayList<>();
        for (final String line : lore)
            lines.add(mm(line));
        meta.lore(lines);
        meta.setAttributeModifiers(com.google.common.collect.ImmutableMultimap.of());
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        QueueMenu.markButton(meta);
        item.setItemMeta(meta);
        return item;
    }

    private static Component mm(final String text) {
        return MiniMessage.miniMessage().deserialize(text).decoration(TextDecoration.ITALIC, false);
    }

    /** Clicks in the menu: nothing can be taken out; a setting is switched, Close closes. */
    public static final class Clicks implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST)
        public void onClick(final InventoryClickEvent e) {
            if (!(e.getView().getTopInventory().getHolder() instanceof SettingsMenu menu))
                return;
            e.setCancelled(true);
            if (!(e.getWhoClicked() instanceof Player player) || e.getClickedInventory() != e.getView().getTopInventory())
                return;
            switch (e.getSlot()) {
                case SLOT_WARNING -> flip(player, HIDE_QUEUE_WARNING);
                case SLOT_WINS -> {
                    WinMessagePrefs.toggle(player);
                    ProxyBridge.sendPreference(player); // (network-wide too, as /arenawins)
                }
                case SLOT_SOUNDS -> flip(player, MUTE_SOUNDS);
                case SLOT_DUELS -> DuelManager.toggleRequests(player);
                case SLOT_CLOSE -> {
                    Threads.entityLater(player, player::closeInventory, 1L);
                    return;
                }
                default -> {
                    return;
                }
            }
            menu.fill(player);
            if (e.getSlot() == SLOT_SOUNDS)
                cue(player, Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.6f); // (heard only when just turned on)
            else
                player.playSound(player, Sound.UI_BUTTON_CLICK, 0.5f, 1f);
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onDrag(final InventoryDragEvent e) {
            if (e.getView().getTopInventory().getHolder() instanceof SettingsMenu)
                e.setCancelled(true);
        }
    }
}
