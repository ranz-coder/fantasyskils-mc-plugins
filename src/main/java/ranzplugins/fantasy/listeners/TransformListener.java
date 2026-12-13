package ranzplugins.fantasy.listeners;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.RoleManager;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;

/**
 * Cancels an active Transform disguise when the player attacks, takes damage,
 * or casts another skill.
 */
public class TransformListener implements Listener {

  private final Main plugin;

  public TransformListener(Main plugin) {
    this.plugin = plugin;
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onAttack(EntityDamageByEntityEvent e) {
    if (e.getDamager() instanceof Player attacker) {
      if (plugin.getTransformManager().isTransformed(attacker)) {
        plugin.getTransformManager().endTransform(attacker);
        plugin.getEffectManager().sendActionBar(attacker, "§dTransform cancelled (attack).");
      }
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onTakeDamage(EntityDamageEvent e) {
    if (e.getEntity() instanceof Player victim) {
      if (plugin.getTransformManager().isTransformed(victim)) {
        plugin.getTransformManager().endTransform(victim);
        plugin.getEffectManager().sendActionBar(victim, "§dTransform cancelled (damage taken).");
      }
    }
  }

  // Skill cast interrupts transform: handled in AbilityListener by checking before cast.
}
