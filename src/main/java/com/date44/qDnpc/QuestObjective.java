package com.date44.qDnpc;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;

/**
 * One quest objective. Objectives are immutable and describe their target,
 * required amount and optional display label.
 */
public sealed interface QuestObjective permits
        QuestObjective.Kill,
        QuestObjective.BreakBlock,
        QuestObjective.CollectItem,
        QuestObjective.TalkNpc {

    int amount();

    LocalizedText label();

    record Kill(EntityType entityType, int amount, LocalizedText label) implements QuestObjective {
        public Kill {
            if (entityType == null) {
                throw new IllegalArgumentException("Kill objective requires an entity type");
            }
            requireAmount(amount);
            if (label == null) {
                throw new IllegalArgumentException("Kill objective requires a label");
            }
        }
    }

    record BreakBlock(Material material, int amount, LocalizedText label) implements QuestObjective {
        public BreakBlock {
            if (material == null || !material.isBlock()) {
                throw new IllegalArgumentException("Break block objective requires a block material");
            }
            requireAmount(amount);
            if (label == null) {
                throw new IllegalArgumentException("Break block objective requires a label");
            }
        }
    }

    record CollectItem(
            Material material,
            int amount,
            boolean consume,
            LocalizedText label) implements QuestObjective {
        public CollectItem {
            if (material == null || !material.isItem()) {
                throw new IllegalArgumentException("Collect item objective requires an item material");
            }
            requireAmount(amount);
            if (label == null) {
                throw new IllegalArgumentException("Collect item objective requires a label");
            }
        }
    }

    record TalkNpc(String npcId, int amount, LocalizedText label) implements QuestObjective {
        public TalkNpc {
            if (npcId == null || npcId.isBlank()) {
                throw new IllegalArgumentException("Talk NPC objective requires an NPC id");
            }
            requireAmount(amount);
            if (label == null) {
                throw new IllegalArgumentException("Talk NPC objective requires a label");
            }
        }
    }

    private static void requireAmount(int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Objective amount must be greater than zero");
        }
    }
}
