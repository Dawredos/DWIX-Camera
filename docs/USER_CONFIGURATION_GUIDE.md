# Panduan Konfigurasi DWIX Camera (versi ringan, tanpa akun)

Kamera, galeri, dan filter jalan tanpa konfigurasi apa pun. Untuk terhubung ke DWIX Remote Controller:

1. **Deploy relay sekali** (gratis): `cd relay && npm install && npx wrangler deploy`. Catat alamat `https://dwix-relay.<nama>.workers.dev`.
2. **Alamat relay**: isi di aplikasi (Device Connectivity > Advanced) atau `RELAY_URL` di `local.properties`/Codemagic. Controller memakai alamat yang sama.
3. **Pairing**: Device Connectivity > Generate Code, lalu ketik kode 8 karakter di Controller dalam 5 menit. Selesai: tersambung otomatis setiap aplikasi/HP menyala. Tanpa login, tanpa Firebase, tanpa key pair.
4. **TURN (opsional)** untuk jaringan ketat: isi `TURN_*` di `local.properties`, atau variabel `TURN_URL/TURN_USERNAME/TURN_CREDENTIAL` di Worker (disajikan lewat `/v1/ice`).
5. Izin (kamera, lokasi, notifikasi, media) tetap diatur di Settings > Permissions & Services.

Detail protokol untuk sisi Controller: `docs/PAIRING_PROTOCOL.md`.
