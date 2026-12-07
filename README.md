# Morpose

Kamera gestur di browser: kamera full-screen native (mulus, stabil 30fps), efek gestur
otomatis (MediaPipe), kerangka tangan yang bisa di-on/off, dan party light cutout lewat
gestur. Murni web - satu file `index.html`, tanpa build step, tanpa framework.

## Fitur web

- **Kamera full-screen native**: video langsung dari hardware lewat `<video>` element
  (bukan canvas), jadi tetap lancar 30fps walau HP kentang. Canvas efek transparan
  di atasnya cuma digambar pas ada efek aktif - sisanya nyaris tanpa beban CPU.
- **Efek gestur jalan otomatis**: begitu kamera nyala, MediaPipe HandLandmarker (2 tangan)
  langsung diload dan deteksi jalan di belakang layar - tinggal pose, efek keluar sendiri.
- **Tombol Visual = kerangka tangan doang**: ON/OFF-nya CUMA nampilin/nyembunyiin kerangka
  tangan + label (buat rekaman bersih). Efek gestur **tetap jalan** walau Visual OFF -
  deteksi tidak ikut mati.
- **Tracking nempel ke tangan (kalinibrasi baru)**: frame yang dianalisis model digambar
  dulu ke kanvas perantara, jadi orientasinya dijamin persis sama dengan yang tampil di
  layar; posisi video di-mapping dari box element yang ke-render (bukan ukuran window).
  Kerangka juga dihaluskan (interpolasi 60 fps) biar ga ngaret ngikutin tangan, dan
  deteksi skor rendah dibuang biar ga ada "kerangka hantu" nyasar.
- **Efek ngikut tangan**: hati muncul dari telapak tangan, melayang ke atas. Hujan+petir
  tetap satu layar (memang hujannya ya). Efek baru nyala kalau gestur stabil ±0,2 detik:
  | Gestur | Efek |
  |---|---|
  | Jempol ke bawah (mengepal) | Hujan + petir |
  | Love (jempol + telunjuk nempel, atau hati dua tangan) | Spam hati dari telapak |
  | Metal (telunjuk + kelingking) | **Party light** - badan di-cutout, background diganti lampu disko (ibarat pasang greenscreen lalu diisi efek party) |
- **Party light cutout**: pas gestur metal, badan lu dipotong dari background pakai selfie
  segmentation dan background aslinya diganti lampu disko (bola cahaya + laser) - cahaya
  selalu di belakang badan, kayak lu lagi make greenscreen tapi isinya efek party.
- **Rekam HD 720p**: video di-encode 8 Mbps (sebelumnya default rendah = burik) di
  kanvas rekaman 720x1280, 30fps, **termasuk audio mic**. Format mengikuti yang
  didukung browser: `mp4` (H.264, langsung bisa masuk CapCut) duluan, fallback `.webm`.
- **Mobile-first**: tombol-tombolnya ringkes - Nyalakan Kamera, Ganti, Visual, Rekam,
  Layar Penuh.

## Cara pakai

1. Buka situsnya.
2. Ketuk **Nyalakan Kamera**, izinkan akses kamera. Efek gestur langsung aktif otomatis.
3. (Opsional) Ketuk **Visual** buat sembunyiin kerangka tangan - efek tetap jalan.
4. Tunjukkan tangan: jempol bawah = hujan+petir, love = hati dari telapak, metal = party disko.
5. Ketuk **Rekam** untuk mulai (720p + suara), ketuk lagi untuk berhenti - file
   langsung terunduh.

Akses kamera butuh **HTTPS** (Vercel/GitHub Pages sudah otomatis) atau `localhost`.

---

## PENTING: kenapa update kemarin "tidak keupdate"

Timpa file di HP/Termux itu **cuma mengubah file di HP lu**. Website di Vercel mengambil
isi dari **repo GitHub** - jadi update baru nempel kalau file barunya sudah masuk ke
GitHub (upload atau `git push`). Setelah GitHub berubah, Vercel otomatis deploy ±1 menit.

**Cara ngecek udah keupdate apa belum:** buka situs lu, harusnya cuma ada **5 tombol**
(Nyalakan Kamera, Ganti, Visual, Rekam, Layar Penuh) dan **tidak ada tombol "Tema"**
lagi - background-nya kamera langsung. Kalau tombol Tema masih ada, berarti versi lama:
belum masuk GitHub, atau cache browser (solusi: tarik ke atas buat refresh, atau buka
`https://situs-lu.vercel.app/?v=4`).

## Deploy pertama kali - semua bisa dari HP

### Cara 1: Upload langsung di GitHub (paling gampang, tanpa Termux)

1. Download `morpose.zip` dari chat ini, extract pakai aplikasi Zip/Files di HP -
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
unzip ~/storage/downloads/morpose.zip -d morpose
cd morpose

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
cd ~/morpose                # atau nama folder repo lu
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
