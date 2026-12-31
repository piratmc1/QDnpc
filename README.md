# QDnpc

**QDnpc** is an NPC, dialog and quest plugin for Minecraft servers running Paper.

The plugin lets administrators create NPCs with dialog conversations in the native Minecraft dialog screen, in chat or in the action bar, and with inventory-based menus, define quests with objectives and rewards, and lets players accept quests from NPCs and turn them in through a quest menu. All player messages are localized through MCore.

## Features

- **Configurable NPCs** — Define NPCs in JSON files with an entity type, localized name, dialog, quest list, optional skin and description, and optional saved location.
- **Mannequin Support** — NPCs default to Paper's `MANNEQUIN` entity with immovable bodies and optional skins; any living entity type can be configured instead.
- **NPC Protection** — NPC entities are persistent, silent, invulnerable, non-collidable and protected from damage, fire, targeting, teleportation and death drops.
- **Selectable Conversation Display** — Show sequential dialogue lines in the native Minecraft/Paper dialog screen (`showDialog`) with **Next**/**Continue**/**Close** buttons, in chat, or in the action bar above the hotbar. Choose `WINDOW`, `CHAT` or `ACTION_BAR` globally in `config.yml` or per dialog in JSON.
- **Timed Conversations** — In `CHAT` and `ACTION_BAR` modes lines use DeluxeMenus-style absolute `delay`/`<delay=N>` ticks and `end-delay`, with speaker formatting, sounds, actions, placeholders and optional menu opening.
- **Inventory Dialogs** — Build inventory menus from JSON with configurable pages, slots, items, localized names and lore, opened after the conversation or directly.
- **Dialog Actions** — Open other dialogs, open the quest menu, accept or complete quests, send messages, run commands, play sounds or close the menu.
- **Dynamic Quest Menu** — Shows quest availability, objectives, progress, rewards and Accept/Complete buttons; `/quests` opens the full quest journal.
- **Context-Aware NPC Interactions** — Optional prioritized NPC interaction rules choose between opening the NPC quest board, starting a dialog or using the fallback based on quest status, permissions and nested conditions.
- **Quest Journal API** — Publishes read-only, player-specific quest snapshots through MCore services so optional UI plugins such as DMChat can show the quest journal without depending on QDnpc internals. The same snapshots feed the DMChat quest journal screen; `/quests` remains QDnpc's own quest menu.
- **Quest Objectives** — Kill entities, break blocks, collect items from the player's inventory and talk to NPCs.
- **Quest Rewards** — Experience, items, console commands with `%player%`, and signed changes to configurable MCore reputation tracks (for example factions or cities; each track has its own bounds and default).
- **Prerequisites, Repeatable Quests and Cooldowns** — Control quest unlock order and repeatable quest timing.
- **Localized Content and Messages** — Dialog and quest content supports per-language values; plugin messages come from MCore language files.
- **Shared SQLite Storage** — Player quest progress is stored through MCore in `plugins/MCore/mcore.db`.
- **Metrics** — Reports counters for NPC interactions, dialogs, quests, menus and errors (`quests.accepted`, `quests.completed`, `dialogs.started`, `errors.storage`, and more) and gauges (`npcs`, `dialogs`, `quests`, `conversations.active`) to MCore's metrics endpoint (`GET /metrics`).

## Requirements

- Paper server compatible with plugin API `26.3`.
- Java 25.
- MCore installed and enabled before QDnpc.

## Permissions

| Permission | Default | Description |
|---|---|---|
| `qdnpc.use` | `true` | Allows interacting with NPCs and opening the quest journal with `/quests`. |
| `qdnpc.admin` | `op` | Allows using `/qdnpc` to reload content, manage NPCs, quests and open or play dialogs. |

## Commands

| Command | Permission | Description |
|---|---|---|
| `/quests` | `qdnpc.use` | Opens the player's quest journal. |
| `/qdnpc reload` | `qdnpc.admin` | Reloads `config.yml` and all NPC, dialog and quest JSON files and reconciles NPC entities. |
| `/qdnpc npc list` | `qdnpc.admin` | Lists configured NPCs with their type, dialog, quests and saved location. |
| `/qdnpc npc spawn <id>` | `qdnpc.admin` | Spawns the NPC at its saved location. If no location is saved yet, the executing player's location is written to the NPC JSON file. |
| `/qdnpc npc remove <id>` | `qdnpc.admin` | Removes all spawned entities of the NPC and deletes its JSON definition file. |
| `/qdnpc quest list` | `qdnpc.admin` | Lists configured quests and their objective counts. |
| `/qdnpc quest give <player> <quest>` | `qdnpc.admin` | Starts the quest for an online player, ignoring prerequisites, limits and cooldowns. |
| `/qdnpc quest complete <player> <quest>` | `qdnpc.admin` | Completes the quest for an online player, consumes collection items and grants rewards. |
| `/qdnpc quest reset <player> <quest>` | `qdnpc.admin` | Deletes the player's saved state and progress for the quest. |
| `/qdnpc dialog open <player> <dialog>` | `qdnpc.admin` | Opens the dialog inventory menu for an online player. If the dialog has no pages, starts its dialog conversation (window, chat or action bar according to its display mode) instead. |
| `/qdnpc dialog play <player> <dialog>` | `qdnpc.admin` | Starts the dialog conversation using the dialog's display mode for an online player, then opens its menu if pages are defined. |

`/qdnpc` supports tab completion for subcommands, NPC ids, quest ids, dialog ids and online player names.

## Configuration

`plugins/QDnpc/config.yml`:

```yaml
# Spawns and restores configured NPCs automatically when their chunks load.
settings:
  auto-spawn-npcs: true

  # Default entity type for NPCs without "entity-type".
  default-npc-entity-type: MANNEQUIN

  # How dialog lines are shown: WINDOW uses the native Paper dialog screen,
  # CHAT sends lines to chat, ACTION_BAR shows lines above the hotbar.
  # A dialog JSON file can override this with "display".
  dialog-display: WINDOW

  # Sends a message to players whenever a quest objective advances.
  quest-progress-notifications: true

  # Maximum number of active quests per player. 0 means unlimited.
  max-active-quests: 0
```

- `auto-spawn-npcs` — when `true`, NPCs with a saved location are spawned or restored when their chunk loads and duplicates are removed. When `false`, existing NPC entities are kept if valid, but missing NPCs are not restored automatically.
- `default-npc-entity-type` — entity type used when an NPC JSON file has no `entity-type`. Must be a spawnable living entity. Default: `MANNEQUIN`; an invalid value logs a warning and falls back to `VILLAGER`.
- `dialog-display` — default display mode for dialog `lines`: `WINDOW` (native Paper dialog screen), `CHAT` or `ACTION_BAR`. Default: `WINDOW`; invalid values log a warning and fall back to `WINDOW`. A dialog can override this with its `display` field.
- `quest-progress-notifications` — sends a chat message whenever an active quest objective advances.
- `max-active-quests` — maximum number of simultaneous active quests per player; `0` means unlimited.

Player-facing messages are loaded from the shared MCore language files (`plugins/MCore/lang/<code>.yml`, section `qdnpc`). Optional per-plugin overrides can be added under `messages.<key>` in `config.yml`; they take precedence over the shared translations.

On first startup QDnpc copies example files to `plugins/QDnpc/quests/first_steps.json`, `plugins/QDnpc/dialogs/guard.json` and `plugins/QDnpc/npcs/guard.json`. The example NPC has no saved location; run `/qdnpc npc spawn guard` in-game to place it. Interacting with the example NPC opens its quest board while `first_steps` is available for the player; selecting `first_steps` starts the linked `guard` dialog conversation, which uses the configured display mode and then opens its menu. When no configured quest is currently obtainable, interacting falls back to the NPC's default dialog.

### Content Files

NPCs, dialogs and quests are loaded from separate JSON files in `plugins/QDnpc/npcs/`, `plugins/QDnpc/dialogs/` and `plugins/QDnpc/quests/`. The file name (without `.json`) is the id used by commands and references; ids are case-insensitive. Invalid files are logged and skipped during reload.

A **localized text** value is either a plain string or a language object, for example `"Hello"` or `{"en": "Hello", "ru": "Привет"}`. Resolution uses the player's language, then `default-language` from MCore, then `en`, then any available value. Strings support `&` color codes. Description and lore fields accept either a single localized text or an array of localized texts.

#### NPC JSON (`npcs/<id>.json`)

```json
{
  "name": {"en": "&6Royal Guard", "ru": "&6Королевский стражник"},
  "dialog": "guard",
  "quests": ["first_steps"],
  "entity-type": "MANNEQUIN",
  "skin": "Steve",
  "description": {"en": "&7Guard of the capital", "ru": "&7Стражник столицы"},
  "glow": false,
  "interactions": [
    {
      "priority": 100,
      "conditions": [
        {"type": "QUEST_STATUS", "quest": "first_steps", "status": "ACTIVE"}
      ],
      "type": "START_DIALOG",
      "dialog": "guard"
    }
  ],
  "location": {
    "world": "world",
    "x": 100.5,
    "y": 65.0,
    "z": -20.5,
    "yaw": 0.0,
    "pitch": 0.0
  }
}
```

- `name` — localized NPC name (defaults to the id in title case).
- `dialog` — required id of an existing dialog.
- `quests` — list of quest ids shown in this NPC's quest menu; unknown quest ids are logged and skipped.
- `entity-type` — optional living entity type; defaults to `settings.default-npc-entity-type`.
- `skin` — optional player name used as the Mannequin skin (up to 16 characters); `description` is the optional Mannequin description.
- `glow` — optional glowing outline, default `false`.
- `interactions` — optional prioritized interaction rules evaluated when a player interacts with the NPC. Higher `priority` values are checked first (default `0`); rules with equal priority keep their JSON order. All `conditions` must match (an empty or omitted list matches every player). Each rule has an action `type`:
  - `OPEN_QUEST_BOARD` — opens this NPC's quest board.
  - `START_DIALOG` — starts a dialog conversation; optional `dialog` is an existing dialog id, otherwise the NPC's default dialog is used.
- `location` — optional saved spawn location; written automatically by `/qdnpc npc spawn <id>` when missing.

Interaction conditions are objects with a `type`:

| Type | Fields | Matches when |
|---|---|---|
| `QUEST_STATUS` | `quest`, and `status` or `statuses` | The player's quest availability is one of the listed states: `LOCKED`, `AVAILABLE`, `ACTIVE`, `READY`, `COMPLETED` or `COOLDOWN`. |
| `HAS_AVAILABLE_QUEST` | — | At least one quest in this NPC's `quests` list is `AVAILABLE` for the player. |
| `PERMISSION` | `permission` | The player has the given permission node. |
| `ALL` | `conditions` (object or array) | Every nested condition matches. |
| `ANY` | `conditions` (object or array) | At least one nested condition matches. |
| `NOT` | `condition` (object) | The nested condition does not match. |

`conditions` on a rule and in `ALL`/`ANY` accepts either a single condition object or an array. For example, a guard can proactively start a story dialog for a player whose quest is active, while another rule opens the quest board only for players with a permission:

```json
{
  "interactions": [
    {
      "priority": 100,
      "conditions": [
        {"type": "QUEST_STATUS", "quest": "first_steps", "statuses": ["ACTIVE", "READY"]}
      ],
      "type": "START_DIALOG",
      "dialog": "guard"
    },
    {
      "priority": 50,
      "conditions": {"type": "PERMISSION", "permission": "qdnpc.use"},
      "type": "OPEN_QUEST_BOARD"
    }
  ]
}
```

If no interaction rule matches, the default context-aware behavior applies: when at least one quest in the NPC's `quests` list is `AVAILABLE` for the player, the NPC opens its quest board; otherwise the NPC starts its default dialog. Unknown quest ids, dialog ids or quest statuses in a rule make that NPC file invalid; the error is logged and the NPC is skipped. NPC entities are tagged in their persistent data container with `qdnpc:npc_id`. NPCs are matched to definitions by that tag and entity type; stale or duplicate NPC entities are removed automatically on reload and when chunks load.

#### Dialog JSON (`dialogs/<id>.json`)

A dialog file can contain `lines` (a conversation), `pages` (a GUI menu) or both. The optional `display` field chooses how `lines` are shown for this dialog: `WINDOW` (native Paper dialog screen), `CHAT` or `ACTION_BAR`; when omitted, `settings.dialog-display` from `config.yml` is used. When a player interacts with an NPC, matching `interactions` rules choose the action; otherwise the NPC opens its quest board if it has an `AVAILABLE` quest for the player, or starts its default dialog. Selecting a quest in the NPC's quest board starts the quest's `dialog` (or the NPC's `dialog` when the quest has none). Opening the dialog again restarts the conversation.

```json
{
  "title": {"en": "&8Royal Guard", "ru": "&8Королевский стражник"},
  "display": "WINDOW",
  "format": "&8[&f%speaker%&8] &7» %text%",
  "end-delay": 20,
  "open-menu-after-lines": true,
  "lines": [
    {
      "speaker": "%player_name%",
      "text": {"en": "Hello! How can I settle in faster?", "ru": "Здравствуйте! Как тут можно поскорее освоиться?"},
      "delay": 20,
      "actions": [{"type": "SOUND", "sound": "entity.villager.yes"}]
    },
    "[message] &8[&f%player_name%&8] &7» Thanks!<delay=40><sound=entity.villager.yes>",
    {
      "speaker": {"en": "Royal Guard", "ru": "Королевский стражник"},
      "text": {"en": "Explore the island first.", "ru": "Сначала исследуй остров."},
      "delay": 60,
      "sound": "entity.villager.yes",
      "actions": [{"type": "SOUND", "sound": "entity.experience_orb.pickup"}]
    },
    {"text": {"en": "&8[&6&lQuest&8]", "ru": "&8[&6&lЗадание&8]"}, "delay": 80},
    {"text": {"en": "&7Find the library.", "ru": "&7Найти библиотеку."}, "delay": 80}
  ],
  "actions": [{"type": "SOUND", "sound": "entity.experience_orb.pickup"}],
  "start-page": "main",
  "pages": {
    "main": {
      "title": {"en": "&8Royal Guard", "ru": "&8Королевский стражник"},
      "size": 27,
      "items": [
        {
          "slot": 11,
          "material": "WRITABLE_BOOK",
          "name": {"en": "&eQuests", "ru": "&eКвесты"},
          "lore": [{"en": "&7View available quests.", "ru": "&7Посмотреть доступные квесты."}],
          "amount": 1,
          "actions": [{"type": "OPEN_QUESTS"}]
        }
      ]
    }
  }
}
```

**Conversation (`lines`)**

- `display` — optional conversation display mode for this dialog: `WINDOW`, `CHAT` or `ACTION_BAR` (case-insensitive). Defaults to `settings.dialog-display` (`WINDOW`).
- `lines` — ordered list of conversation lines; at least one of `lines` or `pages` is required.
- A line is either a string or an object:
  - String line uses DeluxeMenus-style syntax: optional `[message]` prefix, `&` color codes, inline `<delay=N>` tags and `<sound=key>` tags (tags are stripped from the shown text). Supports `%player%`, `%player_name%` and `%npc%` placeholders.
  - Object line fields: `text` (required localized text), `speaker` (optional localized text), `delay` (non-negative absolute ticks from the start of the conversation, default `0`), `sound` (optional sound key) and `actions` (optional action object or array executed after the line is shown). Every line can have `actions`, including player lines where `speaker` is `%player_name%` or a localized player name. String lines cannot carry `actions`; use the object form for that.
- `delay`/`<delay=N>` are **absolute ticks from the start of the conversation** (DeluxeMenus-style, 20 ticks = 1 second), not pauses between consecutive lines; if a line has a smaller delay than the previous line, it is shown at the previous line's time so order is preserved. Delays are used only in `CHAT` and `ACTION_BAR` modes and ignored in `WINDOW` mode.
- When `speaker` is present, the line is formatted with `format` (localized, default `&8[&f%speaker%&8] &7» %text%`): `%speaker%` and `%text%` are replaced with the resolved values. Plain object lines without `speaker` are shown as-is.
- `%player%` and `%player_name%` are replaced with the viewer's name; `%npc%` is replaced with the localized NPC name when played from an NPC.
- **`WINDOW` mode**: lines are shown in the native Minecraft dialog screen. The body accumulates all lines up to the current one and a **Next** button advances to the next line. On the last line:
  - If `pages` exist and `open-menu-after-lines` is `true`, the dialog shows **Continue** (runs root `actions`, closes the native dialog and opens the menu) and **Close** (cancels without opening the menu).
  - Otherwise it shows **Close**, which runs root `actions` and closes the native dialog.
  - Line sounds and `actions` run after their line is shown; a line action that stops the chain (`OPEN_DIALOG`, `OPEN_QUESTS`, `CLOSE`) closes the dialog and skips remaining steps and automatic menu opening. Closing the native dialog with Escape leaves no pending steps.
- **`CHAT` mode**: each line is sent to chat at its scheduled tick; the first line with no delay is sent on the next tick. After the last line, the plugin waits `end-delay` ticks, runs root `actions` and then opens the menu if `open-menu-after-lines` is `true` and `pages` exist. Line sounds and `actions` run after the line is sent; a line action that stops the chain cancels the remaining lines and skips automatic menu opening.
- **`ACTION_BAR` mode**: same scheduling, delay and finish behavior as `CHAT`, but each line is displayed in the action bar above the hotbar (`sendActionBar`) instead of chat.
- `end-delay` — ticks to wait after the last line before root `actions` and menu opening in `CHAT` and `ACTION_BAR` modes (default `20`, must be `>= 0`); ignored in `WINDOW` mode.
- Root `actions` run when the conversation finishes: via **Continue**/**Close** in `WINDOW`, or after `end-delay` in `CHAT`/`ACTION_BAR`.
- `open-menu-after-lines` — whether to open the menu from `pages` after the conversation (default `true`).
- Conversations are cancelled when the player quits, when the dialog is reloaded or the plugin is disabled, when an inventory menu is opened, or when the conversation is restarted. Timed lines and pending finish tasks are cancelled in that case.

**Menu (`pages`)**

- `title` — fallback dialog title; `start-page` defaults to the page `main` or the first defined page.
- Page `size` must be 9–54 and a multiple of 9 (default `27`); item `slot` must be inside the page.
- Item fields: `material` (required item material), `name`, `lore`, `amount` (1–64, default `1`), and optional `actions` (a single action object or an array).
- Action types usable in page items, per-line `lines[].actions`, root `actions`, or as a single action object / array:
  - `OPEN_DIALOG` — `dialog` and optional `page`.
  - `OPEN_QUESTS` — opens the quest menu for the current NPC (or the global quest journal if no NPC context).
  - `ACCEPT_QUEST` / `COMPLETE_QUEST` — `quest` id.
  - `MESSAGE` — `text` (localized text) sent to the player.
  - `COMMAND` — `command` (optional `as-console`, default `false`); `%player%` is replaced with the player name.
  - `SOUND` — `sound` key, optional `volume` and `pitch` (default `1.0`).
  - `CLOSE` — closes the menu or active native dialog and stops further actions.

`OPEN_DIALOG`, `OPEN_QUESTS` and `CLOSE` stop the remaining actions of the clicked item, line or root list. Per-line actions run in order after the line is shown, including lines where the speaker is the player.

#### Quest JSON (`quests/<id>.json`)

```json
{
  "name": {"en": "First Steps", "ru": "Первые шаги"},
  "description": [{"en": "Prove yourself to the guard.", "ru": "Докажи стражнику, что готов."}],
  "icon": "IRON_SWORD",
  "dialog": "guard",
  "objectives": [
    {"type": "KILL", "entity": "ZOMBIE", "amount": 3, "label": {"en": "Zombies", "ru": "Зомби"}},
    {"type": "BREAK_BLOCK", "material": "OAK_LOG", "amount": 5},
    {"type": "COLLECT_ITEM", "material": "WHEAT", "amount": 16, "consume": true},
    {"type": "TALK_NPC", "npc": "guard", "amount": 1}
  ],
  "rewards": [
    {"type": "EXPERIENCE", "amount": 50},
    {"type": "ITEM", "material": "BREAD", "amount": 3},
    {"type": "COMMAND", "command": "give %player% diamond 1"},
    {"type": "REPUTATION", "reputation": "default", "amount": 10}
  ],
  "prerequisites": ["other_quest"],
  "repeatable": false,
  "cooldown-seconds": 0
}
```

- `name`, `description` and `icon` (default `BOOK`) control how the quest appears in menus.
- `dialog` — optional id of an existing dialog started when the player selects this quest in an NPC's quest board; when omitted, the NPC's `dialog` is used. Selecting a quest in the global `/quests` journal still opens its detail page.
- At least one objective is required. Each objective has `type`, optional `amount` (default `1`) and optional `label`; the label defaults to a readable name of the target.
  - `KILL` — `entity` entity type.
  - `BREAK_BLOCK` — `material` block material.
  - `COLLECT_ITEM` — `material` item material; progress is counted from the player's inventory and `consume` (default `true`) removes the required items on turn-in.
  - `TALK_NPC` — `npc` NPC id; talking to that NPC advances the objective.
- Reward types: `EXPERIENCE` (`amount`), `ITEM` (`material`, optional `amount`, default `1`), `COMMAND` (`command` run from the console with `%player%`) and `REPUTATION` (`amount`, non-zero signed integer; optional `reputation` track id, defaults to MCore `reputation.default-track`; the total is clamped to the track bounds configured in MCore).
- `prerequisites` lists quest ids that must be completed before this quest becomes available.
- `repeatable` allows accepting the quest again after completion; `cooldown-seconds` sets the delay after turn-in before it becomes available again.
- Quest availability states shown in the menu: locked, available, active, ready, completed and cooldown.

### Storage

QDnpc does not create its own database. Quest states are stored through MCore in the shared SQLite database (`plugins/MCore/mcore.db`) in the `qdnpc_player_quests` table:

| Column | Meaning |
|---|---|
| `player_uuid`, `quest_id` | Composite primary key. |
| `state` | `ACTIVE` or `COMPLETED`. |
| `progress` | JSON array of objective progress counts. |
| `completions` | Number of completed turn-ins. |
| `accepted_at`, `completed_at` | Timestamps in milliseconds. |

NPC entities are stored in the world save with their `qdnpc:npc_id` persistent data tag.

## Documentation

Detailed documentation has not been published yet. It is planned to be published on the PiratMC website later.

## Compatibility

- Minecraft server software: Paper
- Platform: Bukkit / Paper plugin API
- Storage: SQLite via MCore
- Hooks: none required (optional `DMChat` reads the quest journal through MCore services; `PlaceholderAPI` is not used)
- Developed primarily for the Minecraft and Paper version used by the PiratMC server. Compatibility with other versions is not guaranteed, but contributions and community testing are welcome.

## Purpose

QDnpc is designed for servers that need configurable NPCs with interactive GUI dialogs and a JSON-driven quest system without writing Java code or installing separate menu and quest plugins for every change. It is useful for RPG-style hubs, quest chains, repeatable daily tasks and guide NPCs.

## Build

Java 25 and Gradle are required. MCore is a separate repository; clone both projects side by side and build MCore first, then QDnpc:

```bash
git clone https://github.com/piratmc1/MCore.git
git clone <QDnpc-repository-URL>

cd MCore
gradle build

cd ../QDnpc
gradle build
```

The QDnpc JAR is created in `build/libs/`. Install both the MCore JAR and the QDnpc JAR on your server.

## License

See the repository's license file for usage and distribution terms.

Created and maintained by Date44.

Copyright (c) 2026 Date44.

Licensed under the GNU General Public License v3.0.
See [LICENSE](LICENSE) for details.
