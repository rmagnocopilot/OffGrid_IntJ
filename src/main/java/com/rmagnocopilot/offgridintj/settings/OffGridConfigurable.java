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
    private ComboBox<String> backend;
    private JSpinner contextSize;
    private JSpinner maxTokens;
    private JSpinner temperature;
    private JBCheckBox includeContext;

    @Override
    public @Nls(capitalization = Nls.Capitalization.Title) String getDisplayName() {
        return "OffGrid IntJ";
    }

    @Override
    public @Nullable JComponent createComponent() {
        modelPath = new JBTextField();
        modelBase = new JBTextField();
        runtimeBase = new JBTextField();
        backend = new ComboBox<>(new String[]{"auto", "cpu", "vulkan"});
        contextSize = new JSpinner(new SpinnerNumberModel(4096, 1024, 32768, 1024));
        maxTokens = new JSpinner(new SpinnerNumberModel(1024, 64, 8192, 64));
        temperature = new JSpinner(new SpinnerNumberModel(0.2, 0.0, 2.0, 0.1));
        includeContext = new JBCheckBox("Incluir arquivo ativo no chat");

        panel = FormBuilder.createFormBuilder()
                .addLabeledComponent("Modelo GGUF ativo:", modelPath)
                .addLabeledComponent("Release dos modelos:", modelBase)
                .addLabeledComponent("Release do runtime:", runtimeBase)
                .addLabeledComponent("Backend:", backend)
                .addLabeledComponent("Contexto:", contextSize)
                .addLabeledComponent("Máximo de tokens:", maxTokens)
                .addLabeledComponent("Temperatura:", temperature)
                .addComponent(includeContext)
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
                || !Objects.equals(backend.getSelectedItem(), d.backend)
                || ((Number) contextSize.getValue()).intValue() != d.contextSize
                || ((Number) maxTokens.getValue()).intValue() != d.maxTokens
                || Math.abs(((Number) temperature.getValue()).doubleValue() - d.temperature) > 0.0001
                || includeContext.isSelected() != d.includeProjectContext;
    }

    @Override
    public void apply() {
        OffGridSettingsState.Data d = OffGridSettingsState.getInstance().data();
        d.modelPath = modelPath.getText().trim();
        d.modelReleaseBaseUrl = modelBase.getText().trim();
        d.runtimeReleaseBaseUrl = runtimeBase.getText().trim();
        d.backend = String.valueOf(backend.getSelectedItem());
        d.contextSize = ((Number) contextSize.getValue()).intValue();
        d.maxTokens = ((Number) maxTokens.getValue()).intValue();
        d.temperature = ((Number) temperature.getValue()).doubleValue();
        d.includeProjectContext = includeContext.isSelected();
    }

    @Override
    public void reset() {
        if (modelPath == null) return;
        OffGridSettingsState.Data d = OffGridSettingsState.getInstance().data();
        modelPath.setText(d.modelPath);
        modelBase.setText(d.modelReleaseBaseUrl);
        runtimeBase.setText(d.runtimeReleaseBaseUrl);
        backend.setSelectedItem(d.backend);
        contextSize.setValue(d.contextSize);
        maxTokens.setValue(d.maxTokens);
        temperature.setValue(d.temperature);
        includeContext.setSelected(d.includeProjectContext);
    }
}
