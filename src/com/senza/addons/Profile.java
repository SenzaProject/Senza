package com.senza.addons;

import android.content.Context;

import java.util.List;

/**
 * Mode Performa berbasis kontrol CPU/GPU (frekuensi hanya dari daftar yang dilaporkan kernel):
 *  - Hemat Daya : min = terendah, max = frekuensi pada ~60% daftar
 *  - Seimbang   : kembali ke nilai bawaan sebelum profil diubah
 *  - Performa   : min = frekuensi pada ~60% daftar, max = tertinggi
 * Profil aktif dihitung dari nilai live, bukan dari catatan lama.
 */
final class Profile {
    private Profile() {}

    static final String[] NAMES = {"Hemat Daya", "Seimbang", "Performa"};
    static final int CUSTOM = -1;

    private static long mid(CpuGpu.Domain d) {
        int n = d.freqs.size();
        return d.freqs.get((int) Math.floor((n - 1) * 0.6));
    }

    static int detect(Context c, List<CpuGpu.Domain> ds) {
        if (ds.isEmpty()) return CUSTOM;
        boolean hemat = true, perf = true, seimbang = true;
        for (CpuGpu.Domain d : ds) {
            long lo = d.freqs.get(0);
            long hi = d.freqs.get(d.freqs.size() - 1);
            long m = mid(d);
            if (!(d.min == lo && d.max == m)) hemat = false;
            if (!(d.min == m && d.max == hi)) perf = false;
            if (CpuGpu.hasDefaults(c, d)) {
                long dmin = Prefs.get(c).getLong("def_min:" + d.dir, -1);
                long dmax = Prefs.get(c).getLong("def_max:" + d.dir, -1);
                if (!(d.min == dmin && d.max == dmax)) seimbang = false;
            }
        }
        if (perf) return 2;
        if (hemat) return 0;
        if (seimbang) return 1;
        return CUSTOM;
    }

    static CpuGpu.Outcome apply(Context c, List<CpuGpu.Domain> ds, int profile) {
        if (ds.isEmpty()) {
            return new CpuGpu.Outcome(RootShell.isRootAvailable() ? Status.UNSUPPORTED : Status.PERMISSION_DENIED,
                    "Tidak ada domain CPU/GPU yang bisa dikontrol (butuh root + daftar frekuensi dari kernel).");
        }
        StringBuilder fail = new StringBuilder();
        for (CpuGpu.Domain d : ds) {
            CpuGpu.Outcome o;
            if (profile == 1) {
                o = CpuGpu.reset(c, d);
            } else {
                long lo = d.freqs.get(0);
                long hi = d.freqs.get(d.freqs.size() - 1);
                long m = mid(d);
                o = (profile == 0) ? CpuGpu.apply(c, d, lo, m, null) : CpuGpu.apply(c, d, m, hi, null);
            }
            if (o.status == Status.APPLY_FAILED || o.status == Status.PERMISSION_DENIED
                    || o.status == Status.UNSUPPORTED) {
                fail.append(d.title).append(": ").append(o.msg).append("\n");
            }
        }
        if (fail.length() > 0) return new CpuGpu.Outcome(Status.APPLY_FAILED, fail.toString().trim());
        Prefs.get(c).edit().putInt("profile_last", profile).apply();
        return new CpuGpu.Outcome(Status.ENABLED,
                "Profil \"" + NAMES[profile] + "\" diterapkan & terverifikasi pada " + ds.size() + " domain");
    }
}
