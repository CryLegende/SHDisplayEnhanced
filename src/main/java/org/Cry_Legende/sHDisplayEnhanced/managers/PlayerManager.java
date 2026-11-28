package org.Cry_Legende.sHDisplayEnhanced.managers;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.model.Collection;
import org.Cry_Legende.sHDisplayEnhanced.network.NetworkDisplay;

import org.bukkit.Bukkit;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerManager {

    /** Préfixe des lignes qui ne sont pas des décorations : « #palier.5 » = récompense du palier 5 donnée. */
    public static final String MARK_PREFIX = "#";
    public static final String PALIER_PREFIX = MARK_PREFIX + "palier.";
    /** « #serie.grenouilles » = récompense de la série donnée (sans base partagée, qui la note elle-même). */
    public static final String SERIES_PREFIX = MARK_PREFIX + "serie.";
    /** « #fusion.peluche.jake » = décoration déjà reçue d'une fusion : une fusion ne la redonne jamais. */
    public static final String FUSION_PREFIX = MARK_PREFIX + "fusion.";

    private final SHDisplayEnhanced plugin;
    // Lu et écrit depuis le thread principal et depuis les tâches asynchrones de chargement/sauvegarde
    private final Map<UUID, Map<String, Long>> playerDataCache = new ConcurrentHashMap<>();

    // Non nul seulement avec SHNetwork : les décorations sont lues et écrites dans la base partagée
    private volatile NetworkDisplay net;

    public PlayerManager(SHDisplayEnhanced plugin) {
        this.plugin = plugin;
    }

    public void enableNetwork(NetworkDisplay net) {
        this.net = net;
    }

    public void loadPlayerData(UUID uuid) {
        NetworkDisplay network = net;
        if (network != null) {
            network.load(uuid);
            return;
        }
        CompletableFuture.runAsync(() -> {
            Map<String, Long> completedItems = plugin.getDatabaseManager().getCompletedItems(uuid);
            if (completedItems == null) return; // lecture impossible (déjà journalisé) : rien en cache
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                // Le joueur a pu quitter pendant la lecture : on ne garde pas ses données en mémoire
                org.bukkit.entity.Player player = Bukkit.getPlayer(uuid);
                if (player == null) return;
                applyLoaded(uuid, completedItems);
                plugin.getPalierManager().checkAfterJoin(player);
            });
        });
    }

    /** Met en mémoire les décorations lues (fil principal), sans effacer celles enregistrées pendant le chargement. */
    public void applyLoaded(UUID uuid, Map<String, Long> completedItems) {
        Map<String, Long> loaded = new ConcurrentHashMap<>(completedItems);
        // Une série validée pendant le chargement ne doit pas être écrasée
        Map<String, Long> already = playerDataCache.get(uuid);
        if (already != null) already.forEach(loaded::putIfAbsent);
        playerDataCache.put(uuid, loaded);
    }

    // Version asynchrone pour la déconnexion normale d'un joueur.
    public void savePlayerData(UUID uuid) {
        if (net != null) {
            // Chaque décoration est déjà écrite en base au moment où le joueur l'enregistre
            playerDataCache.remove(uuid);
            return;
        }
        if (playerDataCache.containsKey(uuid)) {
            Map<String, Long> dataToSave = playerDataCache.remove(uuid);
            CompletableFuture.runAsync(() -> {
                plugin.getDatabaseManager().saveCompletedItems(uuid, dataToSave);
            });
        }
    }

    // NOUVELLE MÉTHODE : Version synchrone pour l'arrêt du serveur.
    public void savePlayerDataSync(UUID uuid) {
        if (net != null) {
            return; // rien à écrire : voir savePlayerData
        }
        if (playerDataCache.containsKey(uuid)) {
            Map<String, Long> dataToSave = playerDataCache.get(uuid); // On ne retire pas du cache, car le serveur s'éteint
            plugin.getDatabaseManager().saveCompletedItems(uuid, dataToSave);
        }
    }

    /** Copie des décorations en mémoire d'un joueur, ou null si elles ne sont pas chargées. */
    public Map<String, Long> snapshot(UUID uuid) {
        Map<String, Long> data = playerDataCache.get(uuid);
        return data == null ? null : new java.util.HashMap<>(data);
    }

    public boolean hasCompleted(UUID uuid, String collectionId, String itemId) {
        return playerDataCache.getOrDefault(uuid, Map.of()).containsKey(collectionId + "." + itemId);
    }

    public void setCompleted(UUID uuid, String collectionId, String itemId) {
        record(uuid, collectionId + "." + itemId, System.currentTimeMillis());
    }

    /** Garde la ligne en mémoire et l'écrit tout de suite (base partagée, ou playerdata.db hors du fil principal). */
    private void record(UUID uuid, String key, long now) {
        playerDataCache.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).put(key, now);
        NetworkDisplay network = net;
        if (network != null) {
            network.recordItem(uuid, key, now);
            return;
        }
        Map<String, Long> row = Map.of(key, now);
        CompletableFuture.runAsync(() -> plugin.getDatabaseManager().saveCompletedItems(uuid, row));
    }

    /** Vrai quand les décorations du joueur sont en mémoire (lues en base). */
    public boolean isLoaded(UUID uuid) {
        NetworkDisplay network = net;
        return network != null ? network.isLoaded(uuid) : playerDataCache.containsKey(uuid);
    }

    /** Nombre de décorations enregistrées par le joueur, toutes séries confondues (séries en pause comprises). */
    public int getRegisteredCount(UUID uuid) {
        Map<String, Long> data = playerDataCache.get(uuid);
        if (data == null) return 0;
        int count = 0;
        for (String key : data.keySet()) {
            if (!key.startsWith(MARK_PREFIX)) count++;
        }
        return count;
    }

    public boolean hasPalier(UUID uuid, int palier) {
        return playerDataCache.getOrDefault(uuid, Map.of()).containsKey(PALIER_PREFIX + palier);
    }

    /** Note en mémoire la récompense du palier comme donnée (la base partagée l'a déjà réservée). */
    public void rememberPalier(UUID uuid, int palier) {
        playerDataCache.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).putIfAbsent(PALIER_PREFIX + palier, System.currentTimeMillis());
    }

    /** Note la récompense du palier comme donnée et l'écrit dans playerdata.db (sans base partagée). */
    public void recordPalier(UUID uuid, int palier) {
        record(uuid, PALIER_PREFIX + palier, System.currentTimeMillis());
    }

    public boolean hasMark(UUID uuid, String mark) {
        return playerDataCache.getOrDefault(uuid, Map.of()).containsKey(mark);
    }

    /** Note une marque (récompense donnée) et l'écrit tout de suite. */
    public void recordMark(UUID uuid, String mark) {
        record(uuid, mark, System.currentTimeMillis());
    }

    public long getCompletionDate(UUID uuid, String collectionId, String itemId) {
        return playerDataCache.getOrDefault(uuid, Map.of()).getOrDefault(collectionId + "." + itemId, 0L);
    }

    public long getCompletedCount(UUID uuid, String collectionId) {
        Map<String, Long> data = playerDataCache.get(uuid);
        if (data == null) return 0;
        return data.keySet().stream().filter(key -> key.startsWith(collectionId + ".")).count();
    }

    public boolean hasCompletedCollection(UUID uuid, Collection collection) {
        int totalItemsRequired = collection.getCollectionItems().size();
        if (totalItemsRequired == 0) return true;
        return getCompletedCount(uuid, collection.getId()) >= totalItemsRequired;
    }

    public int getGlobalProgress(UUID uuid) {
        Map<String, Collection> allCollections = plugin.getCollectionManager().getAllCollections();
        if (allCollections.isEmpty()) return 0;
        int totalPossibleItems = 0;
        long totalPlayerItems = 0;
        for (Collection collection : allCollections.values()) {
            totalPossibleItems += collection.getCollectionItems().size();
            totalPlayerItems += getCompletedCount(uuid, collection.getId());
        }
        if (totalPossibleItems == 0) return 100;
        return (int) ((double) totalPlayerItems / totalPossibleItems * 100.0);
    }

    public long getTotalCollectionsCompleted(UUID uuid) {
        return plugin.getCollectionManager().getAllCollections().values().stream()
            .filter(collection -> hasCompletedCollection(uuid, collection))
            .count();
    }
}
