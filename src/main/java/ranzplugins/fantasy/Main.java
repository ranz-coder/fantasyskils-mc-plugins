package ranzplugins.fantasy;

import ranzplugins.fantasy.game.GameManager;
import ranzplugins.fantasy.listeners.AbilityListener;
import ranzplugins.fantasy.listeners.CleanupListener;
import ranzplugins.fantasy.listeners.CombatListener;
import ranzplugins.fantasy.listeners.FreezeListener;
import ranzplugins.fantasy.listeners.GameListener;
import ranzplugins.fantasy.listeners.GuiListener;
import ranzplugins.fantasy.listeners.ItemProtectionListener;
import ranzplugins.fantasy.listeners.JoinListener;
import ranzplugins.fantasy.listeners.TransformListener;
import ranzplugins.fantasy.managers.CooldownManager;
import ranzplugins.fantasy.managers.DataManager;
import ranzplugins.fantasy.managers.DeliveryManager;
import ranzplugins.fantasy.managers.EffectManager;
import ranzplugins.fantasy.managers.FreezeManager;
import ranzplugins.fantasy.managers.GuiManager;
import ranzplugins.fantasy.managers.ActionBarManager;
import ranzplugins.fantasy.managers.GlowManager;
import ranzplugins.fantasy.managers.TeamManager;
import ranzplugins.fantasy.managers.ItemManager;
import ranzplugins.fantasy.managers.KitManager;
import ranzplugins.fantasy.managers.PacketEventsManager;
import ranzplugins.fantasy.managers.RoleManager;
import ranzplugins.fantasy.managers.ScoreboardManager;
import ranzplugins.fantasy.managers.SkillManager;
import ranzplugins.fantasy.managers.TaskManager;
import ranzplugins.fantasy.managers.TransformManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.List;

public final class Main extends JavaPlugin {

  private static Main instance;

  private DataManager dataManager;
  private RoleManager roleManager;
  private KitManager kitManager;
  private ItemManager itemManager;
  private SkillManager skillManager;
  private CooldownManager cooldownManager;
  private EffectManager effectManager;
  private TaskManager taskManager;
  private FreezeManager freezeManager;
  private TransformManager transformManager;
  private DeliveryManager deliveryManager;
  private ScoreboardManager scoreboardManager;
  private GameManager gameManager;
  private PacketEventsManager packetEventsManager;
  private GuiManager guiManager;
  private ActionBarManager actionBarManager;
  private TeamManager teamManager;
  private GlowManager glowManager;

  @Override
  public void onEnable() {
    instance = this;
    saveDefaultConfig();

    this.dataManager = new DataManager(this);
    this.roleManager = new RoleManager(this);
    this.kitManager = new KitManager(this);
    this.itemManager = new ItemManager(this);
    this.cooldownManager = new CooldownManager(this);
    this.effectManager = new EffectManager(this);
    this.taskManager = new TaskManager(this);
    this.freezeManager = new FreezeManager(this);
    this.transformManager = new TransformManager(this);
    this.skillManager = new SkillManager(this);
    this.deliveryManager = new DeliveryManager(this);
    this.scoreboardManager = new ScoreboardManager(this);
    this.gameManager = new GameManager(this);
    this.packetEventsManager = new PacketEventsManager(this);
    this.guiManager = new GuiManager(this);
    this.actionBarManager = new ActionBarManager(this);
    this.teamManager = new TeamManager(this);
    this.glowManager = new GlowManager(this);

    // Initialize team name-tag colors on the main scoreboard and normalize
    // players who were online during a plugin reload.
    teamManager.init();
    for (Player online : getServer().getOnlinePlayers()) {
      try {
        if (!roleManager.hasAssignedRole(online)) roleManager.setRole(online, RoleManager.Role.HUNTER);
        teamManager.applyRole(online);
      } catch (Throwable t) {
        getLogger().warning("Could not initialize role for an online player: " + t.getMessage());
      }
    }

    // Register listeners
    var pm = getServer().getPluginManager();
    pm.registerEvents(new AbilityListener(this), this);
    pm.registerEvents(new CombatListener(this), this);
    pm.registerEvents(new ItemProtectionListener(this), this);
    pm.registerEvents(new FreezeListener(this), this);
    pm.registerEvents(new TransformListener(this), this);
    pm.registerEvents(new GameListener(this), this);
    pm.registerEvents(new CleanupListener(this), this);
    pm.registerEvents(new JoinListener(this), this);
    pm.registerEvents(new GuiListener(this), this);

    // Start delivery task
    deliveryManager.start();

    // Start scoreboard task
    scoreboardManager.start();

    // Start action-bar cooldown display task
    actionBarManager.start();

    // Start periodic Speedrunner glow task
    glowManager.start();

    getLogger().info("FantasyElements enabled. Use /fskill for commands.");
  }

  @Override
  public void onDisable() {
    // Cleanup everything
    if (gameManager != null) gameManager.shutdown();
    if (transformManager != null) transformManager.cleanupAll();
    if (freezeManager != null) freezeManager.cleanupAll();
    if (packetEventsManager != null) packetEventsManager.cleanupAll();
    if (deliveryManager != null) deliveryManager.stop();
    if (scoreboardManager != null) scoreboardManager.stop();
    if (actionBarManager != null) actionBarManager.stop();
    if (glowManager != null) glowManager.stop();
    if (teamManager != null) teamManager.clearAll();
    if (taskManager != null) taskManager.cancelAll();
    if (dataManager != null) dataManager.saveAll();
    if (roleManager != null) roleManager.save();
    instance = null;
  }

  public static Main getInstance() { return instance; }

  @Override
  public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                           @NotNull String label, @NotNull String[] args) {
    String name = command.getName().toLowerCase(java.util.Locale.ROOT);
    if (!name.equals("fskill") && !name.equals("skill")) return true;
    if (args.length == 0) {
      if (sender instanceof Player player && sender.hasPermission("fantasy.use")) {
        guiManager.openFor(player);
      } else {
        sendUsage(sender);
      }
      return true;
    }

    String sub = args[0].toLowerCase(java.util.Locale.ROOT);
    if (sub.equals("gui")) {
      if (!(sender instanceof Player player)) {
        sender.sendMessage("§cOnly players can open the GUI.");
      } else if (!sender.hasPermission("fantasy.use") && !sender.hasPermission("fantasy.admin")) {
        sender.sendMessage("§cYou lack permission.");
      } else {
        guiManager.openFor(player);
      }
      return true;
    }

    if (isSkillName(sub)) {
      if (!(sender instanceof Player player)) {
        sender.sendMessage("§cOnly players can cast skills.");
      } else if (!sender.hasPermission("fantasy.use") && !sender.hasPermission("fantasy.admin")) {
        sender.sendMessage("§cYou lack permission.");
      } else {
        castSkillByName(player, sub);
      }
      return true;
    }

    if (!sender.hasPermission("fantasy.admin")) {
      sender.sendMessage("§cYou lack permission.");
      return true;
    }

    switch (sub) {
      case "role" -> handleRole(sender, args);
      case "kits" -> handleKits(sender, args);
      case "start" -> handleStart(sender, args);
      case "stop" -> handleStop(sender);
      case "reload" -> handleReload(sender);
      default -> {
        // /fskill <player> <true|false> and /skill <player> <true|false>
        if (args.length != 2) {
          sendUsage(sender);
          return true;
        }
        Player target = getServer().getPlayer(args[0]);
        if (target == null) {
          sender.sendMessage("§cPlayer not found.");
          return true;
        }
        if (!args[1].equalsIgnoreCase("true") && !args[1].equalsIgnoreCase("false")) {
          sender.sendMessage("§cUse true or false.");
          return true;
        }
        boolean enable = Boolean.parseBoolean(args[1]);
        dataManager.setAbilitiesEnabled(target, enable);
        if (!enable) itemManager.removeAllSkillItems(target);
        else if (gameManager != null && gameManager.isMatchActive()
            && roleManager.getRole(target) == RoleManager.Role.SPEEDRUNNER) {
          deliveryManager.deliverAllNow();
        }
        sender.sendMessage("§aAbilities for §e" + target.getName() + "§a: " + enable);
      }
    }
    return true;
  }

  @Override
  public java.util.List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                              @NotNull String alias, @NotNull String[] args) {
    String name = command.getName().toLowerCase();
    if (!name.equals("fskill") && !name.equals("skill")) return java.util.Collections.emptyList();
    if (args.length == 0) return java.util.Collections.emptyList();
    java.util.List<String> out = new java.util.ArrayList<>();
    try {
      if (args.length == 1) {
        if (sender.hasPermission("fantasy.use")) {
          out.add("gui");
          out.add("freeze"); out.add("bomb"); out.add("wind");
          out.add("sand"); out.add("water"); out.add("transform");
        }
        if (sender.hasPermission("fantasy.admin")) {
          out.add("role"); out.add("kits"); out.add("start");
          out.add("stop"); out.add("reload");
        }
      } else if (args.length == 2 && args[0].equalsIgnoreCase("role")) {
        for (Player p : getServer().getOnlinePlayers()) {
          if (p != null) out.add(p.getName());
        }
      } else if (args.length == 3 && args[0].equalsIgnoreCase("role")) {
        out.add("hunter"); out.add("speedrunner"); out.add("none");
      } else if (args.length == 2 && args[0].equalsIgnoreCase("start")) {
        out.add("10s"); out.add("5s"); out.add("1m");
      } else if (args.length == 3 && args[0].equalsIgnoreCase("start")) {
        out.add("5m"); out.add("10m"); out.add("30s"); out.add("1h");
      } else if (args.length == 2 && args[0].equalsIgnoreCase("kits")) {
        out.add("give"); out.add("reset");
      } else if (args.length == 2) {
        // /fskill <player> <true|false>
        for (Player p : getServer().getOnlinePlayers()) {
          if (p != null) out.add(p.getName());
        }
      } else if (args.length == 3 && !args[0].equalsIgnoreCase("role") && !args[0].equalsIgnoreCase("start")) {
        out.add("true"); out.add("false");
      }
    } catch (Throwable ignored) {}
    // Filter to matches for the current partial token.
    String partial = args[args.length - 1].toLowerCase();
    out.removeIf(s -> !s.toLowerCase().startsWith(partial));
    return out;
  }

  private boolean isSkillName(String s) {
    if (s == null) return false;
    return switch (s.toLowerCase()) {
      case "freeze", "ice", "bomb", "wind", "sand", "water", "transform" -> true;
      default -> false;
    };
  }

  private void castSkillByName(Player p, String name) {
    var type = switch (name.toLowerCase()) {
      case "freeze", "ice" -> ranzplugins.fantasy.skills.SkillType.ICE;
      case "bomb" -> ranzplugins.fantasy.skills.SkillType.BOMB;
      case "wind" -> ranzplugins.fantasy.skills.SkillType.WIND;
      case "sand" -> ranzplugins.fantasy.skills.SkillType.SAND;
      case "water" -> ranzplugins.fantasy.skills.SkillType.WATER;
      case "transform" -> ranzplugins.fantasy.skills.SkillType.TRANSFORM;
      default -> null;
    };
    if (type == null) {
      p.sendMessage("§cUnknown skill.");
      return;
    }
    if (!getDataManager().isAbilitiesEnabled(p)) {
      p.sendMessage("§cYour abilities are disabled.");
      return;
    }
    if (getRoleManager().getRole(p) != RoleManager.Role.SPEEDRUNNER) {
      p.sendMessage("§cOnly Speedrunners may cast skills.");
      return;
    }
    // Match-only abilities: casting only works during an active match.
    if (getGameManager() == null || !getGameManager().isMatchActive()) {
      p.sendMessage("§cSkills can only be used during an active match.");
      return;
    }
    if (getDataManager().isEliminated(p)) {
      p.sendMessage("§cYou are eliminated and cannot cast skills.");
      return;
    }
    getSkillManager().cast(p, type);
  }

  private void handleRole(CommandSender sender, String[] args) {
    if (args.length < 3) {
      sender.sendMessage("§cUsage: /fskill role <player> <hunter|speedrunner|none>");
      return;
    }
    Player target = getServer().getPlayer(args[1]);
    if (target == null) {
      sender.sendMessage("§cPlayer not found.");
      return;
    }
    String roleStr = args[2].toLowerCase();
    var role = switch (roleStr) {
      case "hunter" -> RoleManager.Role.HUNTER;
      case "speedrunner" -> RoleManager.Role.SPEEDRUNNER;
      case "none" -> RoleManager.Role.NONE;
      default -> null;
    };
    if (role == null) {
      sender.sendMessage("§cInvalid role. Use hunter, speedrunner, or none.");
      return;
    }
    roleManager.setRole(target, role);
    kitManager.applyKit(target, role);
    // Synchronize name-tag team color with the new role.
    try { teamManager.applyRole(target); } catch (Throwable ignored) {}
    // Ability permission is an independent, persistent opt-in flag. It
    // defaults to false and is changed only by /fskill <player> <true|false>.
    if (role != RoleManager.Role.SPEEDRUNNER) {
      dataManager.setAbilitiesEnabled(target, false);
      itemManager.removeAllSkillItems(target);
      try { glowManager.remove(target); } catch (Throwable ignored) {}
    } else if (gameManager != null && gameManager.isMatchActive()
        && dataManager.isAbilitiesEnabled(target)) {
      try { deliveryManager.deliverAllNow(); } catch (Throwable ignored) {}
    }
    sender.sendMessage("§aSet §e" + target.getName() + "§a role to §e" + role.name() + "§a.");
  }

  private void handleKits(CommandSender sender, String[] args) {
    if (args.length < 2) {
      sender.sendMessage("§cUsage: /fskill kits <give|reset>");
      return;
    }
    String mode = args[1].toLowerCase();
    for (Player p : getServer().getOnlinePlayers()) {
      var role = roleManager.getRole(p);
      if (mode.equals("give")) {
        kitManager.applyKit(p, role);
      } else if (mode.equals("reset")) {
        kitManager.clearKit(p);
      }
    }
    sender.sendMessage("§aKits " + mode + " applied to all online players.");
  }

  private void handleStart(CommandSender sender, String[] args) {
    if (args.length < 3) {
      sender.sendMessage("§cUsage: /fskill start <countdown_duration> <survive_duration>");
      sender.sendMessage("§7" + ranzplugins.fantasy.utils.DurationParser.usageHelp());
      sender.sendMessage("§7e.g. /fskill start 10s 5m   /fskill start 1m30s 2h   /fskill start 30 1d");
      return;
    }
    long countdown;
    long survive;
    try {
      countdown = ranzplugins.fantasy.utils.DurationParser.parseSeconds(args[1]);
      survive = ranzplugins.fantasy.utils.DurationParser.parseSeconds(args[2]);
    } catch (ranzplugins.fantasy.utils.DurationParser.DurationParseException e) {
      sender.sendMessage("§cInvalid duration: " + e.getMessage());
      sender.sendMessage("§7" + ranzplugins.fantasy.utils.DurationParser.usageHelp());
      return;
    }
    if (countdown < 3) {
      sender.sendMessage("§cCountdown must be at least 3 seconds (got " + countdown + "s).");
      return;
    }
    if (survive < 5) {
      sender.sendMessage("§cSurvive time must be at least 5 seconds (got " + survive + "s).");
      return;
    }
    if (!gameManager.startMatch(countdown, survive)) {
      sender.sendMessage("§cCannot start a match: assign at least one online Speedrunner first.");
      return;
    }
    sender.sendMessage("§aMatch starting. Countdown: §e"
        + ranzplugins.fantasy.utils.DurationParser.formatRemaining(countdown)
        + "§a, Survive: §e"
        + ranzplugins.fantasy.utils.DurationParser.formatRemaining(survive)
        + "§a.");
  }

  private void handleStop(CommandSender sender) {
    if (gameManager.forceStop("Admin stopped match")) {
      sender.sendMessage("§aMatch stopped.");
    } else {
      sender.sendMessage("§cNo active match.");
    }
  }

  private void handleReload(CommandSender sender) {
    reloadConfig();
    skillManager.reloadConfigs();
    kitManager.reloadConfigs();
    if (packetEventsManager != null) packetEventsManager.refresh();
    sender.sendMessage("§aConfig reloaded.");
  }

  private void sendUsage(CommandSender sender) {
    List<String> usage = Arrays.asList(
        "§6/fskill role <player> <hunter|speedrunner|none>",
        "§6/fskill <player> <true|false>",
        "§6/fskill kits <give|reset>",
        "§6/fskill start <countdown> <survive>",
        "§6/fskill stop",
        "§6/fskill reload"
    );
    usage.forEach(sender::sendMessage);
  }

  // Accessors
  public FileConfiguration cfg() { return getConfig(); }
  public DataManager getDataManager() { return dataManager; }
  public RoleManager getRoleManager() { return roleManager; }
  public KitManager getKitManager() { return kitManager; }
  public ItemManager getItemManager() { return itemManager; }
  public SkillManager getSkillManager() { return skillManager; }
  public CooldownManager getCooldownManager() { return cooldownManager; }
  public EffectManager getEffectManager() { return effectManager; }
  public TaskManager getTaskManager() { return taskManager; }
  public FreezeManager getFreezeManager() { return freezeManager; }
  public TransformManager getTransformManager() { return transformManager; }
  public DeliveryManager getDeliveryManager() { return deliveryManager; }
  public ScoreboardManager getScoreboardManager() { return scoreboardManager; }
  public GameManager getGameManager() { return gameManager; }
  public PacketEventsManager getPacketEventsManager() { return packetEventsManager; }
  public GuiManager getGuiManager() { return guiManager; }
  public ActionBarManager getActionBarManager() { return actionBarManager; }
  public TeamManager getTeamManager() { return teamManager; }
  public GlowManager getGlowManager() { return glowManager; }
}
