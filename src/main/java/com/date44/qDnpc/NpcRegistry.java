package com.date44.qDnpc;

import com.google.gson.JsonObject;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Loads NPC definitions from separate JSON files and updates saved locations.
 */
public final class NpcRegistry {
    private static final int MAX_SKIN_NAME_LENGTH = 16;

    private final File directory;
    private final Map<String, NpcDefinition> npcs;

    private NpcRegistry(File directory, Map<String, NpcDefinition> npcs) {
        this.directory = directory;
        this.npcs = npcs;
    }

    public static NpcRegistry load(
            File directory,
            EntityType defaultEntityType,
            DialogRegistry dialogs,
            QuestRegistry quests,
            Logger logger) {
        Map<String, NpcDefinition> npcs = new LinkedHashMap<>();
        for (File file : JsonFiles.listJsonFiles(directory)) {
            String id = JsonFiles.baseName(file);
            try {
                NpcDefinition definition = parse(
                        id,
                        JsonFiles.readObject(file),
                        defaultEntityType,
                        dialogs,
                        quests,
                        logger);
                if (npcs.putIfAbsent(id, definition) != null) {
                    logger.warning("Duplicate NPC id '" + id + "' was skipped.");
                }
            } catch (IOException | RuntimeException exception) {
                logger.warning("Could not load NPC '" + file.getName() + "': "
                        + exception.getMessage());
            }
        }
        return new NpcRegistry(directory, npcs);
    }

    private static NpcDefinition parse(
            String id,
            JsonObject root,
            EntityType defaultEntityType,
            DialogRegistry dialogs,
            QuestRegistry quests,
            Logger logger) {
        String context = "npc '" + id + "'";
        LocalizedText name = JsonFiles.localized(
                root, "name", LocalizedText.literal(Text.prettyName(id)), context);
        String dialogId = JsonFiles.requiredString(root, "dialog", context)
                .toLowerCase(Locale.ROOT);
        if (dialogs.find(dialogId).isEmpty()) {
            throw new IllegalArgumentException(context + " references unknown dialog '"
                    + dialogId + "'");
        }

        EntityType entityType = parseEntityType(root, defaultEntityType, context);
        String world = "";
        double x = 0.0;
        double y = 0.0;
        double z = 0.0;
        float yaw = 0.0f;
        float pitch = 0.0f;
        if (root.has("location") && !root.get("location").isJsonNull()) {
            JsonObject location = JsonFiles.requiredObject(root, "location", context);
            String locationContext = context + ".location";
            world = JsonFiles.requiredString(location, "world", locationContext);
            x = JsonFiles.requiredDouble(location, "x", locationContext);
            y = JsonFiles.requiredDouble(location, "y", locationContext);
            z = JsonFiles.requiredDouble(location, "z", locationContext);
            yaw = JsonFiles.floatValue(location, "yaw", 0.0f);
            pitch = JsonFiles.floatValue(location, "pitch", 0.0f);
        }

        Set<String> questIds = new LinkedHashSet<>();
        for (String rawQuestId : JsonFiles.stringList(root, "quests", context)) {
            String questId = rawQuestId.trim().toLowerCase(Locale.ROOT);
            if (questId.isEmpty()) {
                continue;
            }
            if (quests.find(questId).isEmpty()) {
                logger.warning("NPC '" + id + "': unknown quest '" + questId + "' was skipped.");
                continue;
            }
            questIds.add(questId);
        }

        String skin = JsonFiles.string(root, "skin", "").trim();
        if (skin.length() > MAX_SKIN_NAME_LENGTH) {
            throw new IllegalArgumentException(context + ".skin must be 16 characters or less");
        }
        LocalizedText description = JsonFiles.localized(
                root, "description", LocalizedText.empty(), context);
        boolean glow = JsonFiles.booleanValue(root, "glow", false);
        List<NpcInteraction> interactions = NpcInteractionParser.parse(
                root, context, dialogs, quests);

        return new NpcDefinition(
                id,
                name,
                dialogId,
                entityType,
                world,
                x,
                y,
                z,
                yaw,
                pitch,
                List.copyOf(questIds),
                skin,
                description,
                glow,
                interactions);
    }

    private static EntityType parseEntityType(
            JsonObject root,
            EntityType defaultEntityType,
            String context) {
        String rawType = JsonFiles.string(root, "entity-type", "").trim();
        if (rawType.isEmpty()) {
            return defaultEntityType;
        }
        EntityType type;
        try {
            type = EntityType.valueOf(rawType.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(context + ".entity-type has unknown entity '"
                    + rawType + "'");
        }
        if (!PluginSettings.isSupportedNpcType(type)) {
            throw new IllegalArgumentException(context + ".entity-type '" + rawType
                    + "' is not a supported living entity");
        }
        return type;
    }

    /**
     * Saves the location into the NPC JSON file and updates the in-memory definition.
     */
    public boolean saveLocation(String id, Location location) throws IOException {
        NpcDefinition definition = npcs.get(id.toLowerCase(Locale.ROOT));
        if (definition == null) {
            return false;
        }
        File file = new File(directory, definition.id() + ".json");
        if (!file.isFile()) {
            return false;
        }
        JsonObject root = JsonFiles.readObject(file);
        JsonObject serializedLocation = new JsonObject();
        serializedLocation.addProperty("world", location.getWorld().getName());
        serializedLocation.addProperty("x", location.getX());
        serializedLocation.addProperty("y", location.getY());
        serializedLocation.addProperty("z", location.getZ());
        serializedLocation.addProperty("yaw", location.getYaw());
        serializedLocation.addProperty("pitch", location.getPitch());
        root.add("location", serializedLocation);
        JsonFiles.writeObject(file, root);
        npcs.put(definition.id(), definition.withLocation(location));
        return true;
    }

    /**
     * Deletes the NPC JSON file and removes the definition from this registry.
     */
    public boolean delete(String id) throws IOException {
        if (id == null || id.isBlank()) {
            return false;
        }
        String normalizedId = id.toLowerCase(Locale.ROOT);
        NpcDefinition definition = npcs.get(normalizedId);
        if (definition == null) {
            return false;
        }
        File file = new File(directory, definition.id() + ".json");
        if (file.isFile() && !file.delete()) {
            throw new IOException("Could not delete " + file.getAbsolutePath());
        }
        npcs.remove(normalizedId);
        return true;
    }

    public Optional<NpcDefinition> find(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(npcs.get(id.toLowerCase(Locale.ROOT)));
    }

    public Collection<NpcDefinition> all() {
        return Collections.unmodifiableCollection(npcs.values());
    }

    public List<String> ids() {
        return List.copyOf(npcs.keySet());
    }

    public boolean isEmpty() {
        return npcs.isEmpty();
    }
}
