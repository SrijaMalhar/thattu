package com.srijamalhar.thattu.i18n

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Fails when a screen puts English words straight into the UI instead of a string resource,
 * which would leave that text untranslated in Kannada and Hindi.
 */
class HardcodedTextTest {

    private val java = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    /** Calls whose first string argument is shown to the user. Group 2 is the literal's content. */
    private val patterns = listOf(
        Regex("""\b(Text|MutedText|VerdictChip|StatTile|MeterRow|ScreenFrame)\(\s*"((?:[^"\\]|\\.)*)""""),
        Regex("""(contentDescription)\s*=\s*"((?:[^"\\]|\\.)*)""""),
        Regex("""\b(Image)\([^,]+,\s*"((?:[^"\\]|\\.)*)""""),
        Regex("""(createChooser)\([^,]+,\s*"((?:[^"\\]|\\.)*)""""),
        Regex("""\b(message|error|sealError|clockMessage)\s*=\s*"((?:[^"\\]|\\.)*)""""),
        Regex("""set(ContentTitle|ContentText)\(\s*"((?:[^"\\]|\\.)*)""""),
    )

    /** Words are what need translating; "${spot.location} · ${spot.room}" only arranges data. */
    private fun hasWords(literal: String): Boolean =
        literal.replace(Regex("""\$\{[^}]*\}"""), "").replace(Regex("""\$\w+"""), "").any { it.isLetter() }

    @Test
    fun noUserFacingStringLiterals() {
        val offenders = java.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line ->
                val bad = patterns.any { p -> p.findAll(line).any { hasWords(it.groupValues[2]) } }
                if (bad) "${file.relativeTo(java)}:${i + 1}: ${line.trim()}" else null
            }
        }.toList()
        assertTrue("Move these into res/values/strings.xml:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
