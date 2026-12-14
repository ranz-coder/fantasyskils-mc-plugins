package ranzplugins.fantasy.listeners;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.game.GameManager;
import ranzplugins.fantasy.managers.EffectManager;
import ranzplugins.fantasy.managers.RoleManager.Role;
import ranzplugins.fantasy.skills.SkillType;
import ranzplugins.fantasy.utils.DurationParser;

/** /fskill and /skill accept the same subcommands. */
public final class CommandListener implements TabExecutor {
    private static final List<String> ADMIN = List.of("role", "kits", "start", "stop", "reload");

    private final Main plugin;

    public CommandListener(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (sub.isEmpty() && command.getName().equalsIgnoreCase("skill")) sub = "gui";
        SkillType skill = SkillType.parse(sub);

        if (sub.equals("gui") || (skill != null && args.length == 1)) {
            if (!(sender instanceof Player player)) return reply(sender, "&cOnly players can do that.");
            if (!player.hasPermission("fantasy.use")) return reply(sender, "&cYou lack permission.");
            if (skill == null) plugin.getGuiManager().openFor(player);
            else plugin.getSkillManager().cast(player, skill);
            return true;
        }
        if (!sender.hasPermission("fantasy.admin")) return reply(sender, "&cYou lack permission.");
        switch (sub) {
            case "role" -> role(sender, args);
            case "kits" -> kits(sender, args);
            case "start" -> start(sender, args);
            case "stop" -> reply(sender, plugin.getGameManager().forceStop("Admin stopped match")
                    ? "&aMatch stopped." : "&cNo active match.");
            case "reload" -> {
                plugin.reloadConfig();
                plugin.getEffectManager().clearWarnings();
                reply(sender, "&aConfig reloaded.");
            }
            default -> {
                if (args.length == 2) abilities(sender, args);
                else usage(sender, label);
            }
        }
        return true;
    }

    private void abilities(CommandSender sender, String[] args) {
        String value = args[1].toLowerCase(Locale.ROOT);
        if (!value.equals("true") && !value.equals("false")) {
            reply(sender, "&cUse true or false.");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            reply(sender, "&cPlayer not found.");
            return;
        }
        boolean enable = value.equals("true");
        plugin.getDataManager().setAbilitiesEnabled(target.getUniqueId(), enable);
        if (enable) {
            plugin.getGameManager().deliverAll(target);
        } else {
            plugin.getTaskManager().cancel(target.getUniqueId());
            plugin.getTransformManager().end(target);
            plugin.getFreezeManager().releaseCastBy(target.getUniqueId());
            plugin.getItemManager().removeAllSkillItems(target);
        }
        reply(sender, "&aAbilities for &e" + target.getName() + "&a: " + enable);
    }

    private void role(CommandSender sender, String[] args) {
        Player target = args.length == 3 ? Bukkit.getPlayerExact(args[1]) : null;
        if (target == null) {
            reply(sender, "&cUsage: /fskill role <online player> <hunter|speedrunner|none>");
            return;
        }
        Role role;
        try {
            role = Role.valueOf(args[2].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            reply(sender, "&cInvalid role. Use hunter, speedrunner or none.");
            return;
        }
        GameManager game = plugin.getGameManager();
        Role previous = plugin.getRoleManager().getRole(target);
        plugin.getRoleManager().setRole(target, role);
        if (role != Role.SPEEDRUNNER) plugin.getItemManager().removeAllSkillItems(target);
        if (game.getPhase() != GameManager.Phase.IDLE) {
            if (role == Role.NONE) {
                game.withdraw(target);
            } else {
                boolean alive = !game.isEliminated(target.getUniqueId());
                if (previous != role && alive && game.isParticipant(target.getUniqueId())) {
                    game.prepare(target, role);
                }
                game.enroll(target);
                game.deliverAll(target);
            }
            game.checkHuntersWin();
        }
        plugin.getScoreboardManager().update();
        reply(sender, "&aSet &e" + target.getName() + "&a to &e" + role.name() + "&a.");
    }

    private void kits(CommandSender sender, String[] args) {
        String mode = args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (!mode.equals("give") && !mode.equals("reset")) {
            reply(sender, "&cUsage: /fskill kits <give|reset> (this replaces inventories)");
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (mode.equals("give")) plugin.getKitManager().applyKit(player, plugin.getRoleManager().getRole(player));
            else plugin.getKitManager().clearKit(player);
        }
        reply(sender, "&aKits " + mode + " applied to all online players.");
    }

    private void start(CommandSender sender, String[] args) {
        if (args.length != 3) {
            reply(sender, "&cUsage: /fskill start <countdown> <survive>, e.g. 10s 5m");
            return;
        }
        long countdown;
        long survive;
        try {
            countdown = DurationParser.parseSeconds(args[1]);
            survive = DurationParser.parseSeconds(args[2]);
        } catch (DurationParser.DurationParseException e) {
            reply(sender, "&cInvalid duration: " + e.getMessage());
            return;
        }
        if (countdown < 3 || survive < 5) {
            reply(sender, "&cCountdown must be at least 3s and survive time at least 5s.");
            return;
        }
        if (!plugin.getGameManager().startMatch(countdown, survive)) {
            reply(sender, "&cAssign at least one online Speedrunner first: /fskill role <player> speedrunner");
            return;
        }
        reply(sender, "&aMatch starting: countdown &e" + DurationParser.formatRemaining(countdown)
                + "&a, survive &e" + DurationParser.formatRemaining(survive));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (plugin.getRoleManager().getRole(player) == Role.SPEEDRUNNER
                    && !plugin.getDataManager().isAbilitiesEnabled(player.getUniqueId())) {
                reply(sender, "&e" + player.getName() + " has abilities disabled. Enable: /fskill "
                        + player.getName() + " true");
            }
        }
    }

    private void usage(CommandSender sender, String label) {
        for (String line : new String[]{"gui", "<ice|bomb|wind|sand|water|transform>",
                "role <player> <hunter|speedrunner|none>", "<player> <true|false>", "kits <give|reset>",
                "start <countdown> <survive>", "stop", "reload"}) {
            reply(sender, "&6/" + label + " " + line);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        boolean admin = sender.hasPermission("fantasy.admin");
        String first = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            options.add("gui");
            for (SkillType type : SkillType.values()) options.add(type.key());
            if (admin) {
                options.addAll(ADMIN);
                Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
            }
        } else if (admin && args.length == 2) {
            if (first.equals("role")) Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
            else if (first.equals("kits")) options.addAll(List.of("give", "reset"));
            else if (first.equals("start")) options.addAll(List.of("10s", "30s", "1m"));
            else if (!ADMIN.contains(first)) options.addAll(List.of("true", "false"));
        } else if (admin && args.length == 3) {
            if (first.equals("role")) options.addAll(List.of("hunter", "speedrunner", "none"));
            else if (first.equals("start")) options.addAll(List.of("5m", "10m", "1h"));
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(typed));
        return options;
    }

    private boolean reply(CommandSender sender, String message) {
        sender.sendMessage(EffectManager.color(message));
        return true;
    }
}
