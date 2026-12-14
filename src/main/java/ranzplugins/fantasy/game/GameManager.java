package ranzplugins.fantasy.game;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.EffectManager;
import ranzplugins.fantasy.managers.RoleManager.Role;
import ranzplugins.fantasy.skills.SkillType;
import ranzplugins.fantasy.utils.DurationParser;

/** Countdown, survival timer, glow, item delivery, eliminations and the end-of-match reset. */
public final class GameManager {
    public enum Phase { IDLE, COUNTDOWN, ACTIVE }

    private final Main plugin;
    private final Set<UUID> participants = new HashSet<>();
    private final Set<UUID> eliminated = new HashSet<>();
    private final Map<UUID, String> speedrunners = new LinkedHashMap<>();
    private final List<BukkitTask> tasks = new ArrayList<>();
    private Phase phase = Phase.IDLE;
    private long remaining;
    private long surviveSeconds;
    private long secondsSinceDelivery;
    private String lastFall;

    public GameManager(Main plugin) {
        this.plugin = plugin;
    }

    public Phase getPhase() { return phase; }
    public boolean isMatchActive() { return phase == Phase.ACTIVE; }
    public boolean isCountdownPhase() { return phase == Phase.COUNTDOWN; }
    public long getRemainingSeconds() { return remaining; }
    public String getFormattedRemaining() { return DurationParser.formatRemaining(remaining); }
    public boolean isEliminated(UUID id) { return eliminated.contains(id); }
    public boolean isParticipant(UUID id) { return participants.contains(id); }
    public Map<UUID, String> speedrunners() { return speedrunners; }

    /** @return false if there is no online Speedrunner to play. */
    public boolean startMatch(long countdownSeconds, long survive) {
        if (Bukkit.getOnlinePlayers().stream()
                .noneMatch(p -> plugin.getRoleManager().getRole(p) == Role.SPEEDRUNNER)) {
            return false;
        }
        if (phase != Phase.IDLE) finish();
        surviveSeconds = survive;
        lastFall = null;
        remaining = countdownSeconds;
        phase = Phase.COUNTDOWN;
        for (Player player : Bukkit.getOnlinePlayers()) {
            enroll(player);
        }
        plugin.getScoreboardManager().update();
        repeat(0L, 20L, this::countdown);
        return true;
    }

    /** Adds a player with a Hunter or Speedrunner role and equips them. */
    public void enroll(Player player) {
        Role role = plugin.getRoleManager().getRole(player);
        if (role == Role.NONE || phase == Phase.IDLE) return;
        UUID id = player.getUniqueId();
        if (role == Role.SPEEDRUNNER) speedrunners.put(id, player.getName());
        else speedrunners.remove(id);
        if (!participants.add(id)) return;
        plugin.getDataManager().setResetPending(id, false);
        if (!player.isDead()) {
            prepare(player, role);
            deliverAll(player); // does nothing until the match is active
        }
    }

    /** Removes a player whose role became none. */
    public void withdraw(Player player) {
        if (!participants.remove(player.getUniqueId())) return;
        speedrunners.remove(player.getUniqueId());
        reset(player);
    }

    public void prepare(Player player, Role role) {
        clearState(player);
        player.setGameMode(GameMode.SURVIVAL);
        plugin.getKitManager().applyKit(player, role);
        player.setHealth(Math.min(20, player.getMaxHealth()));
        player.setFoodLevel(20);
        player.setSaturation(5);
        player.setFireTicks(0);
    }

    private void clearState(Player player) {
        UUID id = player.getUniqueId();
        plugin.getTransformManager().end(player);
        plugin.getFreezeManager().release(id);
        plugin.getTaskManager().cancel(id);
        plugin.getCooldownManager().clear(id);
        for (PotionEffect effect : new ArrayList<>(player.getActivePotionEffects())) {
            player.removePotionEffect(effect.getType());
        }
    }

    /** Back to survival with an empty inventory. */
    public void reset(Player player) {
        clearState(player);
        player.setGameMode(GameMode.SURVIVAL);
        plugin.getKitManager().clearKit(player);
        player.setFireTicks(0);
        plugin.getDataManager().setResetPending(player.getUniqueId(), false);
    }

    private void repeat(long delay, long period, Runnable body) {
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            try {
                body.run();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Match tick failed", e);
            }
        }, delay, period));
    }

    private void cancelTasks() {
        tasks.forEach(BukkitTask::cancel);
        tasks.clear();
    }

    private void countdown() {
        if (phase != Phase.COUNTDOWN) return;
        if (remaining > 0) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                plugin.getEffectManager().title(player, "&b&l" + remaining, "&7Get ready...", 900);
                cue(player, "game.countdown-tick-sound", "BLOCK_NOTE_BLOCK_HARP",
                        (float) number("game.countdown-tick-volume-base", 0.4),
                        (float) number("game.countdown-tick-pitch-base", 0.8));
            }
            remaining--;
            return;
        }
        go();
    }

    private void go() {
        cancelTasks();
        phase = Phase.ACTIVE;
        remaining = surviveSeconds;
        secondsSinceDelivery = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            plugin.getEffectManager().title(player, "&a&lGO!", "&eSurvive!", 1200);
            cue(player, "game.go-sound", "BLOCK_NOTE_BLOCK_PLING",
                    (float) number("game.go-sound-volume", 1.5), (float) number("game.go-sound-pitch", 2));
            deliverAll(player);
        }
        repeat(20L, 20L, this::activeSecond);
        long glow = Math.max(1, (long) number("glow.interval-ticks", 100));
        repeat(1L, glow, this::glow);
        plugin.getScoreboardManager().update();
    }

    private void activeSecond() {
        if (phase != Phase.ACTIVE) return;
        remaining--;
        if (checkHuntersWin()) return;
        if (remaining <= 0) {
            // A Speedrunner has to be alive and online to claim the win.
            boolean survived = speedrunners.keySet().stream()
                    .anyMatch(id -> !eliminated.contains(id) && Bukkit.getPlayer(id) != null);
            end(survived);
            return;
        }
        if (remaining <= 10) tension((int) remaining);
        long interval = Math.max(1, (long) number("settings.delivery-interval-ticks", 1200) / 20);
        if (++secondsSinceDelivery >= interval) {
            secondsSinceDelivery = 0;
            Bukkit.getOnlinePlayers().forEach(this::deliverNext);
        }
    }

    /** Note blocks that get louder and higher from 10 seconds down to 1. */
    private void tension(int secondsLeft) {
        float progress = (10 - secondsLeft) / 9f;
        float volume = (float) number("game.tension-volume-base", 0.2) + 0.8f * progress;
        float pitch = (float) number("game.tension-pitch-base", 0.6) + 1.4f * progress;
        for (Player player : Bukkit.getOnlinePlayers()) {
            cue(player, "game.tension-sound", "BLOCK_NOTE_BLOCK_PLING", volume, pitch);
        }
    }

    private boolean eligibleForItems(Player player) {
        UUID id = player.getUniqueId();
        return phase == Phase.ACTIVE && speedrunners.containsKey(id) && !eliminated.contains(id)
                && !player.isDead() && plugin.getDataManager().isAbilitiesEnabled(id);
    }

    /** Every missing skill item at once: at GO, and when abilities are switched on mid-match. */
    public void deliverAll(Player player) {
        if (!eligibleForItems(player)) return;
        for (SkillType type : SkillType.values()) {
            plugin.getItemManager().giveSkillItem(player, type);
        }
    }

    /** Replenishment: one missing item per interval, nothing once the set is complete. */
    private void deliverNext(Player player) {
        if (!eligibleForItems(player)) return;
        for (SkillType type : SkillType.values()) {
            if (plugin.getItemManager().giveSkillItem(player, type)) {
                plugin.getActionBarManager().notice(player, "&bReceived: " + type.getDisplayName());
                return;
            }
        }
    }

    private void glow() {
        if (phase != Phase.ACTIVE || !plugin.getConfig().getBoolean("glow.enabled", true)) return;
        for (UUID id : speedrunners.keySet()) {
            Player player = Bukkit.getPlayer(id);
            // A glowing outline would give a disguise away, so transformed players are skipped.
            if (player == null || eliminated.contains(id) || player.getGameMode() == GameMode.SPECTATOR
                    || plugin.getTransformManager().isTransformed(player)) continue;
            player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING,
                    Math.max(1, (int) number("glow.duration-ticks", 60)), (int) number("glow.amplifier", 0),
                    plugin.getConfig().getBoolean("glow.ambient", false),
                    plugin.getConfig().getBoolean("glow.particles", false)));
        }
    }

    /** @param note who fell and how, repeated on the win screen if this ends the match. */
    public void eliminate(Player player, String note) {
        if (speedrunners.containsKey(player.getUniqueId())) lastFall = note;
        eliminated.add(player.getUniqueId());
        player.removePotionEffect(PotionEffectType.GLOWING);
    }

    /** @return true if the last Speedrunner is gone and the match has ended. */
    public boolean checkHuntersWin() {
        if (phase != Phase.ACTIVE || !eliminated.containsAll(speedrunners.keySet())) return false;
        end(false);
        return true;
    }

    private void end(boolean speedrunnersWin) {
        if (phase == Phase.IDLE) return;
        finish();
        String title = speedrunnersWin ? "&a&lSPEEDRUNNERS WIN!" : "&c&lHUNTERS WIN!";
        // The win title replaces the death title almost at once, so keep the last death visible.
        String subtitle = speedrunnersWin ? "&eThey survived!"
                : lastFall != null ? lastFall : "&7All speedrunners eliminated.";
        String key = speedrunnersWin ? "speedrunner-win-sound" : "hunter-win-sound";
        for (Player player : Bukkit.getOnlinePlayers()) {
            plugin.getEffectManager().title(player, title, subtitle, 3000);
            cue(player, "game." + key,
                    speedrunnersWin ? "ENTITY_PLAYER_LEVELUP" : "ENTITY_ENDER_DRAGON_GROWL",
                    (float) number("game." + key + "-volume", 1), (float) number("game." + key + "-pitch", 1));
        }
    }

    public boolean forceStop(String reason) {
        if (phase == Phase.IDLE) return false;
        finish();
        Bukkit.broadcast(EffectManager.text("&e[FantasyElements] Match stopped: " + reason));
        return true;
    }

    /** Ends everything immediately. Offline or dead players are reset when they come back. */
    private void finish() {
        cancelTasks();
        phase = Phase.IDLE;
        remaining = 0;
        plugin.getTaskManager().cancelAll();
        plugin.getFreezeManager().releaseAll();
        plugin.getTransformManager().endAll();
        plugin.getCooldownManager().clearAll();
        for (UUID id : participants) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || player.isDead()) plugin.getDataManager().setResetPending(id, true);
            else reset(player);
        }
        participants.clear();
        eliminated.clear();
        speedrunners.clear();
        plugin.getScoreboardManager().update();
    }

    private void cue(Player player, String path, String fallback, float volume, float pitch) {
        plugin.getEffectManager().playSoundTo(player,
                plugin.getConfig().getString(path, fallback), volume, pitch);
    }

    private double number(String path, double fallback) {
        return plugin.getConfig().getDouble(path, fallback);
    }
}
