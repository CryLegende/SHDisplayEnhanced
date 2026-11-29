package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PalierManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PlayerManager;
import org.Cry_Legende.sHDisplayEnhanced.model.CollectionItem;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Menu principal /deco : séries, fusion, vente et paliers, la collection du joueur en haut (sa tête), vitres d'accent
 * sur les cases gui.main_menu.accents.
 */
public class MainMenuGUI extends AbstractGUI {

    private static final String ITEMS = "gui.main_menu.items.";

    private final SHDisplayEnhanced plugin;

    public MainMenuGUI(Player player, SHDisplayEnhanced plugin) {
        super(player, Math.max(9, plugin.getConfig().getInt("gui.main_menu.size", 27) / 9 * 9), plugin.getConfigManager().getMainMenuTitle());
        this.plugin = plugin;
    }

    @Override
    public void open(boolean navigation) {
        super.open(navigation);
        plugin.getPalierManager().check(player);
    }

    @Override
    protected void build() {
        actions.clear();
        ConfigManager cfg = plugin.getConfigManager();
        Map<String, String> values = values(player, plugin);

        put("collections", 10, values, () -> new CollectionsListGUI(player, plugin).open(true));
        if (plugin.getFusionManager().isEnabled()) {
            put("fusion", 12, values, () -> new FusionGUI(player, plugin).open(true));
        }
        put("shop", 14, values, () -> new ShopGUI(player, plugin).open(true));
        if (plugin.getPalierManager().isEnabled()) {
            put("paliers", 16, values, () -> new PaliersGUI(player, plugin).open(true));
        }
        int statsSlot = cfg.slot(ITEMS + "stats", 4);
        if (statsSlot >= 0 && statsSlot < inventory.getSize()) {
            inventory.setItem(statsSlot, statsItem(player, plugin, values));
        }
        accents(plugin.getConfig().getIntegerList("gui.main_menu.accents"));
        frame();
    }

    private void put(String key, int defaultSlot, Map<String, String> values, Runnable open) {
        ConfigManager cfg = plugin.getConfigManager();
        if (plugin.getConfig().getConfigurationSection(ITEMS + key) == null) return;
        int slot = cfg.slot(ITEMS + key, defaultSlot);
        if (slot < 0 || slot >= inventory.getSize()) return;
        inventory.setItem(slot, cfg.item(ITEMS + key, values));
        actions.put(slot, e -> open.run());
    }

    /** « Votre collection » : objet gui.main_menu.items.stats avec la tête du joueur (menu principal et liste des séries). */
    static ItemStack statsItem(Player player, SHDisplayEnhanced plugin, Map<String, String> values) {
        ItemStack statsItem = plugin.getConfigManager().item(ITEMS + "stats", values);
        ItemMeta statsMeta = statsItem.getItemMeta();
        if (statsMeta instanceof SkullMeta skullMeta) {
            skullMeta.setOwningPlayer(player);
            statsItem.setItemMeta(skullMeta);
        }
        return statsItem;
    }

    /** Variables %shde_*% des objets du menu principal pour ce joueur. */
    static Map<String, String> values(Player player, SHDisplayEnhanced plugin) {
        PlayerManager pm = plugin.getPlayerManager();
        UUID uuid = player.getUniqueId();
        int registered = pm.getRegisteredCount(uuid);
        ConfigManager cfg = plugin.getConfigManager();
        Map<String, String> values = new HashMap<>();
        values.put("%shde_global_progress%", String.valueOf(pm.getGlobalProgress(uuid)));
        values.put("%shde_collections_completed%", String.valueOf(pm.getTotalCollectionsCompleted(uuid)));
        values.put("%shde_collections_total%", String.valueOf(plugin.getCollectionManager().getAllCollections().size()));
        values.put("%shde_registered%", cfg.count(registered, "decoration_enregistree"));
        int ready = ready(player, plugin);
        values.put("%shde_ready_line%", ready == 0 ? "" : cfg.text("gui.main_menu.ready_line", "&a%ready% &7de votre inventaire attendent leur case.")
            .replace("%ready%", cfg.count(ready, "decoration")));
        values.put("%shde_fusion_count%", String.valueOf(plugin.getFusionManager().needed(1)));
        PalierManager.Palier next = plugin.getPalierManager().next(uuid, registered);
        values.put("%shde_next_palier%", next == null ? "" : String.valueOf(next.count()));
        values.put("%shde_next_palier_remaining%", next == null ? "0" : cfg.count(next.count() - registered, "decoration"));
        values.put("%shde_next_palier_line%", next == null
            ? cfg.text("gui.main_menu.paliers_all_done", "&aTous les paliers sont atteints.")
            : cfg.text("gui.main_menu.paliers_next", "&7Encore &e%remaining% &7avant le palier &e%palier%&7.")
                .replace("%remaining%", cfg.count(next.count() - registered, "decoration")).replace("%palier%", String.valueOf(next.count()))
                .replace("%reward%", next.reward().isEmpty() ? "" : next.reward().get(0)));
        return values;
    }

    /** Décorations de l'inventaire pas encore enregistrées (une par décoration différente). */
    private static int ready(Player player, SHDisplayEnhanced plugin) {
        Set<String> seen = new HashSet<>();
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            CollectionItem decoration = plugin.getCollectionManager().identify(stack);
            if (decoration != null && !plugin.getPlayerManager().hasCompleted(player.getUniqueId(), decoration.getCollectionId(), decoration.getId())) {
                seen.add(decoration.getFullId());
            }
        }
        return seen.size();
    }
}
