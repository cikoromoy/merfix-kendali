# Tahap 2 — Kunci HP ✅

Branch: `tahap-2-kunci-hp`

## Tujuan
Orang tua menekan **Kunci** dan HP anak langsung tidak bisa dipakai; tekan **Buka** dan HP kembali normal. Tanpa PIN.

## Struktur Firestore (tambahan)
```
devices/{childUid}
  lock: { locked: Boolean, reason: String?, by: String, at: Timestamp }
  lockAppliedAt: Timestamp      // diisi HP anak setelah perintah dijalankan
```
Rules: field `lock` hanya boleh diubah orang tua (`resource.data.parentUid == request.auth.uid`);
HP anak hanya boleh mengubah field status (`lockAppliedAt`, `lastSeen`, dll.).

## Pekerjaan
### HP anak
- [x] `lock/LockController`: snapshot listener ke `devices/{childUid}`, hidup selama proses aplikasi (dipindah ke foreground service di Tahap 3)
- [x] `lock/LockActivity`: layar kunci penuh, menampilkan jam, tanggal, dan alasan, tanpa tombol keluar
- [x] Device Owner: `setLockTaskPackages` + `lockTaskMode="if_whitelisted"` + `startLockTask()`
- [x] `setLockTaskFeatures(admin, LOCK_TASK_FEATURE_NONE)`: matikan home, recent, notifikasi, menu power
- [x] Saat buka: `stopLockTask()` lalu `finishAndRemoveTask()`
- [x] Tombol Back ditelan (`OnBackPressedCallback`)
- [x] Laporkan `lockApplied` + `lockAppliedAt` sekali per perintah
- [x] Simpan status kunci terakhir di `AppPrefs`, terapkan ulang saat aplikasi dibuka (tetap terkunci walau offline)

### HP orang tua
- [x] Tombol Kunci / Buka di kartu HP anak + dialog alasan (dengan pilihan cepat)
- [x] Indikator "Mengirim perintah…" sampai `lockAppliedAt >= lock.at`, lalu "Terkunci"/"Terbuka"
- [ ] Halaman detail HP anak → dipindah ke Tahap 3 (halaman "Keamanan")

## Kriteria selesai
- Perintah kunci sampai dalam < 3 detik saat HP anak online
- Saat terkunci, tombol Home/Recent/notifikasi tidak bisa dipakai
- Restart HP anak → setelah aplikasi dibuka, HP tetap terkunci (auto-start saat boot di Tahap 3)
- Panggilan darurat tetap bisa (lock task tidak memblokir dialer darurat dari layar kunci sistem)

## Catatan hasil
- Rules: orang tua hanya boleh mengubah field `lock` (dengan `lock.at == request.time`);
  HP anak tidak boleh mengubah `lock`, `parentUid`, `pairingCode`.
- Listener masih hidup selama proses aplikasi hidup. Kalau Android mematikan proses aplikasi di HP anak,
  perintah baru diterima saat aplikasi dibuka lagi. Ini diselesaikan di Tahap 3 (foreground service + boot receiver).
- Tanpa Device Owner, layar kunci tetap muncul tapi bisa ditinggalkan lewat Home. Dengan Device Owner, kunci penuh.
