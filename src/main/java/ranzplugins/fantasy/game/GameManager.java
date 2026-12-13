package ranzplugins.fantasy.game;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.RoleManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/**
 * Drives the Hunter vs Speedrunner match loop:
 *   Pre-game countdown -> Active match (survive timer + tension audio)
 *   -> Win condition broadcast & cleanup.
 *
 * Every tick is guarded with null/online/world checks; tasks are tracked
 * via TaskManager so they are cancelled cleanly on disable.
 */
public class GameManager {

  public enum Phase { IDLE, COUNTDOWN, ACTIVE, ENDED }

  private final Main plugin;
  private Phase phase = Phase.IDLE;
  private long surviveSeconds;
  private long remainingSeconds;
  private BukkitTask mainTask;
  private BukkitTask postEndTask;

  public GameManager(Main plugin) {
    this.plugin = plugin;
  }

  public boolean isMatchActive() { return phase == Phase.ACTIVE; }
  public boolean isCountdownPhase() { return phase == Phase.COUNTDOWN; }
  public Phase getPhase() { return phase; }
  public long getRemainingSeconds() { return remainingSeconds; }

  /** Returns the remaining time as a formatted human-readable string. */
  public String getFormattedRemaining() {
    return ranzplugins.fantasy.utils.DurationParser.formatRemaining(remainingSeconds);
  }

  public boolean startMatch(long countdownSeconds, long surviveSeconds) {
    if (countdownSeconds < 3 || surviveSeconds < 5) return false;
    boolean hasOnlineSpeedrunner = false;
    for (Player player : safePlayers()) {
      if (plugin.getRoleManager().getRole(player) == RoleManager.Role.SPEEDRUNNER) {
        hasOnlineSpeedrunner = true;
        break;
      }
    }
    if (!hasOnlineSpeedrunner) return false;

    if (postEndTask != null) {
      try { postEndTask.cancel(); } catch (IllegalStateException ignored) {}
      try { plugin.getTaskManager().cancel(postEndTask); } catch (Throwable ignored) {}
      postEndTask = null;
    }
    if (phase != Phase.IDLE) forceStop("Restarting match");
    if (plugin.getDeliveryManager() != null) plugin.getDeliveryManager().stop();
    if (plugin.getScoreboardManager() != null) plugin.getScoreboardManager().clearAll();
    if (plugin.getCooldownManager() != null) plugin.getCooldownManager().clearAll();
    if (plugin.getActionBarManager() != null) plugin.getActionBarManager().clearAll();
    if (plugin.getGlowManager() != null) plugin.getGlowManager().removeAll();
    try { plugin.getTaskManager().cancelMatchTasks(); } catch (Throwable ignored) {}
    // Clean state reset: cancel any leftover tasks (own main task, glow,
    // delivery, etc. are restarted by their own managers, but make sure
    // no stale per-match timer lingers).
    cancelMain();
    // Clear every frozen entity (including mobs from the prior round) and
    // every player's transform state before the new match begins.
    try { plugin.getFreezeManager().cleanupAll(); } catch (Throwable ignored) {}
    for (Player p : safePlayers()) {
      try {
        plugin.getFreezeManager().unfreeze(p);
        plugin.getTransformManager().endTransform(p);
        plugin.getDataManager().setEliminated(p, false);
      } catch (Throwable ignored) {}
    }
    this.surviveSeconds = surviveSeconds;
    this.remainingSeconds = surviveSeconds;
    this.phase = Phase.COUNTDOWN;

    // Reset states and apply kits to all role-assigned players
    for (Player p : safePlayers()) {
      try {
        plugin.getDataManager().setEliminated(p, false);
        plugin.getFreezeManager().unfreeze(p);
        plugin.getTransformManager().endTransform(p);
        // Synchronize team name-tag color with the player's role.
        try { plugin.getTeamManager().applyRole(p); } catch (Throwable ignored) {}
        var role = plugin.getRoleManager().getRole(p);
        if (role != RoleManager.Role.NONE) {
          // Match participants start in SURVIVAL regardless of prior state.
          try { p.setGameMode(org.bukkit.GameMode.SURVIVAL); } catch (Throwable ignored) {}
          plugin.getKitManager().applyKit(p, role);
          plugin.getItemManager().removeAllSkillItems(p);
          p.setWalkSpeed(0f);
          p.setFlySpeed(0f);
          p.setFoodLevel(20);
          try { p.setHealth(20.0); } catch (Throwable ignored) {}
        }
      } catch (Throwable ignored) {}
    }

    final long[] count = {countdownSeconds};
    ConfigurationSection game = plugin.cfg().getConfigurationSection("game");
    String tickSound = cfgStr(game, "countdown-tick-sound", "BLOCK_NOTE_BLOCK_HARP");
    float tickVol = (float) cfgDouble(game, "countdown-tick-volume-base", 0.4);
    float tickPitch = (float) cfgDouble(game, "countdown-tick-pitch-base", 0.8);
    String goSound = cfgStr(game, "go-sound", "BLOCK_NOTE_BLOCK_PLING");
    float goVol = (float) cfgDouble(game, "go-sound-volume", 1.5);
    float goPitch = (float) cfgDouble(game, "go-sound-pitch", 2.0);

    mainTask = plugin.getServer().getScheduler().runTaskTimer(plugin, new Runnable() {
      @Override
      public void run() {
        if (phase != Phase.COUNTDOWN) return;
        long left = count[0];
        if (left > 0) {
          String title = ChatColor.AQUA + "" + ChatColor.BOLD + left;
          String subtitle = ChatColor.GRAY + "Get ready...";
          for (Player p : safePlayers()) {
            try {
              p.sendTitle(title, subtitle, 0, 18, 2);
              float volOffset = (countdownSeconds - left) * 0.1f;
              plugin.getEffectManager().playSound(p, tickSound, tickVol + volOffset, tickPitch + volOffset);
            } catch (Throwable ignored) {}
          }
          count[0]--;
        } else {
          String goTitle = ChatColor.GREEN + "" + ChatColor.BOLD + "GO!";
          String goSub = ChatColor.YELLOW + "Survive!";
          for (Player p : safePlayers()) {
            try {
              p.sendTitle(goTitle, goSub, 0, 24, 4);
              plugin.getEffectManager().playSound(p, goSound, goVol, goPitch);
              p.setWalkSpeed(0.2f);
              p.setFlySpeed(0.1f);
            } catch (Throwable ignored) {}
          }
          phase = Phase.ACTIVE;
          cancelMain();
          // Instant skill delivery: grant the next missing skill item to
          // every active Speedrunner immediately, so they don't have to
          // wait a full minute for the first batch.
          try { plugin.getDeliveryManager().deliverAllNow(); } catch (Throwable ignored) {}
          startActive();
        }
      }
    }, 0L, 20L);
    plugin.getTaskManager().register(mainTask);
    return true;
  }

  private void startActive() {
    mainTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
      if (phase != Phase.ACTIVE) return;
      if (allSpeedrunnersEliminated()) {
        endMatch(false);
        return;
      }
      // Play the 10-second warning on the actual 10-second mark, then
      // escalate once per second through the final second.
      if (remainingSeconds > 0 && remainingSeconds <= 10) {
        playTensionTick((int) remainingSeconds);
      }
      remainingSeconds--;
      if (remainingSeconds <= 0) {
        endMatch(true);
        return;
      }
    }, 20L, 20L);
    plugin.getTaskManager().register(mainTask);
  }

  private void playTensionTick(int secondsLeft) {
    ConfigurationSection game = plugin.cfg().getConfigurationSection("game");
    String sound = cfgStr(game, "tension-sound", "BLOCK_NOTE_BLOCK_PLING");
    float baseVol = (float) cfgDouble(game, "tension-volume-base", 0.5);
    float basePitch = (float) cfgDouble(game, "tension-pitch-base", 0.6);
    float scale = (11 - secondsLeft) / 10f; // 0.1 .. 1.0
    float vol = baseVol + scale * 0.8f;
    float pitch = basePitch + scale * 1.4f;
    for (Player p : safePlayers()) {
      try { plugin.getEffectManager().playSound(p, sound, vol, pitch); } catch (Throwable ignored) {}
    }
  }

  private boolean allSpeedrunnersEliminated() {
    boolean anyAssigned = false;
    for (java.util.UUID id : plugin.getRoleManager().getAssignedSpeedrunnerIds()) {
      anyAssigned = true;
      Player player = Bukkit.getPlayer(id);
      // A disconnected Speedrunner cannot survive the active round.
      if (player != null && player.isOnline() && !plugin.getDataManager().isEliminated(player)
          && player.getGameMode() != org.bukkit.GameMode.SPECTATOR) {
        return false;
      }
    }
    return anyAssigned;
  }

  /** Called after death/quit to settle a last-Speedrunner elimination immediately. */
  public void checkWinConditions() {
    if (phase == Phase.ACTIVE && allSpeedrunnersEliminated()) endMatch(false);
  }

  public void endMatch(boolean speedrunnersWin) {
    if (phase == Phase.ENDED || phase == Phase.IDLE) return;

    // Send the victory title and sound before clearing UI/effects/inventory.
    ConfigurationSection game = plugin.cfg().getConfigurationSection("game");
    String hunterWinSound = cfgStr(game, "hunter-win-sound", "ENTITY_ENDER_DRAGON_GROWL");
    String speedWinSound = cfgStr(game, "speedrunner-win-sound", "ENTITY_PLAYER_LEVELUP");
    String title = speedrunnersWin
        ? ChatColor.GREEN + "" + ChatColor.BOLD + "SPEEDRUNNERS WIN!"
        : ChatColor.RED + "" + ChatColor.BOLD + "HUNTERS WIN!";
    String subtitle = speedrunnersWin
        ? ChatColor.YELLOW + "They survived!"
        : ChatColor.GRAY + "All speedrunners eliminated.";
    String sound = speedrunnersWin ? speedWinSound : hunterWinSound;
    for (Player p : safePlayers()) {
      try {
        p.sendTitle(title, subtitle, 0, 60, 10);
        plugin.getEffectManager().playSound(p, sound, 1.0f, 1.0f);
      } catch (Throwable ignored) {}
    }

    phase = Phase.ENDED;
    try { plugin.getTaskManager().cancelMatchTasks(); } catch (Throwable ignored) {}
    cancelMain();
    if (plugin.getDeliveryManager() != null) plugin.getDeliveryManager().stop();
    if (plugin.getScoreboardManager() != null) plugin.getScoreboardManager().clearAll();
    if (plugin.getCooldownManager() != null) plugin.getCooldownManager().clearAll();
    if (plugin.getActionBarManager() != null) plugin.getActionBarManager().clearAll();
    try { plugin.getFreezeManager().cleanupAll(); } catch (Throwable ignored) {}

    for (Player p : safePlayers()) {
      try {
        // Restore hidden equipment/visibility before the complete inventory
        // wipe, otherwise the transform fallback snapshot could repopulate it.
        plugin.getTransformManager().endTransform(p);
        p.setWalkSpeed(0.2f);
        p.setFlySpeed(0.1f);
      } catch (Throwable ignored) {}
    }
    wipeAllInventories();

    postEndTask = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
      try {
        if (phase != Phase.ENDED) return;
        phase = Phase.IDLE;
        remainingSeconds = 0;
        surviveSeconds = 0;
        for (Player p : safePlayers()) {
          try {
            plugin.getDataManager().setEliminated(p, false);
            plugin.getFreezeManager().unfreeze(p);
            plugin.getTransformManager().endTransform(p);
          } catch (Throwable ignored) {}
        }
      } catch (Throwable ignored) {}
      finally {
        postEndTask = null;
      }
    }, 100L);
    plugin.getTaskManager().register(postEndTask);
  }

  public boolean forceStop(String reason) {
    if (phase == Phase.IDLE) return false;
    if (postEndTask != null) {
      try { postEndTask.cancel(); } catch (IllegalStateException ignored) {}
      try { plugin.getTaskManager().cancel(postEndTask); } catch (Throwable ignored) {}
      postEndTask = null;
    }
    try { plugin.getTaskManager().cancelMatchTasks(); } catch (Throwable ignored) {}
    cancelMain();
    phase = Phase.IDLE;
    if (plugin.getDeliveryManager() != null) plugin.getDeliveryManager().stop();
    if (plugin.getScoreboardManager() != null) plugin.getScoreboardManager().clearAll();
    if (plugin.getCooldownManager() != null) plugin.getCooldownManager().clearAll();
    if (plugin.getActionBarManager() != null) plugin.getActionBarManager().clearAll();
    try { plugin.getFreezeManager().cleanupAll(); } catch (Throwable ignored) {}
    for (Player p : safePlayers()) {
      try {
        p.setWalkSpeed(0.2f);
        p.setFlySpeed(0.1f);
        plugin.getTransformManager().endTransform(p);
        plugin.getDataManager().setEliminated(p, false);
      } catch (Throwable ignored) {}
    }
    wipeAllInventories();
    try {
      Bukkit.broadcastMessage(ChatColor.YELLOW + "[FantasyElements] Match stopped: " + reason);
    } catch (Throwable ignored) {}
    return true;
  }

  /** Cleanly stops match state during plugin disable without destroying player inventory. */
  public void shutdown() {
    boolean wasInMatch = phase != Phase.IDLE;
    if (postEndTask != null) {
      try { postEndTask.cancel(); } catch (IllegalStateException ignored) {}
      try { plugin.getTaskManager().cancel(postEndTask); } catch (Throwable ignored) {}
      postEndTask = null;
    }
    try { plugin.getTaskManager().cancelMatchTasks(); } catch (Throwable ignored) {}
    cancelMain();
    phase = Phase.IDLE;
    remainingSeconds = 0;
    surviveSeconds = 0;
    if (plugin.getDeliveryManager() != null) plugin.getDeliveryManager().stop();
    if (plugin.getScoreboardManager() != null) plugin.getScoreboardManager().clearAll();
    if (plugin.getCooldownManager() != null) plugin.getCooldownManager().clearAll();
    if (plugin.getActionBarManager() != null) plugin.getActionBarManager().clearAll();
    try { plugin.getFreezeManager().cleanupAll(); } catch (Throwable ignored) {}
    for (Player player : safePlayers()) {
      try {
        plugin.getTransformManager().cleanup(player);
        plugin.getGlowManager().remove(player);
        plugin.getDataManager().setEliminated(player, false);
        if (wasInMatch) {
          RoleManager.Role role = plugin.getRoleManager().getRole(player);
          if (role == RoleManager.Role.HUNTER || role == RoleManager.Role.SPEEDRUNNER) {
            player.setGameMode(org.bukkit.GameMode.SURVIVAL);
            player.setWalkSpeed(0.2f);
            player.setFlySpeed(0.1f);
          }
        }
      } catch (Throwable ignored) {}
    }
  }

  /**
   * Clears the entire inventory (main, armor, offhand, cursor, crafting
   * matrix) of every Hunter and Speedrunner, restores SURVIVAL gamemode,
   * and removes all potion, freeze, and transform effects. Used at match end.
   */
  private void wipeAllInventories() {
    for (Player p : safePlayers()) {
      try {
        var role = plugin.getRoleManager().getRole(p);
        if (role != RoleManager.Role.HUNTER && role != RoleManager.Role.SPEEDRUNNER) continue;
        // Restore SURVIVAL gamemode at match end.
        try { p.setGameMode(org.bukkit.GameMode.SURVIVAL); } catch (Throwable ignored) {}
        try { p.closeInventory(); } catch (Throwable ignored) {}
        var inv = p.getInventory();
        inv.clear();
        inv.setHelmet(null);
        inv.setChestplate(null);
        inv.setLeggings(null);
        inv.setBoots(null);
        inv.setItemInOffHand(null);
        try {
          // Cursor + crafting matrix
          p.setItemOnCursor(null);
          var top = p.getOpenInventory().getTopInventory();
          if (top != null && top.getSize() >= 5) {
            for (int i = 1; i <= 4; i++) {
              try { top.setItem(i, null); } catch (Throwable ignored) {}
            }
          }
        } catch (Throwable ignored) {}
        try { p.updateInventory(); } catch (Throwable ignored) {}
        // Clear all potion effects
        try {
          for (var pe : p.getActivePotionEffects()) {
            try { p.removePotionEffect(pe.getType()); } catch (Throwable ignored) {}
          }
        } catch (Throwable ignored) {}
        // End transforms and unfreeze (defensive; already done above but safe)
        try { plugin.getTransformManager().endTransform(p); } catch (Throwable ignored) {}
        try { plugin.getFreezeManager().unfreeze(p); } catch (Throwable ignored) {}
      } catch (Throwable ignored) {}
    }
  }

  private void cancelMain() {
    if (mainTask != null) {
      try { mainTask.cancel(); } catch (IllegalStateException ignored) {}
      try { plugin.getTaskManager().cancel(mainTask); } catch (Throwable ignored) {}
      mainTask = null;
    }
  }

  private Iterable<Player> safePlayers() {
    List<Player> list = new ArrayList<>();
    for (Player p : Bukkit.getOnlinePlayers()) {
      if (p != null && p.isOnline() && p.isValid()) list.add(p);
    }
    return list;
  }

  private double cfgDouble(ConfigurationSection s, String key, double def) {
    return s == null ? def : s.getDouble(key, def);
  }

  private String cfgStr(ConfigurationSection s, String key, String def) {
    return s == null ? def : s.getString(key, def);
  }
}
