package tgx.gradle.task

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@DisableCachingByDefault(because = "Depends on the working tree state")
abstract class GenerateBuildLabelTask : DefaultTask() {
  @get:Internal
  abstract val repository: DirectoryProperty

  @get:OutputDirectory
  abstract val outputDirectory: DirectoryProperty

  @get:Inject
  abstract val execOperations: ExecOperations

  init {
    outputs.upToDateWhen { false }
  }

  private fun git (vararg args: String): String {
    val output = ByteArrayOutputStream()
    execOperations.exec {
      commandLine("git", "-C", repository.get().asFile.absolutePath, *args)
      standardOutput = output
    }
    return output.toString(Charsets.UTF_8).trim()
  }

  @TaskAction
  fun generateBuildLabel () {
    val commitDate = Instant.ofEpochSecond(git("show", "-s", "--format=%ct", "HEAD").toLong()).atZone(ZoneOffset.UTC)
    val dayStart = commitDate.toLocalDate().atStartOfDay(ZoneOffset.UTC).toEpochSecond()
    val commitOfDay = git("rev-list", "--count", "--first-parent", "--max-age=$dayStart", "HEAD")
    val hasLocalChanges = System.getenv("SOURCE_DATE_EPOCH") == null &&
      git("--no-optional-locks", "status", "--porcelain", "--untracked-files=no", "--ignore-submodules=all").isNotEmpty()
    val label = "${DateTimeFormatter.ofPattern("yyyy.MM.dd").format(commitDate)}-$commitOfDay"
    outputDirectory.file("build_label").get().asFile.writeText(if (hasLocalChanges) "$label-dirty" else label)
  }
}
