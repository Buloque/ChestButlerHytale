package com.chestbutler.hytale.domain;

/** Minimal view of an inventory-like container. Slots are 0..size()-1; empty slots return null. */
public interface StorageContainerAdapter {
    int size();

    ChestSlotView get(int slot);

    /** Replaces the slot content; null empties it. */
    void set(int slot, ChestSlotView view);

    int maxStack(ChestSlotView item);

    /** Block position, used for the radius filter. */
    int[] position();

    /** False for Butler chests, which never take part in the target network. */
    boolean isPlainChest();

    default ChestFilterMode filterMode() {
        return ChestFilterMode.SAME_CATEGORY;
    }
}
