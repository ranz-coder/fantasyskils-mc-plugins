package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Persists assigned roles separately from the transient match state. */
public final class RoleManager {

    public enum Role { NONE, HUNTER, SPEEDRUNNER }

    private final Main plugin;
    private final File file;
    private final YamlConfiguration yaml;
    private final ConcurrentHashMap<UUID, Role> roles = new ConcurrentHashMap<>();

    public RoleManager(Main plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "roles.yml");
        if (!file.exists()) {
            try {
                File parent = file.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().warning("Could not create roles.yml: " + e.getMessage());
            }
        }
        this.yaml = YamlConfiguration.loadConfiguration(file);
        load();
    }

    private void load() {
        if (!yaml.isConfigurationSection("roles")) return;
        for (String key : yaml.getConfigurationSection("roles").getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                String value = yaml.getString("roles." + key, "NONE");
                Role role = Role.valueOf(value == null ? "NONE" : value.toUpperCase(java.util.Locale.ROOT));
                roles.put(uuid, role);
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("Ignoring invalid saved role entry: " + key);
            }
        }
    }

    public Role getRole(Player player) {
        return player == null ? Role.NONE : roles.getOrDefault(player.getUniqueId(), Role.NONE);
    }

    /** True for an explicitly saved NONE as well as Hunter/Speedrunner. */
    public boolean hasAssignedRole(Player player) {
        return player != null && roles.containsKey(player.getUniqueId());
    }

    public void setRole(Player player, Role role) {
        if (player == null || role == null) return;
        UUID uuid = player.getUniqueId();
        roles.put(uuid, role);
        yaml.set("roles." + uuid, role.name());
        save();
    }

    public void clear(UUID id) {
        if (id == null) return;
        roles.remove(id);
        yaml.set("roles." + id, null);
        save();
    }

    public void save() {
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save roles.yml: " + e.getMessage());
        }
    }

    public Set<UUID> getAssignedSpeedrunnerIds() {
        Set<UUID> ids = ConcurrentHashMap.newKeySet();
        roles.forEach((id, role) -> {
            if (role == Role.SPEEDRUNNER) ids.add(id);
        });
        return ids;
    }

    public boolean isSpeedrunner(Player player) { return getRole(player) == Role.SPEEDRUNNER; }
    public boolean isHunter(Player player) { return getRole(player) == Role.HUNTER; }

    public boolean sameTeam(Player first, Player second) {
        Role a = getRole(first);
        Role b = getRole(second);
        return a != Role.NONE && b != Role.NONE && a == b;
    }

    public boolean areFriendly(Player first, Player second) {
        return sameTeam(first, second);
    }
}
