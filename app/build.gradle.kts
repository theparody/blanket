import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Aktarma (TURN) sunucusu isteğe bağlıdır: GitHub secrets ya da yereldeki turn.properties dosyasından okunur.
val turn = Properties().apply { rootProject.file("turn.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
fun turnDegeri(ad: String) = "\"" + (System.getenv(ad) ?: turn.getProperty(ad) ?: "").trim().replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.febihub.blanket"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.febihub.blanket"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "1.3.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "TURN_URL", turnDegeri("TURN_URL"))
        buildConfigField("String", "TURN_USER", turnDegeri("TURN_USER"))
        buildConfigField("String", "TURN_PASS", turnDegeri("TURN_PASS"))
    }
    signingConfigs {
        // Herkese açık anahtar: yalnız elden kurulum içindir. Play Store'a çıkarken ayrı ve gizli bir anahtar kullanılmalı.
        create("elden") {
            storeFile = rootProject.file("imza/blanket-elden.jks")
            storePassword = "blanket-elden"
            keyAlias = "blanket"
            keyPassword = "blanket-elden"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard.pro")
            signingConfig = signingConfigs.getByName("elden")
            ndk { abiFilters += setOf("arm64-v8a", "armeabi-v7a") + if (project.hasProperty("emulator")) setOf("x86_64") else emptySet() }
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging {
        jniLibs.useLegacyPackaging = true // APK küçük kalsın
        resources.excludes += setOf("META-INF/*.version", "META-INF/*.kotlin_module", "DebugProbesKt.bin", "kotlin-tooling-metadata.json")
    }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all { it.systemProperty("roborazzi.test.record", "true"); it.systemProperty("robolectric.dependency.repo.id", "google-maven-central"); it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2"); it.maxHeapSize = "2g" }
    lint { abortOnError = true; disable += setOf("OldTargetApi", "GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable") }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.github.webrtc-sdk:android:137.7151.05")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.36.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.36.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
