# Cute Camera UI (Soft Candy + Liquid Glass)

Revisi **hanya sisi kamera**. Kode IoT (`core/service`, `core/network`, `core/webrtc`, `relay/`, dst.) tidak disentuh.

## Struktur
| Lapisan | File |
|---|---|
| Model | `domain/model/CameraLookModels.kt` (CuteFilter, CuteEffect, CameraLook) |
| Engine (preview == hasil foto) | `core/camera/CuteLookEngine.kt`, `core/camera/LookEffectPainter.kt` |
| Tema & warna | `core/design/cute/CuteColors.kt`, `CuteTheme.kt` |
| Komponen liquid glass | `core/design/cute/LiquidGlass.kt` |
| State filter/efek | `feature/camera/look/CameraLookState.kt` |
| UI kamera | `feature/camera/ui/*` + `feature/camera/CameraScreen.kt` |

## File lama yang diubah (kecil)
- `CameraModels.kt`: rasio 1:1, 4:5, 4:3, 9:16 (nama enum lama dipertahankan).
- `ImageFilterProcessor.kt`: parameter opsional `extraColorMatrix` (default null = perilaku lama).
- `CameraMediaSaver.kt`: parameter `look`, crop center ke semua rasio, gambar efek.
- `CameraViewModel.kt`: `setAspectRatio`, parameter `lookProvider` pada shutter, perbaikan reset rasio saat ganti mode.
- `MainActivity.kt`: hanya warna Scaffold/NavigationBar saat tab Camera.

## Catatan kompatibilitas & performa
- **Liquid glass** = bayangan berlapis + gradasi tint semi-transparan + gloss + rim specular. Tanpa blur backdrop
  (Compose tidak punya backdrop blur bawaan, dan preview kamera adalah TextureView) -> aman API 26+, ringan.
  Warna shadow (`ambientColor/spotColor`) hanya efektif di API 28+; di bawahnya shadow abu standar.
- **Preview filter live** memakai `RenderEffect` (API 31+), sama seperti sebelumnya. Di bawah Android 12 filter
  tetap diterapkan ke foto yang disimpan, tapi preview belum berwarna.
- Animasi hanya berjalan untuk Sparkle/Hearts; efek lain digambar statis. Tanpa alokasi per-frame.
- **Blush Cheeks** memakai posisi pipi tetap (cocok selfie). Face tracking butuh ML Kit.
- Filter & efek **belum di-bake ke video** (sama seperti filter lama).

## Kustomisasi cepat
- Warna: `CuteColors`. Filter baru: tambah entri di `CuteFilter` + `CuteLookEngine.target`.
- Efek baru: tambah entri di `CuteEffect` + cabang di `LookEffectPainter.draw`.
- Look default saat buka kamera: `rememberCameraLookState()` -> ubah argumen awal `CameraLookState(...)`.

## Logo & ikon aplikasi
- Ikon launcher: adaptive icon (`mipmap-anydpi-v26`) + PNG legacy `mipmap-*` dari logo kamera pink.
- Logo di layar izin kamera: `drawable-nodpi/dwix_logo.png`.
- Ikon notifikasi layanan IoT sengaja tidak diubah.

## Tema pink seluruh aplikasi
`DwixCameraTheme` (core/design/Theme.kt) sekarang memakai skema pink yang sama dengan layar kamera, jadi
Gallery, Settings, Permissions, dan Device Connectivity (IoT) otomatis ikut. Nama `Studio*` dipertahankan
tetapi nilainya pink. Semua pink, termasuk penampil foto dan warna status (sukses = pink cerah, peringatan/error = pink tua).
