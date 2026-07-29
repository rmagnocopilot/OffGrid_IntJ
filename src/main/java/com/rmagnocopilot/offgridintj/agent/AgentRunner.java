package com.rmagnocopilot.offgridintj.agent;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.rmagnocopilot.offgridintj.llm.OpenAiClient;
import com.rmagnocopilot.offgridintj.llm.PromptResources;
import com.rmagnocopilot.offgridintj.runtime.LlamaServerManager;
import com.rmagnocopilot.offgridintj.util.Json;

import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;

public final class AgentRunner {
    private AgentRunner() {}

    public record Result(String response, List<String> changedFiles, boolean reviewRequired) {}

    public static Result run(Project project, String userRequest, ProgressIndicator indicator, Consumer<String> activity)
            throws Exception {
        String baseUrl = LlamaServerManager.getInstance().ensureRunning(indicator);
        AgentReviewService.getInstance(project).clear();
        AgentTools tools = new AgentTools(project, activity);
        JsonArray messages = new JsonArray();
        messages.add(message("system", PromptResources.load("agent-system.txt")));
        messages.add(message("user", userRequest));
        OpenAiClient client = new OpenAiClient();

        for (int step = 1; step <= 12; step++) {
            indicator.checkCanceled();
            activity.accept("Agente: etapa " + step);
            OpenAiClient.AssistantTurn turn = client.complete(baseUrl, messages, tools.definitions());
            messages.add(turn.rawMessage());
            if (turn.toolCalls().isEmpty()) {
                String content = turn.content() == null || turn.content().isBlank()
                        ? "Tarefa concluída."
                        : turn.content();
                boolean review = !tools.pendingReview().isEmpty();
                List<String> files = review ? tools.pendingReview() : tools.lastApplied();
                return new Result(content, files, review);
            }
            for (OpenAiClient.ToolCall call : turn.toolCalls()) {
                indicator.checkCanceled();
                JsonObject args;
                try {
                    args = Json.GSON.fromJson(call.arguments(), JsonObject.class);
                    if (args == null) args = new JsonObject();
                } catch (Exception e) {
                    args = new JsonObject();
                }
                activity.accept("Ferramenta: " + call.name());
                String output = tools.execute(call.name(), args);
                JsonObject toolMessage = new JsonObject();
                toolMessage.addProperty("role", "tool");
                toolMessage.addProperty("tool_call_id", call.id());
                toolMessage.addProperty("content", output);
                messages.add(toolMessage);
            }
        }
        throw new IOException("O agente atingiu o limite de 12 etapas. Divida a solicitação em uma tarefa menor.");
    }

    private static JsonObject message(String role, String content) {
        JsonObject message = new JsonObject();
        message.addProperty("role", role);
        message.addProperty("content", content);
        return message;
    }
}
