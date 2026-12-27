package com.date44.qDnpc;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable dialog definition with optional conversation lines and one or
 * more inventory pages.
 */
public record DialogDefinition(
        String id,
        LocalizedText title,
        DialogMode display,
        String startPage,
        Map<String, DialogPage> pages,
        List<DialogLine> lines,
        LocalizedText lineFormat,
        int endDelayTicks,
        boolean openMenuAfterLines,
        List<DialogAction> endActions) {

    public static final String DEFAULT_LINE_FORMAT = "&8[&f%speaker%&8] &7» %text%";

    public DialogDefinition {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Dialog id must not be empty");
        }
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(display, "display");
        Objects.requireNonNull(pages, "pages");
        pages = Collections.unmodifiableMap(new LinkedHashMap<>(pages));
        Objects.requireNonNull(lines, "lines");
        lines = List.copyOf(lines);
        Objects.requireNonNull(lineFormat, "lineFormat");
        if (endDelayTicks < 0) {
            throw new IllegalArgumentException("Dialog end delay must not be negative");
        }
        Objects.requireNonNull(endActions, "endActions");
        endActions = List.copyOf(endActions);
        if (pages.isEmpty() && lines.isEmpty()) {
            throw new IllegalArgumentException("Dialog must have at least one page or line");
        }
        if (pages.isEmpty()) {
            startPage = "";
        } else {
            String normalized = startPage == null
                    ? ""
                    : startPage.trim().toLowerCase(Locale.ROOT);
            if (normalized.isEmpty()) {
                normalized = pages.containsKey("main")
                        ? "main"
                        : pages.keySet().iterator().next();
            }
            if (!pages.containsKey(normalized)) {
                throw new IllegalArgumentException("Dialog start page '" + normalized
                        + "' does not exist");
            }
            startPage = normalized;
        }
    }

    public boolean hasLines() {
        return !lines.isEmpty();
    }

    public boolean hasPages() {
        return !pages.isEmpty();
    }

    public Optional<DialogPage> page(String pageId) {
        if (pages.isEmpty()) {
            return Optional.empty();
        }
        if (pageId == null || pageId.isBlank()) {
            return Optional.ofNullable(pages.get(startPage));
        }
        return Optional.ofNullable(pages.get(pageId.toLowerCase(Locale.ROOT)));
    }
}
