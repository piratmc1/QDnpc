package com.date44.qDnpc;

import org.bukkit.Material;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Immutable quest definition loaded from a JSON file.
 */
public record QuestDefinition(
        String id,
        LocalizedText name,
        String dialogId,
        List<LocalizedText> description,
        Material icon,
        List<QuestObjective> objectives,
        List<QuestReward> rewards,
        List<String> prerequisites,
        boolean repeatable,
        long cooldownSeconds) {

    public QuestDefinition {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Quest id must not be empty");
        }
        Objects.requireNonNull(name, "name");
        dialogId = dialogId == null ? "" : dialogId.trim().toLowerCase(Locale.ROOT);
        Objects.requireNonNull(description, "description");
        if (icon == null || icon.isAir() || !icon.isItem()) {
            throw new IllegalArgumentException("Quest icon must be an item material");
        }
        Objects.requireNonNull(objectives, "objectives");
        if (objectives.isEmpty()) {
            throw new IllegalArgumentException("Quest must have at least one objective");
        }
        Objects.requireNonNull(rewards, "rewards");
        Objects.requireNonNull(prerequisites, "prerequisites");
        if (cooldownSeconds < 0) {
            throw new IllegalArgumentException("Quest cooldown must be zero or greater");
        }
        description = List.copyOf(description);
        objectives = List.copyOf(objectives);
        rewards = List.copyOf(rewards);
        prerequisites = List.copyOf(prerequisites);
    }
}
