package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.RoleManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/**
 * During an active match, every {@code glow.interval-ticks} (default 100
 * = 5 seconds) applies the {@code GLOWING} potion effect to all alive
 * Speedrunners. Glow is removed immediately on Speedrunner death
 * (handled by the spectator transition in GameListener), on match end
 * (handled by wipeAllInventories clearing potion effects), and on quit
 * (handled by CleanupListener). This task only ADDS glow; removal is
 * handled by the existing cleanup paths.
 */
public class GlowManager {

  private final Main plugin;
  private BukkitTask task;

  public GlowManager(Main plugin) {
    this.plugin = plugin;
  }

  public void start() {
    stop();
    try {
      int interval = plugin.cfg().getInt("glow.interval-ticks", 100);
      if (interval < 1) interval = 100;
      task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, interval, interval);
      plugin.getTaskManager().register(task);
    } catch (Throwable t) {
      plugin.getLogger().warning("GlowManager start failed: " + t.getMessage());
    }
  }

  public void remove(Player player) {
    if (player == null) return;
    try { player.removePotionEffect(PotionEffectType.GLOWING); } catch (Throwable ignored) {}
  }

  public void removeAll() {
    for (Player player : Bukkit.getOnlinePlayers()) {
      if (player != null && plugin.getRoleManager().getRole(player) == RoleManager.Role.SPEEDRUNNER) {
        remove(player);
      }
    }
  }

  public void stop() {
    if (task != null) {
      try { task.cancel(); } catch (IllegalStateException ignored) {}
      try { plugin.getTaskManager().cancel(task); } catch (Throwable ignored) {}
      task = null;
    }
  }

  private void tickAll() {
    try {
      if (!plugin.cfg().getBoolean("glow.enabled", true)) return;
      var game = plugin.getGameManager();
      if (game == null || !game.isMatchActive()) return;
      int duration = plugin.cfg().getInt("glow.duration-ticks", 60);
      int amp = plugin.cfg().getInt("glow.amplifier", 0);
      boolean ambient = plugin.cfg().getBoolean("glow.ambient", false);
      boolean particles = plugin.cfg().getBoolean("glow.particles", false);
      PotionEffectType glowType = PotionEffectType.GLOWING;
      if (glowType == null) return;
      for (Player p : Bukkit.getOnlinePlayers()) {
        if (p == null || !p.isOnline()) continue;
        if (plugin.getRoleManager().getRole(p) != RoleManager.Role.SPEEDRUNNER) continue;
        if (plugin.getDataManager().isEliminated(p)) continue;
        if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR) continue;
        try {
          p.addPotionEffect(new PotionEffect(glowType, Math.max(1, duration), Math.max(0, amp), ambient, particles));
        } catch (Throwable ignored) {}
      }
    } catch (Throwable ignored) {}
  }
}
