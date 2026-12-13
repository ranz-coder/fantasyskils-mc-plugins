package ranzplugins.fantasy.listeners;

import ranzplugins.fantasy.Main;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;

/**
 * Cleans up all per-player state on quit, death, or plugin disable to
 * prevent memory leaks.
 */
public class CleanupListener implements Listener {

  private final Main plugin;

  public CleanupListener(Main plugin) {
    this.plugin = plugin;
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onQuit(PlayerQuitEvent e) {
    Player p = e.getPlayer();
    if (p == null) return;
    try {
      plugin.getGlowManager().remove(p);
      plugin.getActionBarManager().clear(p);
      if (plugin.getGameManager() != null && plugin.getGameManager().isMatchActive()
          && plugin.getRoleManager().getRole(p) == ranzplugins.fantasy.managers.RoleManager.Role.SPEEDRUNNER) {
        plugin.getDataManager().setEliminated(p, true);
      }
    } catch (Throwable ignored) {}
    cleanupPlayer(p);
    try { plugin.getTaskManager().cancelPlayerTasks(p); } catch (Throwable ignored) {}
    try {
      if (plugin.getGameManager() != null) plugin.getGameManager().checkWinConditions();
    } catch (Throwable ignored) {}
  }

  @EventHandler
  public void onDisable(PluginDisableEvent e) {
    if (e == null || e.getPlugin() == null) return;
    if (e.getPlugin() == plugin) {
      for (Player p : Bukkit.getOnlinePlayers()) cleanupPlayer(p);
      return;
    }
    if ("packetevents".equalsIgnoreCase(e.getPlugin().getName())) {
      try {
        Bukkit.getScheduler().runTask(plugin, () -> {
          try { plugin.getPacketEventsManager().refresh(); } catch (Throwable ignored) {}
        });
      } catch (Throwable ignored) {
        try { plugin.getPacketEventsManager().cleanupAll(); } catch (Throwable ignoredAgain) {}
      }
    }
  }

  @EventHandler
  public void onEnable(org.bukkit.event.server.PluginEnableEvent e) {
    if (e == null || e.getPlugin() == null) return;
    if ("packetevents".equalsIgnoreCase(e.getPlugin().getName())) {
      try {
        Bukkit.getScheduler().runTask(plugin, () -> {
          try { plugin.getPacketEventsManager().refresh(); } catch (Throwable ignored) {}
        });
      } catch (Throwable ignored) {
        try { plugin.getPacketEventsManager().cleanupAll(); } catch (Throwable ignoredAgain) {}
      }
    }
  }

  private void cleanupPlayer(Player p) {
    try { plugin.getFreezeManager().cleanup(p); } catch (Throwable ignored) {}
    try { plugin.getTransformManager().cleanup(p); } catch (Throwable ignored) {}
    try { plugin.getCooldownManager().clear(p); } catch (Throwable ignored) {}
    try { plugin.getGlowManager().remove(p); } catch (Throwable ignored) {}
    try { plugin.getActionBarManager().clear(p); } catch (Throwable ignored) {}
    try { plugin.getTaskManager().cancelPlayerTasks(p); } catch (Throwable ignored) {}
    try { plugin.getTeamManager().clear(p); } catch (Throwable ignored) {}
    // Role and abilities persist in players.yml (DataManager)
  }
}
