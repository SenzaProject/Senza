package com.senza.addons;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;

/**
 * Private DNS (DNS-over-TLS) lewat Settings.Global private_dns_mode / private_dns_specifier.
 * Pilihan: Otomatis, Mati, atau hostname penyedia. Setiap perubahan dibaca ulang untuk verifikasi.
 */
final class Dns {
    private Dns() {}

    static final String[][] PROVIDERS = {
            {"Cloudflare", "one.one.one.one"},
            {"Google", "dns.google"},
            {"Quad9", "dns.quad9.net"},
            {"AdGuard", "dns.adguard-dns.com"},
    };

    /** Indeks pilihan UI: 0 = Otomatis, 1 = Mati, 2.. = PROVIDERS. */
    static String[] options() {
        String[] o = new String[PROVIDERS.length + 2];
        o[0] = "Otomatis";
        o[1] = "Mati";
        for (int i = 0; i < PROVIDERS.length; i++) o[i + 2] = PROVIDERS[i][0];
        return o;
    }

    static final class Outcome {
        final Status status;
        final String info;
        final int index; // pilihan aktif (-1 = tidak dikenal)

        Outcome(Status status, String info, int index) {
            this.status = status;
            this.info = info;
            this.index = index;
        }
    }

    static Outcome current(Context c) {
        ContentResolver cr = c.getContentResolver();
        String mode = Settings.Global.getString(cr, "private_dns_mode");
        String host = Settings.Global.getString(cr, "private_dns_specifier");
        if (mode == null || mode.equals("opportunistic")) {
            return new Outcome(Status.DISABLED, "Private DNS: Otomatis", 0);
        }
        if (mode.equals("off")) return new Outcome(Status.DISABLED, "Private DNS: Mati", 1);
        if (mode.equals("hostname")) {
            for (int i = 0; i < PROVIDERS.length; i++) {
                if (PROVIDERS[i][1].equals(host)) {
                    return new Outcome(Status.ENABLED, PROVIDERS[i][0] + " (" + host + ")", i + 2);
                }
            }
            return new Outcome(Status.ENABLED, "Hostname kustom: " + host, -1);
        }
        return new Outcome(Status.UNSUPPORTED, "Mode tidak dikenal: " + mode, -1);
    }

    static Outcome apply(Context c, int index) {
        ContentResolver cr = c.getContentResolver();
        try {
            if (index == 0) {
                Settings.Global.putString(cr, "private_dns_mode", "opportunistic");
            } else if (index == 1) {
                Settings.Global.putString(cr, "private_dns_mode", "off");
            } else {
                String host = PROVIDERS[index - 2][1];
                Settings.Global.putString(cr, "private_dns_specifier", host);
                Settings.Global.putString(cr, "private_dns_mode", "hostname");
            }
        } catch (SecurityException e) {
            return new Outcome(Status.PERMISSION_DENIED, "WRITE_SECURE_SETTINGS ditolak: " + e.getMessage(), -1);
        }
        Outcome now = current(c);
        if (now.index != index) {
            return new Outcome(Status.APPLY_FAILED, "Nilai setelah ditulis tidak sesuai: " + now.info, now.index);
        }
        return now;
    }
}
