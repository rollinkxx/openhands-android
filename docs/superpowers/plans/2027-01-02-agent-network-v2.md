# Jaringan Agen v2 — Rencana Implementasi

Spec: `docs/superpowers/specs/2027-01-02-agent-network-v2.md`

Urutan pengerjaan: (1) logika murni → (2) Room v6 → (3) engine → (4) layar → (5) test → rilis.

- **Task 1 — MissionLogic**: konstanta batas baru, `VerifyVerdict`, status baru, `deriveMissionStatus`
  dengan parameter verifikasi, `parseVerifyVerdict`, `buildVerifyPrompt`, `isValidPlan`,
  `normalizedWorker`.
- **Task 2 — Data**: `Mission.verifyConversationId`, `Mission.verifyVerdict`, `MIGRATION_5_6`,
  versi Room 6, `MissionDao.worker(id, accountId)`.
- **Task 3 — MissionEngine**: mulai pekerja paralel, `startMerge` mengambil semua file berubah,
  `startVerify`, `retryWorker`, `addWorker`, `sendWorkerReply`; `refresh` mengambil pertanyaan
  pekerja `WAITING` dan menurunkan status verifikasi.
- **Task 4 — MissionScreen**: edit/hapus/tambah rencana, kartu pekerja dengan balasan `WAITING`,
  tombol "Ulangi", form tambah pekerja, tombol "Verifikasi hasil" dan "Buka verifikasi".
- **Task 5 — Test**: perbarui `MissionLogicTest`; perbarui dan tambah `MissionEngineTest`;
  kompilasi `testDebugUnitTest` dan `compileDebugAndroidTestKotlin`.
- **Task 6 — Rilis**: naikkan versi ke 1.13.0/24, commit, PR, merge, jalankan emulator di `main`,
  tag `v1.13.0`, rilis APK, catat di ROADMAP.
