package ranzplugins.fantasy.skills;

import com.cryptomorin.xseries.XMaterial;
import java.util.Locale;
import ranzplugins.fantasy.managers.EffectManager;

public enum SkillType {
    ICE("Ice Shard", "Ice", "&b", XMaterial.ICE, "Right-click to freeze nearby targets."),
    BOMB("Arcane Bomb", "Bomb", "&c", XMaterial.FIRE_CHARGE, "Right-click to plant a timed bomb."),
    WIND("Wind Burst", "Wind", "&f", XMaterial.WIND_CHARGE, "Right-click to blast targets away."),
    SAND("Sandstorm", "Sand", "&e", XMaterial.SAND, "Right-click to summon a sandstorm."),
    WATER("Water Wave", "Water", "&9", XMaterial.HEART_OF_THE_SEA, "Right-click to fire a wave."),
    TRANSFORM("Transform", "Transform", "&d", XMaterial.AMETHYST_SHARD,
            "Right-click a mob, block or item. Sneak to cycle forms.");

    private final String display;
    private final String shortName;
    private final String color;
    private final XMaterial material;
    private final String description;

    SkillType(String display, String shortName, String color, XMaterial material, String description) {
        this.display = display;
        this.shortName = shortName;
        this.color = color;
        this.material = material;
        this.description = description;
    }

    public XMaterial getMaterial() { return material; }
    public String getDisplayName() { return EffectManager.color(color + display); }
    public String getShortName() { return shortName; }
    public String getColorCode() { return color; }
    public String getDescription() { return description; }
    public String key() { return name().toLowerCase(Locale.ROOT); }

    /** Accepts "freeze" as another name for ice; returns null if unknown. */
    public static SkillType parse(String input) {
        if (input == null) return null;
        if (input.equalsIgnoreCase("freeze")) return ICE;
        for (SkillType type : values()) {
            if (type.name().equalsIgnoreCase(input)) return type;
        }
        return null;
    }
}
