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
import com.rmagnocopilot.offgridintj.runtime.LlamaServerManager;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ManageModelsAction extends AnAction {
    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        if (project != null) chooseAndInstall(project);
    }

    public static void chooseAndInstall(Project project) {
        try {
            ModelCatalog catalog = ModelCatalog.load();
            List<String> options = new ArrayList<>();
            for (ModelCatalog.ModelDescriptor model : catalog.models) options.add(label(model));
            options.add("Selecionar um GGUF já existente...");
            options.add("Liberar modelo da memória");
            int selected = Messages.showChooseDialog(project,
                    "Um modelo pode estar instalado sem estar carregado. Apenas um modelo permanece na memória.",
                    "OffGrid IntJ — Modelos", Messages.getQuestionIcon(),
                    options.toArray(String[]::new), options.get(0));
            if (selected < 0) return;
            if (selected == catalog.models.size()) {
                selectLocal(project);
                return;
            }
            if (selected == catalog.models.size() + 1) {
                LlamaServerManager.getInstance().stop();
                Messages.showInfoMessage(project, "Modelo liberado da memória.", "OffGrid IntJ");
                return;
            }
            manage(project, catalog.models.get(selected));
        } catch (Exception e) {
            Messages.showErrorDialog(project, rootMessage(e), "OffGrid IntJ");
        }
    }

    public static void activate(Project project, ModelCatalog.ModelDescriptor model) {
        try {
            if (!ModelInstaller.isInstalled(model)) {
                install(project, model, true, false);
                return;
            }
            OffGridSettingsState.getInstance().data().modelPath = ModelInstaller.installedPath(model).toAbsolutePath().toString();
            loadCurrent(project, model.displayName);
        } catch (Exception e) {
            Messages.showErrorDialog(project, rootMessage(e), "OffGrid IntJ");
        }
    }

    private static void manage(Project project, ModelCatalog.ModelDescriptor model) {
        boolean installed = ModelInstaller.isInstalled(model);
        boolean loaded = LlamaServerManager.getInstance().isModelLoaded(ModelInstaller.installedPath(model));
        String[] actions = installed
                ? new String[]{loaded ? "Recarregar" : "Carregar / ativar", "Descarregar", "Reinstalar", "Remover", "Ver detalhes", "Cancelar"}
                : new String[]{"Instalar e carregar", "Ver detalhes", "Cancelar"};
        int selected = Messages.showDialog(project,
                "Modelo: " + model.displayName + "\nStatus: " + (loaded ? "Carregado na memória" : installed ? "Instalado" : "Não instalado"),
                "OffGrid IntJ — Modelo", actions, 0, Messages.getQuestionIcon());
        if (selected < 0 || selected == actions.length - 1) return;
        String action = actions[selected];
        switch (action) {
            case "Instalar e carregar" -> install(project, model, true, false);
            case "Carregar / ativar", "Recarregar" -> activate(project, model);
            case "Descarregar" -> {
                LlamaServerManager.getInstance().stop();
                Messages.showInfoMessage(project, "Modelo liberado da memória.", "OffGrid IntJ");
            }
            case "Reinstalar" -> install(project, model, true, true);
            case "Remover" -> remove(project, model);
            case "Ver detalhes" -> showDetails(project, model);
        }
    }

    private static void install(Project project, ModelCatalog.ModelDescriptor model, boolean loadAfter, boolean reinstall) {
        if (!model.commercialUse) {
            int answer = Messages.showYesNoDialog(project,
                    "O modelo 3B usa licença somente para pesquisa/não comercial. Deseja continuar?",
                    "Confirmação de licença", Messages.getWarningIcon());
            if (answer != Messages.YES) return;
        }
        ProgressManager.getInstance().run(new Task.Backgroundable(project, "Instalando " + model.displayName, true) {
            private Path installed;
            @Override public void run(@NotNull ProgressIndicator indicator) {
                try {
                    if (reinstall) {
                        LlamaServerManager.getInstance().stop();
                        Files.deleteIfExists(ModelInstaller.installedPath(model));
                    }
                    installed = ModelInstaller.install(model, indicator);
                    if (loadAfter) LlamaServerManager.getInstance().ensureRunning(indicator);
                } catch (Exception e) { throw new RuntimeException(e); }
            }
            @Override public void onSuccess() {
                Messages.showInfoMessage(project,
                        "Modelo instalado" + (loadAfter ? " e carregado" : "") + ":\n" + installed,
                        "OffGrid IntJ");
            }
            @Override public void onThrowable(@NotNull Throwable error) {
                Messages.showErrorDialog(project, rootMessage(error), "Falha ao instalar modelo");
            }
        });
    }

    private static void loadCurrent(Project project, String name) {
        ProgressManager.getInstance().run(new Task.Backgroundable(project, "Carregando " + name, true) {
            @Override public void run(@NotNull ProgressIndicator indicator) {
                try {
                    LlamaServerManager.getInstance().stop();
                    LlamaServerManager.getInstance().ensureRunning(indicator);
                } catch (Exception e) { throw new RuntimeException(e); }
            }
            @Override public void onSuccess() {
                var status = LlamaServerManager.getInstance().status();
                Messages.showInfoMessage(project,
                        "Modelo ativo: " + name + "\nBackend: " + status.backend() + "\nGPU Layers: " + status.gpuLayers(),
                        "OffGrid IntJ");
            }
            @Override public void onThrowable(@NotNull Throwable error) {
                Messages.showErrorDialog(project, rootMessage(error), "Falha ao carregar modelo");
            }
        });
    }

    private static void remove(Project project, ModelCatalog.ModelDescriptor model) {
        int answer = Messages.showYesNoDialog(project,
                "Remover o arquivo instalado do modelo?\n" + ModelInstaller.installedPath(model),
                "Remover modelo", Messages.getWarningIcon());
        if (answer != Messages.YES) return;
        try {
            if (LlamaServerManager.getInstance().isModelLoaded(ModelInstaller.installedPath(model))) {
                LlamaServerManager.getInstance().stop();
            }
            ModelInstaller.remove(model);
            Messages.showInfoMessage(project, "Modelo removido.", "OffGrid IntJ");
        } catch (Exception e) {
            Messages.showErrorDialog(project, rootMessage(e), "Falha ao remover modelo");
        }
    }

    private static void showDetails(Project project, ModelCatalog.ModelDescriptor model) {
        String status = LlamaServerManager.getInstance().isModelLoaded(ModelInstaller.installedPath(model))
                ? "Carregado na memória"
                : ModelInstaller.isInstalled(model) ? "Instalado" : "Não instalado";
        Messages.showInfoMessage(project,
                "Nome: " + model.displayName + "\n"
                        + "Status: " + status + "\n"
                        + "Tamanho: " + model.approxSize + "\n"
                        + "Arquivo: " + model.fileName + "\n"
                        + "Licença comercial: " + (model.commercialUse ? "sim" : "não") + "\n\n"
                        + model.description,
                "Detalhes do modelo");
    }

    private static String label(ModelCatalog.ModelDescriptor model) {
        Path path = ModelInstaller.installedPath(model);
        boolean loaded = LlamaServerManager.getInstance().isModelLoaded(path);
        boolean active = path.toAbsolutePath().normalize().toString().equals(OffGridSettingsState.getInstance().data().modelPath);
        String state = loaded ? "CARREGADO" : active ? "ATIVO" : ModelInstaller.isInstalled(model) ? "INSTALADO" : "NÃO INSTALADO";
        return "[" + state + "] " + model;
    }

    private static void selectLocal(Project project) {
        FileChooserDescriptor descriptor = new FileChooserDescriptor(true, false, false, false, false, false)
                .withTitle("Selecionar modelo GGUF")
                .withFileFilter(file -> !file.isDirectory() && file.getName().toLowerCase().endsWith(".gguf"));
        VirtualFile file = FileChooser.chooseFile(descriptor, project, null);
        if (file != null) {
            OffGridSettingsState.getInstance().data().modelPath = file.getPath();
            loadCurrent(project, file.getName());
        }
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null) current = current.getCause();
        return current.getMessage() == null ? current.toString() : current.getMessage();
    }
}
