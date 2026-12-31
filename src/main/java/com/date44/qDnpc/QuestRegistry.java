package com.date44.qDnpc;

import com.date44.mCore.Reputation;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * Loads quest definitions from separate JSON files in the quests directory.
 */
public final class QuestRegistry {
    private static final int DEFAULT_AMOUNT = 1;

    private final Map<String, QuestDefinition> quests;

    private QuestRegistry(Map<String, QuestDefinition> quests) {
        this.quests = Collections.unmodifiableMap(new LinkedHashMap<>(quests));
    }

    public static QuestRegistry load(
            File directory,
            DialogRegistry dialogs,
            Reputation reputation,
            Logger logger) {
        Map<String, QuestDefinition> quests = new LinkedHashMap<>();
        for (File file : JsonFiles.listJsonFiles(directory)) {
            String id = JsonFiles.baseName(file);
            try {
                QuestDefinition definition = parse(
                        id, JsonFiles.readObject(file), dialogs, reputation);
                if (quests.putIfAbsent(id, definition) != null) {
                    logger.warning("Duplicate quest id '" + id + "' was skipped.");
                }
            } catch (IOException | RuntimeException exception) {
                logger.warning("Could not load quest '" + file.getName() + "': "
                        + exception.getMessage());
            }
        }
        return new QuestRegistry(quests);
    }

    private static QuestDefinition parse(
            String id,
            JsonObject root,
            DialogRegistry dialogs,
            Reputation reputation) {
        String context = "quest '" + id + "'";
        LocalizedText name = JsonFiles.localized(
                root, "name", LocalizedText.literal(Text.prettyName(id)), context);
        String dialogId = JsonFiles.string(root, "dialog", "")
                .trim()
                .toLowerCase(Locale.ROOT);
        if (!dialogId.isEmpty() && dialogs.find(dialogId).isEmpty()) {
            throw new IllegalArgumentException(context + " references unknown dialog '"
                    + dialogId + "'");
        }
        List<LocalizedText> description = JsonFiles.localizedList(
                root, "description", List.of(), context);

        String iconName = JsonFiles.string(root, "icon", "BOOK");
        Material icon = material(iconName, context + ".icon");
        if (!icon.isItem()) {
            throw new IllegalArgumentException(context + ".icon must be an item material");
        }

        List<QuestObjective> objectives = parseObjectives(root, id, context);
        List<QuestReward> rewards = parseRewards(root, context, reputation);
        List<String> prerequisites = parsePrerequisites(root, id, context);
        boolean repeatable = JsonFiles.booleanValue(root, "repeatable", false);
        long cooldownSeconds = JsonFiles.longValue(root, "cooldown-seconds", 0L);

        return new QuestDefinition(
                id,
                name,
                dialogId,
                description,
                icon,
                objectives,
                rewards,
                prerequisites,
                repeatable,
                cooldownSeconds);
    }

    private static List<QuestObjective> parseObjectives(
            JsonObject root,
            String questId,
            String context) {
        JsonArray array = JsonFiles.requiredArray(root, "objectives", context);
        if (array.isEmpty()) {
            throw new IllegalArgumentException(context + ".objectives must not be empty");
        }

        List<QuestObjective> objectives = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            JsonElement element = array.get(index);
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException(context + ".objectives[" + index
                        + "] must be an object");
            }
            objectives.add(parseObjective(
                    element.getAsJsonObject(),
                    context + ".objectives[" + index + "]"));
        }
        if (objectives.isEmpty()) {
            throw new IllegalArgumentException("Quest '" + questId + "' has no objectives");
        }
        return objectives;
    }

    private static QuestObjective parseObjective(JsonObject object, String context) {
        String type = JsonFiles.requiredString(object, "type", context)
                .toUpperCase(Locale.ROOT);
        int amount = JsonFiles.intValue(object, "amount", DEFAULT_AMOUNT);
        return switch (type) {
            case "KILL" -> {
                String rawType = JsonFiles.requiredString(object, "entity", context);
                EntityType entityType = entityType(rawType, context + ".entity");
                LocalizedText label = JsonFiles.localized(
                        object,
                        "label",
                        LocalizedText.literal(Text.prettyName(rawType)),
                        context);
                yield new QuestObjective.Kill(entityType, amount, label);
            }
            case "BREAK_BLOCK" -> {
                String rawMaterial = JsonFiles.requiredString(object, "material", context);
                Material material = material(rawMaterial, context + ".material");
                LocalizedText label = JsonFiles.localized(
                        object,
                        "label",
                        LocalizedText.literal(Text.prettyName(rawMaterial)),
                        context);
                yield new QuestObjective.BreakBlock(material, amount, label);
            }
            case "COLLECT_ITEM" -> {
                String rawMaterial = JsonFiles.requiredString(object, "material", context);
                Material material = material(rawMaterial, context + ".material");
                boolean consume = JsonFiles.booleanValue(object, "consume", true);
                LocalizedText label = JsonFiles.localized(
                        object,
                        "label",
                        LocalizedText.literal(Text.prettyName(rawMaterial)),
                        context);
                yield new QuestObjective.CollectItem(material, amount, consume, label);
            }
            case "TALK_NPC" -> {
                String npcId = JsonFiles.requiredString(object, "npc", context)
                        .toLowerCase(Locale.ROOT);
                LocalizedText label = JsonFiles.localized(
                        object,
                        "label",
                        LocalizedText.literal(Text.prettyName(npcId)),
                        context);
                yield new QuestObjective.TalkNpc(npcId, amount, label);
            }
            default -> throw new IllegalArgumentException(context + ".type '" + type
                    + "' is not supported");
        };
    }

    private static List<QuestReward> parseRewards(
            JsonObject root,
            String context,
            Reputation reputation) {
        if (!root.has("rewards") || root.get("rewards").isJsonNull()) {
            return List.of();
        }
        JsonArray array = JsonFiles.requiredArray(root, "rewards", context);
        List<QuestReward> rewards = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            JsonElement element = array.get(index);
            String rewardContext = context + ".rewards[" + index + "]";
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException(rewardContext + " must be an object");
            }
            rewards.add(parseReward(element.getAsJsonObject(), rewardContext, reputation));
        }
        return rewards;
    }

    private static QuestReward parseReward(
            JsonObject object,
            String context,
            Reputation reputation) {
        String type = JsonFiles.requiredString(object, "type", context)
                .toUpperCase(Locale.ROOT);
        return switch (type) {
            case "EXPERIENCE" -> new QuestReward.Experience(
                    JsonFiles.requiredInt(object, "amount", context));
            case "ITEM" -> new QuestReward.Item(
                    material(JsonFiles.requiredString(object, "material", context),
                            context + ".material"),
                    JsonFiles.intValue(object, "amount", DEFAULT_AMOUNT));
            case "COMMAND" -> new QuestReward.Command(
                    JsonFiles.requiredString(object, "command", context));
            case "REPUTATION" -> {
                String configuredTrack = JsonFiles.string(object, "reputation", "")
                        .trim()
                        .toLowerCase(Locale.ROOT);
                String trackId = configuredTrack.isEmpty()
                        ? reputation.defaultTrack().id()
                        : configuredTrack;
                if (reputation.track(trackId).isEmpty()) {
                    throw new IllegalArgumentException(context
                            + ".reputation references unknown reputation '"
                            + configuredTrack + "'");
                }
                yield new QuestReward.Reputation(
                        trackId,
                        JsonFiles.requiredInt(object, "amount", context));
            }
            default -> throw new IllegalArgumentException(context + ".type '" + type
                    + "' is not supported");
        };
    }

    private static List<String> parsePrerequisites(
            JsonObject root,
            String questId,
            String context) {
        List<String> prerequisites = new ArrayList<>();
        for (String raw : JsonFiles.stringList(root, "prerequisites", context)) {
            String prerequisite = raw.trim().toLowerCase(Locale.ROOT);
            if (prerequisite.isEmpty()) {
                continue;
            }
            if (prerequisite.equals(questId)) {
                throw new IllegalArgumentException(context + " cannot require itself");
            }
            if (!prerequisites.contains(prerequisite)) {
                prerequisites.add(prerequisite);
            }
        }
        return prerequisites;
    }

    private static Material material(String rawValue, String context) {
        Material material = Material.matchMaterial(rawValue);
        if (material == null || material.isAir()) {
            throw new IllegalArgumentException(context + " has unknown material '" + rawValue + "'");
        }
        return material;
    }

    private static EntityType entityType(String rawValue, String context) {
        EntityType type;
        try {
            type = EntityType.valueOf(rawValue.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(context + " has unknown entity type '" + rawValue + "'");
        }
        if (!type.isAlive()) {
            throw new IllegalArgumentException(context + " must be a living entity type");
        }
        return type;
    }

    public Optional<QuestDefinition> find(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(quests.get(id.toLowerCase(Locale.ROOT)));
    }

    public Iterable<QuestDefinition> all() {
        return quests.values();
    }

    public List<String> ids() {
        return List.copyOf(quests.keySet());
    }

    public boolean isEmpty() {
        return quests.isEmpty();
    }
}
