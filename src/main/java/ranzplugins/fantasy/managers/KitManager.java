package ranzplugins.fantasy.managers;

import com.cryptomorin.xseries.XMaterial;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import ranzplugins.fantasy.Main;

public final class KitManager {
    private final Main plugin;

    public KitManager(Main plugin) {
        this.plugin = plugin;
    }

    /** Empties main slots, armor, off hand, cursor and crafting grid. */
    public void clearKit(Player player) {
        player.closeInventory(); // returns cursor and grid items first, so they are cleared too
        player.setItemOnCursor(null);
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getInventory().setItemInOffHand(null);
    }

    public void applyKit(Player player, RoleManager.Role role) {
        clearKit(player);
        if (role == RoleManager.Role.NONE) return;
        ConfigurationSection kit = plugin.getConfig().getConfigurationSection(
                "kits." + (role == RoleManager.Role.HUNTER ? "hunter" : "speedrunner"));
        if (kit == null) return;
        PlayerInventory inventory = player.getInventory();
        inventory.setHelmet(item(kit.getString("armor.helmet"), 1));
        inventory.setChestplate(item(kit.getString("armor.chestplate"), 1));
        inventory.setLeggings(item(kit.getString("armor.leggings"), 1));
        inventory.setBoots(item(kit.getString("armor.boots"), 1));
        for (Map<?, ?> entry : kit.getMapList("items")) {
            int amount = entry.get("amount") instanceof Number number ? number.intValue() : 1;
            ItemStack stack = item(String.valueOf(entry.get("material")), amount);
            if (stack != null) inventory.addItem(stack);
        }
    }

    private ItemStack item(String name, int amount) {
        if (name == null) return null;
        XMaterial material = XMaterial.matchXMaterial(name).orElse(null);
        ItemStack stack = material == null ? null : material.parseItem();
        if (stack == null) {
            plugin.getLogger().warning("Unknown kit material: " + name);
            return null;
        }
        stack.setAmount(Math.max(1, Math.min(amount, stack.getMaxStackSize())));
        return stack;
    }
}
