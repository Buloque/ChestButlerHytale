package com.chestbutler.hytale.listener;

import com.chestbutler.hytale.component.ButlerNetworkState;
import com.chestbutler.hytale.component.ChestNetwork;
import com.chestbutler.hytale.component.ContainerAdapter;
import com.chestbutler.hytale.domain.ChestFilterMode;
import com.chestbutler.hytale.domain.StorageContainerAdapter;
import com.chestbutler.hytale.domain.StorageNetworkService;
import com.chestbutler.hytale.ui.ButlerChestPage;
import com.chestbutler.hytale.ui.ChestFilterPage;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.windows.ContainerBlockWindow;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.event.events.ecs.UseBlockEvent;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.BlockModule.BlockStateInfo;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Map;
import java.util.UUID;
import org.joml.Vector3d;
import org.joml.Vector3i;

public final class ChestListener {
    private static final String STATE_OPEN = "OpenWindow";
    private static final String STATE_CLOSE = "CloseWindow";

    private ChestListener() {}

    /**
     * - Interacting with a Butler Chest opens the unified HUD + native ContainerBlockWindow,
     *   playing the vanilla chest open/close animation and tracking concurrent multiplayer viewers.
     * - Holding Shift/Crouch + F on any plain chest opens that chest's filter/lock dialog.
     */
    public static class BlockInteract extends EntityEventSystem<EntityStore, UseBlockEvent.Pre> {
        public BlockInteract() {
            super(UseBlockEvent.Pre.class);
        }

        @Override
        public void handle(int index, ArchetypeChunk<EntityStore> chunk, Store<EntityStore> store,
                CommandBuffer<EntityStore> buffer, UseBlockEvent.Pre event) {
            if (event.getInteractionType() != InteractionType.Use) return;
            BlockType type = event.getBlockType();
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            Player player = store.getComponent(ref, Player.getComponentType());
            PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
            if (player == null || playerRef == null) return;
            World world = store.getExternalData().getWorld();
            Vector3i pos = event.getTargetBlock();

            if (ChestNetwork.isButlerChest(type)) {
                event.setCancelled(true);
                openButlerChest(ref, store, player, playerRef, world, pos);
                return;
            }

            MovementStatesComponent move = store.getComponent(ref, MovementStatesComponent.getComponentType());
            if (move == null || move.getMovementStates() == null || !move.getMovementStates().crouching) return;

            Store<ChunkStore> chunkStore = world.getChunkStore().getStore();
            Ref<ChunkStore> blockRef = BlockModule.getBlockEntity(world, pos.x, pos.y, pos.z);
            ItemContainerBlock containerBlock = blockRef == null
                    ? null
                    : chunkStore.getComponent(blockRef, ItemContainerBlock.getComponentType());
            if (containerBlock != null) {
                event.setCancelled(true);
                player.getPageManager().openCustomPage(ref, store, new ChestFilterPage(playerRef, world, pos, type));
            }
        }

        private static void openButlerChest(Ref<EntityStore> playerEntityRef, Store<EntityStore> entityStore,
                Player player, PlayerRef playerRef, World world, Vector3i pos) {
            ChunkStore chunkStore = world.getChunkStore();
            Ref<ChunkStore> sectionRef = chunkStore.getChunkSectionReferenceAtBlock(pos.x, pos.y, pos.z);
            if (sectionRef == null || !sectionRef.isValid()) return;

            Store<ChunkStore> cs = chunkStore.getStore();
            Ref<ChunkStore> blockRef = BlockModule.getBlockEntity(cs, sectionRef, pos.x, pos.y, pos.z);
            if (blockRef == null) return;

            ItemContainerBlock containerBlock = cs.getComponent(blockRef, ItemContainerBlock.getComponentType());
            BlockSection blockSection = cs.getComponent(sectionRef, BlockSection.getComponentType());
            if (containerBlock == null || blockSection == null) return;

            BlockType actualType = BlockType.getAssetMap().getAsset(blockSection.get(pos.x, pos.y, pos.z));
            if (actualType == null) return;
            int rotation = blockSection.getRotationIndex(pos.x, pos.y, pos.z);

            UUIDComponent uuidComp = entityStore.getComponent(playerEntityRef, UUIDComponent.getComponentType());
            UUID uuid = uuidComp != null ? uuidComp.getUuid() : playerRef.getUuid();

            ContainerBlockWindow window = new ContainerBlockWindow(
                    pos.x, pos.y, pos.z, rotation, actualType, containerBlock.getItemContainer());
            Map<UUID, ContainerBlockWindow> windows = containerBlock.getWindows();
            windows.put(uuid, window);

            ButlerChestPage page = new ButlerChestPage(playerRef, world, pos, window);
            if (!player.getPageManager().openCustomPageWithWindows(playerEntityRef, entityStore, page, window)) {
                windows.remove(uuid, window);
                page.cleanup();
                return;
            }

            window.registerCloseEvent(ev -> onButlerWindowClosed(world, playerEntityRef, playerRef, uuid, pos, containerBlock, window));

            if (windows.size() == 1) {
                BlockOperations.setBlockInteractionState(
                        chunkStore, sectionRef, pos.x, pos.y, pos.z, actualType, STATE_OPEN, false);
            }
            playStateSound(playerEntityRef, entityStore, actualType, rotation, pos, STATE_OPEN);
        }

        private static void onButlerWindowClosed(World world, Ref<EntityStore> playerEntityRef, PlayerRef playerRef,
                UUID uuid, Vector3i pos, ItemContainerBlock containerBlock, ContainerBlockWindow window) {
            Map<UUID, ContainerBlockWindow> windows = containerBlock.getWindows();
            windows.remove(uuid, window);

            // In multiplayer, only close the lid and auto-store when the LAST viewer closes the chest!
            if (!windows.isEmpty()) return;

            ChunkStore chunkStore = world.getChunkStore();
            Ref<ChunkStore> sectionRef = chunkStore.getChunkSectionReferenceAtBlock(pos.x, pos.y, pos.z);
            if (sectionRef != null && sectionRef.isValid()) {
                Store<ChunkStore> cs = chunkStore.getStore();
                BlockSection blockSection = cs.getComponent(sectionRef, BlockSection.getComponentType());
                if (blockSection != null) {
                    BlockType curType = BlockType.getAssetMap().getAsset(blockSection.get(pos.x, pos.y, pos.z));
                    if (curType != null) {
                        int rotation = blockSection.getRotationIndex(pos.x, pos.y, pos.z);
                        BlockOperations.setBlockInteractionState(
                                chunkStore, sectionRef, pos.x, pos.y, pos.z, curType, STATE_CLOSE, false);
                        if (playerEntityRef != null && playerEntityRef.isValid()) {
                            playStateSound(playerEntityRef, playerEntityRef.getStore(), curType, rotation, pos, STATE_CLOSE);
                        }
                    }
                }
                Ref<ChunkStore> blockRef = BlockModule.getBlockEntity(cs, sectionRef, pos.x, pos.y, pos.z);
                BlockStateInfo info = blockRef == null ? null : cs.getComponent(blockRef, BlockStateInfo.getComponentType());
                ContainerAdapter butler = new ContainerAdapter(
                        containerBlock.getItemContainer(),
                        new int[] {pos.x, pos.y, pos.z},
                        false,
                        ChestFilterMode.SAME_CATEGORY,
                        null,
                        info == null ? null : () -> info.markNeedsSaving(cs));
                if (StorageNetworkService.hasItems(butler)) {
                    java.util.List<StorageContainerAdapter> nearby = ChestNetwork.nearby(world, pos);
                    StorageNetworkService.sortFrom(butler, nearby, ButlerNetworkState.isMixChests(world));
                    int freeAfter = StorageNetworkService.countEmptySlots(nearby);
                    if (StorageNetworkService.hasItems(butler)) {
                        ButlerNetworkState.setSpaceWarning(world, true, freeAfter);
                    } else {
                        ButlerNetworkState.setSpaceWarning(world, false, freeAfter);
                    }
                    ButlerChestPage.notifyNetworkChanged(world);
                }
            }
        }

        private static void playStateSound(Ref<EntityStore> entityRef, ComponentAccessor<EntityStore> accessor,
                BlockType baseType, int rotation, Vector3i pos, String stateName) {
            BlockType stateType = baseType.getBlockForState(stateName);
            if (stateType == null) return;
            int soundIdx = stateType.getInteractionSoundEventIndex();
            if (soundIdx == 0) return;
            Vector3d center = new Vector3d();
            baseType.getBlockCenter(rotation, center);
            center.add(pos.x, pos.y, pos.z);
            SoundUtil.playSoundEvent3d(entityRef, soundIdx, center, accessor);
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Player.getComponentType();
        }
    }
}
