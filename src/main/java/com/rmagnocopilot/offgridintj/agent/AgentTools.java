package com.rmagnocopilot.offgridintj.agent;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.OrderEnumerator;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VirtualFile;
import com.rmagnocopilot.offgridintj.settings.OffGridSettingsState;
import com.rmagnocopilot.offgridintj.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

public final class AgentTools {
    private static final int MAX_FILE_BYTES = 1_048_576;
    private static final int MAX_SEARCH_FILES = 5000;
    private static final Set<String> SOURCE_EXTENSIONS = Set.of(
            "java", "kt", "kts", "xml", "properties", "yml", "yaml", "json", "jsonc",
            "js", "cjs", "mjs", "jsx", "ts", "tsx", "html", "css", "scss", "md",
            "sql", "gradle", "groovy", "vue", "svelte", "txt"
    );
    private static final Set<String> SEARCH_EXCLUDED = Set.of(
            ".git", ".idea", "node_modules", "target", "build", "out", ".gradle", "dist", "coverage"
    );

    public record StagedFile(String relative, Path absolute, String originalContent, String content, boolean existed) {}

    private final Project project;
    private final Path root;
    private final Consumer<String> activity;
    private final Map<String, StagedFile> staged = new HashMap<>();
    private List<String> lastApplied = List.of();
    private List<String> pendingReview = List.of();

    public AgentTools(Project project, Consumer<String> activity) throws IOException {
        this.project = project;
        this.activity = activity == null ? ignored -> {} : activity;
        String base = project.getBasePath();
        if (base == null) throw new IOException("Abra um projeto antes de usar o modo agente.");
        this.root = Path.of(base).toAbsolutePath().normalize();
    }

    public JsonArray definitions() {
        JsonArray tools = new JsonArray();
        tools.add(tool("list_files", "Lista arquivos do projeto por trecho do caminho.", objectSchema(
                property("query", "string", "Trecho opcional do caminho"),
                property("limit", "integer", "Máximo de resultados, até 200")
        )));
        tools.add(tool("search_workspace", "Pesquisa texto nos fontes do projeto; ignora node_modules e pastas geradas.", objectSchema(
                requiredProperty("query", "string", "Texto a pesquisar"),
                property("limit", "integer", "Máximo de ocorrências, até 40")
        )));
        tools.add(tool("search_node_modules", "Pesquisa em node_modules somente para consulta; nunca modifica dependências.", objectSchema(
                requiredProperty("query", "string", "Texto a pesquisar"),
                property("packageName", "string", "Pacote opcional, como @angular/core"),
                property("limit", "integer", "Máximo de ocorrências, até 30")
        )));
        tools.add(tool("search_project_libraries", "Pesquisa fontes anexados de bibliotecas Maven/Gradle somente para consulta.", objectSchema(
                requiredProperty("query", "string", "Texto a pesquisar"),
                property("limit", "integer", "Máximo de ocorrências, até 30")
        )));
        tools.add(tool("read_file", "Lê linhas de um arquivo do projeto, inclusive node_modules em modo somente leitura.", objectSchema(
                requiredProperty("path", "string", "Caminho relativo ao projeto"),
                property("startLine", "integer", "Primeira linha, iniciando em 1"),
                property("endLine", "integer", "Última linha, no máximo 240 linhas por chamada")
        )));
        tools.add(tool("stage_replace", "Prepara uma substituição exata em arquivo gravável.", objectSchema(
                requiredProperty("path", "string", "Caminho relativo"),
                requiredProperty("oldText", "string", "Texto exato existente"),
                requiredProperty("newText", "string", "Novo texto"),
                property("replaceAll", "boolean", "Substituir todas as ocorrências")
        )));
        tools.add(tool("stage_file", "Prepara o conteúdo completo de um arquivo novo ou existente.", objectSchema(
                requiredProperty("path", "string", "Caminho relativo"),
                requiredProperty("content", "string", "Conteúdo completo")
        )));
        String approvalMode = OffGridSettingsState.getInstance().data().agentApprovalMode;
        String applyDescription = "ask".equals(approvalMode)
                ? "Finaliza a proposta e envia os arquivos para revisão visual; não salva antes da aprovação."
                : "readOnly".equals(approvalMode)
                ? "Não disponível no modo somente leitura."
                : "Aplica as alterações preparadas, salva backup e atualiza o projeto.";
        tools.add(tool("apply_changes", applyDescription, objectSchema(
                requiredProperty("summary", "string", "Resumo curto do que foi alterado")
        )));
        return tools;
    }

    public String execute(String name, JsonObject args) {
        try {
            return switch (name) {
                case "list_files" -> listFiles(str(args, "query", ""), integer(args, "limit", 120));
                case "search_workspace" -> searchWorkspace(str(args, "query", ""), integer(args, "limit", 20));
                case "search_node_modules" -> searchNodeModules(str(args, "query", ""), str(args, "packageName", ""), integer(args, "limit", 15));
                case "search_project_libraries" -> searchProjectLibraries(str(args, "query", ""), integer(args, "limit", 15));
                case "read_file" -> readFile(str(args, "path", ""), integer(args, "startLine", 1), integer(args, "endLine", 120));
                case "stage_replace" -> stageReplace(str(args, "path", ""), str(args, "oldText", ""), str(args, "newText", ""), bool(args, "replaceAll", false));
                case "stage_file" -> stageFile(str(args, "path", ""), str(args, "content", ""));
                case "apply_changes" -> applyChanges(str(args, "summary", "Alterações do agente"));
                default -> result(Map.of("error", "Ferramenta desconhecida: " + name));
            };
        } catch (Exception e) {
            return result(Map.of("error", e.getMessage() == null ? e.toString() : e.getMessage()));
        }
    }

    public List<String> lastApplied() {
        return lastApplied;
    }

    public List<String> pendingReview() {
        return pendingReview;
    }

    private String listFiles(String query, int requestedLimit) throws IOException {
        int limit = Math.max(1, Math.min(200, requestedLimit));
        String needle = query.toLowerCase(Locale.ROOT);
        activity.accept("Listando arquivos do projeto");
        List<String> files = new ArrayList<>();
        walkWorkspace(path -> {
            String relative = rel(path);
            if (!needle.isBlank() && !relative.toLowerCase(Locale.ROOT).contains(needle)) return false;
            files.add(relative);
            return files.size() >= limit;
        });
        files.sort(String::compareToIgnoreCase);
        return result(Map.of("count", files.size(), "files", files));
    }

    private String searchWorkspace(String query, int requestedLimit) throws IOException {
        if (query.isBlank()) throw new IOException("query não pode ser vazio.");
        activity.accept("Pesquisando no projeto: " + query);
        int limit = Math.max(1, Math.min(40, requestedLimit));
        List<Map<String, Object>> matches = new ArrayList<>();
        int[] seen = {0};
        walkWorkspace(path -> {
            if (++seen[0] > MAX_SEARCH_FILES || matches.size() >= limit) return true;
            if (!isSource(path) || tooLarge(path)) return false;
            searchText(path, rel(path), query, matches, limit, false);
            return matches.size() >= limit;
        });
        return result(Map.of("query", query, "count", matches.size(), "matches", matches));
    }

    private String searchNodeModules(String query, String packageName, int requestedLimit) throws IOException {
        if (query.isBlank()) throw new IOException("query não pode ser vazio.");
        Path nodeModules = root.resolve("node_modules");
        if (!Files.isDirectory(nodeModules)) return result(Map.of("query", query, "count", 0, "readOnly", true, "message", "node_modules não encontrado."));
        Path searchRoot = nodeModules;
        if (!packageName.isBlank()) {
            String safe = packageName.replace('\\', '/');
            if (safe.contains("..") || safe.startsWith("/")) throw new IOException("packageName inválido.");
            searchRoot = nodeModules.resolve(safe).normalize();
            if (!searchRoot.startsWith(nodeModules) || !Files.exists(searchRoot)) throw new IOException("Pacote não encontrado: " + packageName);
        }
        activity.accept("Consultando node_modules (somente leitura)");
        int limit = Math.max(1, Math.min(30, requestedLimit));
        List<Map<String, Object>> matches = new ArrayList<>();
        int seen = 0;
        try (Stream<Path> stream = Files.walk(searchRoot)) {
            var iterator = stream.filter(Files::isRegularFile).iterator();
            while (iterator.hasNext() && seen < 3500 && matches.size() < limit) {
                Path path = iterator.next();
                seen++;
                if (!isSource(path) || tooLarge(path)) continue;
                searchText(path, rel(path), query, matches, limit, true);
            }
        }
        return result(Map.of("query", query, "count", matches.size(), "matches", matches, "readOnly", true));
    }

    private String searchProjectLibraries(String query, int requestedLimit) throws IOException {
        if (query.isBlank()) throw new IOException("query não pode ser vazio.");
        activity.accept("Consultando fontes de bibliotecas Maven/Gradle (somente leitura)");
        int limit = Math.max(1, Math.min(30, requestedLimit));
        List<Map<String, Object>> matches = new ArrayList<>();
        VirtualFile[] roots = OrderEnumerator.orderEntries(project).librariesOnly().sources().getRoots();
        int[] visited = {0};
        for (VirtualFile libraryRoot : roots) {
            if (matches.size() >= limit || visited[0] >= 2500) break;
            visitVirtual(libraryRoot, query.toLowerCase(Locale.ROOT), matches, limit, visited);
        }
        return result(Map.of("query", query, "count", matches.size(), "matches", matches, "readOnly", true));
    }

    private void visitVirtual(VirtualFile file, String needle, List<Map<String, Object>> matches, int limit, int[] visited) {
        if (matches.size() >= limit || visited[0]++ >= 2500) return;
        if (file.isDirectory()) {
            for (VirtualFile child : file.getChildren()) visitVirtual(child, needle, matches, limit, visited);
            return;
        }
        if (file.getLength() > 600_000 || !isSourceName(file.getName())) return;
        try {
            String text = new String(file.contentsToByteArray(), StandardCharsets.UTF_8);
            String[] lines = text.split("\\R", -1);
            for (int i = 0; i < lines.length && matches.size() < limit; i++) {
                if (lines[i].toLowerCase(Locale.ROOT).contains(needle)) {
                    matches.add(Map.of("file", file.getUrl(), "line", i + 1, "excerpt", trim(lines[i], 240), "readOnly", true));
                }
            }
        } catch (Exception ignored) {
            // Biblioteca sem fonte legível.
        }
    }

    private String readFile(String relative, int startLine, int endLine) throws IOException {
        Path target = PathPolicy.resolveInside(root, relative);
        if (!Files.isRegularFile(target)) throw new IOException("Arquivo não encontrado: " + relative);
        if (tooLarge(target)) throw new IOException("Arquivo maior que 1 MB.");
        String content = currentContent(PathPolicy.normalizeRelative(relative), target);
        if (content.indexOf('\0') >= 0) throw new IOException("Arquivo binário não suportado.");
        String[] lines = content.split("\\R", -1);
        int from = Math.max(1, startLine);
        int to = Math.min(lines.length, Math.max(from, Math.min(endLine, from + 239)));
        StringBuilder excerpt = new StringBuilder();
        for (int i = from - 1; i < to; i++) excerpt.append(i + 1).append(": ").append(lines[i]).append('\n');
        return result(Map.of(
                "path", PathPolicy.normalizeRelative(relative),
                "readOnly", PathPolicy.isWriteProtected(relative),
                "totalLines", lines.length,
                "startLine", from,
                "endLine", to,
                "content", excerpt.toString()
        ));
    }

    private String stageReplace(String relative, String oldText, String newText, boolean replaceAll) throws IOException {
        if ("readOnly".equals(OffGridSettingsState.getInstance().data().agentApprovalMode)) {
            throw new IOException("O agente está em modo somente leitura. Altere a aprovação nas configurações para preparar arquivos.");
        }
        if (oldText.isEmpty()) throw new IOException("oldText não pode ser vazio.");
        Path target = PathPolicy.resolveWritable(root, relative);
        String normalized = PathPolicy.normalizeRelative(relative);
        StagedFile previous = staged.get(normalized);
        boolean existed = Files.exists(target);
        String original = previous != null ? previous.originalContent() : existed ? Files.readString(target, StandardCharsets.UTF_8) : "";
        String current = previous != null ? previous.content() : original;
        int occurrences = countOccurrences(current, oldText);
        if (occurrences == 0) throw new IOException("oldText não encontrado exatamente em " + normalized);
        if (!replaceAll && occurrences > 1) throw new IOException("oldText aparece " + occurrences + " vezes; torne-o mais específico.");
        String updated = replaceAll ? current.replace(oldText, newText) : replaceFirstLiteral(current, oldText, newText);
        staged.put(normalized, new StagedFile(normalized, target, original, updated, existed));
        activity.accept("Alteração preparada: " + normalized);
        return result(Map.of("staged", true, "path", normalized, "occurrences", replaceAll ? occurrences : 1, "stagedFiles", staged.keySet()));
    }

    private String stageFile(String relative, String content) throws IOException {
        if ("readOnly".equals(OffGridSettingsState.getInstance().data().agentApprovalMode)) {
            throw new IOException("O agente está em modo somente leitura. Altere a aprovação nas configurações para preparar arquivos.");
        }
        if (content.getBytes(StandardCharsets.UTF_8).length > MAX_FILE_BYTES) throw new IOException("Conteúdo maior que 1 MB.");
        Path target = PathPolicy.resolveWritable(root, relative);
        String normalized = PathPolicy.normalizeRelative(relative);
        StagedFile previous = staged.get(normalized);
        boolean existed = Files.exists(target);
        String original = previous != null ? previous.originalContent() : existed ? Files.readString(target, StandardCharsets.UTF_8) : "";
        staged.put(normalized, new StagedFile(normalized, target, original, content, existed));
        activity.accept("Arquivo preparado: " + normalized);
        return result(Map.of("staged", true, "path", normalized, "bytes", content.getBytes(StandardCharsets.UTF_8).length, "stagedFiles", staged.keySet()));
    }

    private String applyChanges(String summary) throws IOException {
        if (staged.isEmpty()) throw new IOException("Nenhuma alteração foi preparada.");
        String approvalMode = OffGridSettingsState.getInstance().data().agentApprovalMode;
        if ("readOnly".equals(approvalMode)) throw new IOException("O agente está em modo somente leitura.");
        List<StagedFile> files = staged.values().stream().sorted(Comparator.comparing(StagedFile::relative)).toList();
        AgentReviewService review = AgentReviewService.getInstance(project);
        review.stage(summary, files);
        pendingReview = files.stream().map(StagedFile::relative).toList();
        staged.clear();
        if ("full".equals(approvalMode)) {
            lastApplied = review.accept();
            pendingReview = List.of();
            activity.accept(lastApplied.size() + " arquivo(s) alterado(s) automaticamente");
            return result(Map.of("applied", true, "summary", summary, "files", lastApplied, "protectedDirectoriesModified", false));
        }
        activity.accept(pendingReview.size() + " arquivo(s) aguardando revisão");
        return result(Map.of(
                "applied", false,
                "reviewRequired", true,
                "summary", summary,
                "files", pendingReview,
                "message", "Alterações preparadas. O usuário deve revisar, aceitar ou rejeitar no painel."
        ));
    }

    private void refresh() {
        VirtualFile vf = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(root);
        if (vf != null) VfsUtil.markDirtyAndRefresh(false, true, true, vf);
    }

    private String currentContent(String normalized, Path target) throws IOException {
        StagedFile current = staged.get(normalized);
        return current != null ? current.content() : Files.readString(target, StandardCharsets.UTF_8);
    }


    @FunctionalInterface
    private interface WorkspaceVisitor {
        /** Retorna true para interromper a travessia. */
        boolean visit(Path path) throws IOException;
    }

    private void walkWorkspace(WorkspaceVisitor visitor) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (!dir.equals(root) && isExcludedForWorkspace(rel(dir))) return FileVisitResult.SKIP_SUBTREE;
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (!attrs.isRegularFile()) return FileVisitResult.CONTINUE;
                return visitor.visit(file) ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
            }
        });
    }

    private void searchText(Path path, String relative, String query, List<Map<String, Object>> matches, int limit, boolean readOnly) {
        try {
            String text = Files.readString(path, StandardCharsets.UTF_8);
            if (text.indexOf('\0') >= 0) return;
            String needle = query.toLowerCase(Locale.ROOT);
            String[] lines = text.split("\\R", -1);
            for (int i = 0; i < lines.length && matches.size() < limit; i++) {
                if (lines[i].toLowerCase(Locale.ROOT).contains(needle)) {
                    matches.add(Map.of("file", relative, "line", i + 1, "excerpt", trim(lines[i], 240), "readOnly", readOnly));
                }
            }
        } catch (Exception ignored) {
            // Arquivo ilegível é ignorado.
        }
    }

    private boolean isExcludedForWorkspace(String relative) {
        String[] parts = relative.toLowerCase(Locale.ROOT).split("/");
        for (String part : parts) if (SEARCH_EXCLUDED.contains(part)) return true;
        return false;
    }

    private static boolean isSource(Path path) { return isSourceName(path.getFileName().toString()); }
    private static boolean isSourceName(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0) return name.equalsIgnoreCase("gradle.properties") || name.equalsIgnoreCase("pom.xml");
        return SOURCE_EXTENSIONS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }
    private static boolean tooLarge(Path path) {
        try { return Files.size(path) > MAX_FILE_BYTES; } catch (IOException e) { return true; }
    }
    private String rel(Path path) { return root.relativize(path.toAbsolutePath().normalize()).toString().replace('\\', '/'); }
    private static String trim(String value, int max) { String t = value.trim(); return t.length() <= max ? t : t.substring(0, max); }
    private static int countOccurrences(String text, String needle) { int count = 0, index = 0; while ((index = text.indexOf(needle, index)) >= 0) { count++; index += needle.length(); } return count; }
    private static String replaceFirstLiteral(String text, String oldText, String newText) { int i = text.indexOf(oldText); return text.substring(0, i) + newText + text.substring(i + oldText.length()); }
    private static String result(Object value) { return Json.GSON.toJson(value); }
    private static String str(JsonObject object, String key, String fallback) { return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : fallback; }
    private static int integer(JsonObject object, String key, int fallback) { try { return object.has(key) ? object.get(key).getAsInt() : fallback; } catch (Exception e) { return fallback; } }
    private static boolean bool(JsonObject object, String key, boolean fallback) { try { return object.has(key) ? object.get(key).getAsBoolean() : fallback; } catch (Exception e) { return fallback; } }

    private static JsonObject tool(String name, String description, JsonObject parameters) {
        JsonObject function = new JsonObject();
        function.addProperty("name", name);
        function.addProperty("description", description);
        function.add("parameters", parameters);
        JsonObject tool = new JsonObject();
        tool.addProperty("type", "function");
        tool.add("function", function);
        return tool;
    }

    private static JsonObject objectSchema(JsonObject... propertyDefinitions) {
        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");
        JsonObject properties = new JsonObject();
        JsonArray required = new JsonArray();
        for (JsonObject definition : propertyDefinitions) {
            String name = definition.remove("__name").getAsString();
            boolean isRequired = definition.remove("__required").getAsBoolean();
            properties.add(name, definition);
            if (isRequired) required.add(name);
        }
        schema.add("properties", properties);
        schema.add("required", required);
        schema.addProperty("additionalProperties", false);
        return schema;
    }

    private static JsonObject property(String name, String type, String description) { return property0(name, type, description, false); }
    private static JsonObject requiredProperty(String name, String type, String description) { return property0(name, type, description, true); }
    private static JsonObject property0(String name, String type, String description, boolean required) {
        JsonObject result = new JsonObject();
        result.addProperty("__name", name);
        result.addProperty("__required", required);
        result.addProperty("type", type);
        result.addProperty("description", description);
        return result;
    }
}
