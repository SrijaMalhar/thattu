package com.srijamalhar.thattu.core.qa

import com.srijamalhar.thattu.core.evidence.EvidenceChain
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.inspection.RoomPlan
import com.srijamalhar.thattu.core.inspection.Severity
import java.time.Instant

/**
 * Builder QA mode (spec A6): a builder's QA team inspects a batch of units before handover and tracks
 * each one to "ready". The CSV is what their site office already lives in, so it must survive a round
 * trip through a spreadsheet without losing a field.
 */
enum class UnitStatus { NOT_STARTED, IN_PROGRESS, REWORK, READY }

data class QaUnit(
    val id: String,
    val tower: String,
    val flat: String,
    val status: UnitStatus,
    val defects: Int,
    val checks: Int,
    val worstRoom: String?,
    val lastInspected: Instant?,
    /** Chain head of the unit's sealed evidence, so a CSV row can be traced to its proof. */
    val evidenceHead: String?,
    val notes: String,
)

object BuilderQa {

    private val FINDINGS = setOf(TestKind.TAP, TestKind.SLOPE, TestKind.DRAIN, TestKind.PONDING, TestKind.CRACK, TestKind.DAMP)

    /** One unit's row from its evidence: the latest reading per spot counts, so a fixed defect drops out. */
    fun summarise(id: String, tower: String, flat: String, records: List<EvidenceRecord>, notes: String = ""): QaUnit {
        val findings = records.filter { it.kind in FINDINGS }
        val latest = findings.groupBy { Triple(it.room, it.location, it.kind) }.values.map { it.maxBy { r -> r.capturedAt } }
        val defects = latest.filter { RoomPlan.severity(it) == Severity.DEFECT }
        val checks = latest.count { RoomPlan.severity(it) == Severity.CHECK }
        val repaired = findings.size > latest.size // something was re-scanned
        val status = when {
            findings.isEmpty() -> UnitStatus.NOT_STARTED
            defects.isNotEmpty() -> if (repaired) UnitStatus.REWORK else UnitStatus.IN_PROGRESS
            checks > 0 -> UnitStatus.IN_PROGRESS
            else -> UnitStatus.READY
        }
        return QaUnit(
            id = id, tower = tower, flat = flat, status = status, defects = defects.size, checks = checks,
            worstRoom = defects.groupBy { it.room }.maxByOrNull { it.value.size }?.key,
            lastInspected = records.maxOfOrNull { it.capturedAt },
            evidenceHead = records.takeIf { it.isNotEmpty() }?.let { EvidenceChain(it).head },
            notes = notes,
        )
    }

    data class Progress(val total: Int, val ready: Int, val rework: Int, val notStarted: Int, val defects: Int)

    fun progress(units: List<QaUnit>) = Progress(
        total = units.size,
        ready = units.count { it.status == UnitStatus.READY },
        rework = units.count { it.status == UnitStatus.REWORK },
        notStarted = units.count { it.status == UnitStatus.NOT_STARTED },
        defects = units.sumOf { it.defects },
    )

    val HEADER = listOf("unit_id", "tower", "flat", "status", "defects", "checks", "worst_room", "last_inspected", "evidence_head", "notes")

    /** RFC 4180 CSV, CRLF line ends, every text field quoted only when it needs to be. */
    fun toCsv(units: List<QaUnit>): String = buildString {
        append(HEADER.joinToString(",")).append("\r\n")
        for (u in units) {
            val cells = listOf(u.id, u.tower, u.flat, u.status.name, u.defects.toString(), u.checks.toString(), u.worstRoom.orEmpty(),
                u.lastInspected?.toString().orEmpty(), u.evidenceHead.orEmpty(), u.notes)
            append(cells.joinToString(",") { quote(it) }).append("\r\n")
        }
    }

    /** Reads a CSV written by [toCsv], or edited in a spreadsheet: columns found by header, extra columns ignored. */
    fun fromCsv(text: String): List<QaUnit> {
        val rows = parse(text.removePrefix("\uFEFF")).filter { row -> row.any { it.isNotEmpty() } }
        if (rows.isEmpty()) return emptyList()
        val col = rows.first().withIndex().associate { (i, h) -> h.trim().lowercase() to i }
        require(HEADER.take(4).all { it in col }) { "missing columns: ${HEADER.take(4).filter { it !in col }}" }
        fun List<String>.at(name: String) = col[name]?.let { getOrNull(it) }.orEmpty()
        return rows.drop(1).map { r ->
            QaUnit(
                id = r.at("unit_id"),
                tower = r.at("tower"),
                flat = r.at("flat"),
                status = UnitStatus.valueOf(r.at("status").trim().uppercase()),
                defects = r.at("defects").trim().toIntOrNull() ?: 0,
                checks = r.at("checks").trim().toIntOrNull() ?: 0,
                worstRoom = r.at("worst_room").ifEmpty { null },
                lastInspected = r.at("last_inspected").ifEmpty { null }?.let(Instant::parse),
                evidenceHead = r.at("evidence_head").ifEmpty { null },
                notes = r.at("notes"),
            )
        }
    }

    private fun quote(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' } || s != s.trim() || s.startsWith("=") || s.startsWith("+") || s.startsWith("-") || s.startsWith("@")) {
            // Leading = + - @ is quoted with a tab-free prefix check so a spreadsheet does not run it as a formula.
            "\"" + (if (s.firstOrNull() in FORMULA) "'" else "") + s.replace("\"", "\"\"") + "\""
        } else s

    private val FORMULA = setOf('=', '+', '-', '@')

    private fun parse(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { cell.append('"'); i++ }
                c == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
                !quoted && c == ',' -> { row += unguard(cell.toString()); cell.clear() }
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    row += unguard(cell.toString()); cell.clear(); rows += row; row = ArrayList()
                }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += unguard(cell.toString()); rows += row }
        return rows
    }

    // Undo the formula guard added by quote(), so the round trip is exact.
    private fun unguard(s: String) = if (s.length > 1 && s[0] == '\'' && s[1] in FORMULA) s.substring(1) else s
}
