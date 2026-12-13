package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import com.cryptomorin.xseries.XMaterial;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.util.ArrayList;
import java.util.List;

public class KitManager {

  private final Main plugin;

  public KitManager(Main plugin) {
    this.plugin = plugin;
  }

  public void reloadConfigs() {
    // kits loaded fresh from config each call
  }

  public void clearKit(Player p) {
    PlayerInventory inv = p.getInventory();
    inv.clear();
    inv.setHelmet(null);
    inv.setChestplate(null);
    inv.setLeggings(null);
    inv.setBoots(null);
  }

  public void applyKit(Player p, RoleManager.Role role) {
    if (role == RoleManager.Role.NONE) {
      clearKit(p);
      return;
    }
    clearKit(p);
    String path = "kits." + (role == RoleManager.Role.HUNTER ? "hunter" : "speedrunner");
    ConfigurationSection kit = plugin.cfg().getConfigurationSection(path);
    if (kit == null) return;

    // Armor
    ConfigurationSection armor = kit.getConfigurationSection("armor");
    if (armor != null) {
      setArmor(p, EquipmentSlot.HEAD, armor.getString("helmet"));
      setArmor(p, EquipmentSlot.CHEST, armor.getString("chestplate"));
      setArmor(p, EquipmentSlot.LEGS, armor.getString("leggings"));
      setArmor(p, EquipmentSlot.FEET, armor.getString("boots"));
    }

    // Items
    List<?> items = kit.getList("items");
    if (items != null) {
      for (Object o : items) {
        if (o instanceof java.util.Map<?, ?> m) {
          String matStr = String.valueOf(m.get("material"));
          int amount = m.get("amount") instanceof Number n ? n.intValue() : 1;
          XMaterial xm = XMaterial.matchXMaterial(matStr).orElse(null);
          if (xm == null) continue;
          ItemStack stack = xm.parseItem();
          if (stack == null) continue;
          stack.setAmount(Math.max(1, amount));
          // Color leather armor if it is dyable
          if (role == RoleManager.Role.SPEEDRUNNER && stack.getType().name().startsWith("LEATHER_")) {
            if (stack.getItemMeta() instanceof LeatherArmorMeta lam) {
              lam.setColor(Color.fromRGB(0x55, 0xFF, 0x55));
              stack.setItemMeta(lam);
            }
          }
          giveOrDrop(p, stack);
        }
      }
    }
    p.updateInventory();
  }

  private void setArmor(Player p, EquipmentSlot slot, String matStr) {
    if (matStr == null) return;
    XMaterial xm = XMaterial.matchXMaterial(matStr).orElse(null);
    if (xm == null) return;
    ItemStack stack = xm.parseItem();
    if (stack == null) return;
    PlayerInventory inv = p.getInventory();
    switch (slot) {
      case HEAD -> inv.setHelmet(stack);
      case CHEST -> inv.setChestplate(stack);
      case LEGS -> inv.setLeggings(stack);
      case FEET -> inv.setBoots(stack);
      default -> {}
    }
  }

  private void giveOrDrop(Player p, ItemStack stack) {
    PlayerInventory inv = p.getInventory();
    int firstEmpty = inv.firstEmpty();
    if (firstEmpty >= 0) {
      inv.setItem(firstEmpty, stack);
    } else {
      p.getWorld().dropItemNaturally(p.getLocation(), stack);
    }
  }
}
