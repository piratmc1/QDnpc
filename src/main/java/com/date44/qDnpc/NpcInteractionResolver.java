package com.date44.qDnpc;

import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Chooses the NPC action for a player from configured interaction rules.
 * When no rule matches, the default behavior opens the NPC quest board if
 * the player has an available quest there, otherwise starts the NPC dialog.
 */
public final class NpcInteractionResolver {
    private final QDnpc plugin;

    public NpcInteractionResolver(QDnpc plugin) {
        this.plugin = plugin;
    }

    public NpcAction resolve(Player player, NpcDefinition npc) {
        NpcInteractionContext context = new NpcInteractionContext(
                player,
                npc,
                plugin.quests(),
                plugin.questService());
        List<NpcInteraction> ordered = new ArrayList<>(npc.interactions());
        ordered.sort(Comparator.comparingInt(NpcInteraction::priority).reversed());
        for (NpcInteraction interaction : ordered) {
            if (interaction.matches(context)) {
                return interaction.action();
            }
        }
        if (context.npcHasAvailableQuest()) {
            return new NpcAction.OpenQuestBoard();
        }
        return new NpcAction.StartDialog("");
    }
}
