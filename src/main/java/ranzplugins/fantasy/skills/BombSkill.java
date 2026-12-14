package ranzplugins.fantasy.skills;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.utils.Targets;

public final class BombSkill extends Skill {
    public BombSkill(Main plugin) {
        super(plugin, SkillType.BOMB);
    }

    @Override
    public void cast(Player caster) {
        Location center = aim(caster, num("range", 20));
        int fuse = whole("fuse-ticks", 40);
        double radius = num("radius", 6);
        String warning = str("warning-particle", "FLAME");

        sound("warning-sound", "ENTITY_TNT_PRIMED", center);
        plugin.getTaskManager().timer(caster.getUniqueId(), 2, elapsed -> {
            if (elapsed >= fuse) {
                detonate(caster, center, radius);
                return false;
            }
            fx().spawnParticle(center.clone().add(0, 0.4, 0), warning, whole("warning-particle-count", 20) / 4,
                    0.2, 0.02);
            fx().ring(center, radius, warning, 20, "TNT");
            if (elapsed % 10 == 0) {
                fx().playSound(center, "BLOCK_NOTE_BLOCK_HAT", 1f, 1f + (float) elapsed / Math.max(1, fuse));
            }
            return true;
        });
        plugin.getActionBarManager().notice(caster, "&cBomb planted!");
    }

    private void detonate(Player caster, Location center, double radius) {
        sound("detonate-sound", "ENTITY_GENERIC_EXPLODE", center);
        fx().spawnParticle(center, str("detonate-particle", "EXPLOSION"), whole("detonate-particle-count", 30),
                radius / 4, 0.1);
        for (LivingEntity target : Targets.around(plugin, caster, center, radius)) {
            Vector away = target.getLocation().toVector().subtract(center.toVector());
            double falloff = 1 - 0.6 * Math.min(1, away.length() / Math.max(0.1, radius));
            if (!plugin.getCombat().hit(caster, target, num("damage", 12) * falloff)) continue;
            Vector push = Targets.flat(away).multiply(num("knockback", 1.5) * falloff).setY(0.3 + 0.3 * falloff);
            plugin.getCombat().push(target, push);
        }
        if (plugin.getConfig().getBoolean("skills.bomb.destroy-blocks", false) && center.getWorld() != null) {
            center.getWorld().createExplosion(center, (float) num("explosion-power", 2.5), false, true, caster);
        }
    }
}
