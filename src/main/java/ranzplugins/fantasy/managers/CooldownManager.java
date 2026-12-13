package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CooldownManager {

  private final Main plugin;
  private final ConcurrentHashMap<UUID, ConcurrentHashMap<String, Long>> cooldowns = new ConcurrentHashMap<>();

  public CooldownManager(Main plugin) {
    this.plugin = plugin;
  }

  public boolean isOnCooldown(Player p, String key) {
    if (p == null || key == null) return false;
    ConcurrentHashMap<String, Long> map = cooldowns.get(p.getUniqueId());
    if (map == null) return false;
    Long until = map.get(key);
    if (until == null) return false;
    if (until <= System.currentTimeMillis()) {
      map.remove(key);
      return false;
    }
    return true;
  }

  public long remainingMillis(Player p, String key) {
    if (p == null || key == null) return 0L;
    ConcurrentHashMap<String, Long> map = cooldowns.get(p.getUniqueId());
    if (map == null) return 0L;
    Long until = map.get(key);
    if (until == null) return 0L;
    long rem = until - System.currentTimeMillis();
    return Math.max(0, rem);
  }

  public void setCooldown(Player p, String key, long durationMillis) {
    if (p == null || key == null) return;
    long duration = Math.max(0L, durationMillis);
    long now = System.currentTimeMillis();
    long until = duration > Long.MAX_VALUE - now ? Long.MAX_VALUE : now + duration;
    cooldowns.computeIfAbsent(p.getUniqueId(), k -> new ConcurrentHashMap<>()).put(key, until);
  }

  /** Clears a single cooldown key for a player. */
  public void clear(Player p, String key) {
    if (p == null || key == null) return;
    ConcurrentHashMap<String, Long> map = cooldowns.get(p.getUniqueId());
    if (map != null) map.remove(key);
  }

  public void clear(Player p) {
    if (p == null) return;
    cooldowns.remove(p.getUniqueId());
  }

  public void clear(UUID id) {
    if (id != null) cooldowns.remove(id);
  }

  public void clearAll() {
    cooldowns.clear();
  }

  /**
   * Returns a snapshot of all cooldowns currently active for the player,
   * mapping cooldown key -> remaining millis. Expired entries are pruned
   * along the way. Used by the Action Bar cooldown display task.
   */
  public Map<String, Long> getActiveCooldowns(Player p) {
    Map<String, Long> out = new LinkedHashMap<>();
    if (p == null) return out;
    ConcurrentHashMap<String, Long> map = cooldowns.get(p.getUniqueId());
    if (map == null) return out;
    long now = System.currentTimeMillis();
    for (Map.Entry<String, Long> e : map.entrySet()) {
      Long until = e.getValue();
      if (until == null) continue;
      long rem = until - now;
      if (rem <= 0) {
        map.remove(e.getKey());
        continue;
      }
      out.put(e.getKey(), rem);
    }
    return out;
  }
}
