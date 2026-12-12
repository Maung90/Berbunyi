# QRIS Soundbox

Aplikasi Android native berbasis Kotlin yang membacakan notifikasi pembayaran QRIS menggunakan Text-to-Speech (TTS) dan mencatat hingga 10 transaksi terakhir secara lokal.

## Fitur

- Membaca notifikasi pembayaran dari aplikasi merchant yang diaktifkan.
- Menyaring notifikasi berdasarkan kata kunci transaksi dan mengabaikan kata promosi.
- Mengubah nominal rupiah menjadi terbilang bahasa Indonesia.
- Mengatur volume pengumuman dari 50% hingga 100%.
- Menyimpan riwayat 10 transaksi terbaru di perangkat.
- Menjalankan notification listener dengan notifikasi foreground.
- Menyediakan tes suara dengan nominal acak tanpa menambahkannya ke riwayat.

Sumber notifikasi yang tersedia:

| Aplikasi | Package |
| --- | --- |
| GoPay Merchant | `com.gojek.merchant` |
| DANA Bisnis | `id.dana.biz` |
| DANA (aplikasi utama) | `id.dana` |
| Shopee Partner | `com.shopee.merchant.id` |
| BCA Merchant | `com.bca.merchant` |
| BRI Merchant | `id.co.bri.merchant` |
| WhatsApp (mode testing) | `com.whatsapp` |

## Instalasi

1. Unduh `app-release.apk` dari halaman [Releases](../../releases) setelah rilis tersedia.
2. Buka APK di perangkat Android. Jika diminta, izinkan instalasi dari sumber tersebut.
3. Buka QRIS Soundbox dan aktifkan **Akses Notifikasi** melalui tombol di aplikasi.
4. Aktifkan checkbox untuk aplikasi yang ingin dipantau.
5. Periksa status TTS. Jika bahasa Indonesia belum tersedia, buka **Pengaturan TTS HP** dan pasang data suara bahasa Indonesia.
6. Atur volume pengumuman dan tekan **Tes Suara (Nominal Acak)**.
7. Jika perangkat membatasi aplikasi di latar belakang, gunakan tombol **Matikan Pembatasan Baterai**.

Nama menu pengaturan TTS dan optimasi baterai dapat berbeda antarperangkat. Ketersediaan suara offline bergantung pada mesin TTS dan paket bahasa yang terpasang.

## Privasi

- Aplikasi tidak memiliki izin internet dan tidak mengirim data transaksi ke server aplikasi.
- Riwayat transaksi disimpan secara lokal di SharedPreferences dan dibatasi hingga 10 entri.
- Isi notifikasi merchant diproses di perangkat untuk mengenali kata kunci dan nominal. Mesin TTS yang terpasang dapat memiliki kebijakan jaringan tersendiri.

## Build dari Source

### Prasyarat

- JDK 17
- Gradle 9.9.4
- Android SDK Platform 34

### APK Debug

```shell
gradle testDebugUnitTest assembleDebug
```

APK tersedia di:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### APK Release

Build release menggunakan R8, resource shrinking, dan signing config lokal.

Jika belum memiliki keystore, buat **sekali** dengan `keytool`:

```shell
keytool -genkeypair -v -keystore qris-release.jks -storetype JKS -keyalg RSA -keysize 2048 -validity 10000 -alias qris_key
```

Jangan jalankan perintah tersebut jika `qris-release.jks` yang akan dipakai sudah ada. Simpan keystore dan password dengan aman; pembaruan aplikasi yang sudah dipasang memerlukan kunci signing yang sama.

Isi `keystore.properties` di root proyek dengan nilai yang cocok dengan keystore:

```properties
storeFile=qris-release.jks
storePassword=PASSWORD_KEYSTORE_ANDA
keyAlias=qris_key
keyPassword=PASSWORD_KEY_ANDA
```

File `keystore.properties` dan keystore diabaikan oleh Git. Jangan commit atau membagikan keduanya.

Jalankan build:

```shell
gradle assembleRelease
```

APK release tersedia di:

```text
app/build/outputs/apk/release/app-release.apk
```

Ukuran APK final bergantung pada konfigurasi dan hasil build; ukur setelah release berhasil dibuat.

## Catatan Rilis GitHub

Untuk catatan rilis, sertakan ringkasan fitur dan langkah instalasi di atas, serta lampirkan `app-release.apk` yang telah ditandatangani dengan keystore proyek.
