package ranzplugins.fantasy.skills;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import ranzplugins.fantasy.Main;
import ranzplugins.fantasy.managers.TransformManager;
import ranzplugins.fantasy.managers.TransformManager.Form;
import ranzplugins.fantasy.managers.TransformManager.FormKind;

/**
 * Copies whatever the caster looks at (mob, dropped item or block). Looking at nothing uses the
 * last form, which sneak + right-click cycles through.
 */
public final class TransformSkill extends Skill {
    private final Map<UUID, Form> selected = new HashMap<>();
    private final Map<UUID, Integer> cycle = new HashMap<>();

    public TransformSkill(Main plugin) {
        super(plugin, SkillType.TRANSFORM);
    }

    public void cycleForm(Player player) {
        List<Form> forms = fallbackForms();
        int index = (cycle.getOrDefault(player.getUniqueId(), -1) + 1) % forms.size();
        cycle.put(player.getUniqueId(), index);
        Form form = forms.get(index);
        selected.put(player.getUniqueId(), form);
        plugin.getActionBarManager().notice(player, "&dNext form: &e" + form.id() + " &7(" + form.kind() + ")");
    }

    /** Remembers an entity the player right-clicked. */
    public void capture(Player player, Entity entity) {
        Form form = formOf(entity);
        if (form != null) selected.put(player.getUniqueId(), form);
    }

    private Form formOf(Entity entity) {
        if (entity instanceof Item item) return new Form(FormKind.ITEM, item.getItemStack().getType().name());
        if (entity instanceof Mob && TransformManager.isUsableMob(entity.getType())
                && !entity.getScoreboardTags().contains(TransformManager.DISGUISE_TAG)) {
            return new Form(FormKind.MOB, entity.getType().name());
        }
        return null;
    }

    private Form lookedAt(Player player) {
        Location eye = player.getEyeLocation();
        // Dropped items cannot be right-clicked, so they are found with a ray trace.
        RayTraceResult hit = player.getWorld().rayTrace(eye, eye.getDirection(), 5, FluidCollisionMode.NEVER,
                true, 0.4, entity -> formOf(entity) != null);
        if (hit == null) return null;
        if (hit.getHitEntity() != null) return formOf(hit.getHitEntity());
        return hit.getHitBlock() == null ? null : new Form(FormKind.BLOCK, hit.getHitBlock().getType().name());
    }

    private List<Form> fallbackForms() {
        List<Form> forms = new ArrayList<>();
        add(forms, FormKind.MOB, "mob-forms");
        add(forms, FormKind.BLOCK, "block-forms");
        add(forms, FormKind.ITEM, "item-forms");
        if (forms.isEmpty()) forms.add(new Form(FormKind.MOB, "SHEEP"));
        return forms;
    }

    private void add(List<Form> forms, FormKind kind, String key) {
        plugin.getConfig().getStringList("skills.transform." + key)
                .forEach(id -> forms.add(new Form(kind, id)));
    }

    @Override
    public void cast(Player caster) {
        Form form = lookedAt(caster);
        if (form == null) form = selected.getOrDefault(caster.getUniqueId(), fallbackForms().get(0));
        selected.put(caster.getUniqueId(), form);
        int duration = Math.max(20, whole("duration-ticks", 300));

        Location at = caster.getLocation();
        sound("start-sound", "BLOCK_PORTAL_TRIGGER", at);
        fx().spiral(at, str("helix-particle", "PORTAL"), whole("helix-particle-count", 60));
        fx().spawnParticle(at.clone().add(0, 1, 0), str("enchant-particle", "ENCHANT"),
                whole("enchant-particle-count", 40), 0.6, 0.1);
        fx().spawnParticle(at, str("cloud-particle", "CLOUD"), whole("cloud-particle-count", 20), 0.4, 0.02);

        plugin.getTransformManager().start(caster, form, duration);
        plugin.getActionBarManager().notice(caster, "&dTransformed into &e" + form.id());
    }
}
