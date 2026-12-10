# Yang perlu kamu konfigurasi (DWIX Camera, pairing bawaan)

Mode ini otomatis terpair dari dalam aplikasi: tanpa kode, QR, atau login.

1. **Deploy relay (sekali, gratis)**: `cd relay && npm install && npx wrangler login && npx wrangler deploy`. Catat alamat `https://dwix-relay.<nama>.workers.dev`.
2. **Buat rahasia pairing (sekali)**: `openssl rand -base64 32 | tr '+/' '-_' | tr -d '='` (hasilnya 43 karakter). Jangan dibagikan.
3. **Isi di Camera** (`local.properties` atau variabel Codemagic):
   - `RELAY_URL=https://dwix-relay.<nama>.workers.dev`
   - `PAIR_SECRET=<hasil langkah 2>` (di Codemagic simpan sebagai variabel rahasia)
4. **Isi nilai yang SAMA di Controller** (relay + secret), lalu ubah Controller: hapus login, masuk ke `wss://<relay>/v1/room/<roomId>` dengan header `Authorization: Bearer <secret>` dan `X-Dwix-Role: controller`. Detail: `docs/PAIRING_PROTOCOL.md`. Controller belum saya ubah karena kodenya belum ada. Kirim zip-nya.
5. **Build**: JDK 17 + Android SDK 35, `./gradlew testDebugUnitTest assembleDebug`. Kode Android belum pernah dikompilasi, kirim lognya kalau error.
6. **Di HP Camera**: izinkan notifikasi (Android 13+) dan matikan penghemat baterai untuk aplikasi ini (Xiaomi, Oppo, Vivo, Samsung), supaya koneksi latar belakang tidak dimatikan.
7. **Keamanan**: rahasia ada di dalam APK. Siapa pun yang mengekstrak APK bisa mengontrol kamera. Pasang hanya di HP sendiri dan jaga repo tetap privat. Tanpa `PAIR_SECRET`, aplikasi kembali memakai pairing dengan kode 5 menit.

## Khusus alur GitHub + Codemagic + Cloudflare (tanpa terminal)
- **Relay:** Cloudflare Dashboard -> Workers & Pages -> Create -> Import a repository (GitHub). Root directory: `relay`.
  Deploy command: `npx wrangler deploy`. Deploy dari **satu** repo saja (Camera atau Controller), jangan keduanya.
- **PAIR_SECRET:** Codemagic -> Teams/App -> Environment variables -> buat grup bernama `dwix_secrets`,
  tambahkan `PAIR_SECRET` (centang Secure). Grup yang sama dipakai di app Camera dan app Controller.
- **RELAY_URL:** edit di `codemagic.yaml` kedua repo, lalu commit.
- Repo publik tidak masalah untuk kode, tapi `PAIR_SECRET` jangan pernah di-commit: siapa pun yang tahu nilainya bisa mengontrol kamera.
