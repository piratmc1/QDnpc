package com.date44.qDnpc;

import com.date44.mCore.Localization;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Plays chat-based dialog conversations with DeluxeMenus-style delays and
 * opens the dialog's inventory pages afterwards when configured.
 */
public final class ConversationManager implements Listener {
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
        String format = dialog.lineFormat().resolve(plugin.localization(), viewer);
        List<DialogLine> lines = dialog.lines();
        long previousTime = 0L;
        for (int index = 0; index < lines.size(); index++) {
            DialogLine line = lines.get(index);
            long time = Math.max(previousTime, line.delayTicks());
            previousTime = time;
            int lineIndex = index;
            BukkitTask task = Bukkit.getScheduler().runTaskLater(
                    plugin,
                    () -> showLine(session, viewer, dialog, format, npc, lineIndex),
                    time);
            session.tasks.add(task);
        }
    }

    private void showLine(
            Session session,
            Player viewer,
            DialogDefinition dialog,
            String format,
            NpcDefinition npc,
            int lineIndex) {
        if (!isActive(session, viewer)) {
            return;
        }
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
        viewer.sendMessage(Text.component(raw));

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

        if (lineIndex == dialog.lines().size() - 1) {
            BukkitTask finishTask = Bukkit.getScheduler().runTaskLater(
                    plugin,
                    () -> finish(session, viewer, dialog, npc),
                    dialog.endDelayTicks());
            session.tasks.add(finishTask);
        }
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
        session.tasks.clear();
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

    private boolean isActive(Session session, Player viewer) {
        return viewer.isOnline() && active.get(viewer.getUniqueId()) == session;
    }

    public boolean isPlaying(UUID playerId) {
        return playerId != null && active.containsKey(playerId);
    }

    public void cancel(UUID playerId) {
        if (playerId == null) {
            return;
        }
        Session session = active.remove(playerId);
        if (session == null) {
            return;
        }
        for (BukkitTask task : session.tasks) {
            if (task != null) {
                task.cancel();
            }
        }
        session.tasks.clear();
    }

    public void cancelAll() {
        for (UUID playerId : new ArrayList<>(active.keySet())) {
            cancel(playerId);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        cancel(event.getPlayer().getUniqueId());
    }

    private static final class Session {
        private final List<BukkitTask> tasks = new ArrayList<>();
    }
}
