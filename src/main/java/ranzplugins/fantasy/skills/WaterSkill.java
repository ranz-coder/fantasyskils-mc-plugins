package ranzplugins.fantasy.skills;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.utils.Targets;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

public class WaterSkill extends Skill {

  public WaterSkill(Main plugin) {
    super(plugin, SkillType.WATER);
  }

  @Override
  public void cast(Player caster) {
    if (!canCast(caster)) return;
    ConfigurationSection s = cfg();
    double range = d(s, "range", 16.0);
    double radius = d(s, "radius", 4.0);
    double damage = d(s, "damage", 8.0);
    double knockback = d(s, "knockback", 2.0);
    int slowTicks = i(s, "slowness-ticks", 60);
    int slowAmp = i(s, "slowness-amplifier", 1);
    String sound = str(s, "sound", "ITEM_TRIDENT_THROW");
    float vol = f(s, "sound-volume", 1.2f);
    float pitch = f(s, "sound-pitch", 1.5f);
    String particle = str(s, "particle", "SPLASH");
    int pCount = i(s, "particle-count", 40);

    applyCooldown(caster);
    Location start = caster.getEyeLocation();
    if (start == null || start.getWorld() == null) return;
    Vector dir = start.getDirection().normalize();
    plugin.getEffectManager().playSound(start, sound, vol, pitch);

    int steps = (int) Math.max(1, range);
    int affected = 0;
    boolean hit = false;
    for (int i = 1; i <= steps; i++) {
      Location point = start.clone().add(dir.clone().multiply(i));
      plugin.getEffectManager().spawnParticle(point, particle, pCount / steps, 0.3, 0.3, 0.3, 0.05);
      for (LivingEntity target : Targets.safeLivingNear(plugin, point, radius)) {
        if (!Targets.isValidSkillTarget(plugin, target, caster)) continue;
        try { target.damage(damage, caster); } catch (Throwable ignored) {}
        Vector away = target.getLocation().toVector().subtract(start.toVector());
        if (away.lengthSquared() < 1e-4) away = dir.clone();
        away = away.normalize().multiply(knockback);
        away.setY(0.3);
        try { target.setVelocity(away); } catch (Throwable ignored) {}
        plugin.getEffectManager().applyPotion(target, "SLOWNESS", slowTicks, slowAmp, true, false);
        affected++;
        hit = true;
      }
      if (hit) break;
    }
    plugin.getEffectManager().sendActionBar(caster, "§9Water wave hit §e" + affected + "§9 target(s).");
  }
}
