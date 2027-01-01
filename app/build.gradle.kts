import java.io.File
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
    id("androidx.baselineprofile")
}

// Release signing comes from environment variables (GitHub Secrets in CI).
// If any required value is missing, the release APK stays unsigned.
val keystoreBase64 = System.getenv("ANDROID_KEYSTORE_BASE64")
val keystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
val releaseStorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("ANDROID_KEY_ALIAS")
val releaseKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")

val releaseStoreFile: File? = when {
    !keystorePath.isNullOrBlank() -> File(keystorePath)
    !keystoreBase64.isNullOrBlank() -> {
        val file = layout.buildDirectory.get().asFile.resolve("signing/release.keystore")
        file.parentFile.mkdirs()
        file.writeBytes(Base64.getMimeDecoder().decode(keystoreBase64.trim()))
        file
    }
    else -> null
}

val hasReleaseSigning =
    releaseStoreFile != null && releaseStoreFile.exists() &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "dev.rollinkxx.openhands"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.rollinkxx.openhands"
        minSdk = 26
        targetSdk = 35
        versionCode = 21
        versionName = "1.10.8"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    testOptions {
        animationsDisabled = true
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // Sign with the release keystore when secrets are present.
            // Without secrets this stays null and Gradle builds an unsigned APK.
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            // R8: shrink code and resources for the release APK.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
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
    }

    // lintVitalRelease adalah task terlama pada build release CI (~41s dari
    // BUILD SUCCESSFUL 2m16s pada run 53136783978; R8 sendiri hanya ~6s).
    // Pemeriksaan "vital" itu subset lint yang memang sudah tercakup oleh
    // lint penuh yang dijalankan gerbang rilis, jadi pada CI job release ia
    // boleh dimatikan lewat -PskipLintVital=true. Build lokal tanpa flag
    // tersebut tidak berubah perilakunya sama sekali.
    lint {
        if (project.hasProperty("skipLintVital")) {
            disable += "LintVital"
        }
    }
}

if (!hasReleaseSigning) {
    logger.lifecycle("Release signing secrets are not set. The release APK will be unsigned.")
}

baselineProfile {
    saveInSrc = true
    mergeIntoMain = true
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.biometric:biometric:1.1.0")
    // Biometric pulls fragment 1.2.5, which rejects the random request codes
    // above 65535 that activity 1.9 generates. Fragment 1.8.9 accepts them.
    implementation("androidx.fragment:fragment:1.8.9")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
    implementation("androidx.profileinstaller:profileinstaller:1.4.0")
    baselineProfile(project(":baselineprofile"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    // Real org.json on the unit-test classpath: the android.jar stub throws on every call, so
    // ChatLogic functions that read events cannot be tested without it.
    testImplementation("org.json:json:20240303")

    androidTestImplementation(platform("androidx.compose:compose-bom:2024.10.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    // Stubs the ACTION_GET_CONTENT result so the "Gambar: ..." pill can be tested without the system picker.
    androidTestImplementation("androidx.test.espresso:espresso-intents:3.6.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
