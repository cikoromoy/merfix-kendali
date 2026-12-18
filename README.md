# Merfix Kendali

Aplikasi Android pribadi untuk mengunci dan memantau HP anak dari HP orang tua.
Satu APK dipasang di kedua HP; saat pertama dibuka pilih mode **HP Orang Tua** atau **HP Anak**.

Rencana lengkap per tahap ada di [docs/ROADMAP.md](docs/ROADMAP.md).

## Setup Firebase (sekali saja)

1. Buat proyek di [console.firebase.google.com](https://console.firebase.google.com).
2. Tambahkan aplikasi Android dengan package name `com.merfix.kendali`.
3. Unduh `google-services.json`, taruh di folder `app/` (file ini sengaja tidak di-commit).
4. **Authentication › Sign-in method**: aktifkan **Email/Password** dan **Anonymous**.
5. **Firestore Database**: buat database (mode production, region `asia-southeast2` Jakarta).
6. Pasang aturan keamanan:
   ```bash
   npm i -g firebase-tools
   firebase login
   firebase use --add            # pilih proyek tadi
   firebase deploy --only firestore:rules
   ```
   Atau salin isi `firestore.rules` ke tab **Rules** di console.

## Paket Firebase: cukup Spark (gratis)

Aplikasi ini sengaja **tidak memakai Cloud Functions / FCM**, jadi tidak perlu upgrade ke Blaze dan
tidak perlu kartu kredit. Notifikasi permintaan di HP orang tua dibuat oleh aplikasi itu sendiri:
- langsung, selama aplikasi Kendali terbuka di HP orang tua;
- berkala ±15 menit di latar belakang (WorkManager). Saat HP orang tua hemat daya, bisa lebih lama.

Selama menunggu keputusan, aplikasi baru di HP anak tetap terkunci.

## Build otomatis (APK release)

Setiap push ke `main` membuat APK **release** bertanda tangan dan menerbitkannya di halaman **Releases**.
Link unduhan selalu ke versi terbaru:

https://github.com/cikoromoy/merfix-kendali/releases/latest/download/merfix-kendali.apk

Secrets yang dibutuhkan (Settings › Secrets and variables › Actions):

| Name | Isi |
|---|---|
| `GOOGLE_SERVICES_JSON` | seluruh isi `google-services.json` |
| `KEYSTORE_BASE64` | keystore release dalam bentuk base64 |
| `KEYSTORE_PASSWORD` | kata sandi keystore (alias `kendali`) |

**Keystore wajib disimpan baik-baik dan tidak boleh diganti.** Kalau keystore berubah, Android menolak
update aplikasi, dan aplikasi Device Owner tidak bisa di-uninstall — satu-satunya jalan adalah reset pabrik.

APK release **tidak** test-only: bisa dipasang dengan diklik, tapi Device Owner tidak bisa dicabut lewat ADB.

## Build dan pasang

```bash
./gradlew assembleDebug
adb install -t app/build/outputs/apk/debug/app-debug.apk   # -t karena build debug testOnly
```

Atau buka folder ini di Android Studio lalu Run.

## Menjadikan HP anak Device Owner

Device Owner membuat aplikasi tidak bisa di-uninstall/force stop dan membuka fitur kunci penuh.

1. Pasang APK di HP anak.
2. Hapus **semua akun** di HP anak (Setelan › Akun), termasuk Google. Android menolak perintah Device Owner kalau masih ada akun.
3. Nyalakan USB debugging, sambungkan ke komputer, lalu:
   ```bash
   adb shell dpm set-device-owner com.merfix.kendali/.admin.KendaliAdminReceiver
   ```
4. Tambahkan lagi akun Google di HP anak.
5. Buka aplikasi → pilih **HP Anak** → scan QR dari HP orang tua.

Di HP Xiaomi/Oppo/Vivo, kadang perlu mengaktifkan juga "USB debugging (Security settings)" / "Install via USB".

### Mencabut Device Owner (selama pengembangan)

Build **debug** ditandai `testOnly`, jadi bisa dicabut:
```bash
adb shell dpm remove-active-admin com.merfix.kendali/.admin.KendaliAdminReceiver
```
Build **release** tidak bisa dicabut dengan cara ini; satu-satunya jalan adalah factory reset
(yang nanti di Tahap 3 juga diblokir). Uji semuanya dengan build debug dulu.

## Perlindungan (Tahap 3)

Setelah Device Owner aktif, HP anak otomatis:
- tidak bisa meng-uninstall, force stop, atau menghapus data aplikasi apa pun;
- tidak bisa reset pabrik dari Setelan, masuk safe mode, atau menambah pengguna;
- tidak bisa memasang APK dari luar Play Store atau mengubah tanggal/jam;
- menjalankan layanan penjaga yang hidup terus dan menyala sendiri setelah restart.

**USB debugging**: di build debug selalu terbuka (untuk pengembangan). Di build release tertutup;
untuk memasang update, buka kartu HP anak › **Keamanan** › **Izinkan update aplikasi 15 menit**, lalu:
```bash
adb install -r app-release.apk
```

### Supaya layanan tidak dimatikan sistem
Di HP anak, buka aplikasi lalu tekan **Izinkan berjalan di latar belakang**. Tambahan per merek:
- **Xiaomi / Redmi / POCO**: Setelan › Aplikasi › Merfix Kendali › Mulai otomatis: ON; Penghemat baterai: Tanpa batasan.
- **Oppo / Realme**: Setelan › Baterai › Merfix Kendali › Izinkan aktivitas latar belakang & Mulai otomatis.
- **Vivo**: i Manager › Manajemen aplikasi › Mulai otomatis › Merfix Kendali ON; Baterai › Konsumsi daya latar belakang tinggi.
- **Samsung**: Setelan › Baterai › Batas penggunaan latar belakang › keluarkan Merfix Kendali dari "Aplikasi tidur".

Lakukan ini **sebelum** menjalankan `dpm set-device-owner`, karena setelahnya menu pengaturan aplikasi ikut terkunci.

## Persetujuan install (Tahap 4)

- Saat pertama tersambung, semua aplikasi yang sudah ada di HP anak dianggap **diizinkan**.
- Aplikasi baru setelah itu langsung **dibekukan** (ikon ada, tapi tidak bisa dibuka) dan HP orang tua
  dapat notifikasi dengan tombol **Izinkan** / **Tolak & hapus**.
- Di kartu HP anak › **Aplikasi**: blokir/buka aplikasi apa pun, termasuk toko aplikasi (Play Store, GetApps, dll.).
- Launcher dan aplikasi Telepon tidak bisa diblokir.

## Alur pairing

1. HP orang tua: login → **Tambah HP anak** → muncul QR + kode 6 digit (berlaku 10 menit).
2. HP anak: pilih **HP Anak** → **Scan QR** (atau ketik kodenya).
3. HP anak otomatis masuk anonim, mengklaim kode, dan mendaftarkan dirinya.
4. HP anak muncul di daftar HP orang tua beserta status Device Owner dan waktu terakhir aktif.
