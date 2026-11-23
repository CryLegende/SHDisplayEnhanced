package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PalierManager;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Paliers de collection : ceux déjà obtenus, le prochain et les suivants, avec leur récompense.
 */
public class PaliersGUI extends AbstractGUI {

    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
    private static final String REWARD = "%shde_reward%";

    private final SHDisplayEnhanced plugin;

    public PaliersGUI(Player player, SHDisplayEnhanced plugin) {
        super(player, 54, plugin.getConfigManager().text("gui.paliers.title", "&8&lDécorations &8| Paliers"));
        this.plugin = plugin;
    }

    @Override
    protected void build() {
        actions.clear();
        ConfigManager cfg = plugin.getConfigManager();
        PalierManager paliers = plugin.getPalierManager();
        UUID uuid = player.getUniqueId();
        int registered = plugin.getPlayerManager().getRegisteredCount(uuid);

        ItemStack filler = cfg.getFillerItem();
        for (int i = 0; i < inventory.getSize(); i++) {
            if (i < 9 || i > inventory.getSize() - 10 || i % 9 == 0 || (i + 1) % 9 == 0) {
                inventory.setItem(i, filler);
            }
        }

        PalierManager.Palier next = paliers.next(uuid, registered);
        Map<String, String> info = new HashMap<>();
        info.put("%registered%", cfg.count(registered, "decoration_enregistree"));
        info.put("%next_line%", next == null
            ? cfg.text("gui.main_menu.paliers_all_done", "&aTous les paliers sont atteints.")
            : cfg.text("gui.main_menu.paliers_next", "&7Encore &e%remaining% &7avant le palier &e%palier%&7.")
                .replace("%remaining%", cfg.count(next.count() - registered, "decoration")).replace("%palier%", String.valueOf(next.count()))
                .replace("%reward%", next.reward().isEmpty() ? "" : ChatColor.translateAlternateColorCodes('&', next.reward().get(0))));
        inventory.setItem(4, cfg.item("gui.paliers.info", info));

        int index = 0;
        for (PalierManager.Palier palier : paliers.getPaliers()) {
            if (index >= SLOTS.length) break;
            if (!paliers.visible(uuid, palier)) continue;
            String state;
            if (plugin.getPlayerManager().hasPalier(uuid, palier.count())) {
                state = "done";
            } else if (palier == next) {
                state = "next";
            } else {
                state = "locked";
            }
            Map<String, String> values = new HashMap<>();
            values.put("%palier%", String.valueOf(palier.count()));
            values.put("%remaining%", cfg.count(Math.max(0, palier.count() - registered), "decoration"));
            inventory.setItem(SLOTS[index++], withReward(cfg.item("gui.paliers." + state, values), palier));
        }

        inventory.setItem(49, cfg.getBackButton());
        actions.put(49, e -> {
            cfg.play(player, "clic", cfg.getClickSound());
            new MainMenuGUI(player, plugin).open();
        });
    }

    /** La ligne %shde_reward% de la description devient les lignes de la récompense du palier. */
    private ItemStack withReward(ItemStack item, PalierManager.Palier palier) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore()) return item;
        String rewardLine = plugin.getConfig().getString("gui.paliers.reward_line", "&8• %reward%");
        List<String> lore = new ArrayList<>();
        for (String line : meta.getLore()) {
            if (!ChatColor.stripColor(line).contains(REWARD)) {
                lore.add(line);
                continue;
            }
            for (String reward : palier.reward()) {
                lore.add(ChatColor.translateAlternateColorCodes('&', rewardLine.replace("%reward%", reward)));
            }
        }
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }
}
