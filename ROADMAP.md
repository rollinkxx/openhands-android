# Roadmap — OpenHands Android

Daftar ide lanjutan prioritas tinggi yang disepakati.

Status: `[ ]` belum dikerjakan · `[x]` selesai

## Prioritas Tinggi

- [x] 1. Notifikasi saat tugas selesai (foreground service polling 30 detik selama agen berjalan + WorkManager 15 menit sebagai cadangan, notifikasi lokal, tanpa Firebase) — pengguna menutup aplikasi saat agen bekerja lama; notifikasi mengembalikan mereka saat selesai.
- [x] 2. Streaming keluaran agen secara real-time (polling bertahap) — mengurangi latensi dan konsumsi baterai, chat terasa hidup.
- [x] 3. Cache offline percakapan + antrian kirim (Room) — riwayat tetap bisa dibaca dan pesan aman saat jaringan putus.
- [ ] 4. Pelaporan crash lokal (tanpa Firebase) — simpan crash di perangkat dan beri tombol bagikan; APK bertanda tangan sudah di tangan pengguna.
- [ ] 5. Kunci biometrik saat membuka aplikasi — melindungi kunci API dan riwayat percakapan jika ponsel hilang.
- [ ] 6. Baseline profile dan tuning startup — pengukuran startup meningkatkan kecepatan yang dirasakan dan retensi.
- [ ] 7. Pencarian teks penuh di isi pesan (bukan hanya judul) — pengguna mencari cuplikan kode atau keputusan.
- [ ] 8. Render markdown + penyorotan sintaks di chat — balasan agen padat kode; teks biasa membuang nilai utama klien.
