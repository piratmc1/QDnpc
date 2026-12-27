package com.date44.qDnpc;

/**
 * An action executed by a dialog menu item, a conversation line or the end
 * of a conversation.
 */
public sealed interface DialogAction permits
        DialogAction.OpenDialog,
        DialogAction.OpenQuests,
        DialogAction.AcceptQuest,
        DialogAction.CompleteQuest,
        DialogAction.Message,
        DialogAction.Command,
        DialogAction.Sound,
        DialogAction.Close {

    record OpenDialog(String dialogId, String page) implements DialogAction {
        public OpenDialog {
            if (dialogId == null || dialogId.isBlank()) {
                throw new IllegalArgumentException("Open dialog action requires a dialog id");
            }
            page = page == null ? "" : page;
        }
    }

    record OpenQuests() implements DialogAction {
    }

    record AcceptQuest(String questId) implements DialogAction {
        public AcceptQuest {
            if (questId == null || questId.isBlank()) {
                throw new IllegalArgumentException("Accept quest action requires a quest id");
            }
        }
    }

    record CompleteQuest(String questId) implements DialogAction {
        public CompleteQuest {
            if (questId == null || questId.isBlank()) {
                throw new IllegalArgumentException("Complete quest action requires a quest id");
            }
        }
    }

    record Message(LocalizedText text) implements DialogAction {
        public Message {
            if (text == null) {
                throw new IllegalArgumentException("Message action requires text");
            }
        }
    }

    record Command(String command, boolean asConsole) implements DialogAction {
        public Command {
            if (command == null || command.isBlank()) {
                throw new IllegalArgumentException("Command action requires a command");
            }
        }
    }

    record Sound(String sound, float volume, float pitch) implements DialogAction {
        public Sound {
            if (sound == null || sound.isBlank()) {
                throw new IllegalArgumentException("Sound action requires a sound key");
            }
        }
    }

    record Close() implements DialogAction {
    }
}
