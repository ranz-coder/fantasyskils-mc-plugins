package ranzplugins.fantasy.managers;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntPredicate;
import java.util.logging.Level;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import ranzplugins.fantasy.Main;

/** Skill tasks, tracked per caster so quit, death and match end can cancel them. */
public final class TaskManager {
    private final Main plugin;
    private final Map<UUID, Map<Integer, BukkitTask>> tasks = new HashMap<>();

    public TaskManager(Main plugin) {
        this.plugin = plugin;
    }

    /** Runs {@code tick(elapsedTicks)} every {@code period} ticks until it returns false. */
    public void timer(UUID owner, int period, IntPredicate tick) {
        BukkitTask task = new BukkitRunnable() {
            private int elapsed;

            @Override
            public void run() {
                boolean keep = false;
                try {
                    keep = tick.test(elapsed);
                    elapsed += period;
                } catch (RuntimeException e) {
                    plugin.getLogger().log(Level.WARNING, "Skill task failed", e);
                } finally {
                    if (!keep) {
                        cancel();
                        Map<Integer, BukkitTask> owned = tasks.get(owner);
                        if (owned != null) owned.remove(getTaskId());
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, period);
        tasks.computeIfAbsent(owner, key -> new HashMap<>()).put(task.getTaskId(), task);
    }

    public void cancel(UUID owner) {
        Map<Integer, BukkitTask> owned = tasks.remove(owner);
        if (owned != null) owned.values().forEach(BukkitTask::cancel);
    }

    public void cancelAll() {
        tasks.values().forEach(owned -> owned.values().forEach(BukkitTask::cancel));
        tasks.clear();
    }
}
