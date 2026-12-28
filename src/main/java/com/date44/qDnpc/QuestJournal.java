package com.date44.qDnpc;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;

/**
 * Read-only quest journal API published by QDnpc through MCore services.
 * Snapshots are resolved for the requested player and language.
 */
public interface QuestJournal {
    List<QuestJournalEntry> entries(Player player);

    Optional<QuestJournalEntry> entry(Player player, String questId);
}
