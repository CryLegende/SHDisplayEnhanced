package org.Cry_Legende.sHDisplayEnhanced.managers;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.network.NetworkDisplay;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Paliers de collection : à chaque palier de décorations enregistrées (toutes séries confondues), une récompense.
 * Un palier déjà atteint avant son ajout est donné à la connexion suivante du joueur, une seule fois.
 */
public class PalierManager {

    /** Un palier : nombre de décorations enregistrées, texte de la récompense pour les menus, commandes console. */
    public record Palier(int count, List<String> reward, List<String> commands) {
    }

    private final SHDisplayEnhanced plugin;
    private volatile List<Palier> paliers = List.of();
    private volatile Sound sound = Sound.UI_TOAST_CHALLENGE_COMPLETE;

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
        Sound configured = org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager.sound(plugin.getConfig().getString("paliers.son", "UI_TOAST_CHALLENGE_COMPLETE"));
        sound = configured == null ? Sound.UI_TOAST_CHALLENGE_COMPLETE : configured;
    }

    public List<Palier> getPaliers() {
        return paliers;
    }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("paliers.actif", true) && !paliers.isEmpty();
    }

    /** Premier palier pas encore atteint, ou null quand tous le sont. */
    public Palier next(int registered) {
        for (Palier palier : paliers) {
            if (palier.count() > registered) return palier;
        }
        return null;
    }

    /** Arrivée du joueur, décorations lues : les paliers déjà atteints sont donnés après un court délai. */
    public void checkAfterJoin(Player player) {
        if (!isEnabled()) return;
        long delay = Math.max(0, plugin.getConfig().getLong("paliers.delai-connexion-secondes", 5)) * 20L;
        UUID uuid = player.getUniqueId();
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
        for (Palier palier : won) {
            for (String command : palier.commands()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("%player%", player.getName()));
            }
        }
        player.playSound(player.getLocation(), sound, 1f, 1f);
        int registered = plugin.getPlayerManager().getRegisteredCount(player.getUniqueId());
        String rewards = String.join("&7, ", won.stream().map(p -> String.join("&7, ", p.reward())).toList());
        String message = won.size() == 1
            ? plugin.message("palier_reached").replace("%palier%", String.valueOf(won.get(0).count()))
            : plugin.message("paliers_reached").replace("%from%", String.valueOf(won.get(0).count()))
                .replace("%to%", String.valueOf(won.get(won.size() - 1).count()));
        player.sendMessage(message.replace("%rewards%", ChatColor.translateAlternateColorCodes('&', rewards)));
        Palier next = next(registered);
        if (next != null) {
            player.sendMessage(plugin.message("palier_next")
                .replace("%remaining%", String.valueOf(next.count() - registered))
                .replace("%palier%", String.valueOf(next.count())));
        }
    }

    /** Paliers déjà donnés au joueur, pour /shdisplayenhanced info. */
    public List<Integer> given(java.util.Map<String, Long> items) {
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
