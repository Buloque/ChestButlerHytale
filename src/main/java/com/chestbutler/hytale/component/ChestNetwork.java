package com.chestbutler.hytale.component;

import com.chestbutler.hytale.config.ChestButlerConfig;
import com.chestbutler.hytale.domain.ChestFilterMode;
import com.chestbutler.hytale.domain.StorageContainerAdapter;
import com.chestbutler.hytale.domain.StorageNetworkService;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.BlockModule.BlockStateInfo;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.modules.i18n.I18nModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.joml.Vector3d;
import org.joml.Vector3i;

/** Spatial lookup and persistent filter access for nearby chests in loaded chunks. */
public final class ChestNetwork {
    public static final String MOD_PREFIX = "ChestButler_";

    private ChestNetwork() {}

    public static boolean isButlerChest(BlockType type) {
        return type != null && type.getId() != null && type.getId().contains(MOD_PREFIX);
    }

    /** Accessible (non-BLOCKED) plain chests within radius. */
    public static List<StorageContainerAdapter> nearby(World world, Vector3i center) {
        return StorageNetworkService.nearby(
                new int[] {center.x, center.y, center.z}, ChestButlerConfig.RADIUS, scanLoaded(world, center));
    }

    /** All plain chests within radius (including BLOCKED), ordered from closest to farthest. */
    public static List<ContainerAdapter> nearbyAllPlain(World world, Vector3i center) {
        List<ContainerAdapter> list = StorageNetworkService.nearbyAllPlain(
                new int[] {center.x, center.y, center.z}, ChestButlerConfig.RADIUS, scanLoaded(world, center));
        list.sort(Comparator.comparingLong(c -> dist2(c.position(), center)));
        return list;
    }

    public static ChestFilterMode getFilterMode(World world, Vector3i pos) {
        Store<ChunkStore> store = world.getChunkStore().getStore();
        Ref<ChunkStore> ref = BlockModule.getBlockEntity(world, pos.x, pos.y, pos.z);
        return getFilterMode(store, ref);
    }

    public static ChestFilterMode getFilterMode(Store<ChunkStore> store, Ref<ChunkStore> ref) {
        if (ref == null || ChestFilterComponent.TYPE == null) return ChestFilterMode.SAME_CATEGORY;
        ChestFilterComponent comp = store.getComponent(ref, ChestFilterComponent.TYPE);
        return comp == null ? ChestFilterMode.SAME_CATEGORY : comp.getMode();
    }

    public static void setFilterMode(World world, Vector3i pos, ChestFilterMode mode) {
        Store<ChunkStore> store = world.getChunkStore().getStore();
        Ref<ChunkStore> ref = BlockModule.getBlockEntity(world, pos.x, pos.y, pos.z);
        if (ref == null || ChestFilterComponent.TYPE == null) return;
        store.putComponent(ref, ChestFilterComponent.TYPE, new ChestFilterComponent(mode));
        BlockStateInfo info = store.getComponent(ref, BlockStateInfo.getComponentType());
        if (info != null) info.markNeedsSaving(store);
    }

    /** Resolves a translation key in the player's language using I18nModule. */
    public static String tr(PlayerRef playerRef, String fullKey, String fallback) {
        String lang = playerRef != null && playerRef.getLanguage() != null
                ? playerRef.getLanguage()
                : I18nModule.DEFAULT_LANGUAGE;
        I18nModule i18n = I18nModule.get();
        if (i18n != null && fullKey != null) {
            String v = i18n.getMessage(lang, fullKey);
            if (v != null) return v;
            if (fullKey.startsWith("server.")) {
                v = i18n.getMessage(lang, fullKey.substring(7));
                if (v != null) return v;
            }
        }
        return fallback;
    }

    public static String modeLabel(PlayerRef playerRef, ChestFilterMode mode) {
        return switch (mode) {
            case SAME_CATEGORY -> tr(playerRef, "server.customUI.chestButler.modeCategory", "Default (Type / Mix)");
            case STRICT_TYPE -> tr(playerRef, "server.customUI.chestButler.modeStrictType", "Filter: Same Type Only");
            case SAME_ITEMS -> tr(playerRef, "server.customUI.chestButler.modeItems", "Filter: Existing Items");
            case BLOCKED -> tr(playerRef, "server.customUI.chestButler.modeBlocked", "Blocked");
        };
    }

    public static String modeSummary(PlayerRef playerRef, ChestFilterMode mode) {
        return switch (mode) {
            case SAME_CATEGORY -> tr(
                    playerRef,
                    "server.customUI.chestButler.modeCategorySummary",
                    "Groups by type, or mixes items when Mix: ON is active.");
            case STRICT_TYPE -> tr(
                    playerRef,
                    "server.customUI.chestButler.modeStrictTypeSummary",
                    "Accepts only the same item category already inside (e.g. Tools, Potions), even with Mix: ON.");
            case SAME_ITEMS -> tr(
                    playerRef,
                    "server.customUI.chestButler.modeItemsSummary",
                    "Accepts only exact items already present inside this chest.");
            case BLOCKED -> tr(
                    playerRef,
                    "server.customUI.chestButler.modeBlockedSummary",
                    "Completely locked: ChestButler ignores this chest for storing, pulling, and organizing.");
        };
    }

    private static List<ContainerAdapter> scanLoaded(World world, Vector3i center) {
        Store<ChunkStore> store = world.getChunkStore().getStore();
        List<Ref<ChunkStore>> refs = new ArrayList<>();
        store.getResource(BlockModule.get().getItemContainerSpatialResourceType())
                .getSpatialStructure()
                .collect(new Vector3d(center.x + 0.5, center.y + 0.5, center.z + 0.5), ChestButlerConfig.RADIUS, refs);

        List<ContainerAdapter> all = new ArrayList<>();
        for (Ref<ChunkStore> ref : refs) {
            ItemContainerBlock block = store.getComponent(ref, ItemContainerBlock.getComponentType());
            BlockStateInfo info = store.getComponent(ref, BlockStateInfo.getComponentType());
            if (block == null || info == null) continue;
            Vector3i p = new Vector3i();
            if (!info.fillWorldPos(p)) continue;
            if (p.x == center.x && p.y == center.y && p.z == center.z) continue;
            BlockSection section = store.getComponent(info.getSectionRef(), BlockSection.getComponentType());
            if (section == null) continue;
            BlockType type = BlockType.getAssetMap().getAsset(section.get(info.getIndex()));
            boolean plain = type != null && !isButlerChest(type);
            Item item = type == null ? null : type.getItem();
            String itemId = item != null ? item.getId() : (type != null ? type.getId() : null);
            all.add(new ContainerAdapter(
                    block.getItemContainer(),
                    new int[] {p.x, p.y, p.z},
                    plain,
                    getFilterMode(store, ref),
                    itemId,
                    () -> info.markNeedsSaving(store)));
        }
        return all;
    }

    private static long dist2(int[] a, Vector3i b) {
        long dx = a[0] - b.x, dy = a[1] - b.y, dz = a[2] - b.z;
        return dx * dx + dy * dy + dz * dz;
    }
}
