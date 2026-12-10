# Pairing tanpa akun (relay v1)

Identitas = `secret` acak 32 byte (base64url, 43 karakter) yang dibuat Agent. `roomId = base64url(SHA-256("dwix-room:" + secret))[0..22]`.

## Alur
1. Agent: `POST /v1/pair/offer` `{codeHash, secret, name}` (`codeHash` = SHA-256 hex dari kode 8 karakter Crockford, huruf besar tanpa "-"). TTL 5 menit. Agent lalu membuka WebSocket ke ruangnya.
2. Controller: `POST /v1/pair/claim` `{codeHash}` -> `{roomId, secret, name}` (sekali pakai, 404 bila salah/kedaluwarsa). Simpan `secret`.
3. Kedua sisi: `GET wss://<relay>/v1/room/<roomId>` dengan header `Authorization: Bearer <secret>` dan `X-Dwix-Role: agent|controller`. Seterusnya sambung otomatis dengan secret yang sama.

Alternatif tanpa kode: Agent menyalin tautan `dwix://pair?v=1&relay=..&secret=..&name=..`.

## Frame (JSON `WebSocketFrameDto`, tidak berubah dari protokol 1.0.0)
Relay meneruskan frame apa adanya ke sisi lawan. Dari relay: `PEER_PRESENCE` `{role, online, count}`, `PAIR_CLAIMED` (ke Agent).
Agent -> Controller: `AGENT_HELLO` (profil + deviceId), `DEVICE_STATUS_UPDATE`, `LOCATION_UPDATE`, `NOTIFICATION_SYNC`, `GALLERY_MEDIA` (thumbnail di `thumbnailBase64`), `COMMAND_STATUS_UPDATE`, `RTC_*`.
Controller -> Agent: `COMMAND_DISPATCH` (`targetDeviceId` = deviceId dari AGENT_HELLO; `issuedByUid` diabaikan), `RTC_SESSION_REQUEST`, `RTC_ANSWER`, dst. Perintah baru `SYNC_GALLERY`.
Putus pairing: kirim `UNPAIR` dari sisi mana pun; Agent membuang secret lamanya.

Catatan keamanan: pemegang secret = pemilik ruang (seperti kata sandi). Kode 8 karakter hanya 40 bit tetapi berlaku 5 menit dan sekali pakai.

## Pairing bawaan (tanpa kode/QR/login)
Jika kedua aplikasi dibuild dengan `PAIR_SECRET` yang sama (43 karakter base64url) dan `RELAY_URL` yang sama, tidak ada langkah pairing: Camera langsung `isPaired` dan Controller langsung masuk ke `roomId = base64url(SHA-256("dwix-room:"+PAIR_SECRET))[0..22]` dengan `X-Dwix-Role: controller`. Banyak kamera boleh memakai secret yang sama; mereka dibedakan oleh header `X-Dwix-Device-Id` dan `deviceId` di `AGENT_HELLO`. Controller memilih target lewat `targetDeviceId`. Agent mengirim ulang `AGENT_HELLO` setiap Controller masuk. Kekurangan: secret ada di dalam APK; siapa pun yang mengekstraknya bisa masuk ke ruang. Bagikan APK hanya ke perangkat sendiri.
