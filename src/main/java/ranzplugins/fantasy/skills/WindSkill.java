package ranzplugins.fantasy.skills;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.utils.Targets;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

public class WindSkill extends Skill {

  public WindSkill(Main plugin) {
    super(plugin, SkillType.WIND);
  }

  @Override
  public void cast(Player caster) {
    if (!canCast(caster)) return;
    ConfigurationSection s = cfg();
    double radius = d(s, "radius", 8.0);
    double targetKb = d(s, "target-knockback", 1.6);
    double targetUp = d(s, "target-upward", 1.0);
    double selfBoost = d(s, "self-boost", 1.2);
    double selfUp = d(s, "self-upward", 0.8);

    String sound = str(s, "sound", "ITEM_WIND_CHARGE_THROW");
    float vol = f(s, "sound-volume", 1.2f);
    float pitch = f(s, "sound-pitch", 1.0f);
    String particle = str(s, "particle", "CLOUD");
    int pCount = i(s, "particle-count", 40);

    applyCooldown(caster);
    Location loc = caster.getLocation();
    plugin.getEffectManager().playSound(loc, sound, vol, pitch);
    plugin.getEffectManager().ring(loc, radius, particle, pCount);
    plugin.getEffectManager().spawnParticle(loc, particle, pCount / 2, 0.5, 1.0, 0.5, 0.05);

    Vector look = loc.getDirection();
    Vector selfV = look.clone().multiply(selfBoost);
    selfV.setY(selfUp);
    try { caster.setVelocity(caster.getVelocity().add(selfV)); } catch (Throwable ignored) {}

    int affected = 0;
    for (LivingEntity target : Targets.safeLivingNear(plugin, loc, radius)) {
      if (!Targets.isValidSkillTarget(plugin, target, caster)) continue;
      Vector away = target.getLocation().toVector().subtract(loc.toVector());
      if (away.lengthSquared() < 1e-4) away = new Vector(0, 1, 0);
      away = away.normalize().multiply(targetKb);
      away.setY(targetUp);
      try { target.setVelocity(away); } catch (Throwable ignored) {}
      affected++;
    }
    plugin.getEffectManager().sendActionBar(caster, "§fWind burst! Pushed §e" + affected + "§f target(s).");
  }
}
