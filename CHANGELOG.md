# Notara 2.9

versionCode 23, versionName 2.9. Database tetap skema 10, applicationId dan kunci tanda tangan
sama dengan 2.8, jadi APK-nya bisa dipasang menimpa 2.8.

## Yang baru dan berubah

### Tampilan
- Semua layar Android dirancang ulang dengan satu sistem desain (`ui/kit`): warna, jarak, huruf,
  bentuk, dan gerak dari token yang sama.
- Aksen bawaan baru "Hutan". Semua pilihan aksen lama tetap ada dan pilihanmu tidak berubah.
- Dua huruf dengan tugas jelas: Caladea untuk tulisanmu sendiri dan judul halaman, Inter untuk
  tombol, angka, dan keterangan.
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
16. Coretan dan stabilo bergeser dari tulisannya setelah layar diputar atau ukuran huruf berubah.
17. Stiker bergerak di luar layar tetap berjalan.
18. Pengingat harian menandai semua tanggal di kalender.
19. Kolom hari di kalender memakai huruf yang sama untuk hari berbeda (S, S, R, K, J, S, M).
20. Judul, tombol, dan jam terpotong di HP kecil dan ukuran huruf besar.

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
