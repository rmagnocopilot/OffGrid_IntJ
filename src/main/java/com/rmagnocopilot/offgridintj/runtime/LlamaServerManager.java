package com.rmagnocopilot.offgridintj.runtime;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.PathManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.progress.EmptyProgressIndicator;
import com.intellij.openapi.progress.ProgressIndicator;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service(Service.Level.APP)
public final class LlamaServerManager implements Disposable {
    private Process process;
    private int port;
    private String loadedModel = "";
    private int loadedContext;
    private String loadedBackend = "";

    public static LlamaServerManager getInstance() {
        return com.intellij.openapi.application.ApplicationManager.getApplication().getService(LlamaServerManager.class);
    }

    public synchronized String ensureRunning(ProgressIndicator suppliedIndicator) throws Exception {
        ProgressIndicator indicator = suppliedIndicator == null ? new EmptyProgressIndicator() : suppliedIndicator;
        OffGridSettingsState.Data settings = OffGridSettingsState.getInstance().data();
        if (settings.modelPath == null || settings.modelPath.isBlank()) {
            throw new IOException("Nenhum modelo selecionado. Use OffGrid IntJ: Gerenciar Modelos.");
        }
        Path model = Path.of(settings.modelPath);
        if (!Files.exists(model)) throw new IOException("Modelo não encontrado: " + model);

        List<String> candidates = RuntimeInstaller.backendCandidates(settings.backend);
        if (process != null && process.isAlive()
                && loadedModel.equals(model.toAbsolutePath().toString())
                && loadedContext == settings.contextSize
                && candidates.contains(loadedBackend)) {
            return baseUrl();
        }

        Exception lastFailure = null;
        stop();
        for (String backend : candidates) {
            indicator.checkCanceled();
            try {
                indicator.setText("Preparando backend " + backend);
                Path executable = RuntimeInstaller.ensureInstalled(indicator, backend);
                start(executable, model, settings.contextSize, backend);
                waitUntilHealthy();
                loadedModel = model.toAbsolutePath().toString();
                loadedContext = settings.contextSize;
                loadedBackend = backend;
                return baseUrl();
            } catch (Exception e) {
                lastFailure = e;
                stop();
                if (!"auto".equals(settings.backend)) throw e;
            }
        }
        throw new IOException("Não foi possível iniciar o runtime local em Vulkan nem CPU.", lastFailure);
    }

    private void start(Path executable, Path model, int contextSize, String backend) throws IOException {
        port = freePort();
        Path logDir = Path.of(PathManager.getLogPath(), "offgrid-intj");
        Files.createDirectories(logDir);
        Path log = logDir.resolve("llama-server.log");

        List<String> command = new ArrayList<>();
        command.add(executable.toString());
        command.add("--model"); command.add(model.toAbsolutePath().toString());
        command.add("--host"); command.add("127.0.0.1");
        command.add("--port"); command.add(Integer.toString(port));
        command.add("--ctx-size"); command.add(Integer.toString(contextSize));
        command.add("--n-gpu-layers"); command.add("vulkan".equals(backend) ? "auto" : "0");
        command.add("--parallel"); command.add("1");
        command.add("--jinja");

        ProcessBuilder builder = new ProcessBuilder(command)
                .directory(executable.getParent().toFile())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
        process = builder.start();
    }

    public synchronized void stop() {
        if (process != null) {
            process.destroy();
            try {
                if (!process.waitFor(5, TimeUnit.SECONDS)) process.destroyForcibly();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
            }
        }
        process = null;
        loadedModel = "";
        loadedContext = 0;
        loadedBackend = "";
    }

    private void waitUntilHealthy() throws Exception {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        long deadline = System.currentTimeMillis() + Duration.ofMinutes(3).toMillis();
        while (System.currentTimeMillis() < deadline) {
            if (process == null || !process.isAlive()) throw new IOException("llama-server encerrou durante a inicialização. Consulte idea.log.");
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + "/health"))
                        .timeout(Duration.ofSeconds(2)).GET().build();
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() / 100 == 2) return;
            } catch (Exception ignored) {
                // ainda carregando
            }
            Thread.sleep(1000);
        }
        throw new IOException("Tempo esgotado ao carregar o modelo local.");
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + port;
    }

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        }
    }

    @Override
    public void dispose() {
        stop();
    }
}
