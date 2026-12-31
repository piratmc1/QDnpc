package com.date44.qDnpc;

import com.date44.mCore.Reputation;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.logging.Level;

/**
 * Quest progress, acceptance, completion and reward rules.
 */
public final class QuestService {
    private static final long MILLIS_PER_SECOND = 1000L;
    private static final int MAX_STACK_SIZE = 64;

    private final QDnpc plugin;
    private final QuestStorage storage;
    private final Map<UUID, Map<String, PlayerQuestState>> cache = new ConcurrentHashMap<>();

    public QuestService(QDnpc plugin, QuestStorage storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    public QuestStatus status(Player player, QuestDefinition quest) {
        UUID playerId = player.getUniqueId();
        PlayerQuestState state = findState(playerId, quest.id()).orElse(null);
        if (state != null && state.isActive()) {
            QuestAvailability availability = isReady(player, quest, state)
                    ? QuestAvailability.READY
                    : QuestAvailability.ACTIVE;
            return new QuestStatus(availability, 0L);
        }
        if (state != null && state.isCompleted()) {
            if (!quest.repeatable()) {
                return new QuestStatus(QuestAvailability.COMPLETED, 0L);
            }
            long remaining = remainingCooldownSeconds(quest, state, System.currentTimeMillis());
            if (remaining > 0L) {
                return new QuestStatus(QuestAvailability.COOLDOWN, remaining);
            }
        }
        if (!prerequisitesMet(playerId, quest)) {
            return new QuestStatus(QuestAvailability.LOCKED, 0L);
        }
        return new QuestStatus(QuestAvailability.AVAILABLE, 0L);
    }

    public boolean accept(Player player, QuestDefinition quest) {
        QuestStatus status = status(player, quest);
        switch (status.availability()) {
            case ACTIVE, READY -> {
                plugin.messages().send(player, "quest-already-active");
                return false;
            }
            case COMPLETED -> {
                plugin.messages().send(player, "quest-already-completed");
                return false;
            }
            case LOCKED -> {
                plugin.messages().send(player, "quest-locked",
                        "%quests%", prerequisiteNames(player, quest));
                return false;
            }
            case COOLDOWN -> {
                plugin.messages().send(player, "quest-cooldown",
                        "%time%", formatDuration(player, status.remainingCooldownSeconds()));
                return false;
            }
            case AVAILABLE -> {
                // Proceed with accepting the quest below.
            }
        }

        int maxActive = plugin.settings().maxActiveQuests();
        if (maxActive > 0) {
            long active = states(player.getUniqueId()).values().stream()
                    .filter(PlayerQuestState::isActive)
                    .count();
            if (active >= maxActive) {
                plugin.messages().send(player, "quest-limit-reached",
                        "%max%", String.valueOf(maxActive));
                return false;
            }
        }

        Map<String, PlayerQuestState> playerStates = states(player.getUniqueId());
        PlayerQuestState previous = playerStates.get(quest.id());
        int completions = previous == null ? 0 : previous.completions();
        PlayerQuestState accepted = new PlayerQuestState(
                quest.id(),
                QuestState.ACTIVE,
                Collections.nCopies(quest.objectives().size(), 0),
                completions,
                System.currentTimeMillis(),
                0L);
        if (!save(player.getUniqueId(), accepted)) {
            plugin.messages().send(player, "storage-error");
            return false;
        }
        playerStates.put(quest.id(), accepted);
        plugin.count("quests.accepted");
        plugin.count("quests.accepted." + quest.id());
        plugin.messages().send(player, "quest-accepted",
                "%quest%", questName(player, quest));
        return true;
    }

    public boolean complete(Player player, QuestDefinition quest) {
        PlayerQuestState state = findState(player.getUniqueId(), quest.id()).orElse(null);
        if (state == null || !state.isActive()) {
            plugin.messages().send(player, "quest-not-active");
            return false;
        }
        if (!isReady(player, quest, state)) {
            plugin.messages().send(player, "quest-not-ready");
            return false;
        }

        PlayerQuestState completed = state.asCompleted(
                Collections.nCopies(quest.objectives().size(), 0),
                System.currentTimeMillis());
        if (!save(player.getUniqueId(), completed)) {
            plugin.messages().send(player, "storage-error");
            return false;
        }
        states(player.getUniqueId()).put(quest.id(), completed);
        plugin.count("quests.completed");
        plugin.count("quests.completed." + quest.id());
        consumeCollectItems(player, quest);
        plugin.messages().send(player, "quest-completed",
                "%quest%", questName(player, quest));
        grantRewards(player, quest);
        return true;
    }

    /**
     * Starts a quest for the player regardless of prerequisites, limits or
     * cooldowns. Used by administration commands.
     */
    public boolean forceAccept(Player player, QuestDefinition quest) {
        Map<String, PlayerQuestState> playerStates = states(player.getUniqueId());
        PlayerQuestState previous = playerStates.get(quest.id());
        int completions = previous == null ? 0 : previous.completions();
        PlayerQuestState accepted = new PlayerQuestState(
                quest.id(),
                QuestState.ACTIVE,
                Collections.nCopies(quest.objectives().size(), 0),
                completions,
                System.currentTimeMillis(),
                0L);
        if (!save(player.getUniqueId(), accepted)) {
            return false;
        }
        playerStates.put(quest.id(), accepted);
        plugin.count("quests.force_accepted");
        return true;
    }

    /**
     * Marks a quest as completed regardless of objective progress, consumes
     * collection items and grants rewards. Used by administration commands.
     */
    public boolean forceComplete(Player player, QuestDefinition quest) {
        Map<String, PlayerQuestState> playerStates = states(player.getUniqueId());
        PlayerQuestState previous = playerStates.get(quest.id());
        long now = System.currentTimeMillis();
        PlayerQuestState base = previous != null && previous.isActive()
                ? previous
                : new PlayerQuestState(
                        quest.id(),
                        QuestState.ACTIVE,
                        Collections.nCopies(quest.objectives().size(), 0),
                        previous == null ? 0 : previous.completions(),
                        now,
                        0L);
        PlayerQuestState completed = base.asCompleted(
                Collections.nCopies(quest.objectives().size(), 0),
                now);
        if (!save(player.getUniqueId(), completed)) {
            return false;
        }
        playerStates.put(quest.id(), completed);
        plugin.count("quests.force_completed");
        consumeCollectItems(player, quest);
        plugin.messages().send(player, "quest-completed",
                "%quest%", questName(player, quest));
        grantRewards(player, quest);
        return true;
    }

    public boolean reset(UUID playerId, String questId) {
        String normalizedQuestId = questId.toLowerCase(java.util.Locale.ROOT);
        try {
            storage.delete(playerId, normalizedQuestId);
        } catch (SQLException exception) {
            plugin.count("errors.storage");
            plugin.getLogger().log(Level.SEVERE,
                    "Could not reset quest '" + normalizedQuestId + "' for " + playerId,
                    exception);
            return false;
        }
        Map<String, PlayerQuestState> playerStates = cache.get(playerId);
        if (playerStates != null) {
            playerStates.remove(normalizedQuestId);
        }
        plugin.count("quests.reset");
        return true;
    }

    public void onEntityKill(Player player, EntityType entityType) {
        advance(player, objective -> objective instanceof QuestObjective.Kill kill
                && kill.entityType() == entityType);
    }

    public void onBlockBreak(Player player, Material material) {
        advance(player, objective -> objective instanceof QuestObjective.BreakBlock block
                && block.material() == material);
    }

    public void onNpcTalk(Player player, String npcId) {
        advance(player, objective -> objective instanceof QuestObjective.TalkNpc talk
                && talk.npcId().equalsIgnoreCase(npcId));
    }

    public void unloadPlayer(UUID playerId) {
        cache.remove(playerId);
    }

    public void clearCache() {
        cache.clear();
    }

    public String questName(CommandSender receiver, QuestDefinition quest) {
        return quest.name().resolve(plugin.localization(), receiver);
    }

    public String prerequisiteNames(CommandSender receiver, QuestDefinition quest) {
        if (quest.prerequisites().isEmpty()) {
            return "-";
        }
        List<String> names = new ArrayList<>(quest.prerequisites().size());
        for (String prerequisiteId : quest.prerequisites()) {
            names.add(plugin.quests().find(prerequisiteId)
                    .map(prerequisite -> questName(receiver, prerequisite))
                    .orElse(prerequisiteId));
        }
        return String.join(", ", names);
    }

    public String objectiveRaw(
            Player viewer,
            QuestDefinition quest,
            PlayerQuestState state,
            int index) {
        return objectiveLine(viewer, quest, state, index);
    }

    /**
     * Returns the current objective progress for an active quest, including
     * inventory-based collection progress. Inactive or missing states return 0.
     */
    public int objectiveProgress(
            Player viewer,
            QuestDefinition quest,
            PlayerQuestState state,
            int index) {
        if (index < 0 || index >= quest.objectives().size()) {
            return 0;
        }
        if (state == null || !state.isActive()) {
            return 0;
        }
        return Math.min(
                quest.objectives().get(index).amount(),
                effectiveProgress(viewer, quest, state, index));
    }

    /**
     * Formats one objective line. Inactive quest states show zero progress;
     * active quests show persisted or inventory-based progress.
     */
    public String objectiveLine(
            Player viewer,
            QuestDefinition quest,
            PlayerQuestState state,
            int index) {
        QuestObjective objective = quest.objectives().get(index);
        int amount = objective.amount();
        int progress = objectiveProgress(viewer, quest, state, index);
        String target = objective.label().resolve(plugin.localization(), viewer);
        String progressValue = String.valueOf(progress);
        String amountValue = String.valueOf(amount);

        return switch (objective) {
            case QuestObjective.Kill ignored -> plugin.messages().text(
                    viewer,
                    "objective-kill",
                    "%target%", target,
                    "%progress%", progressValue,
                    "%amount%", amountValue);
            case QuestObjective.BreakBlock ignored -> plugin.messages().text(
                    viewer,
                    "objective-break-block",
                    "%target%", target,
                    "%progress%", progressValue,
                    "%amount%", amountValue);
            case QuestObjective.CollectItem ignored -> plugin.messages().text(
                    viewer,
                    "objective-collect-item",
                    "%target%", target,
                    "%progress%", progressValue,
                    "%amount%", amountValue);
            case QuestObjective.TalkNpc ignored -> plugin.messages().text(
                    viewer,
                    "objective-talk-npc",
                    "%target%", target,
                    "%progress%", progressValue,
                    "%amount%", amountValue);
        };
    }

    public String formatDuration(CommandSender receiver, long seconds) {
        long remaining = Math.max(0L, seconds);
        long days = remaining / 86400L;
        remaining %= 86400L;
        long hours = remaining / 3600L;
        remaining %= 3600L;
        long minutes = remaining / 60L;
        long secs = remaining % 60L;

        List<String> parts = new ArrayList<>();
        if (days > 0) {
            parts.add(plugin.messages().text(
                    receiver, "duration-days", "%value%", String.valueOf(days)));
        }
        if (hours > 0) {
            parts.add(plugin.messages().text(
                    receiver, "duration-hours", "%value%", String.valueOf(hours)));
        }
        if (minutes > 0) {
            parts.add(plugin.messages().text(
                    receiver, "duration-minutes", "%value%", String.valueOf(minutes)));
        }
        if (secs > 0 || parts.isEmpty()) {
            parts.add(plugin.messages().text(
                    receiver, "duration-seconds", "%value%", String.valueOf(secs)));
        }
        return String.join(" ", parts);
    }

    private void advance(Player player, Predicate<QuestObjective> matches) {
        UUID playerId = player.getUniqueId();
        Map<String, PlayerQuestState> playerStates = states(playerId);
        for (PlayerQuestState snapshot : List.copyOf(playerStates.values())) {
            if (!snapshot.isActive()) {
                continue;
            }
            Optional<QuestDefinition> questOptional = plugin.quests().find(snapshot.questId());
            if (questOptional.isEmpty()) {
                continue;
            }
            QuestDefinition quest = questOptional.get();
            PlayerQuestState current = playerStates.get(quest.id());
            if (current == null || !current.isActive()) {
                continue;
            }
            boolean wasReady = isReady(player, quest, current);
            List<Integer> progress = new ArrayList<>(
                    current.normalizedProgress(quest.objectives().size()));
            boolean changed = false;
            for (int index = 0; index < quest.objectives().size(); index++) {
                QuestObjective objective = quest.objectives().get(index);
                if (!matches.test(objective)) {
                    continue;
                }
                int currentProgress = progress.get(index);
                if (currentProgress >= objective.amount()) {
                    continue;
                }
                progress.set(index, currentProgress + 1);
                changed = true;
                if (plugin.settings().questProgressNotifications()) {
                    PlayerQuestState preview = current.withProgress(progress);
                    notifyProgress(player, quest, preview, index);
                }
            }
            if (!changed) {
                continue;
            }
            PlayerQuestState updated = current.withProgress(progress);
            if (!save(playerId, updated)) {
                plugin.messages().send(player, "storage-error");
                continue;
            }
            playerStates.put(quest.id(), updated);
            plugin.count("quests.progress");
            boolean nowReady = isReady(player, quest, updated);
            if (nowReady && !wasReady) {
                plugin.messages().send(player, "quest-objectives-complete",
                        "%quest%", questName(player, quest));
            }
        }
    }

    private void notifyProgress(
            Player player,
            QuestDefinition quest,
            PlayerQuestState state,
            int index) {
        String objective = objectiveRaw(player, quest, state, index);
        plugin.messages().send(player, "quest-progress",
                "%quest%", questName(player, quest),
                "%objective%", objective);
    }

    private boolean prerequisitesMet(UUID playerId, QuestDefinition quest) {
        for (String prerequisiteId : quest.prerequisites()) {
            PlayerQuestState prerequisite = findState(playerId, prerequisiteId).orElse(null);
            if (prerequisite == null || !prerequisite.isCompleted()) {
                return false;
            }
        }
        return true;
    }

    private long remainingCooldownSeconds(
            QuestDefinition quest,
            PlayerQuestState state,
            long now) {
        long cooldown = quest.cooldownSeconds();
        if (cooldown <= 0L) {
            return 0L;
        }
        long elapsedMillis = Math.max(0L, now - state.completedAt());
        long remainingMillis = cooldown * MILLIS_PER_SECOND - elapsedMillis;
        if (remainingMillis <= 0L) {
            return 0L;
        }
        return (remainingMillis + MILLIS_PER_SECOND - 1L) / MILLIS_PER_SECOND;
    }

    private boolean isReady(Player player, QuestDefinition quest, PlayerQuestState state) {
        if (state == null || !state.isActive()) {
            return false;
        }
        for (int index = 0; index < quest.objectives().size(); index++) {
            int progress = effectiveProgress(player, quest, state, index);
            if (progress < quest.objectives().get(index).amount()) {
                return false;
            }
        }
        return true;
    }

    private int effectiveProgress(
            Player player,
            QuestDefinition quest,
            PlayerQuestState state,
            int index) {
        if (index < 0 || index >= quest.objectives().size()) {
            return 0;
        }
        QuestObjective objective = quest.objectives().get(index);
        if (objective instanceof QuestObjective.CollectItem collect) {
            return Math.min(collect.amount(), countMaterial(player, collect.material()));
        }
        List<Integer> progress = state.normalizedProgress(quest.objectives().size());
        return Math.min(objective.amount(), progress.get(index));
    }

    private int countMaterial(Player player, Material material) {
        int count = 0;
        PlayerInventory inventory = player.getInventory();
        for (ItemStack item : inventory.getContents()) {
            if (item != null && item.getType() == material) {
                count += item.getAmount();
            }
        }
        return count;
    }

    private void consumeCollectItems(Player player, QuestDefinition quest) {
        for (QuestObjective objective : quest.objectives()) {
            if (objective instanceof QuestObjective.CollectItem collect && collect.consume()) {
                removeMaterial(player.getInventory(), collect.material(), collect.amount());
            }
        }
    }

    private void removeMaterial(PlayerInventory inventory, Material material, int amount) {
        int remaining = amount;
        for (int slot = 0; slot < inventory.getSize() && remaining > 0; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType() != material) {
                continue;
            }
            int toRemove = Math.min(item.getAmount(), remaining);
            int left = item.getAmount() - toRemove;
            if (left <= 0) {
                inventory.setItem(slot, null);
            } else {
                item.setAmount(left);
                inventory.setItem(slot, item);
            }
            remaining -= toRemove;
        }
    }

    private void grantRewards(Player player, QuestDefinition quest) {
        for (QuestReward reward : quest.rewards()) {
            switch (reward) {
                case QuestReward.Experience experience -> {
                    player.giveExp(experience.amount());
                    plugin.messages().send(player, "quest-reward-experience",
                            "%amount%", String.valueOf(experience.amount()));
                }
                case QuestReward.Item item -> {
                    giveItem(player, item.material(), item.amount());
                    plugin.messages().send(player, "quest-reward-item",
                            "%amount%", String.valueOf(item.amount()),
                            "%item%", Text.prettyName(item.material().name()));
                }
                case QuestReward.Command command -> runConsoleCommand(player, command.command());
                case QuestReward.Reputation reputation -> {
                    try {
                        Reputation.Track track = plugin.reputation()
                                .resolveTrack(reputation.trackId());
                        int value = plugin.reputation().add(
                                player.getUniqueId(),
                                track.id(),
                                reputation.amount());
                        plugin.messages().send(player, "quest-reward-reputation",
                                "%amount%", Text.signed(reputation.amount()),
                                "%value%", String.valueOf(value),
                                "%reputation%", track.displayName());
                    } catch (SQLException exception) {
                        plugin.count("errors.reward_reputation");
                        plugin.getLogger().log(
                                Level.SEVERE,
                                "Could not update quest reputation reward",
                                exception);
                        plugin.messages().send(player, "quest-reward-reputation-failed");
                    }
                }
            }
        }
    }

    private void giveItem(Player player, Material material, int amount) {
        int maxStack = Math.min(MAX_STACK_SIZE, Math.max(1, material.getMaxStackSize()));
        int remaining = amount;
        while (remaining > 0) {
            int stackSize = Math.min(maxStack, remaining);
            Map<Integer, ItemStack> leftover = player.getInventory()
                    .addItem(new ItemStack(material, stackSize));
            for (ItemStack dropped : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), dropped);
            }
            remaining -= stackSize;
        }
    }

    private void runConsoleCommand(Player player, String rawCommand) {
        String command = rawCommand.replace("%player%", player.getName()).trim();
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        if (command.isEmpty()) {
            return;
        }
        try {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        } catch (RuntimeException exception) {
            plugin.count("errors.reward_command");
            plugin.getLogger().log(Level.WARNING,
                    "Could not execute quest reward command '" + command + "'",
                    exception);
        }
    }

    public Optional<PlayerQuestState> findState(UUID playerId, String questId) {
        return Optional.ofNullable(states(playerId).get(questId.toLowerCase(java.util.Locale.ROOT)));
    }

    private Map<String, PlayerQuestState> states(UUID playerId) {
        Map<String, PlayerQuestState> cached = cache.get(playerId);
        if (cached != null) {
            return cached;
        }
        Map<String, PlayerQuestState> loaded;
        try {
            loaded = new LinkedHashMap<>(storage.loadPlayer(playerId));
        } catch (SQLException exception) {
            plugin.count("errors.storage");
            plugin.getLogger().log(Level.SEVERE,
                    "Could not load quest progress for " + playerId,
                    exception);
            loaded = new LinkedHashMap<>();
        }
        Map<String, PlayerQuestState> previous = cache.putIfAbsent(playerId, loaded);
        return previous == null ? loaded : previous;
    }

    private boolean save(UUID playerId, PlayerQuestState state) {
        try {
            storage.upsert(playerId, state);
            return true;
        } catch (SQLException exception) {
            plugin.count("errors.storage");
            plugin.getLogger().log(Level.SEVERE,
                    "Could not save quest progress for " + playerId,
                    exception);
            return false;
        }
    }
}
