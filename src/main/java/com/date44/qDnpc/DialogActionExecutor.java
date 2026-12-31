package com.date44.qDnpc;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.logging.Level;

/**
 * Executes configured dialog actions in order.
 */
public final class DialogActionExecutor {
    private final QDnpc plugin;

    public DialogActionExecutor(QDnpc plugin) {
        this.plugin = plugin;
    }

    public boolean execute(Player viewer, String npcId, List<DialogAction> actions) {
        for (DialogAction action : actions) {
            boolean continueActions = executeOne(viewer, npcId == null ? "" : npcId, action);
            if (!continueActions) {
                return false;
            }
        }
        return true;
    }

    private boolean executeOne(Player viewer, String npcId, DialogAction action) {
        return switch (action) {
            case DialogAction.Message message -> {
                viewer.sendMessage(Text.component(
                        message.text().resolve(plugin.localization(), viewer)));
                yield true;
            }
            case DialogAction.OpenDialog openDialog -> {
                plugin.dialogs().find(openDialog.dialogId()).ifPresentOrElse(
                        dialog -> plugin.dialogMenu().openPage(
                                viewer, dialog, openDialog.page(), npcId),
                        () -> plugin.messages().send(viewer, "dialog-unavailable"));
                yield false;
            }
            case DialogAction.OpenQuests ignored -> {
                plugin.questMenu().openList(viewer, npcId);
                yield false;
            }
            case DialogAction.AcceptQuest acceptQuest -> {
                acceptQuest(viewer, acceptQuest.questId());
                yield true;
            }
            case DialogAction.CompleteQuest completeQuest -> {
                completeQuest(viewer, completeQuest.questId());
                yield true;
            }
            case DialogAction.Command command -> {
                runCommand(viewer, command);
                yield true;
            }
            case DialogAction.Sound sound -> {
                playSound(viewer, sound);
                yield true;
            }
            case DialogAction.Close ignored -> {
                viewer.closeInventory();
                yield false;
            }
        };
    }

    private void acceptQuest(Player viewer, String questId) {
        plugin.quests().find(questId).ifPresentOrElse(
                quest -> plugin.questService().accept(viewer, quest),
                () -> plugin.messages().send(viewer, "quest-unknown", "%quest%", questId));
    }

    private void completeQuest(Player viewer, String questId) {
        plugin.quests().find(questId).ifPresentOrElse(
                quest -> plugin.questService().complete(viewer, quest),
                () -> plugin.messages().send(viewer, "quest-unknown", "%quest%", questId));
    }

    private void runCommand(Player viewer, DialogAction.Command action) {
        String command = action.command()
                .replace("%player%", viewer.getName())
                .trim();
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        if (command.isEmpty()) {
            return;
        }
        try {
            if (action.asConsole()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
            } else {
                viewer.performCommand(command);
            }
        } catch (RuntimeException exception) {
            plugin.count("errors.action_command");
            plugin.getLogger().log(Level.WARNING,
                    "Could not execute dialog command '" + command + "'",
                    exception);
        }
    }

    private void playSound(Player viewer, DialogAction.Sound sound) {
        try {
            viewer.playSound(viewer.getLocation(), sound.sound(), sound.volume(), sound.pitch());
        } catch (RuntimeException exception) {
            plugin.count("errors.action_sound");
            plugin.getLogger().log(Level.WARNING,
                    "Could not play dialog sound '" + sound.sound() + "'",
                    exception);
        }
    }
}
