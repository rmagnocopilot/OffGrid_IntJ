package com.rmagnocopilot.offgridintj.agent;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.PathManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VirtualFile;
import com.rmagnocopilot.offgridintj.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service(Service.Level.PROJECT)
public final class AgentBackupService {
    public record Entry(String relative, boolean existed, String backupName) {}
    public record Manifest(String projectRoot, String createdAt, String summary, List<Entry> files) {}

    private final Project project;

    public AgentBackupService(Project project) {
        this.project = project;
    }

    public static AgentBackupService getInstance(Project project) {
        return project.getService(AgentBackupService.class);
    }

    public Path create(Path root, String summary, List<AgentTools.StagedFile> files) throws IOException {
        Path directory = backupRoot(root).resolve(Instant.now().toString().replace(':', '-'));
        Files.createDirectories(directory);
        List<Entry> entries = new ArrayList<>();
        int index = 0;
        for (AgentTools.StagedFile staged : files) {
            String backupName = String.format("%03d.bak", index++);
            if (staged.existed()) {
                Files.writeString(directory.resolve(backupName), staged.originalContent(), StandardCharsets.UTF_8);
            }
            entries.add(new Entry(staged.relative(), staged.existed(), backupName));
        }
        Manifest manifest = new Manifest(root.toString(), Instant.now().toString(), summary, entries);
        Files.writeString(directory.resolve("manifest.json"), Json.GSON.toJson(manifest), StandardCharsets.UTF_8);
        Files.writeString(backupRoot(root).resolve("latest.txt"), directory.toString(), StandardCharsets.UTF_8);
        return directory;
    }

    public List<String> undoLatest() throws IOException {
        Path root = projectRoot();
        Path latestPointer = backupRoot(root).resolve("latest.txt");
        if (!Files.exists(latestPointer)) throw new IOException("Nenhum backup recente foi encontrado.");
        Path directory = Path.of(Files.readString(latestPointer, StandardCharsets.UTF_8).trim());
        Path manifestPath = directory.resolve("manifest.json");
        if (!Files.exists(manifestPath)) throw new IOException("Manifesto do backup não encontrado.");
        Manifest manifest = Json.GSON.fromJson(Files.readString(manifestPath, StandardCharsets.UTF_8), Manifest.class);
        ApplicationManager.getApplication().invokeAndWait(() -> FileDocumentManager.getInstance().saveAllDocuments());
        List<String> restored = new ArrayList<>();
        IOException[] failure = {null};
        WriteCommandAction.runWriteCommandAction(project, "OffGrid IntJ — Desfazer alterações", null, () -> {
            try {
                for (Entry entry : manifest.files()) {
                    Path target = PathPolicy.resolveWritable(root, entry.relative());
                    if (entry.existed()) {
                        Files.createDirectories(target.getParent());
                        Files.copy(directory.resolve(entry.backupName()), target,
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    } else {
                        Files.deleteIfExists(target);
                    }
                    restored.add(entry.relative());
                }
            } catch (IOException e) {
                failure[0] = e;
            }
        });
        if (failure[0] != null) throw failure[0];
        Files.deleteIfExists(latestPointer);
        refresh(root);
        return restored;
    }

    private Path backupRoot(Path root) throws IOException {
        String safe = Integer.toHexString(root.toAbsolutePath().normalize().toString().hashCode());
        Path result = Path.of(PathManager.getSystemPath(), "offgrid-intj", "backups", safe);
        Files.createDirectories(result);
        return result;
    }

    private Path projectRoot() throws IOException {
        String base = project.getBasePath();
        if (base == null) throw new IOException("Projeto sem pasta raiz.");
        return Path.of(base).toAbsolutePath().normalize();
    }

    private static void refresh(Path root) {
        VirtualFile vf = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(root);
        if (vf != null) VfsUtil.markDirtyAndRefresh(false, true, true, vf);
    }
}
