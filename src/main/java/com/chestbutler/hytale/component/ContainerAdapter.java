package com.chestbutler.hytale.component;

import com.chestbutler.hytale.domain.ChestFilterMode;
import com.chestbutler.hytale.domain.ChestSlotView;
import com.chestbutler.hytale.domain.StorageContainerAdapter;
import com.chestbutler.hytale.domain.StorageNetworkService;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;

/** Exposes a real Hytale {@link ItemContainer} to the pure domain logic. */
public final class ContainerAdapter implements StorageContainerAdapter {
    private final ItemContainer container;
    private final int[] pos;
    private final boolean plain;
    private final ChestFilterMode mode;
    private final String blockItemId;
    private final Runnable onMutate;

    public ContainerAdapter(ItemContainer container, int[] pos, boolean plain,
            ChestFilterMode mode, String blockItemId, Runnable onMutate) {
        this.container = container;
        this.pos = pos;
        this.plain = plain;
        this.mode = mode == null ? ChestFilterMode.SAME_CATEGORY : mode;
        this.blockItemId = blockItemId;
        this.onMutate = onMutate;
    }

    public ContainerAdapter(ItemContainer container, int[] pos, boolean plain) {
        this(container, pos, plain, ChestFilterMode.SAME_CATEGORY, null, null);
    }

    public ItemContainer rawContainer() {
        return container;
    }

    public String blockItemId() {
        return blockItemId;
    }

    @Override
    public int size() {
        return container.getCapacity();
    }

    @Override
    @SuppressWarnings("deprecation")
    public ChestSlotView get(int slot) {
        ItemStack s = container.getItemStack((short) slot);
        if (ItemStack.isEmpty(s)) return null;
        return new ChestSlotView(
                s.getItemId()
                        + "|" + s.getMetadata()
                        + "|" + s.getDurability()
                        + "|" + s.getMaxDurability()
                        + "|" + s.getQualityIndex(),
                categoryOf(s.getItem()),
                s.getQuantity(),
                s);
    }

    @Override
    public void set(int slot, ChestSlotView view) {
        if (view == null) container.removeItemStackFromSlot((short) slot);
        else container.setItemStackForSlot((short) slot, ((ItemStack) view.source()).withQuantity(view.quantity()));
        if (onMutate != null) onMutate.run();
    }

    @Override
    public int maxStack(ChestSlotView item) {
        Item def = ((ItemStack) item.source()).getItem();
        return def == null ? 64 : def.getMaxStack();
    }

    @Override
    public int[] position() {
        return pos;
    }

    @Override
    public boolean isPlainChest() {
        return plain;
    }

    @Override
    public ChestFilterMode filterMode() {
        return mode;
    }

    public static String categoryOf(Item item) {
        if (item == null) return "misc";
        return StorageNetworkService.categorizeItem(
                item.getId(),
                item.getCategories(),
                item.getTool() != null,
                item.getWeapon() != null,
                item.getArmor() != null,
                item.isConsumable());
    }
}
