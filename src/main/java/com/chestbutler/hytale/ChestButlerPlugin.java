package com.chestbutler.hytale;

import com.chestbutler.hytale.component.ButlerNetworkState;
import com.chestbutler.hytale.component.ChestFilterComponent;
import com.chestbutler.hytale.listener.ChestListener;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;

public class ChestButlerPlugin extends JavaPlugin {
    public ChestButlerPlugin(JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        ButlerNetworkState.init(getDataDirectory().resolve("network-state.json"));
        ChestFilterComponent.TYPE = getChunkStoreRegistry()
                .registerComponent(ChestFilterComponent.class, "ChestButlerFilter", ChestFilterComponent.CODEC);
        getEntityStoreRegistry().registerSystem(new ChestListener.BlockInteract());
    }
}
