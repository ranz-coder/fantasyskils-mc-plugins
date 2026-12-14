package ranzplugins.fantasy.managers;

import java.util.EnumMap;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.skills.BombSkill;
import ranzplugins.fantasy.skills.IceSkill;
import ranzplugins.fantasy.skills.SandSkill;
import ranzplugins.fantasy.skills.Skill;
import ranzplugins.fantasy.skills.SkillType;
import ranzplugins.fantasy.skills.TransformSkill;
import ranzplugins.fantasy.skills.WaterSkill;
import ranzplugins.fantasy.skills.WindSkill;
import ranzplugins.fantasy.utils.DurationParser;

/** The single gate every cast goes through: items, commands and GUI alike. */
public final class SkillManager {
    private final Main plugin;
    private final Map<SkillType, Skill> skills = new EnumMap<>(SkillType.class);

    public SkillManager(Main plugin) {
        this.plugin = plugin;
        skills.put(SkillType.ICE, new IceSkill(plugin));
        skills.put(SkillType.BOMB, new BombSkill(plugin));
        skills.put(SkillType.WIND, new WindSkill(plugin));
        skills.put(SkillType.SAND, new SandSkill(plugin));
        skills.put(SkillType.WATER, new WaterSkill(plugin));
        skills.put(SkillType.TRANSFORM, new TransformSkill(plugin));
    }

    public TransformSkill transform() {
        return (TransformSkill) skills.get(SkillType.TRANSFORM);
    }

    /** Why this player cannot use abilities right now, or null if they can. */
    public String blockedReason(Player player) {
        if (!player.hasPermission("fantasy.use")) return "You lack permission.";
        if (!plugin.getGameManager().isMatchActive()) return "Skills can only be used during an active match.";
        if (plugin.getRoleManager().getRole(player) != RoleManager.Role.SPEEDRUNNER) {
            return "Only Speedrunners may cast skills.";
        }
        if (!plugin.getDataManager().isAbilitiesEnabled(player.getUniqueId())) return "Your abilities are disabled.";
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR
                || plugin.getGameManager().isEliminated(player.getUniqueId())) {
            return "You are eliminated.";
        }
        return null;
    }

    public void cast(Player player, SkillType type) {
        String reason = blockedReason(player);
        if (reason != null) {
            plugin.getActionBarManager().notice(player, "&c" + reason);
            return;
        }
        // Reverting is always allowed, even while the cooldown runs.
        if (type == SkillType.TRANSFORM && plugin.getTransformManager().isTransformed(player)) {
            plugin.getTransformManager().end(player);
            plugin.getActionBarManager().notice(player, "&dReverted to normal form.");
            return;
        }
        Skill skill = skills.get(type);
        if (!skill.isEnabled()) {
            plugin.getActionBarManager().notice(player, "&cThis skill is disabled.");
            return;
        }
        long left = plugin.getCooldownManager().remainingMillis(player.getUniqueId(), type);
        if (left > 0) {
            plugin.getActionBarManager().notice(player, type.getColorCode() + type.getShortName()
                    + " &7cooldown: &e" + DurationParser.formatCooldown(left));
            return;
        }
        if (type != SkillType.TRANSFORM) plugin.getTransformManager().end(player);
        plugin.getCooldownManager().start(player.getUniqueId(), type, skill.cooldownSeconds());
        try {
            skill.cast(player);
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.WARNING, "Skill " + type + " failed", e);
        }
    }
}
