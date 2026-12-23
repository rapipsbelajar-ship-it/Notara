# Aturan R8 Notara v1.4 (build release: minify + shrink resource aktif).

# Stack trace di layar laporan crash harus tetap terbaca tanpa file mapping:
# kode tetap dipangkas & dioptimasi, tapi nama kelas/fungsi tidak diacak.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*

# SQLCipher memanggil kelas Java dari kode native (JNI): simpan utuh.
-keep class net.zetetic.database.** { *; }
-dontwarn net.zetetic.database.**

# Room: kelas *_Impl dibuat lewat refleksi dari nama database.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class com.notara.app.data.** { *; }

# WorkManager membuat worker lewat refleksi (konstruktor Context, WorkerParameters).
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Activity, receiver, dan widget sudah dijaga otomatis lewat manifest.
# Layar laporan crash dipanggil dengan nama kelasnya; jaga untuk aman.
-keep class com.notara.app.CrashActivity { *; }

# v3.0: Credential Manager mencari penyedia Play Services lewat refleksi.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
