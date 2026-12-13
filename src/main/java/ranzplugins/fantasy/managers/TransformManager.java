package ranzplugins.fantasy.managers;

import ranzplugins.fantasy.Main;
import com.cryptomorin.xseries.XMaterial;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks active Transform disguises. Supports three disguise kinds:
 * <ul>
 *   <li>{@link FormKind#MOB} — AI-disabled {@code LivingEntity} synced to the player.</li>
 *   <li>{@link FormKind#BLOCK} — {@code BlockDisplay} scaled to player size.</li>
 *   <li>{@link FormKind#ITEM} — {@code ItemDisplay} showing a dropped-item look.</li>
 * </ul>
 *
 * <p>When PacketEvents is available (see {@link PacketEventsManager}), the
 * player's worn armor and hand equipment are also hidden via packet-level
 * suppression so other players see only the disguise — without mutating the
 * real Bukkit inventory (no dupe, no desync).
 */
public class TransformManager {

  public enum FormKind { MOB, BLOCK, ITEM }

  public static final class ActiveForm {
    public final FormKind kind;
    public final String formId;
    public final Entity display;
    public final BukkitTask syncTask;
    public final long endsAt;
    public final int durationTicks;

    public ActiveForm(FormKind kind, String formId, Entity display, BukkitTask syncTask, long endsAt, int durationTicks) {
      this.kind = kind;
      this.formId = formId;
      this.display = display;
      this.syncTask = syncTask;
      this.endsAt = endsAt;
      this.durationTicks = durationTicks;
    }
  }

  /** A captured target form (set via sneak+right-click on a Mob/Block/Item entity). */
  public static final class CapturedForm {
    public final FormKind kind;
    public final String formId;
    public CapturedForm(FormKind kind, String formId) {
      this.kind = kind;
      this.formId = formId;
    }
  }

  private final Main plugin;
  private final ConcurrentHashMap<UUID, ActiveForm> active = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<UUID, Integer> formIndexMob = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<UUID, Integer> formIndexBlock = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<UUID, CapturedForm> captured = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<UUID, BukkitTask> expiryTasks = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<UUID, PotionEffect> previousInvisibility = new ConcurrentHashMap<>();
  private final java.util.Set<UUID> invisibilityApplied = ConcurrentHashMap.newKeySet();
  private final ConcurrentHashMap<UUID, SavedEquipment> fallbackEquipment = new ConcurrentHashMap<>();

  private static final class SavedEquipment {
    private final ItemStack helmet;
    private final ItemStack chestplate;
    private final ItemStack leggings;
    private final ItemStack boots;
    private final ItemStack mainHand;
    private final ItemStack offHand;

    private SavedEquipment(PlayerInventory inventory) {
      helmet = copy(inventory.getHelmet());
      chestplate = copy(inventory.getChestplate());
      leggings = copy(inventory.getLeggings());
      boots = copy(inventory.getBoots());
      mainHand = copy(inventory.getItemInMainHand());
      offHand = copy(inventory.getItemInOffHand());
    }

    private static ItemStack copy(ItemStack item) { return item == null ? null : item.clone(); }

    private void restore(PlayerInventory inventory) {
      inventory.setHelmet(copy(helmet));
      inventory.setChestplate(copy(chestplate));
      inventory.setLeggings(copy(leggings));
      inventory.setBoots(copy(boots));
      inventory.setItemInMainHand(copy(mainHand));
      inventory.setItemInOffHand(copy(offHand));
    }
  }

  private final String[] defaultMobs = {"SHEEP", "PIG", "CREEPER", "ZOMBIE"};
  private final String[] defaultBlocks = {"OAK_LOG", "STONE", "HAY_BLOCK", "CRAFTING_TABLE"};
  private final String[] defaultItems = {"DIAMOND", "IRON_INGOT", "GOLDEN_APPLE", "ENDER_PEARL"};

  public TransformManager(Main plugin) {
    this.plugin = plugin;
  }

  public String[] getMobForms() {
    var list = plugin.cfg().getStringList("skills.transform.mob-forms");
    if (list == null || list.isEmpty()) return defaultMobs;
    return list.toArray(new String[0]);
  }

  public String[] getBlockForms() {
    var list = plugin.cfg().getStringList("skills.transform.block-forms");
    if (list == null || list.isEmpty()) return defaultBlocks;
    return list.toArray(new String[0]);
  }

  public String[] getItemForms() {
    var list = plugin.cfg().getStringList("skills.transform.item-forms");
    if (list == null || list.isEmpty()) return defaultItems;
    return list.toArray(new String[0]);
  }

  public String cycleMobForm(Player p) {
    String[] forms = getMobForms();
    int idx = formIndexMob.getOrDefault(p.getUniqueId(), 0);
    idx = (idx + 1) % forms.length;
    formIndexMob.put(p.getUniqueId(), idx);
    return forms[idx];
  }

  public String cycleBlockForm(Player p) {
    String[] forms = getBlockForms();
    int idx = formIndexBlock.getOrDefault(p.getUniqueId(), 0);
    idx = (idx + 1) % forms.length;
    formIndexBlock.put(p.getUniqueId(), idx);
    return forms[idx];
  }

  public String currentMobForm(Player p) {
    String[] forms = getMobForms();
    int idx = formIndexMob.getOrDefault(p.getUniqueId(), 0);
    return forms[idx % forms.length];
  }

  public String currentBlockForm(Player p) {
    String[] forms = getBlockForms();
    int idx = formIndexBlock.getOrDefault(p.getUniqueId(), 0);
    return forms[idx % forms.length];
  }

  public int formIndexMobRaw(Player p) { return formIndexMob.getOrDefault(p.getUniqueId(), 0); }
  public int formIndexBlockRaw(Player p) { return formIndexBlock.getOrDefault(p.getUniqueId(), 0); }

  // ---- Target capture (right-click a Mob/Block/Item) ----

  public void captureTarget(Player p, Entity target) {
    if (p == null || !p.isOnline() || target == null || !target.isValid() || target.isDead()) return;
    if (target instanceof Player) return;
    if (target.getWorld() != p.getWorld()) return;
    try {
      FormKind kind;
      String formId;
      if (target instanceof LivingEntity && !(target instanceof Player)) {
        kind = FormKind.MOB;
        formId = target.getType().name();
      } else if (target instanceof org.bukkit.entity.Item item) {
        kind = FormKind.ITEM;
        ItemStack stack = item.getItemStack();
        formId = stack == null ? "DIAMOND" : stack.getType().name();
      } else {
        // Right-clicked a block? Then target is null in PlayerInteractEntityEvent;
        // this branch handles entity-clicks on item frames, boats, etc. by
        // falling back to a block form derived from the entity type name.
        kind = FormKind.BLOCK;
        formId = "STONE";
      }
      captured.put(p.getUniqueId(), new CapturedForm(kind, formId));
      plugin.getEffectManager().sendActionBar(p, "§dCaptured target form: §e" + formId + "§d (" + kind.name() + ")");
    } catch (Throwable ignored) {}
  }

  public void captureBlock(Player p, Material material) {
    if (p == null || !p.isOnline() || material == null || material.isAir()) return;
    captured.put(p.getUniqueId(), new CapturedForm(FormKind.BLOCK, material.name()));
    plugin.getEffectManager().sendActionBar(p,
        "§dCaptured target form: §e" + material.name() + "§d (BLOCK)");
  }

  /** Stores the expiry task so early interruption can cancel it immediately. */
  public void registerExpiryTask(Player player, BukkitTask task) {
    if (player == null || task == null) return;
    UUID id = player.getUniqueId();
    BukkitTask old = expiryTasks.put(id, task);
    if (old != null && old != task) {
      try { old.cancel(); } catch (IllegalStateException ignored) {}
      try { plugin.getTaskManager().cancel(old); } catch (Throwable ignored) {}
    }
    plugin.getTaskManager().registerPlayerMatchTask(player, task);
  }

  public CapturedForm getCaptured(Player p) {
    return p == null ? null : captured.get(p.getUniqueId());
  }

  public FormKind getCapturedKind(Player p) {
    CapturedForm c = getCaptured(p);
    return c == null ? null : c.kind;
  }

  public String getCapturedForm(Player p) {
    CapturedForm c = getCaptured(p);
    return c == null ? null : c.formId;
  }

  public void clearCaptured(Player p) {
    if (p != null) captured.remove(p.getUniqueId());
  }

  public boolean isTransformed(Player p) {
    return p != null && active.containsKey(p.getUniqueId());
  }

  public ActiveForm getActive(Player p) {
    return p == null ? null : active.get(p.getUniqueId());
  }

  // ---- Armor hiding via PacketEvents ----

  private void hidePlayerArmor(Player p, int durationTicks) {
    if (p == null || !p.isOnline()) return;
    try {
      PacketEventsManager packetManager = plugin.getPacketEventsManager();
      if (packetManager != null && packetManager.hideEquipment(p)) return;
    } catch (Throwable ignored) {}

    // Fallback when PacketEvents is unavailable: snapshot and temporarily
    // clear worn/held equipment. The snapshot is restored on every exit path.
    try {
      PlayerInventory inventory = p.getInventory();
      fallbackEquipment.putIfAbsent(p.getUniqueId(), new SavedEquipment(inventory));
      inventory.setHelmet(null);
      inventory.setChestplate(null);
      inventory.setLeggings(null);
      inventory.setBoots(null);
      inventory.setItemInMainHand(null);
      inventory.setItemInOffHand(null);
      p.updateInventory();
    } catch (Throwable t) {
      plugin.getLogger().warning("Could not apply transform equipment fallback: " + t.getMessage());
    }
  }

  private void showPlayerArmor(Player p) {
    if (p == null) return;
    try {
      PacketEventsManager packetManager = plugin.getPacketEventsManager();
      if (packetManager != null) packetManager.showEquipment(p);
    } catch (Throwable ignored) {}

    SavedEquipment saved = fallbackEquipment.remove(p.getUniqueId());
    if (saved != null) {
      try {
        saved.restore(p.getInventory());
        p.updateInventory();
      } catch (Throwable t) {
        plugin.getLogger().warning("Could not restore transform equipment fallback: " + t.getMessage());
      }
    }
  }

  // ---- Transform start methods ----

  public void startMobTransform(Player p, String formId, int durationTicks) {
    if (p == null || !p.isOnline() || !p.isValid() || p.getWorld() == null) return;
    endTransform(p);
    durationTicks = Math.max(1, Math.min(12000, durationTicks));
    int safeDuration = durationTicks;
    EntityType type;
    try { type = EntityType.valueOf(formId); }
    catch (Throwable ignored) { type = EntityType.SHEEP; }
    Location loc = p.getLocation();
    LivingEntity mob;
    try {
      Entity spawned = p.getWorld().spawnEntity(loc, type);
      if (spawned instanceof LivingEntity living && !(spawned instanceof Player)) {
        mob = living;
      } else {
        try { spawned.remove(); } catch (Throwable ignored) {}
        mob = (LivingEntity) p.getWorld().spawnEntity(loc, EntityType.SHEEP);
      }
    } catch (Throwable t) {
      try { mob = (LivingEntity) p.getWorld().spawnEntity(loc, EntityType.SHEEP); }
      catch (Throwable failure) { plugin.getLogger().warning("Could not spawn transform mob: " + failure.getMessage()); return; }
    }
    try {
      mob.setAI(false);
      mob.setInvulnerable(true);
      mob.setSilent(true);
      mob.setGravity(false);
      mob.setCollidable(false);
      mob.setInvisible(false);
    } catch (Throwable ignored) {}
    hidePlayer(p, durationTicks);
    hidePlayerArmor(p, durationTicks);

    final LivingEntity finalMob = mob;
    BukkitTask sync = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
      if (!p.isOnline() || !p.isValid() || finalMob.isDead() || !finalMob.isValid()) {
        endTransform(p);
        return;
      }
      try { finalMob.teleport(p.getLocation()); } catch (Throwable ignored) {}
    }, 1L, 1L);
    plugin.getTaskManager().registerPlayerMatchTask(p, sync);

    ActiveForm af = new ActiveForm(FormKind.MOB, formId, mob, sync,
        System.currentTimeMillis() + durationTicks * 50L, durationTicks);
    active.put(p.getUniqueId(), af);
  }

  public void startBlockTransform(Player p, String formId, int durationTicks) {
    if (p == null || !p.isOnline() || !p.isValid() || p.getWorld() == null) return;
    durationTicks = Math.max(1, Math.min(12000, durationTicks));
    endTransform(p);
    XMaterial xm = XMaterial.matchXMaterial(formId).orElse(null);
    Material mat = xm == null ? null : xm.parseMaterial();
    if (mat == null) mat = Material.STONE;
    Location loc = p.getLocation();
    BlockDisplay display;
    try { display = (BlockDisplay) p.getWorld().spawnEntity(loc, EntityType.BLOCK_DISPLAY); }
    catch (Throwable t) { return; }
    try { display.setBlock(mat.createBlockData()); } catch (Throwable ignored) {}
    try {
      display.setInvulnerable(true);
      display.setGravity(false);
      display.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
    } catch (Throwable ignored) {}
    try {
      Transformation tf = new Transformation(
          new org.joml.Vector3f(-0.3f, 0f, -0.3f),
          new org.joml.Quaternionf(),
          new org.joml.Vector3f(0.6f, 1.8f, 0.6f),
          new org.joml.Quaternionf()
      );
      display.setTransformation(tf);
    } catch (Throwable ignored) {}
    hidePlayer(p, durationTicks);
    hidePlayerArmor(p, durationTicks);

    final BlockDisplay finalDisplay = display;
    BukkitTask sync = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
      if (!p.isOnline() || !p.isValid() || finalDisplay.isDead() || !finalDisplay.isValid()) {
        endTransform(p);
        return;
      }
      try {
        Location l = p.getLocation();
        Location dl = finalDisplay.getLocation();
        dl.setYaw(l.getYaw());
        dl.setPitch(l.getPitch());
        finalDisplay.teleport(dl);
      } catch (Throwable ignored) {}
    }, 1L, 1L);
    plugin.getTaskManager().registerPlayerMatchTask(p, sync);

    ActiveForm af = new ActiveForm(FormKind.BLOCK, formId, display, sync,
        System.currentTimeMillis() + durationTicks * 50L, durationTicks);
    active.put(p.getUniqueId(), af);
  }

  public void startItemTransform(Player p, String formId, int durationTicks) {
    if (p == null || !p.isOnline() || !p.isValid() || p.getWorld() == null) return;
    durationTicks = Math.max(1, Math.min(12000, durationTicks));
    endTransform(p);
    XMaterial xm = XMaterial.matchXMaterial(formId).orElse(XMaterial.DIAMOND);
    ItemStack stack = xm.parseItem();
    if (stack == null) stack = new ItemStack(Material.DIAMOND);
    Location loc = p.getLocation();
    ItemDisplay display;
    try { display = (ItemDisplay) p.getWorld().spawnEntity(loc, EntityType.ITEM_DISPLAY); }
    catch (Throwable t) { return; }
    try {
      display.setItemStack(stack);
      display.setInvulnerable(true);
      display.setGravity(false);
      display.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
      Transformation tf = new Transformation(
          new org.joml.Vector3f(-0.3f, 0f, -0.3f),
          new org.joml.Quaternionf(),
          new org.joml.Vector3f(0.8f, 0.8f, 0.8f),
          new org.joml.Quaternionf()
      );
      display.setTransformation(tf);
    } catch (Throwable ignored) {}
    hidePlayer(p, durationTicks);
    hidePlayerArmor(p, durationTicks);

    final ItemDisplay finalDisplay = display;
    BukkitTask sync = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
      if (!p.isOnline() || !p.isValid() || finalDisplay.isDead() || !finalDisplay.isValid()) {
        endTransform(p);
        return;
      }
      try {
        Location l = p.getLocation();
        Location dl = finalDisplay.getLocation();
        dl.setYaw(l.getYaw());
        dl.setPitch(l.getPitch());
        finalDisplay.teleport(dl);
      } catch (Throwable ignored) {}
    }, 1L, 1L);
    plugin.getTaskManager().registerPlayerMatchTask(p, sync);

    ActiveForm af = new ActiveForm(FormKind.ITEM, formId, display, sync,
        System.currentTimeMillis() + durationTicks * 50L, durationTicks);
    active.put(p.getUniqueId(), af);
  }

  private void hidePlayer(Player p, int durationTicks) {
    try {
      PotionEffect old = p.getPotionEffect(PotionEffectType.INVISIBILITY);
      if (old != null) previousInvisibility.putIfAbsent(p.getUniqueId(), old);
      p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY,
          Math.max(1, durationTicks + 20), 0, false, false));
      invisibilityApplied.add(p.getUniqueId());
    } catch (Throwable ignored) {}
  }

  public void endTransform(Player p) {
    if (p == null) return;
    UUID id = p.getUniqueId();
    BukkitTask expiry = expiryTasks.remove(id);
    if (expiry != null) {
      try { expiry.cancel(); } catch (IllegalStateException ignored) {}
      try { plugin.getTaskManager().cancel(expiry); } catch (Throwable ignored) {}
    }
    ActiveForm af = active.remove(id);
    if (af != null) {
      if (af.display != null && af.display.isValid()) {
        try { af.display.remove(); } catch (Throwable ignored) {}
      }
      if (af.syncTask != null) {
        try { af.syncTask.cancel(); } catch (IllegalStateException ignored) {}
        try { plugin.getTaskManager().cancel(af.syncTask); } catch (Throwable ignored) {}
      }
    }
    // A scheduler/entity creation failure can interrupt Transform after
    // invisibility/equipment were changed but before ActiveForm is recorded.
    // Restore those partial states as well.
    PotionEffect previous = previousInvisibility.remove(id);
    boolean appliedInvisibility = invisibilityApplied.remove(id);
    if (af != null || previous != null || appliedInvisibility) {
      try { p.removePotionEffect(PotionEffectType.INVISIBILITY); } catch (Throwable ignored) {}
      if (previous != null && p.isOnline()) {
        try { p.addPotionEffect(previous); } catch (Throwable ignored) {}
      }
    }
    if (af != null) {
      try { p.updateInventory(); } catch (Throwable ignored) {}
    }
    showPlayerArmor(p);
  }

  public void cleanup(Player p) {
    if (p == null) return;
    endTransform(p);
    captured.remove(p.getUniqueId());
    formIndexMob.remove(p.getUniqueId());
    formIndexBlock.remove(p.getUniqueId());
  }

  public void cleanupAll() {
    java.util.Set<UUID> cleanupIds = new java.util.HashSet<>();
    cleanupIds.addAll(active.keySet());
    cleanupIds.addAll(fallbackEquipment.keySet());
    cleanupIds.addAll(previousInvisibility.keySet());
    cleanupIds.addAll(invisibilityApplied);
    cleanupIds.addAll(expiryTasks.keySet());
    for (UUID id : cleanupIds) {
      Player p = plugin.getServer().getPlayer(id);
      if (p != null) {
        endTransform(p);
      } else {
        ActiveForm form = active.remove(id);
        if (form != null && form.display != null && form.display.isValid()) {
          try { form.display.remove(); } catch (Throwable ignored) {}
        }
        if (form != null && form.syncTask != null) {
          try { form.syncTask.cancel(); } catch (Throwable ignored) {}
          try { plugin.getTaskManager().cancel(form.syncTask); } catch (Throwable ignored) {}
        }
        BukkitTask expiry = expiryTasks.remove(id);
        if (expiry != null) {
          try { expiry.cancel(); } catch (Throwable ignored) {}
          try { plugin.getTaskManager().cancel(expiry); } catch (Throwable ignored) {}
        }
      }
    }
    for (BukkitTask task : expiryTasks.values()) {
      try { task.cancel(); } catch (Throwable ignored) {}
      try { plugin.getTaskManager().cancel(task); } catch (Throwable ignored) {}
    }
    expiryTasks.clear();
    previousInvisibility.clear();
    invisibilityApplied.clear();
    fallbackEquipment.clear();
    active.clear();
    captured.clear();
    formIndexMob.clear();
    formIndexBlock.clear();
  }
}
