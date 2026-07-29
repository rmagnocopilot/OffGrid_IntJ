package com.rmagnocopilot.offgridintj.runtime;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import org.jetbrains.annotations.NotNull;

public final class RestartEngineAction extends AnAction {
    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        ProgressManager.getInstance().run(new Task.Backgroundable(project, "Reiniciando motor OffGrid", true) {
            @Override public void run(@NotNull ProgressIndicator indicator) {
                try { LlamaServerManager.getInstance().restart(indicator); }
                catch (Exception e) { throw new RuntimeException(e); }
            }
            @Override public void onSuccess() {
                Messages.showInfoMessage(project, "Motor reiniciado e modelo carregado.", "OffGrid IntJ");
            }
            @Override public void onThrowable(@NotNull Throwable error) {
                Messages.showErrorDialog(project, rootMessage(error), "Falha ao reiniciar motor");
            }
        });
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null) current = current.getCause();
        return current.getMessage() == null ? current.toString() : current.getMessage();
    }
}
