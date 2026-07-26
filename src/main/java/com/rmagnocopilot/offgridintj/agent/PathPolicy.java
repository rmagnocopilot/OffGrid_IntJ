package com.rmagnocopilot.offgridintj.agent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

public final class PathPolicy {
    private static final Set<String> WRITE_PROTECTED = Set.of(
            ".git", ".idea", "node_modules", "target", "build", "out", ".gradle"
    );

    private PathPolicy() {}

    public static String normalizeRelative(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Caminho vazio.");
        String normalized = value.replace('\\', '/');
        if (normalized.matches("^[A-Za-z]:.*") || normalized.startsWith("/")) {
            throw new IllegalArgumentException("Caminhos absolutos não são permitidos.");
        }
        Path path = Path.of(normalized).normalize();
        if (path.startsWith("..")) throw new IllegalArgumentException("Caminho fora do projeto.");
        String result = path.toString().replace('\\', '/');
        if (result.isBlank() || ".".equals(result)) throw new IllegalArgumentException("Caminho inválido.");
        return result;
    }

    public static boolean isWriteProtected(String relative) {
        String normalized = normalizeRelative(relative).toLowerCase(Locale.ROOT);
        for (String segment : normalized.split("/")) {
            if (WRITE_PROTECTED.contains(segment)) return true;
        }
        return false;
    }

    public static Path resolveInside(Path root, String relative) throws IOException {
        Path normalizedRoot = root.toAbsolutePath().normalize();
        Path target = normalizedRoot.resolve(normalizeRelative(relative)).normalize();
        if (!target.startsWith(normalizedRoot)) throw new IOException("Caminho fora do projeto.");

        Path cursor = target;
        while (cursor != null && cursor.startsWith(normalizedRoot)) {
            if (Files.exists(cursor, LinkOption.NOFOLLOW_LINKS) && Files.isSymbolicLink(cursor)) {
                Path real = cursor.toRealPath();
                if (!real.startsWith(normalizedRoot.toRealPath())) {
                    throw new IOException("Link simbólico aponta para fora do projeto.");
                }
            }
            if (cursor.equals(normalizedRoot)) break;
            cursor = cursor.getParent();
        }
        return target;
    }

    public static Path resolveWritable(Path root, String relative) throws IOException {
        String normalized = normalizeRelative(relative);
        if (isWriteProtected(normalized)) {
            throw new IOException("Pasta somente leitura: " + normalized);
        }
        return resolveInside(root, normalized);
    }
}
