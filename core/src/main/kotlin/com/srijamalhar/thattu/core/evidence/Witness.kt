package com.srijamalhar.thattu.core.evidence

import com.srijamalhar.thattu.core.model.MiniJson
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.util.Base64

/**
 * Witness co-sign (spec A3): a neighbour, a society officer or the builder's own representative
 * confirms the evidence on their own phone, with their own hardware key.
 *
 * 1. The owner's phone shows the chain head as a QR code ([requestPayload]).
 * 2. The witness's phone scans it, shows what is being confirmed, and signs the head together with the
 *    witness's role ([sign]). It shares back a small file ([encode]) with the signature, its public key
 *    and that key's attestation certificates.
 * 3. The owner's phone checks the file against its current head and appends a WITNESS record
 *    ([record]). The next seal covers it, so removing the witness later breaks the chain.
 *
 * A builder who later says "this defect was faked" now has to explain away two independent hardware
 * keys, one of them belonging to a person who was standing in the flat.
 */
object Witness {

    const val REQUEST_PREFIX = "thattu-witness1"
    const val FORMAT = "thattu-witness-1"
    private const val METHOD_PREFIX = "witness co-sign v1"

    /** What the owner's phone shows as a QR code. */
    fun requestPayload(head: String): String = "$REQUEST_PREFIX:$head"

    /** The head a witness is asked to confirm, or null for any other QR code. */
    fun parseRequest(payload: String): String? {
        val parts = payload.trim().split(":")
        return if (parts.size == 2 && parts[0] == REQUEST_PREFIX && HEX64.matches(parts[1])) parts[1] else null
    }

    /** The exact bytes a witness signs: the head, bound to the role they signed as. */
    fun message(head: String, role: String): ByteArray =
        "$REQUEST_PREFIX:$head:${EvidenceHash.sha256Hex(role.toByteArray(Charsets.UTF_8))}".toByteArray(Charsets.US_ASCII)

    fun sign(head: String, role: String, signer: EvidenceSigner, attestation: List<ByteArray> = emptyList()): WitnessStatement {
        require(HEX64.matches(head)) { "head must be a SHA-256 hex digest" }
        require(role.isNotBlank()) { "a witness says who they are" }
        return WitnessStatement(head, role.trim(), signer.sign(message(head, role.trim())), signer.publicKeyDer, attestation)
    }

    fun isValid(s: WitnessStatement): Boolean = verifySignature(s.publicKeyDer, message(s.head, s.role), s.signature)

    /**
     * The WITNESS record to append, or null when the statement does not fit this chain: a bad signature,
     * a head that is not the current one, or the owner's own key posing as a witness.
     */
    fun record(
        s: WitnessStatement,
        chain: EvidenceChain,
        ownerKeyDer: ByteArray,
        at: Instant,
        device: String,
        appVersion: String,
        id: String = "w-" + EvidenceHash.sha256Hex(s.signature).take(12),
    ): EvidenceRecord? {
        if (!isValid(s) || s.head != chain.head || s.publicKeyDer.contentEquals(ownerKeyDer)) return null
        return EvidenceRecord(
            id = id,
            capturedAt = at,
            room = "Report",
            location = s.role,
            kind = TestKind.WITNESS,
            measurement = null,
            method = "$METHOD_PREFIX; key=${b64(s.publicKeyDer)}; sig=${b64(s.signature)}",
            calibration = null,
            measurementConfidence = 1.0,
            defectConfidence = 0.0,
            mediaSha256 = listOf(fingerprint(s.publicKeyDer)),
            device = device,
            appVersion = appVersion,
            previousHash = s.head,
        )
    }

    /** SHA-256 of the witness key, so a report can name the key without carrying it twice. */
    fun fingerprint(publicKeyDer: ByteArray): String = EvidenceHash.sha256Hex(publicKeyDer)

    /** Every WITNESS record in [records], each re-verified against the head it follows. */
    fun check(records: List<EvidenceRecord>, sealKeyDer: ByteArray, attestations: Map<String, List<ByteArray>> = emptyMap(), now: Instant = Instant.now()): List<WitnessCheck> =
        records.withIndex().filter { it.value.kind == TestKind.WITNESS }.map { (i, r) ->
            val parts = r.method.split("; ").associate { p -> p.substringBefore('=') to p.substringAfter('=', "") }
            val key = parts["key"]?.let { runCatching { unb64(it) }.getOrNull() }
            val sig = parts["sig"]?.let { runCatching { unb64(it) }.getOrNull() }
            val valid = key != null && sig != null && r.method.startsWith(METHOD_PREFIX) &&
                r.mediaSha256.singleOrNull() == fingerprint(key) &&
                verifySignature(key, message(r.previousHash, r.location), sig)
            val fp = key?.let(::fingerprint)
            WitnessCheck(
                index = i,
                role = r.location,
                keyFingerprint = fp,
                valid = valid,
                sameAsSealKey = key != null && key.contentEquals(sealKeyDer),
                attestation = fp?.let { attestations[it] }?.takeIf { it.isNotEmpty() }?.let { KeyAttestation.verify(it, key, now) },
            )
        }

    /** Keys that independently vouch for the report: the seal key plus every valid witness with a key of its own. */
    fun independentKeys(checks: List<WitnessCheck>): Int =
        1 + checks.filter { it.valid && !it.sameAsSealKey }.mapNotNull { it.keyFingerprint }.distinct().size

    fun encode(s: WitnessStatement): String = buildString {
        append("{\"format\":\"").append(FORMAT).append("\",")
        append("\"head\":\"").append(s.head).append("\",")
        append("\"role\":").append(CanonicalJson.str(s.role)).append(',')
        append("\"signature\":\"").append(b64(s.signature)).append("\",")
        append("\"public_key\":\"").append(b64(s.publicKeyDer)).append("\",")
        append("\"attestation\":[").append(s.attestation.joinToString(",") { "\"" + Base64.getEncoder().encodeToString(it) + "\"" }).append("]}")
    }

    fun decode(text: String): WitnessStatement? = runCatching {
        @Suppress("UNCHECKED_CAST")
        val m = MiniJson.parse(text) as Map<String, Any?>
        require(m["format"] == FORMAT)
        val head = m["head"] as String
        require(HEX64.matches(head))
        WitnessStatement(
            head = head,
            role = m["role"] as String,
            signature = unb64(m["signature"] as String),
            publicKeyDer = unb64(m["public_key"] as String),
            attestation = (m["attestation"] as List<*>? ?: emptyList<Any>()).map { Base64.getDecoder().decode(it as String) },
        )
    }.getOrNull()

    private fun verifySignature(keyDer: ByteArray, data: ByteArray, sig: ByteArray): Boolean = runCatching {
        Signature.getInstance(ReportSeal.ALGORITHM).run {
            initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(keyDer)))
            update(data)
            verify(sig)
        }
    }.getOrDefault(false)

    private val HEX64 = Regex("[0-9a-f]{64}")
    private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private fun unb64(s: String) = Base64.getUrlDecoder().decode(s)
}

/** What a witness phone hands back. */
class WitnessStatement(
    val head: String,
    val role: String,
    val signature: ByteArray,
    val publicKeyDer: ByteArray,
    val attestation: List<ByteArray>,
)

data class WitnessCheck(
    val index: Int,
    val role: String,
    val keyFingerprint: String?,
    val valid: Boolean,
    /** The owner signed as their own witness: valid, but not independent. */
    val sameAsSealKey: Boolean,
    val attestation: AttestationReport?,
)
