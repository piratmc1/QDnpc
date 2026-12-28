package com.date44.qDnpc;

/**
 * Progress snapshot of one quest objective for a player.
 */
public record QuestJournalObjective(
        String label,
        int progress,
        int amount) {

    public QuestJournalObjective {
        label = label == null ? "" : label;
        if (amount <= 0) {
            throw new IllegalArgumentException("Objective amount must be greater than zero");
        }
        progress = Math.max(0, Math.min(progress, amount));
    }
}
