package com.rmagnocopilot.offgridintj.agent;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PathPolicyTest {
    @Test
    void normalizaCaminhosRelativos() {
        assertEquals("src/main/App.java", PathPolicy.normalizeRelative("src\\main\\App.java"));
    }

    @Test
    void bloqueiaCaminhosExternosEAbsolutos() {
        assertThrows(IllegalArgumentException.class, () -> PathPolicy.normalizeRelative("../segredo.txt"));
        assertThrows(IllegalArgumentException.class, () -> PathPolicy.normalizeRelative("C:\\segredo.txt"));
        assertThrows(IllegalArgumentException.class, () -> PathPolicy.normalizeRelative("/etc/passwd"));
    }

    @Test
    void pastasProtegidasSaoSomenteLeitura() {
        assertTrue(PathPolicy.isWriteProtected("node_modules/@angular/core/index.d.ts"));
        assertTrue(PathPolicy.isWriteProtected(".git/config"));
        assertTrue(PathPolicy.isWriteProtected("target/classes/App.class"));
        assertTrue(PathPolicy.isWriteProtected("build/generated/test.java"));
        assertFalse(PathPolicy.isWriteProtected("src/main/java/App.java"));
    }

    @Test
    void resolveSomenteDentroDaRaiz() throws Exception {
        Path root = Files.createTempDirectory("offgrid-intj-policy");
        try {
            assertEquals(root.resolve("src/App.java"), PathPolicy.resolveInside(root, "src/App.java"));
            assertThrows(Exception.class, () -> PathPolicy.resolveWritable(root, "node_modules/lib/index.js"));
        } finally {
            try (var walk = Files.walk(root)) {
                for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
}
