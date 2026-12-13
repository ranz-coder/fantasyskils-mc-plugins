package ranzplugins.fantasy.utils;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.RoleManager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * Helper that decides whether a given {@link LivingEntity} is a valid
 * target for an offensive/control Fantasy skill cast by a Speedrunner.
 *
 * <p>Rules:
 * <ul>
 *   <li>{@code true} for Hunter players (excluding the caster).</li>
 *   <li>{@code true} for non-player {@link LivingEntity} mobs (e.g. zombies,
 *       creepers, skeletons, animals, hostile mobs).</li>
 *   <li>{@code false} for the casting player themselves.</li>
 *   <li>{@code false} for fellow Speedrunners — skills must NEVER hit them.</li>
 *   <li>{@code false} for non-living or visual entities: {@link ArmorStand},
 *       {@link Display} (BlockDisplay / ItemDisplay), dropped items, etc.
 *       — these are filtered because they are not real targets.</li>
 * </ul>
 *
 * <p>Every method is null-safe and never throws.
 */
public final class Targets {

  private Targets() {}

  /** True if {@code target} is a valid skill target for {@code caster}. */
  public static boolean isValidSkillTarget(Main plugin, LivingEntity target, Player caster) {
    if (plugin == null) return false;
    if (target == null || caster == null) return false;
    if (target == caster) return false;
    if (!target.isValid()) return false;
    if (target.isDead()) return false;

    // Filter out armor stands and display entities (visual-only).
    if (target instanceof ArmorStand) return false;
    if (target instanceof Display) return false;

    // Player targets: Hunters yes, fellow Speedrunners never, NONE never.
    if (target instanceof Player other) {
      try {
        RoleManager.Role role = plugin.getRoleManager().getRole(other);
        if (role == RoleManager.Role.SPEEDRUNNER) return false;
        if (role == RoleManager.Role.HUNTER) return true;
        // Players with no role are NOT valid skill targets by default.
        return false;
      } catch (Throwable t) {
        return false;
      }
    }

    // Any other LivingEntity is a mob: valid target.
    return true;
  }

  /** Convenience: distance check combined with the validity check. */
  public static boolean isValidTargetInRange(Main plugin, LivingEntity target, Player caster,
                                             org.bukkit.Location origin, double radius) {
    if (!isValidSkillTarget(plugin, target, caster)) return false;
    if (origin == null || origin.getWorld() == null) return false;
    try {
      if (target.getWorld() != origin.getWorld()) return false;
      double dist = target.getLocation().distance(origin);
      return dist <= radius;
    } catch (Throwable t) {
      return false;
    }
  }

  /** Safe iteration over living entities around a location. */
  public static java.util.List<LivingEntity> safeLivingNear(Main plugin, org.bukkit.Location loc, double radius) {
    java.util.List<LivingEntity> out = new java.util.ArrayList<>();
    if (plugin == null || loc == null || loc.getWorld() == null) return out;
    try {
      for (Entity e : loc.getWorld().getNearbyEntities(loc, radius, radius, radius)) {
        if (e instanceof LivingEntity le) out.add(le);
      }
    } catch (Throwable ignored) {}
    return out;
  }
}
