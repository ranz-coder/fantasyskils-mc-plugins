package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Optional PacketEvents bridge. No PacketEvents types are linked at compile
 * time: all access is reflective so this class can load when the dependency is
 * absent, disabled, or part-way through shutdown/reload.
 *
 * While a player is transformed, outgoing ENTITY_EQUIPMENT packets for their
 * entity id are cancelled. Bukkit inventory and equipment are never mutated.
 * When the transform ends, packet filtering is removed and viewers are made
 * to respawn the player entity so the client receives current equipment state.
 */
public final class PacketEventsManager {

    private static final String PACKET_EVENTS_CLASS = "com.github.retrooper.packetevents.PacketEvents";
    private final Main plugin;
    private final Set<UUID> hiddenPlayers = ConcurrentHashMap.newKeySet();
    private final Set<Integer> hiddenEntityIds = ConcurrentHashMap.newKeySet();
    private volatile boolean available;
    private volatile Object api;
    private volatile Object eventManager;
    private volatile Object listener;
    private volatile ClassLoader packetEventsLoader;

    public PacketEventsManager(Main plugin) {
        this.plugin = plugin;
        refresh();
    }

    /** Re-checks API lifecycle and safely registers/unregisters the listener. */
    public synchronized void refresh() {
        try {
            Plugin pe = findPlugin();
            if (pe == null || !pe.isEnabled()) {
                detachListener();
                available = false;
                api = null;
                eventManager = null;
                packetEventsLoader = null;
                return;
            }

            ClassLoader loader = pe.getClass().getClassLoader();
            Class<?> packetEvents = Class.forName(PACKET_EVENTS_CLASS, false, loader);
            Object foundApi = packetEvents.getMethod("getAPI").invoke(null);
            if (foundApi == null || !isApiInitialized(foundApi)) {
                detachListener();
                available = false;
                api = foundApi;
                eventManager = null;
                packetEventsLoader = loader;
                return;
            }

            Object foundEventManager = foundApi.getClass().getMethod("getEventManager").invoke(foundApi);
            if (foundEventManager == null) {
                detachListener();
                available = false;
                api = foundApi;
                eventManager = null;
                packetEventsLoader = loader;
                return;
            }

            if (listener != null && eventManager == foundEventManager && packetEventsLoader == loader) {
                api = foundApi;
                available = true;
                return;
            }

            detachListener();
            this.api = foundApi;
            this.eventManager = foundEventManager;
            this.packetEventsLoader = loader;
            registerListener(loader, foundEventManager);
            this.available = listener != null;
            if (available) {
                plugin.getLogger().info("PacketEvents equipment filtering enabled.");
            } else {
                plugin.getLogger().warning("PacketEvents is present but its listener API is unavailable; using safe Bukkit fallback.");
            }
        } catch (LinkageError e) {
            detachListener();
            available = false;
            api = null;
            eventManager = null;
            packetEventsLoader = null;
            plugin.getLogger().warning("PacketEvents API is unavailable during load/reload; Bukkit fallback remains active.");
        } catch (Throwable t) {
            detachListener();
            available = false;
            api = null;
            eventManager = null;
            packetEventsLoader = null;
            plugin.getLogger().warning("Could not initialize PacketEvents integration: " + safeMessage(t));
        }
    }

    public boolean isAvailable() {
        if (!available) {
            // Avoid repeated reflective work during ordinary skill ticks. A
            // future explicit reload or the next hide request can re-detect it.
            return false;
        }
        try {
            Plugin pe = findPlugin();
            if (pe == null || !pe.isEnabled() || api == null || eventManager == null) {
                available = false;
                return false;
            }
            return isApiInitialized(api);
        } catch (Throwable ignored) {
            available = false;
            return false;
        }
    }

    public boolean hideEquipment(Player player) {
        if (player == null || !player.isOnline() || !player.isValid()) return false;
        refreshIfNeeded();
        if (!isAvailable()) return false;
        try {
            hiddenPlayers.add(player.getUniqueId());
            hiddenEntityIds.add(player.getEntityId());
            // Cancelling later equipment packets alone cannot erase equipment
            // already rendered by clients. Plugin-scoped visibility hides the
            // existing player entity immediately without touching inventory.
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (viewer == null || !viewer.isOnline() || viewer == player) continue;
                try { viewer.hidePlayer(plugin, player); } catch (Throwable ignored) {}
            }
            return true;
        } catch (Throwable t) {
            hiddenPlayers.remove(player.getUniqueId());
            try { hiddenEntityIds.remove(player.getEntityId()); } catch (Throwable ignored) {}
            return false;
        }
    }

    public boolean showEquipment(Player player) {
        if (player == null) return false;
        boolean wasHidden = hiddenPlayers.remove(player.getUniqueId());
        try { hiddenEntityIds.remove(player.getEntityId()); } catch (Throwable ignored) {}
        if (wasHidden && player.isOnline() && player.isValid()) {
            refreshViewers(player);
        }
        return wasHidden;
    }

    public boolean isHidden(Player player) {
        return player != null && hiddenPlayers.contains(player.getUniqueId());
    }

    public void cleanup(Player player) {
        if (player == null) return;
        showEquipment(player);
        hiddenPlayers.remove(player.getUniqueId());
        try { hiddenEntityIds.remove(player.getEntityId()); } catch (Throwable ignored) {}
    }

    public synchronized void cleanupAll() {
        for (UUID id : hiddenPlayers.toArray(new UUID[0])) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && player.isOnline()) showEquipment(player);
        }
        hiddenPlayers.clear();
        hiddenEntityIds.clear();
        detachListener();
        available = false;
        api = null;
        eventManager = null;
        packetEventsLoader = null;
    }

    public Object getApi() {
        return api;
    }

    private void refreshIfNeeded() {
        if (!isAvailable()) refresh();
    }

    private Plugin findPlugin() {
        try {
            Plugin pe = Bukkit.getPluginManager().getPlugin("packetevents");
            if (pe == null) pe = Bukkit.getPluginManager().getPlugin("PacketEvents");
            return pe;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean isApiInitialized(Object candidate) {
        if (candidate == null) return false;
        try {
            Method method = candidate.getClass().getMethod("isInitialized");
            Object result = method.invoke(candidate);
            return result instanceof Boolean b && b;
        } catch (NoSuchMethodException ignored) {
            // Older supported PacketEvents builds may not expose this check.
            // Requiring a reachable event manager is the conservative fallback.
            try {
                return candidate.getClass().getMethod("getEventManager").invoke(candidate) != null;
            } catch (Throwable ignoredAgain) {
                return false;
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void registerListener(ClassLoader loader, Object manager) throws Exception {
        // PacketEvents 2.x PacketListener is an abstract class, not an
        // interface. Instantiate our isolated adapter only after PE has been
        // detected, so servers without PE never resolve its classes.
        ClassLoader ownLoader = plugin.getClass().getClassLoader();
        Class<?> listenerClass = Class.forName(
                "ranzplugins.fantasy.managers.PacketEventsEquipmentListener", true, ownLoader);
        Constructor<?> constructor = listenerClass.getConstructor(PacketEventsManager.class);
        Object candidate = constructor.newInstance(this);
        Method register = Arrays.stream(manager.getClass().getMethods())
                .filter(m -> m.getName().equals("registerListener"))
                .filter(m -> m.getParameterCount() == 1 && m.getParameterTypes()[0].isInstance(candidate))
                .findFirst().orElse(null);
        if (register == null) {
            throw new NoSuchMethodException("PacketEvents EventManager.registerListener(listener)");
        }
        register.invoke(manager, candidate);
        listener = candidate;
    }

    /** Called by the optional PE listener on its network thread. */
    public boolean isEntityEquipmentHidden(int entityId) {
        return hiddenEntityIds.contains(entityId);
    }

    private synchronized void detachListener() {
        Object currentManager = eventManager;
        Object currentListener = listener;
        listener = null;
        if (currentManager == null || currentListener == null) return;
        try {
            Method unregister = Arrays.stream(currentManager.getClass().getMethods())
                    .filter(m -> m.getName().equals("unregisterListener"))
                    .filter(m -> m.getParameterCount() == 1 && m.getParameterTypes()[0].isInstance(currentListener))
                    .findFirst().orElse(null);
            if (unregister != null) unregister.invoke(currentManager, currentListener);
        } catch (Throwable ignored) {}
    }

    private void refreshViewers(Player target) {
        if (target == null || !target.isOnline() || !target.isValid()) return;
        try {
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (viewer == null || !viewer.isOnline() || viewer == target) continue;
                // hidePlayer(plugin, target) was applied by this manager when
                // the transform began. Removing this plugin's hide reason
                // makes Bukkit resend the entity and its equipment immediately.
                try { viewer.showPlayer(plugin, target); } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private String safeMessage(Throwable throwable) {
        if (throwable == null) return "unknown error";
        Throwable cause = throwable.getCause() == null ? throwable : throwable.getCause();
        String message = cause.getMessage();
        return message == null ? cause.getClass().getSimpleName() : message;
    }
}
