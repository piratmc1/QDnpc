package com.date44.qDnpc;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.EntityType;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable NPC definition loaded from a JSON file.
 */
public record NpcDefinition(
        String id,
        LocalizedText name,
        String dialogId,
        EntityType entityType,
        String world,
        double x,
        double y,
        double z,
        float yaw,
        float pitch,
        List<String> quests,
        String skin,
        LocalizedText description,
        boolean glow,
        List<NpcInteraction> interactions) {

    public NpcDefinition {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("NPC id must not be empty");
        }
        Objects.requireNonNull(name, "name");
        if (dialogId == null || dialogId.isBlank()) {
            throw new IllegalArgumentException("NPC dialog id must not be empty");
        }
        if (!PluginSettings.isSupportedNpcType(entityType)) {
            throw new IllegalArgumentException("NPC entity type is not a supported living entity");
        }
        world = world == null ? "" : world;
        Objects.requireNonNull(quests, "quests");
        skin = skin == null ? "" : skin;
        Objects.requireNonNull(description, "description");
        quests = List.copyOf(quests);
        Objects.requireNonNull(interactions, "interactions");
        interactions = List.copyOf(interactions);
    }

    public boolean hasLocation() {
        return world != null && !world.isBlank();
    }

    public Optional<Location> spawnLocation() {
        if (!hasLocation()) {
            return Optional.empty();
        }
        World bukkitWorld = Bukkit.getWorld(world);
        if (bukkitWorld == null) {
            return Optional.empty();
        }
        return Optional.of(new Location(bukkitWorld, x, y, z, yaw, pitch));
    }

    public Optional<String> worldName() {
        return hasLocation() ? Optional.of(world) : Optional.empty();
    }

    public NpcDefinition withLocation(Location location) {
        World bukkitWorld = location.getWorld();
        if (bukkitWorld == null) {
            throw new IllegalArgumentException("NPC location requires a world");
        }
        return new NpcDefinition(
                id,
                name,
                dialogId,
                entityType,
                bukkitWorld.getName(),
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch(),
                quests,
                skin,
                description,
                glow,
                interactions);
    }
}
