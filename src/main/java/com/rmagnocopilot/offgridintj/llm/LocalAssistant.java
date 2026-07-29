package com.rmagnocopilot.offgridintj.llm;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.rmagnocopilot.offgridintj.agent.AgentRunner;
import com.rmagnocopilot.offgridintj.context.ContextStore;
import com.rmagnocopilot.offgridintj.runtime.LlamaServerManager;
import com.rmagnocopilot.offgridintj.session.ChatSessionStore;

import java.util.List;
import java.util.function.Consumer;

public final class LocalAssistant {
    private LocalAssistant() {}

    public static String chat(Project project, List<ChatSessionStore.MessageData> history, ProgressIndicator indicator) throws Exception {
        String baseUrl = LlamaServerManager.getInstance().ensureRunning(indicator);
        JsonArray messages = new JsonArray();
        messages.add(message("system", PromptResources.load("chat-system.txt")));
        List<ChatSessionStore.MessageData> safeHistory = history == null ? List.of() : history;
        int from = Math.max(0, safeHistory.size() - 24);
        String context = ContextStore.getInstance(project).build(14_000);
        for (int index = from; index < safeHistory.size(); index++) {
            ChatSessionStore.MessageData item = safeHistory.get(index);
            String content = item.content == null ? "" : item.content;
            if (index == safeHistory.size() - 1 && "user".equals(item.role) && !context.isBlank()) {
                content += "\n\nContexto local selecionado na IDE:\n" + context;
            }
            messages.add(message(normalizeRole(item.role), content));
        }
        if (safeHistory.isEmpty()) messages.add(message("user", "Olá"));
        return new OpenAiClient().complete(baseUrl, messages, null).content();
    }

    public static AgentRunner.Result agent(Project project, String request, ProgressIndicator indicator, Consumer<String> activity)
            throws Exception {
        String context = ContextStore.getInstance(project).build(12_000);
        String agentRequest = context.isBlank() ? request : request + "\n\nContexto local selecionado na IDE:\n" + context;
        return AgentRunner.run(project, agentRequest, indicator, activity);
    }

    private static String normalizeRole(String role) {
        return "assistant".equals(role) ? "assistant" : "user";
    }

    private static JsonObject message(String role, String content) {
        JsonObject object = new JsonObject();
        object.addProperty("role", role);
        object.addProperty("content", content);
        return object;
    }
}
