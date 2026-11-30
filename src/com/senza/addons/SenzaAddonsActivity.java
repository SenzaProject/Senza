package com.senza.addons;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SenzaAddonsActivity extends Activity {

    private LinearLayout root;
    private boolean night;
    private boolean suppress;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private TextView rootStatus;
    private Switch tapSwitch;
    private TextView tapStatus;
    private Switch bypassSwitch;
    private TextView bypassStatus;
    private LinearLayout domainHolder;
    private TextView profileStatus;
    private Spinner dnsSpinner;
    private TextView dnsStatus;
    private TextView zramStatus;
    private Spinner zramSpinner;
    private Button zramApply;
    private Button zramRestore;
    private TextView ramStatus;
    private Switch sleepSwitch;
    private TextView sleepStatus;
    private Spinner sleepDelay;
    private Button sleepWl;
    private boolean sleepInit;
    private Switch restoreSwitch;
    private TextView restoreStatus;
    private List<CpuGpu.Domain> lastDomains = new ArrayList<CpuGpu.Domain>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(android.R.style.Theme_DeviceDefault_DayNight);
        super.onCreate(savedInstanceState);
        setTitle("Senza Addon's");
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(night ? 0xFF000000 : 0xFFF2F2F7);
        sv.setFillViewport(true);
        sv.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int bottom = insets.getInsets(WindowInsets.Type.systemBars()).bottom;
                v.setPadding(0, 0, 0, bottom);
                return insets;
            }
        });
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(8), dp(16), dp(24));
        sv.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);

        buildRootCard();
        buildTapRotationCard();
        buildBypassCard();
        buildProfileCard();
        buildDnsCard();
        buildZramCard();
        buildRamCard();
        buildSleepCard();
        buildRestoreCard();
        domainHolder = new LinearLayout(this);
        domainHolder.setOrientation(LinearLayout.VERTICAL);
        root.addView(domainHolder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAll();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdown(); // tanpa interrupt: operasi zRAM tidak boleh terpotong
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ---------- kartu ----------

    private void buildRootCard() {
        LinearLayout c = card("Akses Root");
        rootStatus = body("Memeriksa…");
        c.addView(rootStatus);
        Button b = button("Periksa ulang");
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refreshAll();
            }
        });
        c.addView(b);
    }

    private void buildTapRotationCard() {
        LinearLayout c = card("Tap Rotation");
        c.addView(body("Matikan tombol saran rotasi layar. Auto-rotate dan sensor tidak diubah."));
        tapSwitch = new Switch(this);
        tapSwitch.setText("Nonaktifkan Tap Rotation");
        tapSwitch.setTextColor(textColor());
        tapSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                if (suppress) return;
                TapRotation.Outcome o = TapRotation.apply(SenzaAddonsActivity.this, checked);
                suppress = true;
                tapSwitch.setChecked(TapRotation.isDisabled(SenzaAddonsActivity.this));
                suppress = false;
                setStatus(tapStatus, o.status, o.info);
            }
        });
        c.addView(tapSwitch);
        tapStatus = body("");
        c.addView(tapStatus);
    }

    private void buildBypassCard() {
        LinearLayout c = card("Bypass Charging");
        c.addView(body("Node: " + BypassCharging.NODE));
        bypassSwitch = new Switch(this);
        bypassSwitch.setText("Aktifkan Bypass Charging");
        bypassSwitch.setTextColor(textColor());
        bypassSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, final boolean checked) {
                if (suppress) return;
                bypassSwitch.setEnabled(false);
                io.execute(new Runnable() {
                    @Override
                    public void run() {
                        final BypassCharging.State s = BypassCharging.apply(SenzaAddonsActivity.this, checked);
                        ui.post(new Runnable() {
                            @Override
                            public void run() {
                                showBypass(s);
                            }
                        });
                    }
                });
            }
        });
        c.addView(bypassSwitch);
        bypassStatus = body("");
        c.addView(bypassStatus);
    }

    private void showBypass(BypassCharging.State s) {
        suppress = true;
        bypassSwitch.setEnabled(s.status == Status.ENABLED || s.status == Status.DISABLED);
        bypassSwitch.setChecked(s.status == Status.ENABLED);
        suppress = false;
        setStatus(bypassStatus, s.status, s.info);
    }

    private void refreshAll() {
        TapRotation.Outcome t = TapRotation.current(this);
        suppress = true;
        tapSwitch.setChecked(t.status == Status.ENABLED);
        suppress = false;
        setStatus(tapStatus, t.status, t.info);
        refreshDns();
        refreshRestore();

        io.execute(new Runnable() {
            @Override
            public void run() {
                final boolean rootOk = RootShell.isRootAvailable();
                final String err = rootOk ? "" : RootShell.lastError();
                final BypassCharging.State s = BypassCharging.read();
                final Zram.Info z = Zram.read();
                final SleepMode.Info sm = SleepMode.status(SenzaAddonsActivity.this);
                final List<CpuGpu.Domain> domains = CpuGpu.discover();
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        if (rootOk) {
                            setStatus(rootStatus, Status.ENABLED, "Root tersedia (uid 0)");
                        } else {
                            setStatus(rootStatus, Status.PERMISSION_DENIED,
                                    "Root ditolak. Di KernelSU Next beri izin root ke Settings (system, UID 1000)."
                                            + (err.isEmpty() ? "" : " [" + err + "]"));
                        }
                        showBypass(s);
                        lastDomains = domains;
                        showDomains(domains, rootOk);
                        showProfile(domains, rootOk);
                        showZram(z);
                        showSleep(sm);
                    }
                });
            }
        });
    }

    // ---------- Mode Performa ----------

    private void buildProfileCard() {
        LinearLayout c = card("Mode Performa");
        c.addView(body("Mengatur batas frekuensi CPU & GPU. Seimbang = nilai bawaan perangkat."));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        for (int i = 0; i < Profile.NAMES.length; i++) {
            final int idx = i;
            Button b = button(Profile.NAMES[i]);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    runProfile(idx);
                }
            });
            row.addView(b, lp);
        }
        c.addView(row);
        profileStatus = body("");
        c.addView(profileStatus);
    }

    private void runProfile(final int idx) {
        profileStatus.setText("Memproses…");
        profileStatus.setTextColor(textColor());
        final List<CpuGpu.Domain> snapshot = lastDomains;
        io.execute(new Runnable() {
            @Override
            public void run() {
                final CpuGpu.Outcome o = Profile.apply(SenzaAddonsActivity.this, snapshot, idx);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        setStatus(profileStatus, o.status, o.msg);
                        refreshAll();
                    }
                });
            }
        });
    }

    private void showProfile(List<CpuGpu.Domain> domains, boolean rootOk) {
        if (domains.isEmpty()) {
            setStatus(profileStatus, rootOk ? Status.UNSUPPORTED : Status.PERMISSION_DENIED,
                    rootOk ? "Kernel tidak melaporkan daftar frekuensi." : "Butuh akses root.");
            return;
        }
        int cur = Profile.detect(this, domains);
        if (cur == Profile.CUSTOM) {
            setStatus(profileStatus, Status.DISABLED, "Profil aktif: Kustom (diatur manual)");
        } else {
            setStatus(profileStatus, Status.ENABLED, "Profil aktif: " + Profile.NAMES[cur]);
        }
    }

    // ---------- zRAM ----------

    private void buildZramCard() {
        LinearLayout c = card("zRAM");
        c.addView(body("Ubah ukuran swap terkompresi (zram0). Butuh root."));
        List<String> sizes = new ArrayList<String>();
        sizes.add("6 GB");
        sizes.add("7 GB");
        sizes.add("8 GB");
        zramSpinner = spinner(sizes, 0);
        c.addView(zramSpinner);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        zramApply = button("Terapkan");
        zramRestore = button("Kembalikan bawaan");
        row.addView(zramApply, lp);
        row.addView(zramRestore, lp);
        c.addView(row);
        zramStatus = body("");
        c.addView(zramStatus);

        zramApply.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final long bytes = (6L + zramSpinner.getSelectedItemPosition()) * 1024L * 1024L * 1024L;
                confirmZram("Ubah zRAM ke " + Zram.gb(bytes) + "?", new Runnable() {
                    @Override
                    public void run() {
                        runZram(false, bytes);
                    }
                });
            }
        });
        zramRestore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmZram("Kembalikan zRAM ke ukuran bawaan?", new Runnable() {
                    @Override
                    public void run() {
                        runZram(true, 0);
                    }
                });
            }
        });
    }

    private void confirmZram(String title, final Runnable go) {
        new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage("Swap dimatikan sementara dan dibuat ulang. Isi zRAM dipindah ke RAM; jika RAM hampir penuh "
                        + "proses bisa lambat atau aplikasi tertutup. Tutup aplikasi berat dulu.")
                .setPositiveButton("Lanjut", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        go.run();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void runZram(final boolean restore, final long bytes) {
        zramApply.setEnabled(false);
        zramRestore.setEnabled(false);
        zramStatus.setText("Memproses… (bisa beberapa detik)");
        zramStatus.setTextColor(textColor());
        io.execute(new Runnable() {
            @Override
            public void run() {
                final Zram.Info r = restore ? Zram.restoreOriginal(SenzaAddonsActivity.this)
                        : Zram.apply(SenzaAddonsActivity.this, bytes);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        zramApply.setEnabled(true);
                        zramRestore.setEnabled(true);
                        setStatus(zramStatus, r.status, r.msg);
                    }
                });
            }
        });
    }

    private void showZram(Zram.Info z) {
        boolean ok = z.status == Status.ENABLED || z.status == Status.DISABLED;
        zramApply.setEnabled(ok);
        zramRestore.setEnabled(ok);
        setStatus(zramStatus, z.status, z.msg);
    }

    // ---------- Bersihkan latar belakang ----------

    private void buildRamCard() {
        LinearLayout c = card("Bersihkan Latar Belakang");
        c.addView(body("Menutup proses latar belakang yang aman dihentikan (am kill-all)."));
        final Button b = button("Bersihkan sekarang");
        c.addView(b);
        ramStatus = body("");
        c.addView(ramStatus);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                b.setEnabled(false);
                ramStatus.setText("Memproses…");
                ramStatus.setTextColor(textColor());
                io.execute(new Runnable() {
                    @Override
                    public void run() {
                        final CpuGpu.Outcome o = Ram.killBackground();
                        ui.post(new Runnable() {
                            @Override
                            public void run() {
                                if (isDestroyed()) return;
                                b.setEnabled(true);
                                setStatus(ramStatus, o.status, o.msg);
                            }
                        });
                    }
                });
            }
        });
    }

    // ---------- Mode Tidur ----------

    private static final int[] SLEEP_DELAYS = {30, 60, 300};

    private void buildSleepCard() {
        LinearLayout c = card("Mode Tidur");
        c.addView(body("Saat layar mati, semua app pihak ketiga ditutup kecuali whitelist. "
                + "App yang ditutup tidak bisa menampilkan notifikasi sampai dibuka lagi."));
        sleepSwitch = new Switch(this);
        sleepSwitch.setText("Aktifkan Mode Tidur");
        sleepSwitch.setTextColor(textColor());
        c.addView(sleepSwitch);

        c.addView(body("Jeda setelah layar mati"));
        List<String> labels = new ArrayList<String>();
        labels.add("30 detik");
        labels.add("1 menit");
        labels.add("5 menit");
        int cur = 1;
        for (int i = 0; i < SLEEP_DELAYS.length; i++) {
            if (SLEEP_DELAYS[i] == SleepMode.delaySeconds(this)) cur = i;
        }
        sleepDelay = spinner(labels, cur);
        c.addView(sleepDelay);
        sleepDelay.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                if (!sleepInit) {
                    sleepInit = true;
                    return;
                }
                SleepMode.saveDelay(SenzaAddonsActivity.this, SLEEP_DELAYS[pos]);
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });

        sleepWl = button("Whitelist");
        c.addView(sleepWl);
        sleepWl.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openWhitelist();
            }
        });
        sleepStatus = body("");
        c.addView(sleepStatus);

        sleepSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, final boolean checked) {
                if (suppress) return;
                if (!checked) {
                    runSleep(false);
                    return;
                }
                suppress = true;
                sleepSwitch.setChecked(false);
                suppress = false;
                new android.app.AlertDialog.Builder(SenzaAddonsActivity.this)
                        .setTitle("Aktifkan Mode Tidur?")
                        .setMessage("Semua app pihak ketiga di luar whitelist akan ditutup paksa setiap layar mati. "
                                + "Masukkan ke whitelist: app VPN, jam alarm, pemutar musik, dan app pesan yang harus "
                                + "tetap menerima notifikasi. Keyboard, launcher, accessibility, dialer, SMS, dan "
                                + "manager root dilindungi otomatis.")
                        .setPositiveButton("Aktifkan", new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int w) {
                                runSleep(true);
                            }
                        })
                        .setNegativeButton("Batal", null)
                        .show();
            }
        });
        updateWlLabel();
    }

    private void updateWlLabel() {
        sleepWl.setText("Whitelist (" + SleepMode.whitelist(this).size() + " app)");
    }

    private void runSleep(final boolean enable) {
        sleepSwitch.setEnabled(false);
        sleepStatus.setText("Memproses…");
        sleepStatus.setTextColor(textColor());
        io.execute(new Runnable() {
            @Override
            public void run() {
                final SleepMode.Info i = enable ? SleepMode.enable(SenzaAddonsActivity.this)
                        : SleepMode.disable(SenzaAddonsActivity.this);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        sleepSwitch.setEnabled(true);
                        showSleep(i);
                    }
                });
            }
        });
    }

    private void showSleep(SleepMode.Info i) {
        suppress = true;
        sleepSwitch.setChecked(Prefs.get(this).getBoolean(SleepMode.P_ENABLED, false));
        suppress = false;
        setStatus(sleepStatus, i.status, i.msg);
        updateWlLabel();
    }

    private void openWhitelist() {
        sleepWl.setEnabled(false);
        io.execute(new Runnable() {
            @Override
            public void run() {
                final android.content.pm.PackageManager pm = getPackageManager();
                final List<android.content.pm.ApplicationInfo> apps = new ArrayList<android.content.pm.ApplicationInfo>();
                for (android.content.pm.ApplicationInfo a : pm.getInstalledApplications(0)) {
                    if ((a.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0
                            && !a.packageName.equals(getPackageName())) {
                        apps.add(a);
                    }
                }
                final java.util.Map<String, String> labelOf = new java.util.HashMap<String, String>();
                for (android.content.pm.ApplicationInfo a : apps) {
                    labelOf.put(a.packageName, String.valueOf(a.loadLabel(pm)));
                }
                java.util.Collections.sort(apps, new java.util.Comparator<android.content.pm.ApplicationInfo>() {
                    @Override
                    public int compare(android.content.pm.ApplicationInfo x, android.content.pm.ApplicationInfo y) {
                        return labelOf.get(x.packageName).compareToIgnoreCase(labelOf.get(y.packageName));
                    }
                });
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        sleepWl.setEnabled(true);
                        showWhitelistDialog(apps, labelOf);
                    }
                });
            }
        });
    }

    private void showWhitelistDialog(final List<android.content.pm.ApplicationInfo> apps,
                                     java.util.Map<String, String> labelOf) {
        if (apps.isEmpty()) {
            setStatus(sleepStatus, Status.UNSUPPORTED, "Tidak ada app pihak ketiga terpasang.");
            return;
        }
        final java.util.Set<String> saved = SleepMode.whitelist(this);
        final CharSequence[] items = new CharSequence[apps.size()];
        final boolean[] checked = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            String pkg = apps.get(i).packageName;
            items[i] = labelOf.get(pkg);
            checked[i] = saved.contains(pkg);
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Whitelist Mode Tidur")
                .setMultiChoiceItems(items, checked, new android.content.DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("Simpan", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        java.util.Set<String> result = new java.util.HashSet<String>(saved);
                        for (int i = 0; i < apps.size(); i++) {
                            String pkg = apps.get(i).packageName;
                            if (checked[i]) result.add(pkg);
                            else result.remove(pkg);
                        }
                        SleepMode.saveWhitelist(SenzaAddonsActivity.this, result);
                        updateWlLabel();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ---------- Pulihkan saat boot ----------

    private void buildRestoreCard() {
        LinearLayout c = card("Pulihkan Saat Boot");
        c.addView(body("Menerapkan ulang zRAM, batas CPU/GPU, dan Bypass Charging yang terakhir Anda atur "
                + "setelah perangkat menyala. Tap Rotation dan DNS tersimpan otomatis oleh sistem."));
        restoreSwitch = new Switch(this);
        restoreSwitch.setText("Aktifkan pemulihan saat boot");
        restoreSwitch.setTextColor(textColor());
        restoreSwitch.setChecked(Restore.enabled(this));
        restoreSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                Prefs.get(SenzaAddonsActivity.this).edit().putBoolean(Restore.PREF_ENABLED, checked).apply();
            }
        });
        c.addView(restoreSwitch);
        final Button b = button("Pulihkan sekarang");
        c.addView(b);
        restoreStatus = body("");
        c.addView(restoreStatus);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                b.setEnabled(false);
                restoreStatus.setText("Memproses…");
                restoreStatus.setTextColor(textColor());
                io.execute(new Runnable() {
                    @Override
                    public void run() {
                        final String r = Restore.run(SenzaAddonsActivity.this, false);
                        ui.post(new Runnable() {
                            @Override
                            public void run() {
                                if (isDestroyed()) return;
                                b.setEnabled(true);
                                restoreStatus.setText("Hasil: " + r);
                                restoreStatus.setTextColor(textColor());
                                refreshAll();
                            }
                        });
                    }
                });
            }
        });
    }

    private void refreshRestore() {
        String last = Prefs.get(this).getString("restore_last", null);
        restoreStatus.setText(last == null ? "Belum pernah berjalan." : "Terakhir: " + last);
        restoreStatus.setTextColor(night ? 0xFFAEAEB2 : 0xFF3C3C43);
    }

    // ---------- DNS ----------

    private void buildDnsCard() {
        LinearLayout c = card("DNS (Private DNS)");
        c.addView(body("Memakai DNS-over-TLS. Jika hostname tidak bisa dijangkau, pilih Otomatis untuk memulihkan."));
        dnsSpinner = spinner(java.util.Arrays.asList(Dns.options()), 0);
        c.addView(dnsSpinner);
        Button b = button("Terapkan");
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int pos = dnsSpinner.getSelectedItemPosition();
                if (pos < 0) return;
                Dns.Outcome o = Dns.apply(SenzaAddonsActivity.this, pos);
                setStatus(dnsStatus, o.status, o.info);
                if (o.index >= 0) dnsSpinner.setSelection(o.index);
            }
        });
        c.addView(b);
        dnsStatus = body("");
        c.addView(dnsStatus);
    }

    private void refreshDns() {
        Dns.Outcome o = Dns.current(this);
        if (o.index >= 0) dnsSpinner.setSelection(o.index);
        setStatus(dnsStatus, o.status, o.info);
    }

    // ---------- CPU / GPU ----------

    private void showDomains(List<CpuGpu.Domain> domains, boolean rootOk) {
        domainHolder.removeAllViews();
        if (domains.isEmpty()) {
            LinearLayout c = cardIn(domainHolder, "CPU / GPU");
            TextView st = body("");
            c.addView(st);
            if (!rootOk) {
                setStatus(st, Status.PERMISSION_DENIED, "Butuh akses root untuk membaca frekuensi.");
            } else {
                setStatus(st, Status.UNSUPPORTED,
                        "Kernel tidak melaporkan daftar frekuensi (cpufreq policy / devfreq GPU).");
            }
            return;
        }
        for (CpuGpu.Domain d : domains) addDomainCard(d);
    }

    private void addDomainCard(final CpuGpu.Domain d) {
        LinearLayout c = cardIn(domainHolder, d.title);
        final TextView cur = body("Saat ini: " + d.summary());
        c.addView(cur);

        final List<String> labels = new ArrayList<String>();
        for (Long f : d.freqs) labels.add(d.mhz(f));

        final Spinner sMin = spinner(labels, d.freqs.indexOf(d.min));
        final Spinner sMax = spinner(labels, d.freqs.indexOf(d.max));
        c.addView(body("Frekuensi minimum"));
        c.addView(sMin);
        c.addView(body("Frekuensi maksimum"));
        c.addView(sMax);

        final Spinner sGov;
        if (!d.govs.isEmpty()) {
            sGov = spinner(d.govs, d.govs.indexOf(d.gov));
            c.addView(body("Governor"));
            c.addView(sGov);
        } else {
            sGov = null;
        }

        final TextView st = body("");
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final Button apply = button("Terapkan");
        final Button reset = button("Reset");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(apply, lp);
        row.addView(reset, lp);
        c.addView(row);
        c.addView(st);

        apply.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final int iMin = sMin.getSelectedItemPosition();
                final int iMax = sMax.getSelectedItemPosition();
                if (iMin < 0 || iMax < 0) return;
                final String gov = (sGov == null || sGov.getSelectedItemPosition() < 0) ? null
                        : d.govs.get(sGov.getSelectedItemPosition());
                runDomain(st, cur, d, new DomainJob() {
                    @Override
                    public CpuGpu.Outcome run() {
                        return CpuGpu.apply(SenzaAddonsActivity.this, d, d.freqs.get(iMin), d.freqs.get(iMax), gov);
                    }
                });
            }
        });
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runDomain(st, cur, d, new DomainJob() {
                    @Override
                    public CpuGpu.Outcome run() {
                        return CpuGpu.reset(SenzaAddonsActivity.this, d);
                    }
                });
            }
        });
    }

    private interface DomainJob {
        CpuGpu.Outcome run();
    }

    private void runDomain(final TextView st, final TextView cur, final CpuGpu.Domain d, final DomainJob job) {
        st.setText("Memproses…");
        st.setTextColor(textColor());
        io.execute(new Runnable() {
            @Override
            public void run() {
                final CpuGpu.Outcome o = job.run();
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        cur.setText("Saat ini: " + d.summary());
                        setStatus(st, o.status, o.msg);
                    }
                });
            }
        });
    }

    // ---------- helper UI ----------

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private int textColor() {
        return night ? 0xFFFFFFFF : 0xFF000000;
    }

    private LinearLayout card(String title) {
        return cardIn(root, title);
    }

    private LinearLayout cardIn(LinearLayout parent, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable g = new GradientDrawable();
        g.setColor(night ? 0xFF1C1C1E : 0xFFFFFFFF);
        g.setCornerRadius(dp(20));
        c.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        parent.addView(c, lp);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(17);
        t.setTextColor(textColor());
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        c.addView(t);
        return c;
    }

    private TextView body(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        t.setTextColor(night ? 0xFFAEAEB2 : 0xFF3C3C43);
        t.setPadding(0, dp(6), 0, dp(2));
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        return b;
    }

    private Spinner spinner(List<String> items, int selected) {
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad);
        if (selected >= 0) sp.setSelection(selected);
        return sp;
    }

    private void setStatus(TextView t, Status s, String info) {
        t.setText("Status: " + s.label + (info == null || info.isEmpty() ? "" : "\n" + info));
        t.setTextColor(s.color);
    }
}
