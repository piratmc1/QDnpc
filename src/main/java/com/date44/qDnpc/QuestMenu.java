package com.date44.qDnpc;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Dynamic inventory menu that lists quests with their status, shows objective
 * progress and lets players accept and turn in quests.
 */
public final class QuestMenu implements Listener {
    private static final int MENU_SIZE = 54;
    private static final int LIST_PAGE_SIZE = 45;
    private static final int PREVIOUS_SLOT = 48;
    private static final int NEXT_SLOT = 50;
    private static final int CLOSE_SLOT = 53;
    private static final int BACK_SLOT = 45;
    private static final int EMPTY_SLOT = 22;
    private static final int DETAIL_ICON_SLOT = 13;
    private static final int ACCEPT_SLOT = 29;
    private static final int COMPLETE_SLOT = 33;

    private static final String ACTION_QUEST_PREFIX = "quest:";
    private static final String ACTION_ACCEPT_PREFIX = "accept:";
    private static final String ACTION_COMPLETE_PREFIX = "complete:";
    private static final String ACTION_PREVIOUS = "previous";
    private static final String ACTION_NEXT = "next";
    private static final String ACTION_BACK = "back";
    private static final String ACTION_CLOSE = "close";

    private final QDnpc plugin;

    public QuestMenu(QDnpc plugin) {
        this.plugin = plugin;
    }

    public void openList(Player viewer, String npcId) {
        openList(viewer, npcId, 0);
    }

    public void openList(Player viewer, String npcId, int page) {
        plugin.conversationManager().cancel(viewer.getUniqueId());
        String contextNpcId = npcId == null ? "" : npcId.toLowerCase(Locale.ROOT);
        List<QuestDefinition> quests = questsFor(contextNpcId);
        int totalPages = Math.max(1, (quests.size() + LIST_PAGE_SIZE - 1) / LIST_PAGE_SIZE);
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        QuestMenuHolder holder = new QuestMenuHolder(contextNpcId, safePage);
        Optional<NpcDefinition> npc = contextNpcId.isBlank()
                ? Optional.empty()
                : plugin.npcs().find(contextNpcId);
        String title = npc.map(definition -> plugin.messages().text(
                        viewer,
                        "quest-menu-title",
                        "%npc%", definition.name().resolve(plugin.localization(), viewer)))
                .orElseGet(() -> plugin.messages().text(viewer, "quest-menu-title-global"));
        Inventory inventory = Bukkit.createInventory(holder, MENU_SIZE, Text.component(title));
        holder.setInventory(inventory);

        int start = safePage * LIST_PAGE_SIZE;
        int end = Math.min(quests.size(), start + LIST_PAGE_SIZE);
        for (int index = start; index < end; index++) {
            QuestDefinition quest = quests.get(index);
            int slot = index - start;
            inventory.setItem(slot, createQuestItem(viewer, quest));
            holder.setAction(slot, ACTION_QUEST_PREFIX + quest.id());
        }
        if (quests.isEmpty()) {
            inventory.setItem(EMPTY_SLOT, button(viewer, Material.BOOK, "quest-list-empty"));
        }
        if (safePage > 0) {
            inventory.setItem(PREVIOUS_SLOT, button(viewer, Material.ARROW, "quest-button-previous"));
            holder.setAction(PREVIOUS_SLOT, ACTION_PREVIOUS);
        }
        if (safePage + 1 < totalPages) {
            inventory.setItem(NEXT_SLOT, button(viewer, Material.ARROW, "quest-button-next"));
            holder.setAction(NEXT_SLOT, ACTION_NEXT);
        }
        inventory.setItem(CLOSE_SLOT, button(viewer, Material.BARRIER, "quest-button-close"));
        holder.setAction(CLOSE_SLOT, ACTION_CLOSE);
        plugin.count("quests.menu_opened");
        viewer.openInventory(inventory);
    }

    public void openDetail(Player viewer, String npcId, String questId, int page) {
        plugin.conversationManager().cancel(viewer.getUniqueId());
        Optional<QuestDefinition> optional = plugin.quests().find(questId);
        if (optional.isEmpty()) {
            plugin.messages().send(viewer, "quest-unknown", "%quest%", questId);
            return;
        }
        QuestDefinition quest = optional.get();
        QuestStatus status = plugin.questService().status(viewer, quest);
        String contextNpcId = npcId == null ? "" : npcId.toLowerCase(Locale.ROOT);
        QuestMenuHolder holder = new QuestMenuHolder(contextNpcId, page);
        Inventory inventory = Bukkit.createInventory(
                holder,
                MENU_SIZE,
                Text.component(plugin.messages().text(
                        viewer,
                        "quest-detail-title",
                        "%quest%", plugin.questService().questName(viewer, quest))));
        holder.setInventory(inventory);

        inventory.setItem(DETAIL_ICON_SLOT, createDetailItem(viewer, quest, status));
        if (status.availability() == QuestAvailability.AVAILABLE) {
            inventory.setItem(ACCEPT_SLOT, button(viewer, Material.LIME_CONCRETE, "quest-button-accept"));
            holder.setAction(ACCEPT_SLOT, ACTION_ACCEPT_PREFIX + quest.id());
        } else if (status.availability() == QuestAvailability.READY) {
            inventory.setItem(COMPLETE_SLOT, button(viewer, Material.EMERALD_BLOCK, "quest-button-complete"));
            holder.setAction(COMPLETE_SLOT, ACTION_COMPLETE_PREFIX + quest.id());
        }
        inventory.setItem(BACK_SLOT, button(viewer, Material.ARROW, "quest-button-back"));
        holder.setAction(BACK_SLOT, ACTION_BACK);
        inventory.setItem(CLOSE_SLOT, button(viewer, Material.BARRIER, "quest-button-close"));
        holder.setAction(CLOSE_SLOT, ACTION_CLOSE);
        plugin.count("quests.detail_opened");
        viewer.openInventory(inventory);
    }

    private void playQuestDialog(Player viewer, String npcId, String questId, int page) {
        Optional<NpcDefinition> npc = plugin.npcs().find(npcId);
        if (npc.isEmpty()) {
            openDetail(viewer, npcId, questId, page);
            return;
        }
        Optional<QuestDefinition> quest = plugin.quests().find(questId);
        if (quest.isEmpty()) {
            plugin.messages().send(viewer, "quest-unknown", "%quest%", questId);
            return;
        }
        String dialogId = quest.get().dialogId().isBlank()
                ? npc.get().dialogId()
                : quest.get().dialogId();
        Optional<DialogDefinition> dialog = plugin.dialogs().find(dialogId);
        if (dialog.isEmpty()) {
            plugin.messages().send(viewer, "dialog-unavailable");
            return;
        }
        viewer.closeInventory();
        plugin.conversationManager().play(viewer, dialog.get(), npc.get());
    }

    private List<QuestDefinition> questsFor(String npcId) {
        if (!npcId.isBlank()) {
            Optional<NpcDefinition> npc = plugin.npcs().find(npcId);
            if (npc.isPresent()) {
                List<QuestDefinition> quests = new ArrayList<>();
                for (String questId : npc.get().quests()) {
                    plugin.quests().find(questId).ifPresent(quests::add);
                }
                return quests;
            }
        }
        List<QuestDefinition> quests = new ArrayList<>();
        for (QuestDefinition quest : plugin.quests().all()) {
            quests.add(quest);
        }
        return quests;
    }

    private ItemStack createQuestItem(Player viewer, QuestDefinition quest) {
        QuestStatus status = plugin.questService().status(viewer, quest);
        String statusText = plugin.messages().text(
                viewer, statusKey(status.availability()));
        ItemStack item = new ItemStack(quest.icon());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        meta.displayName(Text.component(plugin.messages().text(
                viewer,
                "quest-menu-name",
                "%quest%", plugin.questService().questName(viewer, quest),
                "%status%", statusText)));

        List<String> lore = new ArrayList<>();
        for (LocalizedText line : quest.description()) {
            lore.add(line.resolve(plugin.localization(), viewer));
        }
        if (!lore.isEmpty()) {
            lore.add("");
        }
        lore.add(plugin.messages().text(viewer, "quest-menu-status", "%status%", statusText));
        if (status.availability() == QuestAvailability.COOLDOWN) {
            lore.add(plugin.messages().text(
                    viewer,
                    "quest-menu-cooldown",
                    "%time%", plugin.questService().formatDuration(
                            viewer, status.remainingCooldownSeconds())));
        }
        lore.add(plugin.messages().text(viewer, "quest-menu-click-details"));
        meta.lore(Text.components(lore));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createDetailItem(Player viewer, QuestDefinition quest, QuestStatus status) {
        String statusText = plugin.messages().text(
                viewer, statusKey(status.availability()));
        ItemStack item = new ItemStack(quest.icon());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        meta.displayName(Text.component(plugin.messages().text(
                viewer,
                "quest-menu-name",
                "%quest%", plugin.questService().questName(viewer, quest),
                "%status%", statusText)));

        PlayerQuestState playerState = plugin.questService()
                .findState(viewer.getUniqueId(), quest.id())
                .orElse(null);
        List<String> lore = new ArrayList<>();
        for (LocalizedText line : quest.description()) {
            lore.add(line.resolve(plugin.localization(), viewer));
        }
        if (!lore.isEmpty()) {
            lore.add("");
        }
        lore.add(plugin.messages().text(viewer, "quest-menu-status", "%status%", statusText));
        if (status.availability() == QuestAvailability.COOLDOWN) {
            lore.add(plugin.messages().text(
                    viewer,
                    "quest-menu-cooldown",
                    "%time%", plugin.questService().formatDuration(
                            viewer, status.remainingCooldownSeconds())));
        }
        if (status.availability() == QuestAvailability.READY) {
            lore.add(plugin.messages().text(viewer, "quest-detail-ready"));
        }
        if (!quest.prerequisites().isEmpty()) {
            lore.add(plugin.messages().text(
                    viewer,
                    "quest-detail-prerequisites",
                    "%quests%", plugin.questService().prerequisiteNames(viewer, quest)));
        }
        if (quest.repeatable()) {
            lore.add(plugin.messages().text(viewer, "quest-detail-repeatable"));
        }

        lore.add("");
        lore.add(plugin.messages().text(viewer, "quest-detail-objectives"));
        for (int index = 0; index < quest.objectives().size(); index++) {
            lore.add(plugin.questService().objectiveLine(viewer, quest, playerState, index));
        }

        if (!quest.rewards().isEmpty()) {
            lore.add("");
            lore.add(plugin.messages().text(viewer, "quest-detail-rewards"));
            for (QuestReward reward : quest.rewards()) {
                switch (reward) {
                    case QuestReward.Experience experience -> lore.add(plugin.messages().text(
                            viewer,
                            "quest-detail-reward-experience",
                            "%amount%", String.valueOf(experience.amount())));
                    case QuestReward.Item rewardItem -> lore.add(plugin.messages().text(
                            viewer,
                            "quest-detail-reward-item",
                            "%item%", Text.prettyName(rewardItem.material().name()),
                            "%amount%", String.valueOf(rewardItem.amount())));
                    case QuestReward.Command ignored -> lore.add(
                            plugin.messages().text(viewer, "quest-detail-reward-command"));
                    case QuestReward.Reputation reputation -> lore.add(plugin.messages().text(
                            viewer,
                            "quest-detail-reward-reputation",
                            "%amount%", Text.signed(reputation.amount()),
                            "%reputation%", plugin.reputation()
                                    .resolveTrack(reputation.trackId())
                                    .displayName()));
                }
            }
        }
        meta.lore(Text.components(lore));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack button(Player viewer, Material material, String key) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(plugin.messages().get(viewer, key));
            item.setItemMeta(meta);
        }
        return item;
    }

    private String statusKey(QuestAvailability availability) {
        return "quest-status-" + availability.name().toLowerCase(Locale.ROOT);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof QuestMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player viewer)) {
            return;
        }
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getInventory())) {
            return;
        }
        String action = holder.action(event.getRawSlot());
        if (action == null) {
            return;
        }
        if (ACTION_CLOSE.equals(action)) {
            viewer.closeInventory();
        } else if (ACTION_BACK.equals(action)) {
            openList(viewer, holder.npcId(), holder.page());
        } else if (ACTION_PREVIOUS.equals(action)) {
            openList(viewer, holder.npcId(), holder.page() - 1);
        } else if (ACTION_NEXT.equals(action)) {
            openList(viewer, holder.npcId(), holder.page() + 1);
        } else if (action.startsWith(ACTION_QUEST_PREFIX)) {
            String questId = action.substring(ACTION_QUEST_PREFIX.length());
            if (holder.npcId().isBlank()) {
                openDetail(viewer, holder.npcId(), questId, holder.page());
            } else {
                playQuestDialog(viewer, holder.npcId(), questId, holder.page());
            }
        } else if (action.startsWith(ACTION_ACCEPT_PREFIX)) {
            String questId = action.substring(ACTION_ACCEPT_PREFIX.length());
            plugin.quests().find(questId).ifPresent(quest ->
                    plugin.questService().accept(viewer, quest));
            openDetail(viewer, holder.npcId(), questId, holder.page());
        } else if (action.startsWith(ACTION_COMPLETE_PREFIX)) {
            String questId = action.substring(ACTION_COMPLETE_PREFIX.length());
            plugin.quests().find(questId).ifPresent(quest ->
                    plugin.questService().complete(viewer, quest));
            openDetail(viewer, holder.npcId(), questId, holder.page());
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof QuestMenuHolder) {
            event.setCancelled(true);
        }
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder()
                    instanceof QuestMenuHolder) {
                player.closeInventory();
            }
        }
    }

    private static final class QuestMenuHolder implements InventoryHolder {
        private final String npcId;
        private final int page;
        private final Map<Integer, String> actions = new HashMap<>();
        private Inventory inventory;

        private QuestMenuHolder(String npcId, int page) {
            this.npcId = npcId;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        private String npcId() {
            return npcId;
        }

        private int page() {
            return page;
        }

        private void setAction(int slot, String action) {
            actions.put(slot, action);
        }

        private String action(int slot) {
            return actions.get(slot);
        }
    }
}
