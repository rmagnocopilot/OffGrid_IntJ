package com.rmagnocopilot.offgridintj.runtime;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.ui.Messages;
import org.jetbrains.annotations.NotNull;

public final class ShowDiagnosticsAction extends AnAction {
    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Messages.showInfoMessage(event.getProject(), LlamaServerManager.getInstance().diagnostics(), "OffGrid IntJ — Diagnóstico");
    }
}
