package com.date44.qDnpc;

import com.date44.mCore.Localization;
import com.date44.mCore.MCore;
import com.date44.mCore.PluginMessages;
import com.date44.mCore.Reputation;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Level;

/**
 * QDnpc adds configurable NPCs, inventory dialogs and quests backed by MCore.
 */
public final class QDnpc extends JavaPlugin {
    public static final String PERMISSION_USE = "qdnpc.use";
    public static final String PERMISSION_ADMIN = "qdnpc.admin";

    private static final String NAMESPACE = "qdnpc";
    private static final List<String> DEFAULT_CONTENT_RESOURCES = List.of(
            "quests/first_steps.json",
            "dialogs/guard.json",
            "npcs/guard.json");

    private MCore core;
    private PluginSettings settings;
    private PluginMessages messages;
    private QuestRegistry quests;
    private DialogRegistry dialogs;
    private NpcRegistry npcs;
    private QuestStorage storage;
    private QuestService questService;
    private ConversationManager conversationManager;
    private DialogMenu dialogMenu;
    private QuestMenu questMenu;
    private DialogActionExecutor actionExecutor;
    private NpcManager npcManager;
    private NpcInteractionResolver interactionResolver;
    private QuestJournalService questJournal;

    @Override
    public void onEnable() {
        if (!(Bukkit.getPluginManager().getPlugin("MCore") instanceof MCore mCore)) {
            getLogger().severe("MCore is required for QDnpc.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        core = mCore;
        core.permissions().register(this, PERMISSION_USE, PERMISSION_ADMIN);

        boolean firstRun = !getDataFolder().exists();
        saveDefaultConfig();
        if (firstRun) {
            saveDefaultContent();
        }

        try {
            storage = new QuestStorage(core, getLogger());
        } catch (SQLException exception) {
            getLogger().log(Level.SEVERE, "Could not initialize QDnpc quest storage.", exception);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        questService = new QuestService(this, storage);
        actionExecutor = new DialogActionExecutor(this);
        conversationManager = new ConversationManager(this);
        dialogMenu = new DialogMenu(this);
        questMenu = new QuestMenu(this);
        npcManager = new NpcManager(this);
        interactionResolver = new NpcInteractionResolver(this);
        questJournal = new QuestJournalService(this);

        registerCommands();
        registerListeners();
        reloadPlugin();
        core.services().register(QuestJournal.class, questJournal);
        getLogger().info("QDnpc enabled with " + quests.ids().size() + " quest(s), "
                + dialogs.ids().size() + " dialog(s) and "
                + npcs.ids().size() + " NPC(s).");
    }

    @Override
    public void onDisable() {
        if (core != null && questJournal != null) {
            core.services().unregister(QuestJournal.class, questJournal);
        }
        questJournal = null;
        if (conversationManager != null) {
            conversationManager.cancelAll();
        }
        if (dialogMenu != null) {
            dialogMenu.closeAll();
        }
        if (questMenu != null) {
            questMenu.closeAll();
        }
        if (questService != null) {
            questService.clearCache();
        }
        if (core != null) {
            core.metrics().clear(this);
        }
    }

    private void saveDefaultContent() {
        for (String resource : DEFAULT_CONTENT_RESOURCES) {
            File target = new File(getDataFolder(), resource);
            if (target.exists()) {
                continue;
            }
            try {
                saveResource(resource, false);
            } catch (IllegalArgumentException exception) {
                getLogger().warning("Bundled resource '" + resource + "' is missing.");
            }
        }
    }

    private void registerCommands() {
        PluginCommand command = getCommand("qdnpc");
        if (command == null) {
            getLogger().warning("Command 'qdnpc' is not defined in plugin.yml.");
        } else {
            QDnpcCommand executor = new QDnpcCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        PluginCommand questsCommand = getCommand("quests");
        if (questsCommand == null) {
            getLogger().warning("Command 'quests' is not defined in plugin.yml.");
        } else {
            questsCommand.setExecutor(new QuestsCommand(this));
        }
    }

    private void registerListeners() {
        PluginManager manager = Bukkit.getPluginManager();
        manager.registerEvents(conversationManager, this);
        manager.registerEvents(dialogMenu, this);
        manager.registerEvents(questMenu, this);
        manager.registerEvents(new NpcListener(this), this);
    }

    /**
     * Reloads config.yml and all JSON content, clears cached quest states,
     * closes open menus and reconciles NPC entities.
     */
    public void reloadPlugin() {
        reloadConfig();
        settings = PluginSettings.load(getConfig(), getLogger());
        messages = core.localization().forPlugin(NAMESPACE, getConfig());
        dialogs = DialogRegistry.load(
                new File(getDataFolder(), "dialogs"),
                settings.dialogDisplay(),
                getLogger());
        quests = QuestRegistry.load(
                new File(getDataFolder(), "quests"),
                dialogs,
                core.reputation(),
                getLogger());
        npcs = NpcRegistry.load(
                new File(getDataFolder(), "npcs"),
                settings.defaultNpcType(),
                dialogs,
                quests,
                getLogger());
        questService.clearCache();
        conversationManager.cancelAll();
        dialogMenu.closeAll();
        questMenu.closeAll();
        npcManager.syncAll();
        registerMetricsGauges();
    }

    private void registerMetricsGauges() {
        core.metrics().clearGauges(this);
        core.metrics().registerGauge(this, "npcs", () -> npcs == null ? 0 : npcs.ids().size());
        core.metrics().registerGauge(
                this,
                "dialogs",
                () -> dialogs == null ? 0 : dialogs.ids().size());
        core.metrics().registerGauge(
                this,
                "quests",
                () -> quests == null ? 0 : quests.ids().size());
        core.metrics().registerGauge(
                this,
                "conversations.active",
                () -> conversationManager == null ? 0 : conversationManager.activeCount());
    }

    void count(String metric) {
        if (core != null) {
            core.metrics().increment(this, metric);
        }
    }

    void count(String metric, long delta) {
        if (core != null && delta != 0) {
            core.metrics().add(this, metric, delta);
        }
    }

    public Localization localization() {
        return core.localization();
    }

    public PluginMessages messages() {
        return messages;
    }

    public Reputation reputation() {
        return core.reputation();
    }

    public PluginSettings settings() {
        return settings;
    }

    public QuestRegistry quests() {
        return quests;
    }

    public DialogRegistry dialogs() {
        return dialogs;
    }

    public NpcRegistry npcs() {
        return npcs;
    }

    public QuestService questService() {
        return questService;
    }

    public DialogMenu dialogMenu() {
        return dialogMenu;
    }

    public ConversationManager conversationManager() {
        return conversationManager;
    }

    public QuestMenu questMenu() {
        return questMenu;
    }

    public DialogActionExecutor actionExecutor() {
        return actionExecutor;
    }

    public NpcManager npcManager() {
        return npcManager;
    }

    public NpcInteractionResolver interactionResolver() {
        return interactionResolver;
    }
}
