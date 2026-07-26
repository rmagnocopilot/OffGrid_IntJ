package com.rmagnocopilot.offgridintj.agent;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class UndoAgentAction extends AnAction {
    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        if (project == null) return;
        try {
            List<String> restored = AgentBackupService.getInstance(project).undoLatest();
            Messages.showInfoMessage(project, "Arquivos restaurados:\n" + String.join("\n", restored), "OffGrid IntJ");
        } catch (Exception e) {
            Messages.showErrorDialog(project, e.getMessage(), "Não foi possível desfazer");
        }
    }
}
