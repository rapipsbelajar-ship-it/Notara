# Notara 3.4 — Kandidat, bukan rilis produksi

## Build dan gate

Push ke `dev-*` menghasilkan APK preview. Untuk kandidat lengkap, gunakan
`[candidate]` di pesan commit dev atau jalankan workflow Build APK manual pada
commit yang ingin direview. PR ke main dan main juga wajib menjalankan gate lengkap;
marker `[cek]`, `[shots]`, `[hanya:...]` tidak dapat melewati gate itu.

- Build release menjalankan unit test, memeriksa signature APK, package, min/target SDK,
  version, izin terdaftar, dan memastikan APK tidak debuggable. Artifact `Notara-apk`
  memuat APK, `COMMIT`, `SHA256SUMS`, dan sertifikat publik (`SIGNING.txt`).
- Setiap kelompok UI menjalankan tes aktual, bukan sekadar job yang dilewati.
  Emulator kandidat mengambil artifact **run yang sama** dan memverifikasi commit SHA
  serta digest sebelum memasang APK. Baseline lama 3.2 untuk migrasi historis,
  3.3 untuk pengukuran startup dan backup upgrade terbaru. Bila baseline tidak tersedia,
  gate gagal; jangan mengambil APK terbaru dari commit yang berbeda untuk menggantikannya.
- Artifact `Notara-candidate` hanya muncul bila build, semua kelompok UI, dan seluruh
  emulator wajib berhasil. Screenshot dan laporan tes ada di artifact terpisah.
- Tidak ada publish GitHub Release otomatis. Kandidat masih bertanda tangan lama
  dan hanya untuk review/pengujian; gate hijau tidak menyatakan keamanan produksi.
- Sebelum distribusi: review changelog, verifikasi checksum dan sertifikat,
  tes di HP fisik, konfirmasi strategi signing, baru naikkan versi dan buat tag
  immutable yang merujuk commit final. Ulangi gate terhadap APK final yang tepat.

Untuk verifikasi file dari artifact (di folder hasil ekstraksi):

```sh
sha256sum -c SHA256SUMS
apksigner verify --print-certs Notara.apk
```

Cocokkan COMMIT dengan commit workflow yang direview. Digest mengecek integritas,
bukan pengganti kepercayaan terhadap pembuat APK.

## Migrasi signing — keputusan belum diambil

Kunci lama yang ada dalam repo publik hanya dipertahankan untuk tes update dari
versi terpasang. Kunci publik tidak layak menjadi signing produksi. Jangan mengganti
kunci atau application ID secara sepihak: Android memverifikasi pasangan paket dan
sertifikat pada update, sehingga pengguna lama dapat kehilangan jalur upgrade.

| Pilihan | Konsekuensi |
| --- | --- |
| Rotasi sertifikat dengan lineage yang kompatibel | Berpotensi mempertahankan instalasi pada versi Android yang mendukungnya; kompatibilitas dan risiko kunci sebelumnya harus dites pada perangkat yang relevan. Android lama dapat tetap bergantung pada sertifikat lama, sehingga ini bukan mitigasi universal. |
| Jalur Play App Signing jika tersedia | Evaluasi akses/kelayakan Play Console, sertifikat terpasang dan versi Android; upgrade key Play memiliki aturan berbeda untuk perangkat lama. Tidak boleh diasumsikan otomatis kompatibel dengan distribusi sebelumnya. |
| Instalasi baru dengan signing privat dan ID baru | Isolasi identitas aplikasi baru; pengguna harus memindahkan datanya melalui backup/restore yang telah diuji. Aplikasi lama tetap utuh sampai data baru terverifikasi. |

Sebelum keputusan:
1. Catat package/certificate dan versi SDK dari APK yang benar-benar didistribusikan.
2. Buat backup terenkripsi contoh yang mencakup catatan, gambar, agenda, transaksi,
   pengaturan, jurnal dan kebiasaan. Uji restore, termasuk sandi salah, data yang
   hilang dan rollback pada salinan/disposable emulator.
3. Uji jalur install/upgrade pada API 24, 28, 32, 33, 34 dan HP nyata yang relevan.
   Verifikasi PIN, database, lampiran, notifikasi, dan akses yang mungkin perlu diberikan
   ulang. Jangan hapus instalasi lama sebelum restore tervalidasi.
4. Pilih jalur bersama pemilik proyek. Setelah keputusan, simpan kunci baru di pengelola
   rahasia/penyimpanan terkontrol, tidak di repo atau output log. Jangan melakukan
   signing produksi dengan kunci contoh atau fallback debug.
5. Bekukan distribusi stabil sampai APK final, bukti migrasi dan hasil gate disetujui.

Referensi resmi: [Android app signing](https://developer.android.com/studio/publish/app-signing),
[apksigner](https://developer.android.com/tools/apksigner),
[kompatibilitas update](https://developer.android.com/google/play/app-updates).

Tidak ada perubahan application ID, versionCode, keystore, data, tag atau rilis
produksi dalam tahap persiapan ini.
