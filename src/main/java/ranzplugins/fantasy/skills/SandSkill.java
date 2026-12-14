package ranzplugins.fantasy.skills;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.utils.Targets;

public final class SandSkill extends Skill {
    public SandSkill(Main plugin) {
        super(plugin, SkillType.SAND);
    }

    @Override
    public void cast(Player caster) {
        Location center = aim(caster, num("range", 16));
        double radius = num("radius", 7);
        int duration = whole("duration-ticks", 120);
        int interval = Math.max(2, whole("dot-interval-ticks", 20) / 2 * 2);
        String particle = str("particle", "FALLING_DUST");
        String block = str("particle-block", "SAND");
        int count = Math.max(1, whole("particle-count", 30) / 10);

        sound("sound", "BLOCK_SAND_PLACE", center);
        fx().ring(center, radius, particle, whole("particle-count", 30), block);
        plugin.getTaskManager().timer(caster.getUniqueId(), 2, elapsed -> {
            if (elapsed >= duration) return false;
            for (int arm = 0; arm < 3; arm++) {
                for (int level = 0; level < 6; level++) {
                    double angle = elapsed * 0.2 + arm * Math.PI * 2 / 3 + level * 0.45;
                    double distance = radius * (0.35 + 0.65 * level / 5);
                    fx().spawnParticle(center.clone().add(Math.cos(angle) * distance, 0.3 + level * 0.45,
                            Math.sin(angle) * distance), particle, count, 0.15, 0, block);
                }
            }
            if (elapsed % interval == 0) affect(caster, center, radius);
            return true;
        });
        plugin.getActionBarManager().notice(caster, "&eSandstorm unleashed!");
    }

    private void affect(Player caster, Location center, double radius) {
        for (LivingEntity target : Targets.around(plugin, caster, center, radius)) {
            Vector before = target.getVelocity();
            if (!plugin.getCombat().hit(caster, target, num("dot-damage", 1))) continue;
            potion(target, "slowness", "SLOWNESS");
            potion(target, "blindness", "BLINDNESS");
            Vector pull = Targets.flat(center.toVector().subtract(target.getLocation().toVector()));
            plugin.getCombat().push(target, before.add(pull.multiply(num("pull-strength", 0.2))));
        }
    }

    private void potion(LivingEntity target, String section, String fallback) {
        fx().applyPotion(target, str(section + ".potion", fallback), whole(section + ".duration-ticks", 40),
                whole(section + ".amplifier", 0), true, false);
    }
}
