# Tahap 4 — Kontrol aplikasi ✅

Branch: `tahap-4-kontrol-aplikasi`

## Tujuan
Orang tua bisa memblokir aplikasi tertentu, dan setiap aplikasi baru yang dipasang anak harus disetujui dulu.

## Struktur Firestore (tambahan)
```
devices/{childUid}/apps/{packageName}
  label, versionName, installedAt, isSystem: Boolean,
  isStore, protected,
  status: "allowed" | "blocked" | "pending" | "rejected",
  requestedAt, decidedAt
devices/{childUid}.pendingApps: Int
users/{parentUid}
  fcmTokens: [String]
```

## Pekerjaan
### HP anak
- [x] `apps/AppGuard.fullSync`: sinkron aplikasi launcher ke `apps/` (saat service mulai + tiap 15 menit); sinkron pertama = baseline "allowed"
- [x] Terapkan `status` lewat `dpm.setPackagesSuspended` (listener subkoleksi `apps` di `CommandListener`)
- [x] Receiver dinamis `ACTION_PACKAGE_ADDED` di GuardService: aplikasi baru → langsung suspend → tulis `status: "pending"`
- [x] `ACTION_PACKAGE_FULLY_REMOVED`: hapus dokumen
- [x] Status `rejected` → uninstall senyap via `PackageInstaller.uninstall()` (Device Owner)
- [x] Toko aplikasi bawaan merek ditandai `isStore` (filter "Toko aplikasi"); install dari toko mana pun tetap jadi pending
- [x] Launcher, aplikasi Telepon default, dan Kendali sendiri ditandai `protected` dan tidak bisa diblokir

### HP orang tua
- [x] `ui/parent/AppsScreen`: daftar + cari + filter (Semua/Menunggu/Diblokir/Toko) + toggle izinkan/blokir
- [x] Notifikasi "ingin memasang aplikasi" dengan tombol **Izinkan** / **Tolak & hapus** (`messaging/`)
- [x] Simpan FCM token di `users/{parentUid}.fcmTokens` (+ minta izin notifikasi Android 13+)

### Cloud Functions (`functions/`, TypeScript)
- [x] `functions/src/index.ts` `onAppInstallRequest`: trigger create dengan `status == "pending"` → FCM data-only ke orang tua, bersihkan token mati
- [ ] Butuh paket Blaze; pemakaian dua HP masih di kuota gratis

## Kriteria selesai
- Install aplikasi dari Play Store di HP anak → ikon ada tapi tidak bisa dibuka → notifikasi muncul di HP orang tua dalam < 10 detik
- Tolak → aplikasi hilang dari HP anak
- Blokir aplikasi lama → langsung tidak bisa dibuka

## Catatan hasil
- Rules: HP anak hanya boleh membuat dokumen dengan status `allowed`/`pending` dan tidak bisa mengubah status;
  orang tua hanya boleh mengubah `status` (+ `decidedAt`).
- Celah kecil: aplikasi yang dipasang saat GuardService mati baru dibekukan di sinkron berikutnya (maks 15 menit
  atau saat service hidup lagi). Dengan Tahap 3 aktif, service hampir selalu hidup.
- Ikon aplikasi belum dikirim ke HP orang tua (pakai huruf awal). Bisa ditambah nanti via Firebase Storage.
