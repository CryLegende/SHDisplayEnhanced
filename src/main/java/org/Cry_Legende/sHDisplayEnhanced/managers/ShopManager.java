package org.Cry_Legende.sHDisplayEnhanced.managers;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.model.CollectionItem;
import org.Cry_Legende.sHDisplayEnhanced.model.SellableItem;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ShopManager {

    private final SHDisplayEnhanced plugin;
    private volatile Map<String, SellableItem> sellableItems = new HashMap<>();

    public ShopManager(SHDisplayEnhanced plugin) {
        this.plugin = plugin;
    }

    public void loadShopItems() {
        Map<String, SellableItem> loaded = new HashMap<>();
        File shopFile = new File(plugin.getDataFolder(), "shop.yml");
        if (!shopFile.exists()) {
            plugin.saveResource("shop.yml", false);
        }

        FileConfiguration shopConfig = YamlConfiguration.loadConfiguration(shopFile);
        ConfigurationSection mainSection = shopConfig.getConfigurationSection("sellable_items");
        if (mainSection == null) {
            plugin.getLogger().info("Aucune section 'sellable_items' trouvée dans shop.yml. La boutique de vente sera vide.");
            sellableItems = loaded;
            return;
        }

        java.util.List<String> paused = new java.util.ArrayList<>();
        for (String catalogueId : mainSection.getKeys(false)) {
            ConfigurationSection catalogueSection = mainSection.getConfigurationSection(catalogueId);
            if (catalogueSection == null) continue;

            if (plugin.getCollectionManager().getCollection(catalogueId) == null && plugin.getCollectionManager().isParked(catalogueId)) {
                // Série d'événement rangée dans un sous-dossier de collections/ : en pause, ses objets attendent son retour
                paused.add(catalogueId);
                continue;
            }
            if (plugin.getCollectionManager().getCollection(catalogueId) == null) {
                // Une seule ligne par série absente (au lieu d'une par objet) avec la cause probable
                plugin.getLogger().warning("La série '" + catalogueId + "' n'est pas chargée : ses " + catalogueSection.getKeys(false).size()
                    + " objet(s) vendable(s) de shop.yml sont ignorés. Seuls les fichiers placés directement dans collections/ sont lus (pas ceux des sous-dossiers), avec un 'collection_id' identique.");
                continue;
            }

            for (String itemId : catalogueSection.getKeys(false)) {
                String fullId = catalogueId + "." + itemId;
                ConfigurationSection itemSection = catalogueSection.getConfigurationSection(itemId);
                if (itemSection == null) continue;

                CollectionItem linkedItem = plugin.getCollectionManager().findCollectionItem(fullId);
                if (linkedItem == null) {
                    plugin.getLogger().warning("L'objet vendable '" + fullId + "' dans shop.yml ne correspond à aucune décoration existante ! Il sera ignoré.");
                    continue;
                }

                // --- MODIFICATION ICI ---
                List<String> commands = itemSection.getStringList("commands");
                List<String> sellPriceLore = itemSection.getStringList("sell_price_lore");
                loaded.put(fullId, new SellableItem(fullId, linkedItem, commands, sellPriceLore));
                // --- FIN DE LA MODIFICATION ---
            }
        }
        sellableItems = loaded;
        plugin.getLogger().info(sellableItems.size() + " décoration(s) vendable(s) chargée(s) depuis shop.yml"
            + (paused.isEmpty() ? "." : " (séries en pause : " + String.join(", ", paused) + ")."));
    }

    public Map<String, SellableItem> getSellableItems() {
        return Collections.unmodifiableMap(sellableItems);
    }
}