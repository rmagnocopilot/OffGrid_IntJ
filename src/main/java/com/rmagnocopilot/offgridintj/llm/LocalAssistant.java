package com.rmagnocopilot.offgridintj.llm;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.rmagnocopilot.offgridintj.agent.AgentRunner;
import com.rmagnocopilot.offgridintj.runtime.LlamaServerManager;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;

import java.util.function.Consumer;

public final class LocalAssistant {
    private LocalAssistant() {}

    public static String chat(Project project, String request, ProgressIndicator indicator) throws Exception {
        String baseUrl = LlamaServerManager.getInstance().ensureRunning(indicator);
        JsonArray messages = new JsonArray();
        messages.add(message("system", PromptResources.load("chat-system.txt")));
        String context = projectContext(project, 14_000);
        String user = context.isBlank() ? request : request + "\n\nContexto do arquivo ativo:\n" + context;
        messages.add(message("user", user));
        return new OpenAiClient().complete(baseUrl, messages, null).content();
    }

    public static AgentRunner.Result agent(Project project, String request, ProgressIndicator indicator, Consumer<String> activity)
            throws Exception {
        String context = projectContext(project, 4_000);
        String agentRequest = context.isBlank() ? request : request + "\n\nContexto do arquivo ativo na IDE:\n" + context;
        return AgentRunner.run(project, agentRequest, indicator, activity);
    }

    private static String projectContext(Project project, int max) {
        if (!OffGridSettingsState.getInstance().data().includeProjectContext) return "";
        Editor editor = FileEditorManager.getInstance(project).getSelectedTextEditor();
        if (editor == null) return "";
        VirtualFile file = FileDocumentManager.getInstance().getFile(editor.getDocument());
        String path = file == null ? "arquivo ativo" : file.getPath();
        String selection = editor.getSelectionModel().getSelectedText();
        String text = selection != null && !selection.isBlank() ? selection : editor.getDocument().getText();
        if (text.length() > max) text = text.substring(0, max) + "\n...[conteúdo truncado]";
        return "Arquivo: " + path + "\n```\n" + text + "\n```";
    }

    private static JsonObject message(String role, String content) {
        JsonObject object = new JsonObject();
        object.addProperty("role", role);
        object.addProperty("content", content);
        return object;
    }
}
