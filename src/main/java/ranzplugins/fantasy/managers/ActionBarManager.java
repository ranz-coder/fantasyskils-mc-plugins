package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.skills.SkillType;
import ranzplugins.fantasy.utils.DurationParser;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight repeating task that builds a single Action Bar line showing
 * every skill currently on cooldown for each player, e.g.:
 *
 * <pre>
 *   &bIce: &f3.2s &8| &cBomb: &f8.5s &8| &dTransform: &f24.0s
 * </pre>
 *
 * <p>The task runs every 5 ticks (4 times per second) for smooth countdown
 * without overloading the protocol layer. When no skills are on cooldown
 * for a player, an empty Action Bar is sent once to clear the previous cooldown line.
 */
public class ActionBarManager {

  private final Main plugin;
  private final Set<UUID> showingCooldowns = ConcurrentHashMap.newKeySet();
  private BukkitTask task;

  public ActionBarManager(Main plugin) {
    this.plugin = plugin;
  }

  public void start() {
    stop();
    try {
      task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, 5L, 5L);
      plugin.getTaskManager().register(task);
    } catch (Throwable t) {
      plugin.getLogger().warning("ActionBar task could not start: " + t.getMessage());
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
    for (Player p : Bukkit.getOnlinePlayers()) {
      if (p == null || !p.isOnline()) continue;
      try { tickOne(p); } catch (Throwable ignored) {}
    }
  }

  private void tickOne(Player p) {
    Map<String, Long> active = plugin.getCooldownManager().getActiveCooldowns(p);
    if (active == null || active.isEmpty()) {
      if (showingCooldowns.remove(p.getUniqueId())) {
        plugin.getEffectManager().sendActionBar(p, "");
      }
      return;
    }

    // Only show skill cooldowns (key starts with "skill_").
    StringBuilder sb = new StringBuilder();
    boolean first = true;
    for (SkillType type : SkillType.values()) {
      String key = "skill_" + type.name().toLowerCase();
      Long rem = active.get(key);
      if (rem == null || rem <= 0) continue;
      if (!first) sb.append(ChatColor.DARK_GRAY).append(" | ");
      sb.append(colorOf(type)).append(ChatColor.BOLD).append(displayNameOf(type))
        .append(ChatColor.RESET).append(colorOf(type)).append(": ")
        .append(ChatColor.WHITE).append(DurationParser.formatCooldown(rem));
      first = false;
    }
    if (sb.length() == 0) {
      if (showingCooldowns.remove(p.getUniqueId())) plugin.getEffectManager().sendActionBar(p, "");
      return;
    }
    try {
      showingCooldowns.add(p.getUniqueId());
      plugin.getEffectManager().sendActionBar(p, sb.toString());
    } catch (Throwable ignored) {}
  }

  public void clear(Player player) {
    if (player == null) return;
    if (showingCooldowns.remove(player.getUniqueId()) && player.isOnline()) {
      try { plugin.getEffectManager().sendActionBar(player, ""); } catch (Throwable ignored) {}
    }
  }

  public void clearAll() {
    for (Player player : Bukkit.getOnlinePlayers()) clear(player);
    showingCooldowns.clear();
  }

  private String colorOf(SkillType type) {
    return switch (type) {
      case ICE -> ChatColor.AQUA.toString();
      case BOMB -> ChatColor.RED.toString();
      case WIND -> ChatColor.WHITE.toString();
      case SAND -> ChatColor.YELLOW.toString();
      case WATER -> ChatColor.BLUE.toString();
      case TRANSFORM -> ChatColor.LIGHT_PURPLE.toString();
    };
  }

  private String displayNameOf(SkillType type) {
    try { return type.getDisplayName(); }
    catch (Throwable t) { return type.name(); }
  }
}
