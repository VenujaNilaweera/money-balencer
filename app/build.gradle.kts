import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val releaseKey = Properties().apply {
    val file = rootProject.file("release-key/keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}

android {
    namespace = "com.moneybalancer.app"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "com.moneybalancer.app"
        minSdk = 26
        targetSdk = 37
        // GitHub passes in the number of its run, so every push makes a newer version by itself.
        val build = providers.gradleProperty("build").orNull?.toInt() ?: 0
        versionCode = 100 + build
        versionName = "1.1.$build"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // The real key lives outside the repository. Without it, release builds come out unsigned.
        if (releaseKey.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(releaseKey.getProperty("storeFile"))
                storePassword = releaseKey.getProperty("storePassword")
                keyAlias = releaseKey.getProperty("keyAlias")
                keyPassword = releaseKey.getProperty("keyPassword")
            }
        }
        // A shared debug key, so an APK built on any machine installs over the
        // previous one without wiping the data. It is not a secret and must not
        // be used for a Play Store release.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    lint {
        // Looked at in every release build: a call that older phones don't have closes the app on them.
        fatal += "NewApi"
    }

    buildTypes {
        debug {
            // Installs next to the real app, with its own data.
            applicationIdSuffix = ".dev"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures { compose = true }

    // Compressed inside the APK, which nearly halves the download.
    packaging { jniLibs.useLegacyPackaging = true }

    // One smaller APK per processor type. Almost every phone is arm64-v8a; x86_64 is the emulator.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2g"
                it.maxParallelForks = 2
                it.systemProperty("robolectric.dependency.repo.id", "central-mirror")
                it.systemProperty(
                    "robolectric.dependency.repo.url",
                    "https://maven-central.storage-download.googleapis.com/maven2",
                )
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                it.systemProperty("roborazzi.test.record", "true")
            }
        }
    }
}

// Table definitions are saved per version, so later upgrades can migrate the data.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.onnxruntime.android) // runs the category model and the bill reader
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.compose)
    implementation(libs.biometric.compose)
    implementation(libs.fragment)
    ksp(libs.room.compiler)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.onnxruntime.desktop) // the same models, for tests on a computer
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
