package ranzplugins.fantasy.listeners;

import ranzplugins.fantasy.Main;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;

/**
 * Keeps frozen players anchored at their freeze location. Head rotation is
 * allowed; X/Y/Z movement is reverted.
 */
public class FreezeListener implements Listener {

  private final Main plugin;

  public FreezeListener(Main plugin) {
    this.plugin = plugin;
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onMove(PlayerMoveEvent e) {
    Player p = e.getPlayer();
    if (!plugin.getFreezeManager().isFrozen(p)) return;
    Location to = e.getTo();
    Location from = e.getFrom();
    if (to == null) return;
    // Lock position but preserve the destination yaw/pitch so players can
    // still look around. A world change is rejected as well.
    boolean moved = from.getWorld() != to.getWorld()
        || Double.compare(to.getX(), from.getX()) != 0
        || Double.compare(to.getY(), from.getY()) != 0
        || Double.compare(to.getZ(), from.getZ()) != 0;
    if (moved) {
      Location locked = from.clone();
      locked.setYaw(to.getYaw());
      locked.setPitch(to.getPitch());
      e.setTo(locked);
    }
  }

  @EventHandler
  public void onSprint(PlayerToggleSprintEvent e) {
    if (plugin.getFreezeManager().isFrozen(e.getPlayer())) {
      e.setCancelled(true);
    }
  }
}
