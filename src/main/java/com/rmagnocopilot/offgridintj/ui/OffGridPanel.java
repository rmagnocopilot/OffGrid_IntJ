package com.rmagnocopilot.offgridintj.ui;

import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.Messages;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextArea;
import com.rmagnocopilot.offgridintj.agent.AgentBackupService;
import com.rmagnocopilot.offgridintj.agent.AgentRunner;
import com.rmagnocopilot.offgridintj.llm.LocalAssistant;
import com.rmagnocopilot.offgridintj.model.ManageModelsAction;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.List;

public final class OffGridPanel extends JPanel {
    private final Project project;
    private final JBTextArea transcript = new JBTextArea();
    private final JBTextArea input = new JBTextArea(5, 30);
    private final ComboBox<String> mode = new ComboBox<>(new String[]{"Chat — somente resposta", "Agente — altera arquivos"});
    private final JButton send = new JButton("Enviar");
    private final JButton manageModels = new JButton("Modelos");
    private final JButton undo = new JButton("Desfazer agente");
    private final JBLabel status = new JBLabel("Pronto");

    public OffGridPanel(Project project) {
        super(new BorderLayout(8, 8));
        this.project = project;
        setBorder(new EmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new BorderLayout(6, 0));
        top.add(mode, BorderLayout.CENTER);
        JPanel topButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        topButtons.add(manageModels);
        topButtons.add(undo);
        top.add(topButtons, BorderLayout.EAST);

        transcript.setEditable(false);
        transcript.setLineWrap(true);
        transcript.setWrapStyleWord(true);
        transcript.setText("OffGrid IntJ pronto. Selecione um modelo e envie uma solicitação.\n");
        transcript.setBackground(UIManager.getColor("Panel.background"));

        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        JBScrollPane inputScroll = new JBScrollPane(input);
        inputScroll.setPreferredSize(new Dimension(300, 110));

        JPanel bottom = new JPanel(new BorderLayout(6, 6));
        bottom.add(inputScroll, BorderLayout.CENTER);
        JPanel actions = new JPanel(new BorderLayout(6, 0));
        actions.add(status, BorderLayout.CENTER);
        actions.add(send, BorderLayout.EAST);
        bottom.add(actions, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);
        add(new JBScrollPane(transcript), BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        send.addActionListener(event -> submit());
        manageModels.addActionListener(event -> ManageModelsAction.chooseAndInstall(project));
        undo.addActionListener(event -> undoLast());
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
        if (agentMode) {
            int answer = Messages.showYesNoDialog(project,
                    "O agente poderá salvar alterações no projeto. Pastas protegidas continuarão somente leitura. Continuar?",
                    "Executar modo agente", Messages.getWarningIcon());
            if (answer != Messages.YES) return;
        }

        input.setText("");
        append("\nVocê: " + request + "\n");
        setBusy(true, agentMode ? "Preparando agente..." : "Carregando modelo...");

        ProgressManager.getInstance().run(new Task.Backgroundable(project,
                agentMode ? "OffGrid IntJ — Agente" : "OffGrid IntJ — Chat", true) {
            private String response;
            private List<String> changed = List.of();

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    if (agentMode) {
                        AgentRunner.Result result = LocalAssistant.agent(project, request, indicator, OffGridPanel.this::setStatusLater);
                        response = result.response();
                        changed = result.changedFiles();
                    } else {
                        response = LocalAssistant.chat(project, request, indicator);
                    }
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }

            @Override
            public void onSuccess() {
                append("\nOffGrid: " + (response == null ? "" : response) + "\n");
                if (!changed.isEmpty()) append("Arquivos alterados:\n- " + String.join("\n- ", changed) + "\n");
                setBusy(false, "Pronto");
            }

            @Override
            public void onThrowable(@NotNull Throwable error) {
                append("\nErro: " + rootMessage(error) + "\n");
                setBusy(false, "Falha");
            }

            @Override
            public void onCancel() {
                append("\nOperação cancelada.\n");
                setBusy(false, "Cancelado");
            }
        });
    }

    private void undoLast() {
        try {
            List<String> restored = AgentBackupService.getInstance(project).undoLatest();
            append("\nBackup restaurado:\n- " + String.join("\n- ", restored) + "\n");
        } catch (Exception e) {
            Messages.showErrorDialog(project, e.getMessage(), "Não foi possível desfazer");
        }
    }

    private void append(String text) {
        transcript.append(text);
        transcript.setCaretPosition(transcript.getDocument().getLength());
    }

    private void setBusy(boolean busy, String message) {
        send.setEnabled(!busy);
        manageModels.setEnabled(!busy);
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
}
