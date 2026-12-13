package ranzplugins.fantasy.listeners;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.RoleManager;
import ranzplugins.fantasy.skills.SkillType;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashSet;
import java.util.Set;

/**
 * Strict anti-drop / anti-dupe / anti-storage protection for skill items
 * tagged via PDC ({@code fantasy_skill_id}).
 *
 * <p>Rules enforced:
 * <ul>
 *   <li>Skill items cannot be dropped by players.</li>
 *   <li>Skill items cannot be placed as blocks (right-click on a block).</li>
 *   <li>Skill items cannot be moved into chests, barrels, shulkers, hoppers,
 *       furnaces, brewing stands, anvils, crafters, item frames, armor stands,
 *       or bundles.</li>
 *   <li>Skill items cannot be picked up off the ground (e.g. by other players).</li>
 *   <li>Max 1 copy per skill ID per inventory — duplicate stacks are collapsed
 *       automatically on every inventory interaction.</li>
 * </ul>
 */
public class ItemProtectionListener implements Listener {

  private final Main plugin;

  public ItemProtectionListener(Main plugin) {
    this.plugin = plugin;
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onDrop(PlayerDropItemEvent e) {
    if (plugin.getItemManager().isSkillItem(e.getItemDrop().getItemStack())) {
      e.setCancelled(true);
      e.getPlayer().sendMessage("§cYou cannot drop Fantasy skill items.");
      dedupe(e.getPlayer());
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onPlace(BlockPlaceEvent e) {
    ItemStack inHand = e.getItemInHand();
    if (plugin.getItemManager().isSkillItem(inHand)) {
      e.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onPickup(EntityPickupItemEvent e) {
    if (!(e.getEntity() instanceof Player p)) return;
    Item item = e.getItem();
    if (plugin.getItemManager().isSkillItem(item.getItemStack())) {
      // Block pickup entirely — skill items are only granted by the auto-delivery.
      e.setCancelled(true);
      // Auto-remove the dropped skill item from the world (anti-dupe).
      try { item.remove(); } catch (Throwable ignored) {}
      dedupe(p);
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onItemSpawn(ItemSpawnEvent e) {
    // Defensive: if a skill item somehow spawned in the world (e.g. via death
    // drops we missed), remove it immediately.
    if (plugin.getItemManager().isSkillItem(e.getEntity().getItemStack())) {
      e.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onInventoryMove(InventoryMoveItemEvent e) {
    if (plugin.getItemManager().isSkillItem(e.getItem())) {
      e.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onInteractEntity(PlayerInteractEntityEvent e) {
    // Block placing skill items on item frames or armor stands.
    ItemStack inHand = e.getPlayer().getInventory().getItemInMainHand();
    ItemStack offHand = e.getPlayer().getInventory().getItemInOffHand();
    boolean skillInMain = plugin.getItemManager().isSkillItem(inHand);
    boolean skillInOff = plugin.getItemManager().isSkillItem(offHand);
    if (skillInMain || skillInOff) {
      String type = e.getRightClicked().getType().name();
      if (type.contains("ITEM_FRAME") || type.contains("ARMOR_STAND")
          || type.contains("GLOW_ITEM_FRAME")) {
        e.setCancelled(true);
        e.getPlayer().sendMessage("§cYou cannot place skill items on entities.");
      }
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onInventoryClick(InventoryClickEvent e) {
    if (!(e.getWhoClicked() instanceof Player p)) return;

    // Bundle insertion/extraction can occur in the player's own inventory,
    // so protect it separately from container inventory checks.
    try {
      ItemStack currentItem = e.getCurrentItem();
      ItemStack cursorItem = e.getCursor();
      boolean bundleClick = (currentItem != null && currentItem.getType() == Material.BUNDLE)
          || (cursorItem != null && cursorItem.getType() == Material.BUNDLE);
      if (bundleClick && (plugin.getItemManager().isSkillItem(currentItem)
          || plugin.getItemManager().isSkillItem(cursorItem))) {
        e.setCancelled(true);
        return;
      }
    } catch (Throwable ignored) {}

    // If the top inventory is a non-player container, block any movement
    // of skill items in/out.
    var top = e.getView().getTopInventory();
    InventoryHolder holder = top == null ? null : top.getHolder();
    boolean topIsContainer = isContainer(holder);
    if (topIsContainer) {
      ItemStack current = e.getCurrentItem();
      ItemStack cursor = e.getCursor();
      if (plugin.getItemManager().isSkillItem(current)
          || plugin.getItemManager().isSkillItem(cursor)) {
        // Allow shift-click only when destination is the player's own inventory.
        if (e.getClick() == ClickType.SHIFT_LEFT || e.getClick() == ClickType.SHIFT_RIGHT) {
          if (plugin.getItemManager().isSkillItem(current)) {
            e.setCancelled(true);
          }
        } else {
          // Any click moving a skill item into a container is blocked.
          if (e.getClickedInventory() != null && e.getClickedInventory().getType() != InventoryType.PLAYER) {
            e.setCancelled(true);
          }
        }
      }
      // Block HOTBAR_SWAP / clone on skill items too.
      if (e.getAction() == InventoryAction.HOTBAR_SWAP
          || e.getAction() == InventoryAction.HOTBAR_MOVE_AND_READD) {
        if (plugin.getItemManager().isSkillItem(current)) {
          e.setCancelled(true);
        }
      }
    }
    // Always attempt dedupe after every click in a player's inventory.
    try { dedupe(p); } catch (Throwable ignored) {}
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onInventoryDrag(InventoryDragEvent e) {
    if (!(e.getWhoClicked() instanceof Player)) return;
    var top = e.getView().getTopInventory();
    InventoryHolder holder = top == null ? null : top.getHolder();
    boolean topIsContainer = isContainer(holder);
    if (!topIsContainer) return;
    // Block drag if any slot in the top container is being targeted with a skill item.
    ItemStack cursor = e.getCursor();
    if (plugin.getItemManager().isSkillItem(cursor)) {
      for (int slot : e.getRawSlots()) {
        if (slot < top.getSize()) {
          e.setCancelled(true);
          return;
        }
      }
    }
    // Also block dragging skill items that are already in the top container.
    for (ItemStack stack : e.getNewItems().values()) {
      if (plugin.getItemManager().isSkillItem(stack)) {
        e.setCancelled(true);
        return;
      }
    }
  }

  /** Returns true if the holder is any non-player storage container. */
  private boolean isContainer(InventoryHolder h) {
    if (h == null) return false;
    String type = h.getClass().getSimpleName();
    return type.contains("Chest") || type.contains("Barrel") || type.contains("Shulker")
        || type.contains("Hopper") || type.contains("Dropper") || type.contains("Dispenser")
        || type.contains("Furnace") || type.contains("Brewing") || type.contains("Anvil")
        || type.contains("Crafter") || type.contains("Crafting") || type.contains("Stonecutter")
        || type.contains("Cartography") || type.contains("Grindstone") || type.contains("Loom")
        || type.contains("Smithing");
  }

  /**
   * Collapses any duplicate stacks of the same skill ID in the player's
   * main inventory — at most ONE copy per skill is allowed. Any stack with
   * amount > 1 is reduced to 1; any second occurrence of the same skill ID
   * is removed.
   */
  private void dedupe(Player p) {
    if (p == null || !p.isOnline()) return;
    try {
      var inv = p.getInventory();
      Set<SkillType> seen = new HashSet<>();
      ItemStack[] contents = inv.getContents();
      for (int i = 0; i < contents.length; i++) {
        ItemStack s = contents[i];
        SkillType type = plugin.getItemManager().getSkillType(s);
        if (type == null) continue;
        if (s.getAmount() > 1) {
          s.setAmount(1);
          inv.setItem(i, s);
        }
        if (seen.contains(type)) {
          inv.setItem(i, null);
        } else {
          seen.add(type);
        }
      }
      // Also strip skill items from non-Speedrunner players entirely.
      if (plugin.getRoleManager().getRole(p) != RoleManager.Role.SPEEDRUNNER) {
        plugin.getItemManager().removeAllSkillItems(p);
      }
    } catch (Throwable ignored) {}
  }
}
