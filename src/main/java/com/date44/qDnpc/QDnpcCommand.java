package com.date44.qDnpc;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.logging.Level;

/**
 * Handles the /qdnpc administration command.
 */
public final class QDnpcCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = List.of("reload", "npc", "quest", "dialog");
    private static final List<String> NPC_SUBCOMMANDS = List.of("list", "spawn", "remove");
    private static final List<String> QUEST_SUBCOMMANDS = List.of("list", "give", "complete", "reset");
    private static final List<String> DIALOG_SUBCOMMANDS = List.of("open", "play");

    private final QDnpc plugin;

    public QDnpcCommand(QDnpc plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args) {
        if (args.length == 0) {
            plugin.messages().send(sender, "usage");
            return true;
        }
        if (!hasAdmin(sender)) {
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> reload(sender);
            case "npc" -> npc(sender, args);
            case "quest" -> quest(sender, args);
            case "dialog" -> dialog(sender, args);
            default -> plugin.messages().send(sender, "usage");
        }
        return true;
    }

    private boolean hasAdmin(CommandSender sender) {
        if (!sender.hasPermission(QDnpc.PERMISSION_ADMIN)) {
            plugin.messages().send(sender, "no-permission");
            return false;
        }
        return true;
    }

    private void reload(CommandSender sender) {
        plugin.reloadPlugin();
        plugin.messages().send(sender, "reloaded");
    }

    private void npc(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.messages().send(sender, "usage");
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "list" -> npcList(sender);
            case "spawn" -> npcSpawn(sender, args);
            case "remove" -> npcRemove(sender, args);
            default -> plugin.messages().send(sender, "usage");
        }
    }

    private void npcList(CommandSender sender) {
        if (plugin.npcs().isEmpty()) {
            plugin.messages().send(sender, "npc-list-empty");
            return;
        }
        plugin.messages().send(sender, "npc-list-header");
        for (NpcDefinition definition : plugin.npcs().all()) {
            String location = definition.spawnLocation()
                    .map(NpcManager::formatLocation)
                    .orElse("-");
            String quests = definition.quests().isEmpty()
                    ? "-"
                    : String.join(", ", definition.quests());
            plugin.messages().send(
                    sender,
                    "npc-list-entry",
                    "%npc%", definition.name().resolve(plugin.localization(), sender),
                    "%id%", definition.id(),
                    "%type%", definition.entityType().name(),
                    "%dialog%", definition.dialogId(),
                    "%quests%", quests,
                    "%location%", location);
        }
    }

    private void npcSpawn(CommandSender sender, String[] args) {
        if (args.length < 3) {
            plugin.messages().send(sender, "usage");
            return;
        }
        String id = args[2].toLowerCase(Locale.ROOT);
        Optional<NpcDefinition> optional = plugin.npcs().find(id);
        if (optional.isEmpty()) {
            plugin.messages().send(sender, "npc-unknown", "%npc%", args[2]);
            return;
        }
        NpcDefinition definition = optional.get();
        if (!definition.hasLocation()) {
            if (!(sender instanceof Player player)) {
                plugin.messages().send(sender, "player-only");
                return;
            }
            try {
                plugin.npcs().saveLocation(id, player.getLocation());
            } catch (IOException | RuntimeException exception) {
                plugin.getLogger().log(
                        Level.WARNING,
                        "Could not save location for NPC '" + id + "'",
                        exception);
                plugin.messages().send(sender, "npc-save-failed", "%npc%", definitionName(sender, definition));
                return;
            }
            optional = plugin.npcs().find(id);
            if (optional.isEmpty()) {
                plugin.messages().send(sender, "npc-unknown", "%npc%", args[2]);
                return;
            }
            definition = optional.get();
        }
        Optional<org.bukkit.Location> location = definition.spawnLocation();
        if (location.isEmpty()) {
            plugin.messages().send(sender, "npc-world-unavailable", "%world%", definition.world());
            return;
        }
        Optional<? extends org.bukkit.entity.LivingEntity> spawned =
                plugin.npcManager().spawn(definition, location.get());
        if (spawned.isEmpty()) {
            plugin.messages().send(sender, "npc-spawn-failed", "%npc%", definitionName(sender, definition));
            return;
        }
        plugin.messages().send(
                sender,
                "npc-spawned",
                "%npc%", definitionName(sender, definition),
                "%location%", NpcManager.formatLocation(location.get()));
    }

    private void npcRemove(CommandSender sender, String[] args) {
        if (args.length < 3) {
            plugin.messages().send(sender, "usage");
            return;
        }
        String id = args[2].toLowerCase(Locale.ROOT);
        Optional<NpcDefinition> definition = plugin.npcs().find(id);
        if (definition.isEmpty()) {
            plugin.messages().send(sender, "npc-unknown", "%npc%", args[2]);
            return;
        }
        String name = definitionName(sender, definition.get());
        int removed = plugin.npcManager().removeNpcEntities(id);
        try {
            plugin.npcs().delete(id);
        } catch (IOException exception) {
            plugin.getLogger().log(
                    Level.WARNING,
                    "Could not delete NPC definition '" + id + "'",
                    exception);
            plugin.messages().send(sender, "npc-remove-failed", "%npc%", name);
            return;
        }
        plugin.messages().send(
                sender,
                "npc-removed",
                "%npc%", name,
                "%amount%", String.valueOf(removed));
    }

    private void quest(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.messages().send(sender, "usage");
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "list" -> questList(sender);
            case "give" -> questGive(sender, args);
            case "complete" -> questComplete(sender, args);
            case "reset" -> questReset(sender, args);
            default -> plugin.messages().send(sender, "usage");
        }
    }

    private void questList(CommandSender sender) {
        if (plugin.quests().isEmpty()) {
            plugin.messages().send(sender, "quest-list-empty");
            return;
        }
        plugin.messages().send(sender, "quest-list-header");
        for (QuestDefinition quest : plugin.quests().all()) {
            plugin.messages().send(
                    sender,
                    "quest-list-entry",
                    "%quest%", plugin.questService().questName(sender, quest),
                    "%id%", quest.id(),
                    "%objectives%", String.valueOf(quest.objectives().size()),
                    "%repeatable%", plugin.messages().text(
                            sender, quest.repeatable() ? "yes" : "no"));
        }
    }

    private void questGive(CommandSender sender, String[] args) {
        if (args.length < 4) {
            plugin.messages().send(sender, "usage");
            return;
        }
        Player target = findPlayer(sender, args[2]);
        if (target == null) {
            return;
        }
        Optional<QuestDefinition> quest = findQuest(sender, args[3]);
        if (quest.isEmpty()) {
            return;
        }
        if (!plugin.questService().forceAccept(target, quest.get())) {
            plugin.messages().send(sender, "storage-error");
            return;
        }
        plugin.messages().send(
                target,
                "quest-accepted",
                "%quest%", plugin.questService().questName(target, quest.get()));
        plugin.messages().send(
                sender,
                "quest-given",
                "%quest%", plugin.questService().questName(sender, quest.get()),
                "%player%", target.getName());
    }

    private void questComplete(CommandSender sender, String[] args) {
        if (args.length < 4) {
            plugin.messages().send(sender, "usage");
            return;
        }
        Player target = findPlayer(sender, args[2]);
        if (target == null) {
            return;
        }
        Optional<QuestDefinition> quest = findQuest(sender, args[3]);
        if (quest.isEmpty()) {
            return;
        }
        if (!plugin.questService().forceComplete(target, quest.get())) {
            plugin.messages().send(sender, "storage-error");
            return;
        }
        plugin.messages().send(
                sender,
                "quest-forced-complete",
                "%quest%", plugin.questService().questName(sender, quest.get()),
                "%player%", target.getName());
    }

    private void questReset(CommandSender sender, String[] args) {
        if (args.length < 4) {
            plugin.messages().send(sender, "usage");
            return;
        }
        Player target = findPlayer(sender, args[2]);
        if (target == null) {
            return;
        }
        Optional<QuestDefinition> quest = findQuest(sender, args[3]);
        if (quest.isEmpty()) {
            return;
        }
        if (!plugin.questService().reset(target.getUniqueId(), quest.get().id())) {
            plugin.messages().send(sender, "storage-error");
            return;
        }
        plugin.messages().send(
                sender,
                "quest-reset",
                "%quest%", plugin.questService().questName(sender, quest.get()),
                "%player%", target.getName());
    }

    private void dialog(CommandSender sender, String[] args) {
        if (args.length < 4) {
            plugin.messages().send(sender, "usage");
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if (!"open".equals(action) && !"play".equals(action)) {
            plugin.messages().send(sender, "usage");
            return;
        }
        Player target = findPlayer(sender, args[2]);
        if (target == null) {
            return;
        }
        String dialogId = args[3].toLowerCase(Locale.ROOT);
        Optional<DialogDefinition> dialog = plugin.dialogs().find(dialogId);
        if (dialog.isEmpty()) {
            plugin.messages().send(sender, "dialog-unknown", "%dialog%", args[3]);
            return;
        }
        if ("play".equals(action) || !dialog.get().hasPages()) {
            plugin.conversationManager().play(target, dialog.get());
            plugin.messages().send(
                    sender,
                    "dialog-played",
                    "%dialog%", dialog.get().title().resolve(plugin.localization(), sender),
                    "%player%", target.getName());
            return;
        }
        plugin.dialogMenu().open(target, dialog.get());
        plugin.messages().send(
                sender,
                "dialog-opened",
                "%dialog%", dialog.get().title().resolve(plugin.localization(), sender),
                "%player%", target.getName());
    }

    private Player findPlayer(CommandSender sender, String name) {
        Player player = Bukkit.getPlayerExact(name);
        if (player == null) {
            plugin.messages().send(sender, "player-not-found", "%player%", name);
        }
        return player;
    }

    private Optional<QuestDefinition> findQuest(CommandSender sender, String questId) {
        Optional<QuestDefinition> quest = plugin.quests().find(questId);
        if (quest.isEmpty()) {
            plugin.messages().send(sender, "quest-unknown", "%quest%", questId);
        }
        return quest;
    }

    private String definitionName(CommandSender sender, NpcDefinition definition) {
        return definition.name().resolve(plugin.localization(), sender);
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender,
            Command command,
            String alias,
            String[] args) {
        if (!sender.hasPermission(QDnpc.PERMISSION_ADMIN)) {
            return List.of();
        }
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2) {
            return switch (args[0].toLowerCase(Locale.ROOT)) {
                case "npc" -> filter(NPC_SUBCOMMANDS, args[1]);
                case "quest" -> filter(QUEST_SUBCOMMANDS, args[1]);
                case "dialog" -> filter(DIALOG_SUBCOMMANDS, args[1]);
                default -> List.of();
            };
        }
        if (args.length == 3) {
            return switch (args[0].toLowerCase(Locale.ROOT)) {
                case "npc" -> filter(List.of("list", "spawn", "remove").contains(
                        args[1].toLowerCase(Locale.ROOT)) && !"list".equalsIgnoreCase(args[1])
                        ? plugin.npcs().ids()
                        : List.of(), args[2]);
                case "quest" -> filter(onlinePlayers(), args[2]);
                case "dialog" -> DIALOG_SUBCOMMANDS.contains(args[1].toLowerCase(Locale.ROOT))
                        ? filter(onlinePlayers(), args[2])
                        : List.of();
                default -> List.of();
            };
        }
        if (args.length == 4) {
            return switch (args[0].toLowerCase(Locale.ROOT)) {
                case "quest" -> filter(plugin.quests().ids(), args[3]);
                case "dialog" -> DIALOG_SUBCOMMANDS.contains(args[1].toLowerCase(Locale.ROOT))
                        ? filter(plugin.dialogs().ids(), args[3])
                        : List.of();
                default -> List.of();
            };
        }
        return List.of();
    }

    private List<String> onlinePlayers() {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        return names;
    }

    private List<String> filter(List<String> options, String prefix) {
        String normalized = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(normalized)) {
                matches.add(option);
            }
        }
        return matches;
    }
}
