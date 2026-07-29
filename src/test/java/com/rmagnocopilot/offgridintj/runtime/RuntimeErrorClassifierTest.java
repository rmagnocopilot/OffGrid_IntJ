package com.rmagnocopilot.offgridintj.runtime;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RuntimeErrorClassifierTest {
    @Test
    void recognizesVulkanOutOfMemory() {
        assertTrue(RuntimeErrorClassifier.isGpuOutOfMemory("ErrorOutOfDeviceMemory: unable to allocate Vulkan1 buffer"));
        assertTrue(RuntimeErrorClassifier.isGpuOutOfMemory("failed to allocate compute buffer"));
        assertFalse(RuntimeErrorClassifier.isGpuOutOfMemory("arquivo de modelo não encontrado"));
    }

    @Test
    void friendlyMessageExplainsFallback() {
        String message = RuntimeErrorClassifier.friendly("unable to allocate Vulkan1 buffer", "qwen-7b.gguf", "vulkan", "30");
        assertTrue(message.contains("memória de vídeo insuficiente"));
        assertTrue(message.contains("reduzir as camadas"));
        assertTrue(message.contains("CPU"));
    }
}
