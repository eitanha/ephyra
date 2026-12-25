plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.serialization)
}

/** The Cargo workspace, at the root of the repository */
val workspace: Directory = rootProject.layout.projectDirectory.dir("..")

android {
    namespace = "ephyra.shared"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    ndkVersion = "30.0.16248370"

    defaultConfig {
        minSdk = 31
        consumerProguardFiles("consumer-rules.pro")
    }
    buildFeatures { compose = true }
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
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.media3.hls)
    implementation(libs.media3.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.serialization.core)
    implementation(variantOf(libs.jna) { artifactType("aar") })
    implementation(providers.cargoVersion(workspace.file("Cargo.lock"), "rustls-platform-verifier-android").map { "org.rustls:rustls-platform-verifier:$it" })

    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)
}

androidComponents.onVariants { variant ->
    val rust = workspace // Inside a task, workspace is the task's own
    val name = variant.name.replaceFirstChar(Char::uppercase)

    val core = tasks.register<BuildCore>("build${name}Core") {
        workspace = rust
        ndk = androidComponents.sdkComponents.ndkDirectory
        sources.from(rustSources())
        // Many TVs with a 64-bit chip run a 32-bit Android
        processors = listOf("armeabi-v7a", "arm64-v8a")
        minSdk = 31
        profile = if (variant.buildType == "debug") "dev" else "release"
    }
    val bindings = tasks.register<GenerateBindings>("generate${name}Bindings") {
        workspace = rust
        libraries = core.flatMap { it.libraries }
    }

    variant.sources.jniLibs?.addGeneratedSourceDirectory(core, BuildCore::libraries)
    variant.sources.kotlin?.addGeneratedSourceDirectory(bindings, GenerateBindings::kotlin)
}

fun rustSources() = workspace.asFileTree.matching {
    include("Cargo.toml", "Cargo.lock", "core/Cargo.toml", "core/uniffi.toml", "core/src/**", "android/shared/ephyra-ffi-kotlin/**")
}
