package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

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

    public void open() {
        build();
        player.openInventory(inventory);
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

    @NotNull
    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
