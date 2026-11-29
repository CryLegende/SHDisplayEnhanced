package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public abstract class AbstractGUI implements InventoryHolder {

    /** Dernier clic pris en compte de chaque joueur, tous menus confondus. */
    private static final Map<UUID, Long> LAST_CLICK = new ConcurrentHashMap<>();

    protected final Inventory inventory;
    protected final Player player;
    protected final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();

    public AbstractGUI(Player player, int size, String title) {
        this.player = player;
        this.inventory = Bukkit.createInventory(this, size, title);
    }

    protected abstract void build();

    /** Ouvre le menu sans bruit : l'ouverture par la commande ne fait rien entendre. */
    public void open() {
        open(false);
    }

    /**
     * @param navigation vrai quand le joueur vient d'un autre menu (sous-menu, retour) : joue le son sons.navigation
     */
    public void open(boolean navigation) {
        build();
        player.openInventory(inventory);
        if (navigation) {
            config().play(player, "navigation", Sound.ITEM_BOOK_PAGE_TURN);
        }
    }

    protected static ConfigManager config() {
        return SHDisplayEnhanced.getInstance().getConfigManager();
    }

    /**
     * Cadre du menu, posé une fois le contenu en place : vitres de contour sur le bord, vitres d'accent dans les
     * colonnes 2 et 8 des lignes du milieu. Les cases déjà prises gardent leur objet ; les autres restent vides.
     */
    protected void frame() {
        ConfigManager cfg = config();
        ItemStack border = cfg.getFillerItem();
        ItemStack accent = cfg.getAccentItem();
        int size = inventory.getSize();
        for (int slot = 0; slot < size; slot++) {
            if (inventory.getItem(slot) != null) continue;
            if (Layout.isBorder(slot, size)) {
                inventory.setItem(slot, border);
            } else if (accent != null && Layout.isAccent(slot, size)) {
                inventory.setItem(slot, accent.clone());
            }
        }
    }

    /** Vitre d'accent sur ces cases quand elles sont vides. */
    protected void accents(Iterable<Integer> slots) {
        ItemStack accent = config().getAccentItem();
        if (accent == null) return;
        for (int slot : slots) {
            if (slot >= 0 && slot < inventory.getSize() && inventory.getItem(slot) == null) {
                inventory.setItem(slot, accent.clone());
            }
        }
    }

    /** Bouton Retour sur la dernière ligne (colonne gui.navigation.back_button.colonne), qui ouvre ce menu. */
    protected void back(Runnable open) {
        int column = SHDisplayEnhanced.getInstance().getConfig().getInt("gui.navigation.back_button.colonne", 1);
        int slot = Layout.bottom(inventory.getSize(), column);
        inventory.setItem(slot, config().getBackButton());
        actions.put(slot, e -> open.run());
    }

    /**
     * Flèches de page (gui.shop_previous et gui.shop_next, variables %page% et %pages%) sur la dernière ligne, à leur
     * colonne ('colonne', 4 et 6 par défaut) ; turn reçoit -1 ou 1. Servent à la vente et aux paliers.
     */
    protected void pageButtons(int page, int pages, IntConsumer turn) {
        SHDisplayEnhanced plugin = SHDisplayEnhanced.getInstance();
        Map<String, String> values = new HashMap<>();
        values.put("%page%", String.valueOf(page + 1));
        values.put("%pages%", String.valueOf(pages));
        if (page > 0) {
            int slot = Layout.bottom(inventory.getSize(), plugin.getConfig().getInt("gui.shop_previous.colonne", 4));
            inventory.setItem(slot, config().item("gui.shop_previous", values));
            actions.put(slot, e -> turn.accept(-1));
        }
        if (page < pages - 1) {
            int slot = Layout.bottom(inventory.getSize(), plugin.getConfig().getInt("gui.shop_next.colonne", 6));
            inventory.setItem(slot, config().item("gui.shop_next", values));
            actions.put(slot, e -> turn.accept(1));
        }
    }

    /** Millisecondes pendant lesquelles un premier clic attend le second qui confirme. */
    protected static long confirmMillis() {
        return Math.max(1, SHDisplayEnhanced.getInstance().getConfig().getLong("gui.delai-confirmation-secondes", 5)) * 1000L;
    }

    /** Objets par ligne des listes (gui.par-ligne). */
    protected static int perRow() {
        return Layout.perRow(SHDisplayEnhanced.getInstance().getConfig().getInt("gui.par-ligne", 5));
    }

    /**
     * Un double-clic arrive comme deux clics plus un troisième « double » : seul le premier compte, et deux clics
     * d'un même joueur plus rapprochés que gui.delai-entre-clics-ms n'en font qu'un.
     */
    public void handleClick(InventoryClickEvent event) {
        if (event.getClick() == ClickType.DOUBLE_CLICK || !actions.containsKey(event.getSlot())) {
            return;
        }
        long now = System.currentTimeMillis();
        long delay = Math.max(0, SHDisplayEnhanced.getInstance().getConfig().getLong("gui.delai-entre-clics-ms", 300));
        Long last = LAST_CLICK.get(player.getUniqueId());
        if (last != null && now - last < delay) {
            return;
        }
        LAST_CLICK.put(player.getUniqueId(), now);
        actions.get(event.getSlot()).accept(event);
    }

    /** Oublie le dernier clic d'un joueur qui part. */
    public static void forget(UUID uuid) {
        LAST_CLICK.remove(uuid);
    }

    /** Ferme les menus /deco encore ouverts (arrêt ou déchargement du plugin : plus rien ne les protégerait). */
    public static void closeAll() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getOpenInventory().getTopInventory().getHolder(false) instanceof AbstractGUI) {
                online.closeInventory();
            }
        }
    }

    @NotNull
    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
