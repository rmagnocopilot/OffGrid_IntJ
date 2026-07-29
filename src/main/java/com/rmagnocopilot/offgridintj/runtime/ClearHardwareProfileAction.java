package com.rmagnocopilot.offgridintj.runtime;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.ui.Messages;
import org.jetbrains.annotations.NotNull;

public final class ClearHardwareProfileAction extends AnAction {
    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        try {
            HardwareProfileStore.clear();
            Messages.showInfoMessage(event.getProject(), "Perfis automáticos de hardware removidos.", "OffGrid IntJ");
        } catch (Exception e) {
            Messages.showErrorDialog(event.getProject(), e.getMessage(), "OffGrid IntJ");
        }
    }
}
