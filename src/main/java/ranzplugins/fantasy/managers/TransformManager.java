package ranzplugins.fantasy.managers;

import com.cryptomorin.xseries.XMaterial;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import ranzplugins.fantasy.Main;

/** Active disguises: an invisible player with hidden equipment and a display or mob following. */
public final class TransformManager {
    public static final String DISGUISE_TAG = "fantasy_disguise";

    public enum FormKind { MOB, BLOCK, ITEM }

    public record Form(FormKind kind, String id) {
    }

    private record Active(Entity disguise, BukkitTask task) {
    }

    private final Main plugin;
    private final Map<UUID, Active> active = new HashMap<>();

    public TransformManager(Main plugin) {
        this.plugin = plugin;
    }

    public boolean isTransformed(Player player) {
        return active.containsKey(player.getUniqueId());
    }

    /** The player wearing this disguise entity, or null. */
    public Player ownerOf(Entity disguise) {
        for (Map.Entry<UUID, Active> entry : active.entrySet()) {
            if (entry.getValue().disguise().equals(disguise)) return Bukkit.getPlayer(entry.getKey());
        }
        return null;
    }

    public static boolean isUsableMob(EntityType type) {
        Class<?> entityClass = type.getEntityClass();
        return type.isSpawnable() && entityClass != null && Mob.class.isAssignableFrom(entityClass)
                && type != EntityType.ENDER_DRAGON && type != EntityType.WITHER && type != EntityType.GIANT;
    }

    public void start(Player player, Form form, int ticks) {
        end(player);
        Entity disguise = spawn(player.getLocation(), form);
        disguise.addScoreboardTag(DISGUISE_TAG);
        disguise.setPersistent(false);
        disguise.setGravity(false);
        disguise.setSilent(true);
        player.hideEntity(plugin, disguise); // it would otherwise block the wearer's own view

        player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, ticks + 20, 0, false, false));
        player.removePotionEffect(PotionEffectType.GLOWING);
        plugin.getPacketEventsManager().hideEquipment(player);

        int[] left = {ticks};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || !disguise.isValid() || left[0]-- <= 0) {
                boolean expired = player.isOnline();
                end(player);
                if (expired) plugin.getActionBarManager().notice(player, "&dTransform ended.");
                return;
            }
            Location at = player.getLocation();
            at.setPitch(0f);
            disguise.teleport(at);
            disguise.setFireTicks(0);
            if (left[0] % 10 == 0) plugin.getPacketEventsManager().refresh(player);
        }, 1L, 1L);
        active.put(player.getUniqueId(), new Active(disguise, task));
    }

    private Entity spawn(Location at, Form form) {
        if (form.kind() == FormKind.MOB) {
            EntityType type;
            try {
                type = EntityType.valueOf(form.id().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                type = EntityType.SHEEP;
            }
            Entity entity = at.getWorld().spawnEntity(at, isUsableMob(type) ? type : EntityType.SHEEP);
            if (entity instanceof LivingEntity mob) {
                mob.setAI(false);
                mob.setCollidable(false);
                mob.setRemoveWhenFarAway(false);
                if (mob.getEquipment() != null) mob.getEquipment().clear();
            }
            return entity;
        }
        Material material = XMaterial.matchXMaterial(form.id()).map(XMaterial::parseMaterial).orElse(null);
        Display display;
        if (form.kind() == FormKind.BLOCK) {
            BlockDisplay block = (BlockDisplay) at.getWorld().spawnEntity(at, EntityType.BLOCK_DISPLAY);
            block.setBlock((material != null && material.isBlock() ? material : Material.STONE).createBlockData());
            block.setTransformation(transformation(new Vector3f(-0.45f, 0f, -0.45f), 0.9f));
            display = block;
        } else {
            ItemDisplay item = (ItemDisplay) at.getWorld().spawnEntity(at, EntityType.ITEM_DISPLAY);
            item.setItemStack(new ItemStack(material != null && material.isItem() ? material : Material.DIAMOND));
            item.setTransformation(transformation(new Vector3f(0f, 0.4f, 0f), 0.8f));
            display = item;
        }
        display.setTeleportDuration(1);
        return display;
    }

    private static Transformation transformation(Vector3f offset, float scale) {
        return new Transformation(offset, new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f());
    }

    /** Reverts the player. Does nothing if they are not transformed. */
    public void end(Player player) {
        Active current = active.remove(player.getUniqueId());
        if (current == null) return;
        current.task().cancel();
        current.disguise().remove();
        player.removePotionEffect(PotionEffectType.INVISIBILITY);
        plugin.getPacketEventsManager().showEquipment(player);
        String sound = plugin.getConfig().getString("skills.transform.end-sound", "BLOCK_PORTAL_TRAVEL");
        plugin.getEffectManager().playSound(player.getLocation(), sound,
                (float) plugin.getConfig().getDouble("skills.transform.end-sound-volume", 0.8),
                (float) plugin.getConfig().getDouble("skills.transform.end-sound-pitch", 1.0));
        plugin.getEffectManager().spiral(player.getLocation(),
                plugin.getConfig().getString("skills.transform.helix-particle", "PORTAL"), 30);
    }

    public void endAll() {
        List<UUID> ids = new ArrayList<>(active.keySet());
        for (UUID id : ids) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                end(player);
                continue;
            }
            Active current = active.remove(id);
            if (current != null) {
                current.task().cancel();
                current.disguise().remove();
            }
        }
    }
}
