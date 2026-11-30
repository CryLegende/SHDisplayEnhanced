package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PalierManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PlayerManager;
import org.Cry_Legende.sHDisplayEnhanced.network.NetworkDisplay;
import org.Cry_Legende.sHDisplayEnhanced.model.Collection;
import org.Cry_Legende.sHDisplayEnhanced.model.CollectionItem;
import org.Cry_Legende.sHDisplayEnhanced.utils.ItemUtils;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Menu d'une série. En disposition « auto » (gui.collection.disposition), les décorations se rangent par rang puis par
 * leur 'slot', centrées, et le menu prend 5 ou 6 lignes selon leur nombre ; en disposition « fichier », chacune est sur
 * sa case 'slot' dans un menu de la taille 'gui.size' de la série.
 */
public class SingleCollectionGUI extends AbstractGUI {

    private static final String REWARDS = "%shde_rewards%";

    private final Collection collection;
    private final SHDisplayEnhanced plugin;
    private final PlayerManager playerManager;
    private final ConfigManager configManager;
    /** Case de chaque décoration dans ce menu. */
    private final Map<CollectionItem, Integer> cells = new HashMap<>();
    /** Case dont l'enregistrement sans curseur attend un second clic, et jusqu'à quand. */
    private int pendingSlot = -1;
    private long pendingUntil;

    public SingleCollectionGUI(Player player, Collection collection, SHDisplayEnhanced plugin) {
        super(player, size(collection, plugin), collection.getGuiTitle());
        this.collection = collection;
        this.plugin = plugin;
        this.playerManager = plugin.getPlayerManager();
        this.configManager = plugin.getConfigManager();
    }

    private static boolean fromFile(SHDisplayEnhanced plugin) {
        return "fichier".equalsIgnoreCase(plugin.getConfig().getString("gui.collection.disposition", "auto").trim());
    }

    private static int size(Collection collection, SHDisplayEnhanced plugin) {
        if (fromFile(plugin)) return collection.getGuiSize();
        return Layout.centredSize(Math.max(1, collection.getCollectionItems().size()), perRow());
    }

    @Override
    protected void build() {
        actions.clear();
        cells.clear();

        for (Map.Entry<Integer, ItemStack> entry : collection.getDecorativeItems().entrySet()) {
            if (entry.getKey() >= 0 && entry.getKey() < inventory.getSize()) {
                inventory.setItem(entry.getKey(), entry.getValue());
            }
        }

        // par rang, puis dans l'ordre des cases du fichier
        List<CollectionItem> ordered = new ArrayList<>(collection.getCollectionItems().values());
        ordered.sort(Comparator.comparingInt(CollectionItem::getRank).thenComparingInt(CollectionItem::getSlot)
            .thenComparing(CollectionItem::getId));
        if (fromFile(plugin)) {
            ordered.forEach(item -> cells.put(item, item.getSlot()));
        } else {
            List<Integer> slots = Layout.centred(ordered.size(), inventory.getSize(), perRow());
            for (int i = 0; i < ordered.size() && i < slots.size(); i++) {
                cells.put(ordered.get(i), slots.get(i));
            }
        }

        for (CollectionItem collectionItem : ordered) {
            Integer cell = cells.get(collectionItem);
            if (cell == null || cell < 0 || cell >= inventory.getSize()) continue;
            if (playerManager.hasCompleted(player.getUniqueId(), collection.getId(), collectionItem.getId())) {
                addUnlockedItem(collectionItem, cell);
            } else {
                addLockedItem(collectionItem, cell);
            }
        }

        if (collection.getRewardDisplayLore() != null && !collection.getRewardDisplayLore().isEmpty()) {
            int slot = configManager.slot("gui.collection.reward_info_item", 4);
            if (slot >= 0 && slot < inventory.getSize()) {
                inventory.setItem(slot, rewardItem());
            }
        }

        back(() -> new CollectionsListGUI(player, plugin).open(true));
        frame();
    }

    /**
     * Récompense de la série : description 'lore' (ou 'lore_done' une fois la série terminée, et l'objet brille),
     * dont la ligne %shde_rewards% devient les lignes de la récompense (gui.collection.reward_line) ; sans cette
     * ligne, la récompense s'ajoute à la fin.
     */
    private ItemStack rewardItem() {
        FileConfiguration config = plugin.getConfig();
        UUID uuid = player.getUniqueId();
        boolean done = playerManager.hasCompletedCollection(uuid, collection)
            || playerManager.hasMark(uuid, PlayerManager.SERIES_PREFIX + collection.getId());
        String base = "gui.collection.reward_info_item.";
        List<String> template = done && config.isList(base + "lore_done") ? config.getStringList(base + "lore_done") : config.getStringList(base + "lore");
        String rewardLine = config.getString("gui.collection.reward_line", "&7- %reward%");
        List<String> rewards = new ArrayList<>();
        collection.getRewardDisplayLore().forEach(line -> rewards.add(ChatColor.translateAlternateColorCodes('&', rewardLine.replace("%reward%", line))));

        List<String> lore = new ArrayList<>();
        boolean placed = false;
        for (String line : template) {
            if (ChatColor.stripColor(line).contains(REWARDS)) {
                lore.addAll(rewards);
                placed = true;
            } else {
                lore.add(ChatColor.translateAlternateColorCodes('&', line));
            }
        }
        if (!placed) lore.addAll(rewards);

        ItemStack rewardInfo = configManager.getRewardInfoItem();
        ItemMeta meta = rewardInfo.getItemMeta();
        if (meta != null) {
            meta.setLore(ConfigManager.withoutDoubleBlanks(lore));
            if (done && config.getBoolean(base + "glint_done", true)) {
                meta.setEnchantmentGlintOverride(true);
            }
            rewardInfo.setItemMeta(meta);
        }
        return rewardInfo;
    }

    private void addUnlockedItem(CollectionItem collectionItem, int cell) {
        ItemStack unlockedDisplay = collectionItem.getItemStack().clone();
        ItemMeta meta = unlockedDisplay.getItemMeta();
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        long completionDate = playerManager.getCompletionDate(player.getUniqueId(), collection.getId(), collectionItem.getId());
        String pattern = plugin.getConfig().getString("gui.collection.date_format", "dd/MM/yyyy");
        String formattedDate;
        try {
            formattedDate = new SimpleDateFormat(pattern).format(new Date(completionDate));
        } catch (IllegalArgumentException e) {
            formattedDate = new SimpleDateFormat("dd/MM/yyyy").format(new Date(completionDate));
        }
        for (String line : configManager.getUnlockedLore()) {
            lore.add(ChatColor.translateAlternateColorCodes('&', line.replace("%date%", formattedDate)));
        }
        meta.setLore(lore);
        unlockedDisplay.setItemMeta(meta);
        inventory.setItem(cell, unlockedDisplay);
    }

    private void addLockedItem(CollectionItem collectionItem, int cell) {
        ItemStack lockedDisplay = configManager.getLockedItem().clone();
        ItemMeta meta = lockedDisplay.getItemMeta();
        String requiredItemName = collectionItem.getDisplayName();
        int heldSlot = heldSlot(collectionItem);
        boolean pending = heldSlot >= 0 && pendingSlot == cell && System.currentTimeMillis() < pendingUntil;
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', configManager.getLockedItemName().replace("%item_name%", requiredItemName)));
        List<String> lore = new ArrayList<>();
        for (String line : configManager.getLockedItemLore()) {
            if (line.contains("%item_sources%")) {
                // d'où vient la décoration : lignes de la série (sources:) ou du rang (gui.collection.sources.<rang>)
                for (String source : sources(collectionItem)) {
                    lore.add(ChatColor.translateAlternateColorCodes('&', line.replace("%item_sources%", source)));
                }
                continue;
            }
            lore.add(ChatColor.translateAlternateColorCodes('&', line.replace("%item_name%", requiredItemName)));
        }
        if (heldSlot >= 0) {
            List<String> extra = plugin.getConfig().getStringList(pending ? "gui.collection.held_confirm_lore" : "gui.collection.held_lore");
            extra.forEach(line -> lore.add(ChatColor.translateAlternateColorCodes('&', line)));
            meta.setEnchantmentGlintOverride(true);
        }
        meta.setLore(ConfigManager.withoutDoubleBlanks(lore));
        lockedDisplay.setItemMeta(meta);
        inventory.setItem(cell, lockedDisplay);

        actions.put(cell, (event) -> {
            // Avec SHNetwork, les décorations du joueur viennent de la base : avant leur lecture, rien ne s'enregistre
            NetworkDisplay network = plugin.getNetwork();
            if (network != null && !network.isLoaded(player.getUniqueId())) {
                configManager.play(player, "refus", Sound.ENTITY_VILLAGER_NO);
                player.sendMessage(plugin.message("data_loading"));
                return;
            }

            ItemStack cursorItem = event.getCursor();
            if (cursorItem != null && cursorItem.getType() != Material.AIR) {
                if (ItemUtils.matches(cursorItem, collectionItem, configManager.getIdentifierKey())) {
                    completeItem(collectionItem, cursorItem);
                } else {
                    configManager.play(player, "refus", Sound.ENTITY_VILLAGER_NO);
                    player.sendMessage(plugin.message("wrong_item").replace("%item%", requiredItemName));
                }
                return;
            }

            // Curseur vide : la copie de l'inventaire s'enregistre au second clic
            int slot = heldSlot(collectionItem);
            if (slot < 0) {
                configManager.play(player, "refus", Sound.ENTITY_VILLAGER_NO);
                player.sendMessage(plugin.message("cursor_item_required").replace("%item%", requiredItemName));
                return;
            }
            if (pendingSlot != cell || System.currentTimeMillis() >= pendingUntil) {
                pendingSlot = cell;
                pendingUntil = System.currentTimeMillis() + confirmMillis();
                configManager.play(player, "clic", configManager.getClickSound());
                refresh();
                return;
            }
            pendingSlot = -1;
            completeItem(collectionItem, player.getInventory().getItem(slot));
            // la case vidée ou diminuée est renvoyée au joueur
            ItemStack left = player.getInventory().getItem(slot);
            player.getInventory().setItem(slot, left == null || left.getAmount() <= 0 ? null : left);
        });
    }

    /** Case de l'inventaire du joueur qui porte cette décoration, ou -1. */
    private int heldSlot(CollectionItem decoration) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length; i++) {
            if (ItemUtils.matches(contents[i], decoration, configManager.getIdentifierKey())) return i;
        }
        return -1;
    }

    /** %doubles% = doubles du rang en dessous qu'une fusion demande (fusion.nombre-par-rang), toujours à jour. */
    private List<String> sources(CollectionItem decoration) {
        List<String> lines = !collection.getSources().isEmpty() ? collection.getSources()
            : plugin.getConfig().getStringList("gui.collection.sources." + decoration.getRank());
        String doubles = String.valueOf(plugin.getFusionManager().needed(Math.max(1, decoration.getRank() - 1)));
        List<String> out = new java.util.ArrayList<>(lines.size());
        for (String line : lines) out.add(line.replace("%doubles%", doubles));
        return out;
    }

    private void completeItem(CollectionItem collectionItem, ItemStack itemToConsume) {
        UUID uuid = player.getUniqueId();
        playerManager.setCompleted(uuid, collection.getId(), collectionItem.getId());

        // Retire la décoration enregistrée (curseur ou inventaire)
        itemToConsume.setAmount(itemToConsume.getAmount() - 1);

        refresh();

        int registered = playerManager.getRegisteredCount(uuid);
        PalierManager paliers = plugin.getPalierManager();
        // un palier atteint maintenant s'annonce lui-même (son et message), avec le suivant
        boolean reaching = paliers.isEnabled() && paliers.getPaliers().stream()
            .anyMatch(p -> p.count() <= registered && !playerManager.hasPalier(uuid, p.count()));
        if (!reaching) {
            configManager.play(player, "enregistrement", Sound.ENTITY_EXPERIENCE_ORB_PICKUP);
        }
        PalierManager.Palier next = paliers.isEnabled() && !reaching ? paliers.next(uuid, registered) : null;
        String message = next == null ? plugin.message("item_registered") : plugin.message("item_registered_next")
            .replace("%remaining%", configManager.count(next.count() - registered, "decoration"))
            .replace("%reward%", ChatColor.translateAlternateColorCodes('&', next.reward().isEmpty() ? "" : next.reward().get(0)))
            .replace("%palier%", String.valueOf(next.count()));
        player.sendMessage(message.replace("%item%", collectionItem.getDisplayName())
            .replace("%registered%", configManager.count(registered, "decoration_enregistree")));
        paliers.check(player);

        if (playerManager.hasCompletedCollection(uuid, collection)) {
            NetworkDisplay network = plugin.getNetwork();
            if (network != null) {
                // Avec SHNetwork, la base décide quel serveur donne la récompense, une seule fois
                network.completeSeries(player, collection);
            } else if (!playerManager.hasMark(uuid, PlayerManager.SERIES_PREFIX + collection.getId())) {
                // noté avant d'être donné : une décoration ajoutée plus tard à la série ne la redonne pas
                playerManager.recordMark(uuid, PlayerManager.SERIES_PREFIX + collection.getId());
                plugin.grantSeries(player, collection);
            }
        }
    }

    private void refresh() {
        // Sauvegarde la position du curseur car inventory.clear() peut l'affecter.
        ItemStack cursor = player.getItemOnCursor();
        inventory.clear();
        build();
        player.setItemOnCursor(cursor); // Restaure l'item sur le curseur
    }
}
