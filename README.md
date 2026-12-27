# Merfix Kendali

Nama yang tampil di HP: **Peralatan**.

Aplikasi Android pribadi untuk mengunci dan memantau HP anak dari HP orang tua.
Satu APK dipasang di kedua HP; saat pertama dibuka pilih mode **HP Orang Tua** atau **HP Anak**.

Rencana lengkap per tahap ada di [docs/ROADMAP.md](docs/ROADMAP.md).

## Memakai aplikasi ini untuk keluarga Anda sendiri

Repo ini boleh disalin. Salinan Anda akan memakai **Firebase, kunci tanda tangan, dan halaman Releases
milik Anda sendiri**, jadi sama sekali tidak terhubung ke pemilik repo asli. Ringkasnya:

1. **Fork** repo ini ke akun GitHub Anda (tombol *Fork*). Repo publik mendapat GitHub Actions gratis.
2. **Buat proyek Firebase sendiri** (paket Spark gratis) — ikuti "Setup Firebase" di bawah:
   daftarkan aplikasi Android `com.merfix.kendali`, aktifkan login **Email/Password** + **Anonymous**,
   buat **Firestore** (production).
3. **Simpan `google-services.json` Anda** sebagai Secret `GOOGLE_SERVICES_JSON`
   (repo Anda › Settings › Secrets and variables › Actions › New repository secret).
4. **Ganti kunci tanda tangan dengan milik Anda** (sebelum APK pertama dipasang di HP anak):
   ```bash
   keytool -genkeypair -keystore signing/release.jks -storetype PKCS12 -alias kendali \
     -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Kendali, C=ID"
   ```
   Lalu tulis kata sandinya di `signing/keystore.properties` (`storePassword=...` dan `keyAlias=kendali`).
   Simpan cadangan file `.jks`; kalau hilang, HP anak tidak bisa menerima update lagi.
5. **Build**: push ke `main` (atau tab Actions › Release APK › *Run workflow*). APK Anda ada di
   `https://github.com/<akun-anda>/<nama-repo>/releases/latest/download/merfix-kendali.apk`.
   Fitur update tanpa kabel otomatis mengambil dari Releases repo Anda.
6. **Pasang di HP orang tua**, pilih **HP Orang Tua**, buat akun.
7. **Ambil UID akun Anda**: Firebase › Authentication › Users › salin **User UID** di baris email Anda.
8. **Pasang aturan Firestore**: salin isi `firestore.rules`, **ganti `GANTI_DENGAN_UID_ORANG_TUA`
   dengan UID Anda**, tempel di Firestore › Rules, lalu **Publish**.
   Dua orang tua (misalnya ayah & ibu): `['UID_ayah', 'UID_ibu']`.
9. **Siapkan HP anak**: ikuti "Panduan di PC (Windows)" di bawah, lalu pairing dengan **Tambah HP anak**.

Hanya UID yang tercantum di aturan Firestore yang bisa membuat kode pairing dan mengendalikan HP anak.
Orang lain yang memasang APK Anda tidak bisa memakai Firebase Anda.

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
7. **Kunci ke akun orang tua**: setelah membuat akun orang tua di aplikasi, salin **User UID**-nya dari
   Authentication › Users, lalu ganti `GANTI_DENGAN_UID_ORANG_TUA` di `firestore.rules` sebelum publish.
   Dengan begitu orang lain yang memasang APK tidak bisa memakai Firebase Anda.

## Paket Firebase: cukup Spark (gratis)

Aplikasi ini sengaja **tidak memakai Cloud Functions / FCM**, jadi tidak perlu upgrade ke Blaze dan
tidak perlu kartu kredit. Notifikasi permintaan di HP orang tua dibuat oleh aplikasi itu sendiri:
- langsung, selama aplikasi Peralatan terbuka di HP orang tua;
- berkala ±15 menit di latar belakang (WorkManager). Saat HP orang tua hemat daya, bisa lebih lama.

Selama menunggu keputusan, aplikasi baru di HP anak tetap terkunci.

## Build otomatis (APK release)

Setiap push ke `main` membuat APK **release** bertanda tangan dan menerbitkannya di halaman **Releases**.
Link unduhan selalu ke versi terbaru:

https://github.com/cikoromoy/merfix-kendali/releases/latest/download/merfix-kendali.apk

Secret yang dibutuhkan (Settings › Secrets and variables › Actions): `GOOGLE_SERVICES_JSON`
berisi seluruh isi `google-services.json`.

Kunci tanda tangan release ada di `signing/` (sengaja disimpan di repo). **Jangan pernah diganti.**
Kalau kunci berubah, Android menolak update aplikasi, dan aplikasi Device Owner tidak bisa di-uninstall —
satu-satunya jalan adalah reset pabrik.

APK release **tidak** test-only: bisa dipasang dengan diklik, tapi Device Owner tidak bisa dicabut lewat ADB.

## Build dan pasang

```bash
./gradlew assembleDebug
adb install -t app/build/outputs/apk/debug/app-debug.apk   # -t karena build debug testOnly
```

Atau buka folder ini di Android Studio lalu Run.

## Panduan di PC (Windows) — langkah demi langkah

Dipakai untuk menjadikan HP anak Device Owner (sekali saja) dan untuk update lewat kabel.

### 1. Pasang ADB (sekali saja)
Buka **PowerShell** (klik kanan tombol Start › Terminal / Windows PowerShell), lalu:
```powershell
winget install Google.PlatformTools
```
**Tutup PowerShell, lalu buka lagi** supaya perintah `adb` dikenali.

Kalau `winget` tidak tersedia: unduh *SDK Platform-Tools for Windows* dari
https://developer.android.com/tools/releases/platform-tools, ekstrak ke `C:\platform-tools`, lalu jalankan
perintah dari folder itu dengan awalan `.\` (contoh: `cd C:\platform-tools` lalu `.\adb devices`).

### 2. Siapkan HP
1. Setelan › Tentang ponsel › ketuk **Nomor build** 7 kali (sampai jadi pengembang).
2. Setelan › Opsi pengembang › nyalakan **Proses debug USB** (USB debugging).
3. Sambungkan HP ke PC pakai kabel data (bukan kabel charge saja). Pilih mode **Transfer file** kalau ditanya.

### 3. Hubungkan & izinkan
```powershell
adb devices
```
- Lihat layar HP: muncul **"Izinkan debug USB?"** → centang *Selalu izinkan dari komputer ini* → **Izinkan**.
- Jalankan `adb devices` lagi. Status harus **`device`**.

| Status | Artinya |
|---|---|
| `device` | Siap dipakai |
| `unauthorized` | Belum menekan **Izinkan** di HP |
| (kosong) | Kabel/driver bermasalah, atau USB debugging mati |
| `not found` saat pakai `-s` | Nomor seri salah, atau HP belum terhubung |

Catat **nomor seri** di kolom kiri (contoh `797LJB5TUSAQE6PB`) dan pakai `-s <SERIAL>` di semua perintah,
terutama kalau ada perangkat lain (misalnya `emulator-5562`) yang ikut terdeteksi.

Kalau macet: `adb kill-server`, cabut-colok kabel, lalu `adb devices` lagi.

### 4. Cek akun & pengguna (sebelum Device Owner)
```powershell
adb -s <SERIAL> shell dumpsys account | findstr "Accounts:"
adb -s <SERIAL> shell pm list users
```
Harus `Accounts: 0` dan hanya **satu** `UserInfo{0:...}`. Kalau masih ada akun, lihat namanya dengan:
```powershell
adb -s <SERIAL> shell dumpsys account | findstr "Account {"
```
Hapus akun itu di Setelan › Pengguna & akun (atau uninstall sementara aplikasi pemilik akunnya, misalnya game).

### 5. Jadikan Device Owner (sekali saja per HP anak)
```powershell
adb -s <SERIAL> shell dpm set-device-owner com.merfix.kendali/.admin.KendaliAdminReceiver
```
Berhasil kalau muncul `Success: Device owner set to package com.merfix.kendali`.

### 6. Update lewat kabel (kalau diperlukan)
1. HP orang tua › kartu HP anak › **Keamanan** › **Izinkan update aplikasi…** › pilih durasi.
2. HP anak › Opsi pengembang › nyalakan lagi **Proses debug USB** (otomatis dimatikan oleh kebijakan).
3. Unduh APK ke PC, lalu di PowerShell:
   ```powershell
   cd $HOME\Downloads
   adb devices
   adb -s <SERIAL> install -r merfix-kendali.apk
   ```
   Berhasil kalau muncul `Success`. Kerjakan sebelum waktu izinnya habis.

## Menjadikan HP anak Device Owner

Device Owner membuat aplikasi tidak bisa di-uninstall/force stop dan membuka fitur kunci penuh.

1. Pasang APK di HP anak (unduh dari link Releases, ketuk untuk pasang).
2. Atur baterai/autostart untuk aplikasi **Peralatan** (lihat "Supaya layanan tidak dimatikan sistem").
3. Hapus **semua akun** di HP anak: Google, akun merek (Mi/HeyTap), dan **akun dari game/aplikasi**.
   Android menolak perintah Device Owner kalau masih ada satu akun pun. Cek dari komputer:
   ```bash
   adb devices                                   # catat nomor seri HP
   adb -s <SERIAL> shell dumpsys account | findstr "Accounts:"   # harus "Accounts: 0"
   adb -s <SERIAL> shell pm list users                            # harus hanya 1 pengguna
   ```
4. Nyalakan USB debugging, lalu:
   ```bash
   adb -s <SERIAL> shell dpm set-device-owner com.merfix.kendali/.admin.KendaliAdminReceiver
   ```
   Berhasil kalau muncul `Success: Device owner set to package ...`.
5. Cabut kabel, tambahkan lagi akun-akunnya.
6. Buka aplikasi → pilih **HP Anak** → scan QR dari HP orang tua (**Tambah HP anak**).

ADB di Windows: `winget install Google.PlatformTools`, lalu buka ulang PowerShell.
Pakai `-s <SERIAL>` kalau ada lebih dari satu perangkat (misalnya emulator) yang terdeteksi.
Di HP Xiaomi, nyalakan juga "USB debugging (Security settings)".

### Mencabut Device Owner (selama pengembangan)

Build **debug** ditandai `testOnly`, jadi bisa dicabut:
```bash
adb shell dpm remove-active-admin com.merfix.kendali/.admin.KendaliAdminReceiver
```
Build **release** tidak bisa dicabut dengan cara ini; satu-satunya jalan adalah factory reset
dari Setelan juga diblokir. Uji semuanya dengan build debug dulu.

## Mode Lengkap / Ringan (per HP anak)

Dipilih di kartu HP anak (HP orang tua), bisa diganti kapan saja.

| | Lengkap | Ringan |
|---|---|---|
| Kunci manual & kunci saat di-charge | ✅ | ✅ |
| Persetujuan install aplikasi baru | ✅ | ❌ (bebas install) |
| Blokir hapus data / force stop / uninstall aplikasi lain | ✅ | ❌ |
| Blokir reset pabrik dari Setelan, tambah pengguna, ubah tanggal/jam, APK luar | ✅ | ❌ |
| Blokir safe mode | ✅ | ✅ |
| Aplikasi Peralatan tidak bisa dihapus/dihentikan | ✅ | ✅ |

## Perlindungan (Mode Lengkap)

Setelah Device Owner aktif, HP anak otomatis:
- tidak bisa meng-uninstall, force stop, atau menghapus data aplikasi apa pun
  (pesan Android: "Diblokir oleh kebijakan kantor");
- tidak bisa reset pabrik dari Setelan, masuk safe mode, atau menambah pengguna;
- tidak bisa memasang APK dari luar Play Store atau mengubah tanggal/jam;
- menjalankan layanan penjaga yang hidup terus dan menyala sendiri setelah restart.

### Izin sementara (dari HP orang tua › Keamanan)
Durasi dipilih: 5 / 10 / 15 / 30 / 60 menit, lalu otomatis terkunci lagi. Bisa dicabut lebih cepat.
- **Izinkan kelola aplikasi…**: hapus data, force stop, dan uninstall aplikasi lain.
- **Izinkan update aplikasi…**: membuka USB debugging (di build release tertutup secara bawaan).

## Saat HP anak terkunci

Berlaku untuk kunci manual dan kunci saat di-charge, di Mode Lengkap maupun Ringan:
- layar kunci penuh (mode kiosk), tombol Home/Recent/notifikasi tidak berfungsi;
- **semua aplikasi dibekukan** (game/video langsung berhenti, tidak bisa dibuka, notifikasinya diam),
  kecuali layar utama dan Telepon;
- **suara berhenti** karena layar kunci mengambil alih audio;
- begitu kunci dilepas, aplikasi kembali normal (aplikasi yang memang diblokir/menunggu persetujuan tetap beku).

Catatan: Android 14+ tidak mengizinkan aplikasi mana pun menutup paksa aplikasi lain, jadi yang dipakai
adalah pembekuan (cara yang sama dengan fitur jeda aplikasi bawaan Android).

## Kunci saat di-charge

Sakelar **Kunci saat di-charge** di kartu HP anak. Selama HP anak tercolok charger, layar terkunci
("HP terkunci."); begitu dicabut, terbuka lagi otomatis. Kunci manual tetap menang.

## Update aplikasi

**HP orang tua**: unduh APK dari link Releases, ketuk untuk memasang (menimpa versi lama).

**HP anak, tanpa kabel (v0.4.8 ke atas)**: kartu HP anak › **Keamanan** › **Update aplikasi ke versi terbaru**.
HP anak mengunduh APK terbaru dari Releases dan memasangnya sendiri; statusnya tampil di HP orang tua.

**HP anak, lewat kabel** (kalau versi di HP anak masih di bawah v0.4.8, atau update tanpa kabel gagal):
1. HP orang tua › **Keamanan** › **Izinkan update aplikasi…** › pilih durasi.
2. HP anak › Opsi pengembang › nyalakan lagi **Proses debug USB** (dimatikan otomatis oleh kebijakan).
3. Di komputer:
   ```bash
   adb devices
   adb -s <SERIAL> install -r merfix-kendali.apk
   ```

### Supaya layanan tidak dimatikan sistem
Di HP anak, buka aplikasi lalu tekan **Izinkan berjalan di latar belakang**. Tambahan per merek:
- **Xiaomi / Redmi / POCO**: Setelan › Aplikasi › Kelola aplikasi › Peralatan › Mulai otomatis: ON; Penghemat baterai: Tanpa batasan.
- **Oppo / Realme** (ColorOS baru): Setelan › Aplikasi › Manajemen Aplikasi › Peralatan › Penggunaan baterai ›
  **Izinkan aktivitas latar belakang**. Autostart sudah tergabung di pilihan ini.
- **Vivo**: i Manager › Manajemen aplikasi › Mulai otomatis › Peralatan ON; Baterai › Konsumsi daya latar belakang tinggi.
- **Samsung**: Setelan › Baterai › Batas penggunaan latar belakang › keluarkan Peralatan dari "Aplikasi tidur".

Lakukan ini **sebelum** menjalankan `dpm set-device-owner`, karena setelahnya menu pengaturan aplikasi ikut terkunci.

## Persetujuan install (Mode Lengkap)

- Saat pertama tersambung, semua aplikasi yang sudah ada di HP anak dianggap **diizinkan**.
- Aplikasi baru setelah itu langsung **dibekukan** (ikon ada, tapi tidak bisa dibuka) dan HP orang tua
  dapat notifikasi dengan tombol **Izinkan** / **Tolak & hapus**.
- Di kartu HP anak › **Aplikasi**: blokir/buka aplikasi apa pun, termasuk toko aplikasi (Play Store, GetApps, dll.).
- Launcher dan aplikasi Telepon tidak bisa diblokir.
- Aplikasi yang menunggu persetujuan tampil abu-abu di HP anak dan tidak bisa dibuka.

## Alur pairing

1. HP orang tua: login → **Tambah HP anak** → muncul QR + kode 6 digit (berlaku 10 menit).
2. HP anak: pilih **HP Anak** → **Scan QR** (atau ketik kodenya).
3. HP anak otomatis masuk anonim, mengklaim kode, dan mendaftarkan dirinya.
4. HP anak muncul di daftar HP orang tua beserta status Device Owner dan waktu terakhir aktif.
