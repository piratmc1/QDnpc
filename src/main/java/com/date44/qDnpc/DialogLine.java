package com.date44.qDnpc;

import java.util.List;
import java.util.Objects;

/**
 * One line of a conversation shown in the native Paper dialog screen and an
 * optional GUI dialog menu opened afterwards.
 */
public record DialogLine(
        LocalizedText speaker,
        LocalizedText text,
        String sound,
        List<DialogAction> actions) {

    public DialogLine {
        Objects.requireNonNull(speaker, "speaker");
        Objects.requireNonNull(text, "text");
        sound = sound == null ? "" : sound.trim();
        Objects.requireNonNull(actions, "actions");
        actions = List.copyOf(actions);
    }

    public boolean hasSpeaker() {
        return !speaker.isEmpty();
    }
}
