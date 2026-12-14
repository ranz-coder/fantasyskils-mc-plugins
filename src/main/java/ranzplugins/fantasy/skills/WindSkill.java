package ranzplugins.fantasy.skills;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.utils.Targets;

public final class WindSkill extends Skill {
    public WindSkill(Main plugin) {
        super(plugin, SkillType.WIND);
    }

    @Override
    public void cast(Player caster) {
        double radius = num("radius", 8);
        Location center = caster.getLocation();
        String particle = str("particle", "CLOUD");

        sound("sound", "ENTITY_WIND_CHARGE_WIND_BURST", center);
        fx().ring(center, radius / 2, particle, whole("particle-count", 40), "SAND");
        fx().spawnParticle(center.clone().add(0, 1, 0), particle, whole("particle-count", 40) / 2, 0.6, 0.15);
        fx().spawnParticle(center.clone().add(0, 1, 0), "SWEEP_ATTACK", 6, 1.2, 0);

        int count = 0;
        for (LivingEntity target : Targets.around(plugin, caster, center, radius)) {
            if (!plugin.getCombat().hit(caster, target, num("damage", 1))) continue;
            Vector away = Targets.flat(target.getLocation().toVector().subtract(center.toVector()));
            plugin.getCombat().push(target,
                    away.multiply(num("target-knockback", 1.6)).setY(num("target-upward", 1)));
            count++;
        }

        if (!caster.isInsideVehicle()) {
            Vector boost = Targets.flat(center.getDirection()).multiply(num("self-boost", 1.2))
                    .setY(num("self-upward", 0.8));
            plugin.getCombat().push(caster, boost);
            plugin.getCombat().protectFromFall(caster, 100);
        }
        plugin.getActionBarManager().notice(caster, "&fWind burst pushed &e" + count + "&f target(s).");
    }
}
