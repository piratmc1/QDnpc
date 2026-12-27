package com.date44.qDnpc;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable dialog definition with one or more inventory pages.
 */
public record DialogDefinition(
        String id,
        LocalizedText title,
        String startPage,
        Map<String, DialogPage> pages) {

    public DialogDefinition {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Dialog id must not be empty");
        }
        Objects.requireNonNull(title, "title");
        if (startPage == null || startPage.isBlank()) {
            throw new IllegalArgumentException("Dialog start page must not be empty");
        }
        Objects.requireNonNull(pages, "pages");
        if (pages.isEmpty()) {
            throw new IllegalArgumentException("Dialog must have at least one page");
        }
        pages = Map.copyOf(pages);
        if (!pages.containsKey(startPage.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Dialog start page '" + startPage + "' does not exist");
        }
        startPage = startPage.toLowerCase(Locale.ROOT);
    }

    public Optional<DialogPage> page(String pageId) {
        if (pageId == null || pageId.isBlank()) {
            return Optional.ofNullable(pages.get(startPage));
        }
        return Optional.ofNullable(pages.get(pageId.toLowerCase(Locale.ROOT)));
    }
}
