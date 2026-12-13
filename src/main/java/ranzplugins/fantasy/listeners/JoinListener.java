package ranzplugins.fantasy.listeners;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.RoleManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** Assigns new players as Hunters while preserving explicit role assignments. */
public final class JoinListener implements Listener {

    private final Main plugin;

    public JoinListener(Main plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (player == null) return;
        try {
            if (!plugin.getRoleManager().hasAssignedRole(player)) {
                plugin.getRoleManager().setRole(player, RoleManager.Role.HUNTER);
            }
            plugin.getTeamManager().applyRole(player);
        } catch (Throwable t) {
            plugin.getLogger().warning("Could not initialize joining player role: " + t.getMessage());
        }
    }
}
