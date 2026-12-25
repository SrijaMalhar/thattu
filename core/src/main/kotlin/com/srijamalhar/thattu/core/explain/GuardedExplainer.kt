package com.srijamalhar.thattu.core.explain

import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.inspection.RoomPlan
import com.srijamalhar.thattu.core.inspection.Severity
import com.srijamalhar.thattu.core.report.FlatReport
import java.time.ZoneOffset

/**
 * Any text generator that can run on the phone: Gemini Nano through AICore, a Gemma model through
 * LiteRT on the NPU, or nothing at all. Returns null when it is not available or fails.
 */
interface LanguageModel {
    val name: String
    fun generate(prompt: String): String?
}

/**
 * Plain-language explanation of a flat's findings that never invents a fact.
 *
 * Tries each on-device model in order (best first, as DeviceReadiness ranks them). Every answer goes
 * through [FactFirewall]: one number, date or hash that is not in the sealed records and the answer is
 * thrown away and the next model, or a second attempt, gets the turn. If nothing passes, the rule-built
 * [TemplateExplainer] answers, which passes the firewall by construction. So the feature works in
 * airplane mode on any phone today, and gets more natural on a phone with Gemini Nano or an NPU model.
 */
class GuardedExplainer(private val models: List<LanguageModel>, private val attemptsPerModel: Int = 2) {

    data class Rejection(val model: String, val unsupported: List<String>)

    data class Explanation(val text: String, val engine: String, val rejections: List<Rejection>) {
        val fromModel: Boolean get() = engine != TemplateExplainer.ENGINE
    }

    fun explain(records: List<EvidenceRecord>, language: String = "English"): Explanation {
        val prompt = ExplainPrompt.build(records, language)
        val rejections = ArrayList<Rejection>()
        for (model in models) {
            repeat(attemptsPerModel) {
                val text = runCatching { model.generate(prompt) }.getOrNull()?.trim()
                if (text.isNullOrEmpty()) return@repeat
                val check = FactFirewall.check(text, records)
                if (check.accepted) return Explanation(text, model.name, rejections)
                rejections += Rejection(model.name, check.unsupported)
            }
        }
        return Explanation(TemplateExplainer.explain(records), TemplateExplainer.ENGINE, rejections)
    }
}

/** The facts a model may use, one per line, worst first. Small enough for a 2B to 4B model's context. */
object ExplainPrompt {

    fun facts(records: List<EvidenceRecord>): List<String> = findings(records)
        .sortedByDescending { it.defectConfidence }
        .take(MAX_FACTS)
        .map { r -> "${r.room}: ${label(r.kind)}, ${FlatReport.reading(r)}, ${RoomPlan.severity(r).name.lowercase()}, ${day(r)}" }

    fun build(records: List<EvidenceRecord>, language: String): String = buildString {
        appendLine("You explain a home inspection to a flat buyer in $language, in 3 to 5 short sentences.")
        appendLine("Use only the facts below. Do not add, round or change any number or date. Do not guess causes or costs.")
        appendLine("Say what to ask the builder to fix first. Mention that RERA Section 14(3) makes the builder fix defects within 30 days.")
        appendLine("Defects found: ${records.count { it.defectConfidence >= RoomPlan.DEFECT_AT }}")
        appendLine("Facts:")
        facts(records).forEach { appendLine("- $it") }
    }

    internal const val MAX_FACTS = 8
}

/** The offline fallback: sentences assembled only from record values, so every fact traces back. */
object TemplateExplainer {

    const val ENGINE = "rules"

    fun explain(records: List<EvidenceRecord>): String {
        val found = findings(records)
        if (found.isEmpty()) return "Nothing has been tested yet. Tap a tile or check a floor slope to start."
        val defects = found.filter { RoomPlan.severity(it) == Severity.DEFECT }.sortedByDescending { it.defectConfidence }
        val checks = found.filter { RoomPlan.severity(it) == Severity.CHECK }
        return buildString {
            if (defects.isEmpty()) {
                append("No clear defects so far.")
            } else {
                val worstRoom = defects.groupBy { it.room }.maxByOrNull { it.value.size }!!.key
                append("${countWord(records.count { it.defectConfidence >= RoomPlan.DEFECT_AT })} need fixing before handover, and the ${worstRoom.lowercase()} is the worst room.")
                defects.take(3).forEach { r ->
                    append(" In the ${r.room.lowercase()}, the ${label(r.kind)} showed ${FlatReport.reading(r)} on ${day(r)}.")
                }
                append(" Ask the builder to fix these first. Under RERA Section 14(3) they must repair defects within 30 days of your written notice.")
            }
            if (checks.isNotEmpty()) append(" A few more readings are borderline, so test those spots again.")
        }
    }

    // Spelled out so the count is a word, and kept as a digit only when the firewall can trace it.
    private fun countWord(n: Int) = when (n) {
        1 -> "One finding"
        else -> "$n findings"
    }
}

private val FINDINGS = setOf(TestKind.TAP, TestKind.SLOPE, TestKind.DRAIN, TestKind.PONDING, TestKind.CRACK, TestKind.DAMP)

private fun findings(records: List<EvidenceRecord>) = records.filter { it.kind in FINDINGS }

private fun label(kind: TestKind) = when (kind) {
    TestKind.TAP -> "tile tap test"
    TestKind.SLOPE -> "floor slope check"
    TestKind.DRAIN -> "drain slope check"
    TestKind.PONDING -> "water test"
    TestKind.CRACK -> "crack measurement"
    TestKind.DAMP -> "damp check"
    else -> kind.name.lowercase()
}

private fun day(r: EvidenceRecord) = r.capturedAt.atZone(ZoneOffset.UTC).toLocalDate().toString()
