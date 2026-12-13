package ranzplugins.fantasy.listeners;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.RoleManager;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;

/**
 * Friendly fire protection: Hunters cannot damage each other; Speedrunners
 * cannot damage each other (melee or projectile).
 */
public class CombatListener implements Listener {

  private final Main plugin;

  public CombatListener(Main plugin) {
    this.plugin = plugin;
  }

  @EventHandler
  public void onEntityDamage(EntityDamageByEntityEvent e) {
    if (!(e.getEntity() instanceof Player victim)) return;
    Player attacker = resolveAttacker(e.getDamager());
    if (attacker == null || attacker == victim) return;

    // Same-team friendly fire block
    if (plugin.getRoleManager().areFriendly(attacker, victim)) {
      e.setCancelled(true);
      return;
    }
  }

  @EventHandler
  public void onProjectileLaunch(ProjectileLaunchEvent e) {
    // No-op here; we resolve projectile source at damage time.
  }

  @EventHandler
  public void onDamage(EntityDamageEvent e) {
    // Eliminated speedrunners take no damage (ghost state)
    if (e.getEntity() instanceof Player victim) {
      if (plugin.getDataManager().isEliminated(victim)) {
        // Allow only void-damage to be cancelled
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID) {
          e.setCancelled(true);
        }
      }
    }
  }

  private Player resolveAttacker(org.bukkit.entity.Entity damager) {
    if (damager instanceof Player p) return p;
    if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
    return null;
  }
}
