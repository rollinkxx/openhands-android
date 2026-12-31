# Rencana: posisi Kitsune Maple di kolom komposer + rilis v1.10.5

Status: rencana kerja tim. Diperbarui 31 Des 2026.

## Tujuan

Telapak kaki Kitsune Maple tampak menginjak tepat di garis atas kolom komposer
(tengah kolom, bukan tengah baris Foto-kolom-kirim), pada semua keadaan: kolom
satu baris, kolom tumbuh sampai 4 baris, ada pil gambar, dan saat tombol
"lompat ke bawah" muncul. Gaya animasi tidak diubah; hanya penempatannya.

## Keadaan sekarang (bukti)

- `main` = `a2d71b4`, sudah memuat perbaikan v1.10.4 (commit `40d1c3c`).
- Release GitHub `v1.10.4` sudah terbit dengan aset `app-release.apk`.
- Kode penempatan: `app/src/main/java/dev/rollinkxx/openhands/ui/ChatScreen.kt`
  (blok `composerFieldBounds` / `anchorBounds`, sekitar baris 685-740).
- Panggung maskot 100 x 76 dp, `MASCOT_FEET_X_FRACTION = 0.434f`
  (`app/src/main/java/dev/rollinkxx/openhands/ui/Mascot.kt`).
- `assets/kitsune/frames.pack`: 104 frame 250 x 190 px. Semua frame punya piksel
  buram (alpha > 40) sampai baris terakhir `y=189`, jadi sprite menyentuh dasar
  panggung.
- Laporan pengguna (tangkapan layar 31 Des 2026): rubah melayang beberapa dp di
  atas garis atas kolom dan tampak sejajar tengah baris, bukan tengah kolom.

## Akar masalah (terukur, ron 2)

Panggung maskot dikoersi oleh constraints induk, bukan digeser oleh aritmetika
offset.

1. Tangkapan layar pengguna 1080 x 2460. Densitas 2,76 (tombol kirim coral
   116 px = 42 dp, `ChatScreen.kt:1381`).
2. Panggung maskot di layar ~284 x 162 px = 103 x 58,8 dp, bukan 100 x 76 dp.
3. Pose cocok frame #85 (ink 140 x 155 px dalam frame 250 x 190). Di layar ink
   159 x 132 px, aspek 0,83 vs 1,107 -> gambar termampat vertikal ~0,75.
4. `Box(Modifier.matchParentSize())` (`ChatScreen.kt:712-716`) setinggi induknya
   = `Composer` Column = Row 48 dp + `padding(bottom = 8.dp)` (`:1324`) = 56 dp.
   `Modifier.size(100.dp, 76.dp)` (`:733`) menyerah pada `maxHeight` induk, jadi
   panggung 100 x 56 dp dan dasarnya mendarat di `field.top - 19 dp`. Terukur di
   perangkat 61 px = 22 dp di atas garis atas kolom (selisih 3 dp = baris ink
   terbawah frame 186-189 dan ambang deteksi).
5. Lebar tidak kena klamp karena `maxWidth` induk ~365 dp. Karena itu horizontal
   tampak benar dan hanya vertikal yang meleset.

Perbaikan yang dituju: panggung tidak boleh menyerah pada constraints induk
(`requiredSize` atau wadah yang mengabaikan batas), dan penempatan harus relatif
terhadap kotak kolom dengan acuan yang stabil.

## Dugaan yang gugur di ron 1

- "APK pengguna bukan v1.10.4": APK v1.10.4 memang memuat `40d1c3c` (verifikasi
  `META-INF/version-control-info.textproto` = `08656ba`, turunan `40d1c3c`).
- "Tidak ada jalur kode yang bisa menghasilkan celah 8-10 dp": gugur, lihat di atas.
- "Maskot bergeser ke tengah baris": selisih tengah baris vs tengah kolom < 3 dp,
  tidak terlihat.

## Cacat kecil yang tetap diperbaiki

- `fieldCenterX` masih mengurangi `2.dp` dua kali (`ChatScreen.kt:725-726`)
  sehingga pusat kaki meleset ~1 dp ke kiri.

## Alur kerja tim

Orkestrator memegang keputusan merge. Anggota tim setara dan wajib saling
mengkritik dengan bukti.

1. **Ron 1 - usulan.** Tiap anggota menulis dugaan akar masalah + bukti
   (berkas:baris, ukuran), usulan perubahan minimal, risiko, dan rencana bukti.
   Belum ada perubahan kode.
2. **Ron 2 - kritik silang.** Orkestrator meneruskan tiap usulan ke anggota lain
   untuk dinilai. Setiap kritik dijawab dengan setuju atau bantah + bukti.
3. **Ron 3 - implementasi.** Hanya pemilik berkas yang mengubah berkas itu.
   Setiap perubahan lewat branch + PR.
4. **Ron 4 - tinjauan adversarial + perbaikan.** Kritikus meninjau PR sebelum
   orkestrator memutuskan merge.
5. **Rilis.** Setelah gate hijau, orkestrator menaikkan versi dan menerbitkan
   APK.

## Pembagian berkas (mencegah konflik)

- `layout-geometry`: `ui/ChatScreen.kt`, `ui/Mascot.kt` (satu-satunya yang
  menyentuh kode penempatan).
- `visual-qa`: `app/src/androidTest/**` (tes baru), `.github/workflows/android-emulator.yml`.
- `release-ci`: `app/build.gradle.kts`, `ROADMAP.md`, `.github/workflows/release-apk.yml`.
- `kritikus`: tanpa perubahan kode; menulis tinjauan.

## Gate rilis v1.10.5

- [ ] Tes instrumentasi membuktikan kaki maskot menempel di `field.top` dan
      pusatnya di pusat kolom (toleransi <= 1 dp), pada kolom 1 baris dan 4 baris.
- [ ] Screenshot emulator CI dilampirkan sebagai artifact.
- [ ] `assembleRelease` sukses, `apksigner` menunjukkan sertifikat rilis,
      `versionCode` 18 / `versionName` 1.10.5, sha256 dicatat di catatan rilis.
- [ ] `ROADMAP.md` diperbarui, release `v1.10.5` terbit dengan `app-release.apk`.
- [ ] Pengguna memasang APK dan mengonfirmasi tampilan di perangkat.

## Di luar cakupan

- Mengubah aset/gaya animasi Kitsune Maple (lompatan, jumlah frame, warna).
- Perbaikan lain di luar posisi maskot; penyesuaian lanjutan dicatat sebagai
  item baru di rencana ini.

## Catatan pelaksanaan (31 Des 2026)

- Akar masalah ganda: (1) `Modifier.size(100.dp, 76.dp)` dikoersi tinggi baris
  komposer (~56 dp) oleh `matchParentSize`, sehingga gambar termampat dan dasar
  panggung naik 19-22 dp; (2) penempatan berbasis dua `boundsInRoot()` masih
  menyisakan galat 6-10 dp pada keadaan awal (run emulator 53024623629).
- Perbaikan akhir: panggung digambar di dalam kotak kolom dengan `Modifier.layout`
  yang melaporkan ukuran 0x0 dan menempatkan diri pada offset tetap (landas
  1,5 dp = tebal garis), jadi tidak mungkin mengubah tinggi baris dan tidak
  bergantung pada pengukuran lintas pass.
- Bukti angka di emulator (run 53030366551): panggung 100,19 x 76,19 dp dan
  landas 1,90 dp pada satu baris, empat baris, pil gambar, dan chip; sebelumnya
  -9,5 dp sampai -14,1 dp.
- Tes `MascotPlacementTest` mengunci ukuran panggung, landas, dan kehadiran
  gambar; pengukuran piksel layar penuh dilakukan `tools/qa/measure_mascot.py`
  di gerbang rilis. Tes fontScale 1,3 dan tangkapan layar host dihapus karena
  mematikan proses/emulator di runner CI.
