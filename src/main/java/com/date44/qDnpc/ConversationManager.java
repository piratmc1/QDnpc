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
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Plays dialog conversations in the native Paper/Minecraft dialog screen,
 * in chat or in the action bar, followed by the optional inventory menu.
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
        plugin.count("dialogs.started");
        plugin.count("dialogs.started." + dialog.id());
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
        Session session = new Session(dialog.display());
        active.put(playerId, session);
        if (dialog.display() == DialogMode.WINDOW) {
            showWindowStep(session, viewer, dialog, npc, 0);
        } else {
            startTimed(session, viewer, dialog, npc);
        }
    }

    private void startTimed(
            Session session,
            Player viewer,
            DialogDefinition dialog,
            NpcDefinition npc) {
        int previousTime = 0;
        for (int index = 0; index < dialog.lines().size(); index++) {
            DialogLine line = dialog.lines().get(index);
            int time = Math.max(previousTime, line.delayTicks());
            previousTime = time;
            int lineIndex = index;
            BukkitTask task = Bukkit.getScheduler().runTaskLater(
                    plugin,
                    () -> showTimedLine(session, viewer, dialog, npc, lineIndex),
                    time);
            session.addTask(task);
        }
        int finishTime = previousTime + dialog.endDelayTicks();
        BukkitTask finishTask = Bukkit.getScheduler().runTaskLater(
                plugin,
                () -> finishTimed(session, viewer, dialog, npc),
                finishTime);
        session.addTask(finishTask);
    }

    private void showTimedLine(
            Session session,
            Player viewer,
            DialogDefinition dialog,
            NpcDefinition npc,
            int lineIndex) {
        if (!isActive(session, viewer)) {
            return;
        }
        DialogLine line = dialog.lines().get(lineIndex);
        String format = dialog.lineFormat().resolve(plugin.localization(), viewer);
        Component message = lineComponent(viewer, dialog, npc, format, lineIndex);
        if (dialog.display() == DialogMode.ACTION_BAR) {
            viewer.sendActionBar(message);
        } else {
            viewer.sendMessage(message);
        }
        playLineSound(viewer, line);
        if (!line.actions().isEmpty()) {
            boolean proceed = plugin.actionExecutor().execute(
                    viewer,
                    npc == null ? "" : npc.id(),
                    line.actions());
            if (!proceed) {
                cancel(viewer.getUniqueId());
            }
        }
    }

    private void finishTimed(
            Session session,
            Player viewer,
            DialogDefinition dialog,
            NpcDefinition npc) {
        if (!isActive(session, viewer)) {
            return;
        }
        active.remove(viewer.getUniqueId());
        session.cancelTasks();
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

    private void showWindowStep(
            Session session,
            Player viewer,
            DialogDefinition dialog,
            NpcDefinition npc,
            int lineIndex) {
        if (!isActive(session, viewer)) {
            return;
        }
        DialogLine line = dialog.lines().get(lineIndex);
        boolean lastLine = lineIndex == dialog.lines().size() - 1;
        Dialog nativeDialog = buildWindowDialog(viewer, dialog, npc, lineIndex, lastLine, session);
        viewer.showDialog(nativeDialog);
        playLineSound(viewer, line);
        if (!line.actions().isEmpty()) {
            boolean proceed = plugin.actionExecutor().execute(
                    viewer,
                    npc == null ? "" : npc.id(),
                    line.actions());
            if (!proceed) {
                cancel(viewer.getUniqueId());
            }
        }
    }

    private Dialog buildWindowDialog(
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
                                    advanceWindow(session, viewer, dialog, npc, lineIndex + 1)),
                            callbackOptions()));
            type = DialogType.notice(next);
        } else if (dialog.hasPages() && dialog.openMenuAfterLines()) {
            ActionButton continueButton = button(
                    viewer,
                    "dialog-button-continue",
                    DialogAction.customClick(
                            (response, audience) -> runSync(() ->
                                    finishWindow(session, viewer, dialog, npc)),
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
                                    finishWindow(session, viewer, dialog, npc)),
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

    private void advanceWindow(
            Session session,
            Player viewer,
            DialogDefinition dialog,
            NpcDefinition npc,
            int nextLineIndex) {
        if (!isActive(session, viewer)) {
            return;
        }
        if (nextLineIndex >= dialog.lines().size()) {
            finishWindow(session, viewer, dialog, npc);
            return;
        }
        showWindowStep(session, viewer, dialog, npc, nextLineIndex);
    }

    private void finishWindow(
            Session session,
            Player viewer,
            DialogDefinition dialog,
            NpcDefinition npc) {
        if (!isActive(session, viewer)) {
            return;
        }
        active.remove(viewer.getUniqueId());
        session.cancelTasks();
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

    private void playLineSound(Player viewer, DialogLine line) {
        if (line.sound().isBlank()) {
            return;
        }
        try {
            viewer.playSound(viewer.getLocation(), line.sound(), 1.0f, 1.0f);
        } catch (RuntimeException exception) {
            plugin.count("errors.dialog_sound");
            plugin.getLogger().log(
                    Level.WARNING,
                    "Could not play dialog line sound '" + line.sound() + "'",
                    exception);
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
        session.cancelTasks();
        if (session.mode() != DialogMode.WINDOW) {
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

    int activeCount() {
        return active.size();
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        cancel(event.getPlayer().getUniqueId());
    }

    private static final class Session {
        private final DialogMode mode;
        private final List<BukkitTask> tasks = new ArrayList<>();

        private Session(DialogMode mode) {
            this.mode = mode;
        }

        private DialogMode mode() {
            return mode;
        }

        private void addTask(BukkitTask task) {
            tasks.add(task);
        }

        private void cancelTasks() {
            for (BukkitTask task : tasks) {
                task.cancel();
            }
            tasks.clear();
        }
    }
}
