package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persists per-player data: ability flag, eliminated flag.
 */
public class DataManager {

  private final Main plugin;
  private final File file;
  private YamlConfiguration yaml;
  private final ConcurrentHashMap<UUID, Boolean> abilities = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<UUID, Boolean> eliminated = new ConcurrentHashMap<>();

  public DataManager(Main plugin) {
    this.plugin = plugin;
    this.file = new File(plugin.getDataFolder(), "players.yml");
    if (!file.exists()) {
      try {
        plugin.getDataFolder().mkdirs();
        file.createNewFile();
      } catch (IOException e) {
        plugin.getLogger().warning("Could not create players.yml: " + e.getMessage());
      }
    }
    this.yaml = YamlConfiguration.loadConfiguration(file);
    loadAll();
  }

  private void loadAll() {
    if (yaml.isConfigurationSection("abilities")) {
      for (String key : yaml.getConfigurationSection("abilities").getKeys(false)) {
        try {
          UUID id = UUID.fromString(key);
          abilities.put(id, yaml.getBoolean("abilities." + key));
        } catch (IllegalArgumentException ignored) {}
      }
    }
  }

  public boolean isAbilitiesEnabled(Player p) {
    return p != null && abilities.getOrDefault(p.getUniqueId(), false);
  }

  public void setAbilitiesEnabled(Player p, boolean enabled) {
    if (p == null) return;
    abilities.put(p.getUniqueId(), enabled);
    yaml.set("abilities." + p.getUniqueId(), enabled);
    saveAll();
  }

  public boolean isEliminated(Player p) {
    return p != null && eliminated.getOrDefault(p.getUniqueId(), false);
  }

  public void setEliminated(Player p, boolean elim) {
    if (p == null) return;
    eliminated.put(p.getUniqueId(), elim);
  }

  public void clearPlayer(UUID id) {
    abilities.remove(id);
    eliminated.remove(id);
    yaml.set("abilities." + id, null);
    saveAll();
  }

  public void saveAll() {
    try {
      yaml.save(file);
    } catch (IOException e) {
      plugin.getLogger().warning("Failed to save players.yml: " + e.getMessage());
    }
  }


}
