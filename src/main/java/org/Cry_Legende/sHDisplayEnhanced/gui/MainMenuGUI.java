package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PalierManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PlayerManager;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class MainMenuGUI extends AbstractGUI {

    private static final String ITEMS = "gui.main_menu.items.";

    private final SHDisplayEnhanced plugin;

    public MainMenuGUI(Player player, SHDisplayEnhanced plugin) {
        super(player, Math.max(9, plugin.getConfig().getInt("gui.main_menu.size", 27)), plugin.getConfigManager().getMainMenuTitle());
        this.plugin = plugin;
    }

    @Override
    public void open() {
        super.open();
        plugin.getPalierManager().check(player);
    }

    @Override
    protected void build() {
        actions.clear();
        ConfigManager cfg = plugin.getConfigManager();

        ItemStack filler = cfg.getFillerItem();
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler);
        }

        Map<String, String> values = values();

        put("collections", 10, values, () -> new CollectionsListGUI(player, plugin).open());
        if (plugin.getFusionManager().isEnabled()) {
            put("fusion", 12, values, () -> new FusionGUI(player, plugin).open());
        }
        put("shop", 14, values, () -> new ShopGUI(player, plugin).open());
        if (plugin.getPalierManager().isEnabled()) {
            put("paliers", 16, values, () -> new PaliersGUI(player, plugin).open());
        }

        // Statistiques avec la tête du joueur
        ItemStack statsItem = cfg.item(ITEMS + "stats", values);
        ItemMeta statsMeta = statsItem.getItemMeta();
        if (statsMeta instanceof SkullMeta skullMeta) {
            skullMeta.setOwningPlayer(player);
            statsItem.setItemMeta(skullMeta);
        }
        inventory.setItem(cfg.slot(ITEMS + "stats", 22), statsItem);
    }

    private void put(String key, int defaultSlot, Map<String, String> values, Runnable open) {
        ConfigManager cfg = plugin.getConfigManager();
        if (plugin.getConfig().getConfigurationSection(ITEMS + key) == null) return;
        int slot = cfg.slot(ITEMS + key, defaultSlot);
        inventory.setItem(slot, cfg.item(ITEMS + key, values));
        actions.put(slot, e -> {
            cfg.play(player, "clic", cfg.getClickSound());
            open.run();
        });
    }

    private Map<String, String> values() {
        PlayerManager pm = plugin.getPlayerManager();
        UUID uuid = player.getUniqueId();
        int registered = pm.getRegisteredCount(uuid);
        ConfigManager cfg = plugin.getConfigManager();
        Map<String, String> values = new HashMap<>();
        values.put("%shde_global_progress%", String.valueOf(pm.getGlobalProgress(uuid)));
        values.put("%shde_collections_completed%", String.valueOf(pm.getTotalCollectionsCompleted(uuid)));
        values.put("%shde_collections_total%", String.valueOf(plugin.getCollectionManager().getAllCollections().size()));
        values.put("%shde_registered%", cfg.count(registered, "decoration_enregistree"));
        int ready = ready();
        values.put("%shde_ready_line%", ready == 0 ? "" : cfg.text("gui.main_menu.ready_line", "&a%ready% &7de votre inventaire attendent leur case.")
            .replace("%ready%", cfg.count(ready, "decoration")));
        values.put("%shde_fusion_count%", String.valueOf(plugin.getFusionManager().needed()));
        PalierManager.Palier next = plugin.getPalierManager().next(uuid, registered);
        values.put("%shde_next_palier%", next == null ? "" : String.valueOf(next.count()));
        values.put("%shde_next_palier_remaining%", next == null ? "0" : cfg.count(next.count() - registered, "decoration"));
        values.put("%shde_next_palier_line%", next == null
            ? plugin.getConfigManager().text("gui.main_menu.paliers_all_done", "&aTous les paliers sont atteints.")
            : plugin.getConfigManager().text("gui.main_menu.paliers_next", "&7Encore &e%remaining% &7avant le palier &e%palier%&7.")
                .replace("%remaining%", cfg.count(next.count() - registered, "decoration")).replace("%palier%", String.valueOf(next.count()))
                .replace("%reward%", next.reward().isEmpty() ? "" : next.reward().get(0)));
        return values;
    }

    /** Décorations de l'inventaire pas encore enregistrées (une par décoration différente). */
    private int ready() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            org.Cry_Legende.sHDisplayEnhanced.model.CollectionItem decoration = plugin.getCollectionManager().identify(stack);
            if (decoration != null && !plugin.getPlayerManager().hasCompleted(player.getUniqueId(), decoration.getCollectionId(), decoration.getId())) {
                seen.add(decoration.getFullId());
            }
        }
        return seen.size();
    }
}
