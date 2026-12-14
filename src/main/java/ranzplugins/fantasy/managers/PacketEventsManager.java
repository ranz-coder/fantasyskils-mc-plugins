package ranzplugins.fantasy.managers;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import ranzplugins.fantasy.Main;

/**
 * Hides worn armor and held items visually; the real inventory is never touched.
 * Without PacketEvents the same thing is done by re-sending empty equipment through Bukkit.
 */
public final class PacketEventsManager {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.FEET,
            EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    private final Main plugin;
    private final Set<Integer> hidden = ConcurrentHashMap.newKeySet();
    private PacketEventsHook hook;

    public PacketEventsManager(Main plugin) {
        this.plugin = plugin;
        if (!Bukkit.getPluginManager().isPluginEnabled("packetevents")) {
            plugin.getLogger().info("PacketEvents not found; using Bukkit equipment updates.");
            return;
        }
        try {
            hook = PacketEventsHook.register(hidden);
            plugin.getLogger().info("PacketEvents hooked for equipment hiding.");
        } catch (Exception | LinkageError e) {
            plugin.getLogger().warning("PacketEvents hook failed, using Bukkit updates: " + e);
        }
    }

    public void hideEquipment(Player player) {
        hidden.add(player.getEntityId());
        send(player, true);
    }

    /** Re-sent periodically: the server pushes real equipment again when it changes. */
    public void refresh(Player player) {
        if (hidden.contains(player.getEntityId())) send(player, true);
    }

    public void showEquipment(Player player) {
        if (hidden.remove(player.getEntityId())) send(player, false);
    }

    private void send(Player player, boolean empty) {
        Map<EquipmentSlot, ItemStack> items = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : SLOTS) {
            ItemStack real = player.getInventory().getItem(slot);
            items.put(slot, empty || real == null ? new ItemStack(Material.AIR) : real);
        }
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.equals(player) && viewer.getWorld().equals(player.getWorld()) && viewer.canSee(player)) {
                viewer.sendEquipmentChange(player, items);
            }
        }
    }

    public void shutdown() {
        hidden.clear();
        if (hook == null) return;
        try {
            hook.unregister();
        } catch (Exception | LinkageError e) {
            plugin.getLogger().warning("PacketEvents unregister failed: " + e);
        }
        hook = null;
    }
}
