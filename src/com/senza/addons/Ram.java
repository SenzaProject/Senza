package com.senza.addons;

import java.io.BufferedReader;
import java.io.FileReader;

/** Bersihkan proses latar belakang (am kill-all) dan laporkan RAM tersedia sebelum/sesudah. */
final class Ram {
    private Ram() {}

    static long availMb() {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String l;
            while ((l = r.readLine()) != null) {
                if (l.startsWith("MemAvailable:")) {
                    String[] t = l.trim().split("\\s+");
                    return Long.parseLong(t[1]) / 1024L;
                }
            }
        } catch (Exception ignored) {
        }
        return -1;
    }

    static CpuGpu.Outcome killBackground() {
        if (!RootShell.isRootAvailable()) {
            return new CpuGpu.Outcome(Status.PERMISSION_DENIED,
                    "Akses root ditolak/tidak tersedia. Beri izin root ke Settings (UID 1000).");
        }
        long before = availMb();
        RootShell.Result r = RootShell.run("am kill-all", 20);
        if (!r.ok()) {
            return new CpuGpu.Outcome(Status.APPLY_FAILED, "am kill-all gagal: " + r.err.trim());
        }
        try {
            Thread.sleep(1500);
        } catch (InterruptedException ignored) {
        }
        long after = availMb();
        return new CpuGpu.Outcome(Status.ENABLED,
                "RAM tersedia: " + before + " MB → " + after + " MB (selisih " + (after - before) + " MB)");
    }
}
