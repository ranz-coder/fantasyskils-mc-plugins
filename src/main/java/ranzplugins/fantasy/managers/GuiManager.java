package ranzplugins.fantasy.managers;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.skills.SkillType;

public final class GuiManager {
    /** Identifies the menu reliably, without comparing titles. */
    public static final class Menu implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final Main plugin;

    public GuiManager(Main plugin) {
        this.plugin = plugin;
    }

    public void openFor(Player player) {
        Menu menu = new Menu();
        menu.inventory = Bukkit.createInventory(menu, 9, EffectManager.text("&5&lFantasy Skills"));
        for (SkillType type : SkillType.values()) {
            menu.inventory.setItem(type.ordinal(), plugin.getItemManager().createSkillItem(type));
        }
        player.openInventory(menu.inventory);
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Menu) player.closeInventory();
        }
    }
}
