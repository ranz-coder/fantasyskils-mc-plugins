package ranzplugins.fantasy.managers;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import ranzplugins.fantasy.Main;

/** players.yml: ability flags, assigned roles and players still owed a match-end reset. */
public final class DataManager {
    private final Main plugin;
    private final File file;
    private final YamlConfiguration yaml = new YamlConfiguration();
    private boolean writable = true;

    public DataManager(Main plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "players.yml");
        if (!file.exists()) return;
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            writable = false; // never overwrite a file we could not read
            plugin.getLogger().severe("Cannot read players.yml, changes will not be saved: " + e.getMessage());
        }
    }

    private void save() {
        if (!writable) return;
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Cannot save players.yml: " + e.getMessage());
        }
    }

    public boolean isAbilitiesEnabled(UUID id) {
        return yaml.getBoolean("abilities." + id, false);
    }

    public void setAbilitiesEnabled(UUID id, boolean value) {
        yaml.set("abilities." + id, value);
        save();
    }

    public String role(UUID id) {
        return yaml.getString("roles." + id);
    }

    public void setRole(UUID id, String role) {
        yaml.set("roles." + id, role);
        save();
    }

    public boolean isResetPending(UUID id) {
        return yaml.getStringList("pending-reset").contains(id.toString());
    }

    public void setResetPending(UUID id, boolean pending) {
        List<String> list = new ArrayList<>(yaml.getStringList("pending-reset"));
        boolean changed = pending
                ? !list.contains(id.toString()) && list.add(id.toString())
                : list.remove(id.toString());
        if (!changed) return;
        yaml.set("pending-reset", list);
        save();
    }
}
