# Tahap 5 — Jadwal & batas waktu

Branch: `tahap-5-jadwal`

## Tujuan
HP anak mengunci sendiri sesuai jadwal dan batas waktu layar, meskipun sedang offline.

## Struktur Firestore (tambahan)
```
devices/{childUid}
  rules: {
    schedules: [ { id, label, days: [1..7], start: "21:00", end: "05:00", enabled } ],
    dailyLimitMinutes: Int?,          // null = tanpa batas
    bonusMinutesToday: Int,
    bonusDate: "2026-12-19"
  }
devices/{childUid}/requests/{id}
  type: "extra_time" | "unlock", minutes, message, status: "pending"|"approved"|"rejected", createdAt
```

## Pekerjaan
### HP anak
- [ ] Room: tabel aturan + log pemakaian, sinkron dari Firestore
- [ ] `RuleEngine`: hitung "harus terkunci sekarang?" dari jadwal, batas harian, bonus, dan kunci manual
- [ ] Hitung waktu layar hari ini dari `UsageStatsManager` (izin `PACKAGE_USAGE_STATS` diberikan otomatis lewat Device Owner + `AppOpsManager` / Setelan sekali)
- [ ] Cek tiap menit di `GuardService`; terapkan kunci dari Tahap 2
- [ ] Peringatan 5 menit sebelum terkunci
- [ ] Layar kunci menampilkan alasan ("Jam tidur sampai 05.00", "Batas harian habis")
- [ ] Tombol "Minta tambah waktu" / "Minta dibuka" → tulis `requests/`

### HP orang tua
- [ ] Editor jadwal (hari, jam mulai–selesai)
- [ ] Atur batas harian
- [ ] Notifikasi permintaan + Setujui (pilih +15/30/60 menit) / Tolak
- [ ] Notifikasi `requests/` baru lewat `RequestNotifier` + `PendingRequestWorker` (tanpa Cloud Functions)

## Kriteria selesai
- Mode pesawat di HP anak → jadwal tetap berjalan
- Ubah jam HP tidak berpengaruh (diblokir di Tahap 3)
- Permintaan tambah waktu sampai ke HP orang tua dan bonus langsung berlaku setelah disetujui
