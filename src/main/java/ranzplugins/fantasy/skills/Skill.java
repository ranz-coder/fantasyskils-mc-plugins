package ranzplugins.fantasy.skills;

import ranzplugins.fantasy.Main;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

public abstract class Skill {

  protected final Main plugin;
  protected final SkillType type;

  public Skill(Main plugin, SkillType type) {
    this.plugin = plugin;
    this.type = type;
  }

  public SkillType getType() { return type; }

  public abstract void cast(Player caster);

  protected ConfigurationSection cfg() {
    return plugin.cfg().getConfigurationSection("skills." + type.name().toLowerCase());
  }

  public String cooldownKey() { return "skill_" + type.name().toLowerCase(); }

  public long cooldownMillis() {
    ConfigurationSection s = cfg();
    if (s == null) return 0L;
    return s.getLong("cooldown-seconds", 0) * 1000L;
  }

  public boolean isEnabled() {
    ConfigurationSection s = cfg();
    return s != null && s.getBoolean("enabled", true);
  }

  public boolean canCast(Player caster) {
    if (caster == null || !caster.isOnline()) return false;
    if (!isEnabled()) {
      plugin.getEffectManager().sendActionBar(caster, "§cThis skill is disabled.");
      return false;
    }
    if (plugin.getCooldownManager().isOnCooldown(caster, cooldownKey())) {
      long rem = plugin.getCooldownManager().remainingMillis(caster, cooldownKey());
      double secs = Math.ceil(rem / 1000.0);
      plugin.getEffectManager().sendActionBar(caster, "§6" + type.getDisplayName() + " §7cooldown: §e" + (int) secs + "s");
      return false;
    }
    return true;
  }

  protected void applyCooldown(Player caster) {
    plugin.getCooldownManager().setCooldown(caster, cooldownKey(), cooldownMillis());
  }

  protected double d(@Nullable ConfigurationSection s, String key, double def) {
    return s == null ? def : s.getDouble(key, def);
  }

  protected int i(@Nullable ConfigurationSection s, String key, int def) {
    return s == null ? def : s.getInt(key, def);
  }

  protected String str(@Nullable ConfigurationSection s, String key, String def) {
    return s == null ? def : s.getString(key, def);
  }

  protected float f(@Nullable ConfigurationSection s, String key, float def) {
    return s == null ? def : (float) s.getDouble(key, def);
  }

  protected boolean b(@Nullable ConfigurationSection s, String key, boolean def) {
    return s == null ? def : s.getBoolean(key, def);
  }
}
