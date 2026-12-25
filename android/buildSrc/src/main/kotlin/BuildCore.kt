import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import javax.inject.Inject

/** Builds the Rust core for Android, once for each kind of processor */
@CacheableTask
abstract class BuildCore : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:Inject abstract val files: FileSystemOperations

    @get:Internal abstract val workspace: DirectoryProperty
    @get:Internal abstract val ndk: DirectoryProperty

    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:Input abstract val rust: Property<String>
    @get:Input abstract val ndkVersion: Property<String>
    @get:Input abstract val processors: ListProperty<String>
    @get:Input abstract val minSdk: Property<Int>
    /** Cargo's name for how much to optimize: "dev" or "release" */
    @get:Input abstract val profile: Property<String>

    @get:OutputDirectory abstract val libraries: DirectoryProperty

    @TaskAction
    fun build() {
        files.delete { delete(libraries) }

        exec.exec {
            workingDir(workspace)
            environment("ANDROID_NDK_HOME", ndk.get().asFile.path)
            commandLine("cargo", "ndk", "--platform", minSdk.get(), "--output-dir", libraries.get().asFile.path)
            args(processors.get().flatMap { listOf("--target", it) })
            args("build", "--locked", "--lib", "--package", "ephyra-ffi-kotlin", "--profile", profile.get())
        }
    }
}
