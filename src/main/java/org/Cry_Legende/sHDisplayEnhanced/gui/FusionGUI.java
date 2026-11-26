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
 * Menu de fusion : un bouton par rang de départ, avec les doubles que le joueur a sur lui et ceux qu'une fusion
 * prendrait. À partir de fusion.confirmation-a-partir-du-rang, un second clic confirme. Les boutons sont sur les cases
 * gui.fusion.cases, ou centrés sur la ligne du milieu.
 */
public class FusionGUI extends AbstractGUI {

    private static final String USES = "%shde_uses%";

    private final SHDisplayEnhanced plugin;
    /** Rang dont la fusion attend un second clic, et jusqu'à quand. */
    private int pendingRank;
    private long pendingUntil;

    public FusionGUI(Player player, SHDisplayEnhanced plugin) {
        super(player, Math.max(27, Math.min(54, plugin.getConfig().getInt("gui.fusion.size", 45) / 9 * 9)),
            plugin.getConfigManager().text("gui.fusion.title", "&8&lDécorations &8| Fusion"));
        this.plugin = plugin;
    }

    @Override
    protected void build() {
        actions.clear();
        ConfigManager cfg = plugin.getConfigManager();
        FusionManager fusion = plugin.getFusionManager();

        Map<String, String> info = new HashMap<>();
        info.put("%needed%", String.valueOf(fusion.needed()));
        int infoSlot = cfg.slot("gui.fusion.info", 4);
        if (infoSlot >= 0 && infoSlot < inventory.getSize()) {
            inventory.setItem(infoSlot, cfg.item("gui.fusion.info", info));
        }

        // un bouton par rang de départ, sur les cases gui.fusion.cases (sinon centrés sur la ligne du milieu)
        int buttons = fusion.maxRank() - 1;
        List<Integer> slots = plugin.getConfig().getIntegerList("gui.fusion.cases");
        if (slots.size() < buttons) {
            slots = Layout.spaced(buttons, inventory.getSize());
        }
        for (int rank = 1; rank <= buttons; rank++) {
            int slot = slots.get(rank - 1);
            if (slot < 0 || slot >= inventory.getSize()) continue;
            int fromRank = rank;
            inventory.setItem(slot, button(fromRank));
            actions.put(slot, e -> click(fromRank));
        }

        back(() -> new MainMenuGUI(player, plugin).open());
        frame();
    }

    private String stars(int rank) {
        return plugin.getConfig().getString("gui.rangs." + rank, "&7" + "✯".repeat(Math.max(1, rank)));
    }

    private boolean pending(int rank) {
        return pendingRank == rank && System.currentTimeMillis() < pendingUntil;
    }

    private ItemStack button(int rank) {
        ConfigManager cfg = plugin.getConfigManager();
        FusionManager fusion = plugin.getFusionManager();
        FusionManager.Doubles doubles = fusion.doubles(player, rank);
        int needed = fusion.needed();
        boolean complete = fusion.complete(player, rank);
        boolean ready = !complete && doubles.total() >= needed;

        Map<String, String> values = new HashMap<>();
        values.put("%from%", stars(rank));
        values.put("%to%", stars(rank + 1));
        values.put("%needed%", String.valueOf(needed));
        values.put("%have%", cfg.count(doubles.total(), "double"));
        String state;
        if (complete) {
            state = plugin.getConfig().getString("gui.fusion.complete", "&8&o(( &7&oVous avez déjà toutes les %to% &8&o))");
        } else if (!ready) {
            state = plugin.getConfig().getString("gui.fusion.missing", "&8&o(( &c&oIl vous manque %missing% &8&o))")
                .replace("%missing%", cfg.count(needed - doubles.total(), "double"));
        } else if (pending(rank)) {
            state = plugin.getConfig().getString("gui.fusion.confirm", "&8&o(( &6&oCliquez encore pour confirmer &8&o))");
        } else {
            state = plugin.getConfig().getString("gui.fusion.ready", "&8&o(( &a&oCliquez pour fusionner &8&o))");
        }
        values.put("%state%", state.replace("%to%", stars(rank + 1)));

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
        meta.setLore(ConfigManager.withoutDoubleBlanks(lore));
        meta.setEnchantmentGlintOverride(ready);
        item.setItemMeta(meta);
        return item;
    }

    private void click(int rank) {
        ConfigManager cfg = plugin.getConfigManager();
        FusionManager fusion = plugin.getFusionManager();
        int confirmFrom = plugin.getConfig().getInt("fusion.confirmation-a-partir-du-rang", 3);
        boolean ready = !fusion.complete(player, rank) && fusion.doubles(player, rank).total() >= fusion.needed();
        if (ready && rank >= confirmFrom && !pending(rank)) {
            pendingRank = rank;
            pendingUntil = System.currentTimeMillis() + confirmMillis();
            cfg.play(player, "clic", cfg.getClickSound());
            refresh();
            return;
        }
        pendingRank = 0;
        FusionManager.Result result = fusion.fuse(player, rank);
        if (result.status() != FusionManager.Status.DONE) {
            cfg.play(player, "refus", Sound.ENTITY_VILLAGER_NO);
            String key = switch (result.status()) {
                case COMPLETE -> "fusion_complete";
                case NO_ROOM -> "fusion_full";
                case FAILED -> "fusion_failed";
                default -> "fusion_missing";
            };
            player.sendMessage(plugin.message(key)
                .replace("%needed%", cfg.count(fusion.needed(), "double"))
                .replace("%from%", ChatColor.translateAlternateColorCodes('&', stars(rank)))
                .replace("%to%", ChatColor.translateAlternateColorCodes('&', stars(rank + 1))));
            refresh();
            return;
        }
        CollectionItem won = result.item();
        cfg.play(player, "fusion", Sound.BLOCK_SMITHING_TABLE_USE);
        player.sendMessage(plugin.message("fusion_done").replace("%item%", won.getDisplayName()));
        if (won.getRank() >= plugin.getConfig().getInt("fusion.titre-a-partir-du-rang", 3)) {
            plugin.showTitle(player, "fusion", Map.of("%item%", won.getDisplayName()));
        }
        refresh();
    }

    private void refresh() {
        inventory.clear();
        build();
    }
}
