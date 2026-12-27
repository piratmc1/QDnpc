package com.date44.qDnpc;

import com.date44.mCore.MCore;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Stores player quest progress in the shared MCore SQLite database.
 */
public final class QuestStorage {
    private static final String CREATE_TABLE_SQL = """
            CREATE TABLE IF NOT EXISTS qdnpc_player_quests (
                player_uuid TEXT NOT NULL,
                quest_id TEXT NOT NULL,
                state TEXT NOT NULL,
                progress TEXT NOT NULL,
                completions INTEGER NOT NULL DEFAULT 0,
                accepted_at INTEGER NOT NULL DEFAULT 0,
                completed_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (player_uuid, quest_id)
            )
            """;
    private static final String SELECT_PLAYER_SQL = """
            SELECT quest_id, state, progress, completions, accepted_at, completed_at
            FROM qdnpc_player_quests
            WHERE player_uuid = ?
            """;
    private static final String UPSERT_SQL = """
            INSERT INTO qdnpc_player_quests (
                player_uuid, quest_id, state, progress, completions, accepted_at, completed_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(player_uuid, quest_id) DO UPDATE SET
                state = excluded.state,
                progress = excluded.progress,
                completions = excluded.completions,
                accepted_at = excluded.accepted_at,
                completed_at = excluded.completed_at
            """;
    private static final String DELETE_SQL =
            "DELETE FROM qdnpc_player_quests WHERE player_uuid = ? AND quest_id = ?";
    private static final Type PROGRESS_TYPE = new TypeToken<List<Integer>>() {
    }.getType();

    private final MCore.Database database;
    private final Logger logger;

    public QuestStorage(MCore core, Logger logger) throws SQLException {
        this.database = core.database();
        this.logger = logger;
        database.execute(CREATE_TABLE_SQL);
    }

    public Map<String, PlayerQuestState> loadPlayer(UUID playerId) throws SQLException {
        Map<String, PlayerQuestState> states = new LinkedHashMap<>();
        database.query(SELECT_PLAYER_SQL, statement -> statement.setString(1, playerId.toString()),
                results -> {
                    while (results.next()) {
                        String questId = results.getString("quest_id");
                        QuestState state = parseState(results.getString("state"));
                        if (questId == null || questId.isBlank() || state == null) {
                            logger.warning("Skipped an invalid quest progress row for " + playerId);
                            continue;
                        }
                        states.put(
                                questId.toLowerCase(Locale.ROOT),
                                new PlayerQuestState(
                                        questId.toLowerCase(Locale.ROOT),
                                        state,
                                        parseProgress(results.getString("progress"), questId),
                                        results.getInt("completions"),
                                        results.getLong("accepted_at"),
                                        results.getLong("completed_at")));
                    }
                });
        return states;
    }

    public void upsert(UUID playerId, PlayerQuestState state) throws SQLException {
        database.update(UPSERT_SQL, statement -> {
            statement.setString(1, playerId.toString());
            statement.setString(2, state.questId());
            statement.setString(3, state.state().name());
            statement.setString(4, JsonFiles.gson().toJson(state.progress()));
            statement.setInt(5, state.completions());
            statement.setLong(6, state.acceptedAt());
            statement.setLong(7, state.completedAt());
        });
    }

    public void delete(UUID playerId, String questId) throws SQLException {
        database.update(DELETE_SQL, statement -> {
            statement.setString(1, playerId.toString());
            statement.setString(2, questId);
        });
    }

    private QuestState parseState(String rawState) {
        if (rawState == null || rawState.isBlank()) {
            return null;
        }
        try {
            return QuestState.valueOf(rawState.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private List<Integer> parseProgress(String rawProgress, String questId) {
        if (rawProgress == null || rawProgress.isBlank()) {
            return List.of();
        }
        try {
            List<Integer> parsed = JsonFiles.gson().fromJson(rawProgress, PROGRESS_TYPE);
            if (parsed == null) {
                return List.of();
            }
            List<Integer> sanitized = new ArrayList<>(parsed.size());
            for (Integer value : parsed) {
                sanitized.add(value == null ? 0 : Math.max(0, value));
            }
            return List.copyOf(sanitized);
        } catch (JsonParseException exception) {
            logger.log(Level.WARNING,
                    "Could not parse progress JSON for quest '" + questId + "'", exception);
            return List.of();
        }
    }
}
