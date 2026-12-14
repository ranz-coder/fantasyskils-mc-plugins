package ranzplugins.fantasy.listeners;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.TransformManager;
import ranzplugins.fantasy.skills.SkillType;

public final class AbilityListener implements Listener {
    private final Main plugin;
    private final Map<UUID, Long> lastUse = new HashMap<>();

    public AbilityListener(Main plugin) {
        this.plugin = plugin;
    }

    // Deliberately not ignoreCancelled: a right-click on air arrives already "cancelled".
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        SkillType type = plugin.getItemManager().getSkillType(event.getItem());
        if (type == null) return;
        boolean denied = event.useItemInHand() == Event.Result.DENY;
        event.setCancelled(true); // never place, ignite or throw, match or not
        if (!denied) use(event.getPlayer(), type);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        // A disguise mob must not be sheared, dyed, traded with and so on.
        if (event.getRightClicked().getScoreboardTags().contains(TransformManager.DISGUISE_TAG)) {
            event.setCancelled(true);
        }
        SkillType type = plugin.getItemManager()
                .getSkillType(player.getInventory().getItem(event.getHand()));
        if (type == null) return;
        event.setCancelled(true);
        if (type == SkillType.TRANSFORM && !player.isSneaking()) {
            plugin.getSkillManager().transform().capture(player, event.getRightClicked());
        }
        use(player, type);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastUse.remove(event.getPlayer().getUniqueId());
    }

    /** One click can fire two events, hence the short debounce. */
    private void use(Player player, SkillType type) {
        long now = System.currentTimeMillis();
        Long previous = lastUse.put(player.getUniqueId(), now);
        if (previous != null && now - previous < 150) return;
        if (type == SkillType.TRANSFORM && player.isSneaking()
                && plugin.getSkillManager().blockedReason(player) == null) {
            plugin.getSkillManager().transform().cycleForm(player);
            return;
        }
        plugin.getSkillManager().cast(player, type);
    }
}
