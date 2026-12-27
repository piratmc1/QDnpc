package com.date44.qDnpc;

import com.date44.mCore.Localization;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.bukkit.command.CommandSender;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A text value that can be either literal or translated by player language.
 *
 * <p>JSON accepts a plain string for one universal text or an object such as
 * {@code {"en": "Hello", "ru": "Привет"}}.
 */
public final class LocalizedText {
    private static final String LITERAL_KEY = "*";
    private static final String FALLBACK_LANGUAGE = "en";
    private static final LocalizedText EMPTY = new LocalizedText(Map.of(LITERAL_KEY, ""));

    private final Map<String, String> translations;

    private LocalizedText(Map<String, String> translations) {
        this.translations = Collections.unmodifiableMap(new LinkedHashMap<>(translations));
    }

    public static LocalizedText literal(String value) {
        return new LocalizedText(Map.of(LITERAL_KEY, value == null ? "" : value));
    }

    public static LocalizedText empty() {
        return EMPTY;
    }

    public static LocalizedText parse(JsonElement element, String context) {
        if (element == null || element.isJsonNull()) {
            throw new IllegalArgumentException(context + " must be a string or a language object");
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return literal(element.getAsString());
        }
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException(context + " must be a string or a language object");
        }

        JsonObject object = element.getAsJsonObject();
        if (object.size() == 0) {
            throw new IllegalArgumentException(context + " must contain at least one language");
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            JsonElement value = entry.getValue();
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException(context + "." + entry.getKey() + " must be a string");
            }
            values.put(entry.getKey().toLowerCase(Locale.ROOT), value.getAsString());
        }
        return new LocalizedText(values);
    }

    public boolean isEmpty() {
        return translations.values().stream().allMatch(String::isBlank);
    }

    public String resolve(Localization localization, CommandSender receiver) {
        return resolve(localization, localization.languageOf(receiver));
    }

    public String resolve(Localization localization, String language) {
        String literal = translations.get(LITERAL_KEY);
        if (literal != null) {
            return literal;
        }
        String normalizedLanguage = language == null ? "" : language.toLowerCase(Locale.ROOT);
        String value = translations.get(normalizedLanguage);
        if (value == null) {
            value = translations.get(localization.defaultLanguage().toLowerCase(Locale.ROOT));
        }
        if (value == null) {
            value = translations.get(FALLBACK_LANGUAGE);
        }
        if (value == null) {
            value = translations.values().iterator().next();
        }
        return value;
    }
}
