package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.FusionManager;
import org.Cry_Legende.sHDisplayEnhanced.model.CollectionItem;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Menu de fusion : un bouton par rang de départ, avec les doubles que le joueur a sur lui et ceux qu'une fusion prendrait.
 */
public class FusionGUI extends AbstractGUI {

    private static final String USES = "%shde_uses%";

    private final SHDisplayEnhanced plugin;

    public FusionGUI(Player player, SHDisplayEnhanced plugin) {
        super(player, 27, plugin.getConfigManager().text("gui.fusion.title", "&8Fusion des doubles"));
        this.plugin = plugin;
    }

    @Override
    protected void build() {
        actions.clear();
        ConfigManager cfg = plugin.getConfigManager();
        FusionManager fusion = plugin.getFusionManager();

        ItemStack filler = cfg.getFillerItem();
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler);
        }

        Map<String, String> info = new HashMap<>();
        info.put("%needed%", String.valueOf(fusion.needed()));
        inventory.setItem(4, cfg.item("gui.fusion.info", info));

        int buttons = fusion.maxRank() - 1;
        int first = 13 - (buttons - 1);
        for (int rank = 1; rank <= buttons; rank++) {
            int slot = first + (rank - 1) * 2;
            int fromRank = rank;
            inventory.setItem(slot, button(fromRank));
            actions.put(slot, e -> click(fromRank));
        }

        inventory.setItem(22, cfg.getBackButton());
        actions.put(22, e -> {
            player.playSound(player.getLocation(), cfg.getClickSound(), 1f, 1f);
            new MainMenuGUI(player, plugin).open();
        });
    }

    private String stars(int rank) {
        return plugin.getConfig().getString("gui.rangs." + rank, "&7" + "✯".repeat(Math.max(1, rank)));
    }

    private ItemStack button(int rank) {
        ConfigManager cfg = plugin.getConfigManager();
        FusionManager fusion = plugin.getFusionManager();
        FusionManager.Doubles doubles = fusion.doubles(player, rank);
        int needed = fusion.needed();
        boolean ready = doubles.total() >= needed;

        Map<String, String> values = new HashMap<>();
        values.put("%from%", stars(rank));
        values.put("%to%", stars(rank + 1));
        values.put("%needed%", String.valueOf(needed));
        values.put("%have%", String.valueOf(doubles.total()));
        values.put("%state%", ready
            ? plugin.getConfig().getString("gui.fusion.ready", "&8&o(( &a&oCliquez pour fusionner &8&o))")
            : plugin.getConfig().getString("gui.fusion.missing", "&8&o(( &c&oIl vous manque %missing% doubles &8&o))")
                .replace("%missing%", String.valueOf(needed - doubles.total())));

        ItemStack item = cfg.item("gui.fusion.button", values);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        List<String> lore = new ArrayList<>();
        String usesLine = plugin.getConfig().getString("gui.fusion.uses_line", "&8• &f%amount% %item%");
        for (String line : meta.hasLore() ? meta.getLore() : List.<String>of()) {
            if (!ChatColor.stripColor(line).contains(USES)) {
                lore.add(line);
                continue;
            }
            if (!ready) continue;
            String title = plugin.getConfig().getString("gui.fusion.uses_title", "&7Une fusion prend");
            if (!title.isEmpty()) lore.add(ChatColor.translateAlternateColorCodes('&', title));
            for (Map.Entry<CollectionItem, Integer> used : doubles.pick(needed).entrySet()) {
                lore.add(ChatColor.translateAlternateColorCodes('&', usesLine
                    .replace("%amount%", String.valueOf(used.getValue()))
                    .replace("%item%", used.getKey().getDisplayName())));
            }
        }
        // une ligne vide qui suivait la liste absente ne double pas l'espace
        for (int i = lore.size() - 1; i > 0; i--) {
            if (lore.get(i).isBlank() && lore.get(i - 1).isBlank()) lore.remove(i);
        }
        meta.setLore(lore);
        meta.setEnchantmentGlintOverride(ready);
        item.setItemMeta(meta);
        return item;
    }

    private void click(int rank) {
        FusionManager fusion = plugin.getFusionManager();
        CollectionItem result = fusion.fuse(player, rank);
        if (result == null) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            player.sendMessage(plugin.message("fusion_missing")
                .replace("%needed%", String.valueOf(fusion.needed()))
                .replace("%from%", ChatColor.translateAlternateColorCodes('&', stars(rank))));
            return;
        }
        Sound sound = ConfigManager.sound(plugin.getConfig().getString("fusion.son", "BLOCK_SMITHING_TABLE_USE"));
        player.playSound(player.getLocation(), sound == null ? Sound.BLOCK_SMITHING_TABLE_USE : sound, 1f, 1f);
        player.sendMessage(plugin.message("fusion_done").replace("%item%", result.getDisplayName()));
        inventory.clear();
        build();
    }
}
