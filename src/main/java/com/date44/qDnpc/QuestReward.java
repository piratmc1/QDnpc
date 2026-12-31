package com.date44.qDnpc;

import org.bukkit.Material;

import java.util.Locale;

/**
 * One quest reward granted when a player turns in a completed quest.
 */
public sealed interface QuestReward permits
        QuestReward.Experience,
        QuestReward.Item,
        QuestReward.Command,
        QuestReward.Reputation {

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

    record Reputation(String trackId, int amount) implements QuestReward {
        public Reputation(int amount) {
            this("", amount);
        }

        public Reputation {
            trackId = trackId == null ? "" : trackId.trim().toLowerCase(Locale.ROOT);
            if (amount == 0) {
                throw new IllegalArgumentException("Reputation reward must not be zero");
            }
        }
    }
}
