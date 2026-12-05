package com.chestbutler.hytale.component;

import com.chestbutler.hytale.domain.ChestFilterMode;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;

/** Persistent per-chest filter state saved inside Hytale's ChunkStore. */
public final class ChestFilterComponent implements Component<ChunkStore> {
    public static ComponentType<ChunkStore, ChestFilterComponent> TYPE;

    public static final BuilderCodec<ChestFilterComponent> CODEC = BuilderCodec.builder(
                    ChestFilterComponent.class, ChestFilterComponent::new)
            .append(new KeyedCodec<>("Mode", Codec.STRING), ChestFilterComponent::setModeName, ChestFilterComponent::getModeName)
            .add()
            .build();

    private ChestFilterMode mode = ChestFilterMode.SAME_CATEGORY;

    public ChestFilterComponent() {}

    public ChestFilterComponent(ChestFilterMode mode) {
        this.mode = mode == null ? ChestFilterMode.SAME_CATEGORY : mode;
    }

    public ChestFilterMode getMode() {
        return mode;
    }

    private String getModeName() {
        return mode.name();
    }

    private void setModeName(String name) {
        try {
            this.mode = name == null ? ChestFilterMode.SAME_CATEGORY : ChestFilterMode.valueOf(name);
        } catch (IllegalArgumentException ignored) {
            this.mode = ChestFilterMode.SAME_CATEGORY;
        }
    }

    @Override
    public Component<ChunkStore> clone() {
        return new ChestFilterComponent(mode);
    }
}
