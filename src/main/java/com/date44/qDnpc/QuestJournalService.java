package com.date44.qDnpc;

import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Builds quest journal snapshots from the QDnpc quest definitions and the
 * player's current quest states.
 */
public final class QuestJournalService implements QuestJournal {
    private final QDnpc plugin;

    public QuestJournalService(QDnpc plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<QuestJournalEntry> entries(Player player) {
        List<QuestJournalEntry> entries = new ArrayList<>();
        for (QuestDefinition quest : plugin.quests().all()) {
            entries.add(snapshot(player, quest));
        }
        return List.copyOf(entries);
    }

    @Override
    public Optional<QuestJournalEntry> entry(Player player, String questId) {
        return plugin.quests().find(questId)
                .map(quest -> snapshot(player, quest));
    }

    private QuestJournalEntry snapshot(Player player, QuestDefinition quest) {
        QuestStatus status = plugin.questService().status(player, quest);
        PlayerQuestState state = plugin.questService()
                .findState(player.getUniqueId(), quest.id())
                .orElse(null);
        return new QuestJournalEntry(
                quest.id(),
                plugin.questService().questName(player, quest),
                resolvedDescription(player, quest),
                quest.icon(),
                status.availability(),
                status.remainingCooldownSeconds(),
                objectives(player, quest, state, status),
                prerequisiteNames(player, quest),
                quest.repeatable(),
                quest.cooldownSeconds(),
                state == null ? 0 : state.completions(),
                rewards(quest));
    }

    private List<String> resolvedDescription(Player player, QuestDefinition quest) {
        List<String> lines = new ArrayList<>(quest.description().size());
        for (LocalizedText line : quest.description()) {
            lines.add(line.resolve(plugin.localization(), player));
        }
        return List.copyOf(lines);
    }

    private List<QuestJournalObjective> objectives(
            Player player,
            QuestDefinition quest,
            PlayerQuestState state,
            QuestStatus status) {
        List<QuestJournalObjective> objectives = new ArrayList<>(quest.objectives().size());
        for (int index = 0; index < quest.objectives().size(); index++) {
            QuestObjective objective = quest.objectives().get(index);
            objectives.add(new QuestJournalObjective(
                    objective.label().resolve(plugin.localization(), player),
                    objectiveProgress(player, quest, state, status, index, objective),
                    objective.amount()));
        }
        return List.copyOf(objectives);
    }

    private int objectiveProgress(
            Player player,
            QuestDefinition quest,
            PlayerQuestState state,
            QuestStatus status,
            int index,
            QuestObjective objective) {
        return switch (status.availability()) {
            case ACTIVE, READY -> plugin.questService()
                    .objectiveProgress(player, quest, state, index);
            case COMPLETED, COOLDOWN -> objective.amount();
            case LOCKED, AVAILABLE -> 0;
        };
    }

    private List<String> prerequisiteNames(Player player, QuestDefinition quest) {
        List<String> names = new ArrayList<>(quest.prerequisites().size());
        for (String prerequisiteId : quest.prerequisites()) {
            String name = plugin.quests().find(prerequisiteId)
                    .map(prerequisite -> plugin.questService().questName(player, prerequisite))
                    .orElse(prerequisiteId);
            names.add(name);
        }
        return List.copyOf(names);
    }

    private List<QuestJournalReward> rewards(QuestDefinition quest) {
        List<QuestJournalReward> rewards = new ArrayList<>(quest.rewards().size());
        for (QuestReward reward : quest.rewards()) {
            rewards.add(switch (reward) {
                case QuestReward.Experience experience ->
                        new QuestJournalReward.Experience(experience.amount());
                case QuestReward.Item item ->
                        new QuestJournalReward.Item(
                                Text.prettyName(item.material().name()),
                                item.amount());
                case QuestReward.Command ignored -> new QuestJournalReward.Command();
                case QuestReward.Reputation reputation -> new QuestJournalReward.Reputation(
                        reputation.trackId(),
                        reputation.amount());
            });
        }
        return List.copyOf(rewards);
    }
}
