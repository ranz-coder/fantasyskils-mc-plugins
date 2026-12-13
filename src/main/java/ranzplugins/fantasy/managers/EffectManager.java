package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import com.cryptomorin.xseries.XParticle;
import com.cryptomorin.xseries.XPotion;
import com.cryptomorin.xseries.XSound;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public class EffectManager {

  private final Main plugin;

  public EffectManager(Main plugin) {
    this.plugin = plugin;
  }

  public void playSound(Location loc, String soundKey, float defVolume, float defPitch) {
    if (soundKey == null || soundKey.isEmpty() || loc == null || loc.getWorld() == null) {
      debugLog("playSound skipped (null loc/world/key): " + soundKey);
      return;
    }
    Sound s = resolveSound(soundKey);
    if (s == null) {
      plugin.getLogger().warning("Sound not found: '" + soundKey + "' — skipping (no crash).");
      return;
    }
    try {
      float safeVolume = Float.isFinite(defVolume) ? Math.max(0.0f, defVolume) : 1.0f;
      float safePitch = Float.isFinite(defPitch) ? Math.max(0.0f, Math.min(2.0f, defPitch)) : 1.0f;
      loc.getWorld().playSound(loc, s, safeVolume, safePitch);
      debugLog("sound " + soundKey + " @ " + shortLoc(loc) + " v=" + safeVolume + " p=" + safePitch);
    } catch (Throwable t) {
      plugin.getLogger().warning("playSound('" + soundKey + "') threw: " + t.getMessage());
    }
  }

  public void playSound(Player p, String soundKey, float volume, float pitch) {
    if (p == null || !p.isOnline()) return;
    playSound(p.getLocation(), soundKey, volume, pitch);
  }

  private Sound resolveSound(String key) {
    if (key == null) return null;
    try {
      XSound xs = XSound.matchXSound(key).orElse(null);
      if (xs != null) {
        Sound s = xs.parseSound();
        if (s != null) return s;
      }
    } catch (Throwable ignored) {}
    try {
      return Sound.valueOf(key);
    } catch (IllegalArgumentException ignored) {}
    return null;
  }

  public void spawnParticle(Location loc, String particleKey, int count, double offsetX, double offsetY, double offsetZ, double speed) {
    if (particleKey == null || particleKey.isEmpty() || loc == null || loc.getWorld() == null) {
      debugLog("spawnParticle skipped (null): " + particleKey);
      return;
    }
    Particle p = resolveParticle(particleKey);
    if (p == null) {
      plugin.getLogger().warning("Particle not found: '" + particleKey + "' — skipping (no crash).");
      return;
    }
    try {
      loc.getWorld().spawnParticle(p, loc, count, offsetX, offsetY, offsetZ, speed);
      debugLog("particle " + particleKey + " x" + count + " @ " + shortLoc(loc));
    } catch (Throwable t) {
      plugin.getLogger().warning("spawnParticle('" + particleKey + "') threw: " + t.getMessage());
    }
  }

  public Particle resolveParticle(String key) {
    if (key == null || key.isBlank()) return null;
    try {
      XParticle xParticle = XParticle.matchXParticle(key).orElse(null);
      if (xParticle != null && xParticle.get() != null) return xParticle.get();
    } catch (Throwable ignored) {}
    try {
      return Particle.valueOf(key.trim().toUpperCase(java.util.Locale.ROOT).replace(' ', '_'));
    } catch (Throwable ignored) {
      return null;
    }
  }

  public void applyPotion(LivingEntity e, String potionKey, int durationTicks, int amplifier, boolean ambient, boolean particles) {
    if (potionKey == null || potionKey.isEmpty() || e == null) return;
    PotionEffectType type = null;
    try {
      XPotion xp = XPotion.matchXPotion(potionKey).orElse(null);
      if (xp != null) type = xp.getPotionEffectType();
    } catch (Throwable ignored) {}
    if (type == null) {
      try {
        type = PotionEffectType.getByName(potionKey);
      } catch (Throwable ignored) {}
    }
    if (type == null) {
      plugin.getLogger().warning("Potion not found: '" + potionKey + "' — skipping (no crash).");
      return;
    }
    try {
      e.addPotionEffect(new PotionEffect(type, Math.max(1, durationTicks), Math.max(0, amplifier), ambient, particles));
      debugLog("potion " + potionKey + " -> " + safeEntityName(e) + " dur=" + durationTicks + " amp=" + amplifier);
    } catch (Throwable t) {
      plugin.getLogger().warning("applyPotion('" + potionKey + "') threw: " + t.getMessage());
    }
  }

  public void ring(Location center, double radius, String particleKey, int points) {
    if (center == null || center.getWorld() == null || !Double.isFinite(radius) || points <= 0) return;
    Particle particle = resolveParticle(particleKey);
    if (particle == null) return;
    try {
      debugLog("ring " + particleKey + " x" + points + " r=" + radius + " @ " + shortLoc(center));
      for (int i = 0; i < points; i++) {
        double angle = (2 * Math.PI * i) / points;
        double x = center.getX() + Math.cos(angle) * radius;
        double z = center.getZ() + Math.sin(angle) * radius;
        center.getWorld().spawnParticle(particle, x, center.getY() + 0.2, z, 1, 0, 0, 0, 0);
      }
    } catch (Throwable t) {
      plugin.getLogger().warning("Ring particle effect failed for '" + particleKey + "': " + t.getMessage());
    }
  }

  public void helix(Location center, double radius, double height, String particleKey, int points, int turns) {
    if (center == null || center.getWorld() == null || !Double.isFinite(radius)
        || !Double.isFinite(height) || points <= 0 || turns <= 0) return;
    Particle particle = resolveParticle(particleKey);
    if (particle == null) return;
    try {
      debugLog("helix " + particleKey + " x" + points + " @ " + shortLoc(center));
      for (int i = 0; i < points; i++) {
        double t = (double) i / points;
        double angle = t * 2 * Math.PI * turns;
        double x = center.getX() + Math.cos(angle) * radius;
        double z = center.getZ() + Math.sin(angle) * radius;
        double y = center.getY() + t * height;
        center.getWorld().spawnParticle(particle, x, y, z, 1, 0, 0, 0, 0);
      }
    } catch (Throwable t) {
      plugin.getLogger().warning("Helix particle effect failed for '" + particleKey + "': " + t.getMessage());
    }
  }

  public void sendActionBar(Player p, String message) {
    if (p == null || !p.isOnline()) return;
    try {
      String safeMessage = message == null ? "" : message;
      p.spigot().sendMessage(
          net.md_5.bungee.api.ChatMessageType.ACTION_BAR,
          net.md_5.bungee.api.chat.TextComponent.fromLegacyText(safeMessage));
    } catch (Throwable t) {
      plugin.getLogger().warning("sendActionBar threw: " + t.getMessage());
    }
  }

  /** Logs to console only when settings.debug-effects is true. */
  private void debugLog(String msg) {
    try {
      if (plugin.cfg() != null && (plugin.cfg().getBoolean("debug-effects", false)
          || plugin.cfg().getBoolean("settings.debug-effects", false))) {
        plugin.getLogger().info("[effects] " + msg);
      }
    } catch (Throwable ignored) {}
  }

  private String shortLoc(Location loc) {
    if (loc == null) return "?";
    try {
      return loc.getWorld().getName() + ":" + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
    } catch (Throwable t) {
      return "?";
    }
  }

  private String safeEntityName(LivingEntity e) {
    if (e == null) return "?";
    try {
      if (e instanceof Player p) {
        String n = p.getName();
        return n == null ? e.getType().name() : n;
      }
      return e.getType().name();
    } catch (Throwable t) {
      return "?";
    }
  }
}
