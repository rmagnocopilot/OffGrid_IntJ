package com.rmagnocopilot.offgridintj.util;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertThrows;

class FilesUtilTest {
    @Test
    void bloqueiaZipSlip() throws Exception {
        Path directory = Files.createTempDirectory("offgrid-intj-zip");
        Path zip = directory.resolve("bad.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("../escape.txt"));
            out.write("x".getBytes());
            out.closeEntry();
        }
        assertThrows(IOException.class, () -> FilesUtil.extractZipSafely(zip, directory.resolve("out")));
    }
}
