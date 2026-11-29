package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PlayerManager;
import org.Cry_Legende.sHDisplayEnhanced.model.Collection;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Liste des séries : une icône par série, rangées par 'ordre' et centrées (gui.par-ligne par ligne), la collection du
 * joueur en haut. Le menu prend 5 ou 6 lignes selon le nombre de séries, pour que les icônes tombent au milieu.
 */
public class CollectionsListGUI extends AbstractGUI {

    private final SHDisplayEnhanced plugin;
    private final PlayerManager playerManager;
    private final ConfigManager configManager;

    public CollectionsListGUI(Player player, SHDisplayEnhanced plugin) {
        super(player, Layout.centredSize(Math.max(1, plugin.getCollectionManager().getAllCollections().size()), perRow()),
            plugin.getConfigManager().text("gui.titles.series", "&8&lDécorations &8| Séries"));
        this.plugin = plugin;
        this.playerManager = plugin.getPlayerManager();
        this.configManager = plugin.getConfigManager();
    }

    @Override
    protected void build() {
        actions.clear();
        FileConfiguration config = plugin.getConfig();
        int size = inventory.getSize();

        int statsSlot = config.getInt("gui.series_list.stats_item_slot", 4);
        if (statsSlot >= 0 && statsSlot < size) {
            inventory.setItem(statsSlot, MainMenuGUI.statsItem(player, plugin, MainMenuGUI.values(player, plugin)));
        }
        back(() -> new MainMenuGUI(player, plugin).open(true));

        List<Collection> ordered = new ArrayList<>(plugin.getCollectionManager().getAllCollections().values());
        ordered.sort(Comparator.comparingInt(Collection::getOrder).thenComparing(Collection::getId));
        if (ordered.isEmpty()) {
            inventory.setItem(Layout.centred(1, size, perRow()).get(0), configManager.getNoCollectionsItem());
            frame();
            return;
        }

        String progressFormat = config.getString("gui.series_list.progress", "%done% / %total%");
        List<String> clickLore = config.getStringList("gui.series_list.click_lore");
        boolean glintDone = config.getBoolean("gui.series_list.glint_done", true);
        List<Integer> cells = Layout.centred(ordered.size(), size, perRow());
        for (int i = 0; i < ordered.size() && i < cells.size(); i++) {
            Collection collection = ordered.get(i);
            ItemStack displayItem = collection.getMenuItem().clone();
            ItemMeta meta = displayItem.getItemMeta();

            int totalItems = collection.getCollectionItems().size();
            long completedItems = playerManager.getCompletedCount(player.getUniqueId(), collection.getId());
            boolean isCompleted = playerManager.hasCompletedCollection(player.getUniqueId(), collection);
            String progress = progressFormat.replace("%done%", String.valueOf(completedItems)).replace("%total%", String.valueOf(totalItems));
            String completedText = isCompleted
                ? configManager.text("gui.collection_status.done", "&a✔ Série terminée")
                : configManager.text("gui.collection_status.in_progress", "&7Série en cours");

            if (meta != null) {
                List<String> lore = new ArrayList<>();
                if (meta.hasLore()) {
                    for (String line : meta.getLore()) {
                        if (line.contains("%shde_completed_this_collection%") && completedText.isEmpty()) continue;
                        lore.add(ChatColor.translateAlternateColorCodes('&', line
                            .replace("%shde_progress_this_collection%", progress)
                            .replace("%shde_completed_this_collection%", completedText)));
                    }
                }
                clickLore.forEach(line -> lore.add(ChatColor.translateAlternateColorCodes('&', line)));
                meta.setLore(ConfigManager.withoutDoubleBlanks(lore));
                if (isCompleted && glintDone) {
                    meta.setEnchantmentGlintOverride(true);
                }
                displayItem.setItemMeta(meta);
            }
            int slot = cells.get(i);
            inventory.setItem(slot, displayItem);
            actions.put(slot, event -> new SingleCollectionGUI(player, collection, plugin).open(true));
        }
        frame();
    }
}
