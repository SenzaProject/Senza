package com.senza.addons;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.List;

/**
 * Pulihkan pengaturan yang hilang saat reboot: zRAM, batas frekuensi CPU/GPU, Bypass Charging.
 * Hanya menerapkan ulang apa yang terakhir diterapkan pengguna lewat aplikasi ini, dan hanya
 * jika nilai saat ini berbeda. Tap Rotation & DNS tersimpan permanen di Settings, jadi tidak perlu.
 */
final class Restore {
    private Restore() {}

    static final String PREF_ENABLED = "boot_restore";

    static boolean enabled(Context c) {
        return Prefs.get(c).getBoolean(PREF_ENABLED, true);
    }

    /** Menunggu root hingga ~60 dtk jika waitForRoot (saat boot). Mengembalikan ringkasan hasil. */
    static String run(Context c, boolean waitForRoot) {
        SharedPreferences p = Prefs.get(c);
        int tries = 0;
        while (!RootShell.isRootAvailable()) {
            if (!waitForRoot || tries >= 12) {
                return "Root tidak tersedia; tidak ada yang dipulihkan.";
            }
            try {
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                return "Dibatalkan.";
            }
            tries++;
        }

        StringBuilder log = new StringBuilder();
        int done = 0;
        int fail = 0;

        long zt = p.getLong("zram_last", 0);
        if (zt > 0) {
            Zram.Info cur = Zram.read();
            if (cur.bytes != zt || !cur.active) {
                Zram.Info r = Zram.apply(c, zt);
                if (r.status == Status.ENABLED) {
                    done++;
                } else {
                    fail++;
                    log.append("zRAM: ").append(r.msg).append("\n");
                }
            }
        }

        List<CpuGpu.Domain> ds = CpuGpu.discover();
        for (CpuGpu.Domain d : ds) {
            if (!p.contains("last_min:" + d.dir)) continue;
            long mn = p.getLong("last_min:" + d.dir, d.min);
            long mx = p.getLong("last_max:" + d.dir, d.max);
            String g = p.getString("last_gov:" + d.dir, d.gov);
            if (mn == d.min && mx == d.max && g.equals(d.gov)) continue;
            CpuGpu.Outcome o = CpuGpu.apply(c, d, mn, mx, g.isEmpty() ? null : g);
            if (o.status == Status.ENABLED) {
                done++;
            } else {
                fail++;
                log.append(d.title).append(": ").append(o.msg).append("\n");
            }
        }

        if (p.getBoolean("bypass_last", false)) {
            BypassCharging.State s = BypassCharging.read();
            if (s.status == Status.DISABLED) {
                BypassCharging.State r = BypassCharging.apply(c, true);
                if (r.status == Status.ENABLED) {
                    done++;
                } else {
                    fail++;
                    log.append("Bypass: ").append(r.info).append("\n");
                }
            }
        }

        if (p.getBoolean(SleepMode.P_ENABLED, false)) {
            SleepMode.Info si = SleepMode.start(c);
            if (si.status == Status.ENABLED) {
                done++;
            } else {
                fail++;
                log.append("Mode Tidur: ").append(si.msg).append("\n");
            }
        }

        String summary = done + " dipulihkan, " + fail + " gagal"
                + (log.length() > 0 ? "\n" + log.toString().trim() : "");
        p.edit().putString("restore_last", summary).apply();
        return summary;
    }
}
