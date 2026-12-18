# Tahap 3 — Anti-akal-akalan

Branch: `tahap-3-anti-akal`

## Tujuan
Aplikasi tidak bisa dimatikan, dicopot, atau diakali oleh anak yang paham teknologi.
Setelah tahap ini selesai, aplikasi sudah layak dipakai sehari-hari.

## Pekerjaan
### Restriction Device Owner (`dpm.addUserRestriction`)
- [ ] `DISALLOW_FACTORY_RESET`
- [ ] `DISALLOW_SAFE_BOOT`
- [ ] `DISALLOW_ADD_USER`, `DISALLOW_REMOVE_USER`
- [ ] `DISALLOW_DEBUGGING_FEATURES` (bisa dibuka sementara dari HP orang tua untuk update APK)
- [ ] `DISALLOW_INSTALL_UNKNOWN_SOURCES` / `_GLOBALLY`
- [ ] `DISALLOW_APPS_CONTROL` (tidak bisa hapus data / force stop aplikasi)
- [ ] `DISALLOW_USB_FILE_TRANSFER` (opsional)
- [ ] `setUninstallBlocked(admin, packageName, true)`
- [ ] `DISALLOW_CONFIG_DATE_TIME` (supaya jadwal di Tahap 5 tidak diakali dengan ganti jam)

### Selalu hidup
- [ ] `GuardService`: foreground service (tipe `specialUse`) dengan notifikasi senyap prioritas rendah
- [ ] Pindahkan `CommandListener` dari Tahap 2 ke service ini
- [ ] `BootReceiver` (`BOOT_COMPLETED`, `LOCKED_BOOT_COMPLETED`) → start service
- [ ] Minta pengecualian optimasi baterai; sebagai Device Owner bisa lewat `setPermittedAccessibilityServices`/`setPermissionGrantState` untuk izin yang dibutuhkan tanpa dialog
- [ ] Heartbeat berkala tiap 15 menit lewat WorkManager

### Remote dari HP orang tua
- [ ] Halaman "Keamanan" di detail HP anak: status setiap restriction
- [ ] Tombol "Izinkan update aplikasi 15 menit" (buka debugging sementara)

### Panduan per merek
- [ ] Catatan autostart / battery saver untuk Xiaomi, Oppo, Vivo, Samsung di README

## Kriteria selesai
- Tidak ada menu di Setelan yang bisa menghentikan aplikasi
- Safe mode dan factory reset dari menu Setelan tidak tersedia
- Setelah restart, service jalan sendiri tanpa membuka aplikasi
- HP orang tua menampilkan "offline" kalau heartbeat lewat 30 menit
