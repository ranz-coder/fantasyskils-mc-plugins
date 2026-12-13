package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.skills.BombSkill;
import ranzplugins.fantasy.skills.IceSkill;
import ranzplugins.fantasy.skills.SandSkill;
import ranzplugins.fantasy.skills.Skill;
import ranzplugins.fantasy.skills.SkillType;
import ranzplugins.fantasy.skills.TransformSkill;
import ranzplugins.fantasy.skills.WaterSkill;
import ranzplugins.fantasy.skills.WindSkill;
import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.Map;

public class SkillManager {

  private final Main plugin;
  private final Map<SkillType, Skill> skills = new EnumMap<>(SkillType.class);

  public SkillManager(Main plugin) {
    this.plugin = plugin;
    register(new IceSkill(plugin));
    register(new BombSkill(plugin));
    register(new WindSkill(plugin));
    register(new SandSkill(plugin));
    register(new WaterSkill(plugin));
    register(new TransformSkill(plugin));
  }

  private void register(Skill skill) {
    skills.put(skill.getType(), skill);
  }

  public Skill get(SkillType type) {
    return skills.get(type);
  }

  public void cast(Player caster, SkillType type) {
    Skill skill = skills.get(type);
    if (skill == null) return;
    skill.cast(caster);
  }

  public void reloadConfigs() {
    // Config is read live each cast, nothing to cache.
  }
}
