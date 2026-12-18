# Tahap 6 — Pemantauan

Branch: `tahap-6-pemantauan`

## Tujuan
Orang tua bisa melihat pemakaian HP anak, lokasinya, dan diberi tahu kalau ada yang janggal.

## Struktur Firestore (tambahan)
```
devices/{childUid}
  battery: { level, charging, at }
  location: { lat, lng, accuracy, at }
devices/{childUid}/usage/{yyyy-MM-dd}
  totalMinutes, apps: { packageName: minutes }, updatedAt
```

## Pekerjaan
### HP anak
- [ ] Ringkasan pemakaian per aplikasi per hari (UsageStatsManager) → `usage/` tiap 30 menit via WorkManager
- [ ] Lokasi: Fused Location, balanced power, tiap 15 menit + on-demand dari HP orang tua
- [ ] Izin lokasi diberikan otomatis lewat `dpm.setPermissionGrantState(...GRANTED)`
- [ ] `DISALLOW_CONFIG_LOCATION` supaya lokasi tidak bisa dimatikan
- [ ] Baterai: kirim saat berubah ≥ 5% atau mulai/berhenti mengisi

### HP orang tua
- [ ] Laporan harian & mingguan: total waktu layar, 10 aplikasi teratas (grafik batang)
- [ ] Peta lokasi terakhir + tombol "Perbarui lokasi sekarang"
- [ ] Status baterai dan online di kartu HP anak

### Notifikasi di HP orang tua (tanpa Cloud Functions)
- [ ] `PendingRequestWorker` juga mengecek: HP anak yang `lastSeen` > 30 menit → notifikasi "HP anak offline"
- [ ] Notifikasi baterai < 15%

## Kriteria selesai
- Laporan hari ini cocok dengan "Digital Wellbeing" di HP anak (selisih < 5%)
- Lokasi tampil di HP orang tua dalam < 30 detik setelah diminta
- Matikan data seluler HP anak 30+ menit → orang tua dapat notifikasi
