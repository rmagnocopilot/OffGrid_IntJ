package com.rmagnocopilot.offgridintj.llm;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class PromptResources {
    private PromptResources() {}

    public static String load(String name) throws IOException {
        try (var input = PromptResources.class.getResourceAsStream("/prompts/" + name)) {
            if (input == null) throw new IOException("Prompt não encontrado: " + name);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
