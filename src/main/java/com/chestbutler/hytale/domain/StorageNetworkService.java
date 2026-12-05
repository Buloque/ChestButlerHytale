package com.chestbutler.hytale.domain;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Pure sort / deposit / pull / tidy / search rules with per-chest filter & lock support. Never creates or destroys items. */
public final class StorageNetworkService {
    public record TidyResult(boolean overflowedToNextChest, boolean noSpaceLeft) {}

    private StorageNetworkService() {}

    /** Strips accents/diacritics and lowercases so "bau" == "baú" and "minerio" == "minério". */
    public static String normalizeSearch(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
    }

    /** Accent-insensitive multi-word match against item name/id. */
    public static boolean matchesQuery(String candidateText, String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) return true;
        String haystack = normalizeSearch(candidateText);
        for (String word : normalizeSearch(rawQuery).split("\\s+")) {
            if (!word.isEmpty() && !haystack.contains(word)) return false;
        }
        return true;
    }

    /** Classifies an item into a storage category (e.g. tool, potion, food, weapon, armor, ore, or ID family). */
    public static String categorizeItem(
            String id, String[] categories, boolean hasTool, boolean hasWeapon, boolean hasArmor, boolean consumable) {
        String lowerId = id == null ? "" : id.toLowerCase(Locale.ROOT);
        if (categories != null) {
            for (String raw : categories) {
                if (raw == null) continue;
                String lc = raw.toLowerCase(Locale.ROOT);
                if (lc.equals("items.potions") || lc.equals("potions") || lc.startsWith("alchemy_potions")) return "potion";
                if (lc.equals("items.tools") || lc.equals("tools") || lc.equals("tool") || lc.equals("workbench_tools")) return "tool";
                if (lc.equals("items.weapons") || lc.startsWith("weapon_")) return "weapon";
                if (lc.equals("items.armors") || lc.startsWith("armor_")) return "armor";
                if (lc.equals("items.foods") || lc.equals("foods") || lc.equals("food")) return "food";
                if (lc.equals("blocks.ores") || lc.equals("blocks.metal")) return "ore";
            }
        }
        if (lowerId.startsWith("potion_")) return "potion";
        if (hasTool || lowerId.startsWith("tool_") || lowerId.contains("watering_can")) return "tool";
        if (hasWeapon || lowerId.startsWith("weapon_")) return "weapon";
        if (hasArmor || lowerId.startsWith("armor_")) return "armor";
        if (lowerId.startsWith("food_")) return "food";
        if (consumable) return "consumable";
        if (lowerId.isEmpty()) return "misc";
        String[] t = lowerId.split("_");
        String family = t[0];
        if ("metal".equals(family) || ("ingredient".equals(family) && t.length > 1 && "bar".equals(t[1]))) {
            return "ore";
        }
        return "ingredient".equals(family) && t.length > 2 ? family + "_" + t[1] : family;
    }

    /** All plain chests within {@code radius} blocks (including BLOCKED ones, for UI management). */
    public static <T extends StorageContainerAdapter> List<T> nearbyAllPlain(int[] center, int radius, Collection<T> all) {
        List<T> out = new ArrayList<>();
        long r2 = (long) radius * radius;
        for (T c : all) {
            int[] p = c.position();
            long dx = p[0] - center[0], dy = p[1] - center[1], dz = p[2] - center[2];
            if (c.isPlainChest() && dx * dx + dy * dy + dz * dz <= r2) out.add(c);
        }
        return out;
    }

    /** Accessible (non-BLOCKED) plain chests within {@code radius} blocks of {@code center}. */
    public static List<StorageContainerAdapter> nearby(int[] center, int radius, Collection<? extends StorageContainerAdapter> all) {
        List<StorageContainerAdapter> out = new ArrayList<>();
        for (StorageContainerAdapter c : nearbyAllPlain(center, radius, all)) {
            if (c.filterMode() != ChestFilterMode.BLOCKED) out.add(c);
        }
        return out;
    }

    /**
     * Stores items from {@code sorter} into accessible chests:
     * 1st pass: any unlocked chest (not BLOCKED) already holding the exact same item key.
     * 2nd pass: chests in STRICT_TYPE mode already holding the same category/type (dedicated type chests first),
     *           then chests in SAME_CATEGORY mode already holding the same category/type.
     * 3rd pass: completely empty SAME_CATEGORY chests.
     * 4th pass (only when {@code mixChests} is true): any SAME_CATEGORY chest with free slots, filling until
     *           full and overflowing into the next chest, strictly respecting STRICT_TYPE, SAME_ITEMS and BLOCKED.
     * Remainder stays safely in {@code sorter}.
     */
    public static int sortFrom(StorageContainerAdapter sorter, List<? extends StorageContainerAdapter> chests) {
        return sortFrom(sorter, chests, false);
    }

    public static int sortFrom(
            StorageContainerAdapter sorter, List<? extends StorageContainerAdapter> chests, boolean mixChests) {
        int movedTotal = 0;
        for (int s = 0; s < sorter.size(); s++) {
            ChestSlotView v = sorter.get(s);
            if (v == null) continue;
            int start = v.quantity();
            int left = start;
            for (StorageContainerAdapter chest : chests) {
                if (left > 0 && chest.filterMode() != ChestFilterMode.BLOCKED && containsKey(chest, v.key())) {
                    left = insert(chest, v.withQuantity(left));
                }
            }
            for (StorageContainerAdapter chest : chests) {
                if (left > 0 && chest.filterMode() == ChestFilterMode.STRICT_TYPE && containsCategory(chest, v.category())) {
                    left = insert(chest, v.withQuantity(left));
                }
            }
            for (StorageContainerAdapter chest : chests) {
                if (left > 0 && chest.filterMode() == ChestFilterMode.SAME_CATEGORY && containsCategory(chest, v.category())) {
                    left = insert(chest, v.withQuantity(left));
                }
            }
            for (StorageContainerAdapter chest : chests) {
                if (left > 0 && chest.filterMode() == ChestFilterMode.SAME_CATEGORY && isEmpty(chest)) {
                    left = insert(chest, v.withQuantity(left));
                }
            }
            if (mixChests) {
                for (StorageContainerAdapter chest : chests) {
                    if (left > 0 && chest.filterMode() == ChestFilterMode.SAME_CATEGORY) {
                        left = insert(chest, v.withQuantity(left));
                    }
                }
            }
            sorter.set(s, left == 0 ? null : v.withQuantity(left));
            movedTotal += (start - left);
        }
        return movedTotal;
    }

    /** True if {@code container} still holds at least one item stack. */
    public static boolean hasItems(StorageContainerAdapter container) {
        return !isEmpty(container);
    }

    /** Total number of empty slots across general/mixable (SAME_CATEGORY) chests. */
    public static int countEmptySlots(Collection<? extends StorageContainerAdapter> chests) {
        int free = 0;
        for (StorageContainerAdapter c : chests) {
            if (c.filterMode() != ChestFilterMode.SAME_CATEGORY) continue;
            for (int i = 0; i < c.size(); i++) {
                if (c.get(i) == null) free++;
            }
        }
        return free;
    }

    /** True if there is no accessible chest or zero empty slots remain across accessible chests. */
    public static boolean hasNoEmptySlots(Collection<? extends StorageContainerAdapter> chests) {
        return countEmptySlots(chests) == 0;
    }

    /** Moves up to {@code amount} from {@code from[slot]} into {@code to}. Returns quantity moved. */
    public static int transferSlot(StorageContainerAdapter from, int slot, int amount, StorageContainerAdapter to) {
        if (slot < 0 || slot >= from.size() || amount <= 0) return 0;
        ChestSlotView v = from.get(slot);
        if (v == null) return 0;
        int take = Math.min(amount, v.quantity());
        int leftover = insert(to, v.withQuantity(take));
        int moved = take - leftover;
        if (moved > 0) {
            int remain = v.quantity() - moved;
            from.set(slot, remain == 0 ? null : v.withQuantity(remain));
        }
        return moved;
    }

    /** Moves all items from {@code from} into {@code to} without ever exceeding {@code to}'s capacity. */
    public static int depositAll(StorageContainerAdapter from, StorageContainerAdapter to) {
        int moved = 0;
        for (int i = 0; i < from.size(); i++) {
            ChestSlotView v = from.get(i);
            if (v != null) moved += transferSlot(from, i, v.quantity(), to);
        }
        return moved;
    }

    /** Aggregated slot views (with summed quantity and prototype source) across non-BLOCKED chests, sorted by key. */
    public static Map<String, ChestSlotView> aggregate(Collection<? extends StorageContainerAdapter> chests) {
        Map<String, ChestSlotView> totals = new TreeMap<>();
        for (StorageContainerAdapter c : chests) {
            if (c.filterMode() == ChestFilterMode.BLOCKED) continue;
            for (int i = 0; i < c.size(); i++) {
                ChestSlotView v = c.get(i);
                if (v != null) {
                    totals.merge(v.key(), v, (a, b) -> a.withQuantity(a.quantity() + b.quantity()));
                }
            }
        }
        return new LinkedHashMap<>(totals);
    }

    /** Moves up to {@code amount} of {@code key} from non-BLOCKED chests to {@code player}, limited by free space. */
    public static int pull(List<? extends StorageContainerAdapter> chests, String key, int amount, StorageContainerAdapter player) {
        ChestSlotView proto = null;
        int available = 0;
        for (StorageContainerAdapter c : chests) {
            if (c.filterMode() == ChestFilterMode.BLOCKED) continue;
            for (int i = 0; i < c.size(); i++) {
                ChestSlotView v = c.get(i);
                if (v != null && v.key().equals(key)) {
                    if (proto == null) proto = v;
                    available += v.quantity();
                }
            }
        }
        if (proto == null || amount <= 0) return 0;
        int moved = Math.min(Math.min(amount, available), freeSpace(player, proto));
        if (moved == 0) return 0;
        int toRemove = moved;
        for (StorageContainerAdapter c : chests) {
            if (c.filterMode() == ChestFilterMode.BLOCKED) continue;
            for (int i = 0; i < c.size() && toRemove > 0; i++) {
                ChestSlotView v = c.get(i);
                if (v == null || !v.key().equals(key)) continue;
                int take = Math.min(toRemove, v.quantity());
                c.set(i, take == v.quantity() ? null : v.withQuantity(v.quantity() - take));
                toRemove -= take;
            }
        }
        insert(player, proto.withQuantity(moved));
        return moved;
    }

    /**
     * Reorganizes all items already stored in nearby chests:
     * - BLOCKED chests are never touched.
     * - SAME_ITEMS chests consolidate their own stacks and attract matching keys from SAME_CATEGORY chests.
     * - SAME_CATEGORY chests have all their items separated by category/type into dedicated chests and
     *   consolidated so equal items stay together in a single chest (overflowing to the next if full).
     */
    public static TidyResult tidy(List<? extends StorageContainerAdapter> chests) {
        boolean overflowed = false;

        // 1. Consolidate partial stacks inside SAME_ITEMS and STRICT_TYPE chests first.
        for (StorageContainerAdapter c : chests) {
            if (c.filterMode() == ChestFilterMode.SAME_ITEMS || c.filterMode() == ChestFilterMode.STRICT_TYPE) {
                compactSingleChest(c);
            }
        }

        // 2. Extract all items from SAME_CATEGORY chests, recording per-chest item & category affinity.
        List<Integer> categoryChests = new ArrayList<>();
        Map<String, ChestSlotView> pool = new TreeMap<>();
        Map<String, Map<Integer, Integer>> keyOrigin = new HashMap<>();
        Map<String, Map<Integer, Integer>> catOrigin = new HashMap<>();

        for (int idx = 0; idx < chests.size(); idx++) {
            StorageContainerAdapter c = chests.get(idx);
            if (c.filterMode() != ChestFilterMode.SAME_CATEGORY) continue;
            categoryChests.add(idx);
            for (int s = 0; s < c.size(); s++) {
                ChestSlotView v = c.get(s);
                if (v == null) continue;
                pool.merge(v.key(), v, (a, b) -> a.withQuantity(a.quantity() + b.quantity()));
                keyOrigin.computeIfAbsent(v.key(), k -> new HashMap<>()).merge(idx, v.quantity(), Integer::sum);
                String cat = v.category() == null ? "misc" : v.category();
                catOrigin.computeIfAbsent(cat, k -> new HashMap<>()).merge(idx, v.quantity(), Integer::sum);
                c.set(s, null);
            }
        }

        // 3. Send matching items first to SAME_ITEMS chests, then to matching STRICT_TYPE chests.
        Map<String, List<ChestSlotView>> byCategory = new TreeMap<>();
        for (ChestSlotView item : pool.values()) {
            int left = item.quantity();
            int usedDedicated = 0;
            String cat = item.category() == null ? "misc" : item.category();
            for (StorageContainerAdapter c : chests) {
                if (left > 0 && c.filterMode() == ChestFilterMode.SAME_ITEMS && containsKey(c, item.key())) {
                    int before = left;
                    left = insert(c, item.withQuantity(left));
                    if (left < before) usedDedicated++;
                }
            }
            for (StorageContainerAdapter c : chests) {
                if (left > 0 && c.filterMode() == ChestFilterMode.STRICT_TYPE && containsCategory(c, cat)) {
                    int before = left;
                    left = insert(c, item.withQuantity(left));
                    if (left < before) usedDedicated++;
                }
            }
            if (left > 0) {
                if (usedDedicated > 0) overflowed = true;
                byCategory.computeIfAbsent(cat, k -> new ArrayList<>()).add(item.withQuantity(left));
            } else if (usedDedicated > 1) {
                overflowed = true;
            }
        }

        // 4. Sort categories by total stack demand descending so larger categories claim dedicated chests cleanly.
        List<Map.Entry<String, List<ChestSlotView>>> categories = new ArrayList<>(byCategory.entrySet());
        categories.sort(Comparator.<Map.Entry<String, List<ChestSlotView>>>comparingInt(
                e -> e.getValue().stream().mapToInt(ChestSlotView::quantity).sum()).reversed());

        for (Map.Entry<String, List<ChestSlotView>> entry : categories) {
            String cat = entry.getKey();
            Map<Integer, Integer> catWeights = catOrigin.getOrDefault(cat, Map.of());

            for (ChestSlotView item : entry.getValue()) {
                Map<Integer, Integer> itemWeights = keyOrigin.getOrDefault(item.key(), Map.of());
                Set<Integer> orderedTargets = new LinkedHashSet<>();

                // Prefer SAME_CATEGORY chests already holding this category (so items of the same type group together!).
                List<Integer> sameCatChests = new ArrayList<>();
                List<Integer> emptyCatChests = new ArrayList<>();
                List<Integer> anyOtherChests = new ArrayList<>();
                for (int idx : categoryChests) {
                    StorageContainerAdapter c = chests.get(idx);
                    if (containsCategory(c, cat)) sameCatChests.add(idx);
                    else if (isEmpty(c)) emptyCatChests.add(idx);
                    else anyOtherChests.add(idx);
                }
                Comparator<Integer> byAffinity = Comparator.<Integer>comparingInt(
                                i -> itemWeights.getOrDefault(i, 0))
                        .thenComparingInt(i -> catWeights.getOrDefault(i, 0))
                        .reversed();
                sameCatChests.sort(byAffinity);
                emptyCatChests.sort(byAffinity);
                anyOtherChests.sort(Comparator.<Integer>comparingInt(i -> emptySlots(chests.get(i))).reversed());

                orderedTargets.addAll(sameCatChests);
                orderedTargets.addAll(emptyCatChests);
                orderedTargets.addAll(anyOtherChests);

                int left = item.quantity();
                int used = 0;
                for (int idx : orderedTargets) {
                    if (left <= 0) break;
                    int before = left;
                    left = insert(chests.get(idx), item.withQuantity(left));
                    if (left < before) used++;
                }
                if (used > 1) overflowed = true;
            }
        }

        return new TidyResult(overflowed, hasNoEmptySlots(chests));
    }

    private static void compactSingleChest(StorageContainerAdapter chest) {
        Map<String, ChestSlotView> map = new LinkedHashMap<>();
        for (int i = 0; i < chest.size(); i++) {
            ChestSlotView v = chest.get(i);
            if (v == null) continue;
            map.merge(v.key(), v, (a, b) -> a.withQuantity(a.quantity() + b.quantity()));
            chest.set(i, null);
        }
        for (ChestSlotView v : map.values()) insert(chest, v);
    }

    private static int emptySlots(StorageContainerAdapter c) {
        int n = 0;
        for (int i = 0; i < c.size(); i++) if (c.get(i) == null) n++;
        return n;
    }

    private static boolean containsKey(StorageContainerAdapter c, String key) {
        for (int i = 0; i < c.size(); i++) {
            ChestSlotView v = c.get(i);
            if (v != null && v.key().equals(key)) return true;
        }
        return false;
    }

    private static boolean isEmpty(StorageContainerAdapter c) {
        for (int i = 0; i < c.size(); i++) if (c.get(i) != null) return false;
        return true;
    }

    private static boolean containsCategory(StorageContainerAdapter c, String category) {
        if (category == null || category.isEmpty()) return false;
        for (int i = 0; i < c.size(); i++) {
            ChestSlotView v = c.get(i);
            if (v != null && category.equals(v.category())) return true;
        }
        return false;
    }

    private static int freeSpace(StorageContainerAdapter c, ChestSlotView item) {
        int max = c.maxStack(item), free = 0;
        for (int i = 0; i < c.size(); i++) {
            ChestSlotView v = c.get(i);
            if (v == null) free += max;
            else if (v.key().equals(item.key())) free += Math.max(0, max - v.quantity());
        }
        return free;
    }

    /** Fills matching stacks first, then empty slots. Returns the quantity that did not fit. */
    private static int insert(StorageContainerAdapter c, ChestSlotView item) {
        int max = c.maxStack(item), left = item.quantity();
        for (int i = 0; i < c.size() && left > 0; i++) {
            ChestSlotView v = c.get(i);
            if (v == null || !v.key().equals(item.key()) || v.quantity() >= max) continue;
            int add = Math.min(left, max - v.quantity());
            c.set(i, v.withQuantity(v.quantity() + add));
            left -= add;
        }
        for (int i = 0; i < c.size() && left > 0; i++) {
            if (c.get(i) != null) continue;
            int add = Math.min(left, max);
            c.set(i, item.withQuantity(add));
            left -= add;
        }
        return left;
    }
}
