package ranzplugins.fantasy.managers;

import com.cryptomorin.xseries.XMaterial;
import com.cryptomorin.xseries.XPotion;
import com.cryptomorin.xseries.XSound;
import com.cryptomorin.xseries.particles.XParticle;
import java.time.Duration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import ranzplugins.fantasy.Main;

/**
 * Sounds, particles, potions and text. A name that this server does not know is logged once and
 * skipped, so the rest of the effect chain still runs.
 */
public final class EffectManager {
    private final Main plugin;
    private final Set<String> warned = new HashSet<>();

    public EffectManager(Main plugin) {
        this.plugin = plugin;
    }

    public void clearWarnings() {
        warned.clear();
    }

    public static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public static Component text(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(color(text));
    }

    private Sound sound(String name) {
        try {
            Sound sound = XSound.of(name).map(XSound::get).orElse(null);
            if (sound == null) warn("sound", name);
            return sound;
        } catch (RuntimeException | LinkageError e) {
            warn("sound", name);
            return null;
        }
    }

    /** A resource-pack key such as mypack:ice.cast rather than a Bukkit sound name. */
    private static boolean isCustomKey(String name) {
        return name.indexOf(':') >= 0 || name.indexOf('.') >= 0;
    }

    /** Plays in the world, for everyone nearby. */
    public void playSound(Location at, String name, float volume, float pitch) {
        World world = at == null ? null : at.getWorld();
        if (world == null || name == null || name.isEmpty() || volume <= 0) return;
        debug("sound " + name);
        if (isCustomKey(name)) {
            world.playSound(at, name.toLowerCase(Locale.ROOT), volume, pitch);
            return;
        }
        Sound sound = sound(name);
        if (sound != null) world.playSound(at, sound, volume, pitch);
    }

    /** Plays for one player only, so match-wide cues are not heard several times over. */
    public void playSoundTo(Player player, String name, float volume, float pitch) {
        if (player == null || !player.isOnline() || name == null || name.isEmpty() || volume <= 0) return;
        debug("sound " + name + " -> " + player.getName());
        if (isCustomKey(name)) {
            player.playSound(player.getLocation(), name.toLowerCase(Locale.ROOT), volume, pitch);
            return;
        }
        Sound sound = sound(name);
        if (sound != null) player.playSound(player.getLocation(), sound, volume, pitch);
    }

    public void spawnParticle(Location at, String name, int count, double offset, double speed) {
        spawnParticle(at, name, count, offset, speed, "SAND");
    }

    public void spawnParticle(Location at, String name, int count, double offset, double speed, String block) {
        World world = at == null ? null : at.getWorld();
        if (world == null || name == null || name.isEmpty() || count <= 0) return;
        try {
            Particle particle = XParticle.of(name).map(XParticle::get).orElse(null);
            if (particle == null) {
                warn("particle", name);
                return;
            }
            Class<?> type = particle.getDataType();
            Object data = null;
            if (type == BlockData.class) {
                Material material = XMaterial.matchXMaterial(block).map(XMaterial::parseMaterial).orElse(null);
                data = (material != null && material.isBlock() ? material : Material.SAND).createBlockData();
            } else if (type == Particle.DustOptions.class) {
                data = new Particle.DustOptions(Color.WHITE, 1f);
            } else if (type == Color.class) {
                data = Color.WHITE;
            } else if (type != Void.class) {
                warn("particle (needs data this plugin cannot supply)", name);
                return;
            }
            world.spawnParticle(particle, at, count, offset, offset, offset, speed, data);
            debug("particle " + name + " x" + count);
        } catch (RuntimeException | LinkageError e) {
            warn("particle", name);
        }
    }

    public void ring(Location center, double radius, String particle, int points, String block) {
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            spawnParticle(center.clone().add(Math.cos(angle) * radius, 0.2, Math.sin(angle) * radius),
                    particle, 1, 0, 0, block);
        }
    }

    public void spiral(Location base, String particle, int points) {
        for (int i = 0; i < points; i++) {
            double progress = (double) i / points;
            double angle = progress * Math.PI * 6;
            spawnParticle(base.clone().add(Math.cos(angle) * 0.8, progress * 2.2, Math.sin(angle) * 0.8),
                    particle, 1, 0, 0);
        }
    }

    public void applyPotion(LivingEntity target, String name, int ticks, int amplifier,
                            boolean ambient, boolean particles) {
        if (target == null || name == null || name.isEmpty() || ticks <= 0) return;
        try {
            PotionEffectType type = XPotion.of(name).map(XPotion::get).orElse(null);
            if (type == null) {
                warn("potion", name);
                return;
            }
            target.addPotionEffect(new PotionEffect(type, ticks,
                    Math.max(0, Math.min(255, amplifier)), ambient, particles));
            debug("potion " + name + " -> " + target.getType());
        } catch (RuntimeException | LinkageError e) {
            warn("potion", name);
        }
    }

    public void title(Player player, String title, String subtitle, int stayMillis) {
        if (player == null || !player.isOnline()) return;
        player.showTitle(Title.title(text(title), text(subtitle), Title.Times.times(
                Duration.ZERO, Duration.ofMillis(stayMillis), Duration.ofMillis(300))));
    }

    private void debug(String message) {
        if (plugin.getConfig().getBoolean("settings.debug-effects", false)) {
            plugin.getLogger().info("[effects] " + message);
        }
    }

    private void warn(String kind, String name) {
        if (warned.add(kind + name)) plugin.getLogger().warning("Unknown " + kind + " in config.yml: " + name);
    }
}
