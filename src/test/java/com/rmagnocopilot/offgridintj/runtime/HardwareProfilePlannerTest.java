package com.rmagnocopilot.offgridintj.runtime;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HardwareProfilePlannerTest {
    @Test
    void manualCpuUsesOnlyCpu() {
        var snapshot = new ResourceMonitor.Snapshot("Windows", true, 32L << 30, 12L << 30, -1, -1, List.of(), "");
        var attempts = HardwareProfilePlanner.plan("cpu", "auto", true, true, snapshot, 4_000_000_000L, null);
        assertEquals(1, attempts.size());
        assertEquals("cpu", attempts.get(0).backend());
        assertEquals("0", attempts.get(0).gpuLayers());
    }

    @Test
    void windowsLowVramReducesLayersAndFallsBackToCpu() {
        var gpu = new ResourceMonitor.Gpu("RTX A1000", 4L << 30, 2L << 30, 2L << 30, true);
        var snapshot = new ResourceMonitor.Snapshot("Windows 11", true, 32L << 30, 12L << 30, -1, -1, List.of(gpu), "");
        var attempts = HardwareProfilePlanner.plan("auto", "auto", true, true, snapshot, 4_683_073_536L, null);
        assertTrue(attempts.stream().anyMatch(item -> item.backend().equals("vulkan") && !item.gpuLayers().equals("auto")));
        assertEquals("cpu", attempts.get(attempts.size() - 1).backend());
    }

    @Test
    void nonWindowsDoesNotRequireVram() {
        var snapshot = new ResourceMonitor.Snapshot("Linux", false, 16L << 30, 8L << 30, -1, -1, List.of(), "");
        var attempts = HardwareProfilePlanner.plan("auto", "auto", true, true, snapshot, 2_000_000_000L, null);
        assertTrue(attempts.stream().anyMatch(item -> item.backend().equals("vulkan")));
        assertTrue(attempts.stream().anyMatch(item -> item.backend().equals("cpu")));
    }

    @Test
    void savedProfileIsTriedFirst() {
        var snapshot = new ResourceMonitor.Snapshot("Windows", true, 32L << 30, 12L << 30, -1, -1, List.of(), "");
        var attempts = HardwareProfilePlanner.plan("auto", "auto", true, true, snapshot, 4_000_000_000L,
                new HardwareProfilePlanner.SavedProfile("vulkan", "10"));
        assertEquals("vulkan", attempts.get(0).backend());
        assertEquals("10", attempts.get(0).gpuLayers());
    }
}
