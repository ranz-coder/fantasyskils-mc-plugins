package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.RoleManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Applies bright green name tags to Speedrunners and bright vivid red name
 * tags to Hunters via Bukkit {@code Scoreboard.Team} management.
 *
 * <p>The teams are created on the main scoreboard (the one shared by all
 * players by default) so the color shows up in tab list, name tags above
 * heads, and on sidebars. Synchronized on role change, join, match start,
 * and match end. Always crash-free: every operation is null-checked and
 * try-caught.
 */
public class TeamManager {

  public static final String SR_TEAM = "fe_speedrunners";
  public static final String HUNTER_TEAM = "fe_hunters";

  private final Main plugin;
  private final ConcurrentHashMap<UUID, String> lastTeam = new ConcurrentHashMap<>();

  public TeamManager(Main plugin) {
    this.plugin = plugin;
  }

  /** Initializes the two teams on the main scoreboard. Safe to call repeatedly. */
  public void init() {
    try {
      Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
      if (board == null) return;
      ensureTeam(board, SR_TEAM, ChatColor.GREEN);
      ensureTeam(board, HUNTER_TEAM, ChatColor.RED);
    } catch (Throwable t) {
      plugin.getLogger().warning("TeamManager init failed: " + t.getMessage());
    }
  }

  private void ensureTeam(Scoreboard board, String name, ChatColor color) {
    Team team = board.getTeam(name);
    if (team == null) {
      try { team = board.registerNewTeam(name); } catch (Throwable ignored) { return; }
    }
    try {
      team.setColor(color);
      team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
      team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
    } catch (Throwable ignored) {}
  }

  /** Assigns the player to exactly one FE team based on their current role. */
  public void applyRole(Player p) {
    if (p == null || !p.isOnline()) return;
    try {
      var manager = Bukkit.getScoreboardManager();
      if (manager == null) return;
      Scoreboard board = manager.getMainScoreboard();
      if (board == null) return;
      ensureTeam(board, SR_TEAM, ChatColor.GREEN);
      ensureTeam(board, HUNTER_TEAM, ChatColor.RED);

      Team sr = board.getTeam(SR_TEAM);
      Team hunters = board.getTeam(HUNTER_TEAM);
      // Remove first from both managed teams; this avoids relying on a local
      // cache that may be empty after reload or other plugins' scoreboard edits.
      if (sr != null) try { sr.removeEntry(p.getName()); } catch (Throwable ignored) {}
      if (hunters != null) try { hunters.removeEntry(p.getName()); } catch (Throwable ignored) {}

      RoleManager.Role role = plugin.getRoleManager().getRole(p);
      if (role == RoleManager.Role.SPEEDRUNNER && sr != null) sr.addEntry(p.getName());
      else if (role == RoleManager.Role.HUNTER && hunters != null) hunters.addEntry(p.getName());

      if (role == RoleManager.Role.SPEEDRUNNER) lastTeam.put(p.getUniqueId(), SR_TEAM);
      else if (role == RoleManager.Role.HUNTER) lastTeam.put(p.getUniqueId(), HUNTER_TEAM);
      else lastTeam.remove(p.getUniqueId());
    } catch (Throwable t) {
      plugin.getLogger().warning("TeamManager applyRole failed for " + safeName(p) + ": " + t.getMessage());
    }
  }

  /** Removes the player from any FE-managed team. */
  public void clear(Player p) {
    if (p == null) return;
    try {
      Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
      if (board == null) return;
      String name = p.getName();
      Team sr = board.getTeam(SR_TEAM);
      if (sr != null) try { sr.removeEntry(name); } catch (Throwable ignored) {}
      Team h = board.getTeam(HUNTER_TEAM);
      if (h != null) try { h.removeEntry(name); } catch (Throwable ignored) {}
      lastTeam.remove(p.getUniqueId());
    } catch (Throwable ignored) {}
  }

  public void clearAll() {
    try {
      Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
      if (board == null) return;
      Team sr = board.getTeam(SR_TEAM);
      if (sr != null) try { sr.unregister(); } catch (Throwable ignored) {}
      Team h = board.getTeam(HUNTER_TEAM);
      if (h != null) try { h.unregister(); } catch (Throwable ignored) {}
    } catch (Throwable ignored) {}
    lastTeam.clear();
  }

  private String safeName(Player p) {
    try { String n = p.getName(); if (n != null) return n; } catch (Throwable ignored) {}
    return p.getUniqueId().toString().substring(0, 8);
  }
}
