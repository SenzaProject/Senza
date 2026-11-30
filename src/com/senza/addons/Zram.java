package com.senza.addons;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Ubah ukuran zRAM (zram0): swapoff -> reset -> (algoritma lama) -> disksize -> mkswap -> swapon.
 * Setiap langkah dicek; jika gagal setelah swapoff, dicoba memulihkan ukuran semula.
 * Hasil akhir diverifikasi dari /sys/block/zram0/disksize dan /proc/swaps.
 */
final class Zram {
    private Zram() {}

    static final String DEV = "/dev/block/zram0";
    static final String SYS = "/sys/block/zram0";
    private static final String P_SIZE = "zram_orig_size";
    private static final String P_ALGO = "zram_orig_algo";
    private static final long GB = 1024L * 1024L * 1024L;

    static final class Info {
        final Status status;
        final long bytes;
        final String algo;
        final boolean active;
        final String msg;

        Info(Status status, long bytes, String algo, boolean active, String msg) {
            this.status = status;
            this.bytes = bytes;
            this.algo = algo;
            this.active = active;
            this.msg = msg;
        }
    }

    static String gb(long bytes) {
        double g = bytes / (double) GB;
        return (Math.round(g * 10) / 10.0) + " GB";
    }

    private static String parseAlgo(String line) {
        if (line == null) return null;
        int a = line.indexOf('[');
        int b = line.indexOf(']');
        if (a >= 0 && b > a) return line.substring(a + 1, b).trim();
        String t = line.trim();
        return t.isEmpty() ? null : t;
    }

    private static boolean swapActive() {
        RootShell.Result r = RootShell.run("cat /proc/swaps");
        return r.ok() && r.out.contains("zram0");
    }

    static Info read() {
        if (!RootShell.isRootAvailable()) {
            return new Info(Status.PERMISSION_DENIED, -1, null, false,
                    "Akses root ditolak/tidak tersedia. Beri izin root ke Settings (UID 1000).");
        }
        if (!Sys.exists(SYS + "/disksize")) {
            return new Info(Status.UNSUPPORTED, -1, null, false, "zram0 tidak ada di kernel ini.");
        }
        long size = Sys.readLong(SYS + "/disksize");
        if (size < 0) return new Info(Status.PERMISSION_DENIED, -1, null, false, "disksize tidak bisa dibaca.");
        String algo = parseAlgo(Sys.read(SYS + "/comp_algorithm"));
        boolean active = swapActive();
        String msg = gb(size) + (algo == null ? "" : " • " + algo) + (active ? " • aktif sebagai swap" : " • swap tidak aktif");
        return new Info(active && size > 0 ? Status.ENABLED : Status.DISABLED, size, algo, active, msg);
    }

    static boolean hasOriginal(Context c) {
        return Prefs.get(c).contains(P_SIZE);
    }

    static Info apply(Context c, long targetBytes) {
        Info cur = read();
        if (cur.status == Status.PERMISSION_DENIED || cur.status == Status.UNSUPPORTED) return cur;

        SharedPreferences p = Prefs.get(c);
        if (!p.contains(P_SIZE) && cur.bytes > 0) {
            p.edit().putLong(P_SIZE, cur.bytes).putString(P_ALGO, cur.algo == null ? "" : cur.algo).apply();
        }

        String err = rebuild(targetBytes, cur.algo);
        if (err != null) {
            // pulihkan ukuran semula (best effort) agar perangkat tidak tanpa swap
            String back = rebuild(cur.bytes > 0 ? cur.bytes : p.getLong(P_SIZE, targetBytes), cur.algo);
            Info now = read();
            return new Info(Status.APPLY_FAILED, now.bytes, now.algo, now.active,
                    err + (back == null ? " | Ukuran lama dipulihkan." : " | Pemulihan juga gagal: " + back));
        }
        Info now = read();
        if (now.bytes != targetBytes || !now.active) {
            return new Info(Status.APPLY_FAILED, now.bytes, now.algo, now.active,
                    "Verifikasi gagal: disksize=" + now.bytes + ", swap aktif=" + now.active);
        }
        p.edit().putLong("zram_last", targetBytes).apply();
        return now;
    }

    static Info restoreOriginal(Context c) {
        SharedPreferences p = Prefs.get(c);
        if (!p.contains(P_SIZE)) {
            return new Info(Status.DISABLED, -1, null, false, "Belum ada perubahan; zRAM masih bawaan.");
        }
        Info r = apply(c, p.getLong(P_SIZE, 0));
        if (r.status == Status.ENABLED) p.edit().remove(P_SIZE).remove(P_ALGO).remove("zram_last").apply();
        return r;
    }

    /** null = sukses, selain itu pesan error. */
    private static String rebuild(long bytes, String algo) {
        RootShell.Result off = RootShell.run("swapoff " + DEV, 90);
        if (swapActive()) {
            return "swapoff gagal (RAM mungkin tidak cukup menampung isi zRAM): " + off.err.trim();
        }
        RootShell.Result r = Sys.write(SYS + "/reset", "1");
        if (!r.ok()) return "reset zram gagal: " + r.err.trim();
        if (algo != null && !algo.isEmpty()) {
            try {
                Sys.write(SYS + "/comp_algorithm", algo); // gagal tidak fatal; pakai default kernel
            } catch (IllegalArgumentException ignored) {
            }
        }
        r = Sys.write(SYS + "/disksize", Long.toString(bytes));
        if (Sys.readLong(SYS + "/disksize") != bytes) return "disksize tidak berubah: " + r.err.trim();
        RootShell.Result mk = RootShell.run("mkswap " + DEV, 30);
        if (!mk.ok()) return "mkswap gagal: " + mk.err.trim();
        RootShell.Result on = RootShell.run("swapon " + DEV, 30);
        if (!on.ok() || !swapActive()) return "swapon gagal: " + on.err.trim();
        return null;
    }
}
