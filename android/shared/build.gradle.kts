plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.serialization)
}

/** The Cargo workspace, at the root of the repository */
val cargo: Directory = rootProject.layout.projectDirectory.dir("..")

android {
    namespace = "ephyra.shared"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    ndkVersion = "30.0.16248370"

    defaultConfig {
        minSdk = 31
        consumerProguardFiles("consumer-rules.pro")
    }
    buildTypes {
        create("nightly") { initWith(getByName("release")) } // Has its own name and color in src/nightly
    }
    buildFeatures { compose = true }
    testOptions.unitTests.isReturnDefaultValues = true // Android does nothing in a unit test, such as holding a context
}

dependencies {
    api(libs.coil.compose)
    api(platform(libs.compose.bom))
    api(libs.compose.foundation)
    api(libs.coroutines.android)
    api(libs.lifecycle.viewmodel)
    api(libs.lifecycle.viewmodel.savedstate)
    api(libs.media3.exoplayer)
    api(libs.navigation3.ui)
    implementation(libs.coil.network.okhttp)
    implementation(libs.datastore.preferences)
    implementation(libs.libass.kt)
    implementation(libs.libass.media3)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.media3.hls)
    implementation(libs.media3.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.serialization.core)
    implementation(variantOf(libs.jna) { artifactType("aar") })
    implementation(providers.cargoVersion(cargo.file("Cargo.lock"), "rustls-platform-verifier-android").map { "org.rustls:rustls-platform-verifier:$it" })

    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)
}

val rustVersion: Provider<String> = providers.exec { commandLine("rustc", "--version") }.standardOutput.asText

val bindings = tasks.register<GenerateBindings>("generateBindings") {
    workspace = cargo
    sources.from(rustSources())
    rust = rustVersion
}

androidComponents.onVariants { variant ->
    val name = variant.name.replaceFirstChar(Char::uppercase)

    val core = tasks.register<BuildCore>("build${name}Core") {
        workspace = cargo
        ndk = androidComponents.sdkComponents.ndkDirectory
        ndkVersion = android.ndkVersion
        sources.from(rustSources())
        rust = rustVersion
        // Many TVs with a 64-bit chip run a 32-bit Android. The CI builds each app for one of the two, to be done sooner
        processors = providers.gradleProperty("processor").map { listOf(it) }.orElse(listOf("armeabi-v7a", "arm64-v8a"))
        minSdk = 31
        profile = if (variant.buildType == "debug") "dev" else "release"
    }

    variant.sources.jniLibs?.addGeneratedSourceDirectory(core, BuildCore::libraries)
    variant.sources.kotlin?.addGeneratedSourceDirectory(bindings, GenerateBindings::kotlin)
}

fun rustSources() = cargo.asFileTree.matching {
    include("Cargo.toml", "Cargo.lock", "core/Cargo.toml", "core/build.rs", "core/uniffi.toml")
    include("core/src/**", "core/migrations/**", "android/shared/ephyra-ffi-kotlin/**")
}
