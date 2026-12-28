package com.date44.qDnpc;

import java.util.List;
import java.util.Objects;

/**
 * One conditional NPC interaction rule. Higher priority rules are evaluated
 * first; equal priorities keep the declaration order from the NPC JSON file.
 */
public record NpcInteraction(
        int priority,
        List<NpcCondition> conditions,
        NpcAction action) {

    public NpcInteraction {
        Objects.requireNonNull(conditions, "conditions");
        Objects.requireNonNull(action, "action");
        conditions = List.copyOf(conditions);
    }

    public boolean matches(NpcInteractionContext context) {
        for (NpcCondition condition : conditions) {
            if (!condition.matches(context)) {
                return false;
            }
        }
        return true;
    }
}
