package ranzplugins.fantasy.managers;

import com.cryptomorin.xseries.XMaterial;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.skills.SkillType;

/** Skill items are identified only by their PDC tag. */
public final class ItemManager {
    private final NamespacedKey key;

    public ItemManager(Main plugin) {
        this.key = new NamespacedKey(plugin, "fantasy_skill_id");
    }

    public ItemStack createSkillItem(SkillType type) {
        Material material = type.getMaterial().parseMaterial();
        ItemStack item = new ItemStack(material == null ? Material.PAPER : material);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.setDisplayName(type.getDisplayName());
        meta.setLore(List.of(EffectManager.color("&7" + type.getDescription())));
        meta.setEnchantmentGlintOverride(true);
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, type.name());
        item.setItemMeta(meta);
        return item;
    }

    public SkillType getSkillType(ItemStack item) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        return SkillType.parse(meta.getPersistentDataContainer().get(key, PersistentDataType.STRING));
    }

    public boolean isSkillItem(ItemStack item) {
        return getSkillType(item) != null;
    }

    public boolean hasSkill(Player player, SkillType type) {
        if (getSkillType(player.getItemOnCursor()) == type) return true;
        for (ItemStack item : player.getInventory().getContents()) {
            if (getSkillType(item) == type) return true;
        }
        return false;
    }

    /** Gives the item unless already owned. A full inventory waits; nothing is ever dropped. */
    public boolean giveSkillItem(Player player, SkillType type) {
        if (hasSkill(player, type)) return false;
        return player.getInventory().addItem(createSkillItem(type)).isEmpty();
    }

    public void removeAllSkillItems(Player player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (isSkillItem(inventory.getItem(slot))) inventory.setItem(slot, null);
        }
        if (isSkillItem(player.getItemOnCursor())) player.setItemOnCursor(null);
    }
}
