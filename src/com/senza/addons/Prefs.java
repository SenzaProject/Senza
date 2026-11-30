package com.senza.addons;

import android.content.Context;
import android.content.SharedPreferences;

/** Penyimpanan konfigurasi persisten (nilai bawaan untuk rollback + pilihan terakhir). */
final class Prefs {
    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getApplicationContext().getSharedPreferences("senza_addons", Context.MODE_PRIVATE);
    }
}
