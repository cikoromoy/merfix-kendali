# Tahap 1 — Fondasi ✅

Branch: `tahap-1-fondasi`

## Tujuan
Dua HP sudah saling terhubung: HP orang tua bisa melihat HP anak yang sudah dipasangkan beserta statusnya.

## Yang dikerjakan
- [x] Proyek Kotlin + Compose (Gradle Kotlin DSL, version catalog, wrapper 8.14.3)
- [x] Pilihan mode saat pertama dibuka: HP Orang Tua / HP Anak
- [x] Mode anak permanen setelah pairing (disimpan di `AppPrefs`)
- [x] Login orang tua: email + kata sandi (masuk / buat akun)
- [x] Login anonim di HP anak saat pairing
- [x] Pairing QR + kode 6 digit, berlaku 10 menit, sekali pakai (transaksi Firestore)
- [x] Daftar HP anak realtime: nama, versi Android, versi aplikasi, status Device Owner, terakhir aktif
- [x] Hapus HP anak dari daftar
- [x] Heartbeat HP anak setiap aplikasi dibuka
- [x] `KendaliAdminReceiver` + panduan `dpm set-device-owner` di layar HP anak
- [x] Build debug `testOnly` supaya Device Owner bisa dicabut saat pengembangan
- [x] `firestore.rules`

## Cara uji
1. Setup Firebase sesuai README, taruh `google-services.json` di `app/`.
2. `./gradlew assembleDebug`, pasang di dua HP.
3. HP orang tua: buat akun → Tambah HP anak.
4. HP anak: pilih HP Anak → scan QR → HP anak muncul di daftar.
5. Jalankan `dpm set-device-owner` → buka aplikasi anak → Periksa lagi → status di HP orang tua berubah "Device Owner aktif".

## Catatan
- Heartbeat baru terkirim saat aplikasi anak dibuka. Pengiriman berkala di latar belakang masuk Tahap 3.
- Kalau data aplikasi anak dihapus, UID anonim berganti dan HP harus dipasangkan ulang. Di Tahap 3 penghapusan data diblokir.
