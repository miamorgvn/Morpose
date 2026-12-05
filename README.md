# GestureCam

Kamera coding overlay di browser, terinspirasi tren video "coding + jendela kamera kecil":
editor kode gelap yang mengetik sendiri sebagai background, jendela kamera melayang yang bisa
digeser dan di-minimize, deteksi tangan (MediaPipe) dengan efek gestur, mode kamera layar penuh,
dan tombol rekam yang menyimpan video langsung ke HP. Murni web - satu file `index.html`,
tanpa build step, tanpa framework.

## Fitur web

- **Dua tema background**, ganti lewat tombol **Tema**:
  - *Kode* - editor VS Code style: animasi ngetik, syntax highlighting, nomor baris, minimap,
    memutar kode sumber project ini sendiri.
  - *Aurora* - gradient gelap bergerak pelan + titik cahaya, paling ringan.
- **Jendela kamera minimize**: setelah kamera nyala, ketuk **Minimize** agar kamera jadi
  jendela kecil bergaya jendela "Hand Effects". Geser jendelanya ke mana saja, ketuk
  **Perbesar** untuk kembali.
- **Kamera layar penuh tanpa terpotong**: di HP portrait, kalau rasio video berbeda jauh
  dari layar, kamera otomatis pakai mode *fit* (tidak memotong layar).
- **Deteksi tangan** (MediaPipe HandLandmarker, 2 tangan) dengan kerangka tangan, label
  kiri/kanan + jumlah jari, dan efek. Efek baru menyala kalau gestur stabil ±0,2 detik,
  jadi transisi gerakan tangan tidak bikin efek saling nabrak:
  | Gestur | Efek |
  |---|---|
  | Jempol ke bawah (mengepal) | Hujan + petir |
  | Love (jempol + telunjuk nempel, atau hati dua tangan) | Spam hati |
  | Metal (telunjuk + kelingking) | Disko + laser |
- **Lampu disko di belakang, bukan di depan muka**: bola cahaya + laser digambar di layer
  background (di belakang jendela kamera). Di mode kamera penuh, lampu otomatis dijauhkan
  dari area tengah layar sehingga wajah tetap jelas.
- **Rekam layar**: video .webm (atau .mp4 di Safari) tersimpan otomatis ke folder unduhan.
- **Ringan di HP**: background dirender ke kanvas terpisah 20 fps lalu di-blit sekali per
  frame, deteksi tangan dibatasi ±15 fps, resolusi kanvas dibatasi, partikel menyesuaikan
  luas area. Mobile-first - tidak perlu mode "situs desktop".

## Cara pakai

1. Buka situsnya.
2. Ketuk **Nyalakan Kamera**, izinkan akses kamera.
3. (Opsional) **Minimize** supaya background kelihatan, geser jendelanya, ganti **Tema**.
4. Ketuk **Rekam** untuk mulai, ketuk lagi untuk berhenti - file langsung terunduh.

Akses kamera butuh **HTTPS** (Vercel/GitHub Pages sudah otomatis) atau `localhost`.

---

## PENTING: kenapa update kemarin "tidak keupdate"

Timpa file di HP/Termux itu **cuma mengubah file di HP lu**. Website di Vercel mengambil
isi dari **repo GitHub** - jadi update baru nempel kalau file barunya sudah masuk ke
GitHub (upload atau `git push`). Setelah GitHub berubah, Vercel otomatis deploy ±1 menit.

**Cara ngecek udah keupdate apa belum:** buka situs lu, harusnya ada **6 tombol** dan salah
satunya **"Tema: Kode"**. Kalau tombol Tema tidak ada, berarti versi lama: belum masuk
GitHub, atau cache browser (solusi: tarik ke atas buat refresh, atau buka
`https://situs-lu.vercel.app/?v=2`).

## Deploy pertama kali - semua bisa dari HP

### Cara 1: Upload langsung di GitHub (paling gampang, tanpa Termux)

1. Download `gesturecam.zip` dari chat ini, extract pakai aplikasi Zip/Files di HP -
   isinya: `index.html`, `README.md`, `LICENSE`, `vercel.json`, `.gitignore`.
2. Kalau **belum punya repo**: buka github.com di browser HP - tombol **+** kanan atas -
   **New repository** - kasih nama (misal `gesturecam`) - pilih **Public** - jangan centang
   README - **Create repository**.
3. Di halaman repo: **Add file - Upload files** - pilih semua file hasil extract tadi -
   tulis pesan commit (misal `gesturecam v2`) - **Commit changes**.
4. Kalau **belum connect ke Vercel**: buka vercel.com (login pakai GitHub) -
   **Add New - Project** - **Import** repo `gesturecam` lu - Framework pilih **Other** -
   **Deploy**. Selesai, dapat link `https://gesturecam-xxx.vercel.app`.
5. Kalau repo **sudah** connect ke Vercel: langkah 3 doang cukup - deploy jalan sendiri.

Untuk update berikutnya, tinggal ulangi langkah 3 (Upload files, timpa file lama,
Commit changes). Ini cara paling anti ribet dari HP.

### Cara 2: Lewat Termux (update pakai git)

```bash
pkg install git unzip -y
termux-setup-storage          # tap Izinkan, biar bisa akses folder Download

# ambil file baru dari Download, extract
cd ~
unzip ~/storage/downloads/gesturecam.zip -d gesturecam
cd gesturecam

# sambungkan ke repo GitHub lu (ganti USERNAME dan NAMA-REPO)
git init
git branch -M main
git remote add origin https://github.com/USERNAME/NAMA-REPO.git
git add -A
git commit -m "gesturecam v2"
git push -u origin main       # Username = username GitHub, Password = token (lihat bawah)
```

**Password saat push bukan password akun** - GitHub butuh **Personal Access Token**:
buka github.com - foto profil - **Settings** - paling bawah **Developer settings** -
**Personal access tokens - Tokens (classic)** - **Generate new token (classic)** -
centang **repo** - **Generate** - salin tokennya, pakai itu sebagai password.
Token ini cukup dibuat sekali; Termux biasanya mengingatnya untuk push berikutnya.

Kalau lu sebelumnya sudah pernah push dan clone-nya masih ada di Termux, tinggal:

```bash
cd ~/gesturecam            # atau nama folder repo lu
cp ~/storage/downloads/index.html .    # timpa file yang mau diupdate
git add -A && git commit -m "update" && git push
```

Yang bikin kemarin gagal: `git commit` dan `git push`-nya kemungkinan belum dijalankan
(setelah timpa file) - tanpa itu GitHub & Vercel tetap punya versi lama.

## Soal badge "Python" di repo video yang lu tonton

Badge bahasa di GitHub (Python/HTML/dll) itu **cuma ngikutin isi file repo** - repo di
video ada file `.py`-nya (biasanya buat server lokal atau pemanis), jadi kebaca "Python".
Punya kita isinya HTML murni, jadi badge-nya "HTML" - **fungsi dan hasilnya sama persis**,
orang lain buka webnya juga ga akan tahu bedanya. Lu ga butuh Python sama sekali untuk
project ini, di HP maupun di Vercel.

## Jalankan lokal (opsional)

```bash
python3 -m http.server 8080
# buka http://localhost:8080
```

(Ini satu-satunya "Python" yang mungkin muncul - cuma buat server lokal, opsional.
Bisa juga buka index.html langsung, tapi fitur kamera dijamin jalan di HTTPS.)

## Struktur

```
index.html      web app lengkap (HTML + CSS + JS dalam satu file)
vercel.json     konfigurasi deploy Vercel
LICENSE         lisensi MIT
```

## Lisensi

MIT - lihat [LICENSE](LICENSE). (c) miamorgvn
