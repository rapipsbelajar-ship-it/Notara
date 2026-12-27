# Notara 3.3

versionCode 27, versionName 3.3. Yang berubah hanya tampilan dan gerak. Database tetap skema 13, format backup sama dengan 3.2, dan
tidak ada izin atau pustaka baru. applicationId, kunci tanda tangan, dan Client ID Google sama, jadi APK-nya dipasang menimpa 3.2
tanpa menghapus apa pun.

## Yang baru

### Gaya Cahaya, sekarang bawaan
- Semua halaman hampir hitam dengan cahaya biru ke ungu yang bergerak pelan di bagian atas, judul dan nominal memakai huruf lebar, dan
  menu bawahnya kaca dengan lingkaran yang menyala di tab yang aktif.
- Lima warna cahaya: ungu, biru, toska, magenta, dan jingga. Dipilih di Pengaturan, Tampilan.
- Tampilan sampai 3.2 tetap ada dengan nama **Daun**, di halaman yang sama. Tema terang, gelap, dan warna aksennya tidak berubah.
- Halaman tulis catatan dan curhatan sengaja tenang: tanpa cahaya, dan hurufnya sama seperti dulu supaya coretan lama tidak bergeser.
- Widget di layar utama ikut gaya yang dipilih.

### Keuangan
- Saldonya besar, dan tiap angkanya bergulir ke tempatnya.
- Dompet jadi kartu bertumpuk. Ketuk kartu di belakang untuk membawanya ke depan, ketuk kartu depan untuk membaliknya dan melihat
  masuk, keluar, dan transaksi terakhirnya bulan ini. Digeser ke samping juga bisa. Pantulan cahayanya ikut miringnya HP.
- Menekan ikon mata membekukan semua kartu. Nominalnya hilang dari layar, dari balik kartu, dan dari pembaca layar. Untung atau
  ruginya juga tidak kelihatan dari warna atau tandanya.
- Catat, Pindah, Scan struk, dan Riwayat jadi empat tombol bulat di bawah kartu, dan berlaku untuk kartu yang sedang di depan.

### Pembuka
- Saat dibuka dari ikonnya, cincin cahaya tergambar, daun Notara mekar di dalamnya, lalu cincinnya melebar dan membuka halaman.
- Jalannya bersamaan dengan membaca data, dan sentuhan di mana pun langsung melewatinya. Tidak diputar kalau animasi HP dimatikan, kalau
  Notara baru saja ditutup, atau kalau dibuka dari notifikasi, widget, atau menu Bagikan.
- Dengan kunci aplikasi, yang dibuka cincin itu layar kunci. Isi Notara belum disusun sama sekali sebelum PIN-nya benar.

### Hemat baterai
- Cahayanya digambar paling banyak 30 kali per detik, dan diam kalau layar 20 detik tidak disentuh, tertutup halaman lain, HP sedang
  hemat baterai, atau animasi HP dimatikan. Bisa juga dimatikan sendiri lewat **Cahaya bergerak**.
- Cahaya di latar digambar seperempat ukuran lalu dibesarkan, dan bahan kartu dompet disimpan sebagai gambar selama tidak berubah.
  Jadi waktu latarnya bergerak, yang dihitung ulang hanya sedikit.
- Pemandangan di halaman Jurnal tetap bergerak hanya saat terlihat, sama seperti di 3.1 dan 3.2.

## Cara mengujinya
- 382 tes hitungan dan aturan, dan empat belas kelompok tes layar di `app/src/testDebug`. Yang baru: kontras tulisan di kelima warna
  cahaya, urutan dan sisi belakang kartu, angka yang bergulir, es yang menutup kartu, dan pembuka dengan dan tanpa kunci aplikasi.
- Tes kartu memastikan nominal yang disembunyikan tidak tersisa di layar, di balik kartu, atau di pembaca layar.
- Gaya Daun dibandingkan titik demi titik dengan gambar layar 3.2 di semua kelompok. Bedanya hanya jam, kalimat yang memang diacak,
  dan tempat yang bertambah pilihan gaya.
- APK rilisnya dicoba di emulator Android 14: dipasang menimpa 3.2 yang berisi catatan, curhatan, dan pengaturan lama.
- Kartu dompetnya dicoba di emulator dengan dua cara menggambar: tiga transaksi dicatat, lalu kartunya diangkat, dibalik, dibekukan,
  dan dicairkan lagi.
- Lama membuka diukur di emulator yang sama, tiga kali di mesin yang berbeda. Layar pertamanya sama cepat, sekitar 1,5 detik di 3.2
  dan 3.3. Sampai isinya lengkap, 3.2 butuh 4,47 sampai 4,95 detik dan 3.3 4,23 sampai 5,20 detik, sudah termasuk pembukanya. Dengan
  animasi HP mati 3.3 lebih lambat 0,5 sampai 1,1 detik (2,83 sampai 3,33 menjadi 3,35 sampai 4,29). Emulator itu menggambar tanpa GPU,
  jadi latar bercahayanya kemungkinan paling berat di sana.
- Gambar layarnya diperiksa satu per satu: HP kecil, huruf besar, HP miring, tablet, dan halaman kosong.

## Yang perlu diketahui
- Setelah memasang 3.3, tampilannya langsung gaya Cahaya. Pilihan lama kembali lewat Pengaturan, Tampilan, **Daun**.
- Gaya Cahaya selalu gelap. Yang butuh tampilan terang memakai gaya Daun.
- Cahaya yang paling halus butuh Android 13 ke atas. Di bawahnya memakai gradasi biasa dengan gerak yang sama.
- Kalau HP disetel tanpa animasi, tidak ada pembuka, tidak ada yang bergulir, dan kartunya langsung berganti.

---

# Notara 3.2

versionCode 26, versionName 3.2. Database naik dari skema 12 ke 13 dengan migrasi yang hanya menambah empat tabel baru untuk nilai
dan ujian. Tidak ada tabel, kolom, atau baris lama yang diubah. applicationId, kunci tanda tangan, dan Client ID Google sama dengan
3.1, jadi APK-nya dipasang menimpa 3.1 tanpa menghapus apa pun. Izin Kamera dihapus, dan tidak ada izin baru.

## Yang baru

### Push up diganti meditasi
- Semua push up dibuang, baik yang memakai kamera maupun sensor jarak. Gantinya meditasi di semua tempat push up dulu dipakai:
  mematikan pemblokir, berhenti lebih cepat dari fokus ketat, dan "Lagi kepengen".
- Enam helai daun membuka saat menarik napas dan menguncup saat membuangnya. Garis di luarnya menunjukkan sisa waktu.
- Bawaannya 5 menit, bisa diatur dari 2 sampai 30 menit. Untuk membuka kunci, keluar dari layarnya atau memakai layar belah berarti
  mulai lagi dari awal.
- Setelah selesai, pemblokir tidak mati sendiri. Kamu yang memilih: biarkan menyala atau matikan.
- PIN kontrol tetap bisa dipakai. Pengaturan push up lama otomatis jadi meditasi, dan riwayatnya tetap terbaca.

### Huruf di catatan dan curhatan
- Mengetuk huruf hanya mencobanya di tulisanmu. Baru dipakai setelah **Terapkan** ditekan, dan **Batal** mengembalikannya.
- Kamu memilih untuk apa: teks yang diblok, seluruh catatan, atau ketikan berikutnya. Tanpa teks yang diblok, pilihannya langsung
  seluruh catatan, jadi perubahannya selalu terlihat.
- Sesudahnya ada tanda, misalnya "Lora dipakai di seluruh catatan".

### Belajar
- **Nilai per mapel.** Catat nilai dari skala berapa pun, dengan bobot per jenis kalau gurumu memakainya. Notara menghitung
  rata-ratanya dan nilai yang kamu butuhkan supaya target tercapai, dan kamu bisa mencoba-coba nilai berikutnya dengan penggeser.
- **Rencana ujian.** Tempel materinya, satu per baris. Notara membaginya ke hari belajar yang kamu pilih, menyisakan satu hari untuk
  mengulang, mengingatkan, dan menghitung mundur. Acaranya masuk Jadwal, materinya masuk Tugas dan Hari ini, dan dari halaman ujian
  bisa langsung mulai fokus atau mengulang kartu hafalan mapelnya. Yang tertinggal bisa dibagi ulang.
- **Foto papan tulis.** Notara mencari tepi papannya, meluruskan foto yang miring, dan membuang bayangannya. Hasilnya masuk ke catatan
  mapel yang sedang berlangsung. Semuanya di HP, tanpa internet dan tanpa pustaka tambahan.

### Lebih cepat dijangkau
- Tahan ikon Notara di layar utama untuk langsung ke curhatan, catatan baru, atau pengeluaran. Kunci aplikasi tetap berlaku.
- **Ngomong jadi tulisan** di catatan dan curhatan, bahasa Indonesia atau Inggris. "Tanda titik", "tanda koma", dan "baris baru"
  dituliskan sebagai tandanya.
- Pengenal suara yang bekerja di dalam HP dipakai lebih dulu. Kalau HP-mu hanya punya yang lewat internet, Notara menjelaskannya dan
  minta izin dulu. Untuk curhatan ditanya setiap kali, dan selalu ada pilihan merekam suara saja.

### Ukuran dan kecepatan
- Tempat yang dipakai aplikasinya turun dari sekitar 81 MB jadi sekitar 44 MB di HP arm64, dan unduhannya dari 45,3 MB jadi 28,5 MB.
  Yang dibuang adalah pembaca pose kamera untuk push up. Lima alat baru tidak menambah pustaka apa pun.
- Isi halaman lebih cepat lengkap saat Notara dibuka. Dulu kunci databasenya dihitung ulang untuk tiap sambungan, sekarang cukup
  sekali seumur berkas. Di emulator, Hari ini lengkap dalam 3,7 detik, tadinya 7,3 detik (nilai tengah dari lima kali buka). Baru
  terasa mulai pembukaan kedua atau ketiga sesudah memasang.

## Bug yang diperbaiki
- Tombol **Kamera** di catatan tidak membuka apa pun kalau izin kamera belum diberikan. Penyebabnya izin kamera milik push up, dan
  sekarang izinnya sudah tidak ada. Foto struk memakai cara yang sama, jadi ikut dibetulkan.
- Kalau "Ganti gambar" dibatalkan, foto berikutnya yang disisipkan ternyata menggantikan gambar lama itu.
- Di HP kecil atau dengan huruf besar, nama baris tanggal dan jam terpotong jadi satu dua huruf.

## Cara mengujinya
- 377 tes hitungan dan aturan, dan tiga belas kelompok tes layar di `app/src/testDebug`. Yang baru: nilai dan ujian dari kosong
  sampai terisi, meditasi yang ditinggal di tengah, foto papan yang miring, dan ngomong dengan pengenal suara tiruan.
- APK rilisnya dicoba di emulator Android 14: dipasang menimpa 3.1 yang berisi catatan, curhatan, dan pemblokir dengan push up.
- Database: prosesnya dimatikan sembilan kali di saat yang berbeda selama pembukaan pertama, tiga kali saat kunci cepatnya dihitung,
  lalu dicoba dengan kunci cepat yang rusak, kunci milik database lain, dan kunci utama yang salah. Datanya selalu utuh.
- Gambar layarnya diperiksa satu per satu di tema terang dan gelap, HP kecil, dan huruf besar.

## Yang perlu diketahui
- Buat file backup dari 3.1 dulu sebelum memasang, karena cara membuka database berubah. Berkas databasenya sendiri tidak diubah.
- Pembukaan pertama sesudah memasang masih selambat 3.1. Kunci cepatnya dihitung di latar beberapa detik kemudian, jadi baru terasa
  mulai pembukaan berikutnya.
- File backup dari 3.2 hanya bisa dipulihkan di Notara 3.2 atau yang lebih baru. Backup dari versi lama tetap bisa dipulihkan di 3.2.
- Nilai, ujian, dan foto papan ada di Belajar. Kalau belum kelihatan di Hari ini, nyalakan di Pengaturan, Fitur tambahan, Belajar dan
  fokus.
- Pengenal suara Android berhenti tiap kalimat lalu dinyalakan lagi. Di sebagian HP ada bunyi pendek setiap kali itu terjadi.
- Judul catatan memakai huruf judulnya sendiri, jadi tidak ikut berubah saat huruf seluruh catatan diganti.

---

# Notara 3.1

versionCode 25, versionName 3.1. Database naik dari skema 11 ke 12. Tabel jurnal yang baru ditambahkan, lalu jurnal lama
dipindah ke sana di dalam satu transaksi: kalau satu hari saja tidak sampai, semuanya dibatalkan dan data lama tetap
seperti semula. Tabel lain tidak disentuh. applicationId, kunci tanda tangan, Client ID Google, dan izin sama dengan 3.0,
jadi APK-nya dipasang menimpa 3.0 tanpa menghapus apa pun.

## Yang baru

### Menulis curhatan
- Di Diri, bagian Jurnal, tombol **+** langsung membuka halaman menulis layar penuh. Bukan menu, bukan editor catatan.
- Judul boleh kosong, tulisan bebas, suasana hati, dua belas emosi (boleh beberapa), tanggal dan jam, penyebab, foto, rekaman suara,
  pilihan huruf, format ringan, dan kertas polos sampai bergaris.
- Tersimpan sendiri sesaat setelah berhenti mengetik dan paling lama lima detik sekali, dengan tanda "Tersimpan". Urungkan, ulangi,
  dan mode fokus ada di halaman yang sama.
- Sehari boleh berkali-kali. Tiap curhatan punya jam, suasana hati, dan isinya sendiri.
- Setelah Selesai ada tiga pilihan yang semuanya boleh dilewati: simpan saja, refleksi diri (tiga pertanyaan), atau pesan untuk diri
  sendiri.
- Sepuluh panduan menulis, dari curhat bebas sampai evaluasi mingguan. Pertanyaannya muncul satu per satu.
- Tombol + ikut bagian yang terbuka: Jurnal menulis curhatan, Kebiasaan menambah kebiasaan, Jaga diri menambah target atau aturan.

### Halaman Jurnal
- Pemandangan botani yang digambar sendiri dan berubah mengikuti suasana hati dan jam: hujan ringan dengan jendela menyala, kabut,
  perbukitan, padang pagi, sampai bunga mekar dengan kupu-kupu. Geraknya berhenti saat tidak terlihat dan saat animasi HP dimatikan.
- Lima wajah suasana hati baru: Sedih, Kurang baik, Biasa, Baik, Bahagia. Ekspresinya berubah perlahan saat dipilih, dan boleh
  diganti kapan saja. Semua perubahan dalam sehari tercatat.
- Tanggapan singkat memakai nama panggilanmu, disusun di HP dari aturan biasa. Isi curhatan tidak pernah dibaca untuk ini.
- Lima belas penyebab dan kategori buatan sendiri, tidak pernah wajib.

### Melihat ke belakang
- Riwayat dengan pencarian dan saringan (suasana hati, kategori, waktu, favorit), tampilan linimasa atau kalender, ubah, hapus, dan
  kembalikan selama 30 hari.
- "Rata-ratanya buruk" sudah tidak ada. Gantinya kalimat netral seperti "Kamu sudah mencatat perasaanmu 1 dari 7 hari minggu ini."
- Perjalanan emosi untuk 7 hari, 30 hari, 3 bulan, dan 1 tahun: grafik, sebaran suasana hati, emosi, dan kategori, seberapa sering
  menulis, perbandingan, dan hari yang berkesan. Pola baru tampil setelah datanya cukup, dan hari kosong tidak dihitung buruk.
- Kenangan seminggu, sebulan, dan setahun lalu, serta dari favorit. Hari yang berat tidak muncul sendiri kecuali diizinkan.
- Surat untuk diri sendiri yang tersegel sampai tanggalnya. Notifikasinya tidak menyebut judul atau isinya.

### Tanaman
- Menulis jurnal menyiram tanaman sekali sehari. Suasana hati tidak dihitung, dan hari tanpa jurnal tidak mengurangi apa pun.

### Privasi
- Halaman baru di Pengaturan, Jurnal: kunci seluruh jurnal, sembunyikan di daftar aplikasi terakhir, ikut dicari atau tidak, ikut backup
  atau tidak, kenangan, dan hapus semua jurnal dengan mengetik kata pengaman.
- Tiap curhatan juga bisa dikunci sendiri. Yang terkunci tidak menampilkan judul, isi, foto, maupun suasana hatinya di mana pun.
- Backup memuat curhatan, suasana hati, surat, foto, dan rekamannya. Kalau jurnal tidak disertakan, tidak ada jejaknya di file, dan
  jurnal di HP tidak disentuh saat backup itu dipulihkan.
- Dari laptop, jurnal yang terkunci tidak terlihat.

## Bug lama yang diperbaiki
- Setelah memulihkan backup, pengingat kebiasaan, tugas, tabungan, dan utang bisa jadi dobel dan berbunyi dua kali.
- Kalau Notara dibuka dari notifikasi atau widget lalu ditinggal, menekan ikonnya membuka layar baru, dan halaman yang tadi ditulis
  seperti hilang. Sekarang halaman itu yang tampil.
- Kalau Notara dibuka dari notifikasi lalu ditutup sistem di latar, halaman yang sedang ditulis tergantikan halaman dari notifikasi itu.
- Halaman Diri yang dibiarkan terbuka melewati tengah malam, atau saat jam HP diubah, masih menganggap kemarin sebagai hari ini.
- TalkBack ikut membacakan halaman yang sedang tertutup halaman lain.

## Cara mengujinya
- 349 tes hitungan dan aturan, dan sepuluh kelompok tes layar di `app/src/testDebug`. Yang baru: menulis curhatan sampai prosesnya
  dimatikan, jurnal terkunci, pindahan jurnal lama, dan backup dengan atau tanpa jurnal.
- APK rilisnya dicoba di emulator Android 14 (`.github/workflows/emulator.yml`): dipasang menimpa 3.0 yang sudah berisi jurnal,
  curhatan ditulis lalu prosesnya dimatikan paksa, jurnal dikunci dengan PIN, dan isi jurnal dicari di log dan berkas aplikasi.
- Gambar layarnya diperiksa satu per satu di tema terang dan gelap, HP kecil, dan huruf besar.

## Yang perlu diketahui
- Di Android 12 ke bawah, menyembunyikan jurnal di daftar aplikasi terakhir juga berarti layar jurnalnya tidak bisa difoto. Pilihannya
  bisa dimatikan di Pengaturan, Jurnal.
- File backup dari 3.1 hanya bisa dipulihkan di Notara 3.1 atau yang lebih baru. Backup dari versi lama tetap bisa dipulihkan di 3.1.
- Pilihan "Sembunyikan di aplikasi terakhir" mengosongkan kartu Notara setelah pindah ke layar utama atau aplikasi lain. Kalau
  daftarnya dibuka langsung dari halaman Jurnal, Android masih menampilkan halaman yang sedang terbuka itu.
- Kategori dan emosi dibandingkan sebagai jumlah saja. Notara tidak menyimpulkan apa yang menyebabkan apa.

---

# Notara 3.0

versionCode 24, versionName 3.0. Database naik dari skema 10 ke 11 dengan migrasi yang hanya menambah tabel baru:
tidak ada kolom atau baris lama yang diubah. applicationId dan kunci tanda tangan sama dengan 2.9, jadi APK-nya
dipasang menimpa 2.9 tanpa menghapus apa pun. Backup dari versi lama tetap bisa dipulihkan. Satu izin baru: status
jaringan, untuk pilihan backup Drive lewat Wi-Fi saja.

## Yang baru

### Notifikasi kebiasaan
- Kalimatnya wajar: "Waktunya minum air" dan "Sudah minum air hari ini?", bukan lagi "Kebiasaan: Minum air".
- Tombol **Selesai**, **10 mnt**, dan **30 mnt**. Selesai mencentang kebiasaan, menyiram tanaman, dan menghapus
  notifikasinya tanpa membuka aplikasi. Ditekan berkali-kali pun tercatat sekali.
- Lama tundanya bisa diatur di Pengaturan. Pengingat buatan versi lama ikut memakai kalimat baru.

### Gambar di catatan
- Gambar tampil di halaman, di antara paragraf atau melayang di atas tulisan. Tarik sudutnya, cubit, putar, geser, potong,
  gandakan, ganti, beri keterangan, dan ratakan. Ukuran siap pakai 25, 50, 75, dan 100 persen.
- Coret langsung di atas gambar. Coretannya menempel dan ikut saat gambarnya dipindah, diputar, atau dipotong.
- Berkas fotonya tidak pernah disimpan ulang, jadi tidak ada penurunan kualitas. Semua perubahan bisa diurungkan.
- Ambil teks dari gambar saat diminta, lalu gambarnya ikut ketemu saat dicari.

### Huruf dan editor
- Sepuluh pilihan huruf (Notara, Inter, Poppins, Manrope, Lora, Playfair Display, Nunito, Caveat, JetBrains Mono, Noto
  Naskh Arabic) dan huruf sendiri dari berkas TTF atau OTF. Ukuran 8 sampai 72, ketebalan, jarak, warna, stabilo, dan perataan
  untuk teks terpilih atau seluruh catatan.
- Judul tiga tingkat, garis bawah, daftar bertingkat, tabel, kutipan, blok kode, garis pemisah, tautan web, tautan antar
  catatan, dan rumus LaTeX.
- Cari dan ganti, mode baca, mode fokus, dan bilah alat yang isinya bisa dipilih sendiri.

### Tulisan tangan dan kertas
- Pulpen, pena tinta, pensil, spidol, dan stabilo dengan tebal, kepekatan, warna sendiri, dan alat favorit. Penghapus sebagian atau satu
  goresan utuh.
- Laso untuk memindah, memutar, memperbesar, mewarnai, dan menggandakan coretan. Penggaris, dan bentuk yang dirapikan sendiri.
- Perbesar halaman sampai 4 kali. Dengan stylus, telapak tangan diabaikan.
- Kertas polos, bergaris, kotak, titik, dan Cornell, dengan warna putih, krem, hijau muda, atau gelap.

### Belajar
- **Kartu hafalan** dengan jadwal ulang yang makin jarang (kotak Leitner). Dibuat sendiri, atau dicarikan dari catatan dan PDF: definisi,
  "istilah: penjelasan", tanya jawab, tabel, dan kata yang distabilo. Semuanya kamu periksa dulu sebelum disimpan.
- **PDF**: simpan, baca, stabilo, coret, ambil teksnya, dan bagikan beserta coretannya. Hanya halaman di sekitar layar yang dimuat.
- **Layar belah**: PDF dan catatan berdampingan, atas-bawah atau kiri-kanan.
- Template Cornell, rangkuman, latihan soal, dan jadwal belajar, ditambah template buatan sendiri.
- Catatan bisa dihubungkan ke pelajaran, tugas, dan PDF, dan menunjukkan catatan lain yang menautkannya.

### Mengatur catatan
- Folder di dalam folder, favorit, tampilan daftar atau kotak, urutan menurut perubahan, pembuatan, atau judul, dan saringan
  menurut isi (foto, rekaman, tulisan tangan, checklist, pelajaran, terkunci).
- Riwayat sampai 20 versi per catatan. Kunci satu catatan dengan PIN: isinya tidak ikut ke pencarian, widget, dan laptop.
- Ekspor PDF, Markdown, dan TXT. Widget catatan baru.

### Lebih personal
- Perkenalan singkat yang semuanya boleh dilewati. Pengguna lama hanya ditawari, dan tidak ada pengaturan yang berubah.
- Halaman profil dengan foto atau gambar tanaman, ringkasan pemakaian, dan status backup.
- Sapaan, saran jam pengingat, dan ringkasan mingguan yang dihitung di HP dari datamu sendiri. Tanpa AI dari luar, tanpa internet,
  dan jadwal tidak pernah diubah tanpa persetujuan. Halaman Ingatan menunjukkan semua yang dipakai, dan tiap barisnya bisa
  dikoreksi, dimatikan, atau dihapus.

### Google Drive (pilihan)
- Masuk dengan Google dan backup terenkripsi ke folder tersembunyi di Drive, manual, harian, atau mingguan, dengan beberapa versi.
- Tombolnya baru muncul setelah aplikasinya didaftarkan di Google Cloud. Langkahnya di `docs/GOOGLE.md`.

### Tampilan
- Tulisan keterangan lebih kontras, nama tab lebih besar di layar lebar, dan ajakan backup jadi satu baris kecil.
- Subtab Keuangan "Catatan" menjadi "Transaksi". Grafik bulanan punya garis bantu dan angka bulan terpilih, grafik harian punya garis
  rata-rata.
- Kalender menunjukkan jumlah kegiatan per hari. Tanaman punya bukit, awan, dan bintang.

## Bug dan kekurangan 2.9 yang diperbaiki
- Notifikasi kebiasaan memakai kalimat kaku "Kebiasaan: ...". Pengingat yang dibuat versi lama ikut diperbaiki.
- Foto hanya jadi baris kecil di atas catatan dan tidak bisa diatur. Foto lama sekarang tampil di halamannya sendiri.
- Kalender menunjukkan satu titik walau ada beberapa kegiatan sewarna di hari yang sama.
- Tulisan keterangan dan placeholder terlalu pucat, terutama di mode gelap.
- Gambar yang disimpan di memori tidak dilepas saat HP kehabisan memori.
- Huruf terakhir nama tab "Keuangan" terpotong di HP selebar 360 dp.
- Stiker yang baru diketuk lalu digeser kembali ke tempat lamanya, karena letak barunya tidak tersimpan.

## Cara mengujinya
- 323 tes hitungan dan aturan, dan delapan kelompok tes layar di `app/src/testDebug`.
- APK rilisnya dicoba di emulator Android 14 (`.github/workflows/emulator.yml`): dipasang menimpa 2.9, membaca dan
  mencoret PDF asli, menerima foto dan membaca teksnya, dan menerima notifikasi kebiasaan yang ditekan Selesai.

## Yang perlu diketahui
- Rata kiri-kanan hanya untuk seluruh catatan dan butuh Android 8 ke atas.
- Tulisan belum bisa mengalir di samping gambar; gambar melayang berada di atas tulisan.
- Baca teks dari gambar hanya untuk huruf Latin cetak, bukan tulisan tangan atau Arab.
- PDF yang diekspor bersama coretan menyimpan tiap halaman sebagai gambar, jadi teksnya tidak bisa dipilih lagi.
- Stabilo di PDF mengikuti gerakan jari, belum menempel ke hurufnya.

---

# Notara 2.9

versionCode 23, versionName 2.9. Database tetap skema 10, applicationId dan kunci tanda tangan
sama dengan 2.8, jadi APK-nya bisa dipasang menimpa 2.8.

## Yang baru dan berubah

### Tampilan
- Semua layar Android dirancang ulang dengan satu sistem desain (`ui/kit`): warna, jarak, huruf,
  bentuk, dan gerak dari token yang sama.
- Aksen bawaan baru "Hutan". Semua pilihan aksen lama tetap ada dan pilihanmu tidak berubah.
- Dua huruf dengan tugas jelas: Caladea untuk judul halaman, judul catatan, dan jurnal. Inter untuk isi
  catatan, tombol, dan angka.
- Ikon aplikasi, ikon satu warna (Android 13), layar pembuka, ikon notifikasi, dan semua widget baru.
- Layar alarm, layar kunci, dan halaman blokir ikut dirancang ulang.
- Efek kaca di menu bawah sekarang pilihan dan bawaannya mati, karena paling berat untuk HP.

### Hari ini
- Sapaan sesuai jam, satu kalimat ringkasan hari, lalu rencana dalam satu garis waktu.
- Kebiasaan, belajar, mood, dan keuangan tampil ringkas. Urutannya bisa digeser dan tiap bagian bisa
  disembunyikan lewat "Atur halaman ini".

### Navigasi
- Tombol + mengikuti halaman: aksi cepat di Hari ini, catatan di Catatan, pengingat atau acara di
  Jadwal, transaksi di Keuangan, jurnal atau kebiasaan di Diri.
- Tekan lama + membuka menu aksi cepat dari halaman mana pun.
- Pilihan "Selalu catat transaksi" dan "Sembunyikan" ada di Pengaturan › Hari ini dan menu bawah.
- Tekan lama tab lain langsung membuat isi baru untuk tab itu.

### Editor catatan
- Alat di bawah dan tidak menutupi isi: huruf, centang, foto, suara, stiker, pena.
- Pena tampil sebagai alat (pena, spidol, stabilo, penghapus) dengan warna dan ketebalan langsung.
- Pilihan masukan pena: Otomatis, Hanya stylus, Jari dan stylus.
- Ukuran stiker lewat penggeser atau sudutnya, putar, bintang, gandakan, taruh depan atau belakang.
- "Tersimpan" muncul sebentar setelah disimpan, dan pesan jelas bila gagal.
- Urungkan dan ulangi mencakup tulisan, coretan, dan stiker dalam satu urutan.

### Keuangan
- Dibagi tiga: Catatan, Rencana (anggaran, rutin, tabungan, utang), dan Analisis.
- Nominal besar dan jelas, masuk dan keluar dibedakan dengan panah dan tanda, bukan warna saja.
- Mencatat transaksi cukup nominal dulu, sisanya bisa diisi nanti.

### Jadwal
- Hari ini memakai lingkaran garis, hari terpilih lingkaran penuh, dan titik untuk hari yang ada isinya.
- Pengingat baru cukup judul dan satu ketukan pilihan waktu.

### Diri dan tanaman
- Enam tanaman digambar ulang bergaya ilustrasi botani, dengan tahap tumbuh yang jelas.
- Pertumbuhan dianimasikan sekali saat berubah, lalu diam. Tidak ada gerak yang berputar terus.

### Pengaturan
- Satu daftar pendek dengan pencarian. Hal yang penting selalu tampil di "Perlu perhatian".

### Backup
- Format baru `.ntbak` yang ditulis dan dibaca mengalir, tanpa batas 25 MB.
- Backup terkunci kata sandi jadi pilihan utama, JSON tetap ada sebagai pilihan.
- Sebelum menyimpan tampil perkiraan ukuran dan jumlah isi. Sesudahnya tampil Lengkap, Sebagian,
  atau Gagal, beserta daftar media yang tidak ikut.
- Bisa memilih menyertakan Tempat sampah atau tidak.
- Sebelum memulihkan, seluruh file diperiksa dan isinya dibandingkan dengan isi HP.

## Bug yang diperbaiki
1. Backup melewatkan semua foto, suara, atau stiker begitu satu kelompok lewat 25 MB, tapi tetap
   melapor berhasil.
2. Media yang tidak terbaca dibuang diam-diam dari backup.
3. Backup terenkripsi besar bisa menghabiskan memori, dan file di atas 200 MB ditolak saat dipulihkan.
4. Pemulihan tidak memeriksa isi file lebih dulu. File JSON apa pun bisa diterima dan menghapus data.
5. Media yang gagal dipulihkan hilang tanpa kabar, dan kunci Catatan rahasia ditulis di luar transaksi.
6. Mengetik terus tanpa jeda membuat simpan otomatis tidak pernah jalan. Sekarang paling lama 5 detik.
7. Coretan yang gagal disimpan ikut menahan tulisannya.
8. Catatan di atas 60.000 huruf tidak dititipkan saat layar diputar atau aplikasi dimatikan sistem.
9. Catatan yang disunting di HP dan laptop bersamaan saling menimpa. Sekarang digabung, dan bila
   bentrok dibuatkan salinan "(versi laptop)".
10. Catatan yang sangat tinggi membuat aplikasi berhenti.
11. Catatan lebih dari 2 MB tidak bisa dibuka lagi. Sekarang dibatasi 500.000 huruf dengan pesan jelas.
12. Catatan baru bisa tersimpan dua kali setelah aplikasi dimatikan sistem.
13. Catatan yang dikosongkan, ditinggal, lalu ditulis lagi ikut masuk Tempat sampah.
14. Tombol format terpotong di layar selebar 360 dp.
15. Telapak tangan bisa menghalangi goresan stylus.
16. Coretan bergeser dari barisnya setelah layar diputar atau ukuran huruf berubah.
17. Stiker bergerak di luar layar tetap berjalan.
18. Pengingat harian menandai semua tanggal di kalender.
19. Kolom hari di kalender memakai huruf yang sama untuk hari berbeda (S, S, R, K, J, S, M).

## Performa
- Mengetik tidak lagi menggambar ulang seluruh editor dan kartu catatan.
- Goresan yang sedang ditarik hanya menambah bagian barunya.
- Coretan dan stiker di luar layar tidak digambar.
- Tidak ada animasi tanpa akhir di tanaman dan halaman utama.
- Profil awal (baseline profile) supaya layar pertama dan gulir lebih ringan setelah dipasang.

## Kode
- `IosKit.kt` dan `InkUi.kt` dipecah jadi komponen kecil di `ui/kit` dan berkas coretan sendiri.
- `MainActivity`, `FinanceScreen`, `NoteScreen`, `SettingsScreen`, dan `RichEditText` dipisah per tugas.

## Yang perlu diketahui
- File `.ntbak` buatan 2.9 tidak bisa dibuka Notara 2.8. Sebaliknya, backup lama tetap bisa dibuka di 2.9.
