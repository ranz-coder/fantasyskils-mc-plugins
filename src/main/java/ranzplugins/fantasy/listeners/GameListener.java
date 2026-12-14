package ranzplugins.fantasy.listeners;

import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.event.world.EntitiesUnloadEvent;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.game.GameManager;
import ranzplugins.fantasy.managers.RoleManager.Role;

/** Join, quit, death and respawn. */
public final class GameListener implements Listener {
    private final Main plugin;

    public GameListener(Main plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        GameManager game = plugin.getGameManager();
        UUID id = player.getUniqueId();
        if (game.isParticipant(id) && game.isEliminated(id)) {
            player.setGameMode(GameMode.SPECTATOR);
        } else if (game.getPhase() != GameManager.Phase.IDLE) {
            game.enroll(player); // a returning participant keeps their inventory
        } else if (plugin.getDataManager().isResetPending(id) && !player.isDead()) {
            game.reset(player);
        }
        plugin.getScoreboardManager().update();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        cleanup(player);
        if (plugin.getGameManager().isParticipant(player.getUniqueId())) {
            player.removePotionEffect(PotionEffectType.GLOWING);
        }
        plugin.getScoreboardManager().restore(player);
    }

    private void cleanup(Player player) {
        UUID id = player.getUniqueId();
        plugin.getTransformManager().end(player);
        plugin.getTaskManager().cancel(id);
        plugin.getFreezeManager().releaseCastBy(id);
        plugin.getFreezeManager().release(id);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        cleanup(victim);
        // Skill items never drop and never survive death, so they cannot be duplicated.
        event.getDrops().removeIf(plugin.getItemManager()::isSkillItem);
        plugin.getItemManager().removeAllSkillItems(victim);

        GameManager game = plugin.getGameManager();
        if (!game.isParticipant(victim.getUniqueId())) return;
        if (!game.isMatchActive()) {
            event.getDrops().clear(); // the kit is handed out again on respawn
            return;
        }
        game.eliminate(victim, "&c" + victim.getName() + " Death " + killedBy(victim));
        if (plugin.getRoleManager().getRole(victim) == Role.SPEEDRUNNER) announce(victim);
        // Next tick: ending a match edits inventories, which must not happen inside this event.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (game.isEliminated(victim.getUniqueId()) && victim.isOnline()) {
                victim.setGameMode(GameMode.SPECTATOR);
            }
            plugin.getScoreboardManager().update();
            game.checkHuntersWin();
        });
    }

    private static String killedBy(Player victim) {
        Player killer = victim.getKiller();
        return killer == null || killer.equals(victim) ? "&7by Environment" : "&7by &e" + killer.getName();
    }

    private void announce(Player victim) {
        String by = killedBy(victim);
        Location at = victim.getLocation();
        boolean title = plugin.getConfig().getBoolean("settings.broadcast-elimination", true);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (title) plugin.getEffectManager().title(player, "&c&l" + victim.getName() + " Death", by, 2500);
            for (Map<?, ?> entry : plugin.getConfig().getMapList("game.elimination-sounds")) {
                plugin.getEffectManager().playSoundTo(player, String.valueOf(entry.get("sound")),
                        number(entry.get("volume"), 1f), number(entry.get("pitch"), 0.6f));
            }
        }
        plugin.getEffectManager().spawnParticle(at.clone().add(0, 1, 0),
                plugin.getConfig().getString("game.elimination-particle", "SOUL"),
                plugin.getConfig().getInt("game.elimination-particle-count", 60), 0.6, 0.02);
        plugin.getEffectManager().spawnParticle(at.clone().add(0, 0.5, 0),
                plugin.getConfig().getString("game.elimination-particle-2", "SMOKE"),
                plugin.getConfig().getInt("game.elimination-particle-count-2", 40), 0.4, 0.02);
    }

    private static float number(Object value, float fallback) {
        return value instanceof Number n ? n.floatValue() : fallback;
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            GameManager game = plugin.getGameManager();
            UUID id = player.getUniqueId();
            if (game.isEliminated(id)) {
                player.setGameMode(GameMode.SPECTATOR);
            } else if (game.getPhase() != GameManager.Phase.IDLE && game.isParticipant(id)) {
                // Died during the countdown: match deaths are eliminations and handled above.
                game.prepare(player, plugin.getRoleManager().getRole(player));
                game.deliverAll(player);
            } else if (game.getPhase() == GameManager.Phase.IDLE && plugin.getDataManager().isResetPending(id)) {
                game.reset(player);
            }
        });
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent event) {
        plugin.getFreezeManager().release(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        event.getEntities().forEach(plugin.getFreezeManager()::restore);
    }

    @EventHandler
    public void onEntitiesUnload(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) {
            plugin.getFreezeManager().release(entity.getUniqueId());
        }
    }
}
