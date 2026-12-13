package ranzplugins.fantasy.skills;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.utils.Targets;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

public class IceSkill extends Skill {

  public IceSkill(Main plugin) {
    super(plugin, SkillType.ICE);
  }

  @Override
  public void cast(Player caster) {
    if (!canCast(caster)) return;
    ConfigurationSection s = cfg();
    double radius = d(s, "radius", 10.0);
    int freezeTicks = Math.max(1, Math.min(12000, i(s, "freeze-duration-ticks", 100)));
    String sound = str(s, "freeze-sound", "BLOCK_GLASS_BREAK");
    float vol = f(s, "freeze-sound-volume", 1.0f);
    float pitch = f(s, "freeze-sound-pitch", 1.5f);
    String particle = str(s, "freeze-particle", "SNOWFLAKE");
    int pCount = i(s, "freeze-particle-count", 30);

    applyCooldown(caster);
    Location loc = caster.getLocation();
    // Always play sound + ring even if no targets are hit.
    plugin.getEffectManager().playSound(loc, sound, vol, pitch);
    plugin.getEffectManager().ring(loc, radius, particle, pCount);

    long freezeMillis = freezeTicks * 50L;
    int affected = 0;
    List<LivingEntity> frozenTargets = new ArrayList<>();
    List<LivingEntity> candidates = Targets.safeLivingNear(plugin, loc, radius);
    for (LivingEntity target : candidates) {
      if (!Targets.isValidSkillTarget(plugin, target, caster)) continue;
      try {
        if (target.getWorld() != loc.getWorld() || target.getLocation().distanceSquared(loc) > radius * radius) continue;
        plugin.getFreezeManager().freeze(target, freezeMillis);
        if (plugin.getFreezeManager().isFrozen(target)) {
          frozenTargets.add(target);
          plugin.getEffectManager().spawnParticle(target.getLocation().add(0, 1, 0), particle,
              Math.max(1, pCount / 5), 0.4, 0.8, 0.4, 0.01);
          affected++;
        }
      } catch (Throwable ignored) {}
    }
    plugin.getEffectManager().sendActionBar(caster, "§bFroze §e" + affected + "§b target(s).");

    // Post-freeze slowness applies ONLY to entities that were actually
    // frozen in this cast (the FreezeManager tracks them as
    // "recently frozen" for ~10s after the freeze ends).
    ConfigurationSection slow = s == null ? null : s.getConfigurationSection("post-slow");
    String potion = slow != null ? slow.getString("potion", "SLOWNESS") : "SLOWNESS";
    int slowDuration = slow != null ? slow.getInt("duration-ticks", 100) : 100;
    int slowAmp = slow != null ? slow.getInt("amplifier", 1) : 1;
    boolean slowAmbient = slow == null || slow.getBoolean("ambient", true);
    boolean slowParticles = slow == null || slow.getBoolean("particles", true);

    BukkitTask task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
      try {
        if (plugin.getGameManager() == null || !plugin.getGameManager().isMatchActive()) {
          for (LivingEntity target : frozenTargets) plugin.getFreezeManager().clearRecentlyFrozen(target);
          return;
        }
        for (LivingEntity target : frozenTargets) {
          if (target == null || !target.isValid() || target.isDead()) continue;
          // Use the list captured by this cast rather than scanning the old
          // radius: targets may have been moved or knocked away after release.
          if (!Targets.isValidSkillTarget(plugin, target, caster)) continue;
          if (!plugin.getFreezeManager().wasRecentlyFrozen(target)) continue;
          plugin.getEffectManager().applyPotion(target, potion, slowDuration, slowAmp, slowAmbient, slowParticles);
          plugin.getFreezeManager().clearRecentlyFrozen(target);
        }
      } catch (Throwable ignored) {}
    }, freezeTicks + 1L);
    plugin.getTaskManager().registerPlayerMatchTask(caster, task);
  }
}
