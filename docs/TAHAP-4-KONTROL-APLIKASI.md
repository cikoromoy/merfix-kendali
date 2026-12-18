# Tahap 4 — Kontrol aplikasi

Branch: `tahap-4-kontrol-aplikasi`

## Tujuan
Orang tua bisa memblokir aplikasi tertentu, dan setiap aplikasi baru yang dipasang anak harus disetujui dulu.

## Struktur Firestore (tambahan)
```
devices/{childUid}/apps/{packageName}
  label, versionName, installedAt, isSystem: Boolean,
  status: "allowed" | "blocked" | "pending",
  requestedAt, decidedAt
users/{parentUid}
  fcmTokens: [String]
```

## Pekerjaan
### HP anak
- [ ] Sinkron daftar aplikasi yang bisa dibuka (launcher apps) ke `apps/`
- [ ] Terapkan `status` lewat `dpm.setPackagesSuspended(admin, pkgs, suspended)`
- [ ] Receiver `ACTION_PACKAGE_ADDED`: aplikasi baru → langsung suspend → tulis `status: "pending"`
- [ ] `ACTION_PACKAGE_REMOVED`: hapus dokumen
- [ ] Status `blocked` hasil penolakan → uninstall senyap via `PackageInstaller.uninstall()` (diizinkan untuk Device Owner)
- [ ] Toko aplikasi bawaan merek (GetApps, App Market, Galaxy Store, dll.) ikut aturan yang sama
- [ ] Aplikasi sistem penting (Telepon, Setelan, Kendali sendiri) tidak boleh diblokir

### HP orang tua
- [ ] Halaman "Aplikasi": daftar + toggle izinkan/blokir + filter
- [ ] Notifikasi "Permintaan install baru" dengan tombol **Izinkan** / **Tolak**
- [ ] Simpan FCM token di `users/{parentUid}`

### Cloud Functions (`functions/`, TypeScript)
- [ ] Trigger `onDocumentCreated(devices/{id}/apps/{pkg})` dengan `status == "pending"` → kirim FCM ke orang tua
- [ ] Butuh paket Blaze; pemakaian dua HP masih di kuota gratis

## Kriteria selesai
- Install aplikasi dari Play Store di HP anak → ikon ada tapi tidak bisa dibuka → notifikasi muncul di HP orang tua dalam < 10 detik
- Tolak → aplikasi hilang dari HP anak
- Blokir aplikasi lama → langsung tidak bisa dibuka
