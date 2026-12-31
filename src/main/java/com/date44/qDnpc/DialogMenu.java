package com.date44.qDnpc;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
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
import java.util.List;
import java.util.Optional;

/**
 * Inventory-based dialog menu backed by JSON dialog definitions.
 */
public final class DialogMenu implements Listener {
    private final QDnpc plugin;

    public DialogMenu(QDnpc plugin) {
        this.plugin = plugin;
    }

    public void open(Player viewer, NpcDefinition npc) {
        Optional<DialogDefinition> dialog = plugin.dialogs().find(npc.dialogId());
        if (dialog.isEmpty()) {
            plugin.messages().send(viewer, "dialog-unavailable");
            return;
        }
        openPage(viewer, dialog.get(), dialog.get().startPage(), npc.id());
    }

    public void open(Player viewer, DialogDefinition dialog) {
        openPage(viewer, dialog, dialog.startPage(), "");
    }

    public void openPage(Player viewer, DialogDefinition dialog, String pageId, String npcId) {
        plugin.conversationManager().cancel(viewer.getUniqueId());
        String targetPageId = pageId == null || pageId.isBlank()
                ? dialog.startPage()
                : pageId.toLowerCase(java.util.Locale.ROOT);
        Optional<DialogPage> pageOptional = dialog.page(targetPageId);
        if (pageOptional.isEmpty()) {
            plugin.messages().send(viewer, "dialog-unavailable");
            return;
        }
        DialogPage page = pageOptional.get();
        String contextNpcId = npcId == null ? "" : npcId;
        DialogMenuHolder holder = new DialogMenuHolder(dialog, targetPageId, contextNpcId);
        Inventory inventory = Bukkit.createInventory(
                holder,
                page.size(),
                Text.component(page.title().resolve(plugin.localization(), viewer)));
        holder.setInventory(inventory);

        for (var entry : page.items().entrySet()) {
            inventory.setItem(entry.getKey(), createItem(viewer, entry.getValue()));
        }
        plugin.count("dialogs.menu_opened");
        viewer.openInventory(inventory);
    }

    private ItemStack createItem(Player viewer, DialogItem dialogItem) {
        ItemStack item = new ItemStack(dialogItem.material(), dialogItem.amount());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        meta.displayName(Text.component(
                dialogItem.name().resolve(plugin.localization(), viewer)));
        if (!dialogItem.lore().isEmpty()) {
            List<Component> lore = new ArrayList<>(dialogItem.lore().size());
            for (LocalizedText line : dialogItem.lore()) {
                lore.add(Text.component(line.resolve(plugin.localization(), viewer)));
            }
            meta.lore(lore);
        }
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof DialogMenuHolder holder)) {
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
        Optional<DialogPage> page = holder.dialog().page(holder.pageId());
        if (page.isEmpty()) {
            return;
        }
        Optional<DialogItem> item = page.get().itemAt(event.getRawSlot());
        if (item.isEmpty()) {
            return;
        }
        plugin.actionExecutor().execute(viewer, holder.npcId(), item.get().actions());
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof DialogMenuHolder) {
            event.setCancelled(true);
        }
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder()
                    instanceof DialogMenuHolder) {
                player.closeInventory();
            }
        }
    }

    private static final class DialogMenuHolder implements InventoryHolder {
        private final DialogDefinition dialog;
        private final String pageId;
        private final String npcId;
        private Inventory inventory;

        private DialogMenuHolder(DialogDefinition dialog, String pageId, String npcId) {
            this.dialog = dialog;
            this.pageId = pageId;
            this.npcId = npcId;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        private DialogDefinition dialog() {
            return dialog;
        }

        private String pageId() {
            return pageId;
        }

        private String npcId() {
            return npcId;
        }
    }
}
