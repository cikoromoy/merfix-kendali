# CLAUDE.md — Merfix Kendali

Panduan untuk Claude Code saat bekerja di repo ini.

## Tentang proyek
Aplikasi Android **pribadi** (tidak masuk Play Store) untuk mengunci dan memantau HP anak dari HP orang tua.
Satu APK, dua mode: **Orang tua** dan **Anak**. HP anak dijadikan **Device Owner** lewat ADB.
Setiap fitur harus tahan terhadap upaya mematikan atau melewati aplikasi.
Catatan celah/keterbatasan disimpan di `docs/private/` (tidak di-commit; repo ini publik).

## Stack
- Kotlin + Jetpack Compose, minSdk 26, targetSdk/compileSdk 35, package `com.merfix.kendali`
- Navigasi sederhana berbasis state di `MainActivity.kt` (tanpa navigation-compose)
- Firebase paket **Spark (gratis)**: Auth (email = orang tua, anonim = anak) dan Firestore saja.
  Tidak ada Cloud Functions / FCM. Notifikasi ke orang tua = HP orang tua mengecek sendiri (WorkManager).
- Device Owner via `admin/KendaliAdminReceiver.kt` dan `admin/DeviceOwnerHelper.kt`

## Struktur kode
```
app/src/main/java/com/merfix/kendali/
  MainActivity.kt        root + pemilihan layar
  KendaliApp.kt          Application, memegang AppPrefs
  apps/                  AppGuard (sinkron, suspend, uninstall), AppInventory
  admin/                 DeviceAdminReceiver, helper DevicePolicyManager
  data/                  AppPrefs, model, repository Firestore
  guard/                 GuardService (foreground), CommandListener, PolicyEnforcer, BootReceiver
  lock/                  LockController (listener + status kunci) dan LockActivity (kiosk)
  messaging/             notifikasi di HP orang tua: RequestNotifier, PendingRequestWorker, tombol aksi
  update/                SelfUpdater: update aplikasi di HP anak atas perintah orang tua (unduh dari Releases)
  ui/parent/             layar HP orang tua
  ui/child/              layar HP anak
  util/                  QR, format waktu
firestore.rules          aturan keamanan (deploy: firebase deploy --only firestore:rules)
docs/                    rencana per tahap
```

## Aturan kerja
- Kerjakan per tahap sesuai `docs/TAHAP-N-*.md`; satu branch per tahap (`tahap-N-...`).
- Setiap perubahan struktur Firestore → perbarui `firestore.rules` dan bagian "Struktur Firestore" di `docs/ROADMAP.md`.
- Teks UI dalam Bahasa Indonesia. Nama aplikasi yang tampil di HP: **Peralatan** (package tetap `com.merfix.kendali`).
- Uji fitur Device Owner dengan build **debug** (testOnly) supaya bisa dicabut: lihat README.
- Jangan commit `app/google-services.json` atau isi `docs/private/`.
- Repo ini **publik**: jangan menulis celah keamanan, cara melewati kunci, atau data pribadi di file yang di-commit.
- Mode anak tidak boleh bisa diganti dari UI setelah dipasangkan.
- HP anak harus tetap menjalankan aturan terakhir saat offline (mulai Tahap 5 disimpan di Room).
- Perintah baru dari orang tua = field baru di `devices/{id}` yang dibaca `CommandListener`;
  tambahkan juga ke `parentSendsCommand()` dan daftar terlarang di `childUpdatesStatus()` pada rules.
- Jangan pernah memblokir USB debugging di build debug (lihat `PolicyEnforcer`).
- Rilis: push ke `main` → workflow `release-apk.yml` membuat APK release bertanda tangan + GitHub Release
  (link tetap `releases/latest/download/merfix-kendali.apk`). Keystore release ada di `signing/` — jangan pernah diganti atau dihapus.
- Setiap HP anak punya `policy.mode` (`full` | `light`). Fitur baru yang membatasi HP anak harus
  dilepas di Mode Ringan kecuali yang melindungi aplikasi ini sendiri (safe mode, uninstall).
- Setiap perubahan `firestore.rules` harus dipublish ulang oleh pemilik (copy-paste di console) —
  beri tahu pemilik dan sertakan versi lengkapnya, dengan `GANTI_DENGAN_UID_ORANG_TUA` sudah diganti
  UID akun orang tua (UID tidak ditulis di repo; tanyakan ke pemilik kalau belum diketahui).
- Commit yang hanya mengubah dokumentasi: tambahkan `[skip ci]` di pesan commit supaya tidak memicu rilis.
- Jangan menambah fitur yang butuh paket Blaze (Cloud Functions, dll.): pemilik tidak mau risiko tagihan.

## Perintah
```bash
./gradlew assembleDebug
adb install -t app/build/outputs/apk/debug/app-debug.apk
adb shell dpm set-device-owner com.merfix.kendali/.admin.KendaliAdminReceiver
adb shell dpm remove-active-admin com.merfix.kendali/.admin.KendaliAdminReceiver   # debug saja
```
