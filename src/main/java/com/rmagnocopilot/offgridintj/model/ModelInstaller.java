package com.rmagnocopilot.offgridintj.model;

import com.intellij.openapi.application.PathManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;
import com.rmagnocopilot.offgridintj.util.FilesUtil;
import com.rmagnocopilot.offgridintj.util.HttpDownloads;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class ModelInstaller {
    private ModelInstaller() {}

    public static Path modelDirectory() {
        return Path.of(PathManager.getSystemPath(), "offgrid-intj", "models");
    }

    public static Path installedPath(ModelCatalog.ModelDescriptor model) {
        return modelDirectory().resolve(model.fileName);
    }

    public static boolean isInstalled(ModelCatalog.ModelDescriptor model) {
        Path path = installedPath(model);
        if (!Files.isRegularFile(path)) return false;
        try { return FilesUtil.sha256(path).equalsIgnoreCase(model.sha256); }
        catch (IOException ignored) { return false; }
    }

    public static Path install(ModelCatalog.ModelDescriptor model, ProgressIndicator indicator)
            throws IOException, InterruptedException {
        OffGridSettingsState.Data settings = OffGridSettingsState.getInstance().data();
        String base = settings.modelReleaseBaseUrl == null || settings.modelReleaseBaseUrl.isBlank()
                ? ModelCatalog.load().releaseBaseUrl
                : settings.modelReleaseBaseUrl;
        base = base.replaceAll("/+$", "");

        Path modelDir = modelDirectory();
        Files.createDirectories(modelDir);
        Path finalFile = installedPath(model);
        if (Files.exists(finalFile) && FilesUtil.sha256(finalFile).equalsIgnoreCase(model.sha256)) {
            settings.modelPath = finalFile.toAbsolutePath().toString();
            return finalFile;
        }

        Path tempFile = modelDir.resolve(model.fileName + ".partial");
        Files.deleteIfExists(tempFile);
        int index = 0;
        for (String part : model.parts) {
            indicator.checkCanceled();
            Path partFile = modelDir.resolve(part + ".download");
            HttpDownloads.download(base + "/" + part, partFile, indicator,
                    "Baixando " + model.displayName + " — parte " + (++index) + "/" + model.parts.size());
            try (var input = Files.newInputStream(partFile);
                 var output = Files.newOutputStream(tempFile, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                input.transferTo(output);
            }
            Files.deleteIfExists(partFile);
        }

        indicator.setText("Validando SHA-256 do modelo");
        String hash = FilesUtil.sha256(tempFile);
        if (!hash.equalsIgnoreCase(model.sha256)) {
            Files.deleteIfExists(tempFile);
            throw new IOException("SHA-256 inválido. Esperado " + model.sha256 + ", recebido " + hash);
        }
        try {
            Files.move(tempFile, finalFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tempFile, finalFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        settings.modelPath = finalFile.toAbsolutePath().toString();
        return finalFile;
    }

    public static void remove(ModelCatalog.ModelDescriptor model) throws IOException {
        Files.deleteIfExists(installedPath(model));
        Files.deleteIfExists(modelDirectory().resolve(model.fileName + ".partial"));
        String current = OffGridSettingsState.getInstance().data().modelPath;
        if (current != null && !current.isBlank()) {
            try {
                if (Path.of(current).toAbsolutePath().normalize().equals(installedPath(model).toAbsolutePath().normalize())) {
                    OffGridSettingsState.getInstance().data().modelPath = "";
                }
            } catch (Exception ignored) {
                OffGridSettingsState.getInstance().data().modelPath = "";
            }
        }
    }
}
