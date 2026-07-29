package com.rmagnocopilot.offgridintj.model;

import com.rmagnocopilot.offgridintj.util.Json;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

public final class ModelCatalog {
    public int schemaVersion;
    public String releaseBaseUrl;
    public List<ModelDescriptor> models;

    public static final class ModelDescriptor {
        public String id;
        public String displayName;
        public String fileName;
        public String description;
        public String approxSize;
        public String sha256;
        public List<String> parts;
        public boolean commercialUse;

        @Override
        public String toString() {
            return displayName + " (" + approxSize + ")";
        }
    }

    public static ModelCatalog load() throws IOException {
        try (var input = ModelCatalog.class.getResourceAsStream("/models/manifest.json")) {
            if (input == null) throw new IOException("models/manifest.json não encontrado no plugin.");
            ModelCatalog catalog = Json.GSON.fromJson(new InputStreamReader(input, StandardCharsets.UTF_8), ModelCatalog.class);
            if (catalog == null || catalog.models == null) throw new IOException("Catálogo de modelos inválido.");
            return catalog;
        }
    }

    public ModelDescriptor findByPath(String path) {
        if (path == null || path.isBlank()) return null;
        String fileName;
        try { fileName = Path.of(path).getFileName().toString(); }
        catch (Exception ignored) { return null; }
        return models.stream().filter(item -> item.fileName.equalsIgnoreCase(fileName)).findFirst().orElse(null);
    }
}
