package com.rmagnocopilot.offgridintj.llm;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;
import com.rmagnocopilot.offgridintj.util.Json;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class OpenAiClient {
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    public AssistantTurn complete(String baseUrl, JsonArray messages, JsonArray tools) throws IOException, InterruptedException {
        OffGridSettingsState.Data settings = OffGridSettingsState.getInstance().data();
        JsonObject body = new JsonObject();
        body.addProperty("model", "local");
        body.add("messages", messages);
        body.addProperty("temperature", settings.temperature);
        body.addProperty("max_tokens", settings.maxTokens);
        body.addProperty("stream", false);
        if (tools != null && !tools.isEmpty()) {
            body.add("tools", tools);
            body.addProperty("tool_choice", "auto");
        }

        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/v1/chat/completions"))
                .timeout(Duration.ofMinutes(20))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(Json.GSON.toJson(body)))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IOException("llama-server respondeu HTTP " + response.statusCode() + ": " + response.body());
        }
        JsonObject root = Json.GSON.fromJson(response.body(), JsonObject.class);
        JsonArray choices = root.getAsJsonArray("choices");
        if (choices == null || choices.isEmpty()) throw new IOException("Resposta sem choices.");
        JsonObject message = choices.get(0).getAsJsonObject().getAsJsonObject("message");
        if (message == null) throw new IOException("Resposta sem message.");
        String content = "";
        JsonElement contentElement = message.get("content");
        if (contentElement != null && !contentElement.isJsonNull()) content = contentElement.getAsString();
        List<ToolCall> calls = new ArrayList<>();
        JsonArray toolCalls = message.getAsJsonArray("tool_calls");
        if (toolCalls != null) {
            for (JsonElement element : toolCalls) {
                JsonObject call = element.getAsJsonObject();
                JsonObject function = call.getAsJsonObject("function");
                calls.add(new ToolCall(
                        call.get("id").getAsString(),
                        function.get("name").getAsString(),
                        function.get("arguments").getAsString()));
            }
        }
        return new AssistantTurn(message.deepCopy(), content, calls);
    }

    public record ToolCall(String id, String name, String arguments) {}
    public record AssistantTurn(JsonObject rawMessage, String content, List<ToolCall> toolCalls) {}
}
