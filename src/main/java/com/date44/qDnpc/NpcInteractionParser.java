package com.date44.qDnpc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parses optional NPC interaction rules and their conditions from JSON.
 */
final class NpcInteractionParser {
    private static final String OPEN_QUEST_BOARD = "OPEN_QUEST_BOARD";
    private static final String START_DIALOG = "START_DIALOG";

    private NpcInteractionParser() {
    }

    static List<NpcInteraction> parse(
            JsonObject root,
            String context,
            DialogRegistry dialogs,
            QuestRegistry quests) {
        if (!root.has("interactions") || root.get("interactions").isJsonNull()) {
            return List.of();
        }
        JsonArray array = JsonFiles.requiredArray(root, "interactions", context);
        List<NpcInteraction> interactions = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            String interactionContext = context + ".interactions[" + index + "]";
            JsonElement element = array.get(index);
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException(interactionContext + " must be an object");
            }
            interactions.add(parseInteraction(
                    element.getAsJsonObject(),
                    interactionContext,
                    dialogs,
                    quests));
        }
        return List.copyOf(interactions);
    }

    private static NpcInteraction parseInteraction(
            JsonObject object,
            String context,
            DialogRegistry dialogs,
            QuestRegistry quests) {
        int priority = JsonFiles.intValue(object, "priority", 0);
        NpcAction action = parseAction(object, context, dialogs);
        List<NpcCondition> conditions = List.of();
        if (object.has("conditions") && !object.get("conditions").isJsonNull()) {
            conditions = parseConditions(
                    object.get("conditions"),
                    context + ".conditions",
                    quests);
        }
        return new NpcInteraction(priority, conditions, action);
    }

    private static NpcAction parseAction(
            JsonObject object,
            String context,
            DialogRegistry dialogs) {
        String type = JsonFiles.requiredString(object, "type", context)
                .toUpperCase(Locale.ROOT);
        return switch (type) {
            case OPEN_QUEST_BOARD -> new NpcAction.OpenQuestBoard();
            case START_DIALOG -> {
                String dialogId = JsonFiles.string(object, "dialog", "")
                        .trim()
                        .toLowerCase(Locale.ROOT);
                if (!dialogId.isEmpty() && dialogs.find(dialogId).isEmpty()) {
                    throw new IllegalArgumentException(context + " references unknown dialog '"
                            + dialogId + "'");
                }
                yield new NpcAction.StartDialog(dialogId);
            }
            default -> throw new IllegalArgumentException(context + ".type '" + type
                    + "' is not supported");
        };
    }

    private static List<NpcCondition> parseConditions(
            JsonElement element,
            String context,
            QuestRegistry quests) {
        if (element.isJsonObject()) {
            return List.of(parseCondition(element.getAsJsonObject(), context, quests));
        }
        if (!element.isJsonArray()) {
            throw new IllegalArgumentException(context + " must be a condition object or an array");
        }
        JsonArray array = element.getAsJsonArray();
        List<NpcCondition> conditions = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            JsonElement entry = array.get(index);
            String conditionContext = context + "[" + index + "]";
            if (!entry.isJsonObject()) {
                throw new IllegalArgumentException(conditionContext + " must be an object");
            }
            conditions.add(parseCondition(entry.getAsJsonObject(), conditionContext, quests));
        }
        return List.copyOf(conditions);
    }

    private static NpcCondition parseCondition(
            JsonObject object,
            String context,
            QuestRegistry quests) {
        String type = JsonFiles.requiredString(object, "type", context)
                .toUpperCase(Locale.ROOT);
        return switch (type) {
            case "QUEST_STATUS" -> parseQuestStatus(object, context, quests);
            case "HAS_AVAILABLE_QUEST" -> new NpcCondition.NpcHasAvailableQuest();
            case "PERMISSION" -> new NpcCondition.Permission(
                    JsonFiles.requiredString(object, "permission", context));
            case "ALL" -> new NpcCondition.All(
                    parseNestedConditions(object, context, quests));
            case "ANY" -> new NpcCondition.Any(
                    parseNestedConditions(object, context, quests));
            case "NOT" -> new NpcCondition.Not(parseCondition(
                    JsonFiles.requiredObject(object, "condition", context),
                    context + ".condition",
                    quests));
            default -> throw new IllegalArgumentException(context + ".type '" + type
                    + "' is not supported");
        };
    }

    private static NpcCondition.QuestStatus parseQuestStatus(
            JsonObject object,
            String context,
            QuestRegistry quests) {
        String questId = JsonFiles.requiredString(object, "quest", context)
                .trim()
                .toLowerCase(Locale.ROOT);
        if (quests.find(questId).isEmpty()) {
            throw new IllegalArgumentException(context + " references unknown quest '"
                    + questId + "'");
        }
        Set<QuestAvailability> statuses = new LinkedHashSet<>();
        if (object.has("statuses") && !object.get("statuses").isJsonNull()) {
            JsonArray array = JsonFiles.requiredArray(object, "statuses", context);
            for (int index = 0; index < array.size(); index++) {
                JsonElement entry = array.get(index);
                if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException(context + ".statuses[" + index
                            + "] must be a string");
                }
                statuses.add(parseAvailability(entry.getAsString(), context + ".statuses[" + index + "]"));
            }
        } else if (object.has("status") && !object.get("status").isJsonNull()) {
            statuses.add(parseAvailability(
                    JsonFiles.requiredString(object, "status", context),
                    context + ".status"));
        } else {
            throw new IllegalArgumentException(context + " requires 'status' or 'statuses'");
        }
        if (statuses.isEmpty()) {
            throw new IllegalArgumentException(context + ".statuses must not be empty");
        }
        return new NpcCondition.QuestStatus(questId, statuses);
    }

    private static QuestAvailability parseAvailability(String rawStatus, String context) {
        try {
            return QuestAvailability.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(context + " has unknown quest status '"
                    + rawStatus + "'");
        }
    }

    private static List<NpcCondition> parseNestedConditions(
            JsonObject object,
            String context,
            QuestRegistry quests) {
        if (!object.has("conditions") || object.get("conditions").isJsonNull()) {
            throw new IllegalArgumentException(context + " requires 'conditions'");
        }
        return parseConditions(object.get("conditions"), context + ".conditions", quests);
    }
}
