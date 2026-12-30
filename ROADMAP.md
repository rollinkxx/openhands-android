# Roadmap — OpenHands Android

Daftar ide lanjutan yang disepakati, diurutkan dari nilai tertinggi.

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

## Prioritas Sedang

- [ ] 9. Widget layar beranda status tugas aktif — progres bisa dilihat sekilas.
- [ ] 10. Aksesibilitas (TalkBack, ukuran teks dinamis, kontras) — menjangkau lebih banyak pengguna.
- [ ] 11. Undo untuk aksi destruktif (hapus percakapan, hapus kunci) — mencegah kehilangan data karena ketukan tidak sengaja.
- [ ] 12. Pemeriksaan pembaruan dalam aplikasi terhadap rilis GitHub — mengirim APK bertanda tangan baru tanpa toko.
- [ ] 13. Tata letak adaptif tablet/lipat — Compose mendukungnya dengan biaya rendah.
- [ ] 14. Pengalih akun banyak — banyak pengguna punya organisasi kerja dan pribadi.
- [ ] 15. Input suara di composer — lebih cepat di mobile daripada mengetik prompt panjang.
- [ ] 16. Pratinjau file/gambar di panel kerja — membuat "Perubahan" bisa ditindaklanjuti.

## Prioritas Rendah

- [ ] 17. Template percakapan / prompt tersimpan — mengulang tugas umum dengan satu ketukan.
- [ ] 18. Lokalisasi (i18n) — UI campur Indonesia-Inggris; string konsisten membantu kedua audiens.
- [ ] 19. Otomatisasi pembaruan dependensi (Dependabot) — menjaga perbaikan keamanan mengalir.
- [ ] 20. Unit test untuk normalisasi SettingsStore dan matematika frame maskot — melindungi bagian paling rapuh.
