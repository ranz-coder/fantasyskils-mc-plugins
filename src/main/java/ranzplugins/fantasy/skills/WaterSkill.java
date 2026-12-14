package ranzplugins.fantasy.skills;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.utils.Targets;

public final class WaterSkill extends Skill {
    public WaterSkill(Main plugin) {
        super(plugin, SkillType.WATER);
    }

    @Override
    public void cast(Player caster) {
        double range = num("range", 16);
        double width = Math.min(num("radius", 2), 4);
        String particle = str("particle", "SPLASH");
        Location start = caster.getEyeLocation().subtract(0, 0.3, 0);
        Vector direction = start.getDirection().normalize();
        Set<UUID> hit = new HashSet<>();

        sound("sound", "ITEM_TRIDENT_THROW", start);
        plugin.getTaskManager().timer(caster.getUniqueId(), 1, elapsed -> {
            // One block per tick in half steps, so walls and targets are not skipped.
            for (double travelled = elapsed + 0.5; travelled <= elapsed + 1; travelled += 0.5) {
                if (travelled > range) return false;
                Location point = start.clone().add(direction.clone().multiply(travelled));
                if (!point.getBlock().isPassable()) return false;
                fx().spawnParticle(point, particle, Math.max(2, whole("particle-count", 40) / 4), 0.4, 0.1);
                fx().spawnParticle(point, "BUBBLE_POP", 4, 0.35, 0.02);
                for (LivingEntity target : Targets.around(plugin, caster, point, width)) {
                    if (hit.add(target.getUniqueId())) strike(caster, target, direction);
                }
            }
            return true;
        });
        plugin.getActionBarManager().notice(caster, "&9Water wave released!");
    }

    private void strike(Player caster, LivingEntity target, Vector direction) {
        if (!plugin.getCombat().hit(caster, target, num("damage", 8))) return;
        fx().applyPotion(target, "SLOWNESS", whole("slowness-ticks", 60), whole("slowness-amplifier", 1), true, false);
        fx().playSound(target.getLocation(), "ENTITY_PLAYER_SPLASH_HIGH_SPEED", 0.8f, 1f);
        plugin.getCombat().push(target, Targets.flat(direction).multiply(num("knockback", 2)).setY(0.3));
    }
}
