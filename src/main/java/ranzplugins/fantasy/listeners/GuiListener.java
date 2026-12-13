package ranzplugins.fantasy.listeners;

import ranzplugins.fantasy.Main;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

/**
 * Protects the Skills GUI inventory from being looted, dragged, or moved
 * into other containers. Clicks on a skill slot cast the skill for the
 * inventory owner; everything else is cancelled.
 */
public class GuiListener implements Listener {

  private final Main plugin;

  public GuiListener(Main plugin) {
    this.plugin = plugin;
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onClick(InventoryClickEvent e) {
    Inventory top = e.getView().getTopInventory();
    if (!plugin.getGuiManager().isGuiInventory(top)) return;
    // Always cancel to prevent any item movement.
    e.setCancelled(true);
    if (e.getWhoClicked() instanceof Player p) {
      // Only handle clicks inside the top GUI inventory.
      if (e.getClickedInventory() != null && e.getClickedInventory().equals(top)) {
        plugin.getGuiManager().handleSlotClick(p, top, e.getRawSlot());
      }
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onDrag(InventoryDragEvent e) {
    Inventory top = e.getView().getTopInventory();
    if (!plugin.getGuiManager().isGuiInventory(top)) return;
    // Always cancel drags inside the GUI.
    e.setCancelled(true);
  }

  @EventHandler
  public void onClose(InventoryCloseEvent e) {
    Inventory top = e.getInventory();
    if (plugin.getGuiManager().isGuiInventory(top)) {
      plugin.getGuiManager().close(top);
    }
  }
}
