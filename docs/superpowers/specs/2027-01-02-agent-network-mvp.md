# Jaringan Agen — Spesifikasi MVP

Tanggal: 2027-01-02

## Tujuan

Satu percakapan sumber (perencana) memecah satu tujuan besar menjadi 2–4 pekerja. Semua pekerja
dibuat di sandbox percakapan sumber dengan `sandbox_workspace = "new"`, sehingga tidak ada sandbox
baru dan pekerjaan dimulai cepat. Setelah pekerja selesai, satu percakapan penggabung menyatukan
ringkasan dan diff menjadi laporan akhir.

## Ruang lingkup MVP

Masuk, bisa dicoba, dan tidak mengubah workflow yang ada:

1. Dari long-press daftar percakapan, pilih **Jaringan agen**.
2. Tulis tujuan misi. App mengirim prompt perencana ke percakapan sumber.
3. App membaca balasan asisten terakhir, mem-parse blok JSON `workers`, lalu menampilkan rencana.
4. Pengguna menekan **Mulai N pekerja**. Tiap pekerja menjadi percakapan baru di sandbox sumber
   dengan `source_conversation_id`, `sandbox_id`, dan `sandbox_workspace = "new"`.
5. Layar misi memantau status pekerja (polling 3 detik saat terlihat) dan menampilkan kartu pekerja.
   Pekerja dilacak oleh `AgentMonitor` agar notifikasi "agen butuh keputusan" dan "selesai" tetap jalan.
6. Setelah semua pekerja selesai atau gagal (dan minimal satu selesai), tombol **Gabung hasil**
   membuat percakapan penggabung di sandbox yang sama. Prompt-nya berisi tujuan, ringkasan jawaban
   akhir tiap pekerja, dan diff tiap pekerja (dipotong agar muat).
7. Riwayat misi dan pekerja disimpan di Room (versi 5), per akun.

Di luar MVP: edit rencana, ketergantungan antarpekerja, ulangi pekerja yang gagal, laporkan PDF,
penggabungan otomatis ke workspace utama, streaming WebSocket khusus layar misi, dan perubahan
workflow/rilis.

## Keputusan desain

- **Perencana = percakapan sumber.** Tidak ada sesi perencana tambahan. Pengguna memilih percakapan
  yang sandbox-nya aktif lewat long-press.
- **Semua pekerja di sandbox sumber, workspace `new`.** Hemat kuota sandbox dan start cepat.
  `same` tidak dipakai agar pekerja tidak berebut file.
- **Penggabung di sandbox sumber, workspace `new`.** Karena workspace tiap pekerja terpisah,
  penggabung menerima ringkasan + diff lewat prompt, bukan membaca folder pekerja langsung.
- **Kontrak JSON perencana** sederhana: `{"workers":[{"role":"...","title":"...","prompt":"..."}]}`
  di dalam blok kode. Parser toleran: ambil blok kode terakhir yang memuat `"workers"`, atau JSON
  mentah, atau potongan `{...}` pertama–terakhir. Maksimal 4 pekerja; kelebihan dipotong.
- **Status misi diturunkan**, bukan disimpan sebagai kebenaran terpisah:
  `RUNNING`, `READY_TO_MERGE`, `MERGING`, `DONE`, `FAILED`.
- **Status pekerja**: `STARTING`, `RUNNING`, `WAITING`, `DONE`, `FAILED`, `MISSING`.
  `consume`: `waiting_for_confirmation`/`paused` → `WAITING`; `error`/`failed` → `FAILED`;
  status lain (termasuk `finished`) → `DONE`. `null` conversation → `MISSING`.
- **Kegagalan sebagian tidak menggagalkan misi.** Satu pekerja gagal, pekerja lain lanjut. Misi
  hanya `FAILED` bila semua pekerja gagal/belum ada yang selesai dan tidak ada yang masih berjalan.

## Data

Room v5, migrasi `4 → 5`:

- `missions`: `id`, `accountId`, `sourceConversationId`, `sourceTitle?`, `sandboxId?`, `goal`,
  `status`, `mergeConversationId?`, `createdAt`, `updatedAt`. PK `(id, accountId)`.
- `mission_workers`: `id`, `accountId`, `missionId`, `position`, `role`, `title`, `prompt`,
  `conversationId?`, `stage`, `detail?`, `updatedAt`. PK `(id, accountId)`.

## File

- `app/src/main/java/dev/rollinkxx/openhands/ui/MissionLogic.kt` — parser, prompt, status murni.
- `app/src/main/java/dev/rollinkxx/openhands/data/Mission.kt` — entity + DAO.
- `app/src/main/java/dev/rollinkxx/openhands/MissionEngine.kt` — mulai pekerja, refresh, gabung.
- `app/src/main/java/dev/rollinkxx/openhands/ui/MissionScreen.kt` — layar misi.
- `app/src/main/java/dev/rollinkxx/openhands/data/AppDatabase.kt` — versi 5 + migrasi.
- `app/src/main/java/dev/rollinkxx/openhands/ui/ConversationsScreen.kt`, `App.kt` — entri menu.

## Kriteria selesai

- Unit test logika misi lulus.
- Instrumented test DAO dan engine lulus di emulator CI.
- `compileDebugAndroidTestKotlin` dan `testDebugUnitTest` lulus lokal.
- Long-press percakapan menampilkan "Jaringan agen" dan membuka layar "Misi agen".
