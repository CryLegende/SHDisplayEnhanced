package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PalierManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PlayerManager;
import org.Cry_Legende.sHDisplayEnhanced.network.NetworkDisplay;
import org.Cry_Legende.sHDisplayEnhanced.model.Collection;
import org.Cry_Legende.sHDisplayEnhanced.model.CollectionItem;
import org.Cry_Legende.sHDisplayEnhanced.utils.ItemUtils;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class SingleCollectionGUI extends AbstractGUI {

    private final Collection collection;
    private final SHDisplayEnhanced plugin;
    private final PlayerManager playerManager;
    private final ConfigManager configManager;
    /** Case dont l'enregistrement sans curseur attend un second clic, et jusqu'à quand. */
    private int pendingSlot = -1;
    private long pendingUntil;

    public SingleCollectionGUI(Player player, Collection collection, SHDisplayEnhanced plugin) {
        super(player, collection.getGuiSize(), collection.getGuiTitle());
        this.collection = collection;
        this.plugin = plugin;
        this.playerManager = plugin.getPlayerManager();
        this.configManager = plugin.getConfigManager();
    }

    @Override
    protected void build() {
        actions.clear();

        ItemStack filler = configManager.getFillerItem();
        for (int i = 0; i < collection.getGuiSize(); i++) {
            if (i < 9 || i > collection.getGuiSize() - 10 || i % 9 == 0 || (i + 1) % 9 == 0) {
                inventory.setItem(i, filler);
            }
        }

        for (Map.Entry<Integer, ItemStack> entry : collection.getDecorativeItems().entrySet()) {
            inventory.setItem(entry.getKey(), entry.getValue());
        }

        for (CollectionItem collectionItem : collection.getCollectionItems().values()) {
            if (playerManager.hasCompleted(player.getUniqueId(), collection.getId(), collectionItem.getId())) {
                addUnlockedItem(collectionItem);
            } else {
                addLockedItem(collectionItem);
            }
        }

        if (collection.getRewardDisplayLore() != null && !collection.getRewardDisplayLore().isEmpty()) {
            ItemStack rewardInfo = configManager.getRewardInfoItem();
            ItemMeta meta = rewardInfo.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                collection.getRewardDisplayLore().forEach(line -> lore.add(ChatColor.translateAlternateColorCodes('&', "&7- " + line)));
                meta.setLore(lore);
                rewardInfo.setItemMeta(meta);
            }
            inventory.setItem(4, rewardInfo);
        }

        inventory.setItem(49, configManager.getBackButton());
        actions.put(49, (event) -> {
            configManager.play(player, "clic", configManager.getClickSound());
            new CollectionsListGUI(player, plugin).open();
        });
    }

    private void addUnlockedItem(CollectionItem collectionItem) {
        ItemStack unlockedDisplay = collectionItem.getItemStack().clone();
        ItemMeta meta = unlockedDisplay.getItemMeta();
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        long completionDate = playerManager.getCompletionDate(player.getUniqueId(), collection.getId(), collectionItem.getId());
        String formattedDate = new SimpleDateFormat("dd/MM/yyyy").format(new Date(completionDate));
        for (String line : configManager.getUnlockedLore()) {
            lore.add(ChatColor.translateAlternateColorCodes('&', line.replace("%date%", formattedDate)));
        }
        meta.setLore(lore);
        unlockedDisplay.setItemMeta(meta);
        inventory.setItem(collectionItem.getSlot(), unlockedDisplay);
    }

    private void addLockedItem(CollectionItem collectionItem) {
        ItemStack lockedDisplay = configManager.getLockedItem().clone();
        ItemMeta meta = lockedDisplay.getItemMeta();
        String requiredItemName = collectionItem.getDisplayName();
        int heldSlot = heldSlot(collectionItem);
        boolean pending = heldSlot >= 0 && pendingSlot == collectionItem.getSlot() && System.currentTimeMillis() < pendingUntil;
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', configManager.getLockedItemName().replace("%item_name%", requiredItemName)));
        List<String> lore = new ArrayList<>();
        for (String line : configManager.getLockedItemLore()) {
            if (line.contains("%item_sources%")) {
                // d'où vient la décoration : lignes de la série (sources:) ou du rang (gui.collection.sources.<rang>)
                for (String source : sources(collectionItem)) {
                    lore.add(ChatColor.translateAlternateColorCodes('&', line.replace("%item_sources%", source)));
                }
                continue;
            }
            lore.add(ChatColor.translateAlternateColorCodes('&', line.replace("%item_name%", requiredItemName)));
        }
        if (heldSlot >= 0) {
            List<String> extra = plugin.getConfig().getStringList(pending ? "gui.collection.held_confirm_lore" : "gui.collection.held_lore");
            extra.forEach(line -> lore.add(ChatColor.translateAlternateColorCodes('&', line)));
            meta.setEnchantmentGlintOverride(true);
        }
        meta.setLore(lore);
        lockedDisplay.setItemMeta(meta);
        inventory.setItem(collectionItem.getSlot(), lockedDisplay);

        actions.put(collectionItem.getSlot(), (event) -> {
            // Avec SHNetwork, les décorations du joueur viennent de la base : avant leur lecture, rien ne s'enregistre
            NetworkDisplay network = plugin.getNetwork();
            if (network != null && !network.isLoaded(player.getUniqueId())) {
                configManager.play(player, "refus", Sound.ENTITY_VILLAGER_NO);
                player.sendMessage(plugin.message("data_loading"));
                return;
            }

            ItemStack cursorItem = event.getCursor();
            if (cursorItem != null && cursorItem.getType() != Material.AIR) {
                if (ItemUtils.matches(cursorItem, collectionItem, configManager.getIdentifierKey())) {
                    completeItem(collectionItem, cursorItem);
                } else {
                    configManager.play(player, "refus", Sound.ENTITY_VILLAGER_NO);
                    player.sendMessage(plugin.message("wrong_item").replace("%item%", requiredItemName));
                }
                return;
            }

            // Curseur vide : la copie de l'inventaire s'enregistre au second clic
            int slot = heldSlot(collectionItem);
            if (slot < 0) {
                configManager.play(player, "refus", Sound.ENTITY_VILLAGER_NO);
                player.sendMessage(plugin.message("cursor_item_required").replace("%item%", requiredItemName));
                return;
            }
            if (pendingSlot != collectionItem.getSlot() || System.currentTimeMillis() >= pendingUntil) {
                pendingSlot = collectionItem.getSlot();
                pendingUntil = System.currentTimeMillis() + 5000;
                configManager.play(player, "clic", configManager.getClickSound());
                refresh();
                return;
            }
            pendingSlot = -1;
            completeItem(collectionItem, player.getInventory().getItem(slot));
            // la case vidée ou diminuée est renvoyée au joueur
            ItemStack left = player.getInventory().getItem(slot);
            player.getInventory().setItem(slot, left == null || left.getAmount() <= 0 ? null : left);
        });
    }

    /** Case de l'inventaire du joueur qui porte cette décoration, ou -1. */
    private int heldSlot(CollectionItem decoration) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length; i++) {
            if (ItemUtils.matches(contents[i], decoration, configManager.getIdentifierKey())) return i;
        }
        return -1;
    }

    private List<String> sources(CollectionItem decoration) {
        if (!collection.getSources().isEmpty()) return collection.getSources();
        return plugin.getConfig().getStringList("gui.collection.sources." + decoration.getRank());
    }

    private void completeItem(CollectionItem collectionItem, ItemStack itemToConsume) {
        UUID uuid = player.getUniqueId();
        playerManager.setCompleted(uuid, collection.getId(), collectionItem.getId());

        // Retire la décoration enregistrée (curseur ou inventaire)
        itemToConsume.setAmount(itemToConsume.getAmount() - 1);

        refresh();

        int registered = playerManager.getRegisteredCount(uuid);
        PalierManager paliers = plugin.getPalierManager();
        // un palier atteint maintenant s'annonce lui-même (son et message), avec le suivant
        boolean reaching = paliers.isEnabled() && paliers.getPaliers().stream()
            .anyMatch(p -> p.count() <= registered && !playerManager.hasPalier(uuid, p.count()));
        if (!reaching) {
            configManager.play(player, "enregistrement", Sound.ENTITY_PLAYER_LEVELUP);
        }
        PalierManager.Palier next = paliers.isEnabled() && !reaching ? paliers.next(uuid, registered) : null;
        String message = next == null ? plugin.message("item_registered") : plugin.message("item_registered_next")
            .replace("%remaining%", configManager.count(next.count() - registered, "decoration"))
            .replace("%reward%", ChatColor.translateAlternateColorCodes('&', next.reward().isEmpty() ? "" : next.reward().get(0)))
            .replace("%palier%", String.valueOf(next.count()));
        player.sendMessage(message.replace("%item%", collectionItem.getDisplayName())
            .replace("%registered%", configManager.count(registered, "decoration_enregistree")));
        paliers.check(player);

        if (playerManager.hasCompletedCollection(uuid, collection)) {
            NetworkDisplay network = plugin.getNetwork();
            if (network != null) {
                // Avec SHNetwork, la base décide quel serveur donne la récompense, une seule fois
                network.completeSeries(player, collection);
            } else if (!playerManager.hasMark(uuid, PlayerManager.SERIES_PREFIX + collection.getId())) {
                // noté avant d'être donné : une décoration ajoutée plus tard à la série ne la redonne pas
                playerManager.recordMark(uuid, PlayerManager.SERIES_PREFIX + collection.getId());
                plugin.grantSeries(player, collection);
            }
        }
    }

    private void refresh() {
        // Sauvegarde la position du curseur car inventory.clear() peut l'affecter.
        ItemStack cursor = player.getItemOnCursor();
        inventory.clear();
        build();
        player.setItemOnCursor(cursor); // Restaure l'item sur le curseur
    }
}
