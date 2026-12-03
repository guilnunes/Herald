import java.time.Duration

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("io.github.takahirom.roborazzi")
}

val ciVersionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.guilnunes.herald"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.guilnunes.herald"
        minSdk = 26
        targetSdk = 35
        versionCode = ciVersionCode
        versionName = "1.0.$ciVersionCode"
        // Phones only: the smart summary runtime (LiteRT-LM) ships 64-bit ARM; 32-bit ARM keeps Herald without it.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("HERALD_KEYSTORE_PATH")
            if (ksPath != null && file(ksPath).exists()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("HERALD_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("HERALD_KEY_ALIAS")
                keyPassword = System.getenv("HERALD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            val release = signingConfigs.getByName("release")
            signingConfig = if (release.storeFile != null) release else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    // Compress native libraries in the APK (the smart summary runtime is about 23 MB uncompressed).
    packaging { jniLibs { useLegacyPackaging = true } }
    // Screenshot tests (Armature RUN-35 S2): Robolectric renders Compose on the JVM, Roborazzi saves PNGs.
    testOptions { unitTests.isIncludeAndroidResources = true }
}

roborazzi {
    outputDir.set(file("build/screenshots"))
}

// Screenshot tests run in the Screenshots workflow (recordRoborazziDebug), not in the release build.
tasks.withType<Test>().configureEach {
    if (name.contains("Release")) exclude("**/screens/**")
    // A screen that never settles (an endless animation) stops the task instead of hanging CI.
    timeout.set(Duration.ofMinutes(12))
    testLogging {
        events("started", "passed", "failed")
        showStandardStreams = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.04.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.media:media:1.7.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Smart table summaries (optional model download): on-device LLM runtime, Apache 2.0.
    // 0.19.1, not 0.20.x: 0.20 ships Java 25 bytecode, which this Android toolchain can't dex yet.
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.43.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.43.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-junit-rule:1.43.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
