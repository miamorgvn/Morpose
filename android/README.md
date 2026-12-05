# GestureCam (Android)

Aplikasi Android: kamera + deteksi tangan (MediaPipe) yang memunculkan efek sesuai gestur,
plus mode **minimize** ala jendela "Hand Effects" - kamera jadi jendela kecil yang bisa
digeser di atas background editor kode yang mengetik sendiri.

| Gestur | Efek |
|---|---|
| Jempol ke bawah (tangan mengepal) | Hujan + petir |
| Love (jempol + telunjuk nempel, atau dua tangan membentuk hati) | Spam hati |
| Metal (telunjuk + kelingking naik) | Disko + laser warna-warni |

Selain itu ada kerangka tangan + jumlah jari ("Kiri: 2 jari"), slider **Ukuran** efek,
tombol **Ganti kamera**, tombol **Minimize**, dan background editor kode
(`CodeBackgroundView`) yang memutar source code asli dari `app/src/main/assets/code/`.

Syarat HP: **Android 11 ke atas**. Resolusi analisis diturunkan (480x640) dan bitmap
dipakai ulang antar frame supaya mulus di HP kelas bawah.

## Kamera & model

- Tidak perlu aplikasi kamera lain; GestureCam membuka kamera langsung lewat CameraX.
- **Izin kamera** diminta sekali saat pertama buka.
- **Internet hanya saat pertama kali**: model deteksi tangan (`hand_landmarker.task`,
  sekitar 8 MB) diunduh sekali lalu disimpan di HP. Mau offline total? Taruh file model
  manual di `app/src/main/assets/hand_landmarker.task` sebelum build.

## Cara build APK

### GitHub Actions (tanpa PC)
1. Push folder ini (repo sudah punya workflow `.github/workflows/build-apk.yml` di root).
2. Tab **Actions** - *Build APK (Android)* - tunggu sekitar 5-10 menit.
3. Unduh artifact `GestureCam-debug-apk`, ekstrak, dapat `app-debug.apk`.

### Android Studio
1. Buka folder `android/` ini di Android Studio (Koala atau lebih baru).
2. Tunggu Gradle sync, lalu **Build - Build APK(s)**.
   Hasil: `app/build/outputs/apk/debug/app-debug.apk`.

## Install di HP
Buka file APK (izinkan "Install dari sumber tidak dikenal"), atau via ADB:
`adb install -r app-debug.apk`.

## Tips deteksi bagus
- Ruangan cukup terang, tangan tidak membelakangi cahaya.
- Jarak tangan 30-80 cm, telapak menghadap kamera.
- Rekam video ala TikTok dengan perekam layar bawaan HP.

## Kalau gestur susah kedeteksi
Buka `app/src/main/java/com/gesturecam/GestureLogic.kt`, bagian "Angka sensitivitas"
di bagian atas: naikkan `PINCH_RATIO` kalau Love kurang sensitif, atau
`HEART_INDEX_RATIO` / `HEART_THUMB_RATIO` kalau hati dua tangan susah kedeteksi.

## Struktur kode
- `MainActivity.kt` - kamera (CameraX), izin, mode minimize + geser jendela
- `HandTracker.kt` - pembungkus MediaPipe Hand Landmarker (2 tangan, live stream)
- `GestureLogic.kt` - menghitung jari dan mengenali gestur dari 21 titik tangan
- `EffectsView.kt` - kerangka tangan + efek hujan/petir, hati, disko/laser
- `CodeBackgroundView.kt` - background editor kode (animasi ngetik + syntax highlight)
- `ModelProvider.kt` - ambil model dari assets atau unduh sekali

## Lisensi
MIT - lihat [LICENSE](../LICENSE). (c) miamorgvn
