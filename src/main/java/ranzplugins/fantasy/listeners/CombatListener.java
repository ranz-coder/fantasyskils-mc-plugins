package ranzplugins.fantasy.listeners;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.game.GameManager;
import ranzplugins.fantasy.managers.TransformManager;

/** Friendly fire, skill damage, knockback, fall protection and disguise interruption. */
public final class CombatListener implements Listener {
    private final Main plugin;
    private final Map<UUID, Long> fallSafe = new HashMap<>();
    private Entity pending;
    private boolean denied;

    public CombatListener(Main plugin) {
        this.plugin = plugin;
    }

    /** Skill damage. Returns false if a protection plugin cancelled it, so nothing else applies. */
    public boolean hit(Player caster, LivingEntity target, double amount) {
        if (amount <= 0) return true;
        Entity previous = pending;
        boolean previousDenied = denied;
        pending = target;
        denied = false;
        try {
            target.damage(amount, caster);
            return !denied;
        } finally {
            pending = previous;
            denied = previousDenied;
        }
    }

    public void push(LivingEntity target, Vector velocity) {
        if (target.isDead() || plugin.getFreezeManager().isFrozen(target)) return;
        if (!Double.isFinite(velocity.getX()) || !Double.isFinite(velocity.getY())
                || !Double.isFinite(velocity.getZ())) return;
        target.setVelocity(new Vector(clamp(velocity.getX()), clamp(velocity.getY()), clamp(velocity.getZ())));
    }

    private static double clamp(double value) {
        return Math.max(-3.9, Math.min(3.9, value));
    }

    public void protectFromFall(Player player, int ticks) {
        fallSafe.put(player.getUniqueId(), System.currentTimeMillis() + ticks * 50L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFriendlyFire(EntityDamageByEntityEvent event) {
        if (plugin.getGameManager().getPhase() == GameManager.Phase.IDLE) return;
        Player attacker = attacker(event.getDamager());
        if (attacker == null) return;
        Entity victim = event.getEntity();
        Player owner = plugin.getTransformManager().ownerOf(victim);
        if (owner != null) victim = owner;
        if (victim instanceof Player other && !other.equals(attacker)
                && plugin.getRoleManager().sameTeam(attacker, other)) {
            event.setCancelled(true);
        }
    }

    /** A disguise entity is never hurt itself; the hit goes to whoever wears it. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDisguiseHit(EntityDamageEvent event) {
        if (!event.getEntity().getScoreboardTags().contains(TransformManager.DISGUISE_TAG)) return;
        event.setCancelled(true);
        Player owner = plugin.getTransformManager().ownerOf(event.getEntity());
        if (owner == null || !(event instanceof EntityDamageByEntityEvent byEntity)) return;
        Player attacker = attacker(byEntity.getDamager());
        if (attacker == null || attacker.equals(owner)) return;
        plugin.getTransformManager().end(owner);
        owner.damage(event.getDamage(), attacker);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        Long until = fallSafe.remove(event.getEntity().getUniqueId());
        if (until != null && until >= System.currentTimeMillis()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onResult(EntityDamageEvent event) {
        if (event.getEntity().equals(pending)) denied = event.isCancelled();
        if (event.isCancelled()) return;
        if (event.getEntity() instanceof Player victim && plugin.getTransformManager().isTransformed(victim)) {
            plugin.getTransformManager().end(victim);
        }
        if (event instanceof EntityDamageByEntityEvent byEntity) {
            Player attacker = attacker(byEntity.getDamager());
            // Skill damage does not break the disguise; casting already handles that.
            if (attacker != null && pending == null && plugin.getTransformManager().isTransformed(attacker)) {
                plugin.getTransformManager().end(attacker);
            }
        }
    }

    private static Player attacker(Entity damager) {
        if (damager instanceof Player player) return player;
        return damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player
                ? player : null;
    }
}
