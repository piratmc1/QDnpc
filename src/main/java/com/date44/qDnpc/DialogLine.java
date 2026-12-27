package com.date44.qDnpc;

import java.util.List;
import java.util.Objects;

/**
 * One line of a conversation shown in chat or in the native Paper dialog
 * screen before an optional GUI dialog menu.
 *
 * <p>{@code delayTicks} is the absolute delay from the start of the chat
 * conversation, in server ticks (DeluxeMenus-style {@code <delay=N>}). It is
 * ignored in the native dialog window.
 */
public record DialogLine(
        LocalizedText speaker,
        LocalizedText text,
        int delayTicks,
        String sound,
        List<DialogAction> actions) {

    public DialogLine {
        Objects.requireNonNull(speaker, "speaker");
        Objects.requireNonNull(text, "text");
        if (delayTicks < 0) {
            throw new IllegalArgumentException("Dialog line delay must not be negative");
        }
        sound = sound == null ? "" : sound.trim();
        Objects.requireNonNull(actions, "actions");
        actions = List.copyOf(actions);
    }

    public boolean hasSpeaker() {
        return !speaker.isEmpty();
    }
}
