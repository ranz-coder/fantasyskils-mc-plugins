package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.skills.SkillType;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** Match-scoped delivery of missing skill items without dropping items. */
public final class DeliveryManager {

    private static final SkillType[] ORDER = {
            SkillType.ICE, SkillType.BOMB, SkillType.WIND,
            SkillType.SAND, SkillType.WATER, SkillType.TRANSFORM
    };

    private final Main plugin;
    private BukkitTask task;

    public DeliveryManager(Main plugin) {
        this.plugin = plugin;
    }

    /** No idle polling task is needed; delivery starts when a match goes live. */
    public void start() {
        stop();
    }

    public void stop() {
        BukkitTask current = task;
        task = null;
        if (current == null) return;
        try { current.cancel(); } catch (IllegalStateException ignored) {}
        try { plugin.getTaskManager().cancel(current); } catch (Throwable ignored) {}
    }

    /** Called at GO!; supplies every missing skill to eligible Speedrunners. */
    public void deliverAllNow() {
        if (!isMatchActive()) return;
        boolean anyMissing = deliverMissingSkills();
        if (anyMissing) ensureTask();
        else stop();
    }

    private void ensureTask() {
        if (task != null) return;
        try {
            int interval = plugin.cfg().getInt("settings.delivery-interval-ticks", 1200);
            interval = Math.max(20, interval);
            task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
            plugin.getTaskManager().register(task);
        } catch (Throwable t) {
            plugin.getLogger().warning("Could not start skill-item replenishment: " + t.getMessage());
        }
    }

    private void tick() {
        try {
            if (!isMatchActive()) {
                stop();
                return;
            }
            if (!deliverMissingSkills()) stop();
        } catch (Throwable t) {
            plugin.getLogger().warning("Skill-item delivery pass failed: " + t.getMessage());
        }
    }

    /** Returns true only while an eligible Speedrunner is missing an item. */
    private boolean deliverMissingSkills() {
        boolean anyMissing = false;
        boolean stopOnFull = plugin.cfg().getBoolean("settings.delivery-stop-on-full", true);
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (!eligible(player)) continue;
            int owned = plugin.getItemManager().countOwnedSkills(player);
            if (stopOnFull && owned >= ORDER.length) continue;

            for (SkillType type : ORDER) {
                if (plugin.getItemManager().hasSkill(player, type)) continue;
                boolean delivered = plugin.getItemManager().giveSkillItem(player, type);
                if (delivered) {
                    plugin.getEffectManager().sendActionBar(player,
                            "§bReceived: §e" + type.getDisplayName());
                } else {
                    // Usually means a full inventory; retry later, without
                    // dropping the item into the world.
                    anyMissing = true;
                }
            }
            if (plugin.getItemManager().countOwnedSkills(player) < ORDER.length) anyMissing = true;
        }
        return anyMissing;
    }

    private boolean eligible(Player player) {
        if (player == null || !player.isOnline() || !player.isValid()) return false;
        if (!plugin.getDataManager().isAbilitiesEnabled(player)) return false;
        if (plugin.getRoleManager().getRole(player) != RoleManager.Role.SPEEDRUNNER) return false;
        if (plugin.getDataManager().isEliminated(player) || player.getGameMode() == GameMode.SPECTATOR) return false;
        return true;
    }

    private boolean isMatchActive() {
        return plugin.getGameManager() != null && plugin.getGameManager().isMatchActive();
    }
}
