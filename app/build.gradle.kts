import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.merfix.kendali"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.merfix.kendali"
        minSdk = 26
        targetSdk = 35
        // Di CI: versionCode = nomor build, supaya setiap APK baru bisa dipasang sebagai update.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("VERSION_NAME") ?: "0.4.0-lokal"

        // Alamat update tanpa kabel = halaman Releases repo yang mem-build APK ini.
        // Di GitHub Actions otomatis memakai repo itu sendiri (GITHUB_REPOSITORY), jadi fork
        // tidak akan mengunduh update dari repo orang lain.
        val repo = System.getenv("GITHUB_REPOSITORY") ?: "cikoromoy/merfix-kendali"
        buildConfigField(
            "String", "UPDATE_URL",
            "\"https://github.com/$repo/releases/latest/download/merfix-kendali.apk\"",
        )
    }

    // Kunci tanda tangan release ada di folder signing/ (keputusan pemilik: disimpan di repo).
    // Kunci HARUS selalu sama; kalau berubah, update aplikasi di HP anak akan ditolak Android.
    val signingProps = Properties().apply {
        rootProject.file("signing/keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    val releaseKeystore = rootProject.file("signing/release.jks").takeIf { it.exists() }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias", "kendali")
                keyPassword = signingProps.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        release {
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.coroutines.play.services)

    implementation(libs.zxing.core)
    implementation(libs.zxing.embedded)

    implementation(libs.work.runtime)
}
