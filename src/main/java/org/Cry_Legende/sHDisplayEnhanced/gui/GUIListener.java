package org.Cry_Legende.sHDisplayEnhanced.gui;

import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.bukkit.Bukkit;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;

public class GUIListener implements Listener {

    /** Paquet des menus : un menu d'une copie précédente du plugin (rechargement à chaud) a une classe de ce paquet. */
    private static final String GUI_PACKAGE = AbstractGUI.class.getPackageName() + ".";

    /**
     * Menu /deco ouvert avant un rechargement à chaud du plugin : sa classe vient de l'ancienne copie et n'est plus une
     * AbstractGUI d'ici. Plus rien n'y est protégé : tout clic est annulé et le menu se ferme.
     */
    private static boolean stale(InventoryHolder holder) {
        return holder != null && !(holder instanceof AbstractGUI) && holder.getClass().getName().startsWith(GUI_PACKAGE);
    }

    private static void close(HumanEntity who) {
        Bukkit.getScheduler().runTask(SHDisplayEnhanced.getInstance(), () -> who.closeInventory());
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        InventoryHolder topHolder = event.getInventory().getHolder(false);
        if (stale(topHolder)) {
            event.setCancelled(true);
            close(event.getWhoClicked());
            return;
        }
        if (!(topHolder instanceof AbstractGUI gui)) {
            return;
        }

        // Le double-clic dans l'inventaire du joueur rassemble les items identiques, GUI compris : on l'interdit
        if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            event.setCancelled(true);
            return;
        }

        // Shift + clic dans l'inventaire du joueur enverrait l'objet dans le menu, où il serait perdu
        if (event.getClickedInventory() != null && !(event.getClickedInventory().getHolder(false) instanceof AbstractGUI)
            && event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            event.setCancelled(true);
            return;
        }

        // Dans le menu, rien ne se prend ni ne se pose librement : seules les actions des boutons ont lieu
        if (event.getClickedInventory() != null && event.getClickedInventory().getHolder(false) instanceof AbstractGUI) {
            event.setCancelled(true);
            gui.handleClick(event);
        }
        // Un clic simple dans l'inventaire du joueur garde son effet normal (prendre un objet sur le curseur)
    }

    // Un glisser-déposer au-dessus du GUI y déposerait des items, perdus à la fermeture
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder(false);
        if (stale(holder)) {
            event.setCancelled(true);
            close(event.getWhoClicked());
            return;
        }
        if (!(holder instanceof AbstractGUI)) {
            return;
        }
        int topSize = event.getInventory().getSize();
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < topSize) {
                event.setCancelled(true);
                return;
            }
        }
    }
}
