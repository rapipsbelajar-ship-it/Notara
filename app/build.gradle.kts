// Modul aplikasi Notara (native Kotlin + Jetpack Compose).
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.notara.app"
    // Tetap 34: target 35 memaksa tampilan edge-to-edge Android 15 dan
    // perubahan perilaku lain yang belum bisa diuji di perangkat nyata.
    compileSdk = 34

    defaultConfig {
        applicationId = "com.notara.app"   // JANGAN diganti (update menimpa butuh nama sama)
        minSdk = 24          // minimal SDK 24 (Android 7.0)
        targetSdk = 34       // target SDK 34 (Android 14)
        versionCode = 24
        versionName = "3.0"
        // v1.8: hanya arsitektur HP Android (ARM). Library native SQLCipher dan
        // pembaca teks struk untuk emulator x86 tidak ikut, agar APK tidak membengkak.
        // v3.0: Client ID Google (bukan rahasia). Diisi di gradle.properties, atau lewat variabel
        // GOOGLE_WEB_CLIENT_ID di CI. Kosong = pilihan Google tidak ditampilkan. Lihat docs/GOOGLE.md.
        val googleClient = System.getenv("GOOGLE_WEB_CLIENT_ID")?.ifBlank { null } ?: (project.findProperty("notara.googleWebClientId") as String?).orEmpty()
        resValue("string", "google_web_client_id", googleClient.trim())
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        // Kunci debug tetap milik proyek (debug.keystore di root proyek),
        // agar APK update berikutnya bisa diinstall menimpa tanpa hapus data.
        // JANGAN ganti keystore ini kalau tidak mau data pengguna hilang.
        getByName("debug") {
            storeFile = file("../debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            // v1.4: build release untuk dipakai sehari-hari. Tidak debuggable,
            // kode diperkecil R8 dan resource yang tidak dipakai dibuang.
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            // Tetap ditandatangani debug.keystore yang SAMA dengan v1.0–v1.3,
            // supaya bisa install menimpa build lama tanpa hapus data.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // v2.1: library native (SQLCipher, pembaca teks struk, pembaca pose push up)
        // disimpan terkompresi di APK, supaya file APK yang diunduh jauh lebih kecil.
        // Saat dipasang, Android mengekstraknya seperti biasa.
        jniLibs {
            useLegacyPackaging = true
        }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        // v2.3: gambar layar (Robolectric) butuh resource aplikasi. Tesnya hanya di
        // src/testDebug, jadi tes release tetap sama seperti sebelumnya.
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            test.systemProperty("roborazzi.test.record", "true")
            test.maxHeapSize = "2g"
            // Compose di Robolectric hanya hidup penuh untuk satu kelas tes per JVM.
            if (test.name.contains("Debug")) test.forkEvery = 1
        }
    }
}

// Ekspor schema Room ke app/schemas/ (ikut disimpan bersama source) agar
// setiap perubahan database berikutnya punya migrasi yang bisa dicek.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    // v1.4: state layar dipindah ke ViewModel.
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")

    // UI Compose. Komponen bergaya iOS v1.4 dibuat sendiri di atas foundation.
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Database lokal Room (SQLite) — semua data offline di perangkat.
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // v1.4: enkripsi database (SQLCipher). Kuncinya acak dan dibungkus
    // Android Keystore, tidak pernah ditulis polos ke penyimpanan.
    implementation("net.zetetic:sqlcipher-android:4.10.0@aar")
    implementation("androidx.sqlite:sqlite-ktx:2.4.0")

    // Penjadwalan latar: WorkManager (cek & jadwal ulang reminder).
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Kunci aplikasi opsional: sidik jari / wajah.
    implementation("androidx.biometric:biometric:1.1.0")

    // v1.8: baca teks foto struk di HP. Versi "bundled": model ikut di APK, jalan
    // tanpa internet dan tanpa Google Play Services.
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // v2.1: hitung push up lewat kamera depan. Model pembaca pose ikut di APK
    // (jalan tanpa internet). CameraX untuk gambar kamera ke pembaca pose.
    implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")

    // v3.0: masuk dengan Google (Credential Manager) dan izin folder aplikasi di Drive. Tidak dipakai
    // sama sekali sebelum pengguna menyambungkan akunnya. Versi ini yang terakhir untuk compileSdk 34.
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.google.android.gms:play-services-auth:21.2.0")

    // Unit test logika murni (PBKDF2, pengulangan kalender, backup JSON).
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    // v2.3: gambar layar UI di CI (tanpa HP): Robolectric + Roborazzi, hanya tes debug.
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.26.0")
}
