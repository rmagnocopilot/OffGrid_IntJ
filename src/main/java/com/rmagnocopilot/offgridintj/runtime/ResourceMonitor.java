package com.rmagnocopilot.offgridintj.runtime;

import com.sun.management.OperatingSystemMXBean;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public final class ResourceMonitor {
    public record Gpu(String name, long totalBytes, long usedBytes, long freeBytes, boolean precise) {}

    public record Snapshot(
            String operatingSystem,
            boolean windows,
            long totalRamBytes,
            long freeRamBytes,
            long engineWorkingSetBytes,
            long enginePid,
            List<Gpu> gpus,
            String note
    ) {
        public long usedRamBytes() {
            return totalRamBytes > 0 && freeRamBytes >= 0 ? Math.max(0, totalRamBytes - freeRamBytes) : -1;
        }

        public Gpu bestGpu() {
            return gpus == null || gpus.isEmpty() ? null : gpus.stream()
                    .max(java.util.Comparator.comparingLong(Gpu::freeBytes)).orElse(gpus.get(0));
        }
    }

    private ResourceMonitor() {}

    public static Snapshot capture(long enginePid) {
        String os = System.getProperty("os.name", "desconhecido");
        boolean windows = os.toLowerCase(Locale.ROOT).contains("win");
        long total = -1;
        long free = -1;
        try {
            java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof OperatingSystemMXBean extended) {
                total = extended.getTotalMemorySize();
                free = extended.getFreeMemorySize();
            }
        } catch (Throwable ignored) {
            // Diagnóstico é opcional; nunca deve impedir o plugin de iniciar.
        }

        long workingSet = enginePid > 0 ? processWorkingSet(enginePid, windows) : -1;
        List<Gpu> gpus = new ArrayList<>();
        String note;
        if (windows) {
            gpus.addAll(readNvidiaSmi());
            if (gpus.isEmpty()) gpus.addAll(readWindowsAdapters());
            note = gpus.stream().anyMatch(Gpu::precise)
                    ? "VRAM consultada pelo driver NVIDIA."
                    : "VRAM livre precisa indisponível; o Windows informou apenas os adaptadores.";
        } else {
            // nvidia-smi também pode existir no Linux, porém o perfil automático desta versão é Windows-first.
            gpus.addAll(readNvidiaSmi());
            note = "Diagnóstico genérico ativo. O autoajuste avançado de GPU desta versão é exclusivo do Windows.";
        }
        return new Snapshot(os, windows, total, free, workingSet, enginePid, List.copyOf(gpus), note);
    }

    private static long processWorkingSet(long pid, boolean windows) {
        if (windows) {
            String output = run(List.of(
                    "powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                    "$p=Get-Process -Id " + pid + " -ErrorAction Stop; [Console]::Write($p.WorkingSet64)"
            ), Duration.ofSeconds(5));
            return parseLong(output);
        }
        Path status = Path.of("/proc", Long.toString(pid), "status");
        if (Files.isRegularFile(status)) {
            try {
                for (String line : Files.readAllLines(status, StandardCharsets.UTF_8)) {
                    if (line.startsWith("VmRSS:")) {
                        String digits = line.replaceAll("[^0-9]", "");
                        return digits.isBlank() ? -1 : Long.parseLong(digits) * 1024L;
                    }
                }
            } catch (Exception ignored) {
                // opcional
            }
        }
        return -1;
    }

    private static List<Gpu> readNvidiaSmi() {
        String output = run(List.of(
                "nvidia-smi",
                "--query-gpu=name,memory.total,memory.used,memory.free",
                "--format=csv,noheader,nounits"
        ), Duration.ofSeconds(5));
        if (output.isBlank()) return List.of();
        List<Gpu> result = new ArrayList<>();
        for (String line : output.split("\\R")) {
            String[] parts = line.split(",");
            if (parts.length < 4) continue;
            try {
                long total = Long.parseLong(parts[1].trim()) * 1024L * 1024L;
                long used = Long.parseLong(parts[2].trim()) * 1024L * 1024L;
                long free = Long.parseLong(parts[3].trim()) * 1024L * 1024L;
                result.add(new Gpu(parts[0].trim(), total, used, free, true));
            } catch (NumberFormatException ignored) {
                // Linha não reconhecida.
            }
        }
        return result;
    }

    private static List<Gpu> readWindowsAdapters() {
        String script = "Get-CimInstance Win32_VideoController | ForEach-Object { "
                + "$n=$_.Name -replace '\\|','/'; $r=[int64]$_.AdapterRAM; "
                + "[Console]::WriteLine(\"$n|$r\") }";
        String output = run(List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script), Duration.ofSeconds(8));
        if (output.isBlank()) return List.of();
        List<Gpu> result = new ArrayList<>();
        for (String line : output.split("\\R")) {
            int separator = line.lastIndexOf('|');
            if (separator <= 0) continue;
            String name = line.substring(0, separator).trim();
            long total = parseLong(line.substring(separator + 1));
            result.add(new Gpu(name, total, -1, -1, false));
        }
        return result;
    }

    private static String run(List<String> command, Duration timeout) {
        Process process = null;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                return "";
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder text = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) text.append(line).append('\n');
                return process.exitValue() == 0 ? text.toString().trim() : "";
            }
        } catch (IOException | InterruptedException ignored) {
            if (ignored instanceof InterruptedException) Thread.currentThread().interrupt();
            return "";
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
        }
    }

    private static long parseLong(String value) {
        if (value == null) return -1;
        try {
            return Long.parseLong(value.trim().replaceAll("[^0-9-]", ""));
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    public static String formatBytes(long value) {
        if (value < 0) return "indisponível";
        double gb = value / 1024d / 1024d / 1024d;
        if (gb >= 1) return String.format(Locale.ROOT, "%.1f GB", gb);
        double mb = value / 1024d / 1024d;
        return String.format(Locale.ROOT, "%.0f MB", mb);
    }
}
