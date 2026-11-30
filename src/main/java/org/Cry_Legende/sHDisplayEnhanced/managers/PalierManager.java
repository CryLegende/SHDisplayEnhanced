package org.Cry_Legende.sHDisplayEnhanced.managers;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.model.Collection;
import org.Cry_Legende.sHDisplayEnhanced.network.NetworkDisplay;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Paliers de collection : à chaque palier de décorations enregistrées (toutes séries confondues), une récompense.
 * Un palier déjà atteint est donné plus tard, une seule fois : à la connexion, à l'ouverture de /deco ou au prochain
 * enregistrement, quand le joueur a la permission paliers.permission et assez de place dans son inventaire.
 */
public class PalierManager {

    /** Un palier : nombre de décorations enregistrées, texte de la récompense pour les menus, commandes console. */
    public record Palier(int count, List<String> reward, List<String> commands) {
    }

    private final SHDisplayEnhanced plugin;
    private volatile List<Palier> paliers = List.of();
    /** Joueurs déjà prévenus, pendant cette session, que leurs paliers attendent la permission. */
    private final Set<UUID> toldLocked = ConcurrentHashMap.newKeySet();

    public PalierManager(SHDisplayEnhanced plugin) {
        this.plugin = plugin;
    }

    public void load() {
        TreeMap<Integer, Palier> loaded = new TreeMap<>();
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("paliers.liste");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                int count;
                try {
                    count = Integer.parseInt(key.trim());
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("Palier '" + key + "' ignoré : la clé doit être un nombre de décorations.");
                    continue;
                }
                if (count <= 0) continue;
                loaded.put(count, new Palier(count, section.getStringList(key + ".recompense"), section.getStringList(key + ".commandes")));
            }
        }
        paliers = List.copyOf(loaded.values());
    }

    public List<Palier> getPaliers() {
        return paliers;
    }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("paliers.actif", true) && !paliers.isEmpty();
    }

    /**
     * Décorations que ce joueur peut enregistrer en tout : celles des séries chargées, plus celles qu'il a déjà
     * enregistrées dans des séries qui n'existent plus.
     */
    public int reachable(UUID uuid) {
        Map<String, Collection> loaded = plugin.getCollectionManager().getAllCollections();
        int total = 0;
        for (Collection collection : loaded.values()) {
            total += collection.getCollectionItems().size();
        }
        Map<String, Long> items = plugin.getPlayerManager().snapshot(uuid);
        if (items != null) {
            for (String key : items.keySet()) {
                if (key.startsWith(PlayerManager.MARK_PREFIX)) continue;
                int dot = key.indexOf('.');
                if (dot > 0 && !loaded.containsKey(key.substring(0, dot))) total++;
            }
        }
        return total;
    }

    /** Vrai si le palier se montre au joueur : atteignable, ou déjà obtenu. */
    public boolean visible(UUID uuid, Palier palier) {
        return palier.count() <= reachable(uuid) || plugin.getPlayerManager().hasPalier(uuid, palier.count());
    }

    /** Premier palier atteignable pas encore atteint, ou null. */
    public Palier next(UUID uuid, int registered) {
        int max = reachable(uuid);
        for (Palier palier : paliers) {
            if (palier.count() > registered) return palier.count() <= max ? palier : null;
        }
        return null;
    }

    /** Arrivée du joueur, décorations lues : les paliers déjà atteints sont donnés après un court délai. */
    public void checkAfterJoin(Player player) {
        if (!isEnabled()) return;
        long delay = Math.max(0, plugin.getConfig().getLong("paliers.delai-connexion-secondes", 5)) * 20L;
        UUID uuid = player.getUniqueId();
        toldLocked.remove(uuid);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player online = Bukkit.getPlayer(uuid);
            if (online != null) check(online);
        }, delay);
    }

    /**
     * Donne au joueur (fil principal) les récompenses des paliers atteints et pas encore donnés. Avec la base partagée,
     * chaque palier est réservé en base avant d'être donné : un seul serveur le donne, une seule fois.
     */
    public void check(Player player) {
        if (!isEnabled()) return;
        PlayerManager players = plugin.getPlayerManager();
        UUID uuid = player.getUniqueId();
        if (!players.isLoaded(uuid)) return;
        int registered = players.getRegisteredCount(uuid);
        List<Palier> due = new ArrayList<>();
        for (Palier palier : paliers) {
            if (palier.count() > registered) break;
            if (!players.hasPalier(uuid, palier.count())) due.add(palier);
        }
        if (due.isEmpty()) return;
        String permission = plugin.getConfig().getString("paliers.permission", "");
        if (permission != null && !permission.isBlank() && !player.hasPermission(permission)) {
            if (toldLocked.add(uuid)) {
                player.sendMessage(plugin.message("paliers_locked"));
            }
            return;
        }
        int free = 0;
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack == null || stack.getType().isAir()) free++;
        }
        int needed = Math.max(0, plugin.getConfig().getInt("paliers.places-libres", 2));
        if (free < needed) {
            player.sendMessage(plugin.message("paliers_full").replace("%places%", plugin.getConfigManager().count(needed, "place")));
            return;
        }
        NetworkDisplay network = plugin.getNetwork();
        if (network == null) {
            for (Palier palier : due) {
                players.recordPalier(uuid, palier.count());
            }
            grant(player, due);
            return;
        }
        for (Palier palier : due) {
            // noté tout de suite : un second appel pendant la réservation ne redemande pas le même palier
            players.rememberPalier(uuid, palier.count());
        }
        network.claimAll(player, due.stream().map(p -> PlayerManager.PALIER_PREFIX + p.count()).toList(), claimed -> {
            List<Palier> won = new ArrayList<>();
            for (Palier palier : due) {
                if (claimed.contains(PlayerManager.PALIER_PREFIX + palier.count())) won.add(palier);
            }
            Player online = Bukkit.getPlayer(uuid);
            if (!won.isEmpty() && online != null) grant(online, won);
        });
    }

    private void grant(Player player, List<Palier> won) {
        UUID uuid = player.getUniqueId();
        int registered = plugin.getPlayerManager().getRegisteredCount(uuid);
        // récompenses identiques regroupées : « 2 LuckyBlocks Bleus ×4 »
        Map<String, Integer> grouped = new LinkedHashMap<>();
        for (Palier palier : won) {
            for (String line : palier.reward()) grouped.merge(line, 1, Integer::sum);
        }
        String times = plugin.getConfig().getString("paliers.fois", " &7×%n");
        List<String> parts = new ArrayList<>();
        grouped.forEach((line, n) -> parts.add(n > 1 ? line + times.replace("%n", String.valueOf(n)) : line));
        String rewards = ChatColor.translateAlternateColorCodes('&', String.join("&7, ", parts));
        String message = won.size() == 1
            ? plugin.message("palier_reached").replace("%palier%", String.valueOf(won.get(0).count()))
            : plugin.message("paliers_reached").replace("%from%", String.valueOf(won.get(0).count()))
                .replace("%to%", String.valueOf(won.get(won.size() - 1).count()));
        // Titre du bloc de récompense d'abord, puis les commandes, qui écrivent leurs lignes (clés, SHCoins, sm…)
        player.sendMessage(message.replace("%rewards%", rewards));
        for (Palier palier : won) {
            for (String command : palier.commands()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("%player%", player.getName()));
            }
        }
        plugin.getConfigManager().play(player, "palier", Sound.ENTITY_PLAYER_LEVELUP);
        Palier next = next(uuid, registered);
        if (next != null) {
            player.sendMessage(plugin.message("palier_next")
                .replace("%remaining%", plugin.getConfigManager().count(next.count() - registered, "decoration"))
                .replace("%reward%", ChatColor.translateAlternateColorCodes('&', next.reward().isEmpty() ? "" : next.reward().get(0)))
                .replace("%palier%", String.valueOf(next.count())));
        }
    }

    /** Paliers déjà donnés au joueur, pour /shdisplayenhanced info. */
    public List<Integer> given(Map<String, Long> items) {
        List<Integer> list = new ArrayList<>();
        for (String key : items.keySet()) {
            if (!key.startsWith(PlayerManager.PALIER_PREFIX)) continue;
            try {
                list.add(Integer.parseInt(key.substring(PlayerManager.PALIER_PREFIX.length())));
            } catch (NumberFormatException ignored) {
            }
        }
        Collections.sort(list);
        return list;
    }
}
