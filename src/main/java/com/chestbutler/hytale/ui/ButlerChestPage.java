package com.chestbutler.hytale.ui;

import com.chestbutler.hytale.component.ButlerNetworkState;
import com.chestbutler.hytale.component.ChestNetwork;
import com.chestbutler.hytale.component.ContainerAdapter;
import com.chestbutler.hytale.domain.ChestFilterMode;
import com.chestbutler.hytale.domain.ChestSlotView;
import com.chestbutler.hytale.domain.StorageContainerAdapter;
import com.chestbutler.hytale.domain.StorageNetworkService;
import com.chestbutler.hytale.domain.StorageNetworkService.TidyResult;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.event.EventRegistration;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.entity.entities.player.windows.ContainerBlockWindow;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.BlockModule.BlockStateInfo;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.joml.Vector3i;

/**
 * Unified ChestButler HUD (multiplayer-safe, ItemSlotButton grids with left/right/double-click & Shift+sweep):
 * - Center column: Butler Chest (Single 18 or Double 36) + "Guardar" + Player Storage & Hotbar.
 * - Side column: accent-insensitive word search + Network Extractor + Nearby Chest Filters + '?' Shift+F tooltip.
 */
public class ButlerChestPage extends InteractiveCustomUIPage<ButlerChestPage.Data> {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final Set<ButlerChestPage> ACTIVE_PAGES = ConcurrentHashMap.newKeySet();

    public static class Data {
        String action;

        public static final BuilderCodec<Data> CODEC = BuilderCodec.builder(Data.class, Data::new)
                .append(new KeyedCodec<>("Action", Codec.STRING), (d, v) -> d.action = v, d -> d.action).add()
                .build();
    }

    private final World world;
    private final Vector3i origin;
    private final ContainerBlockWindow window;
    private final List<EventRegistration<?, ?>> subscriptions = new ArrayList<>();
    private volatile boolean closed = false;
    private boolean suppressAutoSync = false;
    private String query = "";
    private boolean showChestFilters = false;
    private boolean includeHotbar = false;
    private String warningText = "";
    private String infoText = "";
    private String lastClickAction = "";
    private String lastClickKey = "";
    private long lastClickMs = 0L;

    public ButlerChestPage(PlayerRef playerRef, World world, Vector3i origin, ContainerBlockWindow window) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.world = world;
        this.origin = origin;
        this.window = window;
    }

    /** Refreshes all open ButlerChestPages in the same world when multiplayer chest contents change. */
    public static void notifyNetworkChanged(World changedWorld) {
        for (ButlerChestPage page : ACTIVE_PAGES) {
            if (!page.closed && page.world == changedWorld) {
                page.pushLiveSync();
            }
        }
    }

    @Override
    public void build(Ref<EntityStore> ref, UICommandBuilder cmd, UIEventBuilder events, Store<EntityStore> store) {
        cmd.append("Pages/ButlerChestPage.ui");
        subscribeContainerChanges(ref, store);
        ACTIVE_PAGES.add(this);
        bindStaticEvents(events);
        refreshAll(ref, store, cmd, events);
    }

    @Override
    public void handleDataEvent(Ref<EntityStore> ref, Store<EntityStore> store, String dataString) {
        if (closed || dataString == null || dataString.isBlank()) return;
        JsonObject json;
        try {
            json = JsonParser.parseString(dataString).getAsJsonObject();
        } catch (Exception e) {
            LOGGER.atWarning().log("Invalid UI event JSON: %s", dataString);
            return;
        }

        String action = str(json, "Action");
        String searchQuery = str(json, "@SearchQuery");

        if ("SweepStorage".equals(action) || "SweepHotbar".equals(action) || "SweepChest".equals(action)) {
            if (!bool(json, "ShiftHeld", "IsShiftHeld")) return;
        }

        warningText = "";
        infoText = "";
        if (searchQuery != null) {
            query = searchQuery.trim();
        }

        ContainerAdapter butler = butlerAdapter();
        ContainerAdapter playerCombined = playerCombinedAdapter(ref, store);
        boolean chestOrNetworkMutated = false;
        boolean playerMutated = false;
        boolean broadcastSync = false;

        suppressAutoSync = true;
        try {
            if ("ToggleTab".equals(action)) {
                showChestFilters = !showChestFilters;
            } else if ("ToggleMix".equals(action)) {
                ButlerNetworkState.toggleMixChests(world);
                broadcastSync = true;
            } else if ("ToggleIncludeHotbar".equals(action)) {
                includeHotbar = !includeHotbar;
            } else if ("Store".equals(action) && butler != null) {
                List<StorageContainerAdapter> nearby = ChestNetwork.nearby(world, origin);
                int moved = StorageNetworkService.sortFrom(butler, nearby, ButlerNetworkState.isMixChests(world));
                int freeAfter = StorageNetworkService.countEmptySlots(nearby);
                chestOrNetworkMutated = moved > 0;
                if (StorageNetworkService.hasItems(butler)) {
                    ButlerNetworkState.setSpaceWarning(world, true, freeAfter);
                    warningText = ChestNetwork.tr(
                            playerRef,
                            "server.customUI.chestButler.chestFullWarning",
                            "Warning: No space left in nearby chests!");
                } else {
                    ButlerNetworkState.setSpaceWarning(world, false, freeAfter);
                    if (moved > 0) {
                        infoText = ChestNetwork.tr(playerRef, "server.customUI.chestButler.storedFeedback", "Items stored!");
                    }
                }
            } else if ("Tidy".equals(action)) {
                List<StorageContainerAdapter> nearby = ChestNetwork.nearby(world, origin);
                if (butler != null && StorageNetworkService.hasItems(butler)) {
                    StorageNetworkService.sortFrom(butler, nearby, ButlerNetworkState.isMixChests(world));
                }
                TidyResult res = StorageNetworkService.tidy(nearby);
                int freeAfter = StorageNetworkService.countEmptySlots(nearby);
                chestOrNetworkMutated = true;
                if (res.noSpaceLeft() || (butler != null && StorageNetworkService.hasItems(butler))) {
                    ButlerNetworkState.setSpaceWarning(world, true, freeAfter);
                    warningText = ChestNetwork.tr(
                            playerRef,
                            "server.customUI.chestButler.tidiedNoSpaceWarning",
                            "Warning: No free space left in nearby chests!");
                } else if (res.overflowedToNextChest()) {
                    ButlerNetworkState.setSpaceWarning(world, false, freeAfter);
                    warningText = ChestNetwork.tr(
                            playerRef,
                            "server.customUI.chestButler.tidiedOverflowWarning",
                            "Organized! Full chest overflowed into the next.");
                } else {
                    ButlerNetworkState.setSpaceWarning(world, false, freeAfter);
                    infoText = ChestNetwork.tr(
                            playerRef,
                            "server.customUI.chestButler.tidiedFeedback",
                            "Chests organized!");
                }
            } else if ("DepositAll".equals(action) && butler != null) {
                ContainerAdapter storage = playerSectionAdapter(ref, store, true);
                ContainerAdapter hotbar = includeHotbar ? playerSectionAdapter(ref, store, false) : null;
                boolean hadItems = (storage != null && StorageNetworkService.hasItems(storage))
                        || (hotbar != null && StorageNetworkService.hasItems(hotbar));
                int moved = storage != null ? StorageNetworkService.depositAll(storage, butler) : 0;
                if (hotbar != null) {
                    moved += StorageNetworkService.depositAll(hotbar, butler);
                }
                if (moved > 0) {
                    chestOrNetworkMutated = true;
                    playerMutated = true;
                }
                boolean stillHasItems = (storage != null && StorageNetworkService.hasItems(storage))
                        || (hotbar != null && StorageNetworkService.hasItems(hotbar));
                if (stillHasItems) {
                    warningText = ChestNetwork.tr(
                            playerRef,
                            "server.customUI.chestButler.depositFullWarning",
                            "Warning: Butler Chest deposit is full!");
                } else if (moved > 0) {
                    infoText = ChestNetwork.tr(
                            playerRef,
                            "server.customUI.chestButler.depositedFeedback",
                            "Items sent to deposit!");
                } else if (!hadItems) {
                    infoText = includeHotbar
                            ? ChestNetwork.tr(
                                    playerRef,
                                    "server.customUI.chestButler.inventoryEmptyInfo",
                                    "Your inventory is already empty.")
                            : ChestNetwork.tr(
                                    playerRef,
                                    "server.customUI.chestButler.backpackEmptyInfo",
                                    "Backpack is empty (hotbar items kept).");
                }
            } else if (("DepositStorage".equals(action) || "SweepStorage".equals(action)) && butler != null) {
                ContainerAdapter storage = playerSectionAdapter(ref, store, true);
                if (storage != null) {
                    int slot = parseSlot(str(json, "Slot"));
                    int moved = transfer(storage, slot, str(json, "Amount"), action, butler);
                    if (moved > 0) {
                        chestOrNetworkMutated = true;
                        playerMutated = true;
                    } else if (slot >= 0 && slot < storage.size() && storage.get(slot) != null) {
                        warningText = ChestNetwork.tr(
                                playerRef, "server.customUI.chestButler.chestFullWarning", "Butler Chest is full!");
                    }
                }
            } else if (("DepositHotbar".equals(action) || "SweepHotbar".equals(action)) && butler != null) {
                ContainerAdapter hotbar = playerSectionAdapter(ref, store, false);
                if (hotbar != null) {
                    int slot = parseSlot(str(json, "Slot"));
                    int moved = transfer(hotbar, slot, str(json, "Amount"), action, butler);
                    if (moved > 0) {
                        chestOrNetworkMutated = true;
                        playerMutated = true;
                    } else if (slot >= 0 && slot < hotbar.size() && hotbar.get(slot) != null) {
                        warningText = ChestNetwork.tr(
                                playerRef, "server.customUI.chestButler.chestFullWarning", "Butler Chest is full!");
                    }
                }
            } else if (("WithdrawChest".equals(action) || "SweepChest".equals(action))
                    && butler != null && playerCombined != null) {
                int slot = parseSlot(str(json, "Slot"));
                int moved = transfer(butler, slot, str(json, "Amount"), action, playerCombined);
                if (moved > 0) {
                    chestOrNetworkMutated = true;
                    playerMutated = true;
                } else if (slot >= 0 && slot < butler.size() && butler.get(slot) != null) {
                    warningText = ChestNetwork.tr(
                            playerRef, "server.customUI.chestButler.playerFullWarning", "Your inventory is full!");
                }
            } else if (("PullOne".equals(action) || "PullStack".equals(action)) && playerCombined != null) {
                String itemKey = str(json, "Item");
                if (itemKey != null) {
                    List<StorageContainerAdapter> chests = ChestNetwork.nearby(world, origin);
                    int amount = "PullOne".equals(action) ? 1 : stackSize(chests, itemKey);
                    int moved = StorageNetworkService.pull(chests, itemKey, amount, playerCombined);
                    chestOrNetworkMutated = moved > 0;
                    if (moved > 0) playerMutated = true;
                    if (moved == 0 && amount > 0) {
                        warningText = ChestNetwork.tr(
                                playerRef,
                                "server.customUI.chestButler.playerFullWarning",
                                "Your inventory is full!");
                    }
                }
            } else if ("CycleChestMode".equals(action)) {
                Vector3i target = parsePos(str(json, "Pos"));
                if (target != null) {
                    ChestFilterMode next = ChestNetwork.getFilterMode(world, target).next();
                    ChestNetwork.setFilterMode(world, target, next);
                    chestOrNetworkMutated = true;
                }
            }
        } finally {
            suppressAutoSync = false;
        }

        if (chestOrNetworkMutated) {
            markChestDirty();
        }
        if (playerMutated) {
            markPlayerDirty(ref, store);
        }

        UICommandBuilder cmd = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        refreshAll(ref, store, cmd, events);
        sendUpdate(cmd, events, false);

        if (chestOrNetworkMutated || broadcastSync) {
            for (ButlerChestPage other : ACTIVE_PAGES) {
                if (other != this && !other.closed && other.world == this.world) {
                    other.pushLiveSync();
                }
            }
        }
    }

    private int transfer(StorageContainerAdapter from, int slot, String amountMode, String action, StorageContainerAdapter to) {
        if (slot < 0 || slot >= from.size()) return 0;
        long now = System.currentTimeMillis();
        if ("AllSame".equals(amountMode)) {
            ChestSlotView clicked = from.get(slot);
            String key = clicked != null ? clicked.key()
                    : (action.equals(lastClickAction) && now - lastClickMs <= 500L ? lastClickKey : null);
            if (key == null) return 0;
            int totalMoved = 0;
            for (int i = 0; i < from.size(); i++) {
                ChestSlotView v = from.get(i);
                if (v != null && v.key().equals(key)) {
                    totalMoved += StorageNetworkService.transferSlot(from, i, v.quantity(), to);
                }
            }
            lastClickKey = "";
            return totalMoved;
        }
        ChestSlotView clicked = from.get(slot);
        if (clicked != null && !"1".equals(amountMode)) {
            lastClickAction = action;
            lastClickKey = clicked.key();
            lastClickMs = now;
        }
        int qty = "1".equals(amountMode) ? 1 : Integer.MAX_VALUE;
        return StorageNetworkService.transferSlot(from, slot, qty, to);
    }

    @Override
    public void onDismiss(Ref<EntityStore> ref, Store<EntityStore> store) {
        cleanup();
        super.onDismiss(ref, store);
    }

    public void cleanup() {
        closed = true;
        ACTIVE_PAGES.remove(this);
        for (EventRegistration<?, ?> reg : subscriptions) {
            reg.unregister();
        }
        subscriptions.clear();
    }

    private void subscribeContainerChanges(Ref<EntityStore> ref, Store<EntityStore> store) {
        if (window != null && window.getItemContainer() != null) {
            subscriptions.add(window.getItemContainer().registerChangeEvent(ev -> onContainerMutated(true)));
        }
        InventoryComponent storage = store.getComponent(ref, InventoryComponent.Storage.getComponentType());
        if (storage != null && storage.getInventory() != null) {
            subscriptions.add(storage.getInventory().registerChangeEvent(ev -> onContainerMutated(false)));
        }
        InventoryComponent hotbar = store.getComponent(ref, InventoryComponent.Hotbar.getComponentType());
        if (hotbar != null && hotbar.getInventory() != null) {
            subscriptions.add(hotbar.getInventory().registerChangeEvent(ev -> onContainerMutated(false)));
        }
    }

    private void onContainerMutated(boolean sharedChestChanged) {
        if (closed || suppressAutoSync) return;
        if (sharedChestChanged) markChestDirty();
        pushLiveSync();
    }

    private void markChestDirty() {
        Store<ChunkStore> cs = world.getChunkStore().getStore();
        Ref<ChunkStore> blockRef = BlockModule.getBlockEntity(world, origin.x, origin.y, origin.z);
        BlockStateInfo info = blockRef == null ? null : cs.getComponent(blockRef, BlockStateInfo.getComponentType());
        if (info != null) info.markNeedsSaving(cs);
    }

    private static void markPlayerDirty(Ref<EntityStore> ref, Store<EntityStore> store) {
        InventoryComponent s = store.getComponent(ref, InventoryComponent.Storage.getComponentType());
        if (s != null) s.markDirty();
        InventoryComponent h = store.getComponent(ref, InventoryComponent.Hotbar.getComponentType());
        if (h != null) h.markDirty();
    }

    private void pushLiveSync() {
        if (closed || playerRef == null) return;
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return;
        Store<EntityStore> store = ref.getStore();
        UICommandBuilder cmd = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        refreshAll(ref, store, cmd, events);
        sendUpdate(cmd, events, false);
    }

    private void bindStaticEvents(UIEventBuilder events) {
        events.addEventBinding(CustomUIEventBindingType.ValueChanged, "#SearchInput",
                EventData.of("@SearchQuery", "#SearchInput.Value"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#StoreButtonSingle",
                EventData.of("Action", "Store"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#StoreButtonDouble",
                EventData.of("Action", "Store"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#MixChestsSingleBtn",
                EventData.of("Action", "ToggleMix"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#MixChestsDoubleBtn",
                EventData.of("Action", "ToggleMix"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#IncludeHotbarBtn",
                EventData.of("Action", "ToggleIncludeHotbar"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#DepositAllBtn",
                EventData.of("Action", "DepositAll"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#TidyButton",
                EventData.of("Action", "Tidy"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#ToggleTabBtn",
                EventData.of("Action", "ToggleTab"), false);
    }

    private void refreshAll(Ref<EntityStore> ref, Store<EntityStore> store, UICommandBuilder cmd, UIEventBuilder events) {
        List<StorageContainerAdapter> nearby = ChestNetwork.nearby(world, origin);
        int freeSlots = StorageNetworkService.countEmptySlots(nearby);
        ContainerAdapter butler = butlerAdapter();
        boolean butlerHasItems = butler != null && StorageNetworkService.hasItems(butler);
        boolean persistentWarning = ButlerNetworkState.checkAndGetSpaceWarning(world, freeSlots, butlerHasItems);
        String effectiveWarning = !warningText.isEmpty()
                ? warningText
                : (persistentWarning
                        ? ChestNetwork.tr(
                                playerRef,
                                "server.customUI.chestButler.chestFullWarning",
                                "Warning: No space left in nearby chests!")
                        : "");

        cmd.set("#WarningBanner.Visible", !effectiveWarning.isEmpty());
        cmd.set("#WarningLabel.Text", effectiveWarning);
        cmd.set("#InfoBanner.Visible", effectiveWarning.isEmpty() && !infoText.isEmpty());
        cmd.set("#InfoLabel.Text", infoText);

        cmd.set("#PullerPanel.Visible", !showChestFilters);
        cmd.set("#ChestsPanel.Visible", showChestFilters);
        cmd.set("#PullerTitleWrap.Visible", !showChestFilters);
        cmd.set("#ChestsTitleWrap.Visible", showChestFilters);
        cmd.set("#ToggleTabBtn.Text", showChestFilters
                ? ChestNetwork.tr(playerRef, "server.customUI.chestButler.tabPuller", "Extractor")
                : ChestNetwork.tr(playerRef, "server.customUI.chestButler.tabChests", "Chest Filters"));
        String mixLabel = ButlerNetworkState.isMixChests(world)
                ? ChestNetwork.tr(playerRef, "server.customUI.chestButler.mixOn", "Mix: ON")
                : ChestNetwork.tr(playerRef, "server.customUI.chestButler.mixOff", "Mix: OFF");
        cmd.set("#MixChestsSingleBtn.Text", mixLabel);
        cmd.set("#MixChestsDoubleBtn.Text", mixLabel);
        cmd.set("#IncludeHotbarBtn.Text", includeHotbar
                ? ChestNetwork.tr(playerRef, "server.customUI.chestButler.includeHotbarOn", "Hotbar: ON")
                : ChestNetwork.tr(playerRef, "server.customUI.chestButler.includeHotbarOff", "Hotbar: OFF"));

        cmd.set("#FreeSpaceLabel.Text", String.format(
                ChestNetwork.tr(playerRef, "server.customUI.chestButler.freeSlots", "(%d free)"), freeSlots));

        boolean isDouble = butler != null && butler.size() > 18;
        cmd.set("#SorterSingleBox.Visible", !isDouble);
        cmd.set("#SorterDoubleBox.Visible", isDouble);
        if (butler != null) {
            String chestGrid = isDouble ? "#ChestSlotsDouble" : "#ChestSlotsSingle";
            int slotCount = isDouble ? 36 : 18;
            fillSlotGrid(cmd, events, chestGrid, butler.rawContainer(), slotCount, "WithdrawChest", "SweepChest");
        }

        ContainerAdapter storage = playerSectionAdapter(ref, store, true);
        if (storage != null) {
            fillSlotGrid(cmd, events, "#StorageSlots", storage.rawContainer(), 36, "DepositStorage", "SweepStorage");
        }

        ContainerAdapter hotbar = playerSectionAdapter(ref, store, false);
        if (hotbar != null) {
            fillSlotGrid(cmd, events, "#HotbarSlots", hotbar.rawContainer(), 9, "DepositHotbar", "SweepHotbar");
        }

        if (showChestFilters) {
            fillChestFilters(cmd, events);
        } else {
            fillPullerList(cmd, events, nearby);
        }
    }

    private void fillSlotGrid(UICommandBuilder cmd, UIEventBuilder events,
            String gridSelector, ItemContainer container, int maxSlots, String clickAction, String sweepAction) {
        cmd.clear(gridSelector);
        int limit = Math.min(maxSlots, container.getCapacity());
        for (int i = 0; i < limit; i++) {
            cmd.append(gridSelector, "Pages/ButlerSlot.ui");
            String cell = gridSelector + "[" + i + "]";
            ItemStack stack = container.getItemStack((short) i);
            if (ItemStack.isEmpty(stack)) {
                events.addEventBinding(CustomUIEventBindingType.Activating, cell + " #Btn",
                        EventData.of("Action", clickAction).append("Slot", String.valueOf(i)).append("Amount", "AllSame"), false);
                continue;
            }
            cmd.set(cell + " #Icon.ItemId", stack.getItemId());
            if (stack.getQuantity() > 1) {
                cmd.set(cell + " #Qty.Text", String.valueOf(stack.getQuantity()));
            }
            String slotIdx = String.valueOf(i);
            events.addEventBinding(CustomUIEventBindingType.Activating, cell + " #Btn",
                    EventData.of("Action", clickAction).append("Slot", slotIdx).append("Amount", "Stack"), false);
            events.addEventBinding(CustomUIEventBindingType.RightClicking, cell + " #Btn",
                    EventData.of("Action", clickAction).append("Slot", slotIdx).append("Amount", "1"), false);
            events.addEventBinding(CustomUIEventBindingType.DoubleClicking, cell + " #Btn",
                    EventData.of("Action", clickAction).append("Slot", slotIdx).append("Amount", "AllSame"), false);
            events.addEventBinding(CustomUIEventBindingType.MouseEntered, cell + " #Btn",
                    EventData.of("Action", sweepAction).append("Slot", slotIdx).append("Amount", "Stack"), false);
        }
    }

    private void fillPullerList(UICommandBuilder cmd, UIEventBuilder events, List<StorageContainerAdapter> nearby) {
        cmd.clear("#List");
        Map<String, ChestSlotView> items = StorageNetworkService.aggregate(nearby);
        int i = 0;
        for (Map.Entry<String, ChestSlotView> e : items.entrySet()) {
            ChestSlotView view = e.getValue();
            ItemStack stack = (ItemStack) view.source();
            if (!matchesSearch(stack)) continue;
            String row = "#List[" + i++ + "]";
            cmd.append("#List", "Pages/ButlerPullerRow.ui");
            cmd.set(row + " #Icon.ItemId", stack.getItemId());
            cmd.set(row + " #Name.TextSpans", stack.getDisplayName());
            cmd.set(row + " #Count.Text", "x" + view.quantity());
            events.addEventBinding(CustomUIEventBindingType.Activating, row + " #One",
                    EventData.of("Action", "PullOne").append("Item", e.getKey()), false);
            events.addEventBinding(CustomUIEventBindingType.Activating, row + " #Stack",
                    EventData.of("Action", "PullStack").append("Item", e.getKey()), false);
        }
        if (i == 0) {
            String empty = ChestNetwork.tr(playerRef, "server.customUI.chestButler.emptyNetwork", "No matching items.");
            cmd.appendInline("#List", "Label { Text: \"" + escapeUi(empty) + "\"; Style: (HorizontalAlignment: Center, TextColor: #878e9c); }");
        }
    }

    private void fillChestFilters(UICommandBuilder cmd, UIEventBuilder events) {
        cmd.clear("#ChestList");
        List<ContainerAdapter> chests = ChestNetwork.nearbyAllPlain(world, origin);
        int i = 0;
        for (ContainerAdapter c : chests) {
            String row = "#ChestList[" + i++ + "]";
            cmd.append("#ChestList", "Pages/ButlerChestFilterRow.ui");
            String itemId = c.blockItemId();
            if (itemId != null) {
                cmd.set(row + " #Icon.ItemId", itemId);
                Item def = Item.getAssetMap().getAsset(itemId);
                Message nameMsg = def != null && def.getTranslationKey() != null
                        ? Message.translation(def.getTranslationKey())
                        : Message.raw(itemId);
                cmd.set(row + " #Name.TextSpans", nameMsg);
            }
            int[] p = c.position();
            String posKey = p[0] + "," + p[1] + "," + p[2];
            cmd.set(row + " #Pos.Text", "(" + p[0] + ", " + p[1] + ", " + p[2] + ")");
            cmd.set(row + " #ModeBtn.Text", ChestNetwork.modeLabel(playerRef, c.filterMode()));
            events.addEventBinding(CustomUIEventBindingType.Activating, row + " #ModeBtn",
                    EventData.of("Action", "CycleChestMode").append("Pos", posKey), false);
        }
        if (i == 0) {
            String empty = ChestNetwork.tr(playerRef, "server.customUI.chestButler.noChests", "No nearby plain chests.");
            cmd.appendInline("#ChestList", "Label { Text: \"" + escapeUi(empty) + "\"; Style: (HorizontalAlignment: Center, TextColor: #878e9c); }");
        }
    }

    private boolean matchesSearch(ItemStack stack) {
        if (query.isEmpty()) return true;
        String candidate = stack.getItemId();
        Item def = stack.getItem();
        if (def != null && def.getTranslationKey() != null) {
            candidate = ChestNetwork.tr(playerRef, def.getTranslationKey(), "") + " " + candidate;
        }
        return StorageNetworkService.matchesQuery(candidate, query);
    }

    private ContainerAdapter butlerAdapter() {
        Store<ChunkStore> chunkStore = world.getChunkStore().getStore();
        Ref<ChunkStore> blockRef = BlockModule.getBlockEntity(world, origin.x, origin.y, origin.z);
        if (blockRef == null) return null;
        ItemContainerBlock block = chunkStore.getComponent(blockRef, ItemContainerBlock.getComponentType());
        BlockStateInfo info = chunkStore.getComponent(blockRef, BlockStateInfo.getComponentType());
        if (block == null) return null;
        return new ContainerAdapter(
                block.getItemContainer(),
                new int[] {origin.x, origin.y, origin.z},
                false,
                ChestFilterMode.SAME_CATEGORY,
                null,
                info == null ? null : () -> info.markNeedsSaving(chunkStore));
    }

    @SuppressWarnings("unchecked")
    private static ContainerAdapter playerCombinedAdapter(Ref<EntityStore> ref, Store<EntityStore> store) {
        ItemContainer combined = InventoryComponent.getCombined(store, ref, InventoryComponent.HOTBAR_FIRST);
        if (combined == null) return null;
        return new ContainerAdapter(combined, new int[3], false, ChestFilterMode.SAME_CATEGORY, null, () -> markPlayerDirty(ref, store));
    }

    private static ContainerAdapter playerSectionAdapter(Ref<EntityStore> ref, Store<EntityStore> store, boolean storageSection) {
        InventoryComponent comp = storageSection
                ? store.getComponent(ref, InventoryComponent.Storage.getComponentType())
                : store.getComponent(ref, InventoryComponent.Hotbar.getComponentType());
        if (comp == null || comp.getInventory() == null) return null;
        return new ContainerAdapter(comp.getInventory(), new int[3], false, ChestFilterMode.SAME_CATEGORY, null, comp::markDirty);
    }

    private static int stackSize(List<StorageContainerAdapter> chests, String key) {
        for (StorageContainerAdapter c : chests)
            for (int i = 0; i < c.size(); i++) {
                ChestSlotView v = c.get(i);
                if (v != null && v.key().equals(key)) return c.maxStack(v);
            }
        return 0;
    }

    private static int parseSlot(String raw) {
        if (raw == null) return -1;
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static Vector3i parsePos(String raw) {
        if (raw == null) return null;
        try {
            String[] parts = raw.split(",");
            if (parts.length != 3) return null;
            return new Vector3i(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String str(JsonObject json, String key) {
        JsonElement el = json.get(key);
        return (el != null && !el.isJsonNull()) ? el.getAsString() : null;
    }

    private static boolean bool(JsonObject json, String... keys) {
        for (String key : keys) {
            JsonElement el = json.get(key);
            if (el == null || el.isJsonNull()) continue;
            try {
                if (el.getAsBoolean()) return true;
            } catch (Exception ignored) {
                if ("true".equalsIgnoreCase(el.getAsString())) return true;
            }
        }
        return false;
    }

    private static String escapeUi(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
