plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

/** The file with the key to sign with, from CI or `release.sh`. Without it, a release has the debug key */
val releaseKey: Provider<String> = providers.environmentVariable("RELEASE_KEYSTORE_FILE")

android {
    namespace = "ephyra.tv"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    ndkVersion = "30.0.16248370" // Strips the core's library

    defaultConfig {
        applicationId = "ephyra.tv"
        applicationIdSuffix = providers.gradleProperty("suffix").orNull // To install one more next to the app in use
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-beta.1"
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") } // JNA brings its library for every processor
    }
    buildFeatures { compose = true }
    testOptions.unitTests.isReturnDefaultValues = true // Android does nothing in a unit test, such as writing to a recording

    signingConfigs {
        if (releaseKey.isPresent) create("release") {
            storeFile = file(releaseKey.get())
            storePassword = providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD").get()
            keyAlias = "ephyra"
            keyPassword = storePassword
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName(if (releaseKey.isPresent) "release" else "debug")
        }
        // The release as an app of its own, to install next to the stable one
        create("nightly") {
            initWith(getByName("release"))
            applicationIdSuffix = ".nightly"
            versionNameSuffix = "-nightly" + providers.gradleProperty("commit").map { ".$it" }.getOrElse("")
        }
        // The release without renaming, to record the Baseline Profile from
        create("record") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += "release"
        }
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.profileinstaller)

    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)
}
