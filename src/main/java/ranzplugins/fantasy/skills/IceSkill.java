package ranzplugins.fantasy.skills;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.utils.Targets;

public final class IceSkill extends Skill {
    public IceSkill(Main plugin) {
        super(plugin, SkillType.ICE);
    }

    @Override
    public void cast(Player caster) {
        double radius = num("radius", 10);
        String particle = str("freeze-particle", "SNOWFLAKE");
        Location center = caster.getLocation();

        // Effects first, so they play even when nothing is in range.
        sound("freeze-sound", "BLOCK_GLASS_BREAK", center);
        fx().ring(center, radius, particle, whole("freeze-particle-count", 30) * 2, "ICE");
        fx().spawnParticle(center.clone().add(0, 1, 0), particle, whole("freeze-particle-count", 30), 0.6, 0.05);

        int count = 0;
        for (LivingEntity target : Targets.around(plugin, caster, center, radius)) {
            if (!plugin.getCombat().hit(caster, target, num("damage", 0.5))) continue;
            if (target.isDead()) continue;
            plugin.getFreezeManager().freeze(caster, target, whole("freeze-duration-ticks", 100));
            count++;
        }
        plugin.getActionBarManager().notice(caster, "&bFroze &e" + count + "&b target(s).");
    }
}
