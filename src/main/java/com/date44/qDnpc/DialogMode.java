package com.date44.qDnpc;

import java.util.Locale;
import java.util.Optional;

/**
 * Controls how dialog conversation lines are presented to players.
 */
public enum DialogMode {
    /** Native Paper dialog screen with buttons. */
    WINDOW,
    /** Sequential messages sent to chat by scheduled tasks. */
    CHAT,
    /** Sequential lines shown above the hotbar as action bar messages. */
    ACTION_BAR;

    public static Optional<DialogMode> fromString(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        for (DialogMode mode : values()) {
            if (mode.name().equals(normalized)) {
                return Optional.of(mode);
            }
        }
        return Optional.empty();
    }
}
