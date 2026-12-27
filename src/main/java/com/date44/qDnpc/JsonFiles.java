package com.date44.qDnpc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Reads and writes JSON configuration files and validates common field types.
 */
public final class JsonFiles {
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private JsonFiles() {
    }

    public static Gson gson() {
        return GSON;
    }

    public static JsonObject readObject(File file) throws IOException {
        String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(content);
        } catch (RuntimeException exception) {
            throw new IOException("Invalid JSON: " + exception.getMessage(), exception);
        }
        if (!(parsed instanceof JsonObject object)) {
            throw new IOException("The root value must be a JSON object");
        }
        return object;
    }

    public static void writeObject(File file, JsonObject object) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create directory " + parent.getAbsolutePath());
        }
        Files.writeString(
                file.toPath(),
                GSON.toJson(object) + System.lineSeparator(),
                StandardCharsets.UTF_8);
    }

    public static List<File> listJsonFiles(File directory) {
        if (directory == null || !directory.isDirectory()) {
            return List.of();
        }
        File[] files = directory.listFiles(
                (dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".json"));
        if (files == null) {
            return List.of();
        }
        Arrays.sort(files, (left, right) -> left.getName().compareToIgnoreCase(right.getName()));
        return List.copyOf(Arrays.asList(files));
    }

    public static String baseName(File file) {
        String name = file.getName();
        int suffix = name.lastIndexOf('.');
        String base = suffix > 0 ? name.substring(0, suffix) : name;
        return base.toLowerCase(Locale.ROOT);
    }

    public static String requiredString(JsonObject object, String key, String context) {
        if (!object.has(key)) {
            throw new IllegalArgumentException(context + "." + key + " is required");
        }
        JsonElement element = object.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(context + "." + key + " must be a string");
        }
        String value = element.getAsString().trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException(context + "." + key + " must not be empty");
        }
        return value;
    }

    public static String string(JsonObject object, String key, String fallback) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        JsonElement element = object.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(key + " must be a string");
        }
        return element.getAsString();
    }

    public static int requiredInt(JsonObject object, String key, String context) {
        if (!object.has(key)) {
            throw new IllegalArgumentException(context + "." + key + " is required");
        }
        return readInt(object.get(key), context + "." + key);
    }

    public static int intValue(JsonObject object, String key, int fallback) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        return readInt(object.get(key), key);
    }

    public static long longValue(JsonObject object, String key, long fallback) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        JsonElement element = object.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(key + " must be a number");
        }
        return element.getAsLong();
    }

    public static double requiredDouble(JsonObject object, String key, String context) {
        if (!object.has(key)) {
            throw new IllegalArgumentException(context + "." + key + " is required");
        }
        return readDouble(object.get(key), context + "." + key);
    }

    public static double doubleValue(JsonObject object, String key, double fallback) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        return readDouble(object.get(key), key);
    }

    public static float floatValue(JsonObject object, String key, float fallback) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        JsonElement element = object.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(key + " must be a number");
        }
        return element.getAsFloat();
    }

    public static boolean booleanValue(JsonObject object, String key, boolean fallback) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        JsonElement element = object.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException(key + " must be true or false");
        }
        return element.getAsBoolean();
    }

    public static JsonArray requiredArray(JsonObject object, String key, String context) {
        if (!object.has(key) || !object.get(key).isJsonArray()) {
            throw new IllegalArgumentException(context + "." + key + " must be an array");
        }
        return object.getAsJsonArray(key);
    }

    public static JsonObject requiredObject(JsonObject object, String key, String context) {
        if (!object.has(key) || !object.get(key).isJsonObject()) {
            throw new IllegalArgumentException(context + "." + key + " must be an object");
        }
        return object.getAsJsonObject(key);
    }

    public static LocalizedText localized(
            JsonObject object,
            String key,
            LocalizedText fallback,
            String context) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        return LocalizedText.parse(object.get(key), context + "." + key);
    }

    public static LocalizedText requiredLocalized(JsonObject object, String key, String context) {
        if (!object.has(key)) {
            throw new IllegalArgumentException(context + "." + key + " is required");
        }
        return LocalizedText.parse(object.get(key), context + "." + key);
    }

    public static List<LocalizedText> localizedList(
            JsonObject object,
            String key,
            List<LocalizedText> fallback,
            String context) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        JsonElement element = object.get(key);
        if (element.isJsonArray()) {
            List<LocalizedText> lines = new ArrayList<>();
            JsonArray array = element.getAsJsonArray();
            for (int index = 0; index < array.size(); index++) {
                lines.add(LocalizedText.parse(array.get(index), context + "." + key + "[" + index + "]"));
            }
            return List.copyOf(lines);
        }
        return List.of(LocalizedText.parse(element, context + "." + key));
    }

    public static List<String> stringList(JsonObject object, String key, String context) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return List.of();
        }
        if (!object.get(key).isJsonArray()) {
            throw new IllegalArgumentException(context + "." + key + " must be an array");
        }
        JsonArray array = object.getAsJsonArray(key);
        List<String> values = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            JsonElement element = array.get(index);
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException(context + "." + key + "[" + index + "] must be a string");
            }
            values.add(element.getAsString());
        }
        return List.copyOf(values);
    }

    private static int readInt(JsonElement element, String context) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(context + " must be a number");
        }
        return element.getAsInt();
    }

    private static double readDouble(JsonElement element, String context) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(context + " must be a number");
        }
        return element.getAsDouble();
    }
}
