package com.chestbutler.hytale.component;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.hypixel.hytale.server.core.universe.world.World;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared, disk-persisted per-world Butler state so the Mix toggle and "no free space" warning
 * persist across chest close/reopen, server restarts, and all players in the world.
 */
public final class ButlerNetworkState {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, WorldState>>() {}.getType();
    private static final Map<String, WorldState> STATES = new ConcurrentHashMap<>();
    private static final Object IO_LOCK = new Object();
    private static volatile Path stateFile;

    public static final class WorldState {
        public boolean mixChests = true;
        public boolean spaceWarning = false;
        public int warningFreeSlots = 0;
    }

    private ButlerNetworkState() {}

    public static void init(Path file) {
        stateFile = file;
        load();
    }

    public static boolean isMixChests(World world) {
        return get(world).mixChests;
    }

    public static boolean toggleMixChests(World world) {
        synchronized (IO_LOCK) {
            WorldState s = get(world);
            s.mixChests = !s.mixChests;
            save();
            return s.mixChests;
        }
    }

    public static boolean isSpaceWarning(World world) {
        return get(world).spaceWarning;
    }

    public static void setSpaceWarning(World world, boolean active, int currentFreeSlots) {
        synchronized (IO_LOCK) {
            WorldState s = get(world);
            if (s.spaceWarning != active || (active && s.warningFreeSlots != currentFreeSlots)) {
                s.spaceWarning = active;
                s.warningFreeSlots = Math.max(0, currentFreeSlots);
                save();
            }
        }
    }

    /** Clears the persisted warning once more free slots become available (or stored empty cleanly). */
    public static boolean checkAndGetSpaceWarning(World world, int currentFreeSlots, boolean butlerHasItems) {
        synchronized (IO_LOCK) {
            WorldState s = get(world);
            if (!s.spaceWarning) return false;
            if (currentFreeSlots > s.warningFreeSlots || (!butlerHasItems && currentFreeSlots > 0)) {
                s.spaceWarning = false;
                save();
                return false;
            }
            return true;
        }
    }

    private static WorldState get(World world) {
        String key = world == null || world.getName() == null ? "default" : world.getName();
        return STATES.computeIfAbsent(key, k -> new WorldState());
    }

    private static void load() {
        Path f = stateFile;
        if (f == null || !Files.exists(f)) return;
        synchronized (IO_LOCK) {
            try {
                String json = Files.readString(f, StandardCharsets.UTF_8);
                Map<String, WorldState> loaded = GSON.fromJson(json, MAP_TYPE);
                if (loaded != null) {
                    STATES.clear();
                    STATES.putAll(loaded);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static void save() {
        Path f = stateFile;
        if (f == null) return;
        try {
            Path parent = f.getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.writeString(f, GSON.toJson(STATES), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }
}
