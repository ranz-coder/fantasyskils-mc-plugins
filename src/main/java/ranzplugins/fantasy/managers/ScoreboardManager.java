package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Shared, Speedrunner-only match sidebar using the main scoreboard so role
 * name-tag team colours and the sidebar are visible together. */
public final class ScoreboardManager {

    private static final String OBJECTIVE_NAME = "fantasy_sidebar";
    private final Main plugin;
    private final Set<String> renderedEntries = new LinkedHashSet<>();
    private BukkitTask task;

    public ScoreboardManager(Main plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        try {
            task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::updateAll, 20L, 20L);
            plugin.getTaskManager().register(task);
        } catch (Throwable t) {
            plugin.getLogger().warning("Scoreboard task could not start: " + t.getMessage());
        }
    }

    public void stop() {
        if (task == null) return;
        try { task.cancel(); } catch (IllegalStateException ignored) {}
        try { plugin.getTaskManager().cancel(task); } catch (Throwable ignored) {}
        task = null;
    }

    public void updateAll() {
        try {
            var game = plugin.getGameManager();
            if (game == null || (!game.isMatchActive() && !game.isCountdownPhase())) {
                clearAll();
                return;
            }
            ScoreboardManagerState state = renderMainScoreboard();
            if (state.board == null) return;
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player == null || !player.isOnline()) continue;
                try {
                    if (player.getScoreboard() != state.board) player.setScoreboard(state.board);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("Scoreboard update failed: " + t.getMessage());
        }
    }

    private ScoreboardManagerState renderMainScoreboard() {
        var manager = Bukkit.getScoreboardManager();
        if (manager == null) return new ScoreboardManagerState(null, null);
        Scoreboard board = manager.getMainScoreboard();
        if (board == null) return new ScoreboardManagerState(null, null);

        Objective objective = board.getObjective(OBJECTIVE_NAME);
        if (objective == null) {
            objective = board.registerNewObjective(OBJECTIVE_NAME, "dummy",
                    ChatColor.GOLD + "" + ChatColor.BOLD + "FantasyElements");
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        }

        for (String entry : new ArrayList<>(renderedEntries)) {
            try { objective.getScore(entry).resetScore(); } catch (Throwable ignored) {}
        }
        renderedEntries.clear();

        var game = plugin.getGameManager();
        String timeText = game != null && game.isMatchActive()
                ? game.getFormattedRemaining()
                : "STARTING";
        try {
            objective.setDisplayName(ChatColor.GOLD + "" + ChatColor.BOLD + "TIME LEFT: "
                    + ChatColor.YELLOW + timeText);
        } catch (Throwable ignored) {}

        List<String> lines = new ArrayList<>();
        lines.add(ChatColor.GREEN + "" + ChatColor.BOLD + "Speedrunners:");
        int count = 0;
        for (Player runner : Bukkit.getOnlinePlayers()) {
            if (runner == null || !runner.isOnline()) continue;
            if (plugin.getRoleManager().getRole(runner) != RoleManager.Role.SPEEDRUNNER) continue;
            count++;
            String name = safeName(runner);
            String line = plugin.getDataManager().isEliminated(runner)
                    ? ChatColor.WHITE + name + " " + ChatColor.RED + "(Death)"
                    : ChatColor.WHITE + name;
            lines.add(limitEntry(line));
        }
        if (count == 0) lines.add(ChatColor.DARK_GREEN + "(none)");

        int score = lines.size();
        for (String line : lines) {
            try {
                objective.getScore(line).setScore(score--);
                renderedEntries.add(line);
            } catch (Throwable ignored) {}
        }
        return new ScoreboardManagerState(board, objective);
    }

    /** Removes only this plugin's sidebar, preserving the role teams. */
    public void clearAll() {
        try {
            var manager = Bukkit.getScoreboardManager();
            if (manager == null) return;
            Scoreboard board = manager.getMainScoreboard();
            if (board == null) return;
            Objective objective = board.getObjective(OBJECTIVE_NAME);
            if (objective != null) {
                for (String entry : new ArrayList<>(renderedEntries)) {
                    try { objective.getScore(entry).resetScore(); } catch (Throwable ignored) {}
                }
            }
            renderedEntries.clear();
            if (objective != null) {
                try { objective.unregister(); } catch (Throwable ignored) {}
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player == null || !player.isOnline()) continue;
                try {
                    if (player.getScoreboard() != board) player.setScoreboard(board);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("Could not clear FantasyElements sidebar: " + t.getMessage());
        }
    }

    private String limitEntry(String entry) {
        // Avoid legacy scoreboard entry limits on older client/server builds.
        return entry.length() > 40 ? entry.substring(0, 40) : entry;
    }

    private String safeName(Player player) {
        try {
            String name = player.getName();
            if (name != null && !name.isBlank()) return name;
        } catch (Throwable ignored) {}
        try { return player.getUniqueId().toString().substring(0, 8); }
        catch (Throwable ignored) { return "Player"; }
    }

    private record ScoreboardManagerState(Scoreboard board, Objective objective) {}
}
