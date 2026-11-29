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
 * plusieurs pages (gui.shop_size, gui.par-ligne par ligne). À partir de vente.confirmation-a-partir-du-rang, un second
 * clic confirme la vente.
 */
public class ShopGUI extends AbstractGUI {

    private final SHDisplayEnhanced plugin;
    private int page;
    private String pendingId;
    private long pendingUntil;

    public ShopGUI(Player player, SHDisplayEnhanced plugin) {
        super(player, Math.max(27, Math.min(54, plugin.getConfig().getInt("gui.shop_size", 45) / 9 * 9)),
            plugin.getConfigManager().text("gui.titles.shop", "&8&lDécorations &8| Vente"));
        this.plugin = plugin;
    }

    @Override
    protected void build() {
        actions.clear();
        ConfigManager cfg = plugin.getConfigManager();
        int size = inventory.getSize();

        int infoSlot = cfg.slot("gui.shop_info_item", 4);
        if (infoSlot >= 0 && infoSlot < size) {
            inventory.setItem(infoSlot, cfg.getShopInfoItem());
        }

        List<SellableItem> sellable = sellable();
        int perPage = Layout.capacity(size, perRow());
        int pages = Math.max(1, (sellable.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);
        List<SellableItem> shown = sellable.subList(Math.min(sellable.size(), page * perPage), Math.min(sellable.size(), (page + 1) * perPage));
        List<Integer> cells = Layout.centred(shown.size(), size, perRow());
        for (int i = 0; i < shown.size() && i < cells.size(); i++) {
            SellableItem item = shown.get(i);
            int slot = cells.get(i);
            inventory.setItem(slot, display(item));
            actions.put(slot, e -> sell(item));
        }

        back(() -> new MainMenuGUI(player, plugin).open(true));
        pageButtons(page, pages, delta -> {
            page += delta;
            refresh();
            cfg.play(player, "navigation", org.bukkit.Sound.ITEM_BOOK_PAGE_TURN);
        });
        frame();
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
            pendingUntil = System.currentTimeMillis() + confirmMillis();
            cfg.play(player, "clic", cfg.getClickSound());
            refresh();
            return;
        }
        pendingId = null;
        if (remove(decoration)) {
            item.executeSellCommands(player);
            cfg.play(player, "vente", Sound.ENTITY_EXPERIENCE_ORB_PICKUP);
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
