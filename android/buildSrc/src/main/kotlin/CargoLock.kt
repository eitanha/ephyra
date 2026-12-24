import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/** The version of a Rust library that Cargo chose, for a library with a half in Kotlin: both must be the same */
fun ProviderFactory.cargoVersion(lock: RegularFile, name: String): Provider<String> =
    fileContents(lock).asText.map { text ->
        Regex("name = \"${Regex.escape(name)}\"\\s+version = \"([^\"]+)\"").find(text)?.groupValues?.get(1)
            ?: error("$name is not in ${lock.asFile}")
    }
