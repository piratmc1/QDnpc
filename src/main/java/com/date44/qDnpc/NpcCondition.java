package com.date44.qDnpc;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Condition that controls whether an NPC interaction rule applies to a player.
 * New condition types extend this sealed hierarchy and the parser without
 * changing interaction resolution.
 */
public sealed interface NpcCondition permits
        NpcCondition.QuestStatus,
        NpcCondition.NpcHasAvailableQuest,
        NpcCondition.Permission,
        NpcCondition.All,
        NpcCondition.Any,
        NpcCondition.Not {

    boolean matches(NpcInteractionContext context);

    record QuestStatus(String questId, Set<QuestAvailability> statuses) implements NpcCondition {
        public QuestStatus {
            if (questId == null || questId.isBlank()) {
                throw new IllegalArgumentException("Quest status condition requires a quest id");
            }
            questId = questId.trim().toLowerCase(java.util.Locale.ROOT);
            Objects.requireNonNull(statuses, "statuses");
            if (statuses.isEmpty()) {
                throw new IllegalArgumentException(
                        "Quest status condition requires at least one status");
            }
            statuses = Set.copyOf(statuses);
        }

        @Override
        public boolean matches(NpcInteractionContext context) {
            return statuses.contains(context.questAvailability(questId));
        }
    }

    record NpcHasAvailableQuest() implements NpcCondition {
        @Override
        public boolean matches(NpcInteractionContext context) {
            return context.npcHasAvailableQuest();
        }
    }

    record Permission(String permission) implements NpcCondition {
        public Permission {
            if (permission == null || permission.isBlank()) {
                throw new IllegalArgumentException("Permission condition requires a permission node");
            }
            permission = permission.trim();
        }

        @Override
        public boolean matches(NpcInteractionContext context) {
            return context.player().hasPermission(permission);
        }
    }

    record All(List<NpcCondition> conditions) implements NpcCondition {
        public All {
            conditions = requireConditions(conditions, "ALL");
        }

        @Override
        public boolean matches(NpcInteractionContext context) {
            for (NpcCondition condition : conditions) {
                if (!condition.matches(context)) {
                    return false;
                }
            }
            return true;
        }
    }

    record Any(List<NpcCondition> conditions) implements NpcCondition {
        public Any {
            conditions = requireConditions(conditions, "ANY");
        }

        @Override
        public boolean matches(NpcInteractionContext context) {
            for (NpcCondition condition : conditions) {
                if (condition.matches(context)) {
                    return true;
                }
            }
            return false;
        }
    }

    record Not(NpcCondition condition) implements NpcCondition {
        public Not {
            Objects.requireNonNull(condition, "condition");
        }

        @Override
        public boolean matches(NpcInteractionContext context) {
            return !condition.matches(context);
        }
    }

    private static List<NpcCondition> requireConditions(
            List<NpcCondition> conditions,
            String type) {
        Objects.requireNonNull(conditions, "conditions");
        if (conditions.isEmpty()) {
            throw new IllegalArgumentException(
                    type + " condition requires at least one nested condition");
        }
        return List.copyOf(conditions);
    }
}
