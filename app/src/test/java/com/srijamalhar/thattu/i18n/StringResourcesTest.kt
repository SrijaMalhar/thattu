package com.srijamalhar.thattu.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Keeps English, Kannada and Hindi in step, so a missing or broken translation fails the build
 * instead of showing up as English (or a crash) on someone's phone.
 */
class StringResourcesTest {

    private val main: File = listOf(File("src/main"), File("app/src/main")).first { File(it, "res").isDirectory }
    private val res = File(main, "res")
    private val english = parse("values")
    private val translations = mapOf(
        "kn" to Translation(parse("values-kn"), '\u0C80'..'\u0CFF', "Kannada"),
        "hi" to Translation(parse("values-hi"), '\u0900'..'\u097F', "Devanagari"),
    )

    /** Keys that are the same in every language: the brand name in Hindi, kept in Latin letters. */
    private val sameInScript = mapOf("hi" to setOf("app_name"))

    @Test
    fun everyLanguageHasEveryString() {
        val wanted = english.filterValues { it.translatable }.keys
        for ((tag, t) in translations) {
            val missing = wanted - t.strings.keys
            val extra = t.strings.keys - wanted
            assertTrue("values-$tag is missing: ${missing.sorted()}", missing.isEmpty())
            assertTrue("values-$tag has keys English doesn't (or that are marked untranslatable): ${extra.sorted()}", extra.isEmpty())
        }
    }

    @Test
    fun placeholdersMatchEnglish() {
        val problems = ArrayList<String>()
        for ((tag, t) in translations) {
            for ((key, entry) in t.strings) {
                val want = english[key]?.placeholders() ?: continue
                entry.texts.forEach { text ->
                    val got = placeholders(text)
                    if (got != want) problems += "$tag/$key has $got, English has $want: $text"
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun translationsAreWrittenInTheirOwnScript() {
        val problems = ArrayList<String>()
        for ((tag, t) in translations) {
            for ((key, entry) in t.strings) {
                if (key in sameInScript[tag].orEmpty()) continue
                entry.texts.filter { text -> text.none { it in t.script } }
                    .forEach { problems += "$tag/$key has no ${t.scriptName} letters, so it was probably left in English: $it" }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun noEmDashesStrayPercentsOrBareApostrophes() {
        val all = listOf("en" to english) + translations.map { it.key to it.value.strings }
        val problems = ArrayList<String>()
        for ((tag, strings) in all) {
            for ((key, entry) in strings) {
                for (text in entry.texts) {
                    if ('\u2014' in text) problems += "$tag/$key has an em dash"
                    if (PLACEHOLDER.replace(text, "").contains('%')) problems += "$tag/$key has a % that is not %% or a placeholder"
                    if (Regex("""(?<!\\)'""").containsMatchIn(text)) problems += "$tag/$key has an apostrophe without a backslash"
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun everyResourceTheCodeUsesExists() {
        val code = sources()
        val used = Regex("""R\.(string|plurals)\.(\w+)""").findAll(code).map { it.groupValues[2] }.toSet()
        val missing = used - english.keys
        assertTrue("Used in code but not in values/strings.xml: ${missing.sorted()}", missing.isEmpty())
    }

    @Test
    fun everyEnglishStringIsUsed() {
        val code = sources() + File(main, "AndroidManifest.xml").readText() +
            res.walkTopDown().filter { it.extension == "xml" && !it.path.contains("values") }.joinToString("") { it.readText() }
        val unused = english.keys.filter { key -> !Regex("""(R\.(string|plurals)\.|@string/)$key\b""").containsMatchIn(code) }
        assertTrue("Defined but never used (delete them, or use them): ${unused.sorted()}", unused.isEmpty())
    }

    @Test
    fun theSystemLanguageListOffersExactlyTheTranslatedLanguages() {
        val config = File(res, "xml/locales_config.xml").readText()
        val offered = Regex("""android:name="([\w-]+)"""").findAll(config).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("en") + translations.keys, offered)
    }

    private fun sources(): String =
        File(main, "java").walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }

    private class Entry(val texts: List<String>, val translatable: Boolean) {
        /** The English placeholders; for plurals, those of the "other" form, which every item must match. */
        fun placeholders(): Set<String> = placeholders(texts.last())
    }

    private class Translation(val strings: Map<String, Entry>, val script: CharRange, val scriptName: String)

    private fun parse(folder: String): Map<String, Entry> {
        val file = File(res, "$folder/strings.xml")
        assertTrue("$file is missing", file.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val out = LinkedHashMap<String, Entry>()
        val strings = doc.getElementsByTagName("string")
        for (i in 0 until strings.length) {
            val e = strings.item(i) as Element
            out[e.getAttribute("name")] = Entry(listOf(e.textContent), e.getAttribute("translatable") != "false")
        }
        val plurals = doc.getElementsByTagName("plurals")
        for (i in 0 until plurals.length) {
            val e = plurals.item(i) as Element
            val items = e.getElementsByTagName("item")
            val forms = (0 until items.length).map { items.item(it) as Element }
            val quantities = forms.map { it.getAttribute("quantity") }
            assertTrue("$folder/${e.getAttribute("name")} needs an \"other\" form", "other" in quantities)
            // "other" last, so Entry.placeholders() reads it.
            out[e.getAttribute("name")] = Entry(forms.sortedBy { it.getAttribute("quantity") == "other" }.map { it.textContent }, true)
        }
        return out
    }

    private companion object {
        val PLACEHOLDER = Regex("""%%|%\d+\$[-#+ 0,(]*\d*(\.\d+)?[sdfx]""")

        fun placeholders(text: String): Set<String> =
            PLACEHOLDER.findAll(text).map { it.value }.filter { it != "%%" }.toSet()
    }
}
