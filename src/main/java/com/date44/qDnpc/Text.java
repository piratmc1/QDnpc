package com.date44.qDnpc;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Formats user-facing text and applies legacy ampersand color codes.
 */
public final class Text {
    private static final LegacyComponentSerializer SERIALIZER =
            LegacyComponentSerializer.legacyAmpersand();

    private Text() {
    }

    public static Component component(String value) {
        return SERIALIZER.deserialize(value == null ? "" : value);
    }

    public static List<Component> components(List<String> lines) {
        List<Component> components = new ArrayList<>(lines.size());
        for (String line : lines) {
            components.add(component(line));
        }
        return List.copyOf(components);
    }

    public static String signed(int value) {
        return value > 0 ? "+" + value : String.valueOf(value);
    }

    public static String prettyName(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return "";
        }
        String[] parts = rawValue.toLowerCase(Locale.ROOT).split("_");
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (!builder.isEmpty()) {
                builder.append(' ');
            }
            builder.append(Character.toUpperCase(part.charAt(0)))
                    .append(part.substring(1));
        }
        return builder.toString();
    }
}
