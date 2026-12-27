package com.date44.qDnpc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.bukkit.Material;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads dialog definitions from separate JSON files in the dialogs directory.
 */
public final class DialogRegistry {
    private static final int DEFAULT_PAGE_SIZE = 27;
    private static final int MIN_PAGE_SIZE = 9;
    private static final int MAX_PAGE_SIZE = 54;
    private static final int ROW_SIZE = 9;
    private static final int DEFAULT_END_DELAY = 20;
    private static final Pattern DELAY_TAG = Pattern.compile(
            "(?i)<delay\\s*=\\s*(\\d+)>");
    private static final Pattern SOUND_TAG = Pattern.compile(
            "(?i)<sound\\s*=\\s*([^>\\s]+)>");
    private static final String MESSAGE_PREFIX = "[message]";

    private final Map<String, DialogDefinition> dialogs;

    private DialogRegistry(Map<String, DialogDefinition> dialogs) {
        this.dialogs = Collections.unmodifiableMap(new LinkedHashMap<>(dialogs));
    }

    public static DialogRegistry load(
            File directory,
            DialogMode defaultDisplay,
            Logger logger) {
        Map<String, DialogDefinition> dialogs = new LinkedHashMap<>();
        for (File file : JsonFiles.listJsonFiles(directory)) {
            String id = JsonFiles.baseName(file);
            try {
                DialogDefinition definition = parse(
                        id, JsonFiles.readObject(file), defaultDisplay);
                if (dialogs.putIfAbsent(id, definition) != null) {
                    logger.warning("Duplicate dialog id '" + id + "' was skipped.");
                }
            } catch (IOException | RuntimeException exception) {
                logger.warning("Could not load dialog '" + file.getName() + "': "
                        + exception.getMessage());
            }
        }
        return new DialogRegistry(dialogs);
    }

    private static DialogDefinition parse(
            String id,
            JsonObject root,
            DialogMode defaultDisplay) {
        String context = "dialog '" + id + "'";
        LocalizedText title = JsonFiles.localized(
                root, "title", LocalizedText.literal(Text.prettyName(id)), context);
        String configuredDisplay = JsonFiles.string(root, "display", "").trim();
        DialogMode display = configuredDisplay.isEmpty()
                ? defaultDisplay
                : DialogMode.fromString(configuredDisplay).orElseThrow(() ->
                        new IllegalArgumentException(
                                context + ".display must be CHAT, ACTION_BAR or WINDOW"));

        Map<String, DialogPage> pages = new LinkedHashMap<>();
        if (root.has("pages") && !root.get("pages").isJsonNull()) {
            JsonObject pagesObject = JsonFiles.requiredObject(root, "pages", context);
            for (Map.Entry<String, JsonElement> entry : pagesObject.entrySet()) {
                String pageId = entry.getKey().toLowerCase(Locale.ROOT);
                if (pages.containsKey(pageId)) {
                    throw new IllegalArgumentException(context + " has duplicate page '" + pageId + "'");
                }
                if (!entry.getValue().isJsonObject()) {
                    throw new IllegalArgumentException(context + ".pages." + pageId + " must be an object");
                }
                pages.put(
                        pageId,
                        parsePage(
                                entry.getValue().getAsJsonObject(),
                                title,
                                context + ".pages." + pageId));
            }
        }

        List<DialogLine> lines = List.of();
        if (root.has("lines") && !root.get("lines").isJsonNull()) {
            JsonArray array = JsonFiles.requiredArray(root, "lines", context);
            List<DialogLine> parsedLines = new ArrayList<>(array.size());
            for (int index = 0; index < array.size(); index++) {
                parsedLines.add(parseLine(
                        array.get(index),
                        context + ".lines[" + index + "]"));
            }
            lines = List.copyOf(parsedLines);
        }
        if (pages.isEmpty() && lines.isEmpty()) {
            throw new IllegalArgumentException(context + " must have at least one page or line");
        }

        String startPage = JsonFiles.string(root, "start-page", "").trim().toLowerCase(Locale.ROOT);
        if (!pages.isEmpty() && startPage.isEmpty()) {
            startPage = pages.containsKey("main") ? "main" : pages.keySet().iterator().next();
        }
        LocalizedText format = JsonFiles.localized(
                root,
                "format",
                LocalizedText.literal(DialogDefinition.DEFAULT_LINE_FORMAT),
                context);
        int endDelay = JsonFiles.intValue(root, "end-delay", DEFAULT_END_DELAY);
        if (endDelay < 0) {
            throw new IllegalArgumentException(context + ".end-delay must not be negative");
        }
        boolean openMenuAfterLines = JsonFiles.booleanValue(
                root, "open-menu-after-lines", true);
        List<DialogAction> endActions = List.of();
        if (root.has("actions") && !root.get("actions").isJsonNull()) {
            endActions = parseActions(root.get("actions"), context + ".actions");
        }

        return new DialogDefinition(
                id,
                title,
                display,
                startPage,
                pages,
                lines,
                format,
                endDelay,
                openMenuAfterLines,
                endActions);
    }

    private static DialogLine parseLine(JsonElement element, String context) {
        if (element == null || element.isJsonNull()) {
            throw new IllegalArgumentException(context + " must be a string or an object");
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return parseRawLine(element.getAsString(), context);
        }
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException(context + " must be a string or an object");
        }
        JsonObject object = element.getAsJsonObject();
        int delay = JsonFiles.intValue(object, "delay", 0);
        if (delay < 0) {
            throw new IllegalArgumentException(context + ".delay must not be negative");
        }
        String sound = JsonFiles.string(object, "sound", "").trim();
        LocalizedText speaker = JsonFiles.localized(
                object, "speaker", LocalizedText.empty(), context);
        LocalizedText text = JsonFiles.requiredLocalized(object, "text", context);
        if (text.isEmpty()) {
            throw new IllegalArgumentException(context + ".text must not be empty");
        }
        List<DialogAction> actions = List.of();
        if (object.has("actions") && !object.get("actions").isJsonNull()) {
            actions = parseActions(object.get("actions"), context + ".actions");
        }
        return new DialogLine(speaker, text, delay, sound, actions);
    }

    /**
     * Parses a DeluxeMenus-style raw line such as
     * {@code [message] &8[&f%player_name%&8] &7» Hello<delay=20><sound=entity.villager.yes>}.
     */
    private static DialogLine parseRawLine(String raw, String context) {
        String working = raw == null ? "" : raw.trim();
        int delay = 0;
        Matcher delayMatcher = DELAY_TAG.matcher(working);
        while (delayMatcher.find()) {
            try {
                delay = Integer.parseInt(delayMatcher.group(1));
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException(context + " has an invalid delay tag");
            }
        }
        if (delay < 0) {
            throw new IllegalArgumentException(context + " delay must not be negative");
        }
        working = DELAY_TAG.matcher(working).replaceAll("");
        String sound = "";
        Matcher soundMatcher = SOUND_TAG.matcher(working);
        while (soundMatcher.find()) {
            sound = soundMatcher.group(1);
        }
        working = SOUND_TAG.matcher(working).replaceAll("").trim();
        if (working.regionMatches(true, 0, MESSAGE_PREFIX, 0, MESSAGE_PREFIX.length())) {
            working = working.substring(MESSAGE_PREFIX.length()).trim();
        }
        if (working.isEmpty()) {
            throw new IllegalArgumentException(context + " must not be empty");
        }
        return new DialogLine(
                LocalizedText.empty(),
                LocalizedText.literal(working),
                delay,
                sound,
                List.of());
    }

    private static DialogPage parsePage(JsonObject object, LocalizedText dialogTitle, String context) {
        LocalizedText title = JsonFiles.localized(object, "title", dialogTitle, context);
        int size = JsonFiles.intValue(object, "size", DEFAULT_PAGE_SIZE);
        if (size < MIN_PAGE_SIZE || size > MAX_PAGE_SIZE || size % ROW_SIZE != 0) {
            throw new IllegalArgumentException(context + ".size must be between 9 and 54 and a multiple of 9");
        }

        Map<Integer, DialogItem> items = new LinkedHashMap<>();
        if (object.has("items") && !object.get("items").isJsonNull()) {
            JsonArray array = JsonFiles.requiredArray(object, "items", context);
            for (int index = 0; index < array.size(); index++) {
                JsonElement element = array.get(index);
                String itemContext = context + ".items[" + index + "]";
                if (!element.isJsonObject()) {
                    throw new IllegalArgumentException(itemContext + " must be an object");
                }
                JsonObject itemObject = element.getAsJsonObject();
                int slot = JsonFiles.requiredInt(itemObject, "slot", itemContext);
                if (slot < 0 || slot >= size) {
                    throw new IllegalArgumentException(itemContext + ".slot " + slot
                            + " is outside a page of size " + size);
                }
                if (items.containsKey(slot)) {
                    throw new IllegalArgumentException(itemContext + ".slot " + slot
                            + " is already used");
                }
                items.put(slot, parseItem(itemObject, itemContext));
            }
        }
        return new DialogPage(title, size, items);
    }

    private static DialogItem parseItem(JsonObject object, String context) {
        String rawMaterial = JsonFiles.requiredString(object, "material", context);
        Material material = Material.matchMaterial(rawMaterial);
        if (material == null || material.isAir() || !material.isItem()) {
            throw new IllegalArgumentException(context + ".material has unknown item '"
                    + rawMaterial + "'");
        }
        LocalizedText name = JsonFiles.localized(
                object,
                "name",
                LocalizedText.literal(Text.prettyName(material.name())),
                context);
        List<LocalizedText> lore = JsonFiles.localizedList(object, "lore", List.of(), context);
        int amount = JsonFiles.intValue(object, "amount", 1);

        List<DialogAction> actions = List.of();
        if (object.has("actions") && !object.get("actions").isJsonNull()) {
            actions = parseActions(object.get("actions"), context + ".actions");
        }
        return new DialogItem(material, name, lore, amount, actions);
    }

    private static List<DialogAction> parseActions(JsonElement element, String context) {
        if (element.isJsonObject()) {
            return List.of(parseAction(element.getAsJsonObject(), context));
        }
        if (!element.isJsonArray()) {
            throw new IllegalArgumentException(context + " must be an action object or an array");
        }
        JsonArray array = element.getAsJsonArray();
        List<DialogAction> actions = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            JsonElement entry = array.get(index);
            String actionContext = context + "[" + index + "]";
            if (!entry.isJsonObject()) {
                throw new IllegalArgumentException(actionContext + " must be an object");
            }
            actions.add(parseAction(entry.getAsJsonObject(), actionContext));
        }
        return List.copyOf(actions);
    }

    private static DialogAction parseAction(JsonObject object, String context) {
        String type = JsonFiles.requiredString(object, "type", context)
                .toUpperCase(Locale.ROOT);
        return switch (type) {
            case "OPEN_DIALOG" -> new DialogAction.OpenDialog(
                    JsonFiles.requiredString(object, "dialog", context)
                            .toLowerCase(Locale.ROOT),
                    JsonFiles.string(object, "page", "").trim().toLowerCase(Locale.ROOT));
            case "OPEN_QUESTS" -> new DialogAction.OpenQuests();
            case "ACCEPT_QUEST" -> new DialogAction.AcceptQuest(
                    JsonFiles.requiredString(object, "quest", context)
                            .toLowerCase(Locale.ROOT));
            case "COMPLETE_QUEST" -> new DialogAction.CompleteQuest(
                    JsonFiles.requiredString(object, "quest", context)
                            .toLowerCase(Locale.ROOT));
            case "MESSAGE" -> new DialogAction.Message(
                    JsonFiles.requiredLocalized(object, "text", context));
            case "COMMAND" -> new DialogAction.Command(
                    JsonFiles.requiredString(object, "command", context),
                    JsonFiles.booleanValue(object, "as-console", false));
            case "SOUND" -> new DialogAction.Sound(
                    JsonFiles.requiredString(object, "sound", context),
                    JsonFiles.floatValue(object, "volume", 1.0f),
                    JsonFiles.floatValue(object, "pitch", 1.0f));
            case "CLOSE" -> new DialogAction.Close();
            default -> throw new IllegalArgumentException(context + ".type '" + type
                    + "' is not supported");
        };
    }

    public Optional<DialogDefinition> find(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(dialogs.get(id.toLowerCase(Locale.ROOT)));
    }

    public Iterable<DialogDefinition> all() {
        return dialogs.values();
    }

    public List<String> ids() {
        return List.copyOf(dialogs.keySet());
    }

    public boolean isEmpty() {
        return dialogs.isEmpty();
    }
}
