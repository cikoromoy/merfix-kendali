# Tahap 3 — Anti-akal-akalan ✅

Branch: `tahap-3-anti-akal`

## Tujuan
Aplikasi tidak bisa dimatikan, dicopot, atau diakali oleh anak yang paham teknologi.
Setelah tahap ini selesai, aplikasi sudah layak dipakai sehari-hari.

## Pekerjaan
### Restriction Device Owner (`dpm.addUserRestriction`)
- [x] `DISALLOW_FACTORY_RESET`
- [x] `DISALLOW_SAFE_BOOT`
- [x] `DISALLOW_ADD_USER`, `DISALLOW_REMOVE_USER`
- [x] `DISALLOW_DEBUGGING_FEATURES` hanya di build release; bisa dibuka sementara (maks 2 jam) dari HP orang tua
- [x] `DISALLOW_INSTALL_UNKNOWN_SOURCES` / `_GLOBALLY`
- [x] `DISALLOW_APPS_CONTROL` (tidak bisa hapus data / force stop aplikasi)
- [ ] `DISALLOW_USB_FILE_TRANSFER` (opsional, belum dipasang)
- [x] `setUninstallBlocked(admin, packageName, true)`
- [x] `DISALLOW_CONFIG_DATE_TIME` (supaya jadwal di Tahap 5 tidak diakali dengan ganti jam)

### Selalu hidup
- [x] `guard/GuardService`: foreground service (tipe `specialUse`) dengan notifikasi senyap prioritas minimum
- [x] `guard/CommandListener` (satu listener untuk `lock` + `policy`) dijalankan oleh service
- [x] `guard/BootReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`) → start service + terapkan kunci
- [x] Tombol "Izinkan berjalan di latar belakang" (pengecualian optimasi baterai) di HP anak; izin notifikasi diberikan otomatis lewat `setPermissionGrantState`
- [x] Heartbeat + laporan keamanan tiap 15 menit dari loop di GuardService (tanpa WorkManager); kebijakan diterapkan ulang tiap menit

### Remote dari HP orang tua
- [x] Bagian "Keamanan" (bisa dibuka-tutup) di kartu HP anak: status setiap restriction
- [x] Tombol "Izinkan update aplikasi 15 menit" / "Cabut izin"

### Panduan per merek
- [x] Catatan autostart / battery saver per merek di README

## Kriteria selesai
- Tidak ada menu di Setelan yang bisa menghentikan aplikasi
- Safe mode dan factory reset dari menu Setelan tidak tersedia
- Setelah restart, service jalan sendiri tanpa membuka aplikasi
- HP orang tua menampilkan "offline" kalau heartbeat lewat 30 menit

## Catatan hasil
- Struktur baru: `policy { allowDebuggingUntil, by, at }` (orang tua) dan `security {…}` (laporan HP anak).
  Rules: orang tua hanya boleh mengubah `lock` dan `policy`; izin debugging maksimal 2 jam ke depan.
- Build **debug**: USB debugging sengaja selalu terbuka supaya Device Owner bisa dicabut saat pengembangan.
  Build **release**: USB debugging tertutup kecuali diizinkan dari HP orang tua.
- Batasan yang tetap ada: reset pabrik lewat tombol fisik (recovery mode) tidak bisa diblokir aplikasi.
  Setelah reset, HP terkunci FRP akun Google, dan aplikasi hilang; HP orang tua akan melihat HP anak "Offline".
