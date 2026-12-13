package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.skills.SkillType;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Interactive Skills GUI for Speedrunners. Lists every skill as a clickable
 * icon; clicking a skill casts it directly (subject to role/cooldown/match
 * rules). Slots are protected by GuiListener so players cannot take the
 * display icons out.
 */
public class GuiManager {

  public static final String TITLE = ChatColor.DARK_PURPLE + "" + ChatColor.BOLD + "Fantasy Skills";

  private final Main plugin;
  /** Tracks which player owns each open GUI inventory, by inventory hashCode. */
  private final ConcurrentHashMap<Integer, UUID> openInventories = new ConcurrentHashMap<>();

  public GuiManager(Main plugin) {
    this.plugin = plugin;
  }

  public void openFor(Player p) {
    if (p == null || !p.isOnline()) return;
    try {
      Inventory inv = Bukkit.createInventory(null, 9, TITLE);
      int slot = 0;
      for (SkillType type : SkillType.values()) {
        ItemStack icon = buildIcon(p, type);
        if (icon != null) inv.setItem(slot++, icon);
      }
      p.openInventory(inv);
      openInventories.put(inv.hashCode(), p.getUniqueId());
    } catch (Throwable t) {
      plugin.getLogger().warning("Failed to open GUI: " + t.getMessage());
    }
  }

  private ItemStack buildIcon(Player p, SkillType type) {
    ItemStack base = plugin.getItemManager().createSkillItem(type);
    if (base == null) {
      base = new ItemStack(Material.BARRIER);
    }
    ItemMeta meta = base.getItemMeta();
    if (meta != null) {
      List<String> lore = Arrays.asList(
          ChatColor.GRAY + type.getDescription(),
          ChatColor.DARK_GRAY + "Click to cast",
          ChatColor.DARK_GRAY + "Skill: " + type.name()
      );
      meta.setLore(lore);
      meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
      base.setItemMeta(meta);
    }
    return base;
  }

  public boolean isGuiInventory(Inventory inv) {
    if (inv == null) return false;
    try {
      String title;
      try {
        title = org.bukkit.ChatColor.stripColor(inv.getType().name());
      } catch (Throwable ignored) { title = ""; }
      // Match by title (Bukkit inventory titles are stable for our static GUI)
      Object holder = inv.getHolder();
      if (holder != null) return false; // player inventories have a Player holder
      // Check by our tracking map
      return openInventories.containsKey(inv.hashCode())
          || inv.getSize() == 9 && TITLE.equals(inv.getViewers().isEmpty() ? "" :
              (inv.getViewers().get(0).getOpenInventory().getTitle()));
    } catch (Throwable t) {
      return false;
    }
  }

  public UUID getOwner(Inventory inv) {
    if (inv == null) return null;
    return openInventories.get(inv.hashCode());
  }

  public void close(Inventory inv) {
    if (inv == null) return;
    openInventories.remove(inv.hashCode());
  }

  /** Cast the skill bound to the clicked slot for the inventory owner. */
  public void handleSlotClick(Player clicker, Inventory inv, int slot) {
    if (clicker == null || inv == null) return;
    try {
      if (slot < 0 || slot >= SkillType.values().length) return;
      SkillType type = SkillType.values()[slot];
      UUID ownerId = openInventories.get(inv.hashCode());
      Player owner = ownerId == null ? null : Bukkit.getPlayer(ownerId);
      if (owner == null || !owner.isOnline()) return;
      // Close GUI then cast (only if owner is allowed).
      if (!plugin.getDataManager().isAbilitiesEnabled(owner)) {
        owner.sendMessage(ChatColor.RED + "Your abilities are disabled.");
        return;
      }
      if (plugin.getRoleManager().getRole(owner) != RoleManager.Role.SPEEDRUNNER) {
        owner.sendMessage(ChatColor.RED + "Only Speedrunners may cast skills.");
        return;
      }
      // Match-only abilities: GUI casting only works during an active match.
      if (plugin.getGameManager() == null || !plugin.getGameManager().isMatchActive()) {
        owner.sendMessage(ChatColor.RED + "Skills can only be used during an active match.");
        return;
      }
      if (plugin.getDataManager().isEliminated(owner)) {
        owner.sendMessage(ChatColor.RED + "You are eliminated and cannot cast skills.");
        return;
      }
      owner.closeInventory();
      plugin.getSkillManager().cast(owner, type);
    } catch (Throwable t) {
      plugin.getLogger().warning("GUI slot click handling failed: " + t.getMessage());
    }
  }
}
