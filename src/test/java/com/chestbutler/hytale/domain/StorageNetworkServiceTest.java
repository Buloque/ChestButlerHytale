package com.chestbutler.hytale.domain;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class StorageNetworkServiceTest {
    static final int MAX = 64;

    static class Fake implements StorageContainerAdapter {
        final ChestSlotView[] slots;
        final int[] pos;
        final boolean plain;
        ChestFilterMode mode = ChestFilterMode.SAME_CATEGORY;

        Fake(int size, int x, boolean plain) {
            slots = new ChestSlotView[size];
            pos = new int[] {x, 0, 0};
            this.plain = plain;
        }

        Fake mode(ChestFilterMode m) {
            this.mode = m;
            return this;
        }

        Fake put(int slot, String key, String category, int q) {
            slots[slot] = new ChestSlotView(key, category, q, null);
            return this;
        }

        Fake put(int slot, String key, int q) {
            return put(slot, key, "block", q);
        }

        int total(String key) {
            int t = 0;
            for (ChestSlotView v : slots) if (v != null && v.key().equals(key)) t += v.quantity();
            return t;
        }

        public int size() { return slots.length; }
        public ChestSlotView get(int s) { return slots[s]; }
        public void set(int s, ChestSlotView v) { slots[s] = v; }
        public int maxStack(ChestSlotView v) { return MAX; }
        public int[] position() { return pos; }
        public boolean isPlainChest() { return plain; }
        public ChestFilterMode filterMode() { return mode; }
    }

    static Fake chest(int size) { return new Fake(size, 1, true); }

    @Test
    void searchIgnoresAccentsAndCaseAndWordOrder() {
        assertTrue(StorageNetworkService.matchesQuery("Baú Rústico — Pequeno", "bau"));
        assertTrue(StorageNetworkService.matchesQuery("Baú Rústico — Pequeno", "rustico baú"));
        assertTrue(StorageNetworkService.matchesQuery("Minério de Ferro", "minerio ferro"));
        assertTrue(StorageNetworkService.matchesQuery("Maçã Dourada", "maca"));
        assertFalse(StorageNetworkService.matchesQuery("Baú Rústico — Pequeno", "espada"));
    }

    @Test
    void sorterPrefersExactItemBeforeCategoryMatch() {
        Fake categoryChest = chest(3).put(0, "sword_iron", "weapon", 1);
        Fake exactChest = chest(3).put(0, "sword_copper", "weapon", 1).mode(ChestFilterMode.SAME_ITEMS);
        Fake sorter = chest(3).put(0, "sword_copper", "weapon", 2).put(1, "bow_wood", "weapon", 1);

        StorageNetworkService.sortFrom(sorter, List.of(categoryChest, exactChest));
        assertEquals(3, exactChest.total("sword_copper"));
        assertEquals(0, categoryChest.total("sword_copper"));
        assertEquals(1, categoryChest.total("bow_wood"));
        assertNull(sorter.get(0));
        assertNull(sorter.get(1));
    }

    @Test
    void unknownItemGoesToSimilarChestThenEmptyChest() {
        Fake oreChest = chest(2).put(0, "ore_iron", "ore", 5);
        Fake emptyChest = chest(2);
        Fake strictEmpty = chest(2).mode(ChestFilterMode.SAME_ITEMS);
        Fake sorter = chest(4).put(0, "ore_gold", "ore", 3).put(1, "apple", "food", 2).put(2, "pear", "food", 1);

        StorageNetworkService.sortFrom(sorter, List.of(strictEmpty, oreChest, emptyChest));
        assertEquals(3, oreChest.total("ore_gold"));
        assertEquals(2, emptyChest.total("apple"));
        assertEquals(1, emptyChest.total("pear"));
        assertEquals(0, strictEmpty.total("apple"));
        assertFalse(StorageNetworkService.hasItems(sorter));
    }

    @Test
    void sameItemsModeRejectsDifferentItemOfSameCategory() {
        Fake strictWeaponChest = chest(3).put(0, "sword_iron", "weapon", 1).mode(ChestFilterMode.SAME_ITEMS);
        Fake sorter = chest(2).put(0, "bow_wood", "weapon", 1).put(1, "sword_iron", "weapon", 2);

        StorageNetworkService.sortFrom(sorter, List.of(strictWeaponChest));
        assertEquals(3, strictWeaponChest.total("sword_iron"));
        assertEquals(0, strictWeaponChest.total("bow_wood"));
        assertTrue(StorageNetworkService.hasItems(sorter));
    }

    @Test
    void blockedChestIsCompletelyInaccessible() {
        Fake blocked = chest(3).put(0, "wood", "block", 20).mode(ChestFilterMode.BLOCKED);
        Fake open = chest(3).put(0, "wood", "block", 10);
        Fake sorter = chest(2).put(0, "wood", "block", 5);
        Fake player = chest(4);

        assertEquals(List.of(open), StorageNetworkService.nearby(new int[] {0, 0, 0}, 24, List.of(blocked, open)));

        StorageNetworkService.sortFrom(sorter, List.of(blocked, open));
        assertEquals(20, blocked.total("wood"));
        assertEquals(15, open.total("wood"));

        assertEquals(15, StorageNetworkService.aggregate(List.of(blocked, open)).get("wood").quantity());
        assertEquals(15, StorageNetworkService.pull(List.of(blocked, open), "wood", 64, player));
        assertEquals(20, blocked.total("wood"));
        assertEquals(0, open.total("wood"));

        blocked.put(1, "wood", "block", 5);
        StorageNetworkService.tidy(List.of(blocked, open));
        assertEquals(20, blocked.get(0).quantity());
        assertEquals(5, blocked.get(1).quantity());
    }

    @Test
    void sorterCompletesStackThenUsesNextFreeSlot() {
        Fake dest = chest(3).put(0, "wood", 40), sorter = chest(3).put(0, "wood", 30);
        StorageNetworkService.sortFrom(sorter, List.of(dest));
        assertEquals(64, dest.get(0).quantity());
        assertEquals(6, dest.get(1).quantity());
        assertNull(sorter.get(0));
    }

    @Test
    void sorterKeepsRemainderWhenNetworkFull() {
        Fake dest = chest(1).put(0, "wood", "block", 60);
        Fake sorter = chest(2).put(0, "wood", "block", 10).put(1, "apple", "food", 3);
        StorageNetworkService.sortFrom(sorter, List.of(dest));
        assertEquals(64, dest.total("wood"));
        assertEquals(6, sorter.get(0).quantity());
        assertEquals(3, sorter.get(1).quantity());
        assertTrue(StorageNetworkService.hasItems(sorter));
        assertTrue(StorageNetworkService.hasNoEmptySlots(List.of(dest)));
    }

    @Test
    void depositAllRespectsButlerCapacityAndKeepsRemainderInInventory() {
        Fake inv = chest(4).put(0, "wood", 64).put(1, "stone", 64).put(2, "iron", 10);
        Fake butler = chest(2).put(0, "wood", 50); // 14 space on slot 0 + 64 on slot 1 -> all 64 wood fit, stone/iron stay!

        int moved = StorageNetworkService.depositAll(inv, butler);
        assertEquals(64, moved);
        assertEquals(64, butler.get(0).quantity());
        assertEquals(50, butler.get(1).quantity());
        assertNull(inv.get(0));
        assertEquals(64, inv.get(1).quantity());
        assertEquals(10, inv.get(2).quantity());
    }

    @Test
    void pullAggregatesAcrossChestsAndRespectsPlayerSpace() {
        Fake a = chest(2).put(0, "wood", 10), b = chest(2).put(1, "wood", 20), c = chest(2).put(0, "wood", 30);
        Fake player = chest(1).put(0, "wood", 50);
        List<Fake> net = List.of(a, b, c);
        assertEquals(60, StorageNetworkService.aggregate(net).get("wood").quantity());
        assertEquals(14, StorageNetworkService.pull(net, "wood", 64, player));
        assertEquals(64, player.total("wood"));
        assertEquals(46, a.total("wood") + b.total("wood") + c.total("wood"));
    }

    @Test
    void tidyReorganizesAlreadyStoredMixedChestsByCategoryAndItem() {
        // Messy pre-existing chests: Chest A has Ore + Food, Chest B has Ore + Food, Chest C is empty!
        Fake a = chest(4).put(0, "ore_iron", "ore", 10).put(1, "apple", "food", 8);
        Fake b = chest(4).put(0, "ore_copper", "ore", 20).put(1, "bread", "food", 4);
        Fake c = chest(4).put(0, "wood_oak", "wood", 15);

        StorageNetworkService.tidy(List.of(a, b, c));

        // Ores must end up together in one chest, foods together in another, wood in its own!
        assertEquals(30, b.total("ore_copper") + b.total("ore_iron"));
        assertEquals(0, b.total("apple") + b.total("bread"));
        assertEquals(12, a.total("apple") + a.total("bread"));
        assertEquals(0, a.total("ore_copper") + a.total("ore_iron"));
        assertEquals(15, c.total("wood_oak"));
    }

    @Test
    void tidyGathersAllEqualItemsIntoSingleChestWhenItFits() {
        Fake a = chest(3).put(0, "wood", 25);
        Fake b = chest(3).put(0, "wood", 50);
        Fake c = chest(3).put(1, "wood", 25);

        var res = StorageNetworkService.tidy(List.of(a, b, c));
        assertEquals(100, b.total("wood"));
        assertEquals(64, b.get(0).quantity());
        assertEquals(36, b.get(1).quantity());
        assertEquals(0, a.total("wood"));
        assertEquals(0, c.total("wood"));
        assertFalse(res.overflowedToNextChest());
        assertFalse(res.noSpaceLeft());
    }

    @Test
    void tidyOverflowsToNextChestAndFlagsFullWhenFirstChestFillsUp() {
        Fake smallPrimary = chest(1).put(0, "wood", 50);
        Fake secondChest = chest(1).put(0, "wood", 30);

        var res = StorageNetworkService.tidy(List.of(smallPrimary, secondChest));
        assertEquals(64, smallPrimary.total("wood"));
        assertEquals(16, secondChest.total("wood"));
        assertTrue(res.overflowedToNextChest());
        assertTrue(res.noSpaceLeft());
    }

    @Test
    void mixChestsFillsAcrossChestsRespectingFiltersAndStopsWhenStrict() {
        Fake blocked = chest(2).put(0, "wood", "wood", 10).mode(ChestFilterMode.BLOCKED);
        Fake strictType = chest(3).put(0, "pickaxe", "tool", 1).mode(ChestFilterMode.STRICT_TYPE);
        Fake strictItems = chest(2).put(0, "apple", "food", 10).mode(ChestFilterMode.SAME_ITEMS);
        Fake chestA = chest(3).put(0, "x_item", "catA", 64).put(1, "y_item", "catB", 64);
        Fake chestB = chest(2).put(0, "w_item", "catC", 64);

        Fake sorterStrict = chest(1).put(0, "z_item", "catZ", 50);
        assertEquals(0, StorageNetworkService.sortFrom(
                sorterStrict, List.of(blocked, strictType, strictItems, chestA, chestB), false));
        assertTrue(StorageNetworkService.hasItems(sorterStrict));

        // Tools still go into strictType even with mixChests=true, while unrelated z_item skips strictType/strictItems/blocked!
        Fake sorterMix = chest(3)
                .put(0, "hoe_iron", "tool", 1)
                .put(1, "z_item", "catZ", 64)
                .put(2, "z_item", "catZ", 36);
        int moved = StorageNetworkService.sortFrom(
                sorterMix, List.of(blocked, strictType, strictItems, chestA, chestB), true);
        assertEquals(101, moved);
        assertEquals(1, strictType.total("hoe_iron"));
        assertEquals(0, strictType.total("z_item"));
        assertEquals(64, chestA.total("z_item"));
        assertEquals(36, chestB.total("z_item"));
        assertEquals(0, strictItems.total("z_item"));
        assertEquals(0, blocked.total("z_item"));
        assertFalse(StorageNetworkService.hasItems(sorterMix));
    }

    @Test
    void strictTypeChestAcceptsOnlySameCategoryItemsAndIgnoresOthers() {
        Fake toolsChest = chest(4).put(0, "axe", "tool", 1).mode(ChestFilterMode.STRICT_TYPE);
        Fake potionsChest = chest(4).put(0, "hp_pot", "potion", 5).mode(ChestFilterMode.STRICT_TYPE);
        Fake sorter = chest(3)
                .put(0, "hoe", "tool", 1)
                .put(1, "mp_pot", "potion", 3)
                .put(2, "stone", "rock", 10);

        int moved = StorageNetworkService.sortFrom(sorter, List.of(toolsChest, potionsChest), true);
        assertEquals(4, moved);
        assertEquals(1, toolsChest.total("hoe"));
        assertEquals(3, potionsChest.total("mp_pot"));
        assertEquals(0, toolsChest.total("stone") + potionsChest.total("stone"));
        assertTrue(StorageNetworkService.hasItems(sorter));
    }

    @Test
    void categorizeItemSeparatesToolsPotionsAndFoodsAccurately() {
        assertEquals("tool", StorageNetworkService.categorizeItem("Tool_Hatchet_Iron", null, true, false, false, false));
        assertEquals("tool", StorageNetworkService.categorizeItem("Tool_Hoe_Crude", new String[] {"Items.Tools"}, false, false, false, false));
        assertEquals("tool", StorageNetworkService.categorizeItem("Watering_Can", new String[] {"Workbench_Tools"}, false, false, false, false));
        assertEquals("potion", StorageNetworkService.categorizeItem("Potion_Antidote", new String[] {"Items.Consumables"}, false, false, false, true));
        assertEquals("potion", StorageNetworkService.categorizeItem("Potion_Health", new String[] {"Items.Potions"}, false, false, false, true));
        assertEquals("food", StorageNetworkService.categorizeItem("Food_Bread", new String[] {"Items.Foods"}, false, false, false, true));
        assertEquals("ore", StorageNetworkService.categorizeItem("Ingredient_Bar_Iron", null, false, false, false, false));
    }

    @Test
    void countEmptySlotsSumsGeneralChestsAndExcludesFilteredAndBlocked() {
        Fake blocked = chest(4).mode(ChestFilterMode.BLOCKED);
        Fake strictType = chest(4).mode(ChestFilterMode.STRICT_TYPE);
        Fake chestA = chest(3).put(0, "wood", 10);
        Fake chestB = chest(2).mode(ChestFilterMode.SAME_ITEMS);

        assertEquals(2, StorageNetworkService.countEmptySlots(List.of(blocked, strictType, chestA, chestB)));
        assertFalse(StorageNetworkService.hasNoEmptySlots(List.of(blocked, strictType, chestA, chestB)));
        assertTrue(StorageNetworkService.hasNoEmptySlots(List.of(blocked, strictType, chestB)));
    }
}
