package com.date44.qDnpc;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Handles /quests and opens the player's quest journal.
 */
public final class QuestsCommand implements CommandExecutor {
    private final QDnpc plugin;

    public QuestsCommand(QDnpc plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "player-only");
            return true;
        }
        if (!player.hasPermission(QDnpc.PERMISSION_USE)) {
            plugin.messages().send(player, "no-permission");
            return true;
        }
        plugin.questMenu().openList(player, "");
        return true;
    }
}
