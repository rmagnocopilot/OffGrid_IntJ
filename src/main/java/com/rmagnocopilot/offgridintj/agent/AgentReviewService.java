package com.rmagnocopilot.offgridintj.agent;

import com.intellij.diff.DiffContentFactory;
import com.intellij.diff.DiffManager;
import com.intellij.diff.contents.DiffContent;
import com.intellij.diff.requests.SimpleDiffRequest;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VirtualFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Service(Service.Level.PROJECT)
public final class AgentReviewService {
    private final Project project;
    private List<AgentTools.StagedFile> pending = List.of();
    private String summary = "Alterações do agente";

    public AgentReviewService(Project project) {
        this.project = project;
    }

    public static AgentReviewService getInstance(Project project) {
        return project.getService(AgentReviewService.class);
    }

    public synchronized void stage(String summary, List<AgentTools.StagedFile> files) {
        this.summary = summary == null || summary.isBlank() ? "Alterações do agente" : summary;
        this.pending = List.copyOf(files);
    }

    public synchronized boolean hasPending() { return !pending.isEmpty(); }

    public synchronized List<String> pendingFiles() {
        return pending.stream().map(AgentTools.StagedFile::relative).toList();
    }

    public synchronized void openDiff(String relative) throws IOException {
        AgentTools.StagedFile file = pending.stream().filter(item -> item.relative().equals(relative)).findFirst()
                .orElseThrow(() -> new IOException("Alteração pendente não encontrada: " + relative));
        DiffContent before = DiffContentFactory.getInstance().create(project, file.originalContent());
        DiffContent after = DiffContentFactory.getInstance().create(project, file.content());
        SimpleDiffRequest request = new SimpleDiffRequest(
                "OffGrid IntJ — " + file.relative(), before, after, "Original", "Proposto"
        );
        ApplicationManager.getApplication().invokeLater(() -> DiffManager.getInstance().showDiff(project, request));
    }

    public List<String> accept() throws IOException {
        List<AgentTools.StagedFile> files;
        String localSummary;
        synchronized (this) {
            if (pending.isEmpty()) throw new IOException("Nenhuma revisão pendente.");
            files = new ArrayList<>(pending);
            localSummary = summary;
        }
        Path root = projectRoot();
        if (ApplicationManager.getApplication().isDispatchThread()) {
            FileDocumentManager.getInstance().saveAllDocuments();
        } else {
            ApplicationManager.getApplication().invokeAndWait(() -> FileDocumentManager.getInstance().saveAllDocuments());
        }
        AgentBackupService.getInstance(project).create(root, localSummary, files);
        IOException[] failure = {null};
        WriteCommandAction.runWriteCommandAction(project, "OffGrid IntJ — Aceitar alterações", null, () -> {
            try {
                for (AgentTools.StagedFile file : files) {
                    Files.createDirectories(file.absolute().getParent());
                    Files.writeString(file.absolute(), file.content(), StandardCharsets.UTF_8);
                }
            } catch (IOException e) {
                failure[0] = e;
            }
        });
        if (failure[0] != null) throw failure[0];
        refresh(root);
        synchronized (this) { pending = List.of(); }
        return files.stream().map(AgentTools.StagedFile::relative).toList();
    }

    public synchronized List<String> reject() {
        List<String> result = pendingFiles();
        pending = List.of();
        return result;
    }

    public synchronized void clear() { pending = List.of(); }

    private Path projectRoot() throws IOException {
        if (project.getBasePath() == null) throw new IOException("Projeto sem pasta raiz.");
        return Path.of(project.getBasePath()).toAbsolutePath().normalize();
    }

    private static void refresh(Path root) {
        VirtualFile file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(root);
        if (file != null) VfsUtil.markDirtyAndRefresh(false, true, true, file);
    }
}
