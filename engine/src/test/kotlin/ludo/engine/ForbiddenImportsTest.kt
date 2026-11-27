package ludo.engine

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Enforces Section 3 module boundary rules:
 * :engine src/main must not import android.*, androidx.*, or java.* outside the allow-list
 * recorded in docs/DECISIONS.md.
 */
class ForbiddenImportsTest {

  private val allowedJavaImports: Set<String> = emptySet()

  @Test
  fun engineMainHasNoForbiddenImports() {
    val mainDir = locateEngineMainDir()
    assertTrue("Expected engine/src/main directory at ${mainDir.absolutePath}", mainDir.isDirectory)

    val ktFiles = mainDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    assertTrue("Expected at least one Kotlin source file in ${mainDir.absolutePath}", ktFiles.isNotEmpty())

    val violations = mutableListOf<String>()
    for (file in ktFiles) {
      file.readLines().forEachIndexed { index, rawLine ->
        val line = rawLine.trim()
        if (!line.startsWith("import ")) return@forEachIndexed
        val imported = line.removePrefix("import ").trim()
        if (imported.startsWith("android.") || imported.startsWith("androidx.")) {
          violations += "${file.path}:${index + 1}: $line"
        } else if (imported.startsWith("java.") && imported !in allowedJavaImports) {
          violations += "${file.path}:${index + 1}: $line"
        }
      }
    }

    if (violations.isNotEmpty()) {
      fail("Forbidden imports found in :engine src/main:\n" + violations.joinToString("\n"))
    }
  }

  @Test
  fun engineInfoVersionIsSet() {
    assertTrue(EngineInfo.VERSION.isNotBlank())
  }

  private fun locateEngineMainDir(): File {
    val candidates = listOf(
      File("src/main"),
      File("engine/src/main"),
    )
    return candidates.firstOrNull { it.isDirectory }
      ?: error("Could not locate engine/src/main from ${File(".").absolutePath}")
  }
}
