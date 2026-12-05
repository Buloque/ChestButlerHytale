package com.chestbutler.hytale.ui;

import com.chestbutler.hytale.component.ChestNetwork;
import com.chestbutler.hytale.domain.ChestFilterMode;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.Value;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3i;

/** Opened when crouching + interacting (F) on any plain chest to set its filter or lock it. */
public class ChestFilterPage extends InteractiveCustomUIPage<ChestFilterPage.Data> {
    private static final Value<String> STYLE_ACTIVE = Value.ref("Common.ui", "DefaultTextButtonStyle");
    private static final Value<String> STYLE_INACTIVE = Value.ref("Common.ui", "SecondaryTextButtonStyle");

    public static class Data {
        String mode;

        public static final BuilderCodec<Data> CODEC = BuilderCodec.builder(Data.class, Data::new)
                .append(new KeyedCodec<>("Mode", Codec.STRING), (d, v) -> d.mode = v, d -> d.mode).add()
                .build();
    }

    private final World world;
    private final Vector3i pos;
    private final BlockType blockType;

    public ChestFilterPage(PlayerRef playerRef, World world, Vector3i pos, BlockType blockType) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.world = world;
        this.pos = pos;
        this.blockType = blockType;
    }

    @Override
    public void build(Ref<EntityStore> ref, UICommandBuilder cmd, UIEventBuilder events, Store<EntityStore> store) {
        cmd.append("Pages/ChestFilterPage.ui");
        Item item = blockType == null ? null : blockType.getItem();
        if (item != null) {
            cmd.set("#ChestIcon.ItemId", item.getId());
            if (item.getTranslationKey() != null) {
                cmd.set("#ChestName.TextSpans", Message.translation(item.getTranslationKey()));
            } else {
                cmd.set("#ChestName.TextSpans", Message.raw(item.getId()));
            }
        }
        cmd.set("#ChestPos.Text", "(" + pos.x + ", " + pos.y + ", " + pos.z + ")");
        bindButtons(events);
        refreshModeLabels(cmd);
    }

    @Override
    public void handleDataEvent(Ref<EntityStore> ref, Store<EntityStore> store, Data data) {
        if (data.mode != null) {
            try {
                ChestNetwork.setFilterMode(world, pos, ChestFilterMode.valueOf(data.mode));
                ButlerChestPage.notifyNetworkChanged(world);
            } catch (IllegalArgumentException ignored) {
            }
        }
        UICommandBuilder cmd = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        refreshModeLabels(cmd);
        sendUpdate(cmd, events, false);
    }

    private void bindButtons(UIEventBuilder events) {
        events.addEventBinding(CustomUIEventBindingType.Activating, "#ModeCategory",
                EventData.of("Mode", ChestFilterMode.SAME_CATEGORY.name()), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#ModeStrictType",
                EventData.of("Mode", ChestFilterMode.STRICT_TYPE.name()), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#ModeItems",
                EventData.of("Mode", ChestFilterMode.SAME_ITEMS.name()), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#ModeBlocked",
                EventData.of("Mode", ChestFilterMode.BLOCKED.name()), false);
    }

    private void refreshModeLabels(UICommandBuilder cmd) {
        ChestFilterMode active = ChestNetwork.getFilterMode(world, pos);
        applyButton(cmd, "#ModeCategory", ChestFilterMode.SAME_CATEGORY, active);
        applyButton(cmd, "#ModeStrictType", ChestFilterMode.STRICT_TYPE, active);
        applyButton(cmd, "#ModeItems", ChestFilterMode.SAME_ITEMS, active);
        applyButton(cmd, "#ModeBlocked", ChestFilterMode.BLOCKED, active);
        cmd.set("#ModeSummary.Text", ChestNetwork.modeSummary(playerRef, active));
    }

    private void applyButton(UICommandBuilder cmd, String selector, ChestFilterMode mode, ChestFilterMode active) {
        boolean isSelected = mode == active;
        cmd.set(selector + ".Style", isSelected ? STYLE_ACTIVE : STYLE_INACTIVE);
        cmd.set(selector + ".Text", ChestNetwork.modeLabel(playerRef, mode));
    }
}
