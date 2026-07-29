package com.rmagnocopilot.offgridintj.runtime;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class HardwareProfilePlanner {
    public record Attempt(String backend, String gpuLayers, String reason) {}
    public record SavedProfile(String backend, String gpuLayers) {}

    private HardwareProfilePlanner() {}

    public static List<Attempt> plan(
            String configuredBackend,
            String configuredLayers,
            boolean adaptiveGpu,
            boolean fallbackToCpu,
            ResourceMonitor.Snapshot resources,
            long modelBytes,
            SavedProfile saved
    ) {
        String backend = normalizeBackend(configuredBackend);
        String layers = normalizeLayers(configuredLayers);
        List<Attempt> attempts = new ArrayList<>();

        if (!"auto".equals(backend)) {
            attempts.add(new Attempt(backend, "cpu".equals(backend) ? "0" : layers, "Configuração manual"));
            if (fallbackToCpu && !"cpu".equals(backend)) attempts.add(new Attempt("cpu", "0", "Fallback para CPU"));
            return unique(attempts);
        }

        if (saved != null && saved.backend() != null) {
            attempts.add(new Attempt(normalizeBackend(saved.backend()), normalizeLayers(saved.gpuLayers()), "Perfil que funcionou anteriormente"));
        }

        boolean windows = resources != null && resources.windows();
        if (windows && adaptiveGpu) {
            ResourceMonitor.Gpu gpu = resources.bestGpu();
            if (gpu != null && gpu.precise() && gpu.freeBytes() > 0 && modelBytes > 0) {
                double fraction = Math.min(1d, gpu.freeBytes() / (modelBytes * 1.15d));
                int initial = clampToFive((int) Math.floor(40d * fraction));
                if (fraction >= 0.88d) attempts.add(new Attempt("vulkan", "auto", "VRAM suficiente para tentativa automática"));
                for (int value = Math.max(5, initial); value >= 5; value -= 5) {
                    attempts.add(new Attempt("vulkan", Integer.toString(value), "Camadas calculadas pela VRAM disponível"));
                }
            } else {
                attempts.add(new Attempt("vulkan", layers, "Vulkan detectado; VRAM precisa indisponível"));
                for (String value : List.of("30", "20", "10", "5")) {
                    attempts.add(new Attempt("vulkan", value, "Redução progressiva de GPU Layers"));
                }
            }
        } else {
            // Fora do Windows, não exigimos VRAM e preservamos a detecção normal do runtime.
            attempts.add(new Attempt("vulkan", layers, "Detecção padrão sem autoajuste Windows"));
        }

        if (fallbackToCpu) attempts.add(new Attempt("cpu", "0", "Fallback final para CPU"));
        return unique(attempts);
    }

    private static int clampToFive(int value) {
        int clamped = Math.max(5, Math.min(40, value));
        return Math.max(5, (clamped / 5) * 5);
    }

    private static List<Attempt> unique(List<Attempt> values) {
        Set<String> seen = new LinkedHashSet<>();
        List<Attempt> result = new ArrayList<>();
        for (Attempt value : values) {
            String key = value.backend() + ":" + value.gpuLayers();
            if (seen.add(key)) result.add(value);
        }
        return List.copyOf(result);
    }

    private static String normalizeBackend(String value) {
        String result = value == null ? "auto" : value.trim().toLowerCase(Locale.ROOT);
        return switch (result) {
            case "cpu", "vulkan", "auto" -> result;
            default -> "auto";
        };
    }

    private static String normalizeLayers(String value) {
        String result = value == null ? "auto" : value.trim().toLowerCase(Locale.ROOT);
        if (result.equals("auto")) return result;
        try {
            return Integer.toString(Math.max(0, Integer.parseInt(result)));
        } catch (NumberFormatException ignored) {
            return "auto";
        }
    }
}
