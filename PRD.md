# Product Requirements Document (PRD): QRIS Soundbox Lite

| Metadata | Detail |
| :--- | :--- |
| **Nama Proyek** | QRIS Soundbox Lite |
| **Versi Dokumen** | 1.0 (MVP) |
| **Platform** | Android Native (Min SDK 24 / Android 7.0 – Target SDK 34) |
| **Tech Stack** | Kotlin, Android SDK (`NotificationListenerService`, `TextToSpeech`, `AudioManager`), SharedPreferences / SQLite |
| **Target Perangkat** | HP Android entry-level / spesifikasi rendah (RAM 2–3 GB) khusus perangkat kasir |
| **Prinsip Desain** | *Zero-bloat, UI fungsional murni (Single-Screen), konsumsi RAM < 45 MB* |

---

## 1. Latar Belakang & Tujuan Produk
Pelaku UMKM yang menerima pembayaran menggunakan QRIS statis dari berbagai penyedia (GoPay Merchant, DANA Bisnis, Shopee Partner, dll.) sering kesulitan memantau dana masuk saat toko ramai tanpa terus-menerus memeriksa layar ponsel. Alat *hardware* soundbox komersial umumnya hanya mendukung satu penyedia QRIS tertentu.

**Tujuan:** Membangun aplikasi Android super ringan yang menangkap notifikasi pembayaran masuk dari berbagai aplikasi merchant secara *real-time* dan membacakannya melalui speaker dengan latensi rendah serta stabilitas tinggi di latar belakang.

---

## 2. Ruang Lingkup Fitur (MVP)

### F1. Core Engine: Notification Listener & Parser
* **Penangkapan Notifikasi:** Menggunakan `NotificationListenerService` untuk mendengarkan notifikasi masuk secara pasif di latar belakang.
* **Filter Aplikasi Merchant:** Hanya memproses notifikasi yang berasal dari daftar *package name* aplikasi merchant yang diizinkan pengguna.
* **Ekstraksi Nominal (Regex):**
  * Memvalidasi kata kunci transaksi masuk (contoh: `"diterima"`, `"masuk"`, `"berhasil"`).
  * Mengabaikan kata kunci promosi/iklan (contoh: `"cashback"`, `"diskon"`, `"voucher"`, `"promo"`).
  * Mengekstrak angka nominal rupiah secara akurat.
* **Anti-Duplikasi:** Menyimpan ID/hash notifikasi terakhir selama 5 detik untuk mencegah pembacaan ganda jika sistem memperbarui notifikasi yang sama.

### F2. Audio Announcer Engine
* **Konversi Angka ke Terbilang:** Mengubah angka nominal (misal: `25500`) menjadi teks bahasa Indonesia (*"dua puluh lima ribu lima ratus"*) agar pelafalan mesin *Text-to-Speech* (TTS) terdengar alami dan tidak terbaca per digit.
* **Auto-Volume Boost:** Menggunakan `AudioManager` untuk menaikkan volume aliran `STREAM_MUSIC` sesuai pengaturan pengguna sesaat sebelum pengumuman diputar.
* **Antrean Suara (Queue):** Menggunakan mode `TextToSpeech.QUEUE_ADD` agar dua pembayaran yang masuk bersamaan dibacakan secara berurutan tanpa saling memotong.

### F3. Ketahanan Latar Belakang (Background Persistence)
* **Foreground Service:** Menampilkan notifikasi permanen berprioritas rendah (*"QRIS Soundbox Aktif"*) untuk mencegah sistem Android (MIUI, ColorOS, FuntouchOS, OneUI) mematikan layanan saat memori terbatas.
* **Shortcut Optimasi Baterai:** Tombol pintasan langsung ke pengaturan sistem *Ignore Battery Optimization* bagi aplikasi ini.

### F4. Antarmuka Pengguna (Single-Screen Functional UI)
Menggunakan **1 halaman utama (`MainActivity`)** dengan komponen standar Android (`ScrollView` + `LinearLayout`) tanpa *library* UI eksternal:
1. **Panel Status & Izin:** Menampilkan status aktif/nonaktif beserta tombol pintasan untuk memberikan izin *Notification Access* dan mematikan *Battery Optimization*.
2. **Tombol "Tes Suara":** Simulasi pembacaan nominal contoh untuk menguji volume speaker HP atau speaker Bluetooth.
3. **Pengaturan Cepat:**
   * *Slider / SeekBar* tingkat volume pengumuman (50% – 100%).
   * *Checkbox* daftar aplikasi merchant yang ingin dipantau.
4. **Log 10 Transaksi Terakhir:** Daftar riwayat teks ringkas (Waktu, Sumber Aplikasi, Nominal) yang disimpan secara lokal untuk verifikasi cepat kasir.

---

## 3. Alur Pengguna (User Flow)

1. **Setup Awal:** Pengguna membuka aplikasi $\rightarrow$ Melihat status *"Izin Notifikasi: Belum Aktif"* $\rightarrow$ Menekan **"Buka Pengaturan Akses Notifikasi"** $\rightarrow$ Mengaktifkan sakelar untuk aplikasi ini $\rightarrow$ Kembali ke aplikasi.
2. **Operasional Kasir:** Pengguna menekan **"Tes Suara"** untuk memastikan audio terdengar jelas $\rightarrow$ Mengunci layar ponsel dan meletakkannya di meja kasir.
3. **Saat Transaksi Masuk:** Pembeli menyelesaikan pembayaran QRIS $\rightarrow$ Aplikasi merchant memunculkan notifikasi $\rightarrow$ Layanan memfilter teks dalam $< 200\text{ ms}$ $\rightarrow$ Speaker membacakan: *"Pembayaran diterima, lima belas ribu rupiah"* $\rightarrow$ Riwayat transaksi bertambah 1 baris di layar.

---

## 4. Target Performa (Non-Functional Requirements)

| Metrik | Target Spesifikasi |
| :--- | :--- |
| **Ukuran File APK** | Maksimal **3 MB – 5 MB** |
| **Konsumsi RAM** | **< 45 MB** saat berjalan di latar belakang (*idle*) |
| **Latensi Audio** | **< 1 detik** dari notifikasi masuk hingga suara keluar |
| **Konsumsi Data** | **0 KB (100% Offline)** menggunakan Google TTS lokal |
| **Konsumsi Baterai** | **< 3% per 8 jam** operasional kasir |

---

## 5. Daftar Package Name Merchant (Referensi Filter)

* **GoPay Merchant:** `com.gojek.merchant`
* **DANA Bisnis:** `id.dana.biz`
* **Shopee Partner:** `com.shopee.merchant.id`
* **BCA Merchant:** `com.bca.merchant`
* **BRI Merchant:** `id.co.bri.merchant`
* **Simulasi Pengujian:** `com.whatsapp` *(opsional, untuk tes cepat via pesan chat)*

---

## 6. Roadmap Pengembangan

* **Fase 1 — Core Prototype (Selesai/Berjalan):** Struktur proyek Gradle, `NotificationListenerService`, filter Regex dasar, dan integrasi TTS bawaan.
* **Fase 2 — Stabilitas & Audio Natural:** Implementasi fungsi konversi angka *Terbilang*, `ForegroundService` untuk ketahanan RAM di HP spesifikasi rendah, dan filter anti-duplikasi.
* **Fase 3 — Fungsionalitas Kasir:** Penambahan UI *checkbox* pilihan merchant, *slider* kontrol volume, tombol "Tes Suara", dan penyimpanan lokal untuk 10 log transaksi terakhir.