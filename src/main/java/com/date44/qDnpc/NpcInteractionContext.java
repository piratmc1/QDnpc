package com.date44.qDnpc;

import org.bukkit.entity.Player;

/**
 * Read-only state passed to NPC interaction conditions.
 */
public record NpcInteractionContext(
        Player player,
        NpcDefinition npc,
        QuestRegistry questRegistry,
        QuestService questService) {

    public QuestAvailability questAvailability(String questId) {
        return questRegistry.find(questId)
                .map(quest -> questService.status(player, quest).availability())
                .orElse(QuestAvailability.LOCKED);
    }

    public boolean npcHasAvailableQuest() {
        for (String questId : npc.quests()) {
            if (questAvailability(questId) == QuestAvailability.AVAILABLE) {
                return true;
            }
        }
        return false;
    }
}
