// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class ThermalSnapshotTest {
    private static void put(File sys, String path, String value) throws IOException {
        File f = new File(sys, path);
        Files.createDirectories(f.getParentFile().toPath());
        Files.write(f.toPath(), value.getBytes(StandardCharsets.US_ASCII));
    }

    private static void remove(File f) throws IOException {
        File[] children = f.listFiles();
        if (children != null) for (File child : children) remove(child);
        Files.delete(f.toPath());
    }

    private static void contains(String report, String expected) {
        if (!report.contains(expected)) throw new AssertionError(report + " missing " + expected);
    }

    public static void main(String[] args) throws IOException {
        File sys = Files.createTempDirectory("thermal-test").toFile();
        try {
            String empty = ThermalSnapshot.describe(sys, -1);
            if (empty.split("unavailable", -1).length != 8) throw new AssertionError(empty);
            contains(ThermalSnapshot.describe(sys, 0), "status at export: none");
            contains(ThermalSnapshot.describe(sys, 7), "status at export: 7");

            String cpu = "devices/system/cpu/cpufreq/policy";
            put(sys, cpu + "0/scaling_cur_freq", "1234000\n");
            put(sys, cpu + "1/scaling_cur_freq", "bad\n- injected");
            put(sys, cpu + "2/scaling_cur_freq", "0");
            put(sys, cpu + "10/scaling_cur_freq", "900000");
            put(sys, "class/kgsl/kgsl-3d0/gpuclk", "-1");
            put(sys, "class/devfreq/18500000.gpu/cur_freq", "512000000");
            put(sys, "class/devfreq/gpu-bus/cur_freq", "99");
            String zone = "class/thermal/thermal_zone";
            put(sys, zone + "0/type", "skin\n");
            put(sys, zone + "0/temp", "30001\n");
            put(sys, zone + "1/type", "bad\n- injected");
            put(sys, zone + "1/temp", "-1000");
            put(sys, zone + "2/temp", new String(new char[150]).replace((char) 0, '1'));
            String sample = ThermalSnapshot.describe(sys, 3);
            contains(sample, "status at export: severe");
            contains(sample, "policy0=1234000, policy2=0, policy10=900000");
            contains(sample, "18500000.gpu=512000000");
            contains(sample, "thermal_zone0(skin)=30001, thermal_zone1=-1000");
            for (String bad : new String[]{"injected", "gpu-bus", "thermal_zone2", "policy1="}) {
                if (sample.contains(bad)) throw new AssertionError(sample);
            }

            put(sys, "class/kgsl/kgsl-3d0/gpuclk", "480000000\n");
            put(sys, "class/kgsl/kgsl-3d0/max_gpuclk", "680000000\n");
            put(sys, "class/kgsl/kgsl-3d0/gpubusy", "65 100\n");
            put(sys, "class/kgsl/kgsl-3d0/devfreq/governor", "msm-adreno-tz\n");
            put(sys, "class/kgsl/kgsl-3d0/reset_count", "bad\n- injected");
            put(sys, cpu + "0/scaling_max_freq", "2100000\n");
            put(sys, "class/kgsl/kgsl-3d0/bus_split", "1");
            put(sys, "devices/system/cpu/bus_dcvs/DDR/cur_freq", "2092000");
            put(sys, "devices/system/cpu/bus_dcvs/LLCC/hw_max_freq", "1800000");
            put(sys, "devices/system/cpu/bus_dcvs/L3/cur_freq", "not-a-number");
            for (int i = 3; i <= 32; i++) put(sys, zone + i + "/temp", "34000");
            sample = ThermalSnapshot.describe(sys, 2);
            contains(sample, "kgsl-3d0=480000000");
            contains(sample, "max_gpuclk=680000000");
            contains(sample, "gpubusy=65 100");
            contains(sample, "devfreq/governor=msm-adreno-tz");
            contains(sample, "CPU policy maxima (kHz): policy0=2100000");
            contains(sample, "bus_split=1");
            contains(sample, "DDR/cur_freq=2092000, LLCC/hw_max_freq=1800000");
            if (sample.contains("L3/cur_freq=")) throw new AssertionError(sample);
            if (sample.contains("injected") || sample.contains("reset_count=")) throw new AssertionError(sample);
            contains(sample, "thermal_zone31=34000 (truncated)");
            if (sample.contains("thermal_zone32") || sample.contains("18500000.gpu")) throw new AssertionError(sample);
        } finally {
            remove(sys);
        }
    }
}
