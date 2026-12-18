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

## Alur pairing

1. HP orang tua: login → **Tambah HP anak** → muncul QR + kode 6 digit (berlaku 10 menit).
2. HP anak: pilih **HP Anak** → **Scan QR** (atau ketik kodenya).
3. HP anak otomatis masuk anonim, mengklaim kode, dan mendaftarkan dirinya.
4. HP anak muncul di daftar HP orang tua beserta status Device Owner dan waktu terakhir aktif.
