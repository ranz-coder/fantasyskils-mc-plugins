package ranzplugins.fantasy.utils;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.util.Vector;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.RoleManager;
import ranzplugins.fantasy.managers.TransformManager;

/** Who skills may affect: Hunters and living mobs, never Speedrunners. */
public final class Targets {
    private Targets() {
    }

    public static boolean isValidSkillTarget(Main plugin, Entity entity, Player caster) {
        if (!(entity instanceof LivingEntity target) || target instanceof ArmorStand) return false;
        if (target.equals(caster) || !target.isValid() || target.isDead() || target.isInvulnerable()) return false;
        if (target.getScoreboardTags().contains(TransformManager.DISGUISE_TAG) || target.hasMetadata("NPC")) {
            return false;
        }
        if (target instanceof Player other) {
            return plugin.getRoleManager().getRole(other) == RoleManager.Role.HUNTER
                    && other.getGameMode() != GameMode.SPECTATOR && other.getGameMode() != GameMode.CREATIVE;
        }
        // Pets belonging to a Speedrunner are on their side.
        if (target instanceof Tameable pet && pet.getOwner() != null) {
            return plugin.getRoleManager().getRole(pet.getOwner().getUniqueId()) != RoleManager.Role.SPEEDRUNNER;
        }
        return true;
    }

    public static List<LivingEntity> around(Main plugin, Player caster, Location center, double radius) {
        List<LivingEntity> found = new ArrayList<>();
        if (center.getWorld() == null) return found;
        double reach = radius + 2;
        for (Entity entity : center.getWorld().getNearbyEntities(center, reach, reach, reach)) {
            if (!isValidSkillTarget(plugin, entity, caster)) continue;
            // Accept a hit on either the feet or the middle of the body.
            Location feet = entity.getLocation();
            if (feet.distanceSquared(center) <= radius * radius
                    || feet.add(0, entity.getHeight() / 2, 0).distanceSquared(center) <= radius * radius) {
                found.add((LivingEntity) entity);
            }
        }
        return found;
    }

    /** Horizontal unit vector, or zero when the input points straight up or down. */
    public static Vector flat(Vector vector) {
        Vector result = vector.clone().setY(0);
        return result.lengthSquared() < 1.0E-6 ? new Vector() : result.normalize();
    }
}
