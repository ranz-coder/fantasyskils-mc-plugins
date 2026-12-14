package ranzplugins.fantasy.managers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.game.GameManager;

/**
 * Name-tag team colors plus the Speedrunner sidebar. During a match each player has a private
 * board, so the teams are written to that board as well; otherwise colors would disappear.
 */
public final class ScoreboardManager {
    private static final String SPEEDRUNNERS = "fe_speedrunners";
    private static final String HUNTERS = "fe_hunters";
    private static final String SIDEBAR = "fantasy_sidebar";

    private final Main plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private BukkitTask task;

    public ScoreboardManager(Main plugin) {
        this.plugin = plugin;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::update, 1L, 20L);
    }

    public void update() {
        boolean match = plugin.getGameManager().getPhase() != GameManager.Phase.IDLE;
        syncTeams(Bukkit.getScoreboardManager().getMainScoreboard());
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!match) {
                restore(player);
                continue;
            }
            Scoreboard board = boards.computeIfAbsent(player.getUniqueId(),
                    id -> Bukkit.getScoreboardManager().getNewScoreboard());
            syncTeams(board);
            drawSidebar(board);
            if (!player.getScoreboard().equals(board)) player.setScoreboard(board);
        }
    }

    private void syncTeams(Scoreboard board) {
        Team speedrunners = team(board, SPEEDRUNNERS, "teams.speedrunner-color", ChatColor.GREEN);
        Team hunters = team(board, HUNTERS, "teams.hunter-color", ChatColor.RED);
        for (Player player : Bukkit.getOnlinePlayers()) {
            String name = player.getName();
            switch (plugin.getRoleManager().getRole(player)) {
                case SPEEDRUNNER -> add(speedrunners, name);
                case HUNTER -> add(hunters, name);
                default -> {
                    speedrunners.removeEntry(name);
                    hunters.removeEntry(name);
                }
            }
        }
    }

    private static void add(Team team, String name) {
        if (!team.hasEntry(name)) team.addEntry(name); // also leaves any previous team
    }

    private Team team(Scoreboard board, String id, String path, ChatColor fallback) {
        Team team = board.getTeam(id);
        if (team == null) team = board.registerNewTeam(id);
        ChatColor color = fallback;
        try {
            color = ChatColor.valueOf(plugin.getConfig().getString(path, fallback.name()));
        } catch (IllegalArgumentException ignored) {
            // keep the default color
        }
        if (team.getColor() != color) team.setColor(color);
        return team;
    }

    private void drawSidebar(Scoreboard board) {
        GameManager game = plugin.getGameManager();
        String title = game.isCountdownPhase()
                ? "&6&lSTARTING IN &e" + game.getRemainingSeconds() + "s"
                : "&6&lTIME LEFT: &e" + game.getFormattedRemaining();
        Objective objective = board.getObjective(SIDEBAR);
        if (objective == null) {
            objective = board.registerNewObjective(SIDEBAR, Criteria.DUMMY, EffectManager.text(title));
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            try {
                objective.numberFormat(NumberFormat.blank()); // hide the red numbers (1.20.4+ Paper)
            } catch (LinkageError ignored) {
                // older API: the numbers stay visible
            }
        }
        objective.displayName(EffectManager.text(title));

        Map<String, Integer> lines = new LinkedHashMap<>();
        lines.put(EffectManager.color("&a&lSpeedrunners:"), 0);
        game.speedrunners().forEach((id, name) -> lines.put(EffectManager.color(
                "&a" + name + (game.isEliminated(id) ? " &c(Death)" : "")), 0));
        for (String entry : new ArrayList<>(board.getEntries())) {
            if (!lines.containsKey(entry)) board.resetScores(entry);
        }
        int score = lines.size();
        for (String line : lines.keySet()) {
            objective.getScore(line).setScore(score--);
        }
    }

    public void restore(Player player) {
        Scoreboard board = boards.remove(player.getUniqueId());
        if (board != null && player.getScoreboard().equals(board)) {
            player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
    }

    public void stop() {
        if (task != null) task.cancel();
        Bukkit.getOnlinePlayers().forEach(this::restore);
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        for (String id : new String[]{SPEEDRUNNERS, HUNTERS}) {
            Team team = main.getTeam(id);
            if (team != null) team.unregister();
        }
        boards.clear();
    }
}
