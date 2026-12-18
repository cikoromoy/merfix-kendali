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
- [x] Izin notifikasi Android 13+ di HP orang tua

### Notifikasi tanpa server (paket Spark gratis)
- [x] ~~Cloud Function + FCM~~ → dibatalkan supaya tidak perlu paket Blaze
- [x] `messaging/RequestNotifier.check`: ambil semua `apps` berstatus pending milik orang tua, notifikasi yang belum pernah dinotifikasi
- [x] Realtime saat aplikasi orang tua terbuka (dipicu perubahan `pendingApps`)
- [x] `messaging/PendingRequestWorker`: WorkManager periodik ±15 menit di latar belakang

## Kriteria selesai
- Install aplikasi dari Play Store di HP anak → ikon ada tapi tidak bisa dibuka → notifikasi muncul di HP orang tua dalam < 10 detik
- Tolak → aplikasi hilang dari HP anak
- Blokir aplikasi lama → langsung tidak bisa dibuka

## Catatan hasil
- Rules: HP anak hanya boleh membuat dokumen dengan status `allowed`/`pending` dan tidak bisa mengubah status;
  orang tua hanya boleh mengubah `status` (+ `decidedAt`).
- Celah kecil: aplikasi yang dipasang saat GuardService mati baru dibekukan di sinkron berikutnya (maks 15 menit
  atau saat service hidup lagi). Dengan Tahap 3 aktif, service hampir selalu hidup.
- Notifikasi bisa telat ±15 menit (lebih lama saat HP orang tua hemat daya) kalau aplikasi orang tua tertutup;
  aplikasi baru di HP anak tetap terkunci selama menunggu.
- Ikon aplikasi belum dikirim ke HP orang tua (pakai huruf awal). Firebase Storage butuh paket Blaze, jadi kalau mau, ikon kecil disimpan sebagai base64 di Firestore.
