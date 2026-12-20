package com.srijamalhar.thattu.core.report

import com.srijamalhar.thattu.core.evidence.AttestationReport
import com.srijamalhar.thattu.core.evidence.EvidenceChain
import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.KeySecurityLevel
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.inspection.RoomPlan
import com.srijamalhar.thattu.core.inspection.Severity
import com.srijamalhar.thattu.core.rera.FlatDetails
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.roundToInt

/**
 * One flat report (spec item A2): the whole snag list, worst first, room by room, with the seal and the
 * attestation summary, laid out as plain data. The app draws it into a PDF; the content is decided and
 * tested here. It is written in English, like the signed records and the RERA complaint it supports.
 *
 * The PDF is a readable view. The proof is the .thattu.json file next to it and the QR on page one:
 * the web verifier recomputes the chain from the file, so editing either one is caught.
 */
data class FlatReport(
    val title: String,
    val details: List<Pair<String, String>>,
    val defects: Int,
    val checks: Int,
    val fine: Int,
    val rooms: List<Room>,
    val trust: List<String>,
    val sealPayload: String,
    val verifyUrl: String,
) {
    data class Room(val name: String, val items: List<Item>)

    data class Item(
        val severity: Severity,
        val what: String,
        val where: String,
        val reading: String,
        val date: String,
        val hash: String,
    )

    companion object {
        const val VERIFY_URL = "https://srijamalhar.github.io/thattu/verify.html"

        /** Kinds that are findings. Notes (time anchors) and bare photos are evidence, not snags. */
        private val FINDINGS = setOf(TestKind.TAP, TestKind.SLOPE, TestKind.DRAIN, TestKind.PONDING, TestKind.CRACK, TestKind.DAMP)

        fun build(
            records: List<EvidenceRecord>,
            sealPayload: String,
            flat: FlatDetails = FlatDetails(),
            attestation: AttestationReport? = null,
        ): FlatReport {
            val chain = EvidenceChain(records)
            val findings = records.filter { it.kind in FINDINGS }
            val bySeverity = findings.groupBy { RoomPlan.severity(it) }
            val rooms = findings.groupBy { it.room }
                .map { (room, rs) ->
                    Room(
                        room,
                        rs.sortedWith(compareBy<EvidenceRecord> { RoomPlan.severity(it).ordinal }.thenBy { it.capturedAt })
                            .map { item(it) },
                    )
                }
                // Rooms with the most defects first, so the first page is the one that matters.
                .sortedWith(compareByDescending<Room> { r -> r.items.count { it.severity == Severity.DEFECT } }.thenBy { it.name })

            val anchors = records.count { it.kind == TestKind.NOTE }
            val trust = buildList {
                add(if (chain.firstBrokenLink() == null) "Evidence chain intact: ${records.size} records, each linked by SHA-256 to the one before." else "Evidence chain BROKEN at record ${chain.firstBrokenLink()!! + 1}.")
                add("Chain head: ${chain.head}")
                attestation?.let { a ->
                    val level = when (a.keyLevel) {
                        KeySecurityLevel.STRONGBOX -> "a StrongBox secure chip"
                        KeySecurityLevel.TEE -> "the phone's trusted execution environment"
                        KeySecurityLevel.SOFTWARE -> "software only"
                        KeySecurityLevel.UNKNOWN -> "an unknown keystore"
                    }
                    val root = if (a.rootTrusted) "attested by a Google hardware root" else "NOT attested by a Google root"
                    add("Sealing key held in $level, $root; verified boot ${a.verifiedBoot.name.lowercase(Locale.ROOT)}.")
                }
                if (anchors > 0) add("Phone clock checked against trusted time $anchors time(s).")
                add("To verify: open $VERIFY_URL and load the .thattu.json file sent with this PDF, or scan the QR.")
            }
            val details = listOf(
                "Owner" to flat.ownerName,
                "Flat" to flat.flat,
                "Project" to flat.project,
                "RERA registration" to flat.reraRegistration,
                "Builder" to flat.builder,
            ).filter { it.second.isNotBlank() } + listOfNotNull(
                records.minOfOrNull { it.capturedAt }?.let { first ->
                    val last = records.maxOf { it.capturedAt }
                    "Inspected" to listOf(first, last).map { it.atZone(ZoneOffset.UTC).toLocalDate().toString() }.distinct().joinToString(" to ")
                },
                records.firstOrNull()?.let { "Device" to "${it.device}, Thattu ${it.appVersion}" },
            )
            return FlatReport(
                title = "Thattu flat inspection report",
                details = details,
                defects = bySeverity[Severity.DEFECT].orEmpty().size,
                checks = bySeverity[Severity.CHECK].orEmpty().size,
                fine = bySeverity[Severity.OK].orEmpty().size,
                rooms = rooms,
                trust = trust,
                sealPayload = sealPayload,
                verifyUrl = VERIFY_URL,
            )
        }

        private fun item(r: EvidenceRecord) = Item(
            severity = RoomPlan.severity(r),
            what = when (r.kind) {
                TestKind.TAP -> "Tile tap test"
                TestKind.SLOPE, TestKind.DRAIN -> "Floor slope to drain"
                TestKind.PONDING -> "Ponding test"
                TestKind.CRACK -> "Crack width"
                TestKind.DAMP -> "Damp"
                else -> r.kind.name.lowercase(Locale.ROOT)
            },
            where = r.location,
            reading = reading(r),
            date = r.capturedAt.atZone(ZoneOffset.UTC).toLocalDate().toString(),
            hash = EvidenceHash.of(r).take(12),
        )

        /** A reading a builder understands, from the record's measurement. */
        fun reading(r: EvidenceRecord): String {
            val m = r.measurement ?: return "-"
            return when (m.unit) {
                "p_hollow" -> "${(m.value * 100).roundToInt()}% likely hollow"
                "ponds" -> if (m.value >= 0.5) "water ponds away from the drain" else "water reaches the drain"
                "mm" -> String.format(Locale.ROOT, "%.1f mm wide", m.value)
                "mm/m" -> if (m.value >= 0) String.format(Locale.ROOT, "falls %.1f mm/m to the drain", m.value)
                else String.format(Locale.ROOT, "falls %.1f mm/m AWAY from the drain", -m.value)
                else -> String.format(Locale.ROOT, "%.3g %s", m.value, m.unit)
            }
        }
    }
}
