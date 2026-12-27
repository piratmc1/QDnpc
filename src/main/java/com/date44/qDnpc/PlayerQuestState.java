package com.date44.qDnpc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable snapshot of one player's progress for one quest.
 */
public record PlayerQuestState(
        String questId,
        QuestState state,
        List<Integer> progress,
        int completions,
        long acceptedAt,
        long completedAt) {

    public PlayerQuestState {
        if (questId == null || questId.isBlank()) {
            throw new IllegalArgumentException("Quest id must not be empty");
        }
        if (state == null) {
            throw new IllegalArgumentException("Quest state must not be null");
        }
        progress = progress == null ? List.of() : List.copyOf(progress);
    }

    public static PlayerQuestState zeroProgress(String questId, int objectiveCount) {
        return new PlayerQuestState(
                questId,
                QuestState.ACTIVE,
                Collections.nCopies(Math.max(0, objectiveCount), 0),
                0,
                0L,
                0L);
    }

    public boolean isActive() {
        return state == QuestState.ACTIVE;
    }

    public boolean isCompleted() {
        return state == QuestState.COMPLETED;
    }

    public PlayerQuestState withProgress(List<Integer> updatedProgress) {
        return new PlayerQuestState(
                questId,
                state,
                updatedProgress,
                completions,
                acceptedAt,
                completedAt);
    }

    public PlayerQuestState asCompleted(List<Integer> emptyProgress, long completedAtMillis) {
        return new PlayerQuestState(
                questId,
                QuestState.COMPLETED,
                emptyProgress,
                completions + 1,
                acceptedAt,
                completedAtMillis);
    }

    public List<Integer> normalizedProgress(int objectiveCount) {
        List<Integer> normalized = new ArrayList<>(objectiveCount);
        for (int index = 0; index < objectiveCount; index++) {
            int value = index < progress.size() ? progress.get(index) : 0;
            normalized.add(Math.max(0, value));
        }
        return List.copyOf(normalized);
    }
}
