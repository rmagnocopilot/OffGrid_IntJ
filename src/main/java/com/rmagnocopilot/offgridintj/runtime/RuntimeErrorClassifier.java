package com.rmagnocopilot.offgridintj.runtime;

import java.util.Locale;

public final class RuntimeErrorClassifier {
    private RuntimeErrorClassifier() {}

    public static boolean isGpuOutOfMemory(String text) {
        if (text == null) return false;
        String value = text.toLowerCase(Locale.ROOT);
        return value.contains("outofdevicememory")
                || value.contains("out of device memory")
                || value.contains("unable to allocate vulkan")
                || value.contains("failed to allocate vulkan")
                || value.contains("vulkan1 buffer")
                || value.contains("insufficient memory")
                || value.contains("not enough memory")
                || value.contains("cuda out of memory")
                || value.contains("failed to allocate compute buffer")
                || value.contains("ggml_vulkan") && value.contains("allocate");
    }

    public static String friendly(String text, String model, String backend, String layers) {
        String detail = text == null || text.isBlank() ? "O runtime local não iniciou." : text.trim();
        if (isGpuOutOfMemory(detail)) {
            return "Não foi possível carregar o modelo na GPU.\n\n"
                    + "Causa provável: memória de vídeo insuficiente.\n"
                    + "Modelo: " + safe(model) + "\n"
                    + "Backend: " + safe(backend) + "\n"
                    + "GPU Layers: " + safe(layers) + "\n\n"
                    + "O OffGrid tentará reduzir as camadas da GPU e, se necessário, usar CPU.\n"
                    + "Consulte o diagnóstico para ver RAM, VRAM e o log completo.";
        }
        return detail;
    }

    private static String safe(String value) {
        return value == null || value.isBlank() ? "não informado" : value;
    }
}
