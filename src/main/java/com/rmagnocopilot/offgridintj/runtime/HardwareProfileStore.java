package com.rmagnocopilot.offgridintj.runtime;

import com.intellij.openapi.application.PathManager;
import com.rmagnocopilot.offgridintj.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class HardwareProfileStore {
    private static final Object LOCK = new Object();

    private HardwareProfileStore() {}

    public static HardwareProfilePlanner.SavedProfile get(Path model) {
        synchronized (LOCK) {
            Data data = read();
            Entry entry = data.profiles.get(key(model));
            return entry == null ? null : new HardwareProfilePlanner.SavedProfile(entry.backend, entry.gpuLayers);
        }
    }

    public static void save(Path model, String backend, String gpuLayers) {
        synchronized (LOCK) {
            Data data = read();
            Entry entry = new Entry();
            entry.backend = backend;
            entry.gpuLayers = gpuLayers;
            entry.updatedAt = java.time.Instant.now().toString();
            data.profiles.put(key(model), entry);
            write(data);
        }
    }

    public static void clear() throws IOException {
        synchronized (LOCK) {
            Files.deleteIfExists(path());
        }
    }

    private static String key(Path model) {
        String machine = System.getProperty("os.name", "") + "|" + System.getProperty("os.arch", "") + "|"
                + System.getenv().getOrDefault("COMPUTERNAME", System.getenv().getOrDefault("HOSTNAME", "unknown"));
        return Integer.toHexString(machine.hashCode()) + "|" + model.toAbsolutePath().normalize();
    }

    private static Data read() {
        Path path = path();
        if (!Files.isRegularFile(path)) return new Data();
        try {
            Data data = Json.GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), Data.class);
            if (data == null) return new Data();
            if (data.profiles == null) data.profiles = new HashMap<>();
            return data;
        } catch (Exception ignored) {
            return new Data();
        }
    }

    private static void write(Data data) {
        try {
            Files.createDirectories(path().getParent());
            Files.writeString(path(), Json.GSON.toJson(data), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // O perfil melhora a UX, mas não é requisito para carregar o modelo.
        }
    }

    private static Path path() {
        return Path.of(PathManager.getSystemPath(), "offgrid-intj", "hardware-profiles.json");
    }

    private static final class Data {
        Map<String, Entry> profiles = new HashMap<>();
    }

    private static final class Entry {
        String backend;
        String gpuLayers;
        String updatedAt;
    }
}
