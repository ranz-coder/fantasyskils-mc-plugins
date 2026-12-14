package ranzplugins.fantasy.managers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import ranzplugins.fantasy.Main;

/**
 * Holds frozen targets on an anchor point every tick. Looking around is allowed; walking, jumping
 * and climbing are undone. When the time is up, only those targets get the follow-up slowness.
 */
public final class FreezeManager {
    private static final class Frozen {
        LivingEntity target;
        UUID caster;
        Location anchor;
        int ticksLeft;
    }

    private final Main plugin;
    private final NamespacedKey aiKey;
    private final Map<UUID, Frozen> frozen = new HashMap<>();
    private BukkitTask task;

    public FreezeManager(Main plugin) {
        this.plugin = plugin;
        this.aiKey = new NamespacedKey(plugin, "frozen_had_ai");
    }

    public void freeze(Player caster, LivingEntity target, int ticks) {
        release(target.getUniqueId());
        target.leaveVehicle();
        Frozen state = new Frozen();
        state.target = target;
        state.caster = caster.getUniqueId();
        state.anchor = snapToGround(target.getLocation());
        state.ticksLeft = ticks;
        if (target instanceof Player player) {
            player.setSprinting(false);
            player.setGliding(false);
        } else {
            // Saved on the mob so that a crash mid-freeze cannot leave it without AI.
            target.getPersistentDataContainer()
                    .set(aiKey, PersistentDataType.BYTE, (byte) (target.hasAI() ? 1 : 0));
            target.setAI(false);
        }
        frozen.put(target.getUniqueId(), state);
        hold(state);
        if (task == null) task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** Someone frozen mid-air is held on the floor below, not in the air. */
    private Location snapToGround(Location from) {
        World world = from.getWorld();
        if (world == null) return from;
        RayTraceResult hit = world.rayTraceBlocks(from.clone().add(0, 0.1, 0), new Vector(0, -1, 0), 64,
                FluidCollisionMode.NEVER, true);
        if (hit == null) return from;
        Location ground = from.clone();
        ground.setY(Math.min(from.getY(), hit.getHitPosition().getY()));
        return ground;
    }

    private void tick() {
        for (Frozen state : new ArrayList<>(frozen.values())) {
            try {
                LivingEntity target = state.target;
                if (!target.isValid() || target.isDead()) {
                    release(target.getUniqueId());
                    continue;
                }
                if (state.ticksLeft-- <= 0) {
                    release(target.getUniqueId());
                    slow(target);
                    continue;
                }
                hold(state);
                if (state.ticksLeft % 5 == 0) {
                    plugin.getEffectManager().spawnParticle(target.getLocation().add(0, 1, 0),
                            plugin.getConfig().getString("skills.ice.freeze-particle", "SNOWFLAKE"),
                            6, 0.4, 0.01);
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Freeze tick failed", e);
                release(state.target.getUniqueId());
            }
        }
        if (frozen.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    private void hold(Frozen state) {
        LivingEntity target = state.target;
        target.setVelocity(new Vector(0, 0, 0));
        target.setFallDistance(0f);
        Location now = target.getLocation();
        Location anchor = state.anchor;
        if (now.getWorld() == anchor.getWorld() && now.getX() == anchor.getX()
                && now.getY() == anchor.getY() && now.getZ() == anchor.getZ()) return;
        Location back = anchor.clone();
        back.setYaw(now.getYaw());
        back.setPitch(now.getPitch());
        target.teleport(back);
    }

    private void slow(LivingEntity target) {
        String path = "skills.ice.post-slow.";
        plugin.getEffectManager().applyPotion(target,
                plugin.getConfig().getString(path + "potion", "SLOWNESS"),
                plugin.getConfig().getInt(path + "duration-ticks", 100),
                plugin.getConfig().getInt(path + "amplifier", 1),
                plugin.getConfig().getBoolean(path + "ambient", true),
                plugin.getConfig().getBoolean(path + "particles", true));
    }

    public boolean isFrozen(Entity entity) {
        return entity != null && frozen.containsKey(entity.getUniqueId());
    }

    public Location anchorOf(Player player) {
        Frozen state = frozen.get(player.getUniqueId());
        return state == null ? null : state.anchor.clone();
    }

    /** For teleports by admins or other plugins, so the freeze follows. */
    public void moveAnchor(Player player, Location to) {
        Frozen state = frozen.get(player.getUniqueId());
        if (state != null) state.anchor = to.clone();
    }

    /** Ends a freeze without the follow-up slowness. */
    public void release(UUID id) {
        Frozen state = frozen.remove(id);
        if (state != null) restore(state.target);
    }

    public void releaseCastBy(UUID caster) {
        new ArrayList<>(frozen.values()).stream()
                .filter(state -> state.caster.equals(caster))
                .forEach(state -> release(state.target.getUniqueId()));
    }

    public void releaseAll() {
        new ArrayList<>(frozen.keySet()).forEach(this::release);
    }

    /** Gives a mob its AI back. Safe on anything. */
    public void restore(Entity entity) {
        if (!(entity instanceof LivingEntity living) || entity instanceof Player) return;
        Byte hadAi = living.getPersistentDataContainer().get(aiKey, PersistentDataType.BYTE);
        if (hadAi == null || frozen.containsKey(living.getUniqueId())) return;
        living.setAI(hadAi == 1);
        living.getPersistentDataContainer().remove(aiKey);
    }
}
