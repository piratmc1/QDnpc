package com.date44.qDnpc;

import com.date44.mCore.Localization;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Plays dialog conversations inside the native Paper/Minecraft dialog screen.
 * Lines are shown one by one in the dialog body and advanced with action
 * buttons; the optional inventory menu is opened after the conversation ends.
 */
public final class ConversationManager implements Listener {
    private static final int BUTTON_WIDTH = 150;
    private static final Duration CALLBACK_LIFETIME = Duration.ofMinutes(10);

    private final QDnpc plugin;
    private final Map<UUID, Session> active = new HashMap<>();

    public ConversationManager(QDnpc plugin) {
        this.plugin = plugin;
    }

    public void play(Player viewer, NpcDefinition npc) {
        Optional<DialogDefinition> dialog = plugin.dialogs().find(npc.dialogId());
        if (dialog.isEmpty()) {
            plugin.messages().send(viewer, "dialog-unavailable");
            return;
        }
        play(viewer, dialog.get(), npc);
    }

    public void play(Player viewer, DialogDefinition dialog) {
        play(viewer, dialog, null);
    }

    public void play(Player viewer, DialogDefinition dialog, NpcDefinition npc) {
        UUID playerId = viewer.getUniqueId();
        cancel(playerId);
        if (!dialog.hasLines()) {
            if (dialog.hasPages()) {
                plugin.dialogMenu().openPage(
                        viewer,
                        dialog,
                        dialog.startPage(),
                        npc == null ? "" : npc.id());
            } else {
                plugin.messages().send(viewer, "dialog-unavailable");
            }
            return;
        }
        Session session = new Session();
        active.put(playerId, session);
        showStep(session, viewer, dialog, npc, 0);
    }

    private void showStep(
            Session session,
            Player viewer,
            DialogDefinition dialog,
            NpcDefinition npc,
            int lineIndex) {
        if (!isActive(session, viewer)) {
            return;
        }
        DialogLine line = dialog.lines().get(lineIndex);
        if (!line.sound().isBlank()) {
            try {
                viewer.playSound(viewer.getLocation(), line.sound(), 1.0f, 1.0f);
            } catch (RuntimeException exception) {
                plugin.getLogger().log(
                        Level.WARNING,
                        "Could not play dialog line sound '" + line.sound() + "'",
                        exception);
            }
        }
        if (!line.actions().isEmpty()) {
            boolean proceed = plugin.actionExecutor().execute(
                    viewer,
                    npc == null ? "" : npc.id(),
                    line.actions());
            if (!proceed) {
                cancel(viewer.getUniqueId());
                return;
            }
        }
        if (!isActive(session, viewer)) {
            return;
        }
        boolean lastLine = lineIndex == dialog.lines().size() - 1;
        Dialog nativeDialog = buildDialog(viewer, dialog, npc, lineIndex, lastLine, session);
        viewer.showDialog(nativeDialog);
    }

    private Dialog buildDialog(
            Player viewer,
            DialogDefinition dialog,
            NpcDefinition npc,
            int lineIndex,
            boolean lastLine,
            Session session) {
        Localization localization = plugin.localization();
        String format = dialog.lineFormat().resolve(localization, viewer);
        Component title = Text.component(dialog.title().resolve(localization, viewer));
        List<DialogBody> body = new ArrayList<>(lineIndex + 1);
        for (int index = 0; index <= lineIndex; index++) {
            body.add(DialogBody.plainMessage(
                    lineComponent(viewer, dialog, npc, format, index)));
        }
        DialogBase base = DialogBase.builder(title)
                .canCloseWithEscape(true)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .body(body)
                .build();

        DialogType type;
        if (!lastLine) {
            ActionButton next = button(
                    viewer,
                    "dialog-button-next",
                    DialogAction.customClick(
                            (response, audience) -> runSync(() ->
                                    advance(session, viewer, dialog, npc, lineIndex + 1)),
                            callbackOptions()));
            type = DialogType.notice(next);
        } else if (dialog.hasPages() && dialog.openMenuAfterLines()) {
            ActionButton continueButton = button(
                    viewer,
                    "dialog-button-continue",
                    DialogAction.customClick(
                            (response, audience) -> runSync(() ->
                                    finish(session, viewer, dialog, npc)),
                            callbackOptions()));
            ActionButton closeButton = button(
                    viewer,
                    "dialog-button-close",
                    DialogAction.customClick(
                            (response, audience) -> runSync(() ->
                                    cancel(viewer.getUniqueId())),
                            callbackOptions()));
            type = DialogType.multiAction(List.of(continueButton), closeButton, 1);
        } else {
            ActionButton closeButton = button(
                    viewer,
                    "dialog-button-close",
                    DialogAction.customClick(
                            (response, audience) -> runSync(() ->
                                    finish(session, viewer, dialog, npc)),
                            callbackOptions()));
            type = DialogType.notice(closeButton);
        }
        return Dialog.create(builder -> builder.empty().base(base).type(type));
    }

    private ActionButton button(Player viewer, String messageKey, DialogAction action) {
        return ActionButton.builder(Text.component(plugin.messages().text(viewer, messageKey)))
                .width(BUTTON_WIDTH)
                .action(action)
                .build();
    }

    private ClickCallback.Options callbackOptions() {
        return ClickCallback.Options.builder()
                .uses(1)
                .lifetime(CALLBACK_LIFETIME)
                .build();
    }

    private void advance(
            Session session,
            Player viewer,
            DialogDefinition dialog,
            NpcDefinition npc,
            int nextLineIndex) {
        if (!isActive(session, viewer)) {
            return;
        }
        if (nextLineIndex >= dialog.lines().size()) {
            finish(session, viewer, dialog, npc);
            return;
        }
        showStep(session, viewer, dialog, npc, nextLineIndex);
    }

    private void finish(
            Session session,
            Player viewer,
            DialogDefinition dialog,
            NpcDefinition npc) {
        if (!isActive(session, viewer)) {
            return;
        }
        active.remove(viewer.getUniqueId());
        viewer.closeDialog();
        if (!dialog.endActions().isEmpty()) {
            boolean proceed = plugin.actionExecutor().execute(
                    viewer,
                    npc == null ? "" : npc.id(),
                    dialog.endActions());
            if (!proceed) {
                return;
            }
        }
        if (dialog.hasPages() && dialog.openMenuAfterLines()) {
            plugin.dialogMenu().openPage(
                    viewer,
                    dialog,
                    dialog.startPage(),
                    npc == null ? "" : npc.id());
        }
    }

    private Component lineComponent(
            Player viewer,
            DialogDefinition dialog,
            NpcDefinition npc,
            String format,
            int lineIndex) {
        DialogLine line = dialog.lines().get(lineIndex);
        Localization localization = plugin.localization();
        String playerName = viewer.getName();
        String npcName = npc == null
                ? ""
                : npc.name().resolve(localization, viewer);
        String raw;
        if (line.hasSpeaker()) {
            String speaker = line.speaker().resolve(localization, viewer);
            String text = line.text().resolve(localization, viewer);
            raw = format.replace("%speaker%", speaker).replace("%text%", text);
        } else {
            raw = line.text().resolve(localization, viewer);
        }
        raw = raw.replace("%player_name%", playerName)
                .replace("%player%", playerName)
                .replace("%npc%", npcName);
        return Text.component(raw);
    }

    private void runSync(Runnable task) {
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    private boolean isActive(Session session, Player viewer) {
        return viewer.isOnline() && active.get(viewer.getUniqueId()) == session;
    }

    public void cancel(UUID playerId) {
        if (playerId == null) {
            return;
        }
        Session session = active.remove(playerId);
        if (session == null) {
            return;
        }
        Player player = Bukkit.getPlayer(playerId);
        if (player != null && player.isOnline()) {
            player.closeDialog();
        }
    }

    public void cancelAll() {
        for (UUID playerId : new ArrayList<>(active.keySet())) {
            cancel(playerId);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        active.remove(event.getPlayer().getUniqueId());
    }

    private static final class Session {
    }
}
