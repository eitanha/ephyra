import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import javax.inject.Inject

/** Writes the Kotlin that calls the core, from the built library */
abstract class GenerateBindings : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:Inject abstract val files: FileSystemOperations

    @get:Internal abstract val workspace: DirectoryProperty

    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val libraries: DirectoryProperty
    @get:OutputDirectory abstract val kotlin: DirectoryProperty

    @TaskAction
    fun generate() {
        files.delete { delete(kotlin) }
        // The same for every processor, so any of them will do
        val library = libraries.get().asFileTree.files.first { it.extension == "so" }

        exec.exec {
            workingDir(workspace)
            commandLine("cargo", "run", "--quiet", "--locked", "--package", "ephyra-ffi-kotlin", "--features", "bindgen", "--bin", "uniffi-bindgen")
            args("--", "generate", library.path, "--language", "kotlin", "--no-format", "--out-dir", kotlin.get().asFile.path)
        }
    }
}
