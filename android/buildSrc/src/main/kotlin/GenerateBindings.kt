import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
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

/**
 * Writes the Kotlin that calls the core. It reads that from the core built for this computer, since it is the same for every
 * processor. So compiling and testing the Kotlin code needs no library for Android
 */
@CacheableTask
abstract class GenerateBindings : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:Inject abstract val files: FileSystemOperations

    @get:Internal abstract val workspace: DirectoryProperty

    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:Input abstract val rust: Property<String>

    @get:OutputDirectory abstract val kotlin: DirectoryProperty

    @TaskAction
    fun generate() {
        files.delete { delete(kotlin) }

        val target = workspace.dir("target").get()
        val built = target.dir("debug")
        exec.exec {
            workingDir(workspace)
            commandLine("cargo", "build", "--quiet", "--locked", "--package", "ephyra-ffi-kotlin", "--features", "bindgen")
            args("--target-dir", target.asFile.path)
        }
        exec.exec {
            workingDir(workspace)
            commandLine(built.file("uniffi-bindgen").asFile.path, "generate", built.file(System.mapLibraryName("ephyra_ffi_kotlin")).asFile.path)
            args("--language", "kotlin", "--no-format", "--out-dir", kotlin.get().asFile.path)
        }
    }
}
