package com.rmagnocopilot.offgridintj.settings;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@Service(Service.Level.APP)
@State(name = "OffGridIntJSettings", storages = @Storage("offgrid-intj.xml"))
public final class OffGridSettingsState implements PersistentStateComponent<OffGridSettingsState.Data> {
    public static final class Data {
        public String modelPath = "";
        public String modelReleaseBaseUrl = "https://github.com/rmagnocopilot/offgrid/releases/download/models-v1";
        public String runtimeReleaseBaseUrl = "https://github.com/rmagnocopilot/OffGrid_IntJ/releases/download/runtime-v1";
        public String backend = "auto";
        public int contextSize = 4096;
        public int maxTokens = 1024;
        public double temperature = 0.2;
        public boolean includeProjectContext = true;
    }

    private Data data = new Data();

    public static OffGridSettingsState getInstance() {
        return com.intellij.openapi.application.ApplicationManager.getApplication().getService(OffGridSettingsState.class);
    }

    @Override
    public @Nullable Data getState() {
        return data;
    }

    @Override
    public void loadState(@NotNull Data state) {
        this.data = state;
    }

    public Data data() {
        return data;
    }
}
