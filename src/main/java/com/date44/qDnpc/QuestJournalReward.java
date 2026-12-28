package com.date44.qDnpc;

/**
 * Reward snapshot shown in the quest journal.
 */
public sealed interface QuestJournalReward permits
        QuestJournalReward.Experience,
        QuestJournalReward.Item,
        QuestJournalReward.Command {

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
}
