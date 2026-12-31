package com.date44.qDnpc;

import java.util.Locale;

/**
 * Reward snapshot shown in the quest journal.
 */
public sealed interface QuestJournalReward permits
        QuestJournalReward.Experience,
        QuestJournalReward.Item,
        QuestJournalReward.Command,
        QuestJournalReward.Reputation {

    record Experience(int amount) implements QuestJournalReward {
        public Experience {
            if (amount <= 0) {
                throw new IllegalArgumentException("Experience reward must be greater than zero");
            }
        }
    }

    record Item(String itemName, int amount) implements QuestJournalReward {
        public Item {
            itemName = itemName == null ? "" : itemName;
            if (amount <= 0) {
                throw new IllegalArgumentException("Item reward must be greater than zero");
            }
        }
    }

    record Command() implements QuestJournalReward {
    }

    record Reputation(String trackId, int amount) implements QuestJournalReward {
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
