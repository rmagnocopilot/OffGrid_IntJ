package com.rmagnocopilot.offgridintj.ui;

import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptor;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextArea;
import com.rmagnocopilot.offgridintj.agent.AgentBackupService;
import com.rmagnocopilot.offgridintj.agent.AgentReviewService;
import com.rmagnocopilot.offgridintj.agent.AgentRunner;
import com.rmagnocopilot.offgridintj.context.ContextStore;
import com.rmagnocopilot.offgridintj.llm.LocalAssistant;
import com.rmagnocopilot.offgridintj.model.ManageModelsAction;
import com.rmagnocopilot.offgridintj.model.ModelCatalog;
import com.rmagnocopilot.offgridintj.model.ModelInstaller;
import com.rmagnocopilot.offgridintj.runtime.LlamaServerManager;
import com.rmagnocopilot.offgridintj.runtime.ResourceMonitor;
import com.rmagnocopilot.offgridintj.session.ChatSessionStore;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class OffGridPanel extends JPanel {
    private final Project project;
    private final ChatSessionStore sessions;
    private final ContextStore contextStore;
    private final JBTextArea transcript = new JBTextArea();
    private final JBTextArea input = new JBTextArea(5, 30);
    private final ComboBox<String> mode = new ComboBox<>(new String[]{"Chat — somente resposta", "Agente — usa ferramentas"});
    private final ComboBox<ModelChoice> modelSelector = new ComboBox<>();
    private final ComboBox<SessionChoice> sessionSelector = new ComboBox<>();
    private final ComboBox<String> reviewFiles = new ComboBox<>();
    private final JButton send = new JButton("Enviar");
    private final JButton manageModels = new JButton("Modelos");
    private final JButton unload = new JButton("Descarregar");
    private final JButton diagnostics = new JButton("Diagnóstico");
    private final JButton undo = new JButton("Desfazer");
    private final JButton newSession = new JButton("Nova sessão");
    private final JButton manageSessions = new JButton("Sessões");
    private final JButton context = new JButton("Contexto");
    private final JButton pin = new JButton("Fixar aba");
    private final JButton autoContext = new JButton("Auto");
    private final JButton openDiff = new JButton("Ver diff");
    private final JButton acceptReview = new JButton("Aceitar");
    private final JButton rejectReview = new JButton("Rejeitar");
    private final JBLabel status = new JBLabel("Pronto");
    private final JBLabel statusDetails = new JBLabel();
    private final JBLabel contextDetails = new JBLabel();
    private final JPanel reviewBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
    private final Timer resourceTimer;
    private boolean refreshingModels;
    private boolean refreshingSessions;
    private String chatState = "Pronto";
    private String agentState = "Pronto";

    public OffGridPanel(Project project) {
        super(new BorderLayout(8, 8));
        this.project = project;
        this.sessions = ChatSessionStore.getInstance(project);
        this.contextStore = ContextStore.getInstance(project);
        setBorder(new EmptyBorder(8, 8, 8, 8));

        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.add(sessionRow());
        header.add(Box.createVerticalStrut(4));
        header.add(modelRow());
        header.add(Box.createVerticalStrut(4));
        header.add(contextRow());
        header.add(Box.createVerticalStrut(4));
        header.add(statusDetails);

        transcript.setEditable(false);
        transcript.setLineWrap(true);
        transcript.setWrapStyleWord(true);
        transcript.setBackground(UIManager.getColor("Panel.background"));

        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        JBScrollPane inputScroll = new JBScrollPane(input);
        inputScroll.setPreferredSize(new Dimension(300, 110));

        reviewBar.add(new JBLabel("Revisão:"));
        reviewFiles.setPreferredSize(new Dimension(220, 28));
        reviewBar.add(reviewFiles);
        reviewBar.add(openDiff);
        reviewBar.add(acceptReview);
        reviewBar.add(rejectReview);
        reviewBar.setVisible(false);

        JPanel bottom = new JPanel(new BorderLayout(6, 6));
        bottom.add(reviewBar, BorderLayout.NORTH);
        bottom.add(inputScroll, BorderLayout.CENTER);
        JPanel actions = new JPanel(new BorderLayout(6, 0));
        actions.add(status, BorderLayout.CENTER);
        actions.add(send, BorderLayout.EAST);
        bottom.add(actions, BorderLayout.SOUTH);

        add(header, BorderLayout.NORTH);
        add(new JBScrollPane(transcript), BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        wireActions();
        refreshSessions();
        refreshModels();
        updateContextLabel();
        refreshTranscript();
        refreshReviewBar();

        int seconds = Math.max(5, OffGridSettingsState.getInstance().data().resourceRefreshSeconds);
        resourceTimer = new Timer(seconds * 1000, event -> updateStatusAsync());
        resourceTimer.setInitialDelay(500);
        resourceTimer.start();
        updateStatusAsync();

        if (OffGridSettingsState.getInstance().data().autoLoadModel
                && OffGridSettingsState.getInstance().data().restoreLastModel
                && !OffGridSettingsState.getInstance().data().modelPath.isBlank()) {
            CompletableFuture.runAsync(() -> {
                try { LlamaServerManager.getInstance().ensureRunning(null); }
                catch (Exception ignored) {}
            }).thenRun(() -> SwingUtilities.invokeLater(this::updateStatusAsync));
        }
    }

    private JPanel sessionRow() {
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.add(new JBLabel("Sessão:"), BorderLayout.WEST);
        row.add(sessionSelector, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttons.add(newSession);
        buttons.add(manageSessions);
        row.add(buttons, BorderLayout.EAST);
        return row;
    }

    private JPanel modelRow() {
        JPanel row = new JPanel(new BorderLayout(6, 0));
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        left.add(mode);
        left.add(new JBLabel("Modelo:"));
        modelSelector.setPreferredSize(new Dimension(290, 28));
        left.add(modelSelector);
        row.add(left, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttons.add(manageModels);
        buttons.add(unload);
        buttons.add(diagnostics);
        buttons.add(undo);
        row.add(buttons, BorderLayout.EAST);
        return row;
    }

    private JPanel contextRow() {
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.add(contextDetails, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttons.add(pin);
        buttons.add(autoContext);
        buttons.add(context);
        row.add(buttons, BorderLayout.EAST);
        return row;
    }

    private void wireActions() {
        send.addActionListener(event -> submit());
        manageModels.addActionListener(event -> {
            ManageModelsAction.chooseAndInstall(project);
            scheduleUiRefresh();
        });
        unload.addActionListener(event -> {
            LlamaServerManager.getInstance().stop();
            append("\nSistema: modelo liberado da memória.\n");
            refreshModels();
            updateStatusAsync();
        });
        diagnostics.addActionListener(event -> Messages.showInfoMessage(project,
                LlamaServerManager.getInstance().diagnostics(), "OffGrid IntJ — Diagnóstico"));
        undo.addActionListener(event -> undoLast());
        newSession.addActionListener(event -> {
            sessions.create("Nova conversa");
            refreshSessions();
            refreshTranscript();
        });
        manageSessions.addActionListener(event -> manageSessions());
        context.addActionListener(event -> manageContext());
        pin.addActionListener(event -> {
            if (!contextStore.pinCurrentFile()) Messages.showWarningDialog(project, "Nenhum arquivo aberto para fixar.", "OffGrid IntJ");
            updateContextLabel();
        });
        autoContext.addActionListener(event -> {
            contextStore.unpin();
            updateContextLabel();
        });
        modelSelector.addActionListener(event -> {
            if (refreshingModels) return;
            ModelChoice choice = (ModelChoice) modelSelector.getSelectedItem();
            if (choice == null || choice.model() == null) return;
            String current = OffGridSettingsState.getInstance().data().modelPath;
            Path installed = ModelInstaller.installedPath(choice.model()).toAbsolutePath().normalize();
            if (!installed.toString().equals(current) || !LlamaServerManager.getInstance().isModelLoaded(installed)) {
                ManageModelsAction.activate(project, choice.model());
                scheduleUiRefresh();
            }
        });
        sessionSelector.addActionListener(event -> {
            if (refreshingSessions) return;
            SessionChoice choice = (SessionChoice) sessionSelector.getSelectedItem();
            if (choice != null) {
                sessions.select(choice.id());
                refreshTranscript();
            }
        });
        openDiff.addActionListener(event -> openSelectedDiff());
        acceptReview.addActionListener(event -> acceptReview());
        rejectReview.addActionListener(event -> rejectReview());
        input.getInputMap().put(KeyStroke.getKeyStroke("ctrl ENTER"), "send");
        input.getActionMap().put("send", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { submit(); }
        });
    }

    private void submit() {
        String request = input.getText().trim();
        if (request.isBlank()) return;
        if (OffGridSettingsState.getInstance().data().modelPath.isBlank()) {
            int answer = Messages.showYesNoDialog(project, "Nenhum modelo está selecionado. Abrir o gerenciador?",
                    "OffGrid IntJ", Messages.getQuestionIcon());
            if (answer == Messages.YES) ManageModelsAction.chooseAndInstall(project);
            return;
        }
        boolean agentMode = mode.getSelectedIndex() == 1;
        if (agentMode && AgentReviewService.getInstance(project).hasPending()) {
            Messages.showWarningDialog(project,
                    "Existe uma proposta aguardando revisão. Aceite ou rejeite antes de iniciar outro trabalho do agente.",
                    "OffGrid IntJ");
            return;
        }
        String approval = OffGridSettingsState.getInstance().data().agentApprovalMode;
        if (agentMode && "full".equals(approval)) {
            int answer = Messages.showYesNoDialog(project,
                    "O agente está em modo completo e poderá salvar alterações automaticamente. Pastas protegidas continuam somente leitura. Continuar?",
                    "Executar modo agente", Messages.getWarningIcon());
            if (answer != Messages.YES) return;
        }

        input.setText("");
        sessions.append("user", request);
        refreshSessions();
        refreshTranscript();
        setBusy(true, agentMode ? "Preparando agente..." : "Gerando resposta...");
        if (agentMode) agentState = "Executando"; else chatState = "Executando";

        ProgressManager.getInstance().run(new Task.Backgroundable(project,
                agentMode ? "OffGrid IntJ — Agente" : "OffGrid IntJ — Chat", true) {
            private String response;
            private List<String> changed = List.of();
            private boolean reviewRequired;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    if (agentMode) {
                        AgentRunner.Result result = LocalAssistant.agent(project, request, indicator, OffGridPanel.this::setStatusLater);
                        response = result.response();
                        changed = result.changedFiles();
                        reviewRequired = result.reviewRequired();
                    } else {
                        response = LocalAssistant.chat(project, new ArrayList<>(sessions.active().messages), indicator);
                    }
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }

            @Override
            public void onSuccess() {
                sessions.append("assistant", response == null ? "" : response);
                refreshSessions();
                refreshTranscript();
                if (!changed.isEmpty()) {
                    append((reviewRequired ? "\nArquivos propostos para revisão:\n- " : "\nArquivos alterados:\n- ")
                            + String.join("\n- ", changed) + "\n");
                }
                if (agentMode) agentState = reviewRequired ? "Aguardando revisão" : "Pronto";
                else chatState = "Pronto";
                refreshReviewBar();
                setBusy(false, reviewRequired ? "Revise as alterações" : "Pronto");
                refreshModels();
                updateStatusAsync();
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                String message = rootMessage(error);
                append("\nErro: " + message + "\n");
                if (agentMode) agentState = "Erro: " + shortText(message, 80);
                else chatState = "Erro: " + shortText(message, 80);
                setBusy(false, "Falha — consulte Diagnóstico");
                updateStatusAsync();
            }

            @Override
            public void onCancel() {
                append("\nOperação cancelada.\n");
                if (agentMode) agentState = "Cancelado"; else chatState = "Cancelado";
                setBusy(false, "Cancelado");
            }
        });
    }

    private void manageSessions() {
        String[] actions = {"Abrir", "Buscar", "Renomear", "Duplicar", "Fixar/Desafixar", "Excluir", "Limpar conversa", "Cancelar"};
        int action = Messages.showDialog(project, "Sessão atual: " + sessions.active().title,
                "OffGrid IntJ — Sessões", actions, 0, Messages.getQuestionIcon());
        if (action < 0 || action == actions.length - 1) return;
        switch (actions[action]) {
            case "Abrir" -> chooseSession(sessions.list());
            case "Buscar" -> {
                String query = Messages.showInputDialog(project, "Texto para buscar:", "Buscar sessões", Messages.getQuestionIcon());
                if (query != null) chooseSession(sessions.search(query));
            }
            case "Renomear" -> {
                String title = Messages.showInputDialog(project, "Novo nome:", "Renomear sessão", Messages.getQuestionIcon(), sessions.active().title, null);
                if (title != null) sessions.rename(sessions.active().id, title);
            }
            case "Duplicar" -> sessions.duplicate(sessions.active().id);
            case "Fixar/Desafixar" -> sessions.togglePin(sessions.active().id);
            case "Excluir" -> {
                int answer = Messages.showYesNoDialog(project, "Excluir esta sessão?", "OffGrid IntJ", Messages.getWarningIcon());
                if (answer == Messages.YES) sessions.delete(sessions.active().id);
            }
            case "Limpar conversa" -> sessions.clearActive();
        }
        refreshSessions();
        refreshTranscript();
    }

    private void chooseSession(List<ChatSessionStore.SessionData> values) {
        if (values.isEmpty()) {
            Messages.showInfoMessage(project, "Nenhuma sessão encontrada.", "OffGrid IntJ");
            return;
        }
        String[] labels = values.stream().map(ChatSessionStore.SessionData::toString).toArray(String[]::new);
        int selected = Messages.showChooseDialog(project, "Escolha uma sessão:", "OffGrid IntJ — Sessões",
                Messages.getQuestionIcon(), labels, labels[0]);
        if (selected >= 0) sessions.select(values.get(selected).id);
    }

    private void manageContext() {
        String[] actions = {"Fixar arquivo atual", "Usar contexto automático", "Adicionar arquivo atual", "Adicionar seleção", "Adicionar arquivo/pasta...", "Remover item", "Limpar adicionais", "Cancelar"};
        int action = Messages.showDialog(project, contextStore.summary(), "OffGrid IntJ — Contexto", actions, 0, Messages.getQuestionIcon());
        if (action < 0 || action == actions.length - 1) return;
        switch (actions[action]) {
            case "Fixar arquivo atual" -> {
                if (!contextStore.pinCurrentFile()) Messages.showWarningDialog(project, "Nenhum arquivo aberto.", "OffGrid IntJ");
            }
            case "Usar contexto automático" -> contextStore.unpin();
            case "Adicionar arquivo atual" -> {
                if (!contextStore.addCurrentFile()) Messages.showWarningDialog(project, "Nenhum arquivo aberto.", "OffGrid IntJ");
            }
            case "Adicionar seleção" -> {
                if (!contextStore.addCurrentSelection()) Messages.showWarningDialog(project, "Selecione um trecho no editor.", "OffGrid IntJ");
            }
            case "Adicionar arquivo/pasta..." -> chooseContextPath();
            case "Remover item" -> removeContextItem();
            case "Limpar adicionais" -> contextStore.clearExtras();
        }
        updateContextLabel();
    }

    private void chooseContextPath() {
        FileChooserDescriptor descriptor = new FileChooserDescriptor(true, true, false, false, false, false)
                .withTitle("Adicionar arquivo ou pasta ao contexto");
        VirtualFile file = FileChooser.chooseFile(descriptor, project, null);
        if (file != null) contextStore.addPath(file.getPath());
    }

    private void removeContextItem() {
        List<String> values = new ArrayList<>(contextStore.data().extraPaths);
        if (values.isEmpty()) {
            Messages.showInfoMessage(project, "Nenhum item adicional.", "OffGrid IntJ");
            return;
        }
        String[] labels = values.stream().map(value -> {
            try { return Path.of(value).getFileName().toString() + " — " + value; }
            catch (Exception ignored) { return value; }
        }).toArray(String[]::new);
        int selected = Messages.showChooseDialog(project, "Remover do contexto:", "OffGrid IntJ",
                Messages.getQuestionIcon(), labels, labels[0]);
        if (selected >= 0) contextStore.removePath(values.get(selected));
    }

    private void openSelectedDiff() {
        String file = (String) reviewFiles.getSelectedItem();
        if (file == null) return;
        try { AgentReviewService.getInstance(project).openDiff(file); }
        catch (Exception e) { Messages.showErrorDialog(project, e.getMessage(), "OffGrid IntJ"); }
    }

    private void acceptReview() {
        try {
            List<String> applied = AgentReviewService.getInstance(project).accept();
            append("\nAlterações aceitas:\n- " + String.join("\n- ", applied) + "\n");
            agentState = "Pronto";
            refreshReviewBar();
            setBusy(false, "Alterações salvas");
        } catch (Exception e) {
            Messages.showErrorDialog(project, e.getMessage(), "Não foi possível aceitar");
        }
    }

    private void rejectReview() {
        List<String> rejected = AgentReviewService.getInstance(project).reject();
        append("\nProposta rejeitada sem salvar:\n- " + String.join("\n- ", rejected) + "\n");
        agentState = "Pronto";
        refreshReviewBar();
        setBusy(false, "Alterações rejeitadas");
    }

    private void refreshReviewBar() {
        AgentReviewService review = AgentReviewService.getInstance(project);
        reviewFiles.removeAllItems();
        for (String file : review.pendingFiles()) reviewFiles.addItem(file);
        reviewBar.setVisible(review.hasPending());
        revalidate();
        repaint();
    }

    private void undoLast() {
        try {
            List<String> restored = AgentBackupService.getInstance(project).undoLatest();
            append("\nBackup restaurado:\n- " + String.join("\n- ", restored) + "\n");
        } catch (Exception e) {
            Messages.showErrorDialog(project, e.getMessage(), "Não foi possível desfazer");
        }
    }

    private void refreshModels() {
        refreshingModels = true;
        try {
            modelSelector.removeAllItems();
            ModelCatalog catalog = ModelCatalog.load();
            String current = OffGridSettingsState.getInstance().data().modelPath;
            ModelChoice selected = null;
            for (ModelCatalog.ModelDescriptor model : catalog.models) {
                Path path = ModelInstaller.installedPath(model).toAbsolutePath().normalize();
                boolean loaded = LlamaServerManager.getInstance().isModelLoaded(path);
                boolean active = path.toString().equals(current);
                String state = loaded ? "carregado" : active ? "ativo" : ModelInstaller.isInstalled(model) ? "instalado" : "não instalado";
                ModelChoice choice = new ModelChoice(model, model.displayName + " — " + state);
                modelSelector.addItem(choice);
                if (active) selected = choice;
            }
            if (selected != null) modelSelector.setSelectedItem(selected);
        } catch (Exception ignored) {
            modelSelector.addItem(new ModelChoice(null, "Catálogo indisponível"));
        } finally {
            refreshingModels = false;
        }
    }

    private void refreshSessions() {
        refreshingSessions = true;
        try {
            String activeId = sessions.active().id;
            sessionSelector.removeAllItems();
            SessionChoice selected = null;
            for (ChatSessionStore.SessionData item : sessions.list()) {
                SessionChoice choice = new SessionChoice(item.id, item.toString());
                sessionSelector.addItem(choice);
                if (item.id.equals(activeId)) selected = choice;
            }
            if (selected != null) sessionSelector.setSelectedItem(selected);
        } finally {
            refreshingSessions = false;
        }
    }

    private void refreshTranscript() {
        transcript.setText("OffGrid IntJ — " + sessions.active().title + "\n");
        for (ChatSessionStore.MessageData message : sessions.active().messages) {
            transcript.append("\n" + ("assistant".equals(message.role) ? "OffGrid" : "Você") + ": " + message.content + "\n");
        }
        transcript.setCaretPosition(transcript.getDocument().getLength());
    }

    private void updateContextLabel() {
        contextDetails.setText(contextStore.summary());
    }

    private void updateStatusAsync() {
        CompletableFuture.supplyAsync(() -> LlamaServerManager.getInstance().status())
                .thenAccept(value -> SwingUtilities.invokeLater(() -> {
                    String model = value.modelPath().isBlank() ? "nenhum" : shortName(value.modelPath());
                    ResourceMonitor.Gpu gpu = value.resources().bestGpu();
                    String vram = gpu == null ? "indisponível" : ResourceMonitor.formatBytes(gpu.freeBytes()) + " livre";
                    statusDetails.setText("<html><b>Modelo:</b> " + model
                            + " &nbsp; <b>Backend:</b> " + (value.backend().isBlank() ? "-" : value.backend())
                            + " &nbsp; <b>Layers:</b> " + (value.gpuLayers().isBlank() ? "-" : value.gpuLayers())
                            + " &nbsp; <b>RAM livre:</b> " + ResourceMonitor.formatBytes(value.resources().freeRamBytes())
                            + " &nbsp; <b>VRAM:</b> " + vram
                            + " &nbsp; <b>Chat:</b> " + escape(chatState)
                            + " &nbsp; <b>Agente:</b> " + escape(agentState) + "</html>");
                    refreshModels();
                }));
    }

    private void scheduleUiRefresh() {
        Timer timer = new Timer(1500, event -> {
            refreshModels();
            updateStatusAsync();
        });
        timer.setRepeats(false);
        timer.start();
    }

    private void append(String text) {
        transcript.append(text);
        transcript.setCaretPosition(transcript.getDocument().getLength());
    }

    private void setBusy(boolean busy, String message) {
        send.setEnabled(!busy);
        manageModels.setEnabled(!busy);
        modelSelector.setEnabled(!busy);
        undo.setEnabled(!busy);
        status.setText(message);
    }

    private void setStatusLater(String message) {
        SwingUtilities.invokeLater(() -> status.setText(message));
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null) current = current.getCause();
        return current.getMessage() == null ? current.toString() : current.getMessage();
    }

    private static String shortName(String path) {
        try { return Path.of(path).getFileName().toString(); }
        catch (Exception ignored) { return path; }
    }

    private static String shortText(String value, int max) {
        if (value == null) return "erro";
        String oneLine = value.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= max ? oneLine : oneLine.substring(0, max) + "…";
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private record ModelChoice(ModelCatalog.ModelDescriptor model, String label) {
        @Override public String toString() { return label; }
    }

    private record SessionChoice(String id, String label) {
        @Override public String toString() { return label; }
    }
}
