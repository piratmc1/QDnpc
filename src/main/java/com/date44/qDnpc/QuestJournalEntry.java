package com.date44.qDnpc;

import org.bukkit.Material;

import java.util.List;
import java.util.Objects;

/**
 * Immutable player-specific snapshot of one quest for display in menus and
 * external journal interfaces.
 */
public record QuestJournalEntry(
        String id,
        String name,
        List<String> description,
        Material icon,
        QuestAvailability availability,
        long remainingCooldownSeconds,
        List<QuestJournalObjective> objectives,
        List<String> prerequisites,
        boolean repeatable,
        long cooldownSeconds,
        int completions,
        List<QuestJournalReward> rewards) {

    public QuestJournalEntry {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Quest id must not be empty");
        }
        name = name == null ? "" : name;
        description = description == null ? List.of() : List.copyOf(description);
        icon = icon == null || icon.isAir() || !icon.isItem()
                ? Material.BOOK
                : icon;
        Objects.requireNonNull(availability, "availability");
        if (remainingCooldownSeconds < 0L) {
            throw new IllegalArgumentException("Remaining cooldown must not be negative");
        }
        objectives = objectives == null ? List.of() : List.copyOf(objectives);
        prerequisites = prerequisites == null ? List.of() : List.copyOf(prerequisites);
        if (cooldownSeconds < 0L) {
            throw new IllegalArgumentException("Quest cooldown must not be negative");
        }
        if (completions < 0) {
            throw new IllegalArgumentException("Completion count must not be negative");
        }
        rewards = rewards == null ? List.of() : List.copyOf(rewards);
    }
}
