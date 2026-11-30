# SenzaAddons17 — Tahap 6

Modul `classes5.dex` untuk menu "Senza Addon's" di TranSettings.apk.
Nama class tetap `com.senza.addons.SenzaAddonsActivity`, jadi manifest tidak perlu diubah.

## Isi Tahap 2
- Kartu Akses Root (cek uid 0 lewat su)
- A. Tap Rotation — Settings.Secure `show_rotation_suggestions`, nilai asli disimpan & dipulihkan
- G. Bypass Charging — `/sys/devices/platform/charger/bypass_charger`, tulis lalu baca ulang
- D. CPU & GPU — frekuensi min/max + governor, hanya nilai yang dilaporkan kernel; tombol Reset

- Tahap 3 — Mode Performa: Hemat Daya (max ≈60% daftar frekuensi), Seimbang (nilai bawaan), Performa (min ≈60%, max tertinggi); profil aktif dihitung dari nilai live
- Tahap 3 — DNS: Otomatis / Mati / Cloudflare / Google / Quad9 / AdGuard lewat Private DNS (DoT), diverifikasi baca ulang. OpenDNS belum dimasukkan (hostname DoT-nya belum terverifikasi)
- Tahap 4 — zRAM 6/7/8 GB: swapoff → reset → disksize → mkswap → swapon, algoritma kompresi dipertahankan, diverifikasi dari disksize + /proc/swaps; gagal di tengah = ukuran lama dipulihkan; tombol Kembalikan bawaan
- Tahap 4 — Bersihkan Latar Belakang: `am kill-all`, menampilkan RAM tersedia sebelum/sesudah
- Tahap 5 — Pulihkan Saat Boot: receiver BOOT_COMPLETED menerapkan ulang zRAM, batas CPU/GPU, dan Bypass Charging terakhir (hanya jika nilai berbeda; menunggu root hingga ~60 dtk). Ada saklar dan tombol "Pulihkan sekarang".
- Tahap 6 — Mode Tidur: daemon root `scripts/sleepd.sh` (diuji dengan simulasi) menutup app pihak ketiga (am force-stop) setelah layar mati melewati jeda 30 dtk / 1 mnt / 5 mnt, kecuali whitelist dan app yang dilindungi otomatis (keyboard aktif, launcher, accessibility, notification listener, dialer, SMS, manager root). Ikut dipulihkan saat boot. Kode `SleepScript.java` dihasilkan dari `.sh`: `python3 tools/gen_script.py`.
- Tahap 6 tidak mengubah manifest; cukup ganti `classes5.dex` pada APK Tahap 5.

## Build
1. Push isi folder ini ke repo GitHub (branch `main`).
2. Tunggu Actions "Build classes5.dex" selesai, unduh artifact `classes5-dex`.
3. Buat APK final (manifest + dex sekaligus, TIDAK ditandatangani):
   `python3 tools/patch_apk.py TranSettings.apk TranSettings_Tahap5.apk classes5.dex`
   Skrip ini menghapus ikon menu dan menambah receiver boot di manifest. Receiver hanya aman
   bersama classes5.dex Tahap 5 (berisi BootReceiver), jadi jangan pasang manifest baru dengan dex lama.
   Alternatif MT Manager: ganti `AndroidManifest.xml` DAN `classes5.dex` sekaligus
   (AndroidManifest_Tahap5.xml hanya cocok dengan TranSettings.apk yang Anda upload ke saya).
4. Jangan tanda tangani APK (sesuai aturan prompt).

## Syarat saat dipakai
- Beri izin root ke **Settings (system, UID 1000)** di KernelSU Next, kalau tidak, semua fitur sysfs berstatus Permission Denied.
