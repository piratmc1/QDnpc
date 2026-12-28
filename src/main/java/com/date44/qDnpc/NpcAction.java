package com.date44.qDnpc;

/**
 * Action performed when the player interacts with an NPC that matched an
 * interaction rule.
 */
public sealed interface NpcAction permits
        NpcAction.OpenQuestBoard,
        NpcAction.StartDialog {

    record OpenQuestBoard() implements NpcAction {
    }

    /**
     * Starts a dialog conversation. An empty dialog id means the NPC's
     * default dialog from the NPC definition.
     */
    record StartDialog(String dialogId) implements NpcAction {
        public StartDialog {
            dialogId = dialogId == null ? "" : dialogId.trim();
        }
    }
}
