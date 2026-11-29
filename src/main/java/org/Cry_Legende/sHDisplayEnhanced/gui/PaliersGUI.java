package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PalierManager;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Paliers de collection : ceux déjà obtenus, le prochain et les suivants, avec leur récompense, centrés
 * (gui.par-ligne par ligne) et sur plusieurs pages s'ils ne tiennent pas dans le menu.
 */
public class PaliersGUI extends AbstractGUI {

    private static final String REWARD = "%shde_reward%";

    private final SHDisplayEnhanced plugin;
    private int page;

    public PaliersGUI(Player player, SHDisplayEnhanced plugin) {
        super(player, Math.max(27, Math.min(54, plugin.getConfig().getInt("gui.paliers.size", 45) / 9 * 9)),
            plugin.getConfigManager().text("gui.paliers.title", "&8&lDécorations &8| Paliers"));
        this.plugin = plugin;
    }

    @Override
    protected void build() {
        actions.clear();
        ConfigManager cfg = plugin.getConfigManager();
        PalierManager paliers = plugin.getPalierManager();
        UUID uuid = player.getUniqueId();
        int registered = plugin.getPlayerManager().getRegisteredCount(uuid);
        int size = inventory.getSize();

        PalierManager.Palier next = paliers.next(uuid, registered);
        Map<String, String> info = new HashMap<>();
        info.put("%registered%", cfg.count(registered, "decoration_enregistree"));
        info.put("%next_line%", next == null
            ? cfg.text("gui.main_menu.paliers_all_done", "&aTous les paliers sont atteints.")
            : cfg.text("gui.main_menu.paliers_next", "&7Encore &e%remaining% &7avant le palier &e%palier%&7.")
                .replace("%remaining%", cfg.count(next.count() - registered, "decoration")).replace("%palier%", String.valueOf(next.count()))
                .replace("%reward%", next.reward().isEmpty() ? "" : ChatColor.translateAlternateColorCodes('&', next.reward().get(0))));
        int infoSlot = cfg.slot("gui.paliers.info", 4);
        if (infoSlot >= 0 && infoSlot < size) {
            inventory.setItem(infoSlot, cfg.item("gui.paliers.info", info));
        }

        List<PalierManager.Palier> visible = new ArrayList<>();
        for (PalierManager.Palier palier : paliers.getPaliers()) {
            if (paliers.visible(uuid, palier)) visible.add(palier);
        }
        int perPage = Layout.capacity(size, perRow());
        int pages = Math.max(1, (visible.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);
        List<PalierManager.Palier> shown = visible.subList(Math.min(visible.size(), page * perPage), Math.min(visible.size(), (page + 1) * perPage));
        List<Integer> cells = Layout.centred(shown.size(), size, perRow());
        for (int i = 0; i < shown.size() && i < cells.size(); i++) {
            PalierManager.Palier palier = shown.get(i);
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
            inventory.setItem(cells.get(i), withReward(cfg.item("gui.paliers." + state, values), palier, state));
        }

        back(() -> new MainMenuGUI(player, plugin).open(true));
        pageButtons(page, pages, delta -> {
            page += delta;
            inventory.clear();
            build();
            cfg.play(player, "navigation", Sound.ITEM_BOOK_PAGE_TURN);
        });
        frame();
    }

    /**
     * La ligne %shde_reward% de la description devient les lignes de la récompense du palier : ligne 'reward_line' de
     * l'état (done, next, locked), sinon gui.paliers.reward_line.
     */
    private ItemStack withReward(ItemStack item, PalierManager.Palier palier, String state) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore()) return item;
        String rewardLine = plugin.getConfig().getString("gui.paliers." + state + ".reward_line",
            plugin.getConfig().getString("gui.paliers.reward_line", "&8• %reward%"));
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
