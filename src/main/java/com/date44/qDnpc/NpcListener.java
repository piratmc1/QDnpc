package com.date44.qDnpc;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Protects NPC entities, opens dialogs on interaction and tracks quest
 * progress from world events.
 */
public final class NpcListener implements Listener {
    private final QDnpc plugin;

    public NpcListener(QDnpc plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteractAtEntity(PlayerInteractAtEntityEvent event) {
        Entity clicked = event.getRightClicked();
        if (!plugin.npcManager().isNpc(clicked)) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission(QDnpc.PERMISSION_USE)) {
            plugin.messages().send(player, "no-permission");
            return;
        }
        Optional<String> npcId = plugin.npcManager().npcId(clicked);
        if (npcId.isEmpty()) {
            return;
        }
        Optional<NpcDefinition> definition = plugin.npcs().find(npcId.get());
        if (definition.isEmpty()) {
            return;
        }
        NpcDefinition npc = definition.get();
        plugin.count("npc.interactions");
        plugin.count("npc.interactions." + npc.id());
        plugin.questService().onNpcTalk(player, npc.id());
        performAction(player, npc, plugin.interactionResolver().resolve(player, npc));
    }

    private void performAction(Player player, NpcDefinition npc, NpcAction action) {
        switch (action) {
            case NpcAction.OpenQuestBoard ignored ->
                    plugin.questMenu().openList(player, npc.id());
            case NpcAction.StartDialog startDialog ->
                    startDialog(player, npc, startDialog.dialogId());
        }
    }

    private void startDialog(Player player, NpcDefinition npc, String dialogId) {
        String resolvedDialogId = dialogId.isBlank() ? npc.dialogId() : dialogId;
        Optional<DialogDefinition> dialog = plugin.dialogs().find(resolvedDialogId);
        if (dialog.isEmpty()) {
            plugin.messages().send(player, "dialog-unavailable");
            return;
        }
        plugin.conversationManager().play(player, dialog.get(), npc);
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        if (plugin.npcManager().isNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityCombust(EntityCombustEvent event) {
        if (plugin.npcManager().isNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityTarget(EntityTargetEvent event) {
        if (plugin.npcManager().isNpc(event.getEntity())
                || plugin.npcManager().isNpc(event.getTarget())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityTeleport(EntityTeleportEvent event) {
        if (plugin.npcManager().isNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (plugin.npcManager().isNpc(entity)) {
            event.setCancelled(true);
            event.getDrops().clear();
            event.setDroppedExp(0);
            AttributeInstance maxHealth = entity.getAttribute(Attribute.MAX_HEALTH);
            if (maxHealth != null && maxHealth.getValue() > 0.0) {
                entity.setHealth(maxHealth.getValue());
            }
            return;
        }
        Player killer = entity.getKiller();
        if (killer != null) {
            plugin.questService().onEntityKill(killer, entity.getType());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        plugin.questService().onBlockBreak(event.getPlayer(), event.getBlock().getType());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        plugin.questService().unloadPlayer(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        Set<String> ids = new LinkedHashSet<>();
        for (Entity entity : event.getEntities()) {
            plugin.npcManager().npcId(entity).ifPresent(ids::add);
        }
        if (ids.isEmpty()) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (String id : ids) {
                Optional<NpcDefinition> definition = plugin.npcs().find(id);
                if (definition.isPresent()) {
                    plugin.npcManager().reconcileDefinition(definition.get());
                } else {
                    plugin.npcManager().removeNpcEntities(id);
                }
            }
        });
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        Chunk chunk = event.getChunk();
        List<String> ids = new ArrayList<>();
        for (NpcDefinition definition : plugin.npcs().all()) {
            if (!definition.hasLocation()) {
                continue;
            }
            if (!chunk.getWorld().getName().equals(definition.world())) {
                continue;
            }
            int chunkX = ((int) Math.floor(definition.x())) >> 4;
            int chunkZ = ((int) Math.floor(definition.z())) >> 4;
            if (chunkX == chunk.getX() && chunkZ == chunk.getZ()) {
                ids.add(definition.id());
            }
        }
        if (ids.isEmpty()) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (String id : ids) {
                plugin.npcs().find(id).ifPresent(definition ->
                        plugin.npcManager().reconcileDefinition(definition));
            }
        });
    }
}
