package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * True anti-jump freeze. Frozen entities are completely locked to their
 * anchor location for the freeze duration: every tick we zero their
 * velocity, and any drift in X / Y / Z (including upward jump drift) is
 * immediately snapped back to the anchor while preserving the entity's
 * current yaw and pitch so smooth head rotation is still allowed.
 *
 * <p>The manager also remembers the set of entities that were frozen in
 * the most recent freeze wave, so the post-freeze SLOWNESS potion can be
 * applied <em>only</em> to those targets (and never to fellow Speedrunners
 * who were never frozen).
 *
 * <p>Works for both {@link Player} and non-player {@link LivingEntity}
 * mobs; the per-tick re-anchor task covers both since PlayerMoveEvent
 * alone is not enough to stop jumps server-side.
 */
public class FreezeManager {

  private final Main plugin;
  private final ConcurrentHashMap<UUID, Long> frozenUntil = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<UUID, Location> frozenAt = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<UUID, BukkitTask> anchorTasks = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<UUID, BukkitTask> anchorExpiryTasks = new ConcurrentHashMap<>();

  /** Snapshot of entities frozen in the most recent freeze wave (cleared
   *  when post-freeze slowness has been applied). */
  private final ConcurrentHashMap<UUID, Long> recentlyFrozen = new ConcurrentHashMap<>();

  public FreezeManager(Main plugin) {
    this.plugin = plugin;
  }

  public void freeze(LivingEntity e, long durationMillis) {
    if (e == null) return;
    UUID id = e.getUniqueId();
    frozenUntil.put(id, System.currentTimeMillis() + durationMillis);
    frozenAt.put(id, groundSnap(e.getLocation().clone()));
    recentlyFrozen.put(id, System.currentTimeMillis() + durationMillis + 10_000L);
    startAnchorTask(e, durationMillis);
  }

  /** Snap the anchor to the entity's current feet position (no Y rounding —
   *  we want the exact spot they were standing on when frozen). */
  private Location groundSnap(Location loc) {
    if (loc == null) return null;
    return loc.clone();
  }

  private void startAnchorTask(LivingEntity e, long durationMillis) {
    if (e == null) return;
    UUID id = e.getUniqueId();
    // Cancel any existing anchor task for this entity first.
    BukkitTask prev = anchorTasks.remove(id);
    if (prev != null) {
      try { prev.cancel(); } catch (IllegalStateException ignored) {}
    }
    final int ticks = (int) Math.max(1, Math.min(12000, durationMillis / 50L));
    BukkitTask oldExpiry = anchorExpiryTasks.remove(id);
    if (oldExpiry != null) {
      try { oldExpiry.cancel(); } catch (IllegalStateException ignored) {}
      try { plugin.getTaskManager().cancel(oldExpiry); } catch (Throwable ignored) {}
    }
    final LivingEntity ent = e;
    BukkitTask task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
      try {
        if (ent == null || ent.isDead() || !ent.isValid()) {
          cancelAnchor(id);
          return;
        }
        if (!isFrozen(ent)) {
          cancelAnchor(id);
          return;
        }
        Location anchor = frozenAt.get(id);
        if (anchor == null) return;
        Location cur = ent.getLocation();
        // Zero velocity every tick (prevents jump / knockback / glide).
        try { ent.setVelocity(new Vector(0, 0, 0)); } catch (Throwable ignored) {}
        // Snap back any drift in X / Y / Z (including upward jump drift).
        if (cur.getWorld() != anchor.getWorld()
            || cur.getX() != anchor.getX()
            || cur.getY() != anchor.getY()
            || cur.getZ() != anchor.getZ()) {
          Location back = anchor.clone();
          back.setYaw(cur.getYaw());
          back.setPitch(cur.getPitch());
          try { ent.teleport(back); } catch (Throwable ignored) {}
        }
      } catch (Throwable ignored) {}
    }, 1L, 1L);
    plugin.getTaskManager().registerMatchTask(task);
    anchorTasks.put(id, task);
    // Auto-cancel after the freeze expires.
    BukkitTask cancel = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
      anchorExpiryTasks.remove(id);
      cancelAnchor(id);
    }, ticks + 2L);
    anchorExpiryTasks.put(id, cancel);
    plugin.getTaskManager().registerMatchTask(cancel);
  }

  private void cancelAnchor(UUID id) {
    BukkitTask t = anchorTasks.remove(id);
    if (t != null) {
      try { t.cancel(); } catch (IllegalStateException ignored) {}
      try { plugin.getTaskManager().cancel(t); } catch (Throwable ignored) {}
    }
    BukkitTask expiry = anchorExpiryTasks.remove(id);
    if (expiry != null) {
      try { expiry.cancel(); } catch (IllegalStateException ignored) {}
      try { plugin.getTaskManager().cancel(expiry); } catch (Throwable ignored) {}
    }
  }

  public boolean isFrozen(LivingEntity e) {
    if (e == null) return false;
    Long until = frozenUntil.get(e.getUniqueId());
    if (until == null) return false;
    if (until <= System.currentTimeMillis()) {
      frozenUntil.remove(e.getUniqueId());
      frozenAt.remove(e.getUniqueId());
      return false;
    }
    return true;
  }

  public Location frozenLocation(LivingEntity e) {
    return e == null ? null : frozenAt.get(e.getUniqueId());
  }

  public void unfreeze(LivingEntity e) {
    if (e == null) return;
    UUID id = e.getUniqueId();
    frozenUntil.remove(id);
    frozenAt.remove(id);
    cancelAnchor(id);
  }

  public void unfreeze(UUID id) {
    if (id == null) return;
    frozenUntil.remove(id);
    frozenAt.remove(id);
    cancelAnchor(id);
  }

  /** Returns true if the entity was frozen in the last freeze wave and
   *  should receive post-freeze SLOWNESS. */
  public boolean wasRecentlyFrozen(LivingEntity e) {
    if (e == null) return false;
    Long until = recentlyFrozen.get(e.getUniqueId());
    if (until == null) return false;
    if (until <= System.currentTimeMillis()) {
      recentlyFrozen.remove(e.getUniqueId());
      return false;
    }
    return true;
  }

  /** Clears the "recently frozen" marker for an entity (called after
   *  applying post-freeze slowness). */
  public void clearRecentlyFrozen(LivingEntity e) {
    if (e != null) recentlyFrozen.remove(e.getUniqueId());
  }

  public void cleanup(Player p) {
    if (p != null) {
      UUID id = p.getUniqueId();
      unfreeze(id);
      recentlyFrozen.remove(id);
    }
  }

  public void cleanupAll() {
    java.util.Set<UUID> ids = new java.util.HashSet<>(anchorTasks.keySet());
    ids.addAll(anchorExpiryTasks.keySet());
    ids.addAll(frozenUntil.keySet());
    for (UUID id : ids) cancelAnchor(id);
    anchorTasks.clear();
    anchorExpiryTasks.clear();
    frozenUntil.clear();
    frozenAt.clear();
    recentlyFrozen.clear();
  }
}
