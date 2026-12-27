package com.date44.qDnpc;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.logging.Level;

/**
 * Spawns, configures, reconciles and removes NPC entities tagged through
 * their persistent data container.
 */
public final class NpcManager {
    private final QDnpc plugin;
    private final NamespacedKey npcKey;

    public NpcManager(QDnpc plugin) {
        this.plugin = plugin;
        this.npcKey = new NamespacedKey(plugin, "npc_id");
    }

    public NamespacedKey npcKey() {
        return npcKey;
    }

    public Optional<String> npcId(Entity entity) {
        if (entity == null) {
            return Optional.empty();
        }
        String id = entity.getPersistentDataContainer().get(npcKey, PersistentDataType.STRING);
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(id.toLowerCase(Locale.ROOT));
    }

    public boolean isNpc(Entity entity) {
        return npcId(entity).isPresent();
    }

    /**
     * Removes any existing entities for the NPC and spawns a fresh one at the
     * given location.
     */
    public Optional<LivingEntity> spawn(NpcDefinition definition, Location location) {
        if (definition == null || location == null || location.getWorld() == null) {
            return Optional.empty();
        }
        removeNpcEntities(definition.id());
        return spawnEntity(definition, location);
    }

    private Optional<LivingEntity> spawnEntity(NpcDefinition definition, Location location) {
        World world = location.getWorld();
        if (world == null) {
            return Optional.empty();
        }
        EntityType entityType = definition.entityType();
        Class<? extends Entity> rawClass = entityType.getEntityClass();
        if (rawClass == null || !LivingEntity.class.isAssignableFrom(rawClass)) {
            plugin.getLogger().warning("NPC '" + definition.id()
                    + "' has an unsupported entity type " + entityType + ".");
            return Optional.empty();
        }
        @SuppressWarnings("unchecked")
        Class<? extends LivingEntity> entityClass = (Class<? extends LivingEntity>) rawClass;
        try {
            LivingEntity entity = world.spawn(
                    location,
                    entityClass,
                    CreatureSpawnEvent.SpawnReason.CUSTOM,
                    false,
                    spawned -> configure(spawned, definition));
            if (entity == null) {
                return Optional.empty();
            }
            if (!isNpc(entity)) {
                configure(entity, definition);
            }
            return Optional.of(entity);
        } catch (RuntimeException exception) {
            plugin.getLogger().log(
                    Level.WARNING,
                    "Could not spawn NPC '" + definition.id() + "' at " + formatLocation(location),
                    exception);
            return Optional.empty();
        }
    }

    private void configure(LivingEntity entity, NpcDefinition definition) {
        String language = plugin.localization().defaultLanguage();
        entity.customName(Text.component(
                definition.name().resolve(plugin.localization(), language)));
        entity.setCustomNameVisible(true);
        entity.setPersistent(true);
        entity.setInvulnerable(true);
        entity.setSilent(true);
        entity.setGravity(false);
        entity.setCollidable(false);
        entity.setGlowing(definition.glow());

        if (entity instanceof Mannequin mannequin) {
            mannequin.setImmovable(true);
            if (!definition.skin().isBlank()) {
                try {
                    mannequin.setProfile(ResolvableProfile.resolvableProfile()
                            .name(definition.skin())
                            .build());
                } catch (RuntimeException exception) {
                    plugin.getLogger().log(
                            Level.WARNING,
                            "Could not apply skin '" + definition.skin()
                                    + "' to NPC '" + definition.id() + "'",
                            exception);
                }
            }
            if (!definition.description().isEmpty()) {
                mannequin.setDescription(Text.component(
                        definition.description().resolve(plugin.localization(), language)));
            }
        } else {
            entity.setAI(false);
            if (entity instanceof Mob mob) {
                mob.setAware(false);
                mob.setPersistenceRequired(true);
            }
        }

        entity.getPersistentDataContainer().set(npcKey, PersistentDataType.STRING, definition.id());
    }

    /**
     * Reconciles all NPC entities with the loaded definitions on startup and
     * reload.
     */
    public void syncAll() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : new ArrayList<>(world.getEntities())) {
                if (!isNpc(entity)) {
                    continue;
                }
                String id = npcId(entity).orElse(null);
                NpcDefinition definition = id == null ? null : plugin.npcs().find(id).orElse(null);
                if (definition == null
                        || entity.getType() != definition.entityType()
                        || entity.isDead()
                        || !entity.isValid()) {
                    entity.remove();
                }
            }
        }
        for (NpcDefinition definition : plugin.npcs().all()) {
            reconcileDefinition(definition);
        }
    }

    /**
     * Keeps one valid entity for the definition, removes duplicates or stale
     * entities and restores the NPC when auto-spawning is enabled.
     */
    public void reconcileDefinition(NpcDefinition definition) {
        if (definition == null) {
            return;
        }
        List<LivingEntity> valid = new ArrayList<>();
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : new ArrayList<>(world.getEntities())) {
                if (!npcId(entity).map(definition.id()::equals).orElse(false)) {
                    continue;
                }
                if (!(entity instanceof LivingEntity living)
                        || living.isDead()
                        || !living.isValid()
                        || living.getType() != definition.entityType()) {
                    entity.remove();
                    continue;
                }
                valid.add(living);
            }
        }
        for (int index = 1; index < valid.size(); index++) {
            valid.get(index).remove();
        }
        if (valid.isEmpty() && plugin.settings().autoSpawnNpcs()) {
            spawnAtConfiguredLocation(definition);
        }
    }

    private void spawnAtConfiguredLocation(NpcDefinition definition) {
        Optional<Location> location = definition.spawnLocation();
        if (location.isEmpty()) {
            return;
        }
        Location spawnLocation = location.get();
        World world = spawnLocation.getWorld();
        if (world == null
                || !world.isChunkLoaded(spawnLocation.getBlockX() >> 4, spawnLocation.getBlockZ() >> 4)) {
            return;
        }
        spawnEntity(definition, spawnLocation);
    }

    public int removeNpcEntities(String npcId) {
        if (npcId == null || npcId.isBlank()) {
            return 0;
        }
        String normalized = npcId.toLowerCase(Locale.ROOT);
        int removed = 0;
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : new ArrayList<>(world.getEntities())) {
                if (npcId(entity).map(normalized::equals).orElse(false)) {
                    entity.remove();
                    removed++;
                }
            }
        }
        return removed;
    }

    public static String formatLocation(Location location) {
        if (location == null || location.getWorld() == null) {
            return "-";
        }
        return location.getWorld().getName()
                + ", "
                + String.format(Locale.ROOT, "%.1f", location.getX())
                + ", "
                + String.format(Locale.ROOT, "%.1f", location.getY())
                + ", "
                + String.format(Locale.ROOT, "%.1f", location.getZ());
    }
}
