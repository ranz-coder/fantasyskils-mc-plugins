package ranzplugins.fantasy.managers;

import java.util.Locale;
import java.util.UUID;
import org.bukkit.entity.Player;
import ranzplugins.fantasy.Main;

/** Everyone is a Hunter unless assigned otherwise. */
public final class RoleManager {
    public enum Role { NONE, HUNTER, SPEEDRUNNER }

    private final Main plugin;

    public RoleManager(Main plugin) {
        this.plugin = plugin;
    }

    public Role getRole(UUID id) {
        String stored = plugin.getDataManager().role(id);
        if (stored == null) return Role.HUNTER;
        try {
            return Role.valueOf(stored.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Role.HUNTER;
        }
    }

    public Role getRole(Player player) {
        return getRole(player.getUniqueId());
    }

    public void setRole(Player player, Role role) {
        plugin.getDataManager().setRole(player.getUniqueId(), role.name());
    }

    public boolean sameTeam(Player a, Player b) {
        Role role = getRole(a);
        return role != Role.NONE && role == getRole(b);
    }
}
