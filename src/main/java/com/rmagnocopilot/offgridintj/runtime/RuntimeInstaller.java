package com.rmagnocopilot.offgridintj.runtime;

import com.intellij.openapi.application.PathManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;
import com.rmagnocopilot.offgridintj.util.FilesUtil;
import com.rmagnocopilot.offgridintj.util.HttpDownloads;
import com.rmagnocopilot.offgridintj.util.Json;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public final class RuntimeInstaller {
    private RuntimeInstaller() {}

    public static List<String> backendCandidates(String configured) throws IOException {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win") || !(arch.contains("amd64") || arch.contains("x86_64"))) {
            throw new IOException("A versão 1.0 suporta Windows x64. Sistema detectado: " + os + " / " + arch);
        }
        if ("cpu".equals(configured) || "vulkan".equals(configured)) return List.of(configured);
        String windir = System.getenv("WINDIR");
        boolean vulkanAvailable = windir != null && Files.exists(Path.of(windir, "System32", "vulkan-1.dll"));
        return vulkanAvailable ? List.of("vulkan", "cpu") : List.of("cpu");
    }

    public static Path ensureInstalled(ProgressIndicator indicator, String backend) throws IOException, InterruptedException {
        if (!"cpu".equals(backend) && !"vulkan".equals(backend)) throw new IOException("Backend inválido: " + backend);
        OffGridSettingsState.Data settings = OffGridSettingsState.getInstance().data();
        String runtimeId = "windows-x64-" + backend;
        Path root = Path.of(PathManager.getSystemPath(), "offgrid-intj", "runtime", runtimeId);
        Path executable = findExecutable(root);
        if (executable != null) return executable;

        String base = settings.runtimeReleaseBaseUrl.replaceAll("/+$", "");
        indicator.setText("Obtendo manifesto do runtime local");
        RuntimeManifest manifest = Json.GSON.fromJson(HttpDownloads.getText(base + "/runtime-manifest.json"), RuntimeManifest.class);
        if (manifest == null || manifest.runtimes == null) throw new IOException("Manifesto do runtime inválido.");
        RuntimeManifest.RuntimeDescriptor descriptor = manifest.runtimes.stream()
                .filter(item -> runtimeId.equals(item.id)).findFirst()
                .orElseThrow(() -> new IOException("Runtime não publicado: " + runtimeId));

        Path downloads = Path.of(PathManager.getSystemPath(), "offgrid-intj", "downloads");
        Path zip = downloads.resolve(descriptor.fileName);
        HttpDownloads.download(base + "/" + descriptor.fileName, zip, indicator, "Baixando runtime " + backend);
        String hash = FilesUtil.sha256(zip);
        if (!hash.equalsIgnoreCase(descriptor.sha256)) {
            Files.deleteIfExists(zip);
            throw new IOException("SHA-256 inválido no runtime.");
        }
        deleteTree(root);
        FilesUtil.extractZipSafely(zip, root);
        Files.deleteIfExists(zip);
        executable = findExecutable(root);
        if (executable == null) throw new IOException("llama-server.exe não encontrado no runtime extraído.");
        return executable;
    }

    private static Path findExecutable(Path root) throws IOException {
        if (!Files.exists(root)) return null;
        try (var walk = Files.walk(root, 5)) {
            return walk.filter(path -> path.getFileName().toString().equalsIgnoreCase("llama-server.exe"))
                    .findFirst().orElse(null);
        }
    }

    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (var walk = Files.walk(root)) {
            for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }
}
