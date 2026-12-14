package ranzplugins.fantasy.skills;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.EffectManager;
import ranzplugins.fantasy.utils.Targets;

public abstract class Skill {
    protected final Main plugin;
    private final SkillType type;

    protected Skill(Main plugin, SkillType type) {
        this.plugin = plugin;
        this.type = type;
    }

    /** Called only after every rule has passed and the cooldown has started. */
    public abstract void cast(Player caster);

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean(path("enabled"), true);
    }

    public double cooldownSeconds() {
        return num("cooldown-seconds", 0);
    }

    private String path(String key) {
        return "skills." + type.key() + "." + key;
    }

    protected double num(String key, double fallback) {
        return Math.max(0, plugin.getConfig().getDouble(path(key), fallback));
    }

    protected int whole(String key, int fallback) {
        return Math.max(0, plugin.getConfig().getInt(path(key), fallback));
    }

    protected String str(String key, String fallback) {
        return plugin.getConfig().getString(path(key), fallback);
    }

    protected EffectManager fx() {
        return plugin.getEffectManager();
    }

    /** Plays the sound configured as {@code key}, {@code key-volume} and {@code key-pitch}. */
    protected void sound(String key, String fallback, Location at) {
        fx().playSound(at, str(key, fallback), (float) num(key + "-volume", 1), (float) num(key + "-pitch", 1));
    }

    /** Where the caster is looking, or the far end of the range if that is open air. */
    protected Location aim(Player caster, double range) {
        Location eye = caster.getEyeLocation();
        Vector direction = eye.getDirection();
        RayTraceResult hit = caster.getWorld().rayTrace(eye, direction, Math.max(1, range),
                FluidCollisionMode.NEVER, true, 0.3, entity -> Targets.isValidSkillTarget(plugin, entity, caster));
        if (hit == null) return eye.clone().add(direction.clone().multiply(Math.max(1, range)));
        if (hit.getHitEntity() != null) return hit.getHitEntity().getLocation();
        Vector point = hit.getHitPosition();
        if (hit.getHitBlockFace() != null) point.add(hit.getHitBlockFace().getDirection().multiply(0.2));
        return point.toLocation(caster.getWorld());
    }
}
