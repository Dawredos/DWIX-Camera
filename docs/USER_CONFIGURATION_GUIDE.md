# Panduan Konfigurasi Mandiri — DWIX Camera

Aplikasi **DWIX Camera** berfungsi langsung sebagai kamera mandiri (foto, video, filter, galeri, album) tanpa konfigurasi backend. Untuk mengaktifkan fitur **IoT Companion** agar terhubung dengan **DWIX Remote Controller**, siapkan langkah berikut:

1. **Lingkungan Build (Android Studio / JDK 17 + SDK 35)**
   - Buka folder proyek `dwix-camera` hasil ekstrak zip di Android Studio.
   - Jalankan `./gradlew testDebugUnitTest` dan `./gradlew assembleDebug`.

2. **Firebase Spark Plan — Gratis (`app/google-services.json`)**
   - Gunakan **project Firebase yang sama** dengan `DWIX Remote Controller`.
   - Tambahkan aplikasi Android baru di project tersebut dengan package name **`com.dwixlabs.camera`** (build debug memakai package yang sama, tanpa akhiran `.debug`).
   - Simpan `google-services.json` ke `app/google-services.json` (otomatis di-gitignore).
   - Pastikan **Firebase Storage** juga diaktifkan (untuk sinkronisasi thumbnail/media Remote Gallery yang diizinkan).

3. **Gateway REST/WebSocket & TURN Gratis (`local.properties`)**
   - Gunakan `GATEWAY_BASE_URL` dan `WEBSOCKET_URL` yang sama dengan `DWIX Remote Controller`.
   - STUN gratis (`stun:stun.l.google.com:19302` & `stun:stun.cloudflare.com:3478`) sudah terpasang. Untuk TURN gratis (20 GB/bln), daftar **Metered Open Relay** dan isi `TURN_URL`, `TURN_USERNAME`, `TURN_CREDENTIAL` di `local.properties`.

4. **Izin Android di HP Penerima (DWIX Camera)**
   - Masuk ke **Settings → Permissions & Services** dan aktifkan hanya izin yang Anda inginkan (Camera, Microphone, Media, Location, Notification Access).
   - Untuk remote gallery, buka tab **Albums** lalu aktifkan switch **Remote Sync On** hanya pada album yang Anda izinkan.


5. **Cara menghubungkan ke DWIX Remote Controller**
   - Login di kedua aplikasi dengan **akun Firebase yang sama** (email/password yang sama).
   - Cara 1: di Controller buat kode pairing, lalu di DWIX Camera masukkan kodenya (Claim).
   - Cara 2: di DWIX Camera buat kode, lalu di Controller masukkan kode itu (Confirm). Setelah dikonfirmasi, Camera menerima FCM `PAIRING_COMPLETED` dan otomatis tersambung.
   - `GATEWAY_BASE_URL` dan `WEBSOCKET_URL` harus **identik** di kedua aplikasi.

6. **Codemagic (`codemagic.yaml`, instance `mac_mini_m2`)**
   - Environment variable: `GATEWAY_BASE_URL`, `WEBSOCKET_URL`, `GOOGLE_SERVICES_JSON_BASE64` (isi `google-services.json` milik `com.dwixlabs.camera` yang di-base64), opsional `TURN_*`.
   - Workflow release butuh keystore bernama `dwix_keystore` di Codemagic (Code signing identities).
