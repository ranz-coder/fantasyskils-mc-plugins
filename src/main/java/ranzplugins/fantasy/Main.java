package ranzplugins.fantasy;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import ranzplugins.fantasy.game.GameManager;
import ranzplugins.fantasy.listeners.AbilityListener;
import ranzplugins.fantasy.listeners.CombatListener;
import ranzplugins.fantasy.listeners.CommandListener;
import ranzplugins.fantasy.listeners.FreezeListener;
import ranzplugins.fantasy.listeners.GameListener;
import ranzplugins.fantasy.listeners.GuiListener;
import ranzplugins.fantasy.listeners.ItemProtectionListener;
import ranzplugins.fantasy.managers.ActionBarManager;
import ranzplugins.fantasy.managers.CooldownManager;
import ranzplugins.fantasy.managers.DataManager;
import ranzplugins.fantasy.managers.EffectManager;
import ranzplugins.fantasy.managers.FreezeManager;
import ranzplugins.fantasy.managers.GuiManager;
import ranzplugins.fantasy.managers.ItemManager;
import ranzplugins.fantasy.managers.KitManager;
import ranzplugins.fantasy.managers.PacketEventsManager;
import ranzplugins.fantasy.managers.RoleManager;
import ranzplugins.fantasy.managers.ScoreboardManager;
import ranzplugins.fantasy.managers.SkillManager;
import ranzplugins.fantasy.managers.TaskManager;
import ranzplugins.fantasy.managers.TransformManager;

public final class Main extends JavaPlugin {
    private DataManager data;
    private RoleManager roles;
    private KitManager kits;
    private ItemManager items;
    private CooldownManager cooldowns;
    private EffectManager effects;
    private TaskManager tasks;
    private FreezeManager freezes;
    private TransformManager transforms;
    private SkillManager skills;
    private PacketEventsManager packets;
    private GuiManager gui;
    private ActionBarManager actionBar;
    private ScoreboardManager scoreboards;
    private GameManager game;
    private CombatListener combat;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        data = new DataManager(this);
        roles = new RoleManager(this);
        kits = new KitManager(this);
        items = new ItemManager(this);
        cooldowns = new CooldownManager();
        effects = new EffectManager(this);
        tasks = new TaskManager(this);
        freezes = new FreezeManager(this);
        transforms = new TransformManager(this);
        skills = new SkillManager(this);
        packets = new PacketEventsManager(this);
        gui = new GuiManager(this);
        actionBar = new ActionBarManager(this);
        scoreboards = new ScoreboardManager(this);
        game = new GameManager(this);
        combat = new CombatListener(this);

        var manager = getServer().getPluginManager();
        manager.registerEvents(combat, this);
        manager.registerEvents(new AbilityListener(this), this);
        manager.registerEvents(new ItemProtectionListener(this), this);
        manager.registerEvents(new FreezeListener(this), this);
        manager.registerEvents(new GameListener(this), this);
        manager.registerEvents(new GuiListener(this), this);

        CommandListener commands = new CommandListener(this);
        for (String name : new String[]{"fskill", "skill"}) {
            PluginCommand command = getCommand(name);
            if (command != null) {
                command.setExecutor(commands);
                command.setTabCompleter(commands);
            }
        }
        getServer().getWorlds().forEach(world -> world.getLivingEntities().forEach(freezes::restore));
        scoreboards.start();
        actionBar.start();
    }

    @Override
    public void onDisable() {
        // Order matters: ending the match still needs the managers below it.
        if (game != null) game.forceStop("Plugin disabled");
        if (gui != null) gui.closeAll();
        if (transforms != null) transforms.endAll();
        if (freezes != null) freezes.releaseAll();
        if (tasks != null) tasks.cancelAll();
        if (actionBar != null) actionBar.stop();
        if (scoreboards != null) scoreboards.stop();
        if (packets != null) packets.shutdown();
        getServer().getScheduler().cancelTasks(this);
    }

    public DataManager getDataManager() { return data; }
    public RoleManager getRoleManager() { return roles; }
    public KitManager getKitManager() { return kits; }
    public ItemManager getItemManager() { return items; }
    public CooldownManager getCooldownManager() { return cooldowns; }
    public EffectManager getEffectManager() { return effects; }
    public TaskManager getTaskManager() { return tasks; }
    public FreezeManager getFreezeManager() { return freezes; }
    public TransformManager getTransformManager() { return transforms; }
    public SkillManager getSkillManager() { return skills; }
    public PacketEventsManager getPacketEventsManager() { return packets; }
    public GuiManager getGuiManager() { return gui; }
    public ActionBarManager getActionBarManager() { return actionBar; }
    public ScoreboardManager getScoreboardManager() { return scoreboards; }
    public GameManager getGameManager() { return game; }
    public CombatListener getCombat() { return combat; }
}
