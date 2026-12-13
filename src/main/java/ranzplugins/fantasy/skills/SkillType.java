package ranzplugins.fantasy.skills;

import com.cryptomorin.xseries.XMaterial;
import org.bukkit.ChatColor;

public enum SkillType {
  ICE("Ice Shard", ChatColor.AQUA, "Right-click to freeze nearby targets."),
  BOMB("Arcane Bomb", ChatColor.RED, "Right-click to throw a timed bomb."),
  WIND("Wind Burst", ChatColor.WHITE, "Right-click to launch nearby targets away."),
  SAND("Sandstorm", ChatColor.YELLOW, "Right-click to summon a sandstorm."),
  WATER("Water Wave", ChatColor.BLUE, "Right-click to fire a pressurized wave."),
  TRANSFORM("Transform", ChatColor.LIGHT_PURPLE, "Right-click to morph. Sneak+RC to cycle form.");

  private final String display;
  private final ChatColor color;
  private final String desc;

  SkillType(String display, ChatColor color, String desc) {
    this.display = display;
    this.color = color;
    this.desc = desc;
  }

  public XMaterial getMaterial() {
    return switch (this) {
      case ICE -> XMaterial.ICE;
      case BOMB -> XMaterial.FIRE_CHARGE;
      case WIND -> XMaterial.WIND_CHARGE;
      case SAND -> XMaterial.SAND;
      case WATER -> XMaterial.HEART_OF_THE_SEA;
      case TRANSFORM -> XMaterial.AMETHYST_SHARD;
    };
  }

  public String getDisplayName() { return color + display; }
  public String getDescription() { return desc; }
}
