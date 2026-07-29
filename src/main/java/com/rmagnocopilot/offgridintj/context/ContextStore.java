package com.rmagnocopilot.offgridintj.context;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.components.StoragePathMacros;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service(Service.Level.PROJECT)
@State(name = "OffGridIntJContext", storages = @Storage(StoragePathMacros.WORKSPACE_FILE))
public final class ContextStore implements PersistentStateComponent<ContextStore.Data> {
    private static final Set<String> SOURCE_EXTENSIONS = Set.of(
            "java", "kt", "kts", "xml", "properties", "yml", "yaml", "json", "js", "jsx", "ts", "tsx",
            "html", "css", "scss", "md", "sql", "gradle", "groovy", "vue", "svelte", "txt"
    );

    public static final class Data {
        public String pinnedFile = "";
        public List<String> extraPaths = new ArrayList<>();
        public String selectionLabel = "";
        public String selectionText = "";
    }

    private final Project project;
    private Data data = new Data();

    public ContextStore(Project project) { this.project = project; }

    public static ContextStore getInstance(Project project) { return project.getService(ContextStore.class); }

    @Override public @Nullable Data getState() { return data; }
    @Override public void loadState(@NotNull Data state) {
        data = state;
        normalize();
    }

    public synchronized Data data() { normalize(); return data; }

    public synchronized boolean pinCurrentFile() {
        VirtualFile file = currentFile();
        if (file == null) return false;
        data.pinnedFile = file.getPath();
        return true;
    }

    public synchronized void unpin() { data.pinnedFile = ""; }

    public synchronized boolean addCurrentFile() {
        VirtualFile file = currentFile();
        if (file == null) return false;
        addPath(file.getPath());
        return true;
    }

    public synchronized boolean addCurrentSelection() {
        Editor editor = FileEditorManager.getInstance(project).getSelectedTextEditor();
        if (editor == null) return false;
        String selected = editor.getSelectionModel().getSelectedText();
        if (selected == null || selected.isBlank()) return false;
        VirtualFile file = FileDocumentManager.getInstance().getFile(editor.getDocument());
        data.selectionLabel = file == null ? "seleção atual" : file.getPath() + " (seleção)";
        data.selectionText = selected.length() > 20_000 ? selected.substring(0, 20_000) : selected;
        return true;
    }

    public synchronized void addPath(String value) {
        if (value == null || value.isBlank()) return;
        Path path;
        try { path = Path.of(value).toAbsolutePath().normalize(); }
        catch (Exception ignored) { return; }
        if (!data.extraPaths.contains(path.toString())) data.extraPaths.add(path.toString());
    }

    public synchronized void removePath(String value) { data.extraPaths.remove(value); }

    public synchronized void clearExtras() {
        data.extraPaths.clear();
        data.selectionLabel = "";
        data.selectionText = "";
    }

    public synchronized String summary() {
        List<String> items = new ArrayList<>();
        if (!data.pinnedFile.isBlank()) items.add("Fixado: " + shortName(data.pinnedFile));
        if (!data.extraPaths.isEmpty()) items.add("Adicionais: " + data.extraPaths.size());
        if (!data.selectionText.isBlank()) items.add("Seleção");
        if (items.isEmpty()) {
            VirtualFile current = currentFile();
            return current == null ? "Contexto: nenhum" : "Contexto: " + current.getName() + " (automático)";
        }
        return "Contexto: " + String.join(" • ", items);
    }

    public synchronized String build(int maxChars) {
        normalize();
        if (!OffGridSettingsState.getInstance().data().includeProjectContext) return "";
        int limit = Math.max(1_000, maxChars);
        StringBuilder result = new StringBuilder();
        LinkedHashSet<Path> paths = new LinkedHashSet<>();
        if (!data.pinnedFile.isBlank()) addExisting(paths, data.pinnedFile);
        for (String extra : data.extraPaths) addExisting(paths, extra);
        VirtualFile current = currentFile();
        if (current != null) addExisting(paths, current.getPath());

        for (Path path : paths) {
            if (result.length() >= limit) break;
            if (Files.isDirectory(path)) appendFolder(result, path, limit);
            else appendFile(result, path, limit);
        }
        if (!data.selectionText.isBlank() && result.length() < limit) {
            appendBlock(result, data.selectionLabel, data.selectionText, limit);
        }
        if (result.length() >= limit) result.append("\n...[contexto truncado]");
        return result.toString();
    }

    private void appendFolder(StringBuilder target, Path folder, int limit) {
        try (var walk = Files.walk(folder, 4)) {
            for (Path file : walk.filter(Files::isRegularFile).filter(ContextStore::isSource).limit(30).toList()) {
                if (target.length() >= limit) break;
                appendFile(target, file, limit);
            }
        } catch (IOException ignored) {
            // Contexto opcional.
        }
    }

    private void appendFile(StringBuilder target, Path path, int limit) {
        try {
            if (!Files.isRegularFile(path) || Files.size(path) > 1_048_576 || !isSource(path)) return;
            String content = Files.readString(path, StandardCharsets.UTF_8);
            appendBlock(target, path.toString(), content, limit);
        } catch (Exception ignored) {
            // Arquivo ilegível é ignorado.
        }
    }

    private static void appendBlock(StringBuilder target, String label, String content, int limit) {
        if (target.length() >= limit) return;
        int remaining = limit - target.length();
        String value = content == null ? "" : content;
        if (value.length() > remaining - 100) value = value.substring(0, Math.max(0, remaining - 100));
        target.append("\nArquivo/contexto: ").append(label).append("\n```\n").append(value).append("\n```\n");
    }

    private VirtualFile currentFile() {
        Editor editor = FileEditorManager.getInstance(project).getSelectedTextEditor();
        return editor == null ? null : FileDocumentManager.getInstance().getFile(editor.getDocument());
    }

    private static void addExisting(Set<Path> paths, String value) {
        try {
            Path path = Path.of(value).toAbsolutePath().normalize();
            if (Files.exists(path)) paths.add(path);
        } catch (Exception ignored) {}
    }

    private static boolean isSource(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot < 0) return name.equalsIgnoreCase("pom.xml") || name.equalsIgnoreCase("gradle.properties");
        return SOURCE_EXTENSIONS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    private static String shortName(String path) {
        try { return Path.of(path).getFileName().toString(); }
        catch (Exception ignored) { return path; }
    }

    private void normalize() {
        if (data == null) data = new Data();
        if (data.pinnedFile == null) data.pinnedFile = "";
        if (data.extraPaths == null) data.extraPaths = new ArrayList<>();
        if (data.selectionLabel == null) data.selectionLabel = "";
        if (data.selectionText == null) data.selectionText = "";
    }
}
