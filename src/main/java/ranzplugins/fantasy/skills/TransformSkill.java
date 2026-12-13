package ranzplugins.fantasy.skills;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.TransformManager;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

public class TransformSkill extends Skill {

  public TransformSkill(Main plugin) {
    super(plugin, SkillType.TRANSFORM);
  }

  @Override
  public void cast(Player caster) {
    if (!canCast(caster)) return;
    ConfigurationSection s = cfg();
    int durationTicks = Math.max(1, Math.min(12000, i(s, "duration-ticks", 300)));

    String startSound = str(s, "start-sound", "BLOCK_PORTAL_TRIGGER");
    float startVol = f(s, "start-sound-volume", 1.0f);
    float startPitch = f(s, "start-sound-pitch", 1.0f);
    String endSound = str(s, "end-sound", "BLOCK_PORTAL_TRAVEL");
    float endVol = f(s, "end-sound-volume", 0.8f);
    float endPitch = f(s, "end-sound-pitch", 1.0f);

    String helixParticle = str(s, "helix-particle", "PORTAL");
    int helixCount = i(s, "helix-particle-count", 60);
    String enchantParticle = str(s, "enchant-particle", "ENCHANT");
    int enchantCount = i(s, "enchant-particle-count", 40);
    String cloudParticle = str(s, "cloud-particle", "CLOUD");
    int cloudCount = i(s, "cloud-particle-count", 20);

    applyCooldown(caster);

    // Toggle: if already transformed, end and return.
    if (plugin.getTransformManager().isTransformed(caster)) {
      endTransformEffects(caster, endSound, endVol, endPitch, helixParticle, helixCount, enchantParticle, enchantCount, cloudParticle, cloudCount);
      plugin.getTransformManager().endTransform(caster);
      plugin.getEffectManager().sendActionBar(caster, "§dReverted to normal form.");
      return;
    }

    // Determine form: prefer a captured target if one was set via right-click.
    TransformManager.FormKind kind = plugin.getTransformManager().getCapturedKind(caster);
    String formId = plugin.getTransformManager().getCapturedForm(caster);
    if (kind == null || formId == null) {
      kind = pickKind(caster);
      formId = kind == TransformManager.FormKind.MOB
          ? plugin.getTransformManager().currentMobForm(caster)
          : plugin.getTransformManager().currentBlockForm(caster);
    }
    plugin.getTransformManager().clearCaptured(caster);

    Location loc = caster.getLocation();
    plugin.getEffectManager().playSound(loc, startSound, startVol, startPitch);
    plugin.getEffectManager().helix(loc, 0.8, 2.2, helixParticle, helixCount, 3);
    plugin.getEffectManager().spawnParticle(loc.clone().add(0, 1, 0), enchantParticle, enchantCount, 0.6, 1.0, 0.6, 0.1);
    plugin.getEffectManager().spawnParticle(loc, cloudParticle, cloudCount, 0.4, 0.4, 0.4, 0.02);

    if (kind == TransformManager.FormKind.MOB) {
      plugin.getTransformManager().startMobTransform(caster, formId, durationTicks);
    } else if (kind == TransformManager.FormKind.BLOCK) {
      plugin.getTransformManager().startBlockTransform(caster, formId, durationTicks);
    } else {
      plugin.getTransformManager().startItemTransform(caster, formId, durationTicks);
    }
    if (!plugin.getTransformManager().isTransformed(caster)) {
      plugin.getEffectManager().sendActionBar(caster, "§cTransform could not start; the form was unavailable.");
      return;
    }
    plugin.getEffectManager().sendActionBar(caster, "§dTransformed into §e" + formId + "§d for §e" + (durationTicks / 20) + "s§d.");

    final int dur = durationTicks;
    final String endSF = endSound;
    final float endVF = endVol;
    final float endPF = endPitch;
    final String helixPF = helixParticle;
    final int helixCF = helixCount;
    final String enchPF = enchantParticle;
    final int enchCF = enchantCount;
    final String cloudPF = cloudParticle;
    final int cloudCF = cloudCount;
    var task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
      try {
        if (caster.isOnline() && plugin.getTransformManager().isTransformed(caster)) {
          endTransformEffects(caster, endSF, endVF, endPF, helixPF, helixCF, enchPF, enchCF, cloudPF, cloudCF);
          plugin.getTransformManager().endTransform(caster);
          plugin.getEffectManager().sendActionBar(caster, "§dTransform ended.");
        } else {
          plugin.getTransformManager().endTransform(caster);
        }
      } catch (Throwable ignored) {}
    }, Math.max(1, dur));
    plugin.getTransformManager().registerExpiryTask(caster, task);
  }

  public void cycleForm(Player caster) {
    TransformManager.FormKind current = pickKind(caster);
    if (current == TransformManager.FormKind.MOB) {
      String newForm = plugin.getTransformManager().cycleBlockForm(caster);
      plugin.getEffectManager().sendActionBar(caster, "§dForm switched to §eBLOCK§d: §e" + newForm);
    } else {
      String newForm = plugin.getTransformManager().cycleMobForm(caster);
      plugin.getEffectManager().sendActionBar(caster, "§dForm switched to §eMOB§d: §e" + newForm);
    }
  }

  private TransformManager.FormKind pickKind(Player p) {
    int mobIdx = plugin.getTransformManager().formIndexMobRaw(p);
    int blkIdx = plugin.getTransformManager().formIndexBlockRaw(p);
    int total = mobIdx + blkIdx;
    return (total % 2 == 0) ? TransformManager.FormKind.MOB : TransformManager.FormKind.BLOCK;
  }

  private void endTransformEffects(Player caster, String endSound, float vol, float pitch,
                                   String helixP, int helixC, String enchP, int enchC, String cloudP, int cloudC) {
    try {
      Location loc = caster.getLocation();
      plugin.getEffectManager().playSound(loc, endSound, vol, pitch);
      plugin.getEffectManager().helix(loc, 0.8, 2.2, helixP, helixC, 3);
      plugin.getEffectManager().spawnParticle(loc.clone().add(0, 1, 0), enchP, enchC, 0.6, 1.0, 0.6, 0.1);
      plugin.getEffectManager().spawnParticle(loc, cloudP, cloudC, 0.4, 0.4, 0.4, 0.02);
    } catch (Throwable ignored) {}
  }
}
