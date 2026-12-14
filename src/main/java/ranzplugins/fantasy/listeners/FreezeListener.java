package ranzplugins.fantasy.listeners;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import ranzplugins.fantasy.Main;

public final class FreezeListener implements Listener {
    private final Main plugin;

    public FreezeListener(Main plugin) {
        this.plugin = plugin;
    }

    /** Position goes back to the anchor; yaw and pitch pass through. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent) return;
        Player player = event.getPlayer();
        Location to = event.getTo();
        Location from = event.getFrom();
        if (to == null) return;
        Location anchor = plugin.getFreezeManager().anchorOf(player);
        if (anchor != null) {
            if (to.getWorld() == anchor.getWorld() && (to.getX() != anchor.getX()
                    || to.getY() != anchor.getY() || to.getZ() != anchor.getZ())) {
                anchor.setYaw(to.getYaw());
                anchor.setPitch(to.getPitch());
                event.setTo(anchor);
            }
            return;
        }
        // Countdown hold: no walking, but falling is allowed. Nothing is stored on the player.
        if (plugin.getGameManager().isCountdownPhase()
                && plugin.getConfig().getBoolean("game.hold-players-during-countdown", true)
                && plugin.getGameManager().isParticipant(player.getUniqueId())
                && (to.getX() != from.getX() || to.getZ() != from.getZ() || to.getY() > from.getY())) {
            event.setTo(new Location(from.getWorld(), from.getX(), Math.min(from.getY(), to.getY()),
                    from.getZ(), to.getYaw(), to.getPitch()));
        }
    }

    /** Compared by name because the chorus constant differs between versions. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEscape(PlayerTeleportEvent event) {
        if (!plugin.getFreezeManager().isFrozen(event.getPlayer())) return;
        String cause = event.getCause().name();
        if (cause.equals("ENDER_PEARL") || cause.equals("CHORUS_FRUIT") || cause.equals("CONSUMABLE_EFFECT")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleported(PlayerTeleportEvent event) {
        if (event.getTo() != null) plugin.getFreezeManager().moveAnchor(event.getPlayer(), event.getTo());
    }

    @EventHandler(ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent event) {
        if (plugin.getFreezeManager().isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSprint(PlayerToggleSprintEvent event) {
        if (event.isSprinting() && plugin.getFreezeManager().isFrozen(event.getPlayer())) {
            event.setCancelled(true);
            event.getPlayer().setSprinting(false);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.isGliding() && plugin.getFreezeManager().isFrozen(event.getEntity())) event.setCancelled(true);
    }
}
