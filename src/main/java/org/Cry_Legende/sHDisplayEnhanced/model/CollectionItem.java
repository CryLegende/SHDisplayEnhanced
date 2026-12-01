package org.Cry_Legende.sHDisplayEnhanced.model;

import org.Cry_Legende.sHDisplayEnhanced.NomsJeu;
import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.stream.Collectors;

/**
 * Représente un item spécifique requis pour une collection.
 */
public class CollectionItem {

    private final String id;
    private final String collectionId;
    private final int slot;
    private final ItemStack item;
    /** Identifiant que porte l'objet de la décoration (clé objets.cle-identifiant), ou null : reconnue à son nom et sa description. */
    private final String bdc;
    /** Rang de la décoration (nombre d'étoiles) : clé 'rang', sinon les ✯ de son nom. */
    private final int rank;

    public CollectionItem(String id, String collectionId, ConfigurationSection config) {
        this.id = id;
        this.collectionId = collectionId;
        this.slot = config.getInt("slot");
        this.item = createItemFromConfig(config.getConfigurationSection("item"));
        String bdcId = config.getString("bdc");
        this.bdc = bdcId == null || bdcId.isBlank() ? null : bdcId.trim();
        this.rank = config.isInt("rang") ? config.getInt("rang") : countStars(config.getString("item.name", ""));
    }

    private static int countStars(String name) {
        int stars = 0;
        for (int i = 0; i < name.length(); i++) {
            if (name.charAt(i) == '✯') stars++;
        }
        return stars;
    }

    private ItemStack createItemFromConfig(ConfigurationSection itemConfig) {
        if (itemConfig == null) {
            // Log une erreur ou retourne un item par défaut pour éviter les crashes
            return new ItemStack(Material.STONE, 1);
        }

        Material material = Material.matchMaterial(itemConfig.getString("material", "STONE"));
        if (material == null) {
            // Un matériau invalide ferait échouer le chargement de toutes les séries
            SHDisplayEnhanced.getInstance().getLogger().warning("Matériau invalide '" + itemConfig.getString("material") + "' pour la décoration '" + id + "' (" + itemConfig.getCurrentPath() + ").");
            material = Material.BARRIER;
        }
        ItemStack itemStack = new ItemStack(material, 1);
        ItemMeta meta = itemStack.getItemMeta();

        if (meta != null) {
            meta.setDisplayName("§r" + itemConfig.getString("name", "").replace('&', '§'));

            if (itemConfig.isList("lore")) {
                meta.setLore(itemConfig.getStringList("lore").stream()
                    .map(line -> "§r" + line.replace('&', '§'))
                    .collect(Collectors.toList()));
            }

            if (itemConfig.isConfigurationSection("enchantments")) {
                for (String enchantKey : itemConfig.getConfigurationSection("enchantments").getKeys(false)) {
                    Enchantment enchantment = NomsJeu.enchantement(enchantKey, SHDisplayEnhanced.getInstance().getLogger(),
                        "série " + collectionId + ", " + itemConfig.getCurrentPath() + ".enchantments");
                    if (enchantment != null) {
                        meta.addEnchant(enchantment, itemConfig.getInt("enchantments." + enchantKey), true);
                    }
                }
            }

            if (itemConfig.isList("item-flags")) {
                for (String flagStr : itemConfig.getStringList("item-flags")) {
                    try {
                        meta.addItemFlags(ItemFlag.valueOf(flagStr.toUpperCase()));
                    } catch (IllegalArgumentException e) {
                        // Ignore les flags invalides
                    }
                }
            }
            itemStack.setItemMeta(meta);
        }
        return itemStack;
    }

    // Getters
    public String getId() {
        return id;
    }

    public String getCollectionId() {
        return collectionId;
    }

    /** « série.décoration », la clé enregistrée pour le joueur. */
    public String getFullId() {
        return collectionId + "." + id;
    }

    public int getSlot() {
        return slot;
    }

    public String getBdc() {
        return bdc;
    }

    public int getRank() {
        return rank;
    }

    /** Nom affiché de la décoration, avec ses couleurs. */
    public String getDisplayName() {
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.hasDisplayName() ? meta.getDisplayName() : item.getType().name();
    }

    public ItemStack getItemStack() {
        return item.clone(); // Retourne un clone pour éviter les modifications accidentelles
    }
}
