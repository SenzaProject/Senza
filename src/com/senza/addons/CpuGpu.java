package com.senza.addons;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Kontrol manual CPU (cpufreq policy*) dan GPU (devfreq mali/gpu).
 * Semua node ditemukan saat runtime; hanya frekuensi/governor yang dilaporkan kernel yang ditawarkan.
 * Setiap penulisan diverifikasi dengan baca ulang. Nilai bawaan disimpan untuk Reset.
 */
final class CpuGpu {
    private CpuGpu() {}

    static final class Domain {
        String title;
        String dir;
        boolean gpu;
        String minFile;
        String maxFile;
        String govFile;
        long divisor; // kHz->MHz = 1000, Hz->MHz = 1000000
        List<Long> freqs = new ArrayList<Long>();
        List<String> govs = new ArrayList<String>();
        long min = -1;
        long max = -1;
        String gov = "";

        String mhz(long f) {
            return (f / divisor) + " MHz";
        }

        String summary() {
            return mhz(min) + " – " + mhz(max) + (gov.isEmpty() ? "" : " • " + gov);
        }
    }

    static final class Outcome {
        final Status status;
        final String msg;

        Outcome(Status status, String msg) {
            this.status = status;
            this.msg = msg;
        }
    }

    private static final String CPU_SCRIPT =
            "for p in /sys/devices/system/cpu/cpufreq/policy*; do "
                    + "[ -d \"$p\" ] || continue; echo \"@@$p\"; "
                    + "for f in scaling_available_frequencies scaling_available_governors scaling_min_freq "
                    + "scaling_max_freq scaling_governor related_cpus; do "
                    + "if [ -r \"$p/$f\" ]; then echo \"$f=$(cat $p/$f)\"; fi; done; done";

    private static final String GPU_SCRIPT =
            "for d in /sys/class/devfreq/*; do [ -d \"$d\" ] || continue; n=$(basename $d); "
                    + "case \"$n\" in *mali*|*gpu*|*GPU*) ;; *) continue;; esac; echo \"@@$d\"; "
                    + "for f in available_frequencies available_governors min_freq max_freq governor; do "
                    + "if [ -r \"$d/$f\" ]; then echo \"$f=$(cat $d/$f)\"; fi; done; done";

    /** Temukan semua domain yang benar-benar tersedia. Daftar kosong = tidak didukung / root ditolak. */
    static List<Domain> discover() {
        List<Domain> out = new ArrayList<Domain>();
        if (!RootShell.isRootAvailable()) return out;
        parse(RootShell.run(CPU_SCRIPT).out, false, out);
        parse(RootShell.run(GPU_SCRIPT).out, true, out);
        return out;
    }

    private static void parse(String text, boolean gpu, List<Domain> out) {
        Domain d = null;
        String related = "";
        for (String line : text.split("\n")) {
            line = line.trim();
            if (line.startsWith("@@")) {
                finish(d, related, out);
                d = new Domain();
                related = "";
                d.dir = line.substring(2);
                d.gpu = gpu;
                d.divisor = gpu ? 1000000L : 1000L;
                d.minFile = gpu ? "min_freq" : "scaling_min_freq";
                d.maxFile = gpu ? "max_freq" : "scaling_max_freq";
                d.govFile = gpu ? "governor" : "scaling_governor";
                continue;
            }
            if (d == null) continue;
            int i = line.indexOf('=');
            if (i < 0) continue;
            String k = line.substring(0, i);
            String v = line.substring(i + 1).trim();
            if (k.equals("scaling_available_frequencies") || k.equals("available_frequencies")) {
                for (String s : v.split("\\s+")) {
                    try {
                        d.freqs.add(Long.parseLong(s));
                    } catch (NumberFormatException ignored) {
                    }
                }
            } else if (k.equals("scaling_available_governors") || k.equals("available_governors")) {
                for (String s : v.split("\\s+")) if (!s.isEmpty()) d.govs.add(s);
            } else if (k.equals(d.minFile)) {
                d.min = parseLong(v);
            } else if (k.equals(d.maxFile)) {
                d.max = parseLong(v);
            } else if (k.equals(d.govFile)) {
                d.gov = v;
            } else if (k.equals("related_cpus")) {
                related = v;
            }
        }
        finish(d, related, out);
    }

    private static void finish(Domain d, String related, List<Domain> out) {
        if (d == null) return;
        Collections.sort(d.freqs);
        // Tanpa daftar frekuensi dari kernel, kita tidak boleh menebak nilai yang didukung.
        if (d.freqs.isEmpty() || d.min < 0 || d.max < 0) return;
        String base = d.dir.substring(d.dir.lastIndexOf('/') + 1);
        if (d.gpu) {
            d.title = "GPU (" + base + ")";
        } else {
            d.title = "CPU " + base + (related.isEmpty() ? "" : " (core " + related + ")");
        }
        out.add(d);
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // ---------- Apply / Reset ----------

    private static void saveDefaults(Context c, Domain d) {
        SharedPreferences p = Prefs.get(c);
        if (p.contains("def_min:" + d.dir)) return;
        p.edit().putLong("def_min:" + d.dir, d.min)
                .putLong("def_max:" + d.dir, d.max)
                .putString("def_gov:" + d.dir, d.gov)
                .apply();
    }

    static boolean hasDefaults(Context c, Domain d) {
        return Prefs.get(c).contains("def_min:" + d.dir);
    }

    static Outcome apply(Context c, Domain d, long nMin, long nMax, String nGov) {
        if (!RootShell.isRootAvailable()) {
            return new Outcome(Status.PERMISSION_DENIED,
                    "Akses root ditolak/tidak tersedia. Beri izin root ke Settings (UID 1000) di KernelSU Next.");
        }
        if (nMin > nMax) return new Outcome(Status.APPLY_FAILED, "Minimum tidak boleh melebihi maksimum.");
        if (!d.freqs.contains(nMin) || !d.freqs.contains(nMax)) {
            return new Outcome(Status.APPLY_FAILED, "Frekuensi tidak ada di daftar yang didukung perangkat.");
        }
        if (nGov != null && !d.govs.isEmpty() && !d.govs.contains(nGov)) {
            return new Outcome(Status.APPLY_FAILED, "Governor tidak tersedia: " + nGov);
        }
        saveDefaults(c, d);

        long curMin = Sys.readLong(d.dir + "/" + d.minFile);
        long curMax = Sys.readLong(d.dir + "/" + d.maxFile);
        if (curMin < 0 || curMax < 0) return new Outcome(Status.PERMISSION_DENIED, "Node frekuensi tidak bisa dibaca.");

        String err;
        if (nMin > curMax) {
            // naikkan max dulu agar min baru tidak melebihi max lama
            err = writeVerify(d.dir + "/" + d.maxFile, nMax);
            if (err == null) err = writeVerify(d.dir + "/" + d.minFile, nMin);
        } else if (nMax < curMin) {
            // turunkan min dulu agar max baru tidak di bawah min lama
            err = writeVerify(d.dir + "/" + d.minFile, nMin);
            if (err == null) err = writeVerify(d.dir + "/" + d.maxFile, nMax);
        } else {
            err = writeVerify(d.dir + "/" + d.minFile, nMin);
            if (err == null) err = writeVerify(d.dir + "/" + d.maxFile, nMax);
        }
        if (err != null) return new Outcome(Status.APPLY_FAILED, err);

        if (nGov != null && !nGov.equals(d.gov)) {
            RootShell.Result w = Sys.write(d.dir + "/" + d.govFile, nGov);
            String now = Sys.read(d.dir + "/" + d.govFile);
            if (now == null || !now.equals(nGov)) {
                return new Outcome(Status.APPLY_FAILED,
                        "Governor tetap \"" + now + "\" (diminta " + nGov + ")" + (w.ok() ? "" : " | " + w.err.trim()));
            }
            d.gov = nGov;
        }
        d.min = nMin;
        d.max = nMax;
        Prefs.get(c).edit().putLong("last_min:" + d.dir, nMin).putLong("last_max:" + d.dir, nMax)
                .putString("last_gov:" + d.dir, d.gov).apply();
        return new Outcome(Status.ENABLED, "Diterapkan & terverifikasi: " + d.summary());
    }

    static Outcome reset(Context c, Domain d) {
        SharedPreferences p = Prefs.get(c);
        if (!hasDefaults(c, d)) {
            return new Outcome(Status.DISABLED, "Belum ada perubahan; nilai masih bawaan.");
        }
        Outcome o = apply(c, d, p.getLong("def_min:" + d.dir, d.min), p.getLong("def_max:" + d.dir, d.max),
                p.getString("def_gov:" + d.dir, d.gov));
        if (o.status == Status.ENABLED) {
            p.edit().remove("last_min:" + d.dir).remove("last_max:" + d.dir).remove("last_gov:" + d.dir)
                    .remove("def_min:" + d.dir).remove("def_max:" + d.dir).remove("def_gov:" + d.dir).apply();
            return new Outcome(Status.DISABLED, "Dikembalikan ke bawaan: " + d.summary());
        }
        return o;
    }

    /** Tulis lalu baca ulang; null jika sukses, pesan error jika gagal. */
    private static String writeVerify(String path, long value) {
        RootShell.Result w = Sys.write(path, Long.toString(value));
        long now = Sys.readLong(path);
        if (now == value) return null;
        return "Gagal menulis " + path.substring(path.lastIndexOf('/') + 1) + ": nilai tetap " + now
                + " (diminta " + value + ")" + (w.ok() ? "" : " | " + w.err.trim());
    }
}
