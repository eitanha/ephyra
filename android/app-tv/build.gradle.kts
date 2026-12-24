plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.serialization)
}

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
        versionName = "0.1.0"
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") } // JNA brings its library for every processor
    }
    buildFeatures { compose = true }
    testOptions.unitTests.isReturnDefaultValues = true // Android does nothing in a unit test, such as writing to a recording

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug") // Until there is a key for releases, which only CI has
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
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.media3.ui)
    implementation(libs.navigation3.ui)
    implementation(libs.profileinstaller)
    implementation(libs.serialization.core)

    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)
}
