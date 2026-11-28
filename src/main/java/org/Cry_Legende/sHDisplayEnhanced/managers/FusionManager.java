package org.Cry_Legende.sHDisplayEnhanced.managers;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.model.Collection;
import org.Cry_Legende.sHDisplayEnhanced.model.CollectionItem;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Fusion des doubles : un nombre de décorations d'un même rang, déjà enregistrées par le joueur, donnent une décoration
 * du rang au-dessus, en priorité une qui manque à sa collection. Les séries marquées 'fusion: false' n'y entrent pas.
 */
public class FusionManager {

    /** Doubles d'un rang dans l'inventaire : nombre de copies par décoration, de la plus nombreuse à la moins nombreuse. */
    public record Doubles(int rank, Map<CollectionItem, Integer> copies, int total) {

        /** Décorations prises pour une fusion de ce nombre : d'abord celles que le joueur a en plus d'exemplaires. */
        public Map<CollectionItem, Integer> pick(int needed) {
            Map<CollectionItem, Integer> picked = new LinkedHashMap<>();
            int left = needed;
            for (Map.Entry<CollectionItem, Integer> entry : copies.entrySet()) {
                if (left <= 0) break;
                int take = Math.min(left, entry.getValue());
                picked.put(entry.getKey(), take);
                left -= take;
            }
            return left > 0 ? Map.of() : picked;
        }
    }

    private final SHDisplayEnhanced plugin;

    public FusionManager(SHDisplayEnhanced plugin) {
        this.plugin = plugin;
    }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("fusion.actif", true);
    }

    /** Nombre de doubles qu'il faut pour une fusion. */
    public int needed() {
        return Math.max(2, plugin.getConfig().getInt("fusion.nombre", 5));
    }

    /** Rang le plus haut qu'une fusion peut donner. */
    public int maxRank() {
        return Math.max(2, plugin.getConfig().getInt("fusion.rang-maximum", 4));
    }

    /** Doubles du joueur pour ce rang : décorations de son inventaire qu'il a déjà enregistrées. */
    public Doubles doubles(Player player, int rank) {
        UUID uuid = player.getUniqueId();
        Map<CollectionItem, Integer> counts = new LinkedHashMap<>();
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            CollectionItem decoration = fusible(stack, rank);
            if (decoration != null && plugin.getPlayerManager().hasCompleted(uuid, decoration.getCollectionId(), decoration.getId())) {
                counts.merge(decoration, stack.getAmount(), Integer::sum);
            }
        }
        Map<CollectionItem, Integer> sorted = new LinkedHashMap<>();
        counts.entrySet().stream()
            .sorted(Map.Entry.<CollectionItem, Integer>comparingByValue(Comparator.reverseOrder())
                .thenComparing(entry -> entry.getKey().getFullId()))
            .forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
        int total = sorted.values().stream().mapToInt(Integer::intValue).sum();
        return new Doubles(rank, sorted, total);
    }

    /** Décoration de ce rang, d'une série ouverte à la fusion, que représente l'objet ; sinon null. */
    private CollectionItem fusible(ItemStack stack, int rank) {
        CollectionItem decoration = plugin.getCollectionManager().identify(stack);
        if (decoration == null || decoration.getRank() != rank) return null;
        Collection collection = plugin.getCollectionManager().getCollection(decoration.getCollectionId());
        return collection != null && collection.isFusion() ? decoration : null;
    }

    /** Décorations qu'une fusion de ce rang peut donner (rang + 1, séries ouvertes à la fusion, objet donnable). */
    public List<CollectionItem> results(int rank) {
        List<CollectionItem> list = new ArrayList<>();
        for (Collection collection : plugin.getCollectionManager().getAllCollections().values()) {
            if (!collection.isFusion()) continue;
            for (CollectionItem decoration : collection.getCollectionItems().values()) {
                if (decoration.getRank() == rank + 1 && decoration.getBdc() != null) list.add(decoration);
            }
        }
        list.sort(Comparator.comparing(CollectionItem::getFullId));
        return list;
    }

    /** Issue d'une fusion : la décoration obtenue, ou la raison du refus (rien n'est alors retiré). */
    public enum Status { DONE, MISSING, COMPLETE, NO_ROOM, FAILED }

    public record Result(Status status, CollectionItem item) {
    }

    /**
     * Vrai quand une fusion peut encore donner cette décoration au joueur : il ne l'a pas enregistrée et ne l'a jamais
     * reçue d'une fusion. Sans la marque de fusion, une décoration gardée hors collection (coffre, île) laisserait le
     * rang « incomplet » et la fusion la redonnerait sans fin, chaque copie revendue plus cher que les doubles pris.
     */
    private boolean obtainable(UUID uuid, CollectionItem decoration) {
        PlayerManager players = plugin.getPlayerManager();
        return !players.hasCompleted(uuid, decoration.getCollectionId(), decoration.getId())
            && !players.hasMark(uuid, PlayerManager.FUSION_PREFIX + decoration.getFullId());
    }

    /** Vrai quand plus aucune décoration de ce rang ne peut sortir d'une fusion pour le joueur. */
    public boolean complete(Player player, int rank) {
        UUID uuid = player.getUniqueId();
        List<CollectionItem> results = results(rank);
        return !results.isEmpty() && results.stream().noneMatch(d -> obtainable(uuid, d));
    }

    /**
     * Fusionne les doubles de ce rang (fil principal). Refusée sans assez de doubles, quand le rang au-dessus est
     * déjà complet, ou quand l'inventaire ne peut pas recevoir la décoration obtenue. Si la commande de remise ne
     * donne rien, les doubles sont rendus.
     */
    public Result fuse(Player player, int rank) {
        if (!isEnabled() || rank < 1 || rank >= maxRank()) return new Result(Status.FAILED, null);
        List<CollectionItem> results = results(rank);
        if (results.isEmpty()) return new Result(Status.FAILED, null);
        if (complete(player, rank)) return new Result(Status.COMPLETE, null);
        Map<CollectionItem, Integer> picked = doubles(player, rank).pick(needed());
        if (picked.isEmpty()) return new Result(Status.MISSING, null);
        PlayerInventory inventory = player.getInventory();
        ItemStack[] before = cloneAll(inventory.getStorageContents());
        if (!remove(inventory, picked, rank)) return new Result(Status.MISSING, null);
        if (inventory.firstEmpty() < 0) {
            // retirer des doubles d'une pile qui en garde n'a libéré aucune case : la décoration tomberait au sol
            inventory.setStorageContents(before);
            return new Result(Status.NO_ROOM, null);
        }
        CollectionItem result = choose(player, results);
        if (result == null) {
            inventory.setStorageContents(before);
            return new Result(Status.COMPLETE, null);
        }
        int had = held(inventory, result);
        String command = plugin.getConfig().getString("fusion.commande", "blockdisplaycreator custom-block give %bdc% %player% 1")
            .replace("%bdc%", result.getBdc()).replace("%player%", player.getName());
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        if (held(inventory, result) <= had) {
            inventory.setStorageContents(before);
            plugin.getLogger().severe("Fusion de " + player.getName() + " annulée, doubles rendus : la commande « " + command
                + " » n'a pas donné " + result.getFullId() + " (identifiant bdc '" + result.getBdc() + "' inconnu ?).");
            return new Result(Status.FAILED, null);
        }
        plugin.getPlayerManager().recordMark(player.getUniqueId(), PlayerManager.FUSION_PREFIX + result.getFullId());
        for (String after : plugin.getConfig().getStringList("fusion.commandes-apres")) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), after
                .replace("%player%", player.getName())
                .replace("%from%", String.valueOf(rank))
                .replace("%item%", result.getFullId()));
        }
        return new Result(Status.DONE, result);
    }

    private int held(PlayerInventory inventory, CollectionItem decoration) {
        int n = 0;
        for (ItemStack stack : inventory.getStorageContents()) {
            if (plugin.getCollectionManager().identify(stack) == decoration) n += stack.getAmount();
        }
        return n;
    }

    private static ItemStack[] cloneAll(ItemStack[] contents) {
        ItemStack[] copy = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            copy[i] = contents[i] == null ? null : contents[i].clone();
        }
        return copy;
    }

    /** Retire les décorations choisies ; si l'inventaire a changé entre-temps, rien n'est retiré. */
    private boolean remove(PlayerInventory inventory, Map<CollectionItem, Integer> picked, int rank) {
        ItemStack[] contents = inventory.getStorageContents();
        Map<CollectionItem, Integer> left = new LinkedHashMap<>(picked);
        List<int[]> takes = new ArrayList<>();
        for (int slot = 0; slot < contents.length; slot++) {
            CollectionItem decoration = fusible(contents[slot], rank);
            Integer wanted = decoration == null ? null : left.get(decoration);
            if (wanted == null || wanted <= 0) continue;
            int take = Math.min(wanted, contents[slot].getAmount());
            takes.add(new int[]{slot, take});
            left.put(decoration, wanted - take);
        }
        if (left.values().stream().anyMatch(n -> n > 0)) return false;
        for (int[] take : takes) {
            ItemStack stack = contents[take[0]];
            stack.setAmount(stack.getAmount() - take[1]);
            inventory.setItem(take[0], stack.getAmount() <= 0 ? null : stack);
        }
        return true;
    }

    /**
     * Décoration obtenue : au hasard parmi celles qu'une fusion peut encore lui donner (voir obtainable), d'abord celles
     * qu'il n'a pas sur lui ; null quand il n'y en a plus.
     */
    private CollectionItem choose(Player player, List<CollectionItem> results) {
        UUID uuid = player.getUniqueId();
        Set<CollectionItem> held = new HashSet<>();
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            CollectionItem decoration = plugin.getCollectionManager().identify(stack);
            if (decoration != null) held.add(decoration);
        }
        List<CollectionItem> missing = new ArrayList<>();
        List<CollectionItem> obtainable = new ArrayList<>();
        for (CollectionItem decoration : results) {
            if (!obtainable(uuid, decoration)) continue;
            obtainable.add(decoration);
            if (!held.contains(decoration)) missing.add(decoration);
        }
        List<CollectionItem> pool = !missing.isEmpty() ? missing : obtainable;
        return pool.isEmpty() ? null : pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }
}
