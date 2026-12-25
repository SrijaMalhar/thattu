package com.srijamalhar.thattu.core.evidence

import com.srijamalhar.thattu.core.model.MiniJson
import java.time.Instant
import java.util.Base64

/** Everything a reviewer needs in one file: what each check found. */
data class BundleCheck(
    val records: Int,
    /** Index of the first broken link, or null when every link holds. */
    val firstBrokenLink: Int?,
    /** The seal's signature is valid under the key it carries. */
    val sealValid: Boolean,
    /** The records still hash to the head the seal signed. */
    val headMatches: Boolean,
    /** Null when the bundle carries no attestation chain. */
    val attestation: AttestationReport?,
    val clockIssues: List<ClockIssue>,
    /** Every witness co-sign in the records, re-verified. */
    val witnesses: List<WitnessCheck> = emptyList(),
) {
    /** The seal key plus each valid witness key of its own: "2 independent keys" once one person co-signs. */
    val independentKeys: Int get() = Witness.independentKeys(witnesses)

    /** The records are exactly what was sealed. Says nothing yet about whose key sealed them. */
    val intact: Boolean get() = firstBrokenLink == null && sealValid && headMatches
}

/**
 * A shareable report file: every record in canonical JSON, the QR seal, and the seal key's attestation
 * certificates. Anyone can recompute the chain, check the signature and check the key, offline, here
 * or with docs/verify.html in a browser.
 *
 * {"format":"thattu-report-1","seal":"thattu1:…","records":[{…canonical…}],"attestation":["base64 DER",…]}
 */
object ReportBundle {

    const val FORMAT = "thattu-report-1"

    fun encode(
        records: List<EvidenceRecord>,
        seal: ReportSeal,
        attestationChain: List<ByteArray>,
        witnessAttestation: Map<String, List<ByteArray>> = emptyMap(),
    ): String =
        buildString {
            append("{\"format\":\"").append(FORMAT).append("\",")
            append("\"seal\":").append(CanonicalJson.str(seal.toQrPayload())).append(',')
            append("\"records\":[").append(records.joinToString(",") { CanonicalJson.encode(it) }).append("],")
            append("\"attestation\":[")
            append(attestationChain.joinToString(",") { "\"" + Base64.getEncoder().encodeToString(it) + "\"" })
            append("]")
            if (witnessAttestation.isNotEmpty()) {
                // Only written when someone co-signed, so older bundles stay byte-identical.
                append(",\"witness_attestation\":{")
                append(witnessAttestation.entries.sortedBy { it.key }.joinToString(",") { (fp, certs) ->
                    "\"" + fp + "\":[" + certs.joinToString(",") { "\"" + Base64.getEncoder().encodeToString(it) + "\"" } + "]"
                })
                append("}")
            }
            append("}")
        }

    class Decoded(
        val records: List<EvidenceRecord>,
        val seal: ReportSeal,
        val attestationChain: List<ByteArray>,
        val witnessAttestation: Map<String, List<ByteArray>> = emptyMap(),
    )

    /** Null for anything that is not a well-formed report bundle. */
    fun decode(text: String): Decoded? = runCatching {
        @Suppress("UNCHECKED_CAST")
        val root = MiniJson.parse(text) as Map<String, Any?>
        require(root["format"] == FORMAT) { "not a $FORMAT bundle" }
        val seal = ReportSeal.fromQrPayload(root["seal"] as String) ?: error("bad seal")
        val records = (root["records"] as List<*>).map { record(it as Map<*, *>) }
        val chain = (root["attestation"] as List<*>? ?: emptyList<Any>()).map { Base64.getDecoder().decode(it as String) }
        val witnesses = (root["witness_attestation"] as Map<*, *>? ?: emptyMap<Any, Any>()).entries.associate { (k, v) ->
            k as String to (v as List<*>).map { Base64.getDecoder().decode(it as String) }
        }
        Decoded(records, seal, chain, witnesses)
    }.getOrNull()

    fun check(bundle: Decoded, now: Instant = Instant.now()): BundleCheck {
        val chain = EvidenceChain(bundle.records)
        return BundleCheck(
            records = bundle.records.size,
            firstBrokenLink = chain.firstBrokenLink(),
            sealValid = bundle.seal.isValid(),
            headMatches = chain.head == bundle.seal.headHash,
            attestation = bundle.attestationChain.takeIf { it.isNotEmpty() }?.let { KeyAttestation.verify(it, bundle.seal.publicKeyDer, now) },
            clockIssues = ClockCheck.inspect(bundle.records, now),
            witnesses = Witness.check(bundle.records, bundle.seal.publicKeyDer, bundle.witnessAttestation, now),
        )
    }

    private fun record(m: Map<*, *>): EvidenceRecord {
        fun s(k: String) = m[k] as String
        fun d(k: String) = (m[k] as Number).toDouble()
        val measurement = (m["measurement"] as Map<*, *>?)?.let { Measurement((it["value"] as Number).toDouble(), it["unit"] as String) }
        return EvidenceRecord(
            id = s("id"),
            capturedAt = Instant.parse(s("captured_at")),
            room = s("room"),
            location = s("location"),
            kind = TestKind.valueOf(s("kind")),
            measurement = measurement,
            method = s("method"),
            calibration = m["calibration"] as String?,
            measurementConfidence = d("measurement_confidence"),
            defectConfidence = d("defect_confidence"),
            mediaSha256 = (m["media_sha256"] as List<*>).map { it as String },
            device = s("device"),
            appVersion = s("app_version"),
            previousHash = s("previous_hash"),
        )
    }
}
