package com.senza.addons;

import java.util.regex.Pattern;

/** Akses sysfs lewat root dengan validasi path/nilai (mencegah injeksi perintah). */
final class Sys {
    private Sys() {}

    private static final Pattern PATH = Pattern.compile("^[A-Za-z0-9_./:@+-]+$");
    private static final Pattern VALUE = Pattern.compile("^[A-Za-z0-9_.-]+$");

    static String q(String path) {
        if (!PATH.matcher(path).matches()) throw new IllegalArgumentException("Path tidak valid: " + path);
        return "'" + path + "'";
    }

    static boolean exists(String path) {
        return RootShell.run("[ -e " + q(path) + " ]").ok();
    }

    /** Baca isi node; null jika gagal. */
    static String read(String path) {
        RootShell.Result r = RootShell.run("cat " + q(path));
        return r.ok() ? r.out.trim() : null;
    }

    /** Tulis nilai ke node; hasil menyertakan stderr jika gagal. */
    static RootShell.Result write(String path, String value) {
        if (!VALUE.matcher(value).matches()) throw new IllegalArgumentException("Nilai tidak valid: " + value);
        return RootShell.run("echo " + value + " > " + q(path));
    }

    static long readLong(String path) {
        String s = read(path);
        if (s == null) return -1;
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
