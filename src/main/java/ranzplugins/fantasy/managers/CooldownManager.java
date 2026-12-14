package ranzplugins.fantasy.managers;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import ranzplugins.fantasy.skills.SkillType;

/** Kept across relogs; cleared when a match starts or ends. */
public final class CooldownManager {
    private final Map<UUID, Map<SkillType, Long>> expiries = new HashMap<>();

    public long remainingMillis(UUID id, SkillType type) {
        Map<SkillType, Long> map = expiries.get(id);
        Long end = map == null ? null : map.get(type);
        return end == null ? 0 : Math.max(0, end - System.currentTimeMillis());
    }

    public void start(UUID id, SkillType type, double seconds) {
        if (seconds <= 0) return;
        expiries.computeIfAbsent(id, key -> new EnumMap<>(SkillType.class))
                .put(type, System.currentTimeMillis() + (long) (seconds * 1000));
    }

    public void clear(UUID id) {
        expiries.remove(id);
    }

    public void clearAll() {
        expiries.clear();
    }
}
