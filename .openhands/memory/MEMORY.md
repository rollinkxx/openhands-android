# Memori pengguna (lintas proyek)

## Pola kerja: tim multi-agen untuk perubahan berisiko
Pengguna menilai multi-agen **perlu**, dan buktinya nyata: pada sesi 2027-01-01, 3 dari 4 defect
substantif adalah kesalahan koordinator sendiri yang hanya tertangkap oleh agen lain (regresi
aksesibilitas, nilai komposisi yang terbekukan, pembacaan layout basi, narasi akar masalah salah).
Laju kesalahan penulis adalah kendala sebenarnya — bukan biaya koordinasi.

Bentuk yang terbukti (pakai lagi):
- 3 percakapan terpisah di **sandbox yang sama** (`sandbox_id` + `sandbox_workspace=same` +
  `source_conversation_id`), peran berbeda: mekanika/runtime, tes/bukti jalan, perilaku & regresi.
- **3 ronde**: (1) audit independen → laporan, (2) kirim laporan silang + keputusan koordinator,
  minta kritik balik, (3) verifikasi penutup dengan verdict eksplisit (AMAN / SIAP RILIS / BELUM).
- Mandat tiap spesialis: setiap klaim disertai perintah + keluaran nyata; yang tak terbukti ditulis
  "belum terbukti"; **dilarang menyentuh berkas produksi** (kecuali pemilik berkas tes).
- Koordinator **tidak mengedit kode** selama ronde audit berjalan, dan menyebut md5/commit snapshot
  yang dinilai, supaya kritik tetap sah.
- Kalibrasi: tim penuh untuk perubahan yang menyentuh rilis, UX, atau aksesibilitas; satu peninjau
  untuk patch kecil.

## Aturan verifikasi (mahal dipelajari)
- **Artefak tes dari sub-agen tidak boleh masuk PR sebelum pernah dieksekusi.** Kalau lingkungan
  tidak bisa mengeksekusi (mis. tanpa `/dev/kvm`), tulis "belum terbukti" dan jangan jadikan gerbang.
- **Jangan memperbaiki satu kegagalan CI per commit.** Kumpulkan semua kegagalan (termasuk yang
  sudah merah di `main`), perbaiki sekaligus; satu iterasi CI bisa 6–16 menit.
- **Taruh loop CI yang mahal di sub-agen** yang mengiterasi sendiri sambil spesialis lain mengkritik,
  jangan serial di tangan koordinator.
- Jalankan artefak yang belum terverifikasi **lebih awal** (satu run kosong), bukan setelah semua
  kode "selesai".
- Perbaiki tes yang sudah merah di `main` **sebelum** menyalahkan perubahan sendiri.

## Pelajaran teknis yang bisa dipakai ulang
- Tes Compose (instrumentasi) yang menunggu dengan `Thread.sleep` membuat aplikasi **tampak beku**:
  `delay` dan frame clock hanya maju selama tes berada di dalam penantian Compose. Pakai
  `compose.waitUntil` / `waitForIdle`, jangan loop `Thread.sleep`.
- `withFrameNanos` di dalam `LaunchedEffect` membuat komposisi tidak pernah idle → semua penantian
  tes melambat atau timeout. Hindari kalau target sudah bisa dihitung dari komposisi.

## Preferensi
- Bahasa: Indonesia. Bukti wajib (perintah + keluaran), bukan klaim.
- Tindakan tidak dapat dipulihkan (merge, tag, rilis, hapus, ubah pengaturan akun): minta
  persetujuan eksplisit dulu; persetujuan di muka untuk lingkup yang disebut boleh.
