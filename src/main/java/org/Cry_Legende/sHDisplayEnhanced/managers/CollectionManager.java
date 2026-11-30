package org.Cry_Legende.sHDisplayEnhanced.managers;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.model.Collection;
import org.Cry_Legende.sHDisplayEnhanced.model.CollectionItem;
import org.Cry_Legende.sHDisplayEnhanced.utils.ItemUtils;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;

/**
 * Gère le chargement et l'accès à toutes les collections du plugin.
 */
public class CollectionManager {

    private final SHDisplayEnhanced plugin;
    // Remplacée d'un bloc par loadCollections : un rechargement ne laisse jamais un état à moitié construit
    private volatile Map<String, Collection> collections = new HashMap<>();
    // Décorations des séries chargées par identifiant d'objet (clé 'bdc')
    private volatile Map<String, CollectionItem> byIdentifier = new HashMap<>();
    // Matériaux des objets de décoration : un autre objet n'est même pas comparé
    private volatile java.util.Set<org.bukkit.Material> materials = java.util.Set.of();

    public CollectionManager(SHDisplayEnhanced plugin) {
        this.plugin = plugin;
    }

    public void loadCollections() {
        Map<String, Collection> loaded = new HashMap<>();
        File collectionsDir = new File(plugin.getDataFolder(), "collections");

        if (!collectionsDir.exists() || !collectionsDir.isDirectory() || collectionsDir.listFiles() == null) {
            plugin.getLogger().warning("Le dossier des collections est vide ou n'existe pas. Aucune collection ne sera chargée.");
            collections = loaded;
            return;
        }

        for (File file : seriesFiles(collectionsDir)) {
            String name = relativeName(collectionsDir, file);
            FileConfiguration collectionConfig = YamlConfiguration.loadConfiguration(file);
            String collectionId = collectionConfig.getString("collection_id");

            if (collectionId == null || collectionId.isEmpty()) {
                plugin.getLogger().warning("Le fichier '" + name + "' n'a pas de 'collection_id' et sera ignoré.");
                continue;
            }

            if (loaded.containsKey(collectionId)) {
                plugin.getLogger().warning("ID de collection dupliqué : '" + collectionId + "'. Le fichier '" + name + "' sera ignoré.");
                continue;
            }

            Collection collection = new Collection(collectionConfig);
            loaded.put(collection.getId(), collection);
        }
        Map<String, CollectionItem> identifiers = new HashMap<>();
        java.util.Set<org.bukkit.Material> types = java.util.EnumSet.noneOf(org.bukkit.Material.class);
        for (Collection collection : loaded.values()) {
            for (CollectionItem item : collection.getCollectionItems().values()) {
                types.add(item.getItemStack().getType());
                if (item.getBdc() == null) continue;
                CollectionItem other = identifiers.putIfAbsent(item.getBdc(), item);
                if (other != null) {
                    plugin.getLogger().warning("L'identifiant '" + item.getBdc() + "' sert à deux décorations (" + other.getFullId()
                        + " et " + item.getFullId() + ") : seule la première est reconnue par son identifiant.");
                }
            }
        }
        collections = loaded;
        byIdentifier = identifiers;
        materials = types;
        plugin.getLogger().info(collections.size() + " collection(s) chargée(s).");
    }

    public Collection getCollection(String id) {
        return collections.get(id);
    }

    public Map<String, Collection> getAllCollections() {
        return new HashMap<>(collections); // Retourne une copie pour éviter les modifications externes
    }

    /**
     * Trouve un CollectionItem spécifique à travers toutes les collections.
     *
     * @param fullId L'ID complet sous la forme "collection_id.item_id".
     * @return Le CollectionItem correspondant, ou null s'il n'est pas trouvé.
     */
    public CollectionItem findCollectionItem(String fullId) {
        String[] parts = fullId.split("\\.", 2);
        if (parts.length != 2) {
            return null;
        }
        String collectionId = parts[0];
        String itemId = parts[1];

        Collection collection = getCollection(collectionId);
        if (collection != null) {
            return collection.getCollectionItems().get(itemId);
        }
        return null;
    }

    /**
     * Décoration d'une série chargée que représente cet objet : par son identifiant s'il en porte un, sinon par son nom
     * et sa description. Null si l'objet n'est pas une décoration d'une série chargée.
     */
    public CollectionItem identify(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        String id = ItemUtils.identifier(item, plugin.getConfigManager().getIdentifierKey());
        if (id != null) {
            CollectionItem found = byIdentifier.get(id);
            if (found != null) return found;
        }
        if (!materials.contains(item.getType())) return null;
        for (Collection collection : collections.values()) {
            for (CollectionItem decoration : collection.getCollectionItems().values()) {
                if (ItemUtils.matches(item, decoration, plugin.getConfigManager().getIdentifierKey())) {
                    return decoration;
                }
            }
        }
        return null;
    }

    /**
     * Fichiers de séries : ceux de collections/ puis ceux de ses sous-dossiers (par exemple evenements/), tous chargés.
     * Un sous-dossier sert seulement à ranger les fichiers. Ordre stable : dossier par dossier, fichiers par nom.
     */
    public static java.util.List<File> seriesFiles(File collectionsDir) {
        java.util.List<File> out = new java.util.ArrayList<>();
        File[] entries = collectionsDir.listFiles();
        if (entries == null) return out;
        java.util.Arrays.sort(entries);
        java.util.List<File> dirs = new java.util.ArrayList<>();
        for (File entry : entries) {
            if (entry.isDirectory()) dirs.add(entry);
            else if (entry.isFile() && entry.getName().endsWith(".yml")) out.add(entry);
        }
        for (File dir : dirs) out.addAll(seriesFiles(dir));
        return out;
    }

    /** Chemin d'un fichier de série relatif à collections/ (« evenements/halloween.yml »), pour les messages. */
    public static String relativeName(File collectionsDir, File file) {
        return collectionsDir.toPath().relativize(file.toPath()).toString().replace(File.separatorChar, '/');
    }
}
