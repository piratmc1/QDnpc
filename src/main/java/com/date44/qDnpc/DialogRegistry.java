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

/**
 * Loads dialog definitions from separate JSON files in the dialogs directory.
 */
public final class DialogRegistry {
    private static final int DEFAULT_PAGE_SIZE = 27;
    private static final int MIN_PAGE_SIZE = 9;
    private static final int MAX_PAGE_SIZE = 54;
    private static final int ROW_SIZE = 9;

    private final Map<String, DialogDefinition> dialogs;

    private DialogRegistry(Map<String, DialogDefinition> dialogs) {
        this.dialogs = Collections.unmodifiableMap(new LinkedHashMap<>(dialogs));
    }

    public static DialogRegistry load(File directory, Logger logger) {
        Map<String, DialogDefinition> dialogs = new LinkedHashMap<>();
        for (File file : JsonFiles.listJsonFiles(directory)) {
            String id = JsonFiles.baseName(file);
            try {
                DialogDefinition definition = parse(id, JsonFiles.readObject(file));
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

    private static DialogDefinition parse(String id, JsonObject root) {
        String context = "dialog '" + id + "'";
        LocalizedText title = JsonFiles.localized(
                root, "title", LocalizedText.literal(Text.prettyName(id)), context);
        JsonObject pagesObject = JsonFiles.requiredObject(root, "pages", context);
        if (pagesObject.size() == 0) {
            throw new IllegalArgumentException(context + ".pages must not be empty");
        }

        Map<String, DialogPage> pages = new LinkedHashMap<>();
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

        String startPage = JsonFiles.string(root, "start-page", "").trim().toLowerCase(Locale.ROOT);
        if (startPage.isEmpty()) {
            startPage = pages.containsKey("main") ? "main" : pages.keySet().iterator().next();
        }
        if (!pages.containsKey(startPage)) {
            throw new IllegalArgumentException(context + ".start-page '" + startPage
                    + "' does not exist");
        }
        return new DialogDefinition(id, title, startPage, pages);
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
