package ranzplugins.fantasy.skills;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.utils.Targets;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

public class BombSkill extends Skill {

  public BombSkill(Main plugin) {
    super(plugin, SkillType.BOMB);
  }

  @Override
  public void cast(Player caster) {
    if (!canCast(caster)) return;
    ConfigurationSection s = cfg();
    int fuseTicks = i(s, "fuse-ticks", 40);
    double radius = d(s, "radius", 6.0);
    double damage = d(s, "damage", 12.0);
    double knockback = d(s, "knockback", 1.5);

    String warnSound = str(s, "warning-sound", "ENTITY_TNT_PRIMED");
    float warnVol = f(s, "warning-sound-volume", 1.0f);
    float warnPitch = f(s, "warning-sound-pitch", 1.0f);
    String warnParticle = str(s, "warning-particle", "FLAME");
    int warnCount = i(s, "warning-particle-count", 20);

    String detSound = str(s, "detonate-sound", "ENTITY_GENERIC_EXPLODE");
    float detVol = f(s, "detonate-sound-volume", 1.5f);
    float detPitch = f(s, "detonate-sound-pitch", 1.0f);
    String detParticle = str(s, "detonate-particle", "EXPLOSION");
    int detCount = i(s, "detonate-particle-count", 30);

    applyCooldown(caster);

    Location target = caster.getLocation().clone().add(caster.getLocation().getDirection().multiply(2));
    target.setY(caster.getLocation().getY());

    plugin.getEffectManager().playSound(target, warnSound, warnVol, warnPitch);
    plugin.getEffectManager().spawnParticle(target, warnParticle, warnCount, 0.4, 0.4, 0.4, 0.05);
    plugin.getEffectManager().sendActionBar(caster, "§cBomb planted! Detonating in §e" + (fuseTicks / 20) + "s§c.");

    final double radiusF = radius;
    final double damageF = damage;
    final double knockbackF = knockback;
    final String detSoundF = detSound;
    final float detVolF = detVol;
    final float detPitchF = detPitch;
    final String detParticleF = detParticle;
    final int detCountF = detCount;
    BukkitTask task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
      detonate(target, radiusF, damageF, knockbackF, detSoundF, detVolF, detPitchF, detParticleF, detCountF, caster);
    }, fuseTicks);
    plugin.getTaskManager().registerPlayerMatchTask(caster, task);
  }

  private void detonate(Location loc, double radius, double damage, double knockback,
                        String sound, float vol, float pitch, String particle, int pCount, Player caster) {
    if (loc == null || loc.getWorld() == null) return;
    try {
      plugin.getEffectManager().playSound(loc, sound, vol, pitch);
      plugin.getEffectManager().spawnParticle(loc, particle, pCount, 0.6, 0.6, 0.6, 0.1);
      plugin.getEffectManager().ring(loc, radius, particle, 30);
    } catch (Throwable ignored) {}

    for (LivingEntity target : Targets.safeLivingNear(plugin, loc, radius)) {
      if (!Targets.isValidSkillTarget(plugin, target, caster)) continue;
      double dist;
      try { dist = target.getLocation().distance(loc); } catch (Throwable t) { continue; }
      if (dist > radius) continue;
      double falloff = 1.0 - (dist / radius);
      try { target.damage(damage * falloff, caster); } catch (Throwable ignored) {}
      Vector dir = target.getLocation().toVector().subtract(loc.toVector());
      if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 1, 0);
      dir = dir.normalize().multiply(knockback * falloff);
      dir.setY(dir.getY() + 0.4 * falloff);
      try { target.setVelocity(dir); } catch (Throwable ignored) {}
    }
  }
}
