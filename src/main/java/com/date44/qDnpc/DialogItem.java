package com.date44.qDnpc;

import org.bukkit.Material;

import java.util.List;
import java.util.Objects;

/**
 * One item shown in a dialog page.
 */
public record DialogItem(
        Material material,
        LocalizedText name,
        List<LocalizedText> lore,
        int amount,
        List<DialogAction> actions) {

    public DialogItem {
        if (material == null || material.isAir() || !material.isItem()) {
            throw new IllegalArgumentException("Dialog item material must be an item");
        }
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(lore, "lore");
        if (amount < 1 || amount > 64) {
            throw new IllegalArgumentException("Dialog item amount must be between 1 and 64");
        }
        Objects.requireNonNull(actions, "actions");
        lore = List.copyOf(lore);
        actions = List.copyOf(actions);
    }
}
