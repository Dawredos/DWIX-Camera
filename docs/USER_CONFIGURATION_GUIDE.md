# Panduan Konfigurasi Mandiri — DWIX Camera

Aplikasi **DWIX Camera** berfungsi langsung sebagai kamera mandiri (foto, video, filter, galeri, album) tanpa konfigurasi backend. Untuk mengaktifkan fitur **IoT Companion** agar terhubung dengan **DWIX Remote Controller**, siapkan langkah berikut:

1. **Lingkungan Build (Android Studio / JDK 17 + SDK 35)**
   - Buka `C:\Users\ThinkPad\.gemini\antigravity\scratch\dwix-camera` di Android Studio.
   - Jalankan `./gradlew testDebugUnitTest` dan `./gradlew assembleDebug`.

2. **Firebase Spark Plan — Gratis (`app/google-services.json`)**
   - Gunakan **project Firebase yang sama** dengan `DWIX Remote Controller`.
   - Tambahkan aplikasi Android baru di project tersebut dengan package name **`com.dwixlabs.camera`** (dan `.debug` jika perlu).
   - Simpan `google-services.json` ke `app/google-services.json` (otomatis di-gitignore).
   - Pastikan **Firebase Storage** juga diaktifkan (untuk sinkronisasi thumbnail/media Remote Gallery yang diizinkan).

3. **Gateway REST/WebSocket & TURN Gratis (`local.properties`)**
   - Gunakan `GATEWAY_BASE_URL` dan `WEBSOCKET_URL` yang sama dengan `DWIX Remote Controller`.
   - STUN gratis (`stun:stun.l.google.com:19302` & `stun:stun.cloudflare.com:3478`) sudah terpasang. Untuk TURN gratis (20 GB/bln), daftar **Metered Open Relay** dan isi `TURN_URL`, `TURN_USERNAME`, `TURN_CREDENTIAL` di `local.properties`.

4. **Izin Android di HP Penerima (DWIX Camera)**
   - Masuk ke **Settings → Permissions & Services** dan aktifkan hanya izin yang Anda inginkan (Camera, Microphone, Media, Location, Notification Access).
   - Untuk remote gallery, buka tab **Albums** lalu aktifkan switch **Remote Sync On** hanya pada album yang Anda izinkan.
