package com.date44.qDnpc;

import org.bukkit.Material;

/**
 * One quest reward granted when a player turns in a completed quest.
 */
public sealed interface QuestReward permits
        QuestReward.Experience,
        QuestReward.Item,
        QuestReward.Command {

    record Experience(int amount) implements QuestReward {
        public Experience {
            if (amount <= 0) {
                throw new IllegalArgumentException("Experience reward must be greater than zero");
            }
        }
    }

    record Item(Material material, int amount) implements QuestReward {
        public Item {
            if (material == null || !material.isItem()) {
                throw new IllegalArgumentException("Item reward requires an item material");
            }
            if (amount <= 0) {
                throw new IllegalArgumentException("Item reward must be greater than zero");
            }
        }
    }

    record Command(String command) implements QuestReward {
        public Command {
            if (command == null || command.isBlank()) {
                throw new IllegalArgumentException("Command reward must not be empty");
            }
        }
    }
}
