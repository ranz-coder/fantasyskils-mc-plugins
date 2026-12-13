package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.skills.SkillType;
import com.cryptomorin.xseries.XMaterial;
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

public class ItemManager {

  public static final String PDC_KEY = "fantasy_skill_id";

  private final Main plugin;
  private final NamespacedKey skillKey;

  public ItemManager(Main plugin) {
    this.plugin = plugin;
    this.skillKey = new NamespacedKey(plugin, PDC_KEY);
  }

  public NamespacedKey skillKey() { return skillKey; }

  public ItemStack createSkillItem(SkillType type) {
    XMaterial xm = type.getMaterial();
    ItemStack stack = xm.parseItem();
    if (stack == null) return null;
    ItemMeta meta = stack.getItemMeta();
    if (meta == null) return stack;
    meta.setDisplayName(type.getDisplayName());
    List<String> lore = new ArrayList<>();
    lore.add(ChatColor.GRAY + type.getDescription());
    lore.add(ChatColor.DARK_GRAY + "Skill: " + type.name());
    meta.setLore(lore);
    meta.addEnchant(Enchantment.UNBREAKING, 1, true);
    meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
    meta.getPersistentDataContainer().set(skillKey, PersistentDataType.STRING, type.name());
    stack.setItemMeta(meta);
    return stack;
  }

  public SkillType getSkillType(ItemStack stack) {
    if (stack == null || !stack.hasItemMeta()) return null;
    ItemMeta meta = stack.getItemMeta();
    if (meta == null) return null;
    PersistentDataContainer pdc = meta.getPersistentDataContainer();
    String id = pdc.get(skillKey, PersistentDataType.STRING);
    if (id == null) return null;
    try {
      return SkillType.valueOf(id);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  public boolean isSkillItem(ItemStack stack) {
    return getSkillType(stack) != null;
  }

  public int countOwnedSkills(Player p) {
    if (p == null || !p.isOnline()) return 0;
    int count = 0;
    boolean[] seen = new boolean[SkillType.values().length];
    for (ItemStack s : p.getInventory().getContents()) {
      SkillType t = getSkillType(s);
      if (t != null && !seen[t.ordinal()]) {
        seen[t.ordinal()] = true;
        count++;
      }
    }
    return count;
  }

  public boolean hasSkill(Player p, SkillType type) {
    if (p == null || type == null || !p.isOnline()) return false;
    for (ItemStack s : p.getInventory().getContents()) {
      SkillType t = getSkillType(s);
      if (t == type) return true;
    }
    return false;
  }

  public boolean giveSkillItem(Player p, SkillType type) {
    if (p == null || type == null || !p.isOnline() || hasSkill(p, type)) return false;
    ItemStack stack = createSkillItem(type);
    if (stack == null) return false;
    int slot = p.getInventory().firstEmpty();
    // Skill items must never be dropped into the world. If the inventory is
    // full, delivery retries later instead of creating a pickup/dupe path.
    if (slot < 0) return false;
    p.getInventory().setItem(slot, stack);
    try { p.updateInventory(); } catch (Throwable ignored) {}
    return true;
  }

  public void removeAllSkillItems(Player p) {
    if (p == null) return;
    var inv = p.getInventory();
    for (int i = 0; i < inv.getSize(); i++) {
      ItemStack s = inv.getItem(i);
      if (isSkillItem(s)) inv.setItem(i, null);
    }
    p.updateInventory();
  }
}
