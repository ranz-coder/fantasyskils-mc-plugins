package ranzplugins.fantasy.managers;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.skills.SkillType;
import ranzplugins.fantasy.utils.DurationParser;

/** Shows every running cooldown on one action-bar line, and short notices over it. */
public final class ActionBarManager {
    private final Main plugin;
    private final Map<UUID, Long> noticeUntil = new HashMap<>();
    private BukkitTask task;

    public ActionBarManager(Main plugin) {
        this.plugin = plugin;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::draw),
                5L, 5L);
    }

    public void stop() {
        if (task != null) task.cancel();
        noticeUntil.clear();
    }

    public void notice(Player player, String message) {
        if (player == null || !player.isOnline()) return;
        noticeUntil.put(player.getUniqueId(), System.currentTimeMillis() + 1500);
        player.sendActionBar(EffectManager.text(message));
    }

    private void draw(Player player) {
        UUID id = player.getUniqueId();
        Long until = noticeUntil.get(id);
        if (until != null && until > System.currentTimeMillis()) return;
        noticeUntil.remove(id);
        StringBuilder line = new StringBuilder();
        for (SkillType type : SkillType.values()) {
            long left = plugin.getCooldownManager().remainingMillis(id, type);
            if (left <= 0) continue;
            if (line.length() > 0) line.append(" &8| ");
            line.append(type.getColorCode()).append(type.getShortName()).append(": &f")
                    .append(DurationParser.formatCooldown(left));
        }
        if (line.length() > 0) player.sendActionBar(EffectManager.text(line.toString()));
    }
}
