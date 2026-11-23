package org.Cry_Legende.sHDisplayEnhanced.utils;

import org.Cry_Legende.sHDisplayEnhanced.model.CollectionItem;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Objects;

public class ItemUtils {

    /**
     * Identifiant porté par l'objet sous la clé donnée (objets.cle-identifiant), ou null.
     */
    public static String identifier(ItemStack item, NamespacedKey key) {
        if (item == null || key == null || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    /**
     * Vrai si l'objet est cette décoration : par son identifiant quand la décoration en a un et que l'objet le porte,
     * sinon par son nom, sa description, ses enchantements et ses flags. Une description changée depuis ne compte pas
     * pour un objet qui porte l'identifiant.
     */
    public static boolean matches(ItemStack item, CollectionItem decoration, NamespacedKey key) {
        if (item == null || decoration == null) {
            return false;
        }
        String id = decoration.getBdc() == null ? null : identifier(item, key);
        if (id != null) {
            return id.equals(decoration.getBdc());
        }
        return isSimilar(item, decoration.getItemStack());
    }

    /**
     * Compare deux items en se basant sur leur type et leurs métadonnées clés,
     * en ignorant la quantité.
     *
     * @param itemInHand   L'item que le joueur possède.
     * @param requiredItem L'item de référence défini dans la config.
     * @return true si les items sont considérés comme identiques.
     */
    public static boolean isSimilar(ItemStack itemInHand, ItemStack requiredItem) {
        if (itemInHand == null || requiredItem == null) {
            return false;
        }

        if (itemInHand.getType() != requiredItem.getType()) {
            return false;
        }

        ItemMeta handMeta = itemInHand.getItemMeta();
        ItemMeta requiredMeta = requiredItem.getItemMeta();

        if (handMeta == null || requiredMeta == null) {
            return handMeta == requiredMeta;
        }

        // Compare le nom, le lore, les enchantements et les flags.
        return handMeta.getDisplayName().equals(requiredMeta.getDisplayName()) &&
            Objects.equals(handMeta.getLore(), requiredMeta.getLore()) &&
            handMeta.getEnchants().equals(requiredMeta.getEnchants()) &&
            handMeta.getItemFlags().equals(requiredMeta.getItemFlags());
    }
}
