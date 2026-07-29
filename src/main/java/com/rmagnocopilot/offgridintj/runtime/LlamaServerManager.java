package com.rmagnocopilot.offgridintj.runtime;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.PathManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.EmptyProgressIndicator;
import com.intellij.openapi.progress.ProgressIndicator;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Service(Service.Level.APP)
public final class LlamaServerManager implements Disposable {
    public record Status(
            boolean running,
            String modelPath,
            String backend,
            String gpuLayers,
            int contextSize,
            long pid,
            String lastError,
            Path logPath,
            ResourceMonitor.Snapshot resources
    ) {}

    private static final Logger LOG = Logger.getInstance(LlamaServerManager.class);
    private Process process;
    private int port;
    private String loadedModel = "";
    private int loadedContext;
    private String loadedBackend = "";
    private String loadedGpuLayers = "";
    private String lastError = "";
    private Path currentLog;

    public static LlamaServerManager getInstance() {
        return com.intellij.openapi.application.ApplicationManager.getApplication().getService(LlamaServerManager.class);
    }

    public synchronized String ensureRunning(ProgressIndicator suppliedIndicator) throws Exception {
        ProgressIndicator indicator = suppliedIndicator == null ? new EmptyProgressIndicator() : suppliedIndicator;
        OffGridSettingsState.Data settings = OffGridSettingsState.getInstance().data();
        if (settings.modelPath == null || settings.modelPath.isBlank()) {
            throw new IOException("Nenhum modelo selecionado. Use OffGrid IntJ: Gerenciar Modelos.");
        }
        Path model = Path.of(settings.modelPath).toAbsolutePath().normalize();
        if (!Files.exists(model)) throw new IOException("Modelo não encontrado: " + model);

        if (process != null && process.isAlive()
                && loadedModel.equals(model.toString())
                && loadedContext == settings.contextSize) {
            return baseUrl();
        }

        ResourceMonitor.Snapshot before = ResourceMonitor.capture(-1);
        HardwareProfilePlanner.SavedProfile saved = HardwareProfileStore.get(model);
        List<HardwareProfilePlanner.Attempt> attempts = HardwareProfilePlanner.plan(
                settings.backend,
                settings.gpuLayers,
                settings.adaptiveGpu,
                settings.fallbackToCpu,
                before,
                Files.size(model),
                saved
        );
        if (RuntimeInstaller.isWindowsX64() && !RuntimeInstaller.vulkanAvailableOnWindows()) {
            attempts = attempts.stream().filter(item -> !"vulkan".equals(item.backend())).toList();
            if (attempts.isEmpty()) attempts = List.of(new HardwareProfilePlanner.Attempt("cpu", "0", "Vulkan não detectado"));
        }

        Exception lastFailure = null;
        StringBuilder failures = new StringBuilder();
        stopInternal(false);
        lastError = "";

        for (HardwareProfilePlanner.Attempt attempt : attempts) {
            indicator.checkCanceled();
            String backend = attempt.backend();
            String layers = "cpu".equals(backend) ? "0" : attempt.gpuLayers();
            try {
                indicator.setText("Preparando " + backend + " — GPU Layers " + layers);
                LOG.info("OffGrid IntJ: tentativa backend=" + backend + ", gpuLayers=" + layers + ", motivo=" + attempt.reason());
                Path executable = RuntimeInstaller.ensureInstalled(indicator, backend);
                start(executable, model, settings.contextSize, backend, layers, attempt.reason());
                waitUntilHealthy(indicator);
                loadedModel = model.toString();
                loadedContext = settings.contextSize;
                loadedBackend = backend;
                loadedGpuLayers = layers;
                lastError = "";
                HardwareProfileStore.save(model, backend, layers);
                appendLog("MODELO PRONTO backend=" + backend + " gpuLayers=" + layers + " pid=" + process.pid());
                return baseUrl();
            } catch (Exception e) {
                lastFailure = e;
                String detail = e.getMessage() == null ? e.toString() : e.getMessage();
                String logTail = readLogTail(16_000);
                String combined = detail + "\n" + logTail;
                failures.append("\n- ").append(backend).append("/").append(layers).append(": ").append(detail);
                appendLog("FALHA backend=" + backend + " gpuLayers=" + layers + "\n" + detail);
                stopInternal(false);
                if (!RuntimeErrorClassifier.isGpuOutOfMemory(combined) && !"auto".equals(settings.backend)) {
                    lastError = RuntimeErrorClassifier.friendly(combined, model.getFileName().toString(), backend, layers);
                    throw new IOException(lastError, e);
                }
            }
        }

        String tail = readLogTail(18_000);
        String combined = (lastFailure == null ? "" : String.valueOf(lastFailure.getMessage())) + "\n" + tail;
        lastError = RuntimeErrorClassifier.friendly(combined, model.getFileName().toString(), settings.backend, settings.gpuLayers)
                + "\n\nTentativas:" + failures;
        throw new IOException(lastError, lastFailure);
    }

    public synchronized String restart(ProgressIndicator indicator) throws Exception {
        stop();
        return ensureRunning(indicator);
    }

    private void start(Path executable, Path model, int contextSize, String backend, String gpuLayers, String reason) throws IOException {
        port = freePort();
        Path logDir = Path.of(PathManager.getLogPath(), "offgrid-intj");
        Files.createDirectories(logDir);
        currentLog = logDir.resolve("llama-server.log");
        appendLog("\n============================================================\n"
                + "INÍCIO " + Instant.now() + "\n"
                + "modelo=" + model + "\nbackend=" + backend + "\ngpuLayers=" + gpuLayers
                + "\ncontexto=" + contextSize + "\nmotivo=" + reason);

        List<String> command = new ArrayList<>();
        command.add(executable.toString());
        command.add("--model"); command.add(model.toString());
        command.add("--host"); command.add("127.0.0.1");
        command.add("--port"); command.add(Integer.toString(port));
        command.add("--ctx-size"); command.add(Integer.toString(contextSize));
        command.add("--n-gpu-layers"); command.add("cpu".equals(backend) ? "0" : normalizeRuntimeLayers(gpuLayers));
        command.add("--parallel"); command.add("1");
        command.add("--jinja");

        ProcessBuilder builder = new ProcessBuilder(command)
                .directory(executable.getParent().toFile())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(currentLog.toFile()));
        process = builder.start();
        loadedBackend = backend;
        loadedGpuLayers = gpuLayers;
    }

    private static String normalizeRuntimeLayers(String layers) {
        if (layers == null || layers.isBlank()) return "auto";
        String value = layers.trim().toLowerCase(Locale.ROOT);
        if (value.equals("auto")) return "auto";
        try {
            return Integer.toString(Math.max(0, Integer.parseInt(value)));
        } catch (NumberFormatException ignored) {
            return "auto";
        }
    }

    public synchronized void stop() {
        stopInternal(true);
    }

    private void stopInternal(boolean clearError) {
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
        loadedGpuLayers = "";
        port = 0;
        if (clearError) lastError = "";
    }

    private void waitUntilHealthy(ProgressIndicator indicator) throws Exception {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        long deadline = System.currentTimeMillis() + Duration.ofMinutes(4).toMillis();
        while (System.currentTimeMillis() < deadline) {
            indicator.checkCanceled();
            if (process == null || !process.isAlive()) {
                throw new IOException("llama-server encerrou durante a inicialização.\n" + readLogTail(12_000));
            }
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
        throw new IOException("Tempo esgotado ao carregar o modelo local.\n" + readLogTail(12_000));
    }

    public synchronized Status status() {
        boolean running = process != null && process.isAlive();
        long pid = running ? process.pid() : -1;
        ResourceMonitor.Snapshot snapshot = OffGridSettingsState.getInstance().data().resourceMonitoring
                ? ResourceMonitor.capture(pid)
                : new ResourceMonitor.Snapshot(System.getProperty("os.name", ""), RuntimeInstaller.isWindowsX64(), -1, -1, -1, pid, List.of(), "Monitoramento desativado.");
        return new Status(running, loadedModel, loadedBackend, loadedGpuLayers, loadedContext, pid, lastError, logPath(), snapshot);
    }

    public synchronized String diagnostics() {
        Status s = status();
        StringBuilder text = new StringBuilder();
        text.append("OffGrid IntJ 1.1.0 — Diagnóstico\n\n");
        text.append("Sistema: ").append(s.resources().operatingSystem()).append('\n');
        text.append("Modelo: ").append(s.modelPath().isBlank() ? "nenhum carregado" : s.modelPath()).append('\n');
        text.append("Backend efetivo: ").append(s.backend().isBlank() ? "nenhum" : s.backend()).append('\n');
        text.append("GPU Layers: ").append(s.gpuLayers().isBlank() ? "-" : s.gpuLayers()).append('\n');
        text.append("Contexto: ").append(s.contextSize() == 0 ? "-" : s.contextSize()).append('\n');
        text.append("Processo: ").append(s.running() ? "ativo, PID " + s.pid() : "parado").append('\n');
        text.append("RAM total: ").append(ResourceMonitor.formatBytes(s.resources().totalRamBytes())).append('\n');
        text.append("RAM disponível: ").append(ResourceMonitor.formatBytes(s.resources().freeRamBytes())).append('\n');
        text.append("RAM do motor: ").append(ResourceMonitor.formatBytes(s.resources().engineWorkingSetBytes())).append('\n');
        if (s.resources().gpus().isEmpty()) {
            text.append("GPU/VRAM: indisponível\n");
        } else {
            for (ResourceMonitor.Gpu gpu : s.resources().gpus()) {
                text.append("GPU: ").append(gpu.name()).append('\n');
                text.append("  VRAM total: ").append(ResourceMonitor.formatBytes(gpu.totalBytes())).append('\n');
                text.append("  VRAM usada: ").append(ResourceMonitor.formatBytes(gpu.usedBytes())).append('\n');
                text.append("  VRAM livre: ").append(ResourceMonitor.formatBytes(gpu.freeBytes())).append('\n');
                text.append("  Medição: ").append(gpu.precise() ? "precisa" : "somente identificação/capacidade").append('\n');
            }
        }
        text.append("Observação: ").append(s.resources().note()).append('\n');
        text.append("Log: ").append(s.logPath()).append('\n');
        if (!s.lastError().isBlank()) text.append("\nÚltimo erro:\n").append(s.lastError()).append('\n');
        return text.toString();
    }

    public synchronized boolean isModelLoaded(Path model) {
        return model != null && process != null && process.isAlive()
                && loadedModel.equals(model.toAbsolutePath().normalize().toString());
    }

    public synchronized Path logPath() {
        return currentLog != null ? currentLog : Path.of(PathManager.getLogPath(), "offgrid-intj", "llama-server.log");
    }

    private String readLogTail(int maxChars) {
        Path log = logPath();
        if (!Files.isRegularFile(log)) return "";
        try {
            String text = Files.readString(log, StandardCharsets.UTF_8);
            return text.length() <= maxChars ? text : text.substring(text.length() - maxChars);
        } catch (IOException ignored) {
            return "";
        }
    }

    private void appendLog(String text) {
        try {
            Path log = logPath();
            Files.createDirectories(log.getParent());
            Files.writeString(log, text + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            LOG.warn("Não foi possível escrever o log do OffGrid IntJ", ignored);
        }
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
