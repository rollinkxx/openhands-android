# Roadmap — OpenHands Android

Daftar ide lanjutan prioritas tinggi yang disepakati.

Status: `[ ]` belum dikerjakan · `[x]` selesai

## Prioritas Tinggi

- [ ] 1. Notifikasi push saat tugas selesai (FCM) — pengguna menutup aplikasi saat agen bekerja lama; notifikasi mengembalikan mereka tepat saat selesai.
- [ ] 2. Streaming keluaran agen secara real-time (SSE/WebSocket) menggantikan polling — mengurangi latensi dan konsumsi baterai, chat terasa hidup.
- [ ] 3. Cache offline percakapan + antrian kirim (Room) — riwayat tetap bisa dibaca dan pesan aman saat jaringan putus.
- [ ] 4. Pelaporan crash dan analitik dasar (Crashlytics) — APK bertanda tangan sudah di tangan pengguna; tanpa telemetri, kegagalan tidak terlihat.
- [ ] 5. Kunci biometrik saat membuka aplikasi — melindungi kunci API dan riwayat percakapan jika ponsel hilang.
- [ ] 6. Baseline profile dan tuning startup — pengukuran startup meningkatkan kecepatan yang dirasakan dan retensi.
- [ ] 7. Pencarian teks penuh di isi pesan (bukan hanya judul) — pengguna mencari cuplikan kode atau keputusan.
- [ ] 8. Render markdown + penyorotan sintaks di chat — balasan agen padat kode; teks biasa membuang nilai utama klien.
