package com.srijamalhar.thattu.core.explain

import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.ZoneOffset

/**
 * The fact firewall for any language model that talks about a report (spec item E3).
 *
 * "The model may reword, never re-fact." Every number, date and hash in generated text must trace back
 * to a sealed record, to a count over those records, or to the statute. Anything else is rejected, so
 * the caller can regenerate. Each accepted claim carries where it came from, so a screen can render it
 * as a chip that opens the record behind it.
 *
 * This is stricter than the web notice guard (docs/demo/notice.js), which only checks that the
 * original dates and head survived: the firewall also catches numbers the model *added* or *changed*.
 * Kannada and Devanagari digits are read as the same numbers, so a translation cannot hide a change.
 */
object FactFirewall {

    /** Where an accepted claim came from. [recordId] is set when one record backs it. */
    data class Source(val kind: Kind, val recordId: String? = null) {
        enum class Kind { MEASUREMENT, DATE, HASH, COUNT, STATUTE }
    }

    data class Claim(val text: String, val source: Source?)

    data class Result(val claims: List<Claim>) {
        val unsupported: List<String> get() = claims.filter { it.source == null }.map { it.text }
        val accepted: Boolean get() = unsupported.isEmpty()
    }

    /**
     * Numbers the law itself supplies: RERA Section 14(3), the 30-day repair window, the 5-year
     * liability period, the 2016 Act. A model may say these without a record behind them.
     */
    val STATUTE: Set<String> = setOf("14", "3", "30", "5", "2016")

    private val DATE = Regex("""\b\d{4}-\d{2}-\d{2}\b""")
    private val HEX = Regex("""\b[0-9a-f]{8,64}\b""")
    private val NUMBER = Regex("""(?<![\w.])\d+(?:\.\d+)?(?![\w])""")

    /** Every fact a model may state about these records, with its source. */
    fun allowed(records: List<EvidenceRecord>): Map<String, Source> {
        val out = LinkedHashMap<String, Source>()
        for (s in STATUTE) out[s] = Source(Source.Kind.STATUTE)
        out[records.size.toString()] = Source(Source.Kind.COUNT)
        out[records.count { it.defectConfidence >= 0.7 }.toString()] = Source(Source.Kind.COUNT)
        records.map { it.room }.distinct().size.let { out.putIfAbsent(it.toString(), Source(Source.Kind.COUNT)) }
        for (r in records) {
            out.putIfAbsent(r.capturedAt.atZone(ZoneOffset.UTC).toLocalDate().toString(), Source(Source.Kind.DATE, r.id))
            out.putIfAbsent(EvidenceHash.of(r), Source(Source.Kind.HASH, r.id))
            val m = r.measurement ?: continue
            for (form in numberForms(m.value, m.unit)) out.putIfAbsent(form, Source(Source.Kind.MEASUREMENT, r.id))
            for (form in numberForms(r.defectConfidence, "p")) out.putIfAbsent(form, Source(Source.Kind.MEASUREMENT, r.id))
        }
        return out
    }

    fun check(text: String, records: List<EvidenceRecord>): Result {
        val allowed = allowed(records)
        val hashes = allowed.filterValues { it.kind == Source.Kind.HASH }
        var rest = normaliseDigits(text)
        val claims = ArrayList<Claim>()

        DATE.findAll(rest).forEach { claims += Claim(it.value, allowed[it.value]?.takeIf { s -> s.kind == Source.Kind.DATE }) }
        rest = DATE.replace(rest, " ")

        // A hash may be quoted by any prefix of 8 or more characters, as the QR and notice do.
        HEX.findAll(rest).filter { m -> m.value.any { it.isLetter() } || m.value.length >= 16 }.forEach { m ->
            val hit = hashes.entries.firstOrNull { it.key.startsWith(m.value) }?.value
            claims += Claim(m.value, hit)
        }
        rest = HEX.replace(rest) { m -> if (m.value.any { it.isLetter() } || m.value.length >= 16) " " else m.value }

        NUMBER.findAll(rest).forEach { claims += Claim(it.value, allowed[canonical(it.value)]) }
        return Result(claims)
    }

    /** The ways a model may write one measured value: as stored, rounded, or as a percentage, without its sign. */
    internal fun numberForms(value: Double, unit: String): Set<String> {
        val out = LinkedHashSet<String>()
        // Signs are words in prose ("0.42 degrees away from the drain"), so the magnitude is the claim.
        val bd = BigDecimal.valueOf(kotlin.math.abs(value))
        for (dp in 0..3) out += canonical(bd.setScale(dp, RoundingMode.HALF_UP).toPlainString())
        if (unit.startsWith("p") || value in 0.0..1.0) {
            val pct = bd.multiply(BigDecimal(100))
            for (dp in 0..1) out += canonical(pct.setScale(dp, RoundingMode.HALF_UP).toPlainString())
        }
        return out
    }

    /** "2.50" and "2.5" are the same claim; "007" is "7". */
    internal fun canonical(number: String): String =
        runCatching { BigDecimal(number).stripTrailingZeros().toPlainString() }.getOrDefault(number)

    /** Kannada ೦-೯ and Devanagari ०-९ digits become ASCII, so a translated number is still checked. */
    internal fun normaliseDigits(text: String): String = buildString(text.length) {
        for (c in text) {
            append(
                when (c) {
                    in '\u0CE6'..'\u0CEF' -> '0' + (c - '\u0CE6')
                    in '\u0966'..'\u096F' -> '0' + (c - '\u0966')
                    else -> c
                },
            )
        }
    }
}
