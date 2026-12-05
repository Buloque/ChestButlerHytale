package com.chestbutler.hytale.domain;

/** Slot content. {@code key} identifies stackable-equal items; {@code category} groups similar item types; {@code source} holds the real stack. */
public record ChestSlotView(String key, String category, int quantity, Object source) {
    public ChestSlotView withQuantity(int q) {
        return new ChestSlotView(key, category, q, source);
    }
}
