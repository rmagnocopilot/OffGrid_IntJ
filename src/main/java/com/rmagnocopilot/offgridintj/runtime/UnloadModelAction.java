package com.rmagnocopilot.offgridintj.runtime;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.ui.Messages;
import org.jetbrains.annotations.NotNull;

public final class UnloadModelAction extends AnAction {
    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        LlamaServerManager.getInstance().stop();
        Messages.showInfoMessage(event.getProject(), "Modelo liberado da memória.", "OffGrid IntJ");
    }
}
