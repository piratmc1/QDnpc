package com.date44.qDnpc;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One page of an inventory dialog.
 */
public record DialogPage(
        LocalizedText title,
        int size,
        Map<Integer, DialogItem> items) {
    private static final int ROW_SIZE = 9;
    private static final int MIN_SIZE = 9;
    private static final int MAX_SIZE = 54;

    public DialogPage {
        Objects.requireNonNull(title, "title");
        if (size < MIN_SIZE || size > MAX_SIZE || size % ROW_SIZE != 0) {
            throw new IllegalArgumentException("Dialog page size must be between 9 and 54 and a multiple of 9");
        }
        Objects.requireNonNull(items, "items");
        for (Map.Entry<Integer, DialogItem> entry : items.entrySet()) {
            Integer slot = entry.getKey();
            if (slot == null || slot < 0 || slot >= size) {
                throw new IllegalArgumentException("Dialog item slot " + slot
                        + " is outside a page of size " + size);
            }
            Objects.requireNonNull(entry.getValue(), "dialog item");
        }
        items = Map.copyOf(items);
    }

    public Optional<DialogItem> itemAt(int slot) {
        return Optional.ofNullable(items.get(slot));
    }
}
