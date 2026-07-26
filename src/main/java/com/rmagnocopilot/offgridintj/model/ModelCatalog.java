package com.rmagnocopilot.offgridintj.model;

import com.rmagnocopilot.offgridintj.util.Json;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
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
            return Json.GSON.fromJson(new InputStreamReader(input, StandardCharsets.UTF_8), ModelCatalog.class);
        }
    }
}
