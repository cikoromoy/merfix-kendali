# Tahap 2 — Kunci HP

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
- [ ] `CommandListener`: snapshot listener ke `devices/{childUid}` yang berjalan di service (sementara jalan di Activity; service penuh di Tahap 3)
- [ ] `LockActivity`: layar kunci penuh, menampilkan alasan dan jam, tanpa tombol keluar
- [ ] Device Owner: `dpm.setLockTaskPackages(admin, arrayOf(packageName))` lalu `startLockTask()` di `LockActivity`
- [ ] `setLockTaskFeatures(admin, LOCK_TASK_FEATURE_NONE)`: matikan home, recent, notifikasi, global actions
- [ ] Saat buka: `stopLockTask()` lalu `finish()`
- [ ] Tombol Back ditelan (`OnBackPressedCallback`)
- [ ] Laporkan `lockAppliedAt` setelah perintah sukses
- [ ] Simpan status kunci terakhir di SharedPreferences, terapkan ulang saat aplikasi dibuka (tetap terkunci walau offline)

### HP orang tua
- [ ] Tombol Kunci / Buka di kartu HP anak + dialog isi alasan (opsional)
- [ ] Indikator: "Mengirim…" sampai `lockAppliedAt >= lock.at`, lalu "Terkunci"/"Terbuka"
- [ ] Halaman detail HP anak (persiapan fitur tahap berikutnya)

## Kriteria selesai
- Perintah kunci sampai dalam < 3 detik saat HP anak online
- Saat terkunci, tombol Home/Recent/notifikasi tidak bisa dipakai
- Restart HP anak → setelah aplikasi dibuka, HP tetap terkunci (auto-start saat boot di Tahap 3)
- Panggilan darurat tetap bisa (lock task tidak memblokir dialer darurat dari layar kunci sistem)
