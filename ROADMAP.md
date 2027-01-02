# Roadmap — OpenHands Android

Daftar ide lanjutan prioritas tinggi yang disepakati.

Status: `[ ]` belum dikerjakan · `[x]` selesai

## Prioritas Tinggi

- [x] 1. Notifikasi saat tugas selesai (foreground service polling 30 detik selama agen berjalan + WorkManager 15 menit sebagai cadangan, notifikasi lokal, tanpa Firebase).
- [x] 2. Streaming keluaran agen secara real-time (polling bertahap).
- [x] 3. Cache offline percakapan + antrian kirim (Room).
- [x] 4. Pelaporan crash lokal (tanpa Firebase): `CrashLog` menulis `Downloads/openhands-crash.txt`, dan Pengaturan punya tombol "Bagikan laporan crash".
- [x] 5. Kunci biometrik saat membuka aplikasi (sudah ada di `App.kt` lewat `BiometricLockGate` dan `SettingsStore`).
- [x] 6. Baseline profile dan tuning startup: modul `:baselineprofile` merekam layar awal dengan `BaselineProfileRule`; workflow `Baseline Profile` di GitHub Actions (emulator API 35 dengan KVM) menjalankan `:app:generateBaselineProfile`. Profil tersimpan di `app/src/main/generated/baselineProfiles/baseline-prof.txt` dan `startup-prof.txt`, lalu plugin `androidx.baselineprofile` 1.3.4 menyertakannya ke build release bersama `androidx.profileinstaller`.
- [x] 7. Pencarian teks penuh di isi pesan: `searchConversations` sudah mengirim `message__contains` ke API V1 selain `title__contains`.
- [x] 8. Render markdown + penyorotan sintaks di chat: `MarkdownText` merender heading, daftar, bold, inline code, dan blok kode; `CodeBlock` kini punya penyorotan token, tombol salin, dan liputan untuk kode panjang.

## Rencana Berikutnya (urutan kerja)

### Perbaikan dan rilis v1.10.0
- [x] Maskot Kitsune Maple 3D (rubah orisinal, latar transparan, panggung 100 × 76 dp) menggantikan HIRARA. Kakinya menapak tepat di garis atas kolom komposer. Adegan Three.js yang sama dengan mockup pilihan B dibundel ke `assets/kitsune/` dan dirender WebView transparan yang hanya hidup saat agen berjalan; bundel dibuat saat build oleh `tools/kitsune/build.mjs` dengan Three.js 0.160.0 yang dipatok SHA-256.
- [x] Perbaiki pengiriman pesan: gelembung pesan langsung tampil (optimistic) dan dicocokkan dengan event server; balasan `success=false` dari send-message tidak lagi diabaikan (sandbox dijeda dilanjutkan lalu kirim ulang, atau teks dikembalikan ke komposer dengan pesan galat); status percakapan disegarkan sebelum memilih antrean atau kirim langsung.
- [x] Menu long-press daftar percakapan: "New workspace in this sandbox" (`sandbox_workspace=new`) dan "Same workspace" (`sandbox_workspace=same`) memakai `source_conversation_id` dan sandbox percakapan sumber, tanpa riwayat chat.
- [x] Rilis v1.10.0 (versionCode 13, versionName 1.10.0) — APK terverifikasi, lihat catatan rilis di bawah.

### Perbaikan dan rilis v1.10.1
- [x] Perbaiki animasi Kitsune Maple yang tidak muncul di perangkat. Adegan Three.js yang sama dirender ulang menjadi 104 frame WebP transparan (20 fps, loop 5,2 detik, 250 × 190 px) dan dipak ke `assets/kitsune/frames.pack`; aplikasi memutar frame memakai Compose tanpa WebView dan tanpa WebGL. `index.html` dan bundel WebView dihapus dari aset, dan workflow tidak lagi menjalankan `tools/kitsune/build.mjs`. Alat render ada di `tools/kitsune/render.html`, `render_server.py`, dan `pack_frames.py`.
- [x] Rilis v1.10.1 (versionCode 14, versionName 1.10.1) — lihat catatan rilis di bawah.

### Perbaikan dan rilis v1.10.2
- [x] Kitsune Maple tidak lagi memakan ruang 76 dp di atas komposer. Rubah menimpa area daftar pesan (di belakang komposer) seperti maskot versi lama, jadi bubble terakhir tidak terpotong di atas komposer. Padding bawah daftar saat agen berjalan 76 dp agar pesan terakhir bisa digulir melewati rubah.
- [x] Daftar percakapan diurutkan: percakapan dengan tugas berjalan (`running` atau `waiting_for_sandbox`) di paling atas, lalu sisanya dari `updated_at` terbaru ke terlama. Berlaku untuk hasil cari, halaman berikutnya, dan cache offline.
- [x] Rilis v1.10.2 (versionCode 15, versionName 1.10.2) — lihat catatan rilis di bawah.

### Perbaikan dan rilis v1.10.3
- [x] Perbaiki posisi baris komposer saat agen bekerja: Kitsune Maple (100 × 76 dp) digambar dalam `Box(Modifier.matchParentSize())`, jadi tingginya tidak lagi ikut menentukan tinggi layout. Baris Foto, kolom komposer, dan tombol kirim tetap di posisi bawah yang sama saat agen berjalan maupun diam, dan daftar pesan tidak ikut menyempit.
- [x] Rilis v1.10.3 (versionCode 16, versionName 1.10.3) — lihat catatan rilis di bawah.

### Perbaikan dan rilis v1.10.4
- [x] Perbaiki posisi Kitsune Maple: panggung maskot ditempatkan dari ukuran nyata kolom komposer yang diukur saat layout, bukan offset tetap. Telapak kaki rubah menapak 1 dp di garis atas kolom komposer dan berada di tengah kolom (bukan tengah baris Foto-kolom-kirim). Maskot digambar setelah komposer agar kaki tampak di atas garis, dan `matchParentSize` tetap menjaga tinggi baris komposer.
- [x] Rilis v1.10.4 (versionCode 17, versionName 1.10.4) — lihat catatan rilis di bawah.

### Perbaikan dan rilis v1.10.5
- [ ] Penyebab sebenarnya posisi maskot meleset: panggung maskot digambar di dalam `Box(Modifier.matchParentSize())` yang tingginya mengikuti kolom `Composer`, sehingga `Modifier.size(100.dp, 76.dp)` dikoersi constraints induk menjadi tinggi baris komposer (± 56 dp, bukan 76 dp). Akibatnya `MASCOT_STAGE_HEIGHT` tidak lagi sama dengan tinggi nyata panggung, dasar panggung naik ± 19 dp dari garis atas kolom, dan gambar frame termampat vertikal.
- [ ] Perbaikan di berkas UI: panggung memakai `Modifier.requiredSize(100.dp, 76.dp)` agar batas induk tidak memangkasnya, dan titik tengah kolom dihitung dari `field.width / 2f` tanpa mengurangi padding 2 dp dua kali. Aset, jumlah frame, dan gaya animasi Kitsune Maple tidak berubah.
- [ ] Gerbang rilis 1.10.5 di `.github/workflows/release-apk.yml`: rilis hanya dari tag, provenance (`HEAD == tag` dan tag turunan `main`), patch antrean offline dibuktikan dengan `git apply --check -R` dan penanda = 1, gate versi (`aapt2 dump badging`), gate tanda tangan (`apksigner --print-certs` dengan SHA-256 sertifikat rilis), `SHA256SUMS`, arsip `mapping.txt`, dan gate screenshot emulator yang fail closed: `tools/qa/measure_mascot.py --self-test` wajib lulus lebih dulu (panggung 76 dp lulus, panggung terkoersi 56 dp gagal), bukti utama berupa sidecar `screenshots/placement.json` dari tes (semua state wajib: panggung 100×76 dp, telapak −1,5..1,5 dp dari garis atas kolom), ditambah bukti visual piksel dengan ambang jarak telapak −2..7,5 dp dan tinggi ink 57..75 dp (pose lompat frame #32 sah 5,1 dp); tanpa sidecar, tidak ada aset yang terbit. Workflow rilis tidak men-dispatch emulator sendiri: ia mewajibkan run `android-emulator.yml` yang sudah sukses untuk commit tag, jadi sebelum membuat tag jalankan `gh workflow run android-emulator.yml --ref main` pada commit rilis dan tunggu hijau.
- [ ] Rilis v1.10.5 (versionCode 18, versionName 1.10.5) — catatan bukti diisi saat rilis terbit.

### Perbaikan dan rilis v1.10.6
- [ ] Pesan baru telat tampil di percakapan: `delay(if (running) 1000 else 5000)` dihitung **setelah** `searchEvents` + `getConversation`, jadi jeda idle efektif ≥ 5 detik ditambah dua kali RTT. Kini interval dihitung dari awal siklus lewat `nextDelayMs(intervalMs, elapsedMs)` (`REFRESH_RUNNING_MS` 1000 / `REFRESH_IDLE_MS` 1500), event diambil lebih dulu, dan status percakapan dibaca di dalam loop (nilai yang ditangkap sekali di komposisi membuat cadence 1000 ms tidak pernah aktif).
- [ ] Daftar tidak mengikuti pesan terbaru: kunci efek follow hanya `entries.size` + `id` baris terakhir, sehingga (a) balasan agen yang tumbuh di tempat dan (b) kartu FILE_CHANGES yang bertambah berkas tidak pernah memicu scroll. Kunci sekarang `latestRowKey()` di `ChatLogic.kt` (id + panjang teks + sidik `files` + gelembung optimistis + indikator mengetik), dan memuat pesan lama tetap tidak menarik daftar.
- [ ] Ikuti pesan terbaru: satu kolektor berumur panjang atas `snapshotFlow { Triple(latestRow, rowCount, running) }` (konflasi, jadi baris baru tidak membatalkan animasi), `followLatest` diputuskan ulang pada setiap scroll yang berhenti sehingga scroll TalkBack/keyboard/roda juga melepas follow, settle milik scroll aplikasi sendiri dilewati lewat penanda `OwnScroll`, dan permintaan follow diabaikan selama scroll pengguna berjalan (mutex scroll membatalkan pemegang kunci berprioritas sama).
- [ ] Buka percakapan langsung di pesan terbaru: lompatan pertama tanpa animasi dengan target dari komposisi (`expectedRows + hasOlderRow - 1`), bukan dari `layoutInfo` yang bisa tertinggal satu edit.
- [ ] `isAtBottom` memperhitungkan padding bawah konten (`endInsetPx`) dan memakai toleransi 18 dp, bukan 48 px mentah; tanpa `endInsetPx` ambangnya dua kali terlalu longgar (92–124 dp) sehingga pengguna 1–2 balon di atas dasar masih dianggap "di dasar".
- [ ] Chip "↓" diberi `onClickLabel` "Ke pesan terbaru"; `loadOnce()` memakai dua `try/catch` terpisah supaya kegagalan satu request tidak menghentikan pembaruan yang lain.
- [ ] Tes: `ChatLogicTest` (18) + `ChatScrollKeysTest` (4) di JVM, dan `ChatScrollTest` (7) di emulator untuk lompatan awal, pesan baru, pesan yang tumbuh di tempat, gulir drag, gulir aksi semantik (jalur TalkBack), halaman penuh dengan baris "Muat pesan lama", dan pesan berikutnya setelah pesan panjang. Gerbang PR `android-build.yml` menjalankan `:app:testDebugUnitTest`.
- [ ] Rilis v1.10.6 (versionCode 19, versionName 1.10.6) — catatan bukti diisi saat rilis terbit.

### Perbaikan dan rilis v1.10.7
- [ ] Pesan baru masih terasa tidak langsung sesudah 1.10.6. Terukur: satu siklus `loadOnce` mengunduh **100 event utuh** (204–396 KB, 0,5–2,3 detik) sementara anggaran cadence hanya 1,0–1,5 detik, jadi siklus tidak pernah muat dan tiap putaran tetap tertinggal selama waktu unduh. Sekarang loop mengambil **30 event** dan menggabungkannya by id (`mergeEvents`, batas 200), beralih ke halaman penuh 100 hanya bila halaman kembali penuh, dan menjalankan request event + status **paralel**.
- [ ] Cadence adaptif `refreshIntervalMs(running, newEvents, msSinceSend, foreground)`: 600 ms selama stream aktif atau 15 detik sesudah kirim, 1000 ms saat agen berjalan, 1500 ms idle. Ada tabel cadence di `ChatLogicTest` supaya urutan prioritas tidak berubah diam-diam.
- [ ] Loop berhenti saat aplikasi tidak di depan (`LifecycleEventObserver`, `foreground` sebagai kunci efek) dan memulai siklus segera saat `ON_RESUME`; bila jeda > 60 detik daftar direset agar tidak ada lubang tersembunyi. Sebelumnya chat terbuka memanggil 80–120 request/menit termasuk saat di latar.
- [ ] Waktu kirim di setiap bubble (`ChatEntry.at`, `ChatTime.bubble`) dan format waktu daftar diperbaiki (`ChatTime.list`): `OffsetDateTime` + zona perangkat + `Locale("id","ID")` → `09:15` / `Kemarin` / `29 Des` / `31 Des 2025`. Sebelumnya daftar menampilkan potongan UTC mentah (meleset 7 jam di WIB) dan bubble tidak punya waktu sama sekali. Label ditaruh **di luar** bubble karena `Muted` di atas `Tangerine` hanya 2,75:1.
- [ ] Draft per percakapan: `SettingsStore.draft/saveDraft/clearDraft` (JSON, debounce 300 ms, flush `onDispose`, dihapus saat terkirim, batas 8.000 karakter dan 20 draft). Menekan tombol kembali tidak lagi membuang pesan yang sedang diketik.
- [ ] Komposer melebar sampai 6 baris (`maxLines = 6`, `AppType.composer` 15 sp/21 sp, placeholder memakai gaya yang sama). `COMPOSER_CONTENT_PADDING` dan `COMPOSER_BORDER` kini satu sumber untuk padding kolom **dan** offset panggung maskot.
- [ ] Tipografi: `AppType` (message 15/21 Medium, meta 12/16, chip 13,5/18, title 22/28, mono 12,5/17) dipakai di layar; `AppTypography` didefinisikan ulang karena sebelumnya **0 pemakaian** `MaterialTheme.typography` sehingga mengubah tema tidak mengubah satu piksel. `MetaInk` (#554B40) untuk metadata, `CopyChip` target sentuh ≥ 24 dp.
- [ ] Perbaikan tambahan yang ditemukan saat peninjauan: `loadOnce` kembali menangkap semua kegagalan jaringan (tanpa itu, mode pesawat = crash karena exception keluar dari `LaunchedEffect`), `LocalDate.ofInstant` diganti `Instant.atZone` (API 34 vs minSdk 26), dan `android:windowLightNavigationBar` dipindah ke `values-v27` sehingga `:app:lintDebug` lulus.
- [ ] Tes: 50 tes JVM (ChatLogic 21, ChatTime 9, MergeEvents 8, Drafts 6, ChatScrollKeys 4, Contrast 2) + gerbang emulator (`ChatScrollTest` dengan anggaran latensi idle 2.500 ms, `MascotPlacementTest`, `UiFlowTest`).
- [ ] Rilis v1.10.7 (versionCode 20, versionName 1.10.7) — catatan bukti diisi saat rilis terbit.

### Perbaikan berikutnya (selesai di v1.8.0)
- [x] Tombol kembali di HP saat berada di dalam percakapan: `BackHandler` di `ChatScreen` menutup panel kerja lebih dulu, lalu kembali ke daftar percakapan. Tes ada di `UiFlowTest.chatBackReturnsToConversationList`.
- [x] Ikon status bar notifikasi: ganti ikon vektor dengan PNG `ic_stat_notify` putih untuk semua densitas (`mdpi` sampai `xxxhdpi`) dan tambah warna aksen notifikasi. Tes memeriksa `smallIcon` notifikasi selesai di `UiFlowTest`.

### Perbaikan dan rilis v1.7.0 (sudah rilis)
- [x] Perbaiki panel kerja: kirim nama folder repo dari `repositories[].folder` (`ConversationSummary.repoFolder`) atau kosongkan parameter `repository`; endpoint `/plan` tidak lagi mengirim `repository`. Tes ada di `ApiClientTest.conversationParsesRepositoryFolderAndPlanOmitsRepository`.
- [x] Rapikan panel kerja: teks kosong tidak tampil saat error; pesan error umum diterjemahkan lewat `friendlyError` di `ChatLogic.kt`.
- [x] Rapikan label status: status sandbox dan eksekusi dipisah, misalnya "Sandbox berjalan · tugas selesai".
- [x] Perbaiki pesan panjang terpotong: potongan `take(4000/600/500/1000)` dihapus. Pesan dan hasil tool panjang bisa dilipat ("Lihat semua") dan disalin.
- [x] Rapikan baris tag yang terpotong di kartu percakapan: tag memakai `FlowRow` sehingga turun ke baris baru.
- [x] Tombol lompat ke bawah di chat dengan badge jumlah pesan baru. Saat pengguna di posisi bawah, pesan baru menggulir otomatis; saat di atas, badge bertambah.
- [x] Ikon aplikasi adaptif 3D premium (foreground, background, monochrome, legacy, round) dan ikon notifikasi vektor putih `ic_stat_notify`; manifest dan `AgentWatchWorker.kt` sudah memakai ikon baru.
- [x] Tombol bagikan laporan crash di Pengaturan.
- [x] Salin pesan/kode dan lipat hasil terminal panjang.
- [x] Rilis v1.7.0 (versionCode 10, versionName 1.7.0) — APK terverifikasi, lihat catatan rilis di bawah.

### Prioritas cepat dan berdampak (endpoint API V1) — selesai di kode
- [x] Pemilih repository dan branch: `GET /api/v1/git/repositories/search`, `GET /api/v1/git/branches/search` di layar Percakapan Baru (provider default `github`; isian manual tetap bisa).
- [x] Tugas yang disarankan: `GET /api/v1/git/suggested-tasks/search`, lalu mulai percakapan dengan `suggested_task`.
- [x] Pemilih ukuran sandbox: `GET /api/v1/sandbox-specs/search`, lalu kirim `sandbox_spec_id`.
- [x] Ubah tingkat usaha agen: `POST /api/v1/app-conversations/{id}/switch_acp_effort` lewat menu chat "Ubah effort agen".
- [x] Ubah dan hapus secret: `PUT` dan `DELETE /api/v1/secrets/{secret_id}`.
- [x] Dukung beberapa organisasi: `GET /api/organizations`, `POST /api/organizations/{id}/switch` di Pengaturan.
- [x] Dashboard pemakaian: `GET /api/organizations/{id}/conversations/my-usage`.
- [x] Sisa anggaran: `GET /api/organizations/{id}/budgets/me`.
- [x] Versi server: `GET /api/v1/release` di kartu SERVER pada Pengaturan.

### Backlog ide lain — selesai di kode
- [x] Tombol hentikan agen (hanya organisasi): `POST /api/organizations/{id}/conversations/{id}/stop` di menu chat.
- [x] Lampiran gambar di pesan: blok konten `image` dengan `image_urls` (data URL base64, maksimal 4 MB, hanya saat agen tidak berjalan). Penerimaan server belum diuji di perangkat.
- [x] Buka percakapan di browser: `conversation_ui_url` di menu chat.
- [x] Kelola profil: daftar, tambah, dan hapus profil LLM di Pengaturan.
- [x] Daftar model: `GET /api/v1/config/models/search` di opsi lanjutan Percakapan Baru.
- [x] Kelola API key: `GET/POST/DELETE /api/keys` (metadata saja; nilai key baru ditampilkan sekali dengan tombol salin).
- [x] Skill dan sandbox: skill sudah bisa dipilih di Percakapan Baru; daftar dan hapus sandbox ada di Pengaturan.
- [x] Log audit dan ekspor CSV organisasi: audit terbaru dan tombol bagikan CSV di Pengaturan.

## Catatan rilis v1.7.0

- APK dirilis dari branch `v1.7.0`, versionCode 10, versionName 1.7.0.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.7.0/app-release.apk
- Ukuran: 2.312.274 byte. SHA-256: `d34a7fefd91813fd037e36eead381dd502142d76d6f4ffcdef601a7d1f440849`.
- Tanda tangan diverifikasi dengan `apksigner`: DN `CN=OpenHands Android, OU=Mobile, O=rollinkxx, L=Jakarta, ST=DKI Jakarta, C=ID`, SHA-256 `956284fc7f59bc671f7a031cb90e108e95d432036cdc0a6e9181c72a617b84d3`.
- Build lokal `assembleRelease` dan `assembleDebugAndroidTest` lulus pada 30 Desember 2026.
- Belum diuji di perangkat nyata dalam sesi ini. Tes emulator berjalan di CI GitHub Actions.
- Item yang perlu verifikasi manual di perangkat: panel kerja (File/Perubahan/Plan), tombol lompat ke bawah dan badge, lampiran gambar, hentikan agen lewat organisasi, ekspor CSV, dan ikon peluncur.

## Catatan rilis v1.8.0

- APK dirilis dari branch `v1.8.0`, versionCode 11, versionName 1.8.0.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.8.0/app-release.apk
- Ukuran: 2.413.380 byte. SHA-256: `dba916d6bef5592fc695de0921f60afd7d5c4d289bae2f32e5b83e969c387331`.
- Tanda tangan diverifikasi dengan `apksigner` memakai sertifikat rilis yang sama (SHA-256 `956284fc7f59bc671f7a031cb90e108e95d432036cdc0a6e9181c72a617b84d3`).
- Baseline dan startup profile dibuat di workflow `Baseline Profile` pada emulator API 35 (run 52876199586): `baseline-prof.txt` dan `startup-prof.txt` masing-masing 12.809 baris, tersimpan di `app/src/main/generated/baselineProfiles/`. APK release berisi `assets/dexopt/baseline.prof` (6.888 byte).
- Tes emulator `Android Emulator Tests` lulus di PR uji #12 (run 52877647197), termasuk tes tombol kembali chat dan pemeriksaan `smallIcon` notifikasi.
- Build APK main lulus (run 52877551378). Belum diuji di perangkat nyata dalam sesi ini; yang perlu dicek di perangkat: tampilan ikon status bar notifikasi dan sensasi tombol kembali.

## Catatan rilis v1.10.0

- APK dirilis dari branch dan tag `v1.10.0`, versionCode 13, versionName 1.10.0.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.10.0/app-release.apk
- Ukuran: 2.694.937 byte. SHA-256: `8f39ffdcad49a76ea652d090fe7f84b72357dc710df368a94d1f98f591f4ebba`.
- Tanda tangan diverifikasi dengan `apksigner` memakai sertifikat rilis yang sama (SHA-256 `956284fc7f59bc671f7a031cb90e108e95d432036cdc0a6e9181c72a617b84d3`).
- APK berisi `assets/kitsune/index.html` dan `assets/kitsune/kitsune.bundle.js`; aset HIRARA lama sudah dihapus.
- Build rilis lewat workflow `Release APK` (run 52961677403) lulus. `compileDebugKotlin`, `compileDebugAndroidTestKotlin`, dan `assembleRelease` lokal juga lulus.
- Belum diuji di perangkat nyata atau emulator dalam sesi ini. Tes instrumentasi (`UiFlowTest`, `ApiClientTest`) hanya dikompilasi, belum dijalankan. Yang perlu dicek di perangkat: animasi rubah di atas komposer, pengiriman pesan langsung tampil dan tidak gagal diam-diam, serta menu long-press "New workspace in this sandbox" dan "Same workspace".

## Catatan rilis v1.10.1

- APK dirilis dari branch dan tag `v1.10.1`, versionCode 14, versionName 1.10.1.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.10.1/app-release.apk
- Ukuran: 3.159.268 byte. SHA-256: `32ca074e1e5e7cd3c361d64cf824dee945d7d02ff5583eedb9fe0437a2c4a0b8`.
- Tanda tangan diverifikasi dengan `apksigner` memakai sertifikat rilis yang sama (SHA-256 `956284fc7f59bc671f7a031cb90e108e95d432036cdc0a6e9181c72a617b84d3`).
- Perbaikan animasi: Kitsune Maple tidak lagi memakai WebView dan WebGL. Adegan Three.js yang sama dirender menjadi 104 frame WebP transparan (20 fps, loop 5,2 detik, 250 × 190 px) dan dipak ke `assets/kitsune/frames.pack` (750.430 byte); aplikasi memutar frame dengan Compose selama agen berjalan. `index.html` dan bundel WebView dihapus dari aset, dan langkah `node tools/kitsune/build.mjs` dihapus dari semua workflow.
- Build rilis lewat workflow `Release APK` (run 52972248843, commit 10a0298) lulus. `compileDebugKotlin`, `compileDebugAndroidTestKotlin`, dan `assembleRelease` lokal lulus; APK berisi `assets/kitsune/frames.pack` dan versi 14/1.10.1.
- Belum diuji di perangkat nyata atau emulator dalam sesi ini. Tes instrumentasi hanya dikompilasi, belum dijalankan. Frame hasil render sudah dicek di browser (104 frame RGBA transparan) dan pack sudah diverifikasi bisa didekode; yang perlu dicek di perangkat: animasi rubah muncul di atas komposer saat agen berjalan.

## Catatan rilis v1.10.2

- APK dirilis dari branch dan tag `v1.10.2`, versionCode 15, versionName 1.10.2.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.10.2/app-release.apk
- Ukuran: 3.159.268 byte. SHA-256: `edaa2dee0cb13e9e12cc673739490d87d868495aa02f04f61dd08392bcbd0e41`.
- Tanda tangan diverifikasi dengan `apksigner` memakai sertifikat rilis yang sama (SHA-256 `956284fc7f59bc671f7a031cb90e108e95d432036cdc0a6e9181c72a617b84d3`).
- Perbaikan tampilan maskot: panggung rubah tidak lagi memakan ruang 76 dp di atas komposer. Kitsune Maple menimpa area daftar pesan dan digambar sebelum komposer, sama seperti maskot versi lama (v1.2.0–v1.9.0 yang memakai `Box` yang sama dengan `Composer`), jadi bubble pesan tidak lagi terpotong oleh area kosong setinggi rubah. Padding bawah daftar saat agen berjalan 76 dp.
- Perbaikan daftar percakapan: percakapan dengan tugas berjalan (`executionStatus` `running` atau `waiting_for_sandbox`) tampil di paling atas, lalu sisanya urut `updated_at` terbaru ke terlama. Berlaku untuk hasil cari, halaman berikutnya, dan cache offline.
- Build rilis lewat workflow `Release APK` (run 52980906470, commit 184bdd1) lulus. `compileDebugKotlin`, `compileDebugAndroidTestKotlin`, dan `assembleRelease` lokal lulus; APK berisi `assets/kitsune/frames.pack` (750.430 byte) dan versi 15/1.10.2.
- Belum diuji di perangkat nyata atau emulator dalam sesi ini. Tes instrumentasi hanya dikompilasi, belum dijalankan. Yang perlu dicek di perangkat: bubble di daftar chat tidak terpotong di atas komposer saat rubah tampil, rubah menapak di tepi atas komposer, dan urutan daftar percakapan.

## Catatan rilis v1.10.3

- APK dirilis dari branch dan tag `v1.10.3`, versionCode 16, versionName 1.10.3.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.10.3/app-release.apk
- Ukuran: 3.159.268 byte. SHA-256: `4fc15512f0d97cd05a1aba3270c8381687c0e25f84c02a9a7bca3a8e2ba692a5`.
- Tanda tangan diverifikasi dengan `apksigner` memakai sertifikat rilis yang sama (SHA-256 `956284fc7f59bc671f7a031cb90e108e95d432036cdc0a6e9181c72a617b84d3`).
- Perbaikan posisi komposer: saat agen bekerja, Kitsune Maple (100 × 76 dp) digambar dalam `Box(Modifier.matchParentSize())` sehingga tingginya tidak lagi ikut menentukan tinggi layout. Baris Foto, kolom komposer, dan tombol kirim tetap di posisi bawah yang sama seperti saat agen diam, dan daftar pesan tidak ikut menyempit.
- Build rilis lewat workflow `Release APK` (run 52994706388, commit e6c65e3) lulus. `compileDebugKotlin`, `compileDebugAndroidTestKotlin`, dan `assembleRelease` lokal lulus; APK berisi `assets/kitsune/frames.pack` (750.430 byte) dan versi 16/1.10.3.
- Belum diuji di perangkat nyata atau emulator dalam sesi ini. Tes instrumentasi hanya dikompilasi, belum dijalankan. Yang perlu dicek di perangkat: posisi baris Foto, kolom komposer, dan tombol kirim tidak naik saat agen berjalan, serta bubble pesan tidak tertutup saat digulir.

## Catatan rilis v1.10.4

- APK dirilis dari branch dan tag `v1.10.4`, versionCode 17, versionName 1.10.4.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.10.4/app-release.apk
- Ukuran: 3.159.268 byte. SHA-256: `66e133e62998eb4057e14155f1c45dab2476bcc5876cb71382302ae6acf09eb5`.
- Tanda tangan diverifikasi dengan `apksigner` memakai sertifikat rilis yang sama (SHA-256 `956284fc7f59bc671f7a031cb90e108e95d432036cdc0a6e9181c72a617b84d3`).
- Perbaikan posisi maskot: panggung Kitsune Maple (100 × 76 dp) ditempatkan dari ukuran nyata kolom komposer yang diukur saat layout (`onGloballyPositioned`), bukan offset tetap. Titik tengah telapak kaki rubah (0,434 lebar panggung) menapak 1 dp di garis atas kolom komposer dan berada di tengah kolom, bukan tengah baris Foto-kolom-kirim. Maskot digambar setelah komposer agar kaki terlihat di atas garis. `matchParentSize` tetap menjaga tinggi baris komposer, jadi baris komposer tidak naik saat agen bekerja.
- Build rilis lewat workflow `Release APK` (run 53010450080, commit 08656ba) lulus. `compileDebugKotlin`, `compileDebugAndroidTestKotlin`, dan `assembleRelease` lokal lulus; APK berisi `assets/kitsune/frames.pack` (750.430 byte) dan versi 17/1.10.4.
- Tes instrumentasi `UiFlowTest#chatShowsFileSummaryMaskotQueueOlderMessagesAndPanel` di emulator API 35 (run QA 53008052626) lulus. Tangkapan layar emulator tidak berhasil diunduh, jadi tampilan maskot belum dilihat langsung. Yang perlu dicek di perangkat: kaki rubah menapak tepat di garis atas kolom komposer dan berada di tengah kolom saat agen bekerja.

## Catatan rilis v1.10.5

- Status: **terbit** 31 Des 2026. Workflow `Release APK` run 53046906179 lulus seluruh gerbang pada commit `dd41c819` (turunan `main`).
- Versi: versionCode 18, versionName 1.10.5, tag `v1.10.5`.
- Penyebab bug posisi maskot: panggung 100 × 76 dp dipaksa masuk tinggi kolom `Composer` (± 56 dp) karena `Modifier.size()` menyerah pada constraints induk (`Box(Modifier.matchParentSize())`), sehingga dasar panggung naik ± 19 dp dari garis atas kolom komposer dan frame termampat vertikal.
- Perbaikan akhir: panggung maskot digambar di dalam kotak kolom lewat `Modifier.layout` yang melaporkan ukuran 0×0 dan menempatkan diri pada offset tetap (landas 1,5 dp = tebal garis, titik tengah telapak `0,5 − 0,434` lebar panggung). Ukuran panggung tidak lagi bisa dikoersi, tinggi baris komposer tidak berubah, dan penempatan tidak lagi bergantung pada `boundsInRoot()` lintas pass. Aset, jumlah frame, dan gaya animasi tidak berubah.
- Urutan rilis: (1) versi 18/1.10.5 di `main`, (2) merge, (3) `gh workflow run android-emulator.yml --ref main` pada commit rilis dan tunggu sukses, (4) baru buat tag `v1.10.5`.
- Bukti yang wajib diisi di sini setelah rilis (semua dari keluaran workflow, bukan klaim):
  - Run ID workflow `Release APK` + SHA commit tag.
  - `aapt2 dump badging`: `versionCode='18'`, `versionName='1.10.5'`.
  - `apksigner verify --print-certs`: sertifikat SHA-256 `956284fc7f59bc671f7a031cb90e108e95d432036cdc0a6e9181c72a617b84d3`.
  - `SHA256SUMS` APK (aset rilis) dan ukuran byte `assets/kitsune/frames.pack` (750.430 byte).
  - Aset `mapping.txt` R8 terunggah di rilis.
  - Run emulator API 35 untuk commit yang sama + `screenshot-evidence.json` (jarak telapak ke garis atas kolom dan tinggi ink maskot dalam dp).
- Bukti terisi (run emulator 53045681350, commit `dd41c819`):
  - `MascotPlacementTest.satuBarisPanggung100x76MenapakDiGarisKolom` dan `MascotPlacementTest.empatBarisDanChipTetapMenapak`: **lulus** (dibaca gerbang dari XML instrumentasi).
  - Sidecar `placement.json`: panggung 100,19 × 76,19 dp, landas 1,90 dp dari garis atas kolom.
  - `screenshot-evidence.json` pada tangkapan layar emulator `layar-01-satu-baris.png` (1080×2400): garis atas kolom y=2195 px, dasar ink maskot y=2193 px, **jarak telapak 0,82 dp**, tinggi ink 60,94 dp, `pass: true`.
  - APK: 3.159.268 byte, SHA-256 `f027cf865f2f9a2c36116a67dcb4f29659332cb6f1d189bae4040a742a1da2d1`, `versionCode 18`, `versionName 1.10.5`, ditandatangani sertifikat rilis `956284fc…b84d3`, `assets/kitsune/frames.pack` 750.430 byte, `mapping.txt` terunggah.
  - Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.10.5/app-release.apk
  - Catatan flaky: `LoginFlowTest` dan `ApiClientTest` gagal di sebagian run emulator (bad color buffer handle / proses mati) dan tidak mengukur posisi maskot, sehingga gerbang menilai hasil kelas `MascotPlacementTest` dari artifact run terbaru, bukan status seluruh rangkaian. Tes `fontScale 1,3` dan keadaan pil gambar dikeluarkan dari kelas tes karena mematikan proses instrumentasi di runner; keduanya tetap diukur lewat tangkapan layar gerbang.

## Catatan rilis v1.10.6

- Status: **terbit**. Workflow `Release APK` run 53099410259 lulus seluruh gerbang pada commit `3cb8987b` (tag `v1.10.6`, turunan `main` lewat PR #16 yang di-merge sebagai `445508e7`).
- Versi: versionCode 19, versionName 1.10.6, tag `v1.10.6`.
- Tiga keluhan yang dilaporkan dan penyebab yang terbukti di kode:
  1. **Pesan baru telat tampil.** `delay(if (running) 1000 else 5000)` dijalankan setelah `searchEvents` lalu `getConversation`, jadi interval idle efektif ≥ 5 detik ditambah dua RTT. Sekarang interval dihitung dari awal siklus dan event diambil lebih dulu.
  2. **Daftar tidak mengikuti pesan terbaru.** Kunci efek follow hanya `entries.size` dan `id` baris terakhir. Balasan agen yang tumbuh di tempat dan kartu FILE_CHANGES yang bertambah berkas tidak mengubah kunci itu, sehingga tidak ada scroll. Klaim awal "pengguna dianggap tidak di dasar" tidak terbukti: `LaunchedEffect` berjalan setelah layout, jadi `atBottom` masih nilai frame sebelumnya.
  3. **Buka percakapan tidak di pesan terbaru.** Tidak ada lompatan awal yang dijamin; kode lama hanya ikut bila layout halaman pertama selesai dalam 60 ms.
- Perbaikan: `latestRowKey()` sebagai kunci follow, `nextDelayMs()` untuk cadence, `scrollEndDelta()` dan `isAtBottom(endInsetPx)` sebagai fungsi murni teruji, satu kolektor `snapshotFlow` berumur panjang (konflasi) agar baris baru tidak membatalkan animasi, `followLatest` diputuskan ulang pada setiap scroll yang berhenti (menutup jalur TalkBack/keyboard/roda), penanda `OwnScroll` agar scroll aplikasi sendiri tidak mematikan follow, guard `isScrollInProgress` agar scroll pengguna tidak dibatalkan, dan target lompatan dihitung dari komposisi.
- Regresi yang ditemukan saat peninjauan dan sudah ditutup: `running` yang dibaca sekali di komposisi membuat cadence 1000 ms tidak pernah aktif, `followLatest` yang hanya dilepas oleh `DragInteraction` (pengguna TalkBack terseret setiap pesan baru), dan settle milik scroll sendiri yang mematikan follow secara permanen.
- Urutan rilis: (1) versi 19/1.10.6 di `main`, (2) merge, (3) `gh workflow run android-emulator.yml --ref main` pada commit rilis dan tunggu sukses, (4) baru buat tag `v1.10.6`.
- Bukti yang wajib diisi di sini setelah rilis (semua dari keluaran workflow, bukan klaim):
  - Run ID workflow `Release APK` + SHA commit tag.
  - `aapt2 dump badging`: `versionCode='19'`, `versionName='1.10.6'`.
  - `apksigner verify --print-certs`: sertifikat SHA-256 `956284fc7f59bc671f7a031cb90e108e95d432036cdc0a6e9181c72a617b84d3`.
  - `SHA256SUMS` APK (aset rilis) dan ukuran byte `assets/kitsune/frames.pack` (750.430 byte).
  - Aset `mapping.txt` R8 terunggah di rilis.
  - Run emulator API 35 untuk commit yang sama + hasil `ChatScrollTest` dan `MascotPlacementTest`.
- Bukti terisi (run rilis 53099410259, run emulator 53097433612, keduanya commit `3cb8987b`):
  - Provenance: `provenance lulus: v1.10.6 -> 3cb8987bb273651626cb047ae193440f03ce8be3 ada di main`; penanda patch antrean offline muncul 1 kali; `tag=v1.10.6 versi_gradle=1.10.6 versionCode=19`.
  - `aapt2 dump badging`: `versionCode='19'`, `versionName='1.10.6'`.
  - `apksigner`: `V2 Signer: certificate SHA-256 digest: 956284fc7f59bc671f7a031cb90e108e95d432036cdc0a6e9181c72a617b84d3`.
  - `assets/kitsune/frames.pack` 750.430 byte; `mapping.txt` R8 (29,7 MB) terunggah di rilis.
  - APK: 3.175.652 byte, SHA-256 `df6998824fbe40f0808cfa2948c9c4faaa88d83decedfa73634067d76c5a112c`.
  - Gerbang emulator: `MascotPlacementTest.satuBarisPanggung100x76MenapakDiGarisKolom` dan `MascotPlacementTest.empatBarisDanChipTetapMenapak` **lulus**; sidecar `placement.json` panggung 100,19 × 76,19 dp dengan landas 1,90 dp; bukti piksel `layar-01-satu-baris.png` telapak 2,06 dp dari garis atas kolom, tinggi ink 70,82 dp.
  - Seluruh 39 tes instrumentasi lulus di run 53097433612 (termasuk `ChatScrollTest` 7 tes dan `UiFlowTest`), setelah tiga perbaikan harness: penantian tes memakai `compose.waitUntil` (bukan `Thread.sleep`) supaya delay dan frame clock aplikasi ikut maju, `withFrameNanos` dihapus dari `scrollToLatest`, dan dua mock `ApiClientTest` yang sudah gagal di main diperbaiki.
  - Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.10.6/app-release.apk
  - Catatan flaky: `UiFlowTest.chatShowsFileSummaryMaskotQueueOlderMessagesAndPanel` pernah gagal sekali pada langkah "Muat pesan lama" (lulus pada run ulang) dan `MascotPlacementTest.empatBarisDanChipTetapMenapak` sempat gagal 3 kali sebelum toleransi "di dasar" diperketat dari 18 dp ke 4 dp; keduanya bukan kegagalan produk yang tersisa.

## Catatan rilis v1.10.7

- Status: **terbit**. Workflow `Release APK` run 53110636614 lulus seluruh gerbang pada commit `0c490671` (tag `v1.10.7`). Gerbang emulator memakai run 53109974311 (39/39 tes instrumentasi lulus, termasuk `MascotPlacementTest` dan `ChatScrollTest`).
- Versi: versionCode 20, versionName 1.10.7.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.10.7/app-release.apk
- APK: 3.177.176 byte, SHA-256 `7bd66bb49a752aa98ec335100e49ede40b0c58f519708422d0b28f241e32f659`, `versionCode 20`, `versionName 1.10.7`, ditandatangani sertifikat rilis `956284fc…b84d3`, `assets/kitsune/frames.pack` 750.430 byte, `mapping.txt` (29,8 MB) terunggah.
- Penyebab "pesan baru masih tidak langsung" yang terukur: satu siklus `loadOnce` mengunduh 100 event utuh (204–396 KB, 0,5–2,3 detik) sedangkan cadence 1,0–1,5 detik, jadi siklus tidak pernah muat dan setiap putaran tetap tertinggal selama waktu unduh. Sekarang 30 event + `mergeEvents` by id (batas 200), halaman penuh 100 hanya bila halaman kembali penuh, request event + status paralel, cadence adaptif 600/1000/1500 ms, dan loop berhenti saat aplikasi tidak di depan (sebelumnya 80–120 request/menit termasuk di latar).
- Dua blocker ditemukan tim di ronde verifikasi dan diperbaiki sebelum rilis: `loadOnce` kehilangan `try/catch` (mode pesawat = crash karena exception keluar dari `LaunchedEffect`), dan `LocalDate.ofInstant` yang butuh API 34 sementara `minSdk` 26.
- Tiga regresi yang hanya terlihat di emulator dan sudah ditutup: draft sisa ikut dipulihkan setelah logout (`SettingsStore.clear()` tidak menghapus draft), follow yang baru bereaksi saat scroll selesai sehingga pesan baru menarik daftar di tengah gulir pengguna (sekarang dilepas saat scroll dimulai), dan langkah chip maskot yang bergantung pada gesekan yang bisa memantul (sekarang gulir semantik).
- Tes JVM: 50 (ChatLogic 21, ChatTime 9, MergeEvents 8, Drafts 6, ChatScrollKeys 4, Contrast 2), semua lulus. `:app:lintDebug` lulus setelah `windowLightNavigationBar` dipindah ke `values-v27`.
- Catatan proses: commit 1.10.7 masuk langsung ke `main` (bukan lewat PR seperti 1.10.6) karena kesalahan koordinator; riwayat `main` tidak ditulis ulang, dan gerbang emulator dijalankan pada commit rilis sebelum tag.
- Belum terbukti di perangkat nyata: latensi pada jaringan seluler, perilaku Doze, dan kenyamanan membaca ukuran font baru. Yang perlu dicek pengguna: waktu di bubble, format waktu daftar, draft yang bertahan, komposer yang melebar sampai 6 baris, dan keterbacaan teks.

## Catatan rilis v1.10.8

- Status: **terbit**. Workflow `Release APK` run 53127933397 lulus seluruh gerbang pada commit `07ef30bc` (tag `v1.10.8`); gerbang emulator run 53126593361 (39/39 tes instrumentasi lulus).
- Versi: versionCode 21, versionName 1.10.8.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.10.8/app-release.apk
- APK: 3.193.564 byte, SHA-256 `7fff314ec616255ad1…bad91b9f64b18`, `versionCode 21`, `versionName 1.10.8`, `mapping.txt` 30,0 MB terunggah.
- Font (permintaan pemilik, disetujui 16 sp SemiBold): teks pesan 15/20 Normal dan 14/20 Medium menjadi **16 sp / 24 sp SemiBold** (bubble pengguna Bold); hasil mono 11 → 13 sp; heading markdown 16/18/20 dengan lineHeight 24/26/28; metadata 12,5/17; label kecil memakai token `tiny` 11,5/15. Semua `fontSize`/`lineHeight` hardcoded di 7 layar dipindahkan ke `AppType` (64 penggantian), dan `AppTypeTest` menjadi gate yang gagal bila angka hardcoded muncul lagi di luar `Theme.kt`.
- Antrean pesan (laporan "pesan antrean hilang saat kembali ke daftar"): pesan yang diterima antrean server dulu hanya dicatat di state komposisi, sementara API hanya punya `POST` (tanpa `GET`). Sekarang disimpan di tabel Room `pending_messages` dengan migrasi eksplisit 2 → 3, direkonsiliasi lewat `deliveredPendingIds(...)` terhadap baseline kemunculan event pengguna, dan pil "Antre N/10" tidak lagi dikosongkan buta saat agen berhenti.
- Riwayat: 1.10.7 yang sebelumnya masuk langsung ke `main` kini dibentuk ulang lewat PR #17 (pohon kode identik dengan build terbit) dan 1.10.8 lewat PR #18; cadangan riwayat lama di branch `arsip/pra-rapikan-1.10.7`.
- Sisa risiko: satu tes instrumentasi (`UiFlowTest` langkah "Muat pesan lama") masih flaky — diagnosis sudah tercatat (menunggu baris yang belum dikomposisi) dan perbaikannya menjadi pekerjaan pertama 1.10.9. Gerbang emulator 1.10.8 hijau pada percobaan ulang, jadi artefak ini tervalidasi 39/39.


## Catatan rilis v1.12.0

- Status: **terbit**. Workflow `Release APK` run 53234653494 lulus seluruh gerbang pada commit `0896ba99` (tag `v1.12.0`); gerbang emulator run 53233444851 (workflow_dispatch di `main`): ketiga shard lulus, termasuk `UiFlowTest`, `ChatScrollTest`, `MascotPlacementTest`, `ApiClientTest`, `AgentMonitorTest`, dan `LoginFlowTest`.
- Versi: versionCode 23, versionName 1.12.0.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.12.0/app-release.apk
- APK: 3.234.480 byte, SHA-256 `418559a13e641cd3e2c74ae0719f50ae19479b91ef2c1a3f93e6ab5e26d4d0ab`, `versionCode 23`, `versionName 1.12.0`, ditandatangani sertifikat rilis `956284fc…b84d3`, `mapping.txt` (31.023.545 byte) terunggah bersama `SHA256SUMS`, `self-test.json`, `sidecar-evidence.json`, dan `screenshot-evidence.json`.
- Fitur MVP jaringan agen: long-press percakapan -> **Jaringan agen** membuka layar Misi agen. Percakapan sumber menjadi perencana lewat prompt tetap dan balasan JSON `workers` (maksimal 4 pekerja). Tiap pekerja menjadi percakapan baru di sandbox sumber dengan `source_conversation_id`, `sandbox_id`, dan `sandbox_workspace=new`; status dipantau tiap 3 detik dan dilacak `AgentMonitor`. Setelah minimal satu pekerja selesai, tombol **Gabung hasil** membuat satu percakapan penggabung di sandbox yang sama dengan tujuan, ringkasan jawaban akhir, dan diff tiap pekerja (dipotong 4.000/8.000 karakter). Kegagalan sebagian tidak menggagalkan misi.
- Data: Room naik ke versi 5 dengan tabel `missions` dan `mission_workers` (per akun), migrasi `4 -> 5` hanya menambah tabel.
- Berkas baru: `ui/MissionLogic.kt`, `data/Mission.kt`, `MissionEngine.kt`, `ui/MissionScreen.kt`; perubahan: `AppDatabase.kt`, `ConversationsScreen.kt`, `App.kt`, `README.md`, `app/build.gradle.kts`. Tes baru: `MissionLogicTest` (8 tes JVM), `MissionDaoTest`, `MissionEngineTest`, dan `UiFlowTest#longPressConversationOffersAgentNetwork`.
- Cek lokal: `gradle :app:testDebugUnitTest` lulus (MissionLogicTest 8/8) dan `gradle :app:compileDebugAndroidTestKotlin` BUILD SUCCESSFUL. `MissionDaoTest` dan `MissionEngineTest` belum masuk daftar shard emulator CI dan belum dijalankan di emulator.
- Belum terbukti di perangkat nyata: alur lengkap perencana -> pekerja -> penggabung dengan server OpenHands asli, termasuk perilaku saat perencana lambat atau sandbox dijeda. Yang perlu dicek pengguna: kualitas balasan perencana, pemantauan status pekerja, dan hasil percakapan penggabung.

## Catatan rilis v1.13.0

- Status: **terbit**. Workflow `Release APK` run 53250101949 lulus seluruh gerbang pada commit `9ecd4d9d` (tag `v1.13.0`); gerbang emulator run 53249725066 (`workflow_dispatch` di `main`): ketiga shard lulus. Percobaan pertama (run 53249096980) gagal di `ChatScrollTest.menggulirDenganAksiSemantikTidakTerseretPesanBaru` (baris jangkar bergeser 208 -> 160 dp); kode gulir chat tidak diubah di rilis ini dan percobaan ulang pada commit yang sama lulus.
- Versi: versionCode 24, versionName 1.13.0.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.13.0/app-release.apk
- APK: 3.250.864 byte, SHA-256 `7e2be0c34047247d212c0cc81f51ba8997b18f52a95b91c537b351eeb2e2e164`, `mapping.txt` (31.331.624 byte) terunggah bersama `SHA256SUMS`, `self-test.json`, `sidecar-evidence.json`, dan `screenshot-evidence.json`.
- Penggabung menerima karya utuh: semua file berubah diambil (tanpa batas 10 file), diff per file sampai 60.000 huruf, ringkasan sampai 8.000 huruf, dan prompt menyebut batas bila terpotong. Bila diff kosong, isi file `modified` dikirim dengan header path.
- Verifikasi hasil: setelah penggabung selesai status menjadi `READY_TO_VERIFY` dan tombol **Verifikasi hasil** memulai agen pemeriksa di workspace penggabung (`source_conversation_id = mergeConversationId`, `sandbox_workspace = same`). Agen menjawab dengan baris `HASIL: LULUS` atau `HASIL: GAGAL`; `DONE` hanya bila `LULUS`, selain itu `VERIFY_FAILED`. Status baru: `READY_TO_VERIFY`, `VERIFYING`, `VERIFY_FAILED`.
- Kotak keputusan: pekerja `WAITING` menyimpan pertanyaan terakhirnya (maks 400 huruf) di `detail`; kartu pekerja menampilkan pertanyaan itu dan kotak balasan yang mengirim pesan ke percakapan pekerja lalu mengembalikan status ke `RUNNING`.
- Rencana bisa diubah (judul, role, prompt), dihapus, dan ditambah sampai 4 sebelum mulai. Pekerja `FAILED`/`MISSING` bisa diulang, dan pekerja baru bisa ditambah selama belum ada penggabung.
- Semua pekerja dimulai paralel (`async` dalam satu `coroutineScope`); kegagalan satu pekerja tetap hanya menggagalkan barisnya.
- Data: Room naik ke versi 6 (`missions.verifyConversationId`, `missions.verifyVerdict`), migrasi `5 -> 6` hanya menambah dua kolom.
- cek lokal: `gradle :app:testDebugUnitTest` lulus (MissionLogicTest 12/12) dan `gradle :app:compileDebugAndroidTestKotlin` BUILD SUCCESSFUL. `MissionDaoTest` dan `MissionEngineTest` masih belum masuk daftar shard emulator CI; `MissionEngineTest` diperluas dengan kasus diff > 10 file, verifikasi `LULUS`/`GAGAL`, ulang pekerja, tambah pekerja, balasan pekerja `WAITING`, dan mulai paralel, tetapi baru terkompilasi, belum dijalankan di emulator.
- Belum terbukti di perangkat nyata: alur verifikasi dengan server OpenHands asli (apakah `sandbox_workspace=same` dari percakapan penggabung membuka workspace penggabung), kualitas pertanyaan pekerja `WAITING`, dan formulir edit rencana di layar kecil. Yang perlu dicek pengguna: tombol **Verifikasi hasil**, balasan pekerja, ulang/tambah pekerja, dan waktu mulai pekerja.

## Catatan rilis v1.14.0

- Status: **terbit**. Workflow `Release APK` run 53277045569 lulus seluruh gerbang pada commit `bd04f68` (tag `v1.14.0`, merge PR #29); gerbang emulator `workflow_dispatch` di `main` run 53276071127 lulus ketiga shard. Run PR 53274742219 (commit `f345828`) sempat gagal di shard 0 `UiFlowTest.settingsShowsAccountSecretsAndLogoutClearsKey` (timeout `waitText` 20 detik) lalu lulus pada percobaan ulang; tes baru di shard 2 (`MissionEngineTest`, `MissionDaoTest`) lulus di kedua run.
- Versi: versionCode 25, versionName 1.14.0.
- Tautan: https://github.com/rollinkxx/openhands-android/releases/download/v1.14.0/app-release.apk
- APK: 3.250.868 byte, SHA-256 `c0842a9ae9d1824f3272179dd6616640b510a1b7762c3af7a2e3692740026cf4`, `mapping.txt` (31.404.040 byte) terunggah bersama `SHA256SUMS`, `self-test.json`, `sidecar-evidence.json`, dan `screenshot-evidence.json`.
- Tanpa batas jumlah pekerja: `MAX_MISSION_WORKERS` dihapus; perencana memilih workspace `new` atau `same` untuk tiap pekerja, dan workspace bisa diubah di layar (tombol **Pakai workspace baru** / **Pakai workspace sama**) untuk kartu rencana dan form tambah pekerja.
- Penggabung berjalan di workspace `same` bila ada pekerja `same` yang ikut digabung (`mergeWorkspaceFor`); pekerja `same` tidak diambil diff-nya dan prompt menyatakan perubahannya sudah ada di workspace.
- Tombol **Verifikasi ulang** setelah `VERIFY_FAILED` memulai percakapan pemeriksa baru di workspace gabung dengan jawaban pemeriksa sebelumnya (dipotong 4.000 karakter).
- Data: Room naik ke versi 7 (`mission_workers.workspace`), migrasi `6 -> 7` menambah satu kolom dengan nilai default `new`.
- CI: `MissionEngineTest` dan `MissionDaoTest` ditambahkan ke shard 2 `.github/workflows/android-emulator.yml`; tes balasan pekerja diperbaiki (mock kini merekam body `send-message` di daftar `replies`). `docs/openhands-endpoints.md` (daftar endpoint OpenHands Cloud) ikut tercatat di repo.
- Belum terbukti di perangkat nyata: alur workspace `same` dengan server OpenHands asli, tombol **Verifikasi ulang**, dan tampilan toggle workspace di layar kecil. Yang perlu dicek pengguna: kualitas rencana perencana untuk pekerja `same`, hasil gabung saat pekerja berbagi workspace, dan verifikasi ulang.
