package com.srijamalhar.thattu.core.rera

import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.slope.DrainFall
import com.srijamalhar.thattu.core.vision.CrackCategory
import java.util.Locale
import kotlin.math.abs

/** Who and what the letters are about. Blank fields become bracketed placeholders. */
data class FlatDetails(
    val ownerName: String = "",
    val flat: String = "",
    val project: String = "",
    val reraRegistration: String = "",
    val builder: String = "",
)

/**
 * Drafts the RERA 14(3) defect notice and, once the 30 days have lapsed without a verified repair,
 * a complaint to K-RERA. Drafts only: the user reviews them before sending.
 */
object ReraLetters {

    const val HOLLOW_THRESHOLD = 0.7

    /** One plain sentence per defect found in the evidence. */
    fun defects(records: List<EvidenceRecord>): List<String> = records.mapNotNull { r ->
        val m = r.measurement ?: return@mapNotNull null
        when {
            r.kind == TestKind.TAP && m.value >= HOLLOW_THRESHOLD ->
                "Hollow-sounding tile: ${r.location}, ${r.room} (hollow probability ${pct(m.value)})."
            r.kind == TestKind.DRAIN && m.value < 0 ->
                "Floor falls away from the drain: ${r.location}, ${r.room} (${mm(abs(m.value))} mm per metre the wrong way)."
            r.kind == TestKind.DRAIN && m.value < DrainFall.DEFAULT_MINIMUM_MM_PER_M ->
                "Floor too flat to drain: ${r.location}, ${r.room} (${mm(m.value)} mm per metre toward the drain)."
            r.kind == TestKind.CRACK && m.value >= 0.1 ->
                "Crack: ${r.location}, ${r.room} (${mm(m.value)} mm at its widest, ${CrackCategory.of(m.value).label.lowercase()})."
            r.kind == TestKind.PONDING && m.value >= 1.0 ->
                "Water pools instead of reaching the drain: ${r.location}, ${r.room}."
            else -> null
        }
    }

    fun notice(details: FlatDetails, claim: DefectClaim, records: List<EvidenceRecord>, evidenceHead: String): String = """
        |To: ${or(details.builder, "Promoter / builder name")}
        |Project: ${or(details.project, "Project name")}, RERA registration ${or(details.reraRegistration, "number")}
        |Flat: ${or(details.flat, "Flat no.")}
        |Date: ${claim.noticeServedOn}
        |
        |Subject: Notice of defects under Section 14(3) of the Real Estate
        |(Regulation and Development) Act, 2016
        |
        |I took possession of the above flat on ${claim.possessionOn}. An inspection
        |recorded the following defects:
        |
        |${numbered(records)}
        |
        |Each finding was recorded with its time, location, method and a SHA-256 hash,
        |sealed under evidence head ${evidenceHead.take(32)}.
        |
        |Under Section 14(3), I request that these defects be rectified free of charge
        |within 30 days, that is by ${claim.repairDueOn}.
        |
        |${or(details.ownerName, "Your name")}
    """.trimMargin()

    fun complaint(details: FlatDetails, claim: DefectClaim, records: List<EvidenceRecord>, evidenceHead: String): String = """
        |DRAFT COMPLAINT: Karnataka Real Estate Regulatory Authority
        |
        |Complainant: ${or(details.ownerName, "Your name")}, allottee of ${or(details.flat, "Flat no.")},
        |${or(details.project, "Project name")}, RERA registration ${or(details.reraRegistration, "number")}
        |Respondent: ${or(details.builder, "Promoter / builder name")}
        |
        |1. I took possession of the flat on ${claim.possessionOn}.
        |2. On ${claim.noticeServedOn} I served a defect notice under Section 14(3) of the
        |   Real Estate (Regulation and Development) Act, 2016.
        |3. The 30-day period for rectification ended on ${claim.repairDueOn}.${rescanLine(claim)}
        |
        |Defects:
        |${numbered(records)}
        |
        |Evidence: signed inspection records, evidence head ${evidenceHead.take(32)}.
        |The sealed report and its QR code are attached.
        |
        |Relief sought: rectification of the defects, or compensation as provided
        |under Section 14(3).
        |
        |This is a draft to help you; review it before filing. It is not legal advice.
    """.trimMargin()

    private fun numbered(records: List<EvidenceRecord>): String {
        val lines = defects(records)
        return if (lines.isEmpty()) "[No defects recorded yet.]" else lines.mapIndexed { i, l -> "${i + 1}. $l" }.joinToString("\n")
    }

    private fun rescanLine(claim: DefectClaim): String =
        if (claim.rescan == RescanResult.NOT_FIXED && claim.rescanOn != null) {
            "\n   A re-scan on ${claim.rescanOn} found the defects still present."
        } else {
            ""
        }

    private fun or(value: String, placeholder: String) = value.ifBlank { "[$placeholder]" }
    private fun pct(x: Double) = "${(x * 100).toInt()}%"
    private fun mm(x: Double) = String.format(Locale.ROOT, "%.1f", x)
}
