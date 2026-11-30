package com.senza.addons;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

/**
 * Disable Tap Rotation = mematikan tombol saran rotasi (rotation suggestion) milik SystemUI
 * lewat Settings.Secure "show_rotation_suggestions". Tidak menyentuh accelerometer / auto-rotate.
 * Nilai asli disimpan dan dipulihkan saat dimatikan.
 */
final class TapRotation {
    private TapRotation() {}

    static final String KEY = "show_rotation_suggestions";
    private static final String PREF_ORIG = "tap_orig";

    static final class Outcome {
        final Status status;
        final String info;

        Outcome(Status status, String info) {
            this.status = status;
            this.info = info;
        }
    }

    static boolean isDisabled(Context c) {
        return Settings.Secure.getInt(c.getContentResolver(), KEY, 1) == 0;
    }

    static Outcome current(Context c) {
        boolean dis = isDisabled(c);
        return new Outcome(dis ? Status.ENABLED : Status.DISABLED,
                dis ? "Tombol saran rotasi dimatikan" : "Perilaku bawaan sistem");
    }

    static Outcome apply(Context c, boolean disable) {
        ContentResolver cr = c.getContentResolver();
        SharedPreferences p = Prefs.get(c);
        int expected;
        try {
            if (disable) {
                if (!p.contains(PREF_ORIG)) {
                    p.edit().putInt(PREF_ORIG, Settings.Secure.getInt(cr, KEY, 1)).apply();
                }
                expected = 0;
            } else {
                expected = p.getInt(PREF_ORIG, 1);
            }
            boolean wrote = Settings.Secure.putInt(cr, KEY, expected);
            int now = Settings.Secure.getInt(cr, KEY, -99);
            if (!wrote || now != expected) {
                return new Outcome(Status.APPLY_FAILED, "Nilai setelah ditulis: " + now + " (diharapkan " + expected + ")");
            }
            if (!disable) p.edit().remove(PREF_ORIG).apply();
            return current(c);
        } catch (SecurityException e) {
            return new Outcome(Status.PERMISSION_DENIED, "WRITE_SECURE_SETTINGS ditolak: " + e.getMessage());
        }
    }
}
