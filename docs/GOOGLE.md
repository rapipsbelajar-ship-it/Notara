# Menyalakan Google dan backup Drive di Notara

Kode login Google dan backup Drive sudah ada di Notara 3.0, tapi tombolnya baru muncul setelah aplikasi ini
didaftarkan di Google Cloud. Pendaftaran itu harus dilakukan pemilik aplikasi dengan akun Google-nya sendiri.
Selama belum, Notara jalan seperti biasa dan halaman Backup menulis "Belum tersedia di versi ini".

Yang dipakai Notara:

| Hal | Isi |
| --- | --- |
| Nama paket | `com.notara.app` |
| SHA-1 kunci tanda tangan | `C6:DA:62:F8:7B:3E:82:4F:8C:24:BE:60:22:A1:67:DE:00:29:1D:EC` |
| SHA-256 kunci tanda tangan | `19:7B:EE:6D:25:1B:52:9E:F1:5C:86:57:48:42:C7:AF:2D:63:BF:FF:ED:29:F3:BF:BA:31:27:4D:38:EA:EB:75` |
| Izin Drive | `https://www.googleapis.com/auth/drive.appdata` (folder tersembunyi milik Notara saja) |

## Langkahnya

1. Buka https://console.cloud.google.com lalu buat project baru, misalnya **Notara**.
2. Di **APIs & Services › Library**, cari **Google Drive API** lalu tekan **Enable**.
3. Buka **Google Auth Platform** (dulu bernama OAuth consent screen).
   - **Branding**: nama aplikasi Notara, email dukungan, dan email kontak pengembang.
   - **Audience**: pilih **External**.
   - **Data Access**: tambah scope `.../auth/drive.appdata`. Google menggolongkannya *non-sensitive*.
4. Di **Clients**, tekan **Create client** dan pilih **Android**. Isi nama paket dan SHA-1 dari tabel di atas.
   ID-nya tidak perlu disalin ke mana pun, tapi klien ini wajib ada supaya Google mengenali APK Notara.
5. Tekan **Create client** sekali lagi dan pilih **Web application**. Kolom lain boleh kosong. Salin
   **Client ID**-nya, bentuknya seperti `1234567890-abcdef.apps.googleusercontent.com`.
6. Tempel Client ID **Web** itu di salah satu tempat ini:
   - GitHub: **Settings › Secrets and variables › Actions › Variables**, buat variabel `GOOGLE_WEB_CLIENT_ID`, atau
   - file `gradle.properties`, baris `notara.googleWebClientId=`.

   Client ID bukan rahasia. *Client secret* tidak dipakai Notara dan jangan disimpan di repo.
7. Jalankan ulang build di GitHub Actions, lalu pasang APK barunya menimpa yang lama.

## Mode Testing dan Production

- Selama **Audience** masih **Testing**, hanya email yang kamu masukkan di **Test users** yang bisa masuk, dan
  Google mencabut izinnya setelah 7 hari. Notara akan menulis "Sambungkan lagi" saat itu terjadi.
- Tekan **Publish app** supaya izinnya tetap. Scope `drive.appdata` tidak termasuk yang butuh pemeriksaan
  keamanan. Google bisa tetap meminta verifikasi merek kalau nama dan logonya mau tampil di layar persetujuan.

## Cara mencobanya di HP

1. Pengaturan › Backup dan pemulihan: atur kata sandi backup.
2. **Lanjutkan dengan Google**, pilih akun, lalu **Izinkan backup ke Drive**.
3. **Backup ke Drive sekarang**, lalu buka **Versi di Drive** dan pastikan versinya muncul.
4. Pulihkan di HP lain: pasang Notara, pilih **Lanjutkan dengan Google** di layar perkenalan, lalu pilih versinya.
   Kata sandi backup tetap diminta, karena Google tidak pernah menerima kata sandi itu.

## Kalau gagal

| Yang muncul | Biasanya karena |
| --- | --- |
| Google menolak permintaan masuk | Klien Android belum dibuat, atau SHA-1 dan nama paketnya beda satu huruf |
| Izin Drive belum diberikan | Layar persetujuannya ditutup, atau emailnya belum ada di Test users |
| Google menolak akses Drive (accessNotConfigured) | Google Drive API belum di-Enable di project yang sama |
| Belum ada akun Google di HP ini | Tambahkan akun di Pengaturan Android dulu |

## Yang dijamin kodenya

- Masuk (nama dan email) terpisah dari izin Drive. Keduanya boleh ditolak dan Notara tetap jalan.
- File dikunci di HP dengan kata sandi backup (AES-256-GCM) sebelum diunggah.
- Unggahan dipecah dan bisa dilanjutkan. Versi lama baru dihapus setelah ukuran dan sidik (MD5) versi baru di Drive cocok.
- Tidak ada akses ke isi Drive yang lain, dan tidak ada server perantara.
