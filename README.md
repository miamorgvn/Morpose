# GestureCam

Kamera coding overlay di browser, terinspirasi tren video "coding + jendela kamera kecil":
editor kode gelap yang mengetik sendiri sebagai background, jendela kamera melayang yang bisa
digeser dan di-minimize, deteksi tangan (MediaPipe) dengan efek gestur, mode kamera layar penuh,
dan tombol rekam yang menyimpan video langsung ke HP.

Versi Android ada juga di folder `android/` (minSdk Android 11), dengan mode minimize yang sama.

## Fitur web

- **Background editor kode**: animasi ngetik, syntax highlighting, nomor baris, minimap,
  dan status bar memutar kode sumber project ini sendiri.
- **Jendela kamera minimize**: setelah kamera nyala, ketuk **Minimize** agar kamera jadi
  jendela kecil bergaya jendela "Hand Effects". Geser jendelanya ke mana saja, ketuk
  **Perbesar** untuk kembali.
- **Kamera layar penuh** untuk merekam efek dengan ukuran besar, plus tombol layar penuh browser.
- **Deteksi tangan** (MediaPipe HandLandmarker, 2 tangan) dengan kerangka tangan, label
  kiri/kanan + jumlah jari, dan efek:
  | Gestur | Efek |
  |---|---|
  | Jempol ke bawah (mengepal) | Hujan + petir |
  | Love (jempol + telunjuk nempel, atau hati dua tangan) | Spam hati |
  | Metal (telunjuk + kelingking) | Disko + laser |
- **Rekam layar**: video .webm (atau .mp4 di Safari) tersimpan otomatis ke folder unduhan.
  Yang terekam adalah isi kanvas: editor + jendela kamera + efeknya.
- **Ringan**: satu file HTML, tanpa build step, tanpa framework. Kalau CDN MediaPipe tidak
  terjangkau, kamera dan rekam tetap jalan (hanya efek tangan yang nonaktif).

## Cara pakai

1. Buka situsnya (atau jalankan lokal, lihat bawah).
2. Ketuk **Nyalakan Kamera**, izinkan akses kamera.
3. (Opsional) **Minimize** supaya background kode kelihatan, lalu geser jendelanya.
4. Ketuk **Rekam** untuk mulai, ketuk lagi untuk berhenti - file langsung terunduh.
5. Untuk video ala TikTok: gunakan perekam layar bawaan HP atau tombol **Rekam** ini.

Catatan: akses kamera butuh **HTTPS** (deploy Vercel/GitHub Pages sudah otomatis) atau `localhost`.
Membuka `file://` langsung bisa jalan di sebagian browser, tapi tidak dijamin semuanya.

## Deploy ke Vercel (auto-update dari GitHub)

1. Push repo ini ke GitHub.
2. Di [vercel.com](https://vercel.com): **Add New Project** - import repo GitHub kamu.
3. Framework pilih **Other**, tidak perlu build command - langsung **Deploy**.
4. Setiap kali push ke GitHub, website otomatis ikut ter-update.

Alternatif: GitHub Pages (Settings - Pages - branch `main` - root).

## Jalankan lokal

```bash
python3 -m http.server 8080
# buka http://localhost:8080
```

## Versi Android

Folder `android/` berisi project Android Studio (Kotlin + CameraX + MediaPipe):

- **GitHub Actions**: push repo, buka tab **Actions** - workflow *Build APK (Android)*,
  lalu unduh artifact `GestureCam-debug-apk`. (Jalan otomatis hanya kalau folder `android/`
  yang berubah, jadi update web tidak memicu build.)
- **Android Studio**: buka folder `android/`, Build APK(s).
- Syarat HP: Android 11 ke atas.

## Struktur

```
index.html                      web app (satu file: HTML+CSS+JS)
vercel.json                     konfigurasi deploy Vercel
android/                        project Android (GestureCam)
.github/workflows/build-apk.yml CI build APK untuk folder android/
```

## Lisensi

MIT - lihat [LICENSE](LICENSE). (c) miamorgvn
