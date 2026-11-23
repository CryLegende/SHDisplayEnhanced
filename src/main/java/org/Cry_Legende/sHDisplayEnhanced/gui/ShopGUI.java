package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager;
import org.Cry_Legende.sHDisplayEnhanced.model.Collection;
import org.Cry_Legende.sHDisplayEnhanced.model.CollectionItem;
import org.Cry_Legende.sHDisplayEnhanced.model.SellableItem;
import org.Cry_Legende.sHDisplayEnhanced.utils.ItemUtils;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Vente des doubles : chaque décoration enregistrée dont le joueur a une copie, triées par série puis par rang, sur
 * plusieurs pages. À partir de vente.confirmation-a-partir-du-rang, un second clic confirme la vente.
 */
public class ShopGUI extends AbstractGUI {

    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
    private static final long CONFIRM_MILLIS = 5000;

    private final SHDisplayEnhanced plugin;
    private int page;
    private String pendingId;
    private long pendingUntil;

    public ShopGUI(Player player, SHDisplayEnhanced plugin) {
        super(player, 54, plugin.getConfigManager().text("gui.titles.shop", "&8&lDécorations &8| Vente"));
        this.plugin = plugin;
    }

    @Override
    protected void build() {
        actions.clear();
        ConfigManager cfg = plugin.getConfigManager();

        ItemStack filler = cfg.getFillerItem();
        for (int i = 0; i < inventory.getSize(); i++) {
            if (i < 9 || i > inventory.getSize() - 10 || i % 9 == 0 || (i + 1) % 9 == 0) {
                inventory.setItem(i, filler);
            }
        }
        inventory.setItem(4, cfg.getShopInfoItem());

        List<SellableItem> sellable = sellable();
        int pages = Math.max(1, (sellable.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.min(page, pages - 1);
        for (int i = 0; i < SLOTS.length; i++) {
            int index = page * SLOTS.length + i;
            if (index >= sellable.size()) break;
            SellableItem item = sellable.get(index);
            int slot = SLOTS[i];
            inventory.setItem(slot, display(item));
            actions.put(slot, e -> sell(item));
        }

        Map<String, String> values = new HashMap<>();
        values.put("%page%", String.valueOf(page + 1));
        values.put("%pages%", String.valueOf(pages));
        if (page > 0) {
            inventory.setItem(48, cfg.item("gui.shop_previous", values));
            actions.put(48, e -> {
                cfg.play(player, "clic", cfg.getClickSound());
                page--;
                refresh();
            });
        }
        if (page < pages - 1) {
            inventory.setItem(50, cfg.item("gui.shop_next", values));
            actions.put(50, e -> {
                cfg.play(player, "clic", cfg.getClickSound());
                page++;
                refresh();
            });
        }

        inventory.setItem(49, cfg.getBackButton());
        actions.put(49, e -> {
            cfg.play(player, "clic", cfg.getClickSound());
            new MainMenuGUI(player, plugin).open();
        });
    }

    /** Décorations enregistrées dont le joueur a une copie, par ordre des séries, puis du rang, puis du nom. */
    private List<SellableItem> sellable() {
        List<SellableItem> list = new ArrayList<>();
        for (SellableItem item : plugin.getShopManager().getSellableItems().values()) {
            CollectionItem decoration = item.getCollectionItem();
            if (plugin.getPlayerManager().hasCompleted(player.getUniqueId(), decoration.getCollectionId(), decoration.getId())
                && contains(decoration)) {
                list.add(item);
            }
        }
        Map<String, Collection> collections = plugin.getCollectionManager().getAllCollections();
        list.sort(Comparator
            .comparingInt((SellableItem s) -> order(collections.get(s.getCollectionItem().getCollectionId())))
            .thenComparing(s -> s.getCollectionItem().getCollectionId())
            .thenComparingInt(s -> s.getCollectionItem().getRank())
            .thenComparing(s -> ChatColor.stripColor(s.getCollectionItem().getDisplayName())));
        return list;
    }

    private static int order(Collection collection) {
        return collection == null ? Integer.MAX_VALUE : collection.getOrder();
    }

    private boolean pending(SellableItem item) {
        return item.getCollectionItem().getFullId().equals(pendingId) && System.currentTimeMillis() < pendingUntil;
    }

    private ItemStack display(SellableItem item) {
        ItemStack display = item.getDisplayItem();
        if (!pending(item)) return display;
        ItemMeta meta = display.getItemMeta();
        if (meta == null) return display;
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        // la ligne d'action devient la demande de confirmation
        if (!lore.isEmpty()) lore.remove(lore.size() - 1);
        lore.add(plugin.getConfigManager().text("gui.shop_confirm", "&8&o(( &6&oCliquez encore pour confirmer la vente &8&o))"));
        meta.setLore(lore);
        meta.setEnchantmentGlintOverride(true);
        display.setItemMeta(meta);
        return display;
    }

    private void sell(SellableItem item) {
        ConfigManager cfg = plugin.getConfigManager();
        CollectionItem decoration = item.getCollectionItem();
        int confirmFrom = plugin.getConfig().getInt("vente.confirmation-a-partir-du-rang", 4);
        if (decoration.getRank() >= confirmFrom && !pending(item)) {
            pendingId = decoration.getFullId();
            pendingUntil = System.currentTimeMillis() + CONFIRM_MILLIS;
            cfg.play(player, "clic", cfg.getClickSound());
            refresh();
            return;
        }
        pendingId = null;
        if (remove(decoration)) {
            item.executeSellCommands(player);
            cfg.play(player, "vente", Sound.ENTITY_VILLAGER_TRADE);
        } else {
            cfg.play(player, "refus", Sound.ENTITY_VILLAGER_NO);
            player.sendMessage(plugin.message("sell_item_missing"));
        }
        refresh();
    }

    private boolean contains(CollectionItem decoration) {
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (ItemUtils.matches(item, decoration, plugin.getConfigManager().getIdentifierKey())) {
                return true;
            }
        }
        return false;
    }

    private boolean remove(CollectionItem decoration) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (ItemUtils.matches(contents[slot], decoration, plugin.getConfigManager().getIdentifierKey())) {
                ItemStack stack = contents[slot];
                stack.setAmount(stack.getAmount() - 1);
                player.getInventory().setItem(slot, stack.getAmount() <= 0 ? null : stack);
                return true;
            }
        }
        return false;
    }

    private void refresh() {
        inventory.clear();
        build();
    }
}
