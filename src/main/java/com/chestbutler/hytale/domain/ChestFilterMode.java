package com.chestbutler.hytale.domain;

public enum ChestFilterMode {
    SAME_CATEGORY,
    STRICT_TYPE,
    SAME_ITEMS,
    BLOCKED;

    public ChestFilterMode next() {
        return switch (this) {
            case SAME_CATEGORY -> STRICT_TYPE;
            case STRICT_TYPE -> SAME_ITEMS;
            case SAME_ITEMS -> BLOCKED;
            case BLOCKED -> SAME_CATEGORY;
        };
    }
}
