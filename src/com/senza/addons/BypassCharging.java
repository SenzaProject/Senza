package com.senza.addons;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Bypass Charging lewat /sys/devices/platform/charger/bypass_charger.
 * Node dicek dulu, nilai awal dibaca & disimpan, setiap tulis diverifikasi dengan baca ulang.
 * Hanya format nilai "0"/"1" yang dikenali; format lain dilaporkan apa adanya (tidak ditebak).
 */
final class BypassCharging {
    private BypassCharging() {}

    static final String NODE = "/sys/devices/platform/charger/bypass_charger";
    private static final String PREF_ORIG = "bypass_orig";

    static final class State {
        final Status status;
        final String raw;
        final String info;

        State(Status status, String raw, String info) {
            this.status = status;
            this.raw = raw;
            this.info = info;
        }
    }

    static State read() {
        if (!RootShell.isRootAvailable()) {
            return new State(Status.PERMISSION_DENIED, null,
                    "Akses root ditolak/tidak tersedia. Beri izin root ke Settings (UID 1000) di KernelSU Next.");
        }
        if (!Sys.exists(NODE)) {
            return new State(Status.UNSUPPORTED, null, "Node tidak ada: fitur tidak didukung oleh kernel saat ini.");
        }
        String raw = Sys.read(NODE);
        if (raw == null) {
            return new State(Status.PERMISSION_DENIED, null, "Node ada tetapi tidak bisa dibaca.");
        }
        if (raw.equals("1")) return new State(Status.ENABLED, raw, "Nilai node = 1");
        if (raw.equals("0")) return new State(Status.DISABLED, raw, "Nilai node = 0");
        return new State(Status.UNSUPPORTED, raw, "Format nilai tidak dikenal: \"" + raw + "\" (hanya 0/1 yang didukung).");
    }

    static State apply(Context c, boolean enable) {
        State before = read();
        if (before.status != Status.ENABLED && before.status != Status.DISABLED) return before;

        SharedPreferences p = Prefs.get(c);
        String target;
        if (enable) {
            if (!p.contains(PREF_ORIG)) p.edit().putString(PREF_ORIG, before.raw).apply();
            target = "1";
        } else {
            String orig = p.getString(PREF_ORIG, "0");
            target = (orig.equals("0") || orig.equals("1")) ? orig : "0";
        }

        RootShell.Result w = Sys.write(NODE, target);
        String after = Sys.read(NODE);
        if (after == null || !after.equals(target)) {
            String why = w.ok() ? "" : (" | " + w.err.trim());
            return new State(Status.APPLY_FAILED, after,
                    "Nilai setelah ditulis: " + after + " (diharapkan " + target + ")" + why);
        }
        if (enable) {
            p.edit().putBoolean("bypass_last", true).apply();
        } else {
            p.edit().remove(PREF_ORIG).remove("bypass_last").apply();
        }
        return read();
    }
}
