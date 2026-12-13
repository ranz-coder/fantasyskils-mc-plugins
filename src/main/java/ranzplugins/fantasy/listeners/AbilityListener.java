package ranzplugins.fantasy.listeners;

import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.RoleManager;
import ranzplugins.fantasy.skills.SkillType;
import ranzplugins.fantasy.skills.TransformSkill;
import org.bukkit.entity.Player;
import org.bukkit.entity.Item;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

public class AbilityListener implements Listener {

  private final Main plugin;

  public AbilityListener(Main plugin) {
    this.plugin = plugin;
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onInteract(PlayerInteractEvent e) {
    Player p = e.getPlayer();
    ItemStack item = e.getItem();
    SkillType type = plugin.getItemManager().getSkillType(item);
    if (type == null) return;

    if (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK) {
      if (!plugin.getDataManager().isAbilitiesEnabled(p)) return;
      if (plugin.getRoleManager().getRole(p) != RoleManager.Role.SPEEDRUNNER) return;
      if (plugin.getDataManager().isEliminated(p)) return;
      // Match-only abilities: items only cast during an active match.
      if (plugin.getGameManager() == null || !plugin.getGameManager().isMatchActive()) {
        plugin.getEffectManager().sendActionBar(p, "§cSkills can only be used during an active match.");
        return;
      }

      e.setCancelled(true);

      if (type == SkillType.TRANSFORM && e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null) {
        if (p.isSneaking()) {
          TransformSkill ts = (TransformSkill) plugin.getSkillManager().get(SkillType.TRANSFORM);
          if (ts != null) ts.cycleForm(p);
        } else {
          Block block = e.getClickedBlock();
          plugin.getTransformManager().captureBlock(p, block.getType());
        }
        return;
      }

      // A dropped item is not interactable on every server build, so resolve
      // a nearby item in the player's view before treating right-click-air as
      // a Transform cast.
      if (type == SkillType.TRANSFORM && e.getAction() == Action.RIGHT_CLICK_AIR && !p.isSneaking()) {
        Item lookedAt = findLookedAtItem(p);
        if (lookedAt != null) {
          plugin.getTransformManager().captureTarget(p, lookedAt);
          return;
        }
      }

      // Sneak+RC for Transform cycles form instead of casting.
      if (type == SkillType.TRANSFORM && p.isSneaking()) {
        TransformSkill ts = (TransformSkill) plugin.getSkillManager().get(SkillType.TRANSFORM);
        if (ts != null) ts.cycleForm(p);
        return;
      }

      // Casting any skill breaks an active transform (except Transform itself, which toggles).
      if (type != SkillType.TRANSFORM && plugin.getTransformManager().isTransformed(p)) {
        plugin.getTransformManager().endTransform(p);
      }

      plugin.getSkillManager().cast(p, type);
    }
  }

  /** Right-click a Mob / Item entity while holding the Transform skill
   *  item to capture that entity's form as the next disguise target. */
  private Item findLookedAtItem(Player player) {
    if (player == null || !player.isOnline() || player.getWorld() == null) return null;
    try {
      var eye = player.getEyeLocation();
      Vector direction = eye.getDirection().normalize();
      Item best = null;
      double bestDistance = Double.MAX_VALUE;
      for (var entity : player.getWorld().getNearbyEntities(eye, 4.0, 4.0, 4.0)) {
        if (!(entity instanceof Item item) || !item.isValid() || item.isDead()) continue;
        if (!player.hasLineOfSight(item)) continue;
        Vector toItem = item.getLocation().add(0, 0.15, 0).toVector().subtract(eye.toVector());
        double distanceSquared = toItem.lengthSquared();
        if (distanceSquared <= 0.01 || distanceSquared > 16.0) continue;
        double alignment = direction.dot(toItem.normalize());
        if (alignment < 0.88) continue;
        if (distanceSquared < bestDistance) {
          bestDistance = distanceSquared;
          best = item;
        }
      }
      return best;
    } catch (Throwable ignored) {
      return null;
    }
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onInteractEntity(PlayerInteractEntityEvent e) {
    Player p = e.getPlayer();
    ItemStack main = p.getInventory().getItemInMainHand();
    SkillType type = plugin.getItemManager().getSkillType(main);
    if (type != SkillType.TRANSFORM) return;
    if (!plugin.getDataManager().isAbilitiesEnabled(p)) return;
    if (plugin.getRoleManager().getRole(p) != RoleManager.Role.SPEEDRUNNER) return;
    if (plugin.getGameManager() == null || !plugin.getGameManager().isMatchActive()) return;
    // Capture the target form (Mob / Item / fallback Block).
    try { plugin.getTransformManager().captureTarget(p, e.getRightClicked()); } catch (Throwable ignored) {}
    e.setCancelled(true);
  }
}
