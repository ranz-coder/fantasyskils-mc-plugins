package ranzplugins.fantasy.skills;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.utils.Targets;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

public class SandSkill extends Skill {

  public SandSkill(Main plugin) {
    super(plugin, SkillType.SAND);
  }

  @Override
  public void cast(Player caster) {
    if (!canCast(caster)) return;
    ConfigurationSection s = cfg();
    double radius = d(s, "radius", 7.0);
    int durationTicks = i(s, "duration-ticks", 120);
    double pull = d(s, "pull-strength", 0.2);
    double dot = d(s, "dot-damage", 1.0);
    int dotInterval = i(s, "dot-interval-ticks", 20);

    String sound = str(s, "sound", "BLOCK_SAND_PLACE");
    float vol = f(s, "sound-volume", 1.0f);
    float pitch = f(s, "sound-pitch", 0.8f);
    String particle = str(s, "particle", "SAND");
    int pCount = i(s, "particle-count", 30);

    ConfigurationSection slow = s == null ? null : s.getConfigurationSection("slowness");
    String slowPotion = slow != null ? slow.getString("potion", "SLOWNESS") : "SLOWNESS";
    int slowDur = slow != null ? slow.getInt("duration-ticks", 120) : 120;
    int slowAmp = slow != null ? slow.getInt("amplifier", 2) : 2;

    ConfigurationSection blind = s == null ? null : s.getConfigurationSection("blindness");
    String blindPotion = blind != null ? blind.getString("potion", "BLINDNESS") : "BLINDNESS";
    int blindDur = blind != null ? blind.getInt("duration-ticks", 60) : 60;
    int blindAmp = blind != null ? blind.getInt("amplifier", 0) : 0;

    applyCooldown(caster);
    Location center = caster.getLocation().clone().add(caster.getLocation().getDirection().multiply(3));
    center.setY(caster.getLocation().getY());
    plugin.getEffectManager().playSound(center, sound, vol, pitch);
    plugin.getEffectManager().ring(center, radius, particle, pCount);

    final int ticksTotal = durationTicks;
    final int ticksPerDot = Math.max(1, dotInterval);
    final double radiusF = radius;
    final double pullF = pull;
    final double dotF = dot;
    final String particleF = particle;
    final int pCountF = pCount;
    final String slowPotionF = slowPotion;
    final int slowDurF = slowDur;
    final int slowAmpF = slowAmp;
    final String blindPotionF = blindPotion;
    final int blindDurF = blindDur;
    final int blindAmpF = blindAmp;
    BukkitTask task = plugin.getServer().getScheduler().runTaskTimer(plugin, new Runnable() {
      int elapsed = 0;

      @Override
      public void run() {
        if (elapsed >= ticksTotal) return;
        try {
          plugin.getEffectManager().ring(center, radiusF * 0.6, particleF, pCountF / 4);
        } catch (Throwable ignored) {}
        for (LivingEntity target : Targets.safeLivingNear(plugin, center, radiusF)) {
          if (!Targets.isValidSkillTarget(plugin, target, caster)) continue;
          Vector dir = center.toVector().subtract(target.getLocation().toVector());
          if (dir.lengthSquared() > 1e-4) {
            dir = dir.normalize().multiply(pullF);
            try { target.setVelocity(dir); } catch (Throwable ignored) {}
          }
          plugin.getEffectManager().applyPotion(target, slowPotionF, slowDurF, slowAmpF, true, false);
          plugin.getEffectManager().applyPotion(target, blindPotionF, blindDurF, blindAmpF, true, false);
          if (elapsed % ticksPerDot == 0) {
            try { target.damage(dotF); } catch (Throwable ignored) {}
          }
        }
        elapsed += ticksPerDot;
      }
    }, 0L, ticksPerDot);
    plugin.getTaskManager().registerPlayerMatchTask(caster, task);

    BukkitTask cancelTask = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
      try { task.cancel(); } catch (IllegalStateException ignored) {}
      plugin.getTaskManager().cancel(task);
    }, durationTicks + 1L);
    plugin.getTaskManager().registerPlayerMatchTask(caster, cancelTask);

    plugin.getEffectManager().sendActionBar(caster, "§eSandstorm unleashed!");
  }
}
