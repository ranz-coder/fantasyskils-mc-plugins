package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks every BukkitTask scheduled through this plugin so they can be
 * cancelled en masse on disable to prevent memory leaks.
 */
public class TaskManager {

  private final Main plugin;
  private final ConcurrentHashMap<Integer, BukkitTask> tasks = new ConcurrentHashMap<>();
  private final Set<Integer> matchTasks = ConcurrentHashMap.newKeySet();
  private final ConcurrentHashMap<UUID, Set<Integer>> playerTasks = new ConcurrentHashMap<>();

  public TaskManager(Main plugin) {
    this.plugin = plugin;
  }

  public void register(BukkitTask task) {
    if (task == null) return;
    purgeCompletedTasks();
    tasks.put(task.getTaskId(), task);
  }

  /** Registers a task that must stop when the current match is ended/stopped. */
  public void registerMatchTask(BukkitTask task) {
    if (task == null) return;
    register(task);
    matchTasks.add(task.getTaskId());
  }

  /** Registers a match task owned by a player, allowing quit cleanup to cancel it. */
  public void registerPlayerMatchTask(Player player, BukkitTask task) {
    if (player == null || task == null) return;
    registerMatchTask(task);
    playerTasks.computeIfAbsent(player.getUniqueId(), ignored -> ConcurrentHashMap.newKeySet())
        .add(task.getTaskId());
  }

  /** Cancel every cast/transform task owned by this player without affecting other players. */
  public void cancelPlayerTasks(Player player) {
    if (player == null) return;
    Set<Integer> ids = playerTasks.remove(player.getUniqueId());
    if (ids == null) return;
    for (Integer id : ids) if (id != null) cancel(id);
  }

  /** Cancel all temporary effects/tasks created during a match. */
  public void cancelMatchTasks() {
    for (Integer id : matchTasks.toArray(new Integer[0])) {
      if (id != null) cancel(id);
    }
    matchTasks.clear();
  }

  private void removeTaskReferences(int id) {
    matchTasks.remove(id);
    for (var entry : playerTasks.entrySet()) {
      Set<Integer> ids = entry.getValue();
      if (ids != null) {
        ids.remove(id);
        if (ids.isEmpty()) playerTasks.remove(entry.getKey(), ids);
      }
    }
  }

  /** Remove completed/cancelled one-shot tasks so repeated skill casts do not
   * retain old BukkitTask wrappers for the entire lifetime of the server. */
  private void purgeCompletedTasks() {
    try {
      var scheduler = plugin.getServer().getScheduler();
      for (var entry : tasks.entrySet()) {
        BukkitTask tracked = entry.getValue();
        if (tracked == null) {
          tasks.remove(entry.getKey());
          continue;
        }
        int id = entry.getKey();
        boolean finished = false;
        try { finished = tracked.isCancelled(); } catch (Throwable ignored) {}
        if (!finished) {
          try {
            finished = !scheduler.isQueued(id) && !scheduler.isCurrentlyRunning(id);
          } catch (Throwable ignored) {}
        }
        if (finished && tasks.remove(id, tracked)) removeTaskReferences(id);
      }
    } catch (Throwable ignored) {}
  }

  public void cancel(BukkitTask task) {
    if (task == null) return;
    try { task.cancel(); } catch (IllegalStateException ignored) {}
    tasks.remove(task.getTaskId());
    removeTaskReferences(task.getTaskId());
  }

  public void cancel(int taskId) {
    BukkitTask t = tasks.remove(taskId);
    removeTaskReferences(taskId);
    if (t != null) {
      try { t.cancel(); } catch (IllegalStateException ignored) {}
    } else {
      try { plugin.getServer().getScheduler().cancelTask(taskId); } catch (Throwable ignored) {}
    }
  }

  public void cancelAll() {
    for (BukkitTask t : tasks.values()) {
      try { t.cancel(); } catch (IllegalStateException ignored) {}
    }
    tasks.clear();
    matchTasks.clear();
    playerTasks.clear();
    try { plugin.getServer().getScheduler().cancelTasks(plugin); } catch (Throwable ignored) {}
  }
}
