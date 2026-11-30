package com.senza.addons;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.Set;

/**
 * Mode Tidur: daemon root (sleepd.sh) memantau layar. Setelah layar mati melewati jeda,
 * semua app pihak ketiga ditutup (am force-stop) kecuali whitelist dan app yang dilindungi
 * (keyboard aktif, launcher, accessibility, notification listener, dialer/SMS, manager root).
 * App yang ditutup paksa tidak bisa menampilkan notifikasi sampai dibuka lagi.
 */
final class SleepMode {
    private SleepMode() {}

    static final String P_ENABLED = "sleep_enabled";
    static final String P_DELAY = "sleep_delay";
    static final String P_WL = "sleep_wl";

    static final class Info {
        final Status status;
        final String msg;

        Info(Status status, String msg) {
            this.status = status;
            this.msg = msg;
        }
    }

    private static String dir(Context c) {
        return c.getFilesDir().getAbsolutePath();
    }

    private static void writeFile(File f, String text) throws Exception {
        FileOutputStream o = new FileOutputStream(f);
        try {
            o.write(text.getBytes("UTF-8"));
        } finally {
            o.close();
        }
    }

    private static void writeConfig(Context c) throws Exception {
        SharedPreferences p = Prefs.get(c);
        File d = c.getFilesDir();
        writeFile(new File(d, "sleepd.sh"), SleepScript.SOURCE);
        writeFile(new File(d, "sleep.delay"), Integer.toString(p.getInt(P_DELAY, 60)));
        StringBuilder wl = new StringBuilder();
        for (String s : p.getStringSet(P_WL, new HashSet<String>())) {
            if (s.matches("[A-Za-z0-9_.]+")) wl.append(s).append('\n');
        }
        writeFile(new File(d, "sleep.whitelist"), wl.toString());
    }

    static boolean isRunning(Context c) {
        String d = dir(c);
        RootShell.Result r = RootShell.run("[ -f " + Sys.q(d + "/sleep.pid") + " ] && kill -0 $(cat "
                + Sys.q(d + "/sleep.pid") + ")");
        return r.ok();
    }

    /** Jalankan daemon (jika belum jalan) dan verifikasi. */
    static Info start(Context c) {
        if (!RootShell.isRootAvailable()) {
            return new Info(Status.PERMISSION_DENIED,
                    "Akses root ditolak/tidak tersedia. Beri izin root ke Settings (UID 1000).");
        }
        try {
            writeConfig(c);
        } catch (Exception e) {
            return new Info(Status.APPLY_FAILED, "Gagal menulis konfigurasi: " + e.getMessage());
        }
        String d = dir(c);
        RootShell.run("touch " + Sys.q(d + "/sleep.enabled"));
        if (!isRunning(c)) {
            String s = Sys.q(d + "/sleepd.sh");
            String cmd = "if command -v setsid >/dev/null 2>&1; then setsid sh " + s + " " + Sys.q(d)
                    + " </dev/null >/dev/null 2>&1 & else nohup sh " + s + " " + Sys.q(d)
                    + " </dev/null >/dev/null 2>&1 & fi";
            RootShell.run(cmd);
            try {
                Thread.sleep(1200);
            } catch (InterruptedException ignored) {
            }
        }
        return status(c);
    }

    static Info enable(Context c) {
        Prefs.get(c).edit().putBoolean(P_ENABLED, true).apply();
        Info i = start(c);
        if (i.status != Status.ENABLED) Prefs.get(c).edit().putBoolean(P_ENABLED, false).apply();
        return i;
    }

    static Info disable(Context c) {
        Prefs.get(c).edit().putBoolean(P_ENABLED, false).apply();
        if (!RootShell.isRootAvailable()) {
            return new Info(Status.DISABLED, "Dinonaktifkan (root tidak tersedia, daemon berhenti sendiri jika berjalan).");
        }
        String d = dir(c);
        RootShell.run("rm -f " + Sys.q(d + "/sleep.enabled") + "; [ -f " + Sys.q(d + "/sleep.pid")
                + " ] && kill $(cat " + Sys.q(d + "/sleep.pid") + "); rm -f " + Sys.q(d + "/sleep.pid"));
        return status(c);
    }

    /** Terapkan perubahan jeda/whitelist ke daemon yang sedang berjalan (dibaca ulang tiap siklus). */
    static void refreshConfig(Context c) {
        try {
            writeConfig(c);
        } catch (Exception ignored) {
        }
    }

    static Info status(Context c) {
        boolean enabled = Prefs.get(c).getBoolean(P_ENABLED, false);
        if (!RootShell.isRootAvailable()) {
            return new Info(enabled ? Status.PERMISSION_DENIED : Status.DISABLED,
                    enabled ? "Root tidak tersedia; daemon tidak bisa diperiksa." : "Nonaktif");
        }
        boolean running = isRunning(c);
        String last = Sys.read(dir(c) + "/sleep.last");
        String lastMsg = "";
        if (last != null && last.contains(" ")) {
            String[] t = last.split(" ");
            try {
                long ago = (System.currentTimeMillis() / 1000L) - Long.parseLong(t[0]);
                lastMsg = "\nPenutupan terakhir: " + t[1] + " app (" + (ago / 60) + " mnt lalu)";
            } catch (NumberFormatException ignored) {
            }
        }
        if (enabled && running) return new Info(Status.ENABLED, "Daemon berjalan" + lastMsg);
        if (enabled) return new Info(Status.APPLY_FAILED, "Diaktifkan tetapi daemon tidak berjalan.");
        return new Info(Status.DISABLED, running ? "Nonaktif (daemon masih berhenti sebentar lagi)" : "Nonaktif");
    }

    static Set<String> whitelist(Context c) {
        return new HashSet<String>(Prefs.get(c).getStringSet(P_WL, new HashSet<String>()));
    }

    static void saveWhitelist(Context c, Set<String> s) {
        Prefs.get(c).edit().putStringSet(P_WL, new HashSet<String>(s)).apply();
        refreshConfig(c);
    }

    static int delaySeconds(Context c) {
        return Prefs.get(c).getInt(P_DELAY, 60);
    }

    static void saveDelay(Context c, int seconds) {
        Prefs.get(c).edit().putInt(P_DELAY, seconds).apply();
        refreshConfig(c);
    }
}
