package com.rmagnocopilot.offgridintj.model;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptor;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.VirtualFile;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

public final class ManageModelsAction extends AnAction {
    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        if (project != null) chooseAndInstall(project);
    }

    public static void chooseAndInstall(Project project) {
        try {
            ModelCatalog catalog = ModelCatalog.load();
            String[] options = new String[catalog.models.size() + 1];
            for (int i = 0; i < catalog.models.size(); i++) options[i] = catalog.models.get(i).toString();
            options[options.length - 1] = "Selecionar um GGUF já existente...";
            int selected = Messages.showDialog( project,
                "Escolha o modelo. O 7B é recomendado para Angular e Java.",
                "OffGrid IntJ — Modelos",
                options,
                Math.min(1, options.length - 1),
                Messages.getQuestionIcon()
            );
            if (selected < 0) return;
            if (selected == catalog.models.size()) {
                selectLocal(project);
                return;
            }
            ModelCatalog.ModelDescriptor model = catalog.models.get(selected);
            if (!model.commercialUse) {
                int answer = Messages.showYesNoDialog(project,
                        "O modelo 3B usa licença somente para pesquisa/não comercial. Deseja continuar?",
                        "Confirmação de licença", Messages.getWarningIcon());
                if (answer != Messages.YES) return;
            }
            ProgressManager.getInstance().run(new Task.Backgroundable(project, "Instalando " + model.displayName, true) {
                private Path installed;
                @Override public void run(@NotNull ProgressIndicator indicator) {
                    try { installed = ModelInstaller.install(model, indicator); }
                    catch (Exception e) { throw new RuntimeException(e); }
                }
                @Override public void onSuccess() {
                    Messages.showInfoMessage(project, "Modelo instalado em:\n" + installed, "OffGrid IntJ");
                }
                @Override public void onThrowable(@NotNull Throwable error) {
                    Messages.showErrorDialog(project, rootMessage(error), "Falha ao instalar modelo");
                }
            });
        } catch (Exception e) {
            Messages.showErrorDialog(project, rootMessage(e), "OffGrid IntJ");
        }
    }

    private static void selectLocal(Project project) {
        FileChooserDescriptor descriptor = new FileChooserDescriptor(true, false, false, false, false, false)
                .withTitle("Selecionar modelo GGUF")
                .withFileFilter(file -> !file.isDirectory() && file.getName().toLowerCase().endsWith(".gguf"));
        VirtualFile file = FileChooser.chooseFile(descriptor, project, null);
        if (file != null) {
            OffGridSettingsState.getInstance().data().modelPath = file.getPath();
            Messages.showInfoMessage(project, "Modelo selecionado:\n" + file.getPath(), "OffGrid IntJ");
        }
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null) current = current.getCause();
        return current.getMessage() == null ? current.toString() : current.getMessage();
    }
}
