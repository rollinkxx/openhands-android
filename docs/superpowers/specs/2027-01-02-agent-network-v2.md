# Jaringan Agen — Spesifikasi v2

Tanggal: 2027-01-02

## Tujuan

Meningkatkan nilai jaringan agen setelah MVP v1.12.0, dengan urutan nilai dari usulan pengguna:

1. Penggabung menerima karya utuh: semua file berubah (bukan 10 pertama), diff per file sampai
   60.000 huruf, ringkasan sampai 8.000 huruf, dan prompt penggabung menyebut batas bila terpotong.
2. Langkah verifikasi: setelah penggabung selesai, pengguna menekan **Verifikasi hasil**. Agen
   pemeriksa dibuat di workspace penggabung (`sandbox_workspace = "same"` dengan
   `source_conversation_id = mergeConversationId`), memeriksa hasil terhadap tujuan, lalu menjawab
   dengan baris `HASIL: LULUS` atau `HASIL: GAGAL`. Status `DONE` hanya bila `LULUS`.
3. Kotak keputusan: pekerja `WAITING` menyimpan pertanyaan terakhirnya di `detail`. Layar misi
   menampilkan pertanyaan itu dan kotak balasan yang mengirim pesan ke percakapan pekerja.
4. Rencana bisa diubah sebelum mulai (ubah judul/role/prompt, hapus, tambah sampai 4). Pekerja
   `FAILED`/`MISSING` bisa diulang. Pekerja baru bisa ditambah selama belum ada penggabung.
5. Semua pekerja dimulai bersamaan (`async`), bukan satu per satu. Kegagalan satu pekerja tidak
   menunda atau menggagalkan pekerja lain.

## Status misi baru

`RUNNING`, `READY_TO_MERGE`, `MERGING`, `READY_TO_VERIFY`, `VERIFYING`, `DONE`, `VERIFY_FAILED`, `FAILED`.

Aturan turunan: tahap verifikasi menang atas tahap gabung, tahap gabung menang atas pekerja.
Verifikasi `DONE` + `PASSED` → `DONE`; selain itu → `VERIFY_FAILED`. Gabung `DONE` tanpa
verifikasi → `READY_TO_VERIFY`.

## Data

Room v6, migrasi `5 → 6`: `missions` mendapat kolom `verifyConversationId TEXT` dan
`verifyVerdict TEXT`. `mission_workers` tidak berubah; `MissionDao` mendapat `worker(id, accountId)`.

## File

- `app/src/main/java/dev/rollinkxx/openhands/ui/MissionLogic.kt`
- `app/src/main/java/dev/rollinkxx/openhands/data/Mission.kt`
- `app/src/main/java/dev/rollinkxx/openhands/data/AppDatabase.kt`
- `app/src/main/java/dev/rollinkxx/openhands/MissionEngine.kt`
- `app/src/main/java/dev/rollinkxx/openhands/ui/MissionScreen.kt`
- Test: `MissionLogicTest.kt`, `MissionEngineTest.kt`

## Kriteria selesai

- Unit test logika lulus lokal.
- Instrumented test (DAO dan engine) ikut terkompilasi; engine test mencakup diff > 10 file,
  verifikasi, ulang pekerja, tambah pekerja, balasan pekerja, dan mulai paralel.
- Versi naik ke `1.13.0` (`versionCode 24`), lalu rilis APK.
