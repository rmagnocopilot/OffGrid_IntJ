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
        public String runtimeExecutablePath = "";
        public String backend = "auto";
        /** "auto" ou um inteiro >= 0. */
        public String gpuLayers = "auto";
        public boolean adaptiveGpu = true;
        public boolean fallbackToCpu = true;
        public boolean resourceMonitoring = true;
        public int resourceRefreshSeconds = 15;
        public boolean autoLoadModel = true;
        public boolean restoreLastModel = true;
        public int contextSize = 4096;
        public int maxTokens = 1024;
        public double temperature = 0.2;
        public boolean includeProjectContext = true;
        /** ask, readOnly ou full. */
        public String agentApprovalMode = "ask";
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
        normalize();
    }

    public Data data() {
        normalize();
        return data;
    }

    private void normalize() {
        if (data.backend == null || data.backend.isBlank()) data.backend = "auto";
        if (data.gpuLayers == null || data.gpuLayers.isBlank()) data.gpuLayers = "auto";
        if (data.agentApprovalMode == null || data.agentApprovalMode.isBlank()) data.agentApprovalMode = "ask";
        if (data.resourceRefreshSeconds < 5) data.resourceRefreshSeconds = 15;
        if (data.contextSize < 1024) data.contextSize = 4096;
        if (data.maxTokens < 64) data.maxTokens = 1024;
        if (data.modelPath == null) data.modelPath = "";
        if (data.runtimeExecutablePath == null) data.runtimeExecutablePath = "";
    }
}
