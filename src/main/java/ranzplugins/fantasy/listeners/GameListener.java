package ranzplugins.fantasy.listeners;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.RoleManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.List;
import java.util.Map;

/**
 * Handles Speedrunner elimination: broadcasts a death title with killer info,
 * plays layered eerie audio, and spawns SOUL/SMOKE particles at the death
 * location. Also re-applies starter kits on respawn.
 */
public class GameListener implements Listener {

  private final Main plugin;

  public GameListener(Main plugin) {
    this.plugin = plugin;
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onDeath(PlayerDeathEvent e) {
    Player victim = e.getEntity();
    if (victim == null) return;
    var role = plugin.getRoleManager().getRole(victim);

    // Always strip skill items from the victim's inventory and death drops.
    // from the death drops — skill items never drop on the ground and
    // cannot be duplicated on respawn.
    try {
      plugin.getItemManager().removeAllSkillItems(victim);
      try {
        var cursor = victim.getItemOnCursor();
        if (plugin.getItemManager().isSkillItem(cursor)) victim.setItemOnCursor(null);
      } catch (Throwable ignored) {}
      var drops = e.getDrops();
      if (drops != null) {
        drops.removeIf(stack -> {
          try { return plugin.getItemManager().isSkillItem(stack); } catch (Throwable t) { return false; }
        });
      }
    } catch (Throwable ignored) {}

    boolean matchActive = plugin.getGameManager() != null && plugin.getGameManager().isMatchActive();
    // During an active match, both Hunters and Speedrunners go to SPECTATOR
    // on death for the remainder of the match (the kit is NOT reapplied in
    // this state — that only happens outside an active match).
    if (matchActive && (role == RoleManager.Role.SPEEDRUNNER || role == RoleManager.Role.HUNTER)) {
      try { victim.setGameMode(GameMode.SPECTATOR); } catch (Throwable ignored) {}
    }
    if (matchActive && role == RoleManager.Role.SPEEDRUNNER) {
      plugin.getDataManager().setEliminated(victim, true);
      try { plugin.getGlowManager().remove(victim); } catch (Throwable ignored) {}
      try { plugin.getActionBarManager().clear(victim); } catch (Throwable ignored) {}
      String killerName = resolveKillerName(victim);
      String titleStr = ChatColor.RED + "" + ChatColor.BOLD + safeName(victim) + " Death";
      String subStr;
      if (killerName == null) {
        subStr = ChatColor.GRAY + "by Environment";
      } else {
        subStr = ChatColor.GRAY + "by " + ChatColor.YELLOW + killerName;
      }
      for (Player p : Bukkit.getOnlinePlayers()) {
        if (p == null) continue;
        try {
          p.sendTitle(titleStr, subStr, 0, 50, 10);
        } catch (Throwable ignored) {}
      }
      // Eerie audio + dark particles at the death location must be emitted
      // before cleanup clears transient state.
      playEerie(victim.getLocation());
    }

    // Always clean transforms/freezes on death after broadcast/effects.
    safeCleanup(victim);
    if (matchActive && role == RoleManager.Role.SPEEDRUNNER) {
      try { plugin.getGameManager().checkWinConditions(); } catch (Throwable ignored) {}
    }
  }

  @EventHandler
  public void onRespawn(PlayerRespawnEvent e) {
    Player p = e.getPlayer();
    if (p == null) return;
    var role = plugin.getRoleManager().getRole(p);
    if (role == RoleManager.Role.NONE) return;
    boolean matchActive = plugin.getGameManager() != null && plugin.getGameManager().isMatchActive();
    if (matchActive && (role == RoleManager.Role.SPEEDRUNNER || role == RoleManager.Role.HUNTER)) {
      try { plugin.getGlowManager().remove(p); } catch (Throwable ignored) {}
      // Respawn into SPECTATOR for the remainder of the match.
      plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
        try {
          if (p.isOnline()) {
            p.setGameMode(GameMode.SPECTATOR);
          }
        } catch (Throwable ignored) {}
      }, 1L);
      return;
    }
    // Outside an active match: re-apply the starter kit on respawn.
    plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
      try {
        if (p.isOnline()) {
          plugin.getKitManager().applyKit(p, role);
        }
      } catch (Throwable ignored) {}
    }, 1L);
  }

  private void playEerie(Location deathLoc) {
    if (deathLoc == null || deathLoc.getWorld() == null) return;
    ConfigurationSection game = plugin.cfg().getConfigurationSection("game");
    // Layered eerie sounds
    List<?> sounds = game == null ? null : game.getList("elimination-sounds");
    if (sounds != null) {
      for (Object o : sounds) {
        if (!(o instanceof Map<?, ?> m)) continue;
        String sound = String.valueOf(m.get("sound"));
        float vol = toFloat(m.get("volume"), 1.0f);
        float pitch = toFloat(m.get("pitch"), 0.6f);
        for (Player p : Bukkit.getOnlinePlayers()) {
          if (p == null || !p.isOnline()) continue;
          try {
            plugin.getEffectManager().playSound(p, sound, vol, pitch);
          } catch (Throwable ignored) {}
        }
      }
    } else {
      // Fallback: single default eerie sound
      for (Player p : Bukkit.getOnlinePlayers()) {
        if (p == null || !p.isOnline()) continue;
        try {
          plugin.getEffectManager().playSound(p, "ENTITY_WARDEN_SONIC_BOOM", 1.2f, 0.6f);
        } catch (Throwable ignored) {}
      }
    }
    // SOUL + SMOKE particles at death location
    String soulP = game == null ? "SOUL" : game.getString("elimination-particle", "SOUL");
    String smokeP = game == null ? "SMOKE_NORMAL" : game.getString("elimination-particle-2", "SMOKE_NORMAL");
    int soulCount = game == null ? 60 : game.getInt("elimination-particle-count", 60);
    int smokeCount = game == null ? 40 : game.getInt("elimination-particle-count-2", 40);
    try {
      plugin.getEffectManager().spawnParticle(deathLoc, soulP, soulCount, 0.6, 1.2, 0.6, 0.02);
      plugin.getEffectManager().spawnParticle(deathLoc, smokeP, smokeCount, 0.4, 0.8, 0.4, 0.02);
    } catch (Throwable ignored) {}
  }

  private String resolveKillerName(Player victim) {
    try {
      if (victim.getLastDamageCause() instanceof EntityDamageByEntityEvent edbe) {
        if (edbe.getDamager() instanceof Player killer) {
          return safeName(killer);
        }
      }
    } catch (Throwable ignored) {}
    return null;
  }

  private String safeName(Player p) {
    try { return p.getName(); } catch (Throwable t) { return "Player"; }
  }

  private void safeCleanup(Player p) {
    // Death visuals/broadcasts run before this cleanup; cancel only tasks owned
    // by the eliminated player so other players' skill effects remain intact.
    try { plugin.getTaskManager().cancelPlayerTasks(p); } catch (Throwable ignored) {}
    try { plugin.getTransformManager().endTransform(p); } catch (Throwable ignored) {}
    try { plugin.getFreezeManager().unfreeze(p); } catch (Throwable ignored) {}
  }

  private float toFloat(Object o, float def) {
    if (o instanceof Number n) return n.floatValue();
    return def;
  }
}
