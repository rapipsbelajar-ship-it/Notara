# Notara

Aplikasi Android native (Kotlin + Jetpack Compose) untuk catatan, belajar, pengingat,
keuangan, dan kebiasaan pribadi. Semua data disimpan **lokal** di perangkat dalam
database terenkripsi (Room + SQLCipher). Internet hanya dipakai untuk hal yang kamu
nyalakan sendiri: **Sinkron ke laptop** di Wi-Fi rumah, kurs, dan backup ke **Google Drive**
(terenkripsi di HP sebelum diunggah). Tidak ada iklan, analitik, atau pelacakan.

Yang baru di 3.3 ada di [CHANGELOG.md](CHANGELOG.md).
Branch pengembangan 3.4 mengutamakan privasi saldo, startup, serta satu aksi tambah transaksi.
APK CI adalah **preview pengujian**, bukan rilis stabil. Lihat [kebijakan kandidat dan signing](docs/RELEASE-CANDIDATE.md).
Cara menyalakan Google Drive ada di
[docs/GOOGLE.md](docs/GOOGLE.md).

## Fitur

### Catatan
- Tambah, edit, hapus catatan dengan judul, isi, kategori, folder, tag, dan
  sematkan (catatan tersemat tampil paling atas).
- Editor "langsung jadi" (2.8): tebal ya tebal, tanpa simbol markdown. Checklist
  bisa diketuk langsung, urungkan/ulangi, simpan otomatis, daftar berlanjut saat
  Enter, kerangka catatan (pelajaran, rapat, belanja), dan lembar Info.
- Coret langsung di halaman (2.8): pena, spidol, stabilo, penghapus, 8 warna,
  3 ketebalan; coretan ikut bergeser bersama barisnya.
- Stiker (2.8) dari folder WhatsApp Stickers atau papan ketik, bisa digeser,
  dibesarkan, diputar, dan diberi bintang.
- Tempat sampah (2.8): catatan yang dihapus bisa dibalikin 30 hari.
- Isi disimpan sebagai markdown sederhana: `# judul`, `**tebal**`, `*miring*`,
  `~~coret~~`, `` `kode` ``, daftar `- item`, kutipan `> teks`, dan checklist
  `- [ ] tugas` / `- [x] selesai`.
- Pencarian ke judul, isi, kategori, folder, dan tag; chip filter
  (Semua, Disematkan, kategori/folder/tag).
- Geser baris ke kanan untuk menyematkan, ke kiri untuk hapus/bagikan; tekan
  lama untuk menu cepat.

- **Foto di catatan (baru di 1.6):** tambah dari galeri atau kamera (ikon foto
  di bar atas). Foto diperkecil (maks 1600 px), disimpan **terenkripsi** di
  penyimpanan internal Notara (tidak muncul di galeri), tampil sebagai baris
  gambar kecil; ketuk untuk layar penuh (cubit untuk zoom, ketuk dua kali untuk
  reset), tekan lama untuk bagikan/hapus.
- **Checklist (1.6):** progres "3 dari 5 selesai" di catatan dan daftar, menu
  ⋯ → Hapus semua centang / Pindah yang selesai ke bawah.
- **Tag (1.6):** editor tag berbentuk chip di lembar Info dengan saran dari tag
  yang pernah dipakai.

### Pengingat
- Judul, keterangan, tanggal, jam (kalender dan roda jam di tempat),
  pengulangan (sekali, harian, mingguan, bulanan, tahunan), dan kaitan ke
  catatan.
- Daftar pintar: Hari ini, Terjadwal, Semua, Selesai.
- Ketuk lingkaran untuk menandai selesai; geser untuk tunda 1 jam atau hapus;
  tekan lama untuk tunda 10 menit / 1 jam.
- Notifikasi bersuara + getar dengan tombol **Tunda 5 / 10 / 30 menit**.
- Dijadwalkan dengan AlarmManager (exact alarm bila diizinkan, fallback
  otomatis bila tidak), dijadwal ulang setelah reboot, dan dicek berkala oleh
  WorkManager.

### Kalender (baru di 1.4)
- Tampilan **Bulan** (geser kiri/kanan, titik warna per hari, ketuk dua kali
  untuk membuat acara), **Minggu** (strip minggu + garis waktu harian dengan
  garis "sekarang"; ketuk jam kosong untuk membuat acara), dan **Daftar**
  (agenda 60 hari ke depan).
- Acara: judul, lokasi, sepanjang hari, mulai, waktu selesai opsional,
  pengulangan, peringatan (notifikasi lewat sistem pengingat yang sama, bisa
  ditunda), warna, dan catatan. Geser untuk hapus, tekan lama untuk
  edit/duplikat/hapus.
- Pengingat biasa ikut tampil di kalender.

### Keuangan (baru di 1.5)
- Tab **Keuangan** khusus catatan uang: pemasukan, pengeluaran, dan transfer
  antar-dompet (mis. top up GoPay dari bank), dengan kategori (Makan & minum,
  Transportasi, Belanja, Tagihan, Gaji, dll., bisa tambah sendiri), dompet
  (Tunai, Bank, GoPay, OVO, DANA, ShopeePay, LinkAja, atau buat sendiri),
  keterangan, dan waktu.
- Ringkasan per bulan (geser bulan dengan panah): saldo total, pemasukan,
  pengeluaran, selisih, pengeluaran/pemasukan per kategori dengan persentase,
  saldo per dompet, dan daftar transaksi per hari. Geser untuk hapus, tekan
  lama untuk menu, tekan lama ikon tab untuk transaksi baru.
- **Catat otomatis dari e-wallet (opsional).** GoPay, OVO, DANA, ShopeePay,
  dan LinkAja tidak punya sambungan (API) resmi untuk pengguna pribadi, jadi
  Notara membaca **notifikasi transaksi** aplikasi tersebut di HP-mu
  (NotificationListenerService), menebak nominal, jenis, toko/pengirim, dan
  kategorinya, lalu menyimpannya sebagai **"Perlu dicek"**. Transaksi itu
  belum masuk hitungan saldo sampai kamu centang (atau edit lalu simpan).
  - Mati sampai kamu menyalakannya: tombol petir di tab Keuangan → Catat
    otomatis, lalu izinkan **Akses notifikasi** untuk Notara di pengaturan
    Android.
  - Android 13+: APK yang diinstall manual bisa terkena "Setelan terbatas"
    (tombol izin abu-abu). Buka Info aplikasi Notara → menu ⋮ → **Izinkan
    setelan terbatas**, lalu izinkan akses notifikasi lagi.
  - Hanya notifikasi dari aplikasi e-wallet yang dipilih yang dibaca;
    notifikasi lain diabaikan berdasarkan nama paket sebelum isinya dibaca.
    Notifikasi berisi OTP/PIN/kode verifikasi tidak pernah disimpan. Promo,
    transaksi gagal, dan tagihan yang belum dibayar diabaikan.
  - Hanya transaksi yang memunculkan notifikasi yang bisa tercatat, dan
    format notifikasi tiap aplikasi bisa berubah. Ada kolom **Coba teks
    notifikasi** di lembar Catat otomatis untuk mengecek apakah sebuah
    teks notifikasi bisa dibaca.

### Anggaran, grafik, dan transaksi rutin (baru di 1.6)
- **Anggaran per kategori:** atur batas pengeluaran per bulan (Keuangan →
  Anggaran → Atur). Progres warna hijau/oranye/merah, sisa atau kelebihannya,
  dan **notifikasi** saat sebuah kategori mencapai 80% dan 100%.
- **Grafik 6 bulan:** batang pemasukan & pengeluaran per bulan (ketuk batang
  untuk pindah bulan) dan diagram donat pengeluaran per kategori.
- **Transaksi rutin:** tagihan, langganan, atau gaji dengan jadwal harian,
  mingguan, bulanan, atau tahunan (tanggal 31 tetap kembali ke tanggal 31).
  Pengingat jam 09.00 pada hari H atau 1/2/3/7 hari sebelumnya. Mode
  **Catat otomatis** langsung mencatat saat jatuh tempo; tanpa itu, kamu
  diingatkan lalu ketuk **Catat** setelah dibayar (atau **Lewati**). Jatuh tempo
  yang terlewat saat HP mati dicatat begitu Notara/alarm jalan lagi.
  Tekan lama transaksi → **Jadikan transaksi rutin** untuk membuatnya cepat.

### Scan struk, pencarian, Simpan cepat, laporan (baru di 1.8)
- **Scan struk:** Keuangan → Scan struk → foto struk (kamera, Galeri HP, atau
  pemilih foto sistem). Teks dibaca di HP dengan ML Kit Text Recognition
  (model ikut di APK, tanpa internet), lalu total, nama toko, tanggal, dan
  tebakan kategori diisi ke lembar transaksi baru untuk diperiksa. Fotonya
  tidak disimpan.
- **Pencarian global:** ikon cari di judul tab Catatan, Pengingat, Kalender,
  dan Keuangan. Satu kolom untuk catatan, pengingat, acara, dan transaksi
  (nominal bisa dicari, mis. `25000` atau `25.000`). Ketuk hasil untuk membukanya.
- **Simpan cepat:** di aplikasi lain (WhatsApp, browser, galeri) pilih
  Bagikan → **Simpan ke Notara**. Teks, link, atau foto (maks 10) jadi catatan
  baru. Bila PIN aktif, catatan baru terlihat setelah kunci dibuka.
- **Laporan bulanan:** Keuangan → Laporan bulanan → pilih bulan → PDF atau
  Excel (.xlsx), lalu pilih folder di penyimpanan HP.

### Target tabungan, utang piutang, widget keuangan (baru di 1.9)
- **Target tabungan:** Keuangan → Target tabungan → buat target (mis. HP baru
  Rp4.000.000), pilih ikon, tanggal target (opsional), dan pengingat setor
  harian/mingguan/bulanan. Progres, sisa, dan **saran setoran per periode** agar
  tercapai tepat waktu dihitung otomatis. Ketuk **Setor** / **Ambil**; riwayat bisa
  dihapus (tekan lama). Pengingat berhenti sendiri saat target tercapai atau diarsipkan.
- **Utang piutang:** catat "Saya berutang" atau "Orang berutang ke saya", nominal,
  catatan, tanggal pinjam, jatuh tempo, dan pengingat (hari H / 1 / 3 / 7 hari
  sebelumnya jam 09.00). Cicilan mengurangi sisa; lunas otomatis saat sisa nol,
  atau tandai lunas manual. Ringkasan total utang & piutang di tab Keuangan.
- Pengingat setoran dan jatuh tempo tampil di tab Pengingat dengan label
  "Keuangan"; mengetuknya (atau notifikasinya) membuka tab Keuangan.
- **Widget baru:** *Notara: catat cepat* (Pengeluaran / Pemasukan / Scan struk,
  langsung ke lembar catat) dan *Notara: keuangan bulan ini* (saldo, masuk,
  keluar, selisih, tombol catat; nominal bisa disembunyikan lewat "Sembunyikan").
  Bila PIN aktif, lembar catat muncul setelah kunci dibuka. Widget pengingat lama tetap ada.

### Beranda Hari ini, ketik bebas, Diri, rahasia, suara, sinkron laptop (baru di 2.0)
- **Hari ini** (tab pertama): agenda & pengingat hari ini (centang langsung),
  kebiasaan, mood, sisa anggaran / saldo bulan ini, dan tagihan 14 hari ke depan
  (transaksi rutin + utang). Pengaturan pindah ke tombol roda gigi di kanan atas.
- **Ketik bebas:** tulis satu kalimat, mis. "kopi 25rb tadi pagi", "rapat besok jam 3",
  "ingetin bayar kos tgl 5", "gaji 5jt", "arisan tiap bulan tgl 10 jam 7 malam".
  Notara menebak jenisnya (pengeluaran, pemasukan, acara, pengingat, catatan),
  nominal (rb/k/jt/Rp), tanggal (besok, lusa, kemarin, nama hari, tgl 5, 3 januari),
  jam (jam 3 = 15.00, jam 7 malam, 15.30), pengulangan, dan kategori. Semua diproses
  di HP tanpa internet, dan selalu tampil di lembar **Cek dulu** sebelum disimpan.
- **Diri** (tab terakhir): **jurnal** dengan halaman menulis sendiri (tombol +), suasana hati, emosi, foto, suara,
  panduan menulis, riwayat, perjalanan emosi, kenangan, dan surat untuk diri sendiri; **kebiasaan** dengan centang harian,
  7 hari terakhir (bisa dicentang mundur), hari beruntun, rekor, arsip, dan pengingat
  harian yang tidak berbunyi bila hari itu sudah dicentang.
- **Catatan rahasia:** brankas dengan PIN 6 angka sendiri (berbeda dari PIN aplikasi).
  Isinya dienkripsi lagi dengan kunci dari PIN itu, jadi tidak terbaca di backup,
  pencarian, widget, maupun sinkron laptop. Buka lewat Pengaturan › Privasi, tekan lama
  judul "Catatan", atau ikon gembok (pintasan bisa dinyalakan di menu brankas).
  Tertutup otomatis saat ditinggal. **Lupa PIN rahasia = isi brankas tidak bisa dibuka.**
- **Rekam suara:** tombol mikrofon di catatan. Rekaman (AAC) disimpan terenkripsi di
  penyimpanan internal HP, bisa diputar/dijeda/dihapus, dan selalu ikut backup (sejak 2.9 tanpa batas ukuran).
- **Sinkron ke laptop:** Pengaturan › Sinkron ke laptop › nyalakan, buka alamat yang
  tampil (mis. `http://192.168.1.5:8686`) di browser laptop yang satu Wi-Fi dengan HP,
  lalu masukkan kode 6 angka. Dari laptop bisa membaca & mengubah catatan, menambah
  pengingat, acara, transaksi, mengisi jurnal/mood, mencentang kebiasaan, dan ketik
  bebas. Hanya alamat jaringan lokal yang dilayani, kode sekali pakai, dan sinkron
  berhenti sendiri saat layar ditinggal, Notara ditutup/terkunci, atau 10 menit tanpa
  aktivitas. Catatan rahasia, foto, dan rekaman tidak dikirim ke laptop.

### Belajar, fokus, jaga diri, suara sendiri (baru di 2.1)
- **Belajar** (dari Hari ini): timer fokus, jadwal pelajaran mingguan per jam,
  dan tugas per mata pelajaran dengan tenggat, centang selesai, dan pengingat.
  Pelajaran dan tugas hari ini tampil di Hari ini.
- **Mode fokus ketat:** aplikasi yang kamu pilih ditutup selama timer berjalan.
  Berhenti lebih cepat butuh meditasi atau PIN kontrol.
- **Diri › Jaga diri:** hitungan hari bersih (rekor, target berikutnya),
  tombol "Lagi kepengen" (meditasi, napas, jalan kaki, fokus, baca alasan),
  dan pemblokir konten dewasa di browser serta kolom cari Google/YouTube.
  Mematikannya butuh meditasi (bawaan 5 menit, bisa diatur) atau PIN kontrol. Semua dicek di HP.
- **Suara sendiri:** nada HP atau file lagu untuk pengingat (bawaan atau per
  pengingat) dan timer fokus.

### Dompet kartu, rincian saldo, Mode online (baru di 2.2)
- **Keuangan › kartu saldo:** total saldo dengan ikon mata untuk menyembunyikan
  semua nominal di tab Keuangan, plus tombol Transfer.
- **Dompet bergaya kartu:** tiap dompet tampil sebagai kartu yang bertumpuk.
  Ketuk kartu yang mengintip untuk memajukannya, geser kartu depan ke samping
  untuk ganti dompet, ketuk kartu depan untuk lembar **Aktivitas** dompet itu
  (Catat, Transfer, Rutin, Analitik, riwayat).
- **Rincian saldo:** saldo awal + uang masuk − uang keluar = saldo akhir, untuk
  bulan ini, 3 bulan, 6 bulan, atau tahun ini (berakhir di bulan yang dipilih).
- **Tombol + di tengah menu bawah:** catat transaksi dari tab mana pun (bisa
  dimatikan di Pengaturan).
- **Mode online** (Pengaturan › Keuangan & online, bawaan mati): kurs USD, SGD,
  EUR, MYR, JPY, SAR ke rupiah dan harga emas & perak dunia per gram, tampil di
  atas Keuangan. Saat offline tampil kurs terakhir beserta jam ambilnya.

### Alat sekolah dan suara (baru di 3.2)
- **Nilai per mapel:** catat nilai dari skala berapa pun, bobot per jenis kalau gurumu memakainya, lalu Notara
  menghitung rata-rata dan nilai yang dibutuhkan supaya target tercapai.
- **Rencana ujian:** tempel materinya, Notara membaginya ke hari belajar yang kamu pilih, mengingatkan, menghitung mundur,
  dan menaruh acaranya di Jadwal. Yang tertinggal bisa dibagi ulang.
- **Foto papan tulis:** tepi papan dicari sendiri, foto miring diluruskan, bayangannya dibuang, lalu masuk ke catatan
  mapel yang sedang berlangsung. Semuanya di HP, tanpa internet.
- **Ngomong jadi tulisan** di catatan dan curhatan. Pengenal suara di HP dipakai lebih dulu. Kalau yang ada hanya lewat
  internet, Notara menjelaskannya dan minta izin dulu.
- **Tahan ikon Notara** di layar utama untuk langsung ke curhatan, catatan, atau pengeluaran.

### Tampilan (dua gaya sejak 3.3)
- **Cahaya**, bawaan sejak 3.3: hampir hitam, dengan cahaya yang bergerak pelan di atas halaman (`ui/aurora/`), huruf judul
  Archivo Expanded, saldo yang angkanya bergulir, dan dompet sebagai kartu bertumpuk yang bisa dibalik. Kalau nominal
  disembunyikan, kartunya membeku. Lima warna cahaya bisa dipilih, dan geraknya bisa dimatikan.
- Pembuka dari ikon: cincin cahaya dan daun Notara yang melebar membuka halaman. Berjalan selagi data dibaca, bisa dilewati
  dengan sentuhan, dan tidak diputar kalau animasi HP dimatikan atau Notara dibuka dari notifikasi, widget, atau menu Bagikan.
- **Daun**, tampilan 2.9 sampai 3.2, tetap ada di Pengaturan, Tampilan: kertas gading dan tinta arang, pigmen tanaman yang diredam,
  huruf Caladea (serif) untuk hal yang milikmu (sapaan, judul catatan, jurnal, nama tanaman) dan Inter
  untuk alatnya. Isi halaman ditulis langsung di atas kertas; kartu hanya untuk benda dan isian.
- Lima tab: **Hari ini**, **Catatan**, **Jadwal**, **Keuangan**, **Diri**, dan daun **+** di sisi jempol
  yang tindakannya mengikuti halaman. Tekan lama + untuk menu aksi cepat lintas fitur. Perilaku + bisa
  dipilih: ikut halaman, selalu transaksi, atau disembunyikan.
- Hari ini bisa disusun: urutkan dan sembunyikan bagian.
- Pengaturan dibagi per halaman dengan pencarian; peringatan penting selalu di atas.
- Halaman tulis (catatan dan curhatan) memakai huruf yang sama di kedua gaya, jadi coretan lama tidak bergeser.
- Di gaya Daun ada tema terang/gelap/ikuti sistem dan pilihan warna aksen.
- Widget layar utama 1x1, 4x2, ringkasan keuangan, dan catat cepat, ikut gaya yang dipilih.

### Data & keamanan
- Database dienkripsi SQLCipher; kuncinya dibungkus kunci Android Keystore
  yang tidak bisa diambil dari perangkat.
- Kunci aplikasi opsional dengan PIN 4 atau 6 digit (hash PBKDF2-HMAC-SHA256,
  120.000 putaran, salt acak) dan buka dengan sidik jari/wajah. Setelah 5 kali
  salah ada jeda bertahap (30 detik sampai 15 menit).
- Saat PIN aktif: isi aplikasi tidak bisa di-screenshot dan tersembunyi di
  daftar aplikasi terbaru (FLAG_SECURE), dan aplikasi terkunci lagi setelah
  1 menit di latar.
- Backup otomatis Android (cloud & transfer perangkat) dimatikan.
- Backup manual (Pengaturan, Backup): **terenkripsi dengan kata sandi** sebagai pilihan utama, JSON tetap
  ada untuk yang butuh. Sebelum dibuat, Notara memperkirakan ukuran dan jumlah data, dan menanyakan
  apakah Tempat sampah ikut. Setelah ditulis, file dibaca ulang sampai byte terakhir. Hasilnya
  dibedakan: lengkap, sebagian (disebut foto mana yang tidak terbaca), atau gagal.
- Pemulihan memeriksa seluruh file dulu, menampilkan isinya, baru **mengganti** data dalam satu
  transaksi. Gagal di tahap mana pun, data lama tetap seperti semula.
- **Backup otomatis terenkripsi (1.6):** Pengaturan → Backup otomatis. Pilih
  folder (di HP, kartu SD, atau penyimpanan lain yang muncul di pemilih folder),
  atur kata sandi backup, dan jadwal harian/mingguan. File `.ntbak` berisi semua
  data termasuk foto, dikompres lalu dienkripsi AES-256-GCM dengan kunci dari
  kata sandi (PBKDF2-HMAC-SHA256, 150.000 putaran), jadi bisa dipulihkan di HP
  lain. 10 file terbaru disimpan. Pulihkan lewat Import backup → pilih file
  `.ntbak` → masukkan kata sandi. **Kata sandi yang lupa tidak bisa dipulihkan.**
- Pengaturan → Tentang menampilkan status enkripsi, log diagnostik, dan
  laporan crash terakhir.

## Teknologi

| Bagian | Pilihan |
| --- | --- |
| Bahasa | Kotlin 2.0.20 |
| UI | Jetpack Compose (BOM 2024.09.03) + sistem desain sendiri (`ui/kit`) |
| Arsitektur | ViewModel + StateFlow, `collectAsStateWithLifecycle` |
| Database | Room 2.6.1 + SQLCipher 4.10.0 (schema diekspor ke `app/schemas/`) |
| Pengingat | AlarmManager + WorkManager 2.9.1 |
| Biometrik | AndroidX Biometric 1.1.0 |
| minSdk / targetSdk | 24 (Android 7.0) / 34 (Android 14) |
| Gradle / AGP | 8.7 / 8.5.2 |

## Cara membuka & build di Android Studio

1. Buka Android Studio → **Open** → pilih folder `Notara` ini.
2. Tunggu Gradle sync selesai (butuh internet sekali untuk unduh dependensi).
3. Pilih build variant **release** (View → Tool Windows → Build Variants),
   lalu **Build → Build App Bundle(s) / APK(s) → Build APK(s)**. Build release
   memakai kunci lama untuk kompatibilitas pengujian. Kunci ini bukan kunci
   produksi yang aman; jangan distribusikan build sebagai rilis stabil.

Dari terminal (bila sudah ada JDK 17 + Android SDK):

```bash
./gradlew assembleRelease
# APK hasil build: app/build/outputs/apk/release/app-release.apk

./gradlew testDebugUnitTest   # unit test PBKDF2, kalender, backup JSON
```

`assembleDebug` untuk debugging; build release CI lebih kecil dan tidak
debuggable, tetapi tetap preview sampai gate kandidat dan migrasi signing disetujui.

## Cara install APK

1. Unduh APK dari sumber resmi yang kamu percaya. Untuk preview CI, cocokkan
   `SHA256SUMS` dengan APK dan baca status job kandidat.
2. Backup data dari Pengaturan → Data dan pastikan hasil backup dapat dipulihkan.
3. Ketuk APK, lalu izinkan "install dari sumber ini" bila diminta.
4. Jika Android menolak pembaruan, **jangan uninstall aplikasi lama**; pertahankan datamu
   dan periksa kompatibilitas tanda tangan/versi terlebih dahulu.

## Catatan izin (permission)

- **Notifikasi** (Android 13+): diminta ±1 detik setelah aplikasi terbuka
  (setelah kunci dibuka bila PIN aktif). Tanpa izin ini pengingat tetap
  terjadwal, tapi notifikasinya tidak tampil.
- **Alarm tepat waktu** (Android 12+, terutama 14): bila izin exact alarm
  belum aktif, pengingat memakai alarm biasa dan bisa meleset beberapa menit.
  Aktifkan lewat Pengaturan → Notifikasi → Alarm tepat waktu.
- **Akses notifikasi** (opsional, v1.5): hanya untuk catat otomatis
  transaksi e-wallet di tab Keuangan, diberikan manual oleh pengguna di
  pengaturan Android dan bisa dicabut kapan saja.
- **Foto di HP** (v1.6.2, opsional): izin foto Android (READ_MEDIA_IMAGES,
  atau READ_EXTERNAL_STORAGE di Android 12 ke bawah) untuk **Galeri HP** di dalam
  Notara saat menambah foto ke catatan. Hanya membaca; foto asli tidak diubah.
  Bila ditolak, Notara memakai pemilih foto sistem.
- **Mikrofon** (v2.0, opsional): diminta saat pertama menekan tombol rekam di catatan.
- **Internet** (v2.0): hanya untuk Sinkron ke laptop di jaringan lokal; tidak ada
  koneksi keluar ke server. Layanan statistik yang dibawa ML Kit tetap dibuang dari
  manifest, dan langkah "Cek APK" di workflow menggagalkan build bila muncul lagi.
- Aplikasi **tidak** meminta izin lokasi, kontak, atau kamera. Export/import, folder backup otomatis, dan foto memakai pemilih
  file/folder sistem dan aplikasi kamera bawaan, jadi hanya file/folder yang
  kamu pilih yang diakses.

## Struktur folder

```
Notara/
├── settings.gradle.kts          # modul & repository
├── build.gradle.kts             # versi plugin (AGP/Kotlin/KSP)
├── gradle.properties
├── gradle/wrapper/              # Gradle wrapper 8.7
├── debug.keystore               # kunci tanda tangan, JANGAN dihapus/diganti
└── app/
    ├── build.gradle.kts         # SDK, build release (R8), dependensi
    ├── proguard-rules.pro       # aturan R8 (Room, SQLCipher, worker, receiver)
    ├── schemas/                 # schema Room (terisi otomatis saat build)
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/notara/app/
        │   │   ├── MainActivity.kt   # tab bar, kunci, FLAG_SECURE, izin, backup
        │   │   ├── NotaraApp.kt      # inisialisasi channel & WorkManager
        │   │   ├── CrashReporter.kt  # layar/laporan crash + log diagnostik
        │   │   ├── data/             # Entity, DAO, migrasi, enkripsi, repository, PIN, backup, kalender, keuangan
        │   │   ├── finance/          # catat otomatis e-wallet, transaksi rutin, peringatan anggaran
        │   │   ├── backup/           # backup otomatis terenkripsi (WorkManager + folder SAF)
        │   │   ├── cloud/            # masuk Google dan backup terenkripsi ke Drive (pilihan)
        │   │   ├── media/            # foto, rekaman, huruf, dan PDF terenkripsi
        │   │   ├── reminder/         # AlarmManager, notifikasi+snooze, receiver, worker
        │   │   ├── widget/           # widget 1x1, 4x2, keuangan, dan catatan
        │   │   └── ui/               # layar per fitur (Today*, Note*, Finance*, Study*, Settings*, ...)
        │   │       ├── aurora/       # gaya Cahaya (3.3): latar, kartu dompet, efek beku, angka bergulir, pembuka
        │   │       └── kit/          # sistem desain: token, daftar, bilah, lembar, kendali, batang
        │   └── res/                  # ikon, layout widget, tema, aturan backup
        └── test/                     # unit test JVM
```

## Batasan yang diketahui (jujur)

- Tulisan di catatan belum bisa mengalir di samping gambar, dan rata kiri-kanan
  hanya untuk seluruh catatan (Android 8 ke atas).
- Backup Google Drive baru menyala setelah aplikasinya didaftarkan di Google
  Cloud (`docs/GOOGLE.md`), dan belum pernah dicoba dengan akun Google asli.
- Pencarian memakai `LIKE` SQLite (cocok untuk pemakaian pribadi), bukan
  indeks FTS khusus.
- Kunci database tersimpan di Android Keystore perangkat ini. Bila Keystore
  rusak/direset (sangat jarang, mis. setelah reset kunci layar di beberapa
  HP), database tidak bisa dibuka lagi. Karena itu **rutin export backup
  JSON**; file backup itu sendiri tidak terenkripsi, simpan di tempat aman.
- Mengedit acara berulang mengubah semua kemunculannya (belum ada "hanya
  acara ini").
- Kalender hanya lokal; tidak sinkron dengan Google Calendar.
- Catat otomatis keuangan hanya membaca notifikasi, bukan riwayat di
  aplikasi e-wallet. Transaksi tanpa notifikasi (atau saat notifikasi
  e-wallet dimatikan, atau Notara dihentikan penghemat baterai) tidak
  tercatat, dan tebakan dari teks notifikasi bisa keliru, karena itu selalu
  masuk "Perlu dicek" dulu. Pola teks dibuat dari format umum notifikasi
  e-wallet Indonesia dan belum dicocokkan dengan notifikasi asli di HP-mu.
- APK ditandatangani kunci debug proyek untuk pemakaian pribadi, bukan untuk
  Play Store.
- Widget menyegarkan diri berkala (±30 menit) dan setiap data berubah;
  perubahan tepat tengah malam mungkin baru tampil pada penyegaran berikutnya.

## Update aplikasi (penting, agar data tidak hilang)

Android memeriksa nama paket, versi, dan kompatibilitas sertifikat tanda tangan
sebelum menerima update. Preview sekarang mempertahankan `com.notara.app` dan
sertifikat lama agar jalur update dapat diuji. Jangan menganggap kunci lama
sebagai kredensial produksi yang tepercaya.

- Backup terenkripsi dari Pengaturan → Data dan uji restore pada data contoh sebelum update.
- Jangan uninstall jika update ditolak; uninstall menghapus penyimpanan internal.
- Perubahan skema Room wajib memiliki migrasi, bukan destructive migration.
- Perubahan versi untuk rilis stabil dan migrasi signing menunggu persetujuan
  serta tes kompatibilitas. Lihat [rencana kandidat dan migrasi](docs/RELEASE-CANDIDATE.md).

## Catatan versi 1.1

Perbaikan force close (audit kode, belum ada logcat dari perangkat):
- `NotificationChannel` (API 26+) kini dijaga `SDK_INT >= 26`; sebelumnya
  aplikasi crash saat startup di Android 7.0/7.1 (API 24/25). Di Android lama
  suara/getar notifikasi diatur lewat builder.
- Semua `rememberLauncherForActivityResult` kini didaftarkan sebelum layar
  kunci PIN tampil, agar urutan registrasi launcher selalu sama sejak
  startup dan tidak berubah setelah membuka kunci.
- Exact alarm yang ditolak sistem/OEM kini turun ke alarm biasa, bukan crash;
  kegagalan database/alarm/widget di latar tidak lagi menjatuhkan proses.
- Gelembung latar glass memakai gradien radial, bukan blur RenderEffect
  besar, agar aman di GPU perangkat lemah.
- Bila aplikasi force close, versi ini menampilkan layar laporan error
  berisi stack trace yang bisa disalin/dibagikan (atau dialog laporan pada
  pembukaan berikutnya), agar penyebabnya bisa didiagnosis tanpa logcat.
  Perangkat pelapor crash startup v1.0: Tecno Pova LH7n, HiOS 14 /
  Android 14; penyebab pasti di perangkat itu belum terbukti dari kode.

## Catatan versi 1.2

Perbaikan force close startup yang penyebab pastinya terkonfirmasi dari
laporan crash layar error v1.1 di Tecno Pova LH7n (Android 14):

```
java.lang.IllegalArgumentException: Can only use lower 16 bits for requestCode
    at androidx.fragment.app.FragmentActivity.checkForValidRequestCode
    ...
    at com.notara.app.MainActivityKt$NotaraRoot$1$1.invokeSuspend
```

Penyebabnya: `MainActivity` adalah `FragmentActivity` (dibutuhkan
BiometricPrompt untuk kunci sidik jari/wajah), dan `FragmentActivity`
menolak requestCode di atas 16 bit. Launcher activity-result Compose yang
dipakai v1.0/v1.1 menghasilkan requestCode acak yang bisa melebihi batas
itu, sehingga aplikasi crash tepat saat meminta izin notifikasi di startup
(export/import JSON juga akan crash dengan cara yang sama saat dipakai).

Perbaikannya: semua launcher activity-result dihapus. Izin notifikasi kini
diminta lewat `ActivityCompat.requestPermissions` dan pemilih file
export/import lewat `startActivityForResult` dengan Intent
`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`, semuanya dengan
requestCode kecil (1001–1003) yang dikendalikan sendiri dan hasil
ditangani di `onActivityResult`. Perilaku fitur tidak berubah: dialog izin
tetap muncul ±1 detik setelah UI tampil, export/import JSON tetap lewat
pemilih file sistem. Jangan kembalikan launcher activity-result Compose
selama `MainActivity` masih `FragmentActivity`.

Semua perbaikan defensif v1.1 (guard `NotificationChannel`, fallback exact
alarm, gradien glass ringan, layar laporan crash) tetap dipertahankan.
## Catatan versi 1.3

Redesign UI mengikuti referensi video pengguna (tampilan gelap
liquid-glass ala pemutar musik modern), diterjemahkan ke Notara tanpa
meniru branding/konten layanan lain:

- Mode gelap kini latar hampir hitam pekat, teks putih besar tebal,
  kartu abu-abu gelap membulat, aksen hijau. Mode terang adalah
  padanannya (latar terang, kartu putih/abu muda, aksen sama).
  Pilihan tema terang/gelap/sistem tetap ada di Pengaturan; pengguna
  yang belum pernah memilih tema kini mulai dari gelap.
- Tab Catatan menjadi beranda: sapaan besar sesuai waktu
  ("Selamat pagi/siang/sore/malam"), grid 2 kolom kartu ringkas
  (catatan terakhir diubah, pengingat terdekat, catatan terpin,
  jumlah pengingat hari ini) dengan thumbnail berwarna, pencarian
  berbentuk pill, baris chip pill yang bisa digeser (Semua, Terpin,
  kategori/folder/tag), seksi "Lanjutkan" berisi kartu besar
  horizontal catatan terakhir diubah, seksi "Andalanmu" untuk catatan
  terpin, lalu daftar semua catatan. Keadaan kosong ditangani dengan
  kartu ajakan.
- Bar kaca melayang di atas navigasi bawah ala mini-player:
  menampilkan pengingat terdekat berikutnya (ikon, judul, waktu)
  dengan tombol aksi cepat +; bila tidak ada pengingat mendatang,
  menampilkan ajakan membuat catatan/pengingat.
- Navigasi bawah kapsul kaca melayang dengan indikator gelembung yang
  bergeser dan sedikit memantul (spring) saat pindah tab
  Catatan/Pengingat. Transisi antar-tab dan perubahan isi mini-bar
  dianimasikan dengan animasi Compose standar.
- Kesan kaca tetap dibuat dari warna semi-transparan + border terang
  tipis + gradien halus, TANPA RenderEffect blur besar (pelajaran
  v1.1 soal GPU perangkat tertentu).

Semua fitur lama utuh: CRUD catatan (markdown/checklist/kategori/
folder/tag/pin/search), CRUD pengingat (pengulangan, snooze, link
catatan), widget, backup export/import JSON, PIN/biometrik, layar
laporan crash, dan izin notifikasi. Perbaikan v1.1/v1.2 juga tetap:
requestCode kecil 1001–1003 dengan `onActivityResult`, dan TIDAK ada
launcher activity-result Compose (penyebab crash startup v1.0/v1.1).

## Catatan versi 1.4

**Sebelum install 1.4: export backup JSON dulu** (Pengaturan → Export di
v1.3), lalu install APK 1.4 menimpa versi lama. Jangan uninstall.

Keamanan & struktur:
- Build **release** untuk dipakai sehari-hari: tidak debuggable, kode
  diperkecil R8 dan resource tak terpakai dibuang, tetap ditandatangani
  `debug.keystore` yang sama sehingga bisa install menimpa v1.3.
- **Database terenkripsi SQLCipher.** Saat pertama dibuka, `notara.db` lama
  disalin ke database terenkripsi, dicek (integrity check, versi schema, dan
  jumlah baris tiap tabel harus sama), baru kemudian file lama dihapus. Bila
  ada yang gagal, database lama tetap dipakai, tidak ada data yang hilang, dan
  migrasi dicoba lagi pada pembukaan berikutnya. Status bisa dilihat di
  Pengaturan → Tentang → Enkripsi database.
- **PIN memakai PBKDF2-HMAC-SHA256** (120.000 putaran). PIN lama otomatis
  di-hash ulang saat pertama kali dimasukkan dengan benar, tanpa perlu
  diatur ulang. Ada jeda bertahap setelah 5 kali salah.
- **FLAG_SECURE** saat PIN aktif, dan kunci ulang otomatis setelah 1 menit di
  latar.
- **Backup otomatis Android dimatikan** (`allowBackup=false` + aturan
  `data_extraction_rules.xml`), agar data dan kunci tidak ikut ke cloud atau
  perangkat lain.
- **Schema Room diekspor** (`app/schemas/`) dan database naik ke versi 2
  dengan migrasi eksplisit (tabel `events`), tanpa destructive migration.
- **ViewModel + `collectAsStateWithLifecycle`**: state layar tidak hilang saat
  rotasi, query database tidak jalan saat aplikasi di latar, dan error
  database ditampilkan sebagai dialog/pesan, bukan force close.

Tampilan & fitur:
- Desain ulang total ala iOS (lihat bagian Tampilan di atas), 4 tab dengan
  tab Kalender dan Pengaturan baru.
- Fitur **Kalender** baru: acara dengan peringatan, pengulangan, warna,
  tampilan bulan/minggu/daftar.
- Backup JSON naik ke format versi 2 (ikut menyimpan acara). Backup lama
  versi 1 tetap bisa diimport.
- Import kini meminta konfirmasi sebelum membuka pemilih file.

Perbaikan bug:
- **Tunda (snooze) pengingat sekali** dari notifikasi di v1.3 tidak pernah
  berbunyi lagi, karena pengingatnya sudah ditandai nonaktif saat berbunyi.
  Sekarang pengingat diaktifkan lagi dengan waktu tunda yang baru.

Yang tetap dipertahankan: package `com.notara.app`, `debug.keystore`,
`MainActivity` sebagai `FragmentActivity`, izin dan pemilih file dengan
requestCode 1001–1003 + `onActivityResult` (TIDAK ada launcher
activity-result Compose), layar laporan crash, dan semua fitur lama.

Unit test baru (`app/src/test`): vektor uji PBKDF2, perhitungan pengulangan
kalender (termasuk tanggal 31 dan 29 Februari), dan round-trip backup JSON.

## Catatan versi 1.5

Install APK 1.5 **menimpa** 1.4 (jangan uninstall). Database naik ke versi 3
lewat migrasi eksplisit 2 → 3 yang hanya menambah tabel `finance_tx`, jadi
catatan, pengingat, dan acara 1.4 tetap utuh.

- Tab **Keuangan** baru (lihat bagian Keuangan di atas) dengan catat
  otomatis opsional dari notifikasi GoPay, OVO, DANA, ShopeePay, dan LinkAja.
- Titik merah di ikon tab Keuangan bila ada transaksi otomatis yang perlu dicek.
- Backup JSON naik ke format versi 3 (ikut menyimpan transaksi keuangan).
  Backup versi 1–2 tetap bisa diimport dan tidak menghapus transaksi yang
  sudah ada.
- Workflow GitHub kini ikut menjalankan unit test (`testReleaseUnitTest`)
  sebelum mempublikasikan APK, dan mengunggah schema Room sebagai artifact.

Yang tetap dipertahankan: package `com.notara.app`, `debug.keystore`,
`MainActivity` sebagai `FragmentActivity`, izin dan pemilih file dengan
requestCode 1001–1003 + `onActivityResult` (pengaturan akses notifikasi
dibuka dengan `startActivity` biasa, tanpa launcher activity-result), layar
laporan crash, dan semua fitur lama.

Unit test baru: pembaca notifikasi e-wallet (format nominal, promo, OTP,
gagal, transfer masuk/keluar, top up, refund, kategori), hitungan keuangan
(ringkasan, saldo per dompet, kategori, bulan), dan round-trip backup v3.

## Catatan versi 1.6

Install APK 1.6 **menimpa** 1.5 (jangan uninstall). Database naik ke versi 4
lewat migrasi eksplisit 3 → 4 yang hanya menambah tabel `budgets`,
`recurring_tx`, dan `note_attachments`; tabel lama tidak disentuh.

- Backup otomatis terenkripsi ke folder pilihan (lihat Data & keamanan).
  Export/import JSON manual tetap ada; import kini juga menerima file `.ntbak`.
- Anggaran per kategori + notifikasi 80%/100%, grafik 6 bulan, diagram donat
  kategori, dan transaksi rutin dengan pengingat/catat otomatis.
- Catatan: foto terenkripsi (galeri/kamera), progres & aksi checklist, editor
  tag chip.
- Channel notifikasi baru **Keuangan & backup**; ketuk notifikasinya untuk
  membuka tab terkait.
- Backup JSON naik ke format 4 (anggaran, transaksi rutin, foto base64). Bila
  total foto lebih dari 25 MB, foto tidak diikutkan dan import file itu tidak
  menghapus foto yang ada. Backup versi 1–3 tetap bisa diimport.
- Workflow: push ke branch `dev-*` hanya build + tes; Release hanya dari `main`.

Yang tetap dipertahankan: package `com.notara.app`, `debug.keystore`,
`MainActivity` sebagai `FragmentActivity` tanpa launcher activity-result
(pemilih folder backup, galeri, dan kamera memakai requestCode 1004–1006 +
`onActivityResult`), layar laporan crash, dan semua fitur lama.

Unit test baru: jadwal transaksi rutin (tanggal 31, susulan, pengingat),
enkripsi backup (kata sandi salah, file diubah), checklist & tag, anggaran &
grafik bulanan, backup format 4, dan migrasi 3 → 4 dicocokkan dengan schema Room.

## Catatan versi 1.6.1 dan 1.6.2

- 1.6.1: pemilih foto sistem Android (lalu pemilih dokumen) menggantikan
  pemilih galeri biasa; pesan galat foto menyebut sebabnya.
- 1.6.2: di sebagian HP (mis. ColorOS) foto dari pemilih tetap tidak bisa
  dibuka ("file foto tidak ditemukan"). Kini menu foto punya **Galeri HP**:
  galeri di dalam Notara yang membaca foto langsung dari penyimpanan internal
  HP dengan izin foto Android (bisa pilih sampai 10 foto sekaligus). Foto dari
  mana pun langsung disalin ke penyimpanan internal Notara sebelum diolah,
  dengan beberapa cara membuka file sebagai cadangan. Hasil kamera yang tidak
  ditulis ke file tujuan juga diterima. Requestcode izin foto: 1007.

## Catatan versi 1.7

- **Menu bawah kaca melayang:** tab bar kini kapsul kaca yang melayang di atas
  isi (jarak dari tepi layar), dengan gelembung pada tab terpilih. Ketuk tab:
  gelembung meluncur dengan pegas. Tahan lalu geser: gelembung berubah jadi
  lensa kaca yang mengikuti jari (ikon di bawahnya membesar, tepi berkilau
  pelangi tipis), melar sesuai kecepatan geser, getar halus tiap melewati tab,
  lalu menempel ke tab terdekat saat jari diangkat. Tekan lama tanpa geser
  tetap membuat item baru di tab itu.
- **Blur asli** di Android 12+ (isi layar direkam ke GraphicsLayer lalu
  diburamkan hanya seluas bar). Bisa dimatikan di Pengaturan › Tampilan ›
  Efek kaca. Android 7–11 memakai warna tembus biasa.
- **Tema gelap baru:** latar hitam kebiruan lembut, kartu abu gelap dengan
  sudut lebih bulat (16dp). Tema terang tetap.
- **Buka e-wallet** di tab Keuangan: tombol GoPay/Gojek, OVO, DANA,
  ShopeePay/Shopee, LinkAja membuka aplikasinya (launch intent; paketnya
  didaftarkan di `<queries>` manifest). Tekan lama = langsung catat transaksi
  dari dompet itu. Yang belum terpasang tampil redup dan menawarkan Play
  Store. Setelah kembali dari e-wallet (maks 30 menit) muncul kartu
  "Habis buka ...? Catat" bila belum ada transaksi otomatis baru. Saldo
  e-wallet tetap tidak bisa dibaca karena tidak ada API untuk pengguna pribadi.
- Database tidak berubah (tetap versi 4), jadi tidak ada migrasi.

## Catatan versi 1.8

- **Scan struk** (tab Keuangan): `finance/ReceiptScanner.kt` memakai ML Kit
  Text Recognition versi bundled (`com.google.mlkit:text-recognition`), lalu
  `data/ReceiptParser.kt` (diuji) menyusun potongan teks per baris struk
  berdasarkan posisinya, mencari baris TOTAL / TOTAL BELANJA / GRAND TOTAL
  (bukan SUBTOTAL, TUNAI, KEMBALI, DISKON, PPN, jumlah item), membaca nominal
  gaya Indonesia (`Rp 25.000`, `25,000`, `25.000,00`), nama toko (daftar toko
  terkenal atau baris atas struk), tanggal & jam, dan tebakan kategori. Hasil
  dibuka di lembar "Dari Struk" untuk diperiksa; teks yang terbaca ikut tampil.
- **Pencarian global:** `data/GlobalSearch.kt` (diuji) + `ui/GlobalSearchScreen.kt`.
  Semua kata harus cocok, tanpa peduli huruf besar/kecil dan aksen.
- **Simpan cepat:** intent-filter `SEND` (text/*, image/*) dan `SEND_MULTIPLE`
  (image/*) di MainActivity. Foto langsung disalin ke penyimpanan Notara,
  catatan dibuat (`data/ShareIntake.kt`, diuji), lalu dibuka setelah kunci dibuka.
- **Laporan bulanan:** `data/FinanceReport.kt` (diuji) membuat ringkasan,
  per kategori, anggaran, dan daftar transaksi; PDF digambar dengan
  `PdfDocument` (`finance/ReportPdf.kt`), Excel ditulis langsung sebagai
  `.xlsx` (dua lembar) tanpa pustaka tambahan. File disimpan lewat pemilih
  file sistem (ACTION_CREATE_DOCUMENT, requestCode 1010).
- requestCode baru: 1008 kamera struk, 1009 pemilih foto struk, 1010 laporan.
- APK hanya berisi library native ARM (arm64-v8a, armeabi-v7a) agar ukurannya
  tetap wajar setelah model pembaca teks ditambahkan.
- Database tidak berubah (tetap versi 4), jadi tidak ada migrasi.

## Catatan versi 1.9

Pemeriksaan menyeluruh kode 1.4–1.8 (yang dibuat cepat dan belum diuji di HP),
lalu tiga fitur baru.

**Perbaikan dari pemeriksaan (crash, data hilang, lambat):**
- Catatan disimpan otomatis 2 detik setelah berhenti mengetik dan saat aplikasi
  masuk latar; dulu tulisan bisa hilang bila HP menutup Notara dari latar.
- Setelah "Selesai", isi catatan tidak lagi sempat kembali ke versi lama.
- Membuka catatan lain saat halaman catatan masih menutup tidak lagi menampilkan
  catatan sebelumnya. Catatan sangat panjang tidak lagi membuat crash saat ke latar.
- Crash di bar format (judul/daftar/kutipan) saat kursor di awal baris diperbaiki.
- Pemilih jam: mengubah menit setelah jam tidak lagi mengembalikan jam ke nilai awal
  (berlaku di pengingat, acara, transaksi, transaksi rutin).
- Penampil foto tidak lagi menampilkan foto yang salah saat berpindah/menghapus.
- Saat kunci otomatis aktif, lembar/dialog/penampil foto yang terbuka tidak lagi
  tetap terlihat di atas layar kunci; tombol Kembali di layar kunci tidak lagi
  menutup catatan di belakangnya.
- Kolom nominal: angka ke-14 tidak lagi mengosongkan kolom, dan "25.000,00" yang
  ditempel dibaca Rp25.000 (dulu Rp2.500.000).
- Membuang transaksi otomatis dengan geser kini minta konfirmasi.
- Transaksi rutin: ketuk "Catat" dua kali tidak lagi mencatat dua kali; "Catat
  sekarang"/"Lewati" dinonaktifkan selama ada perubahan yang belum disimpan.
- Lembar transaksi yang sedang diisi bertahan saat layar diputar atau Notara
  ditutup sistem saat kamu membuka e-wallet.
- Backup: export, backup otomatis, dan import tidak lagi bisa membuat HP kehabisan
  memori (ditulis bertahap, `largeHeap`, batas 200 MB saat import); export menimpa
  file lama dengan benar; import tidak bisa berjalan dua kali bersamaan, tidak
  terputus saat layar diputar, dan alarm pengingat selalu dipasang ulang.
- Simpan/hapus tidak ikut batal saat layar ditutup cepat.
- Android 13+: alarm pengingat tepat waktu tanpa izin manual (`USE_EXACT_ALARM`);
  alarm dipasang ulang saat izin alarm diberikan dan pada "quick boot" sebagian HP.
- Layar laporan crash berjalan di proses terpisah agar selalu sempat tampil; log
  diagnostik aman ditulis dari beberapa thread.
- Lebih ringan: hitungan tab Keuangan, pratinjau catatan, agenda kalender, dan
  format tanggal tidak lagi diulang di setiap frame; kunci Keystore dibaca di latar;
  izin notifikasi diminta sekali per sesi.

**Teknis:**
- Database versi 5: `MIGRATION_4_5` hanya menambah tabel `savings_goals`,
  `savings_deposits`, `debts`, `debt_payments` (data 1.8 utuh). Dicek
  `MigrationSchemaTest` terhadap schema 5.json di CI.
- Pengingat setoran/jatuh tempo memakai tabel pengingat yang sama (kolom
  `reminderId`, dikelola otomatis oleh `NotaraRepository`).
- Backup format 5: + `savingsGoals`, `savingsDeposits`, `debts`, `debtPayments`.
  Backup lama tetap bisa diimport dan tidak menghapus data baru ini.
- Logika murni baru: `data/GoalMath.kt` (diuji di `GoalMathTest`).
- Widget: `widget/FinanceWidgets.kt` (`QuickAddWidget`, `FinanceSummaryWidget`).

## Catatan versi 2.0
- Tab baru **Hari ini** (pembuka) dan **Diri**; Pengaturan kini dibuka dari tombol roda gigi.
- **Ketik bebas** dengan pratinjau "Cek dulu" (pembaca kalimat Indonesia di HP, diuji unit test).
- Jurnal + mood + grafik mingguan, kebiasaan + hari beruntun + pengingat.
- Catatan rahasia dengan PIN sendiri, rekaman suara terenkripsi, sinkron ke laptop lewat Wi-Fi.
- Database versi 6 (migrasi 5 -> 6 hanya menambah tabel baru), backup format 6.
  Data 1.9 tetap utuh saat install menimpa; backup lama tetap bisa diimport.
- versionCode 13, versionName 2.0. Nama paket dan kunci tanda tangan tidak berubah.

## Catatan versi 2.1

- Database versi 7 (migrasi 6 -> 7 hanya menambah tabel dan kolom suara
  pengingat), backup format 7. Backup lama tetap bisa diimport.
- Izin baru: **Kamera** (diminta saat pertama menghitung push up) dan layanan
  **Aksesibilitas** "Notara: fokus & pemblokir" (dinyalakan sendiri di
  Pengaturan HP; bisa dimatikan kapan saja). Di Android 13+, APK di luar
  Play Store mungkin perlu "Izinkan setelan terbatas" di Info aplikasi dulu.
- Daftar situs dewasa: bawaan di kode + daftar unduhan saat build
  (StevenBlack/hosts, ekstensi porn sinfonietta) di assets/blocklist.
- Pengaturan pemblokir dan PIN kontrol tidak ikut backup.

## Catatan versi 2.2

- Tidak ada perubahan database (tetap versi 7) dan format backup (tetap 7).
  Pengaturan tampilan keuangan & Mode online disimpan terpisah dan tidak ikut backup.
- Tidak ada izin baru. Izin INTERNET (sejak 2.0) kini juga dipakai Mode online,
  hanya bila dinyalakan: GET ke `api.frankfurter.dev` (kurs ECB) dan
  `cdn.jsdelivr.net` / `currency-api.pages.dev` (kurs + emas/perak). Tanpa data pengguna.
- Logika murni baru: `FinanceMath.breakdown/walletActivity/periodRange`,
  `data/RatesParser.kt` (diuji di `Finance22Test`), penghitung push up baru
  (`PoseFrame`, diuji di `PushupCounterTest`), slot tombol tengah di `GlassMath`.
- versionCode 15, versionName 2.2. Nama paket dan kunci tanda tangan tidak berubah.

## Catatan versi 2.2.1

- Push up kamera: sebagian push up asli di 2.2 tidak terhitung. Penghitung kini menghaluskan
  sudut siku, memakai sudut "atas" milikmu sendiri (bila siku tampak tidak pernah lurus),
  tetap menghitung saat siku tertutup badan di posisi bawah asal bahu jelas turun, dan punya
  tiga tingkat ketelitian (Longgar, Normal, Ketat). Anggukan kepala tetap ditolak.
- Tampilan push up baru: kamera penuh dengan kerangka badan yang terbaca, cincin hitungan,
  pengukur kedalaman, label TURUN/NAIK. Ringkasan tiap sesi (terhitung + alasan ditolak)
  masuk Log diagnostik.
- versionCode 16, versionName 2.2.1. Tanpa perubahan database, backup, atau izin.


## Catatan versi 2.3

- Fitur tambahan jadi saklar di Pengaturan › Fitur tambahan, semuanya mati dari awal:
  Belajar & fokus, Push up pakai kamera, Kurs & emas online, Sinkron ke laptop.
  Mematikan fitur hanya menyembunyikannya; data tetap tersimpan dan ikut backup.
  - Belajar & fokus mati: kartu Belajar di Hari ini, layar Belajar, dan suara timer hilang.
    Tidak bisa dimatikan selama sesi fokus berjalan. Notifikasi tugas sekolah membuka Jadwal.
    Saat pertama dibuka di 2.3, fitur ini otomatis menyala bila ada sesi fokus yang sedang jalan.
  - Push up kamera mati: push up (pemblokir, "lagi kepengen") dihitung sensor jarak saja.
    HP tanpa sensor jarak tetap memakai kamera, supaya kunci selalu bisa dibuka.
  - Kurs & emas online sama dengan "Mode online" 2.2; nilai lamamu dipertahankan.
  - Sinkron laptop mati: server di HP dihentikan dan menunya hilang.
- Menu bawah tinggal 4 tab (Hari ini, Catatan, Jadwal, Keuangan) + tombol + tengah.
  Jadwal berisi Pengingat dan Kalender (ganti lewat judul besar). Diri (jurnal, kebiasaan,
  jaga diri) dibuka dari ikon profil di Hari ini.
- Pengaturan diurutkan ulang: Keamanan & privasi, Tampilan, Notifikasi & suara, Keuangan,
  Fitur tambahan, Data. Judul seksi di semua layar memakai huruf biasa.
- Catatan lebih lega: kotak ringkasan di atas daftar dibuang (isinya sudah ada di chip).
- Gambar layar otomatis di CI (Robolectric + Roborazzi, src/testDebug) untuk memeriksa tampilan.
- versionCode 17, versionName 2.3. Tanpa perubahan database, backup, atau izin.

## Catatan versi 2.4

- Pengingat lebih andal:
  - "Pengingat super andal" (bawaan nyala, Pengaturan › Notifikasi & suara): pengingat dijadwalkan
    seperti alarm jam (setAlarmClock), jenis alarm yang paling tahan Doze/penghemat baterai.
  - Alarm dipasang ulang setiap aplikasi dibuka (selain setelah restart/update dan tiap 6 jam).
  - Pengingat yang terlewat (HP mati, alarm dibuang sistem) muncul sebagai notifikasi "Terlewat"
    lalu dimajukan ke jadwal berikutnya; dulu hilang diam-diam.
  - Kegagalan saat berbunyi tidak lagi ditelan: notifikasi tetap muncul dari judul cadangan,
    suara sendiri yang rusak diganti suara bawaan, dan semuanya tercatat di log.
  - Pengaturan › Cek pengingat: izin notifikasi, alarm tepat, optimasi baterai, layar penuh,
    saran khusus merek HP, tombol Tes pengingat / Tes alarm (1 menit), dan riwayat bunyi.
- Mode alarm per pengingat ("Bunyi seperti alarm" di detail pengingat): layar penuh di atas
  layar kunci, nada alarm diulang sampai Matikan/Tunda (berhenti sendiri setelah 10 menit).
  Izin baru: USE_FULL_SCREEN_INTENT. Database versi 8 (kolom `alarm`, migrasi 7 -> 8), backup format 8.
- Tanaman di Jaga diri: tumbuh tiap hari bersih, disiram tiap "Lagi kepengen" yang ditahan,
  layu (tidak mati) saat kambuh lalu pulih, mekar penuh di 60 poin lalu masuk kebun.
  Dihitung dari catatan hari bersih yang sudah ada (tanpa tabel baru). Gambar buatan sendiri.
- Pemblokir lebih ketat: pelesetan (b0kep, p.o.r.n, pooorn), kueri di alamat, kolom cari di
  aplikasi apa pun, isi layar browser/halaman web di aplikasi lain/aplikasi sosial (bisa
  dimatikan saat pemblokir mati), aplikasi dewasa dari nama paket/namanya, daftar domain besar
  (gabungan beberapa daftar publik, disimpan sebagai hash 64-bit), alasan blokir di layar
  blokir, riwayat blokir, "Cek situs atau kata", dan saran DNS pribadi CleanBrowsing.
- Sinkron laptop terenkripsi ujung ke ujung: X25519 + HKDF-SHA256 + ChaCha20-Poly1305, dibuat
  sendiri di HP (SyncCrypto.java) dan di halaman laptop (assets/sync, karena crypto.subtle
  tidak tersedia di http alamat lokal). Kode 6 angka tidak dikirim; laptop mengirim bukti HMAC.
  Halaman laptop lama (2.3) perlu dimuat ulang.
- versionCode 18, versionName 2.4.

## Catatan versi 2.5

- Tanaman Jaga diri digambar ulang (desain asli Notara, Canvas tanpa aset luar):
  - Daun bergradasi dengan tulang daun, batang meruncing yang melengkung tertiup angin,
    bunga berlapis yang mekar perlahan, pot keramik berkilau dengan warna sendiri per jenis.
  - Pemandangan di belakang pot mengikuti jam HP: pagi, siang (awan berarak), senja, malam
    (bulan sabit, bintang berkelip, kunang-kunang).
  - Disiram = gembor datang dan menuang air ke tanah (dengan cipratan); naik tahap = kilau dan
    tanaman membesar sebentar; diketuk = bergoyang seperti per. Kelopak jatuh pelan saat berbunga.
  - Kartu Tanamanku baru: nama di atas pemandangan, titik tahap tumbuh, bar poin yang mengisi,
    angka hari/disiram/poin, kebun dengan kartu bergradasi.
- Animasi di seluruh aplikasi (ui/Anim.kt):
  - Kartu dan baris masuk bergiliran setiap layar atau lembar dibuka.
  - Pindah tab bergeser searah urutan tab; saat catatan/Diri/Pengaturan dibuka, layar di
    belakangnya bergeser sedikit dan meredup.
  - Angka berhitung naik: saldo, masuk/keluar, saldo bulan ini, jumlah pengingat, hari bersih.
  - Centang (pengingat, kebiasaan) memunculkan ledakan kecil; saklar melebar saat ditekan;
    mood terpilih memantul; kartu dompet membuka seperti kipas dan miring saat digeser.
  - Hari bersih jadi cincin menuju target berikutnya; latihan napas jadi bunga yang mekar-menguncup.
  - Ikon sapaan Hari ini mengikuti jam (matahari berputar pelan, senja, bulan).
- Rapi: ringkasan Hari ini jadi chip (acara, pengingat, kebiasaan), angka daftar blokir diringkas
  ("1,15 jt bawaan"), keterangan Tanamanku muncul di dalam kartu.
- Semua animasi berulang dan animasi masuk mati bila "Hapus animasi" / skala animasi 0 di HP.
- Database, izin, dan format backup sama dengan 2.4.

## Catatan versi 2.6

Perbaikan saja, tanpa fitur baru.

- Pengingat bulanan tanggal 29, 30, 31 (dan tahunan 29 Februari) tidak lagi bergeser permanen
  setelah bulan pendek: bunyi di hari terakhir bulan itu, lalu kembali ke tanggal semula.
  Tiap pengingat berulang menyimpan titik awalnya (kolom `anchorAt`, database versi 9, migrasi
  8 -> 9; ikut di backup). Tunda dan nyalakan-lagi juga tidak menggeser jadwal berikutnya.
  Pengingat yang sudah telanjur bergeser di versi lama tidak ditebak; tanggalnya perlu diatur
  ulang sekali (kecuali pengingat setoran tabungan, tanggal aslinya diambil dari targetnya).
- Backup: Hari ini mengajak menyiapkan backup sampai benar-benar jalan (atau saat gagal), dengan
  panduan satu lembar: folder, kata sandi buatan sendiri, jadwal, lalu backup pertama langsung
  dibuat. "Nanti" menyembunyikan ajakan 3 hari.
- Tanaman lebih hemat: gerak maksimal ~30 gambar per detik, berhenti saat tergulir keluar layar
  atau Notara tidak di depan, langit dan pot tidak digambar ulang, bentuk daun dan kelopak dipakai ulang.
- Hari ini lebih tenang: chip ringkasan jadi angka di judul bagian, kebiasaan satu baris, daftar
  panjang dan acara yang sudah selesai dilipat, mood yang sudah dipilih satu baris, tagihan
  menyatu dengan keuangan, ikon sapaan diam. Isi memudar di belakang menu bawah.
- versionCode 20, versionName 2.6. Izin sama dengan 2.5.

## Catatan versi 2.7

Tampilan saja, tanpa fitur baru. Database, izin, format backup, dan pengaturan sama dengan 2.6.

- Judul atas dan latar menu bawah padat: isi yang digulir tidak lagi tembus di belakangnya.
- Keuangan cukup satu tombol tambah: + di menu bawah. Bila itu dimatikan di Pengaturan, + muncul di
  kanan atas Keuangan. Tombol Catat di kartu saldo dibuang.
- Pengaturan dan Jaga diri lebih ringkas: penjelasan dilipat di tombol (i) tiap kelompok, peringatan
  penting tetap tampil. Rincian pemblokir (daftar, cara membuka kunci, DNS) ada di "Atur pemblokir".
- Tanamanku: tahap tumbuh dan poin jadi satu batang yang menumbuhkan daun (`GrowthStem`).
- Ciri khas (`ui/Botanical.kt`): tiap bagian punya tanamannya sendiri di judul besar, ikon baris dan
  tombol + berbentuk daun, palet kehijauan di tema gelap dan terang. Pilihan warna aksen tetap
  berlaku, nadanya disesuaikan. Gambar di judul diam, jadi tidak menambah beban baterai.
- versionCode 21, versionName 2.7.

## Catatan versi 2.8

- Editor baru: satu halaman untuk membaca dan menulis. Yang disunting teks polos + gaya
  (`data/RichText.kt`), yang disimpan tetap markdown seperti sebelumnya, jadi catatan lama, backup,
  dan sinkron laptop tetap cocok. Simbol yang memang diketik sebagai huruf (mis. 2*3*4) dilindungi
  huruf tak terlihat U+2060 hanya bila perlu. Membuka catatan tanpa menyunting tidak mengubah isinya.
  Tampilannya EditText asli (`ui/RichEditText.kt`) supaya papan ketik dan stiker Gboard bekerja penuh.
  Mengetik "- ", "[] ", "# ", "> " di awal baris juga langsung jadi. Catatan rahasia ikut memakainya.
- Urungkan & ulangi untuk ketikan, format, coretan, dan stiker (`data/EditHistory.kt`).
- Coretan & letak stiker (`data/Ink.kt`, `ui/InkUi.kt`) ditambatkan ke baris catatan. Satu jari
  mencoret, dua jari menggulir; kalau pernah pakai stylus, jari hanya menggulir.
- Stiker (`media/StickerStore.kt`) disimpan terenkripsi seperti foto. Folder WhatsApp dipilih sendiri
  lewat pemilih folder Android (izin baca folder itu saja). GIF tidak didukung.
- Tempat sampah 30 hari untuk catatan (juga yang dihapus dari laptop atau dikosongkan) dan sampah
  terpisah di dalam brankas rahasia.
- Database versi 10 (kolom `deletedAt`, tabel `note_ink` dan `stickers`), migrasi 9 -> 10. Format
  backup 9: + trash, inks, stickers. Backup lama tetap bisa diimport dan tidak menghapus isi sampah,
  coretan, atau stiker yang ada di HP.
- Halaman laptop menampilkan isi catatan apa adanya (markdown); coretan & stiker hanya tampil di HP.
- Catatan yang hanya berisi rekaman suara tidak lagi terhapus sendiri saat ditutup.
- versionCode 22, versionName 2.8. Izin sama dengan 2.7.

## Catatan versi 2.9

- Tampilan dirancang ulang seluruhnya (lihat Tampilan). Semua warna, ukuran, jarak, sudut, dan gerak ada di
  `ui/kit/Tokens.kt`. Tanaman digambar ulang (`ui/PlantArt.kt`) dan hanya bergerak saat terlihat. Ikon,
  layar pembuka, dan widget ikut berganti.
- `MainActivity`, `NoteScreen`, `FinanceScreen`, `SettingsScreen`, `InkUi`, dan `IosKit` dipecah per tanggung jawab.
- Editor: satu catatan yang dibuka adalah satu `NoteSession`. Simpan otomatis paling lama 5 detik setelah
  ketikan pertama walau terus mengetik, dan langsung saat aplikasi ditinggal. Sesuatu baru dianggap tersimpan
  setelah database menerimanya. Bila isinya juga berubah dari laptop, keduanya disatukan
  (`data/NoteMerge.kt`); yang benar-benar bentrok disimpan sebagai catatan "(versi laptop)".
- Coretan tetap menempel di tulisan saat layar diputar atau ukuran huruf berubah (`data/PageSpec.kt`).
  Coretan dari 2.8 tetap memakai ukuran huruf 2.8 supaya letaknya tidak bergeser.
  Pilihan input: otomatis, hanya stylus, atau jari dan stylus. Telapak tangan tidak lagi mengunci stylus.
- Backup ditulis dan dibaca mengalir (`backup/`), jadi ukurannya tidak dibatasi memori HP. Isi .ntbak baru:
  ZIP di dalam potongan AES-256-GCM. Semua format lama (JSON 1.0 sampai .ntbak 2.8) tetap bisa dipulihkan,
  tetapi .ntbak dari 2.9 tidak bisa dibuka Notara 2.8 atau yang lebih lama.
- Database tetap versi 10, jadi tidak ada migrasi. Izin sama dengan 2.8.
- versionCode 23, versionName 2.9.

## Catatan versi 3.0

- Daftar fitur, bug yang diperbaiki, dan yang belum selesai ada di `CHANGELOG.md`.
- Database versi 11. `MIGRATION_10_11` hanya menambah tabel (`note_meta`, `note_versions`, `note_links`,
  `note_templates`, `flashcards`, `pdf_docs`, `pdf_ink`, `photo_texts`, dan `personal`). Tabel lama tidak disentuh.
- Isi catatan tetap markdown. Huruf, ukuran, dan warna per potongan teks disimpan terpisah
  (`data/NoteFormat.kt`), dan gambar, tabel, serta rumus adalah benda di halaman (`data/InkObject.kt`),
  jadi catatan lama tidak perlu diubah.
- Saran pintar (`data/Smart.kt`) berupa aturan biasa yang dihitung di HP. Isi catatan dan brankas tidak dibaca.
- PDF digambar per halaman dengan `PdfRenderer` bawaan Android (`media/PageSource.kt`), hanya di sekitar layar.
- Satu izin baru: status jaringan, untuk pilihan backup Drive lewat Wi-Fi saja. Layanan statistik ML Kit
  tetap dibuang dari manifest.
- Tes baru: `.github/workflows/emulator.yml` memasang APK rilis di emulator Android 14, menimpa 2.9.
- versionCode 24, versionName 3.0.

## Catatan versi 3.1

- Daftar fitur, bug yang diperbaiki, dan yang belum selesai ada di `CHANGELOG.md`.
- Database versi 12. `MIGRATION_11_12` menambah `journal_pages`, `mood_logs`, `journal_media`, dan `future_letters`, lalu
  `data/JournalMove.kt` memindahkan isi `journal_entries` dan mencocokkannya sebelum tabel lama dikosongkan.
- Semua urusan jurnal lewat `data/Diary.kt`. Kalimat tanggapan di `data/JournalVoice.kt`, panduan di `data/JournalGuide.kt`,
  hitungan pola di `data/JournalStats.kt`, kenangan dan surat di `data/JournalRecall.kt`. Semuanya aturan biasa tanpa internet.
- Pemandangan (`ui/scene/Landscape.kt`) dan wajah (`ui/scene/FaceArt.kt`) digambar dari bentuk vektor, tanpa berkas gambar.
- Backup versi 12 menambah bagian jurnal (`data/Backup31.kt`). Backup lama tetap bisa dipulihkan.
- Tidak ada izin baru. versionCode 25, versionName 3.1.

## Catatan versi 3.2

- Daftar fitur, bug yang diperbaiki, dan yang belum selesai ada di `CHANGELOG.md`.
- Database versi 13. `MIGRATION_12_13` hanya menambah tabel `grades`, `grade_plans`, `exams`, dan `exam_topics`. Materi ujian
  adalah tugas sekolah biasa, jadi ikut Tugas, Hari ini, dan pengingatnya. Semua urusannya lewat `data/SchoolDesk.kt`.
- Push up dibuang seluruhnya: kode, model pose ML Kit, CameraX, dan izin Kamera. Pengaturan `PUSHUP` lama dibaca sebagai
  meditasi (`UnlockWay`), dan riwayat fokus yang berakhir dengan push up tetap terbaca.
- Membuka database: berkasnya tidak diubah. Kunci jadinya (`data/RawKeyMath.kt`) dihitung sekali di latar, dicoba membuka
  berkasnya, lalu disimpan terbungkus kunci Keystore yang sama. Setiap kali dibuka dicoba lagi dalam mode baca saja, dan kalau
  tidak cocok dibuang lalu memakai cara lama. Alurnya di `data/DatabaseEncryption.kt`.
- Foto papan: `data/BoardMath.kt` (mencari tepi, meratakan cahaya) tanpa pustaka tambahan.
- Suara: `speech/`. Curhatan sengaja tidak punya pilihan "selalu boleh" untuk pengenal lewat internet.
- Backup versi 13 menambah nilai dan ujian (`data/Backup32.kt`). Backup lama tetap bisa dipulihkan.
- Izin Kamera dihapus, tidak ada izin baru. versionCode 26, versionName 3.2.
