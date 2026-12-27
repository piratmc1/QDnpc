package com.date44.qDnpc;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;

import java.util.Locale;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * General plugin settings loaded from config.yml.
 */
public record PluginSettings(
        boolean autoSpawnNpcs,
        EntityType defaultNpcType,
        DialogMode dialogDisplay,
        boolean questProgressNotifications,
        int maxActiveQuests) {
    private static final EntityType FALLBACK_NPC_TYPE = EntityType.VILLAGER;

    public static PluginSettings load(FileConfiguration config, Logger logger) {
        boolean autoSpawnNpcs = config.getBoolean("settings.auto-spawn-npcs", true);
        EntityType defaultNpcType = readNpcType(config, logger);
        DialogMode dialogDisplay = readDialogDisplay(config, logger);
        boolean notifications = config.getBoolean(
                "settings.quest-progress-notifications", true);
        int maxActiveQuests = config.getInt("settings.max-active-quests", 0);
        if (maxActiveQuests < 0) {
            logger.warning("settings.max-active-quests must be zero or greater; using 0 (unlimited).");
            maxActiveQuests = 0;
        }
        return new PluginSettings(
                autoSpawnNpcs,
                defaultNpcType,
                dialogDisplay,
                notifications,
                maxActiveQuests);
    }

    private static DialogMode readDialogDisplay(FileConfiguration config, Logger logger) {
        String configured = config.getString(
                "settings.dialog-display", "WINDOW").trim();
        Optional<DialogMode> mode = DialogMode.fromString(configured);
        if (mode.isPresent()) {
            return mode.get();
        }
        logger.warning("settings.dialog-display '" + configured
                + "' must be CHAT, ACTION_BAR or WINDOW; using WINDOW.");
        return DialogMode.WINDOW;
    }

    private static EntityType readNpcType(FileConfiguration config, Logger logger) {
        String configured = config.getString(
                "settings.default-npc-entity-type", "MANNEQUIN").trim();
        EntityType type = null;
        if (!configured.isBlank()) {
            try {
                type = EntityType.valueOf(configured.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // Reported below with the configured value.
            }
        }
        if (!isSupportedNpcType(type)) {
            logger.warning("settings.default-npc-entity-type '" + configured
                    + "' is not a supported living entity; using " + FALLBACK_NPC_TYPE + ".");
            return FALLBACK_NPC_TYPE;
        }
        return type;
    }

    public static boolean isSupportedNpcType(EntityType type) {
        return type != null
                && type.isSpawnable()
                && type.isAlive()
                && type.getEntityClass() != null
                && LivingEntity.class.isAssignableFrom(type.getEntityClass());
    }
}
