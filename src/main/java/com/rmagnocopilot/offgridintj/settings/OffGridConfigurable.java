package com.rmagnocopilot.offgridintj.settings;

import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.FormBuilder;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.util.Objects;

public final class OffGridConfigurable implements Configurable {
    private JPanel panel;
    private JBTextField modelPath;
    private JBTextField modelBase;
    private JBTextField runtimeBase;
    private JBTextField runtimeExecutable;
    private ComboBox<String> backend;
    private ComboBox<String> gpuLayers;
    private JSpinner contextSize;
    private JSpinner maxTokens;
    private JSpinner temperature;
    private JSpinner refreshSeconds;
    private ComboBox<String> approvalMode;
    private JBCheckBox includeContext;
    private JBCheckBox adaptiveGpu;
    private JBCheckBox fallbackCpu;
    private JBCheckBox monitoring;
    private JBCheckBox autoLoad;
    private JBCheckBox restoreModel;

    @Override
    public @Nls(capitalization = Nls.Capitalization.Title) String getDisplayName() {
        return "OffGrid IntJ";
    }

    @Override
    public @Nullable JComponent createComponent() {
        modelPath = new JBTextField();
        modelBase = new JBTextField();
        runtimeBase = new JBTextField();
        runtimeExecutable = new JBTextField();
        backend = new ComboBox<>(new String[]{"auto", "cpu", "vulkan"});
        gpuLayers = new ComboBox<>(new String[]{"auto", "0", "5", "10", "15", "20", "25", "30", "35", "40"});
        gpuLayers.setEditable(true);
        contextSize = new JSpinner(new SpinnerNumberModel(4096, 1024, 32768, 1024));
        maxTokens = new JSpinner(new SpinnerNumberModel(1024, 64, 8192, 64));
        temperature = new JSpinner(new SpinnerNumberModel(0.2, 0.0, 2.0, 0.1));
        refreshSeconds = new JSpinner(new SpinnerNumberModel(15, 5, 300, 5));
        approvalMode = new ComboBox<>(new String[]{"ask", "readOnly", "full"});
        includeContext = new JBCheckBox("Incluir arquivo ativo/fixado no contexto");
        adaptiveGpu = new JBCheckBox("Ajustar GPU Layers progressivamente no Windows");
        fallbackCpu = new JBCheckBox("Usar CPU quando a GPU não tiver memória");
        monitoring = new JBCheckBox("Monitorar RAM e VRAM");
        autoLoad = new JBCheckBox("Carregar o modelo automaticamente ao abrir o painel");
        restoreModel = new JBCheckBox("Restaurar o último modelo ativo");

        panel = FormBuilder.createFormBuilder()
                .addComponent(new JSeparator())
                .addLabeledComponent("Modelo GGUF ativo:", modelPath)
                .addLabeledComponent("Release dos modelos:", modelBase)
                .addLabeledComponent("Release do runtime:", runtimeBase)
                .addLabeledComponent("Runtime manual (opcional):", runtimeExecutable)
                .addComponent(new JSeparator())
                .addLabeledComponent("Backend:", backend)
                .addLabeledComponent("GPU Layers:", gpuLayers)
                .addComponent(adaptiveGpu)
                .addComponent(fallbackCpu)
                .addLabeledComponent("Contexto:", contextSize)
                .addLabeledComponent("Máximo de tokens:", maxTokens)
                .addLabeledComponent("Temperatura:", temperature)
                .addComponent(new JSeparator())
                .addComponent(monitoring)
                .addLabeledComponent("Atualizar recursos a cada (s):", refreshSeconds)
                .addComponent(autoLoad)
                .addComponent(restoreModel)
                .addComponent(includeContext)
                .addLabeledComponent("Aprovação do agente:", approvalMode)
                .addComponent(new JLabel("Windows: RAM/VRAM e perfil adaptativo completos. Linux/macOS: recursos avançados ficam indisponíveis sem impedir a ativação."))
                .addComponentFillVertically(new JPanel(), 0)
                .getPanel();
        reset();
        return panel;
    }

    @Override
    public boolean isModified() {
        OffGridSettingsState.Data d = OffGridSettingsState.getInstance().data();
        return !Objects.equals(modelPath.getText().trim(), d.modelPath)
                || !Objects.equals(modelBase.getText().trim(), d.modelReleaseBaseUrl)
                || !Objects.equals(runtimeBase.getText().trim(), d.runtimeReleaseBaseUrl)
                || !Objects.equals(runtimeExecutable.getText().trim(), d.runtimeExecutablePath)
                || !Objects.equals(backend.getSelectedItem(), d.backend)
                || !Objects.equals(String.valueOf(gpuLayers.getEditor().getItem()).trim(), d.gpuLayers)
                || ((Number) contextSize.getValue()).intValue() != d.contextSize
                || ((Number) maxTokens.getValue()).intValue() != d.maxTokens
                || ((Number) refreshSeconds.getValue()).intValue() != d.resourceRefreshSeconds
                || Math.abs(((Number) temperature.getValue()).doubleValue() - d.temperature) > 0.0001
                || !Objects.equals(approvalMode.getSelectedItem(), d.agentApprovalMode)
                || includeContext.isSelected() != d.includeProjectContext
                || adaptiveGpu.isSelected() != d.adaptiveGpu
                || fallbackCpu.isSelected() != d.fallbackToCpu
                || monitoring.isSelected() != d.resourceMonitoring
                || autoLoad.isSelected() != d.autoLoadModel
                || restoreModel.isSelected() != d.restoreLastModel;
    }

    @Override
    public void apply() {
        OffGridSettingsState.Data d = OffGridSettingsState.getInstance().data();
        d.modelPath = modelPath.getText().trim();
        d.modelReleaseBaseUrl = modelBase.getText().trim();
        d.runtimeReleaseBaseUrl = runtimeBase.getText().trim();
        d.runtimeExecutablePath = runtimeExecutable.getText().trim();
        d.backend = String.valueOf(backend.getSelectedItem());
        d.gpuLayers = normalizeLayers(String.valueOf(gpuLayers.getEditor().getItem()));
        d.contextSize = ((Number) contextSize.getValue()).intValue();
        d.maxTokens = ((Number) maxTokens.getValue()).intValue();
        d.temperature = ((Number) temperature.getValue()).doubleValue();
        d.resourceRefreshSeconds = ((Number) refreshSeconds.getValue()).intValue();
        d.agentApprovalMode = String.valueOf(approvalMode.getSelectedItem());
        d.includeProjectContext = includeContext.isSelected();
        d.adaptiveGpu = adaptiveGpu.isSelected();
        d.fallbackToCpu = fallbackCpu.isSelected();
        d.resourceMonitoring = monitoring.isSelected();
        d.autoLoadModel = autoLoad.isSelected();
        d.restoreLastModel = restoreModel.isSelected();
    }

    @Override
    public void reset() {
        if (modelPath == null) return;
        OffGridSettingsState.Data d = OffGridSettingsState.getInstance().data();
        modelPath.setText(d.modelPath);
        modelBase.setText(d.modelReleaseBaseUrl);
        runtimeBase.setText(d.runtimeReleaseBaseUrl);
        runtimeExecutable.setText(d.runtimeExecutablePath);
        backend.setSelectedItem(d.backend);
        gpuLayers.setSelectedItem(d.gpuLayers);
        contextSize.setValue(d.contextSize);
        maxTokens.setValue(d.maxTokens);
        temperature.setValue(d.temperature);
        refreshSeconds.setValue(d.resourceRefreshSeconds);
        approvalMode.setSelectedItem(d.agentApprovalMode);
        includeContext.setSelected(d.includeProjectContext);
        adaptiveGpu.setSelected(d.adaptiveGpu);
        fallbackCpu.setSelected(d.fallbackToCpu);
        monitoring.setSelected(d.resourceMonitoring);
        autoLoad.setSelected(d.autoLoadModel);
        restoreModel.setSelected(d.restoreLastModel);
    }

    private static String normalizeLayers(String value) {
        String trimmed = value == null ? "auto" : value.trim().toLowerCase();
        if (trimmed.equals("auto")) return "auto";
        try {
            return Integer.toString(Math.max(0, Integer.parseInt(trimmed)));
        } catch (NumberFormatException ignored) {
            return "auto";
        }
    }
}
