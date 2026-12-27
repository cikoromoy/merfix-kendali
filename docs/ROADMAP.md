# Roadmap Merfix Kendali

Aplikasi Android pribadi untuk mengunci dan memantau HP anak dari HP orang tua.
Tidak diunggah ke Play Store; dipasang manual (ADB) dan dijadikan Device Owner di HP anak.

## Stack
- Kotlin + Jetpack Compose (minSdk 26, target 35)
- DevicePolicyManager (Device Owner), UsageStatsManager, Fused Location, WorkManager, Room
- Firebase paket Spark (gratis): Auth (email untuk orang tua, anonim untuk anak) dan Firestore.
  Tanpa Cloud Functions / FCM; notifikasi ke orang tua dicek sendiri oleh HP orang tua (WorkManager ±15 menit + realtime saat aplikasi terbuka).

## Tahap
Rincian tiap tahap: [1](TAHAP-1-FONDASI.md) · [2](TAHAP-2-KUNCI-HP.md) · [3](TAHAP-3-ANTI-AKAL.md) · [4](TAHAP-4-KONTROL-APLIKASI.md) · [5](TAHAP-5-JADWAL-BATAS-WAKTU.md) · [6](TAHAP-6-PEMANTAUAN.md)

1. **Fondasi** ✅ (branch `tahap-1-fondasi`)
   - Satu APK, dua mode (Orang tua / Anak), mode anak terkunci setelah dipasangkan
   - Login orang tua (email), login anonim HP anak
   - Pairing lewat QR / kode 6 digit (berlaku 10 menit, sekali pakai)
   - Daftar HP anak realtime + status Device Owner + terakhir aktif
   - DeviceAdminReceiver + panduan `dpm set-device-owner`
   - Aturan keamanan Firestore
2. **Kunci HP** ✅ (branch `tahap-2-kunci-hp`) — perintah kunci/buka realtime (Firestore listener), mode kiosk (`setLockTaskPackages` + `startLockTask`), layar kunci di HP anak
3. **Anti-akal-akalan** ✅ (branch `tahap-3-anti-akal`) — restriction (factory reset, safe mode, add user, debugging, unknown sources), foreground service, BOOT_COMPLETED, abaikan optimasi baterai
4. **Kontrol aplikasi** ✅ (branch `tahap-4-kontrol-aplikasi`) — blokir/buka aplikasi (`setPackagesSuspended`), persetujuan install (ACTION_PACKAGE_ADDED → bekukan → Izinkan/Tolak → uninstall otomatis), notifikasi di HP orang tua tanpa server
- **Tambahan: Bekukan semua aplikasi saat terkunci** ✅ — game/video berhenti, audio diambil alih layar kunci; dibuka lagi saat kunci dilepas (`AppGuard.freezeForLock`, `AppPrefs.lockFrozen`)
- **Tambahan: Mode Lengkap / Ringan** ✅ — per HP anak; Mode Ringan hanya kunci (manual & saat charge) + blokir safe mode, tanpa persetujuan install & pembatasan Setelan (`policy.mode`)
- **Tambahan: Update jarak jauh** ✅ — tombol "Update aplikasi ke versi terbaru" di HP orang tua; HP anak mengunduh APK dari GitHub Releases dan memasangnya sendiri (Device Owner, `update/SelfUpdater`)
- **Tambahan: Izin sementara (5–60 menit)** ✅ — "Kelola aplikasi" (hapus data/force stop/uninstall) dan "Update aplikasi" (USB debugging), durasi dipilih di HP orang tua
- **Tambahan: Kunci saat di-charge** ✅ — sakelar di HP orang tua; HP anak terkunci otomatis selama tercolok charger dan terbuka lagi saat dicabut (`lock/ChargingMonitor`)
5. **Jadwal & batas waktu** — jadwal kunci, batas waktu layar harian, tombol "Minta izin/tambah waktu", aturan offline (Room)
6. **Pemantauan** — laporan pemakaian aplikasi, lokasi, baterai, notifikasi HP lama offline

## Struktur Firestore
```
pairings/{kode}   parentUid, claimedBy, createdAt, expiresAt
devices/{childUid} parentUid, pairingCode, name, model, androidVersion,
                   isDeviceOwner, appVersion, lastSeen, pairedAt,
                   lock { locked, reason, by, at }      ← ditulis orang tua
                   lockApplied, lockAppliedAt           ← ditulis HP anak
                   policy { allowDebuggingUntil, allowAppsControlUntil,
                            lockWhileCharging, by, at } ← ditulis orang tua
                   charging, updateStatus { state, message, at } ← ditulis HP anak
                   policy.updateRequestedAt, policy.mode (full|light) ← perintah dari orang tua
                   security { deviceOwner, restrictions[], uninstallBlocked,
                              debuggingAllowed, debuggingAllowedUntil,
                              batteryUnrestricted }        ← ditulis HP anak
                   pendingApps                          ← ditulis HP anak
devices/{childUid}/apps/{pkg}
                   label, versionName, installedAt, isSystem, isStore, protected,
                   requestedAt                          ← ditulis HP anak
                   status (allowed|blocked|pending|rejected), decidedAt
                                                        ← pending dibuat HP anak, sisanya orang tua
```
