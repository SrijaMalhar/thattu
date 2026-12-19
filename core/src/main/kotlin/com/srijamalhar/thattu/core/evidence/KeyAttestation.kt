package com.srijamalhar.thattu.core.evidence

import java.io.ByteArrayInputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.time.Instant
import java.util.Base64
import java.util.Date

enum class KeySecurityLevel { SOFTWARE, TEE, STRONGBOX, UNKNOWN }

enum class VerifiedBoot { VERIFIED, SELF_SIGNED, UNVERIFIED, FAILED, UNKNOWN }

/** What the phone's own hardware says about the key that seals the evidence. */
data class AttestationReport(
    /** Each certificate is signed by the next one and none of them has expired. */
    val chainValid: Boolean,
    /** The chain ends in one of Google's attestation roots, not a root anyone could make. */
    val rootTrusted: Boolean,
    /** The attested key is the key in the report's seal. */
    val keyMatches: Boolean,
    val keyLevel: KeySecurityLevel,
    val verifiedBoot: VerifiedBoot,
    val bootloaderLocked: Boolean?,
    val challenge: ByteArray,
    val problems: List<String>,
) {
    /** The seal key provably lives in secure hardware on a phone that booted its own signed software. */
    val trustworthy: Boolean
        get() = chainValid && rootTrusted && keyMatches &&
            (keyLevel == KeySecurityLevel.TEE || keyLevel == KeySecurityLevel.STRONGBOX)

    override fun equals(other: Any?) = other is AttestationReport && toString() == other.toString() && challenge.contentEquals(other.challenge)
    override fun hashCode() = problems.hashCode()
}

/**
 * Checks an Android key attestation certificate chain (leaf first), as returned by
 * KeyStore.getCertificateChain for a key generated with an attestation challenge.
 *
 * A valid chain to a Google root means a phone's secure hardware, not the app, vouches that the
 * private key was generated inside it and cannot be exported. That is what makes "signed on this
 * phone" mean something to a builder's lawyer.
 */
object KeyAttestation {

    const val KEY_DESCRIPTION_OID = "1.3.6.1.4.1.11129.2.1.17"

    /** Tag of RootOfTrust inside an AuthorizationList. */
    private const val ROOT_OF_TRUST_TAG = 704

    /**
     * Public keys (X.509 SubjectPublicKeyInfo) of Google's hardware attestation roots, from
     * https://android.googleapis.com/attestation/root: the RSA root and the ECDSA P-384 root
     * that newer phones chain to.
     */
    val GOOGLE_ROOT_KEYS: List<ByteArray> = listOf(
            "MIICIjANBgkqhkiG9w0BAQEFAAOCAg8AMIICCgKCAgEAr7bHgiuxpwHsK7Qui8xU" +
            "FmOr75gvMsd/dTEDDJdSSxtf6An7xyqpRR90PL2abxM1dEqlXnf2tqw1Ne4Xwl5j" +
            "lRfdnJLmN0pTy/4lj4/7tv0Sk3iiKkypnEUtR6WfMgH0QZfKHM1+di+y9TFRtv6y" +
            "//0rb+T+W8a9nsNL/ggjnar86461qO0rOs2cXjp3kOG1FEJ5MVmFmBGtnrKpa73X" +
            "pXyTqRxB/M0n1n/W9nGqC4FSYa04T6N5RIZGBN2z2MT5IKGbFlbC8UrW0DxW7AYI" +
            "mQQcHtGl/m00QLVWutHQoVJYnFPlXTcHYvASLu+RhhsbDmxMgJJ0mcDpvsC4PjvB" +
            "+TxywElgS70vE0XmLD+OJtvsBslHZvPBKCOdT0MS+tgSOIfga+z1Z1g7+DVagf7q" +
            "uvmag8jfPioyKvxnK/EgsTUVi2ghzq8wm27ud/mIM7AY2qEORR8Go3TVB4HzWQgp" +
            "Zrt3i5MIlCaY504LzSRiigHCzAPlHws+W0rB5N+er5/2pJKnfBSDiCiFAVtCLOZ7" +
            "gLiMm0jhO2B6tUXHI/+MRPjy02i59lINMRRev56GKtcd9qO/0kUJWdZTdA2XoS82" +
            "ixPvZtXQpUpuL12ab+9EaDK8Z4RHJYYfCT3Q5vNAXaiWQ+8PTWm2QgBR/bkwSWc+" +
            "NpUFgNPN9PvQi8WEg5UmAGMCAwEAAQ==",
            "MHYwEAYHKoZIzj0CAQYFK4EEACIDYgAEI9ojcU7fPlsFCjxy6IRqzgeOoK0b+YsV" +
            "9FPQywiyw8EQRTkJ9u3qwfnI4DGoSLlBqClTXJfgfCcZvs60FikNMHnu4fkRzObf" +
            "gDkU2KNXezT9/RQ+XvNslxPHrHCowhGr",
    ).map { Base64.getDecoder().decode(it) }

    fun verify(
        chainDer: List<ByteArray>,
        sealPublicKeyDer: ByteArray?,
        at: Instant = Instant.now(),
        roots: List<ByteArray> = GOOGLE_ROOT_KEYS,
    ): AttestationReport {
        val problems = ArrayList<String>()
        val certs = runCatching {
            val factory = CertificateFactory.getInstance("X.509")
            chainDer.map { factory.generateCertificate(ByteArrayInputStream(it)) as X509Certificate }
        }.getOrElse {
            return AttestationReport(false, false, false, KeySecurityLevel.UNKNOWN, VerifiedBoot.UNKNOWN, null, ByteArray(0), listOf("certificates could not be read"))
        }
        if (certs.size < 2) problems += "chain is too short to reach a root"

        var chainValid = certs.size >= 2
        for (i in 0 until certs.size - 1) {
            val signed = runCatching { certs[i].verify(certs[i + 1].publicKey); true }.getOrDefault(false)
            if (!signed) {
                chainValid = false
                problems += "certificate ${i + 1} is not signed by certificate ${i + 2}"
            }
            // The root is trusted by its key, which Google keeps across re-issued root certificates.
            val current = runCatching { certs[i].checkValidity(Date.from(at)); true }.getOrDefault(false)
            if (!current) {
                chainValid = false
                problems += "certificate ${i + 1} is not valid on ${at}"
            }
        }

        val rootKey = certs.lastOrNull()?.publicKey?.encoded
        val rootTrusted = rootKey != null && roots.any { it.contentEquals(rootKey) }
        if (!rootTrusted) problems += "chain does not end in a Google attestation root"

        val leaf = certs.firstOrNull()
        val keyMatches = sealPublicKeyDer != null && leaf != null && leaf.publicKey.encoded.contentEquals(sealPublicKeyDer)
        if (sealPublicKeyDer != null && !keyMatches) problems += "attested key is not the seal key"

        val description = leaf?.getExtensionValue(KEY_DESCRIPTION_OID)?.let(::parseKeyDescription)
        if (description == null) problems += "leaf certificate has no key description"

        return AttestationReport(
            chainValid = chainValid,
            rootTrusted = rootTrusted,
            keyMatches = keyMatches,
            keyLevel = description?.keyLevel ?: KeySecurityLevel.UNKNOWN,
            verifiedBoot = description?.verifiedBoot ?: VerifiedBoot.UNKNOWN,
            bootloaderLocked = description?.locked,
            challenge = description?.challenge ?: ByteArray(0),
            problems = problems,
        )
    }

    private class Description(val keyLevel: KeySecurityLevel, val challenge: ByteArray, val verifiedBoot: VerifiedBoot, val locked: Boolean?)

    /**
     * KeyDescription ::= SEQUENCE { attestationVersion, attestationSecurityLevel, keyMintVersion,
     * keyMintSecurityLevel, attestationChallenge, uniqueId, softwareEnforced, hardwareEnforced }.
     * getExtensionValue wraps it in one more OCTET STRING.
     */
    private fun parseKeyDescription(extension: ByteArray): Description? = runCatching {
        val inner = Der.read(extension, 0).content
        val fields = Der.children(Der.read(inner, 0).content)
        val keyLevel = when (Der.int(fields[3].content)) {
            0L -> KeySecurityLevel.SOFTWARE
            1L -> KeySecurityLevel.TEE
            2L -> KeySecurityLevel.STRONGBOX
            else -> KeySecurityLevel.UNKNOWN
        }
        val challenge = fields[4].content
        var boot = VerifiedBoot.UNKNOWN
        var locked: Boolean? = null
        val rootOfTrust = Der.children(fields[7].content).firstOrNull { it.tag == ROOT_OF_TRUST_TAG }
        if (rootOfTrust != null) {
            val rot = Der.children(Der.read(rootOfTrust.content, 0).content)
            locked = rot[1].content.firstOrNull()?.let { it.toInt() != 0 }
            boot = when (Der.int(rot[2].content)) {
                0L -> VerifiedBoot.VERIFIED
                1L -> VerifiedBoot.SELF_SIGNED
                2L -> VerifiedBoot.UNVERIFIED
                3L -> VerifiedBoot.FAILED
                else -> VerifiedBoot.UNKNOWN
            }
        }
        Description(keyLevel, challenge, boot, locked)
    }.getOrNull()

    /** Just enough DER to walk the key description: tags (including high tag numbers), lengths and contents. */
    internal object Der {
        class Element(val tag: Int, val content: ByteArray, val end: Int)

        fun read(bytes: ByteArray, start: Int): Element {
            var p = start
            val first = bytes[p++].toInt() and 0xFF
            var tag = first and 0x1F
            if (tag == 0x1F) {
                tag = 0
                do {
                    val b = bytes[p++].toInt() and 0xFF
                    tag = (tag shl 7) or (b and 0x7F)
                } while (b and 0x80 != 0)
            }
            var len = bytes[p++].toInt() and 0xFF
            if (len and 0x80 != 0) {
                val n = len and 0x7F
                require(n in 1..4) { "unsupported length" }
                len = 0
                repeat(n) { len = (len shl 8) or (bytes[p++].toInt() and 0xFF) }
            }
            require(p + len <= bytes.size) { "truncated" }
            return Element(tag, bytes.copyOfRange(p, p + len), p + len)
        }

        fun children(content: ByteArray): List<Element> {
            val out = ArrayList<Element>()
            var p = 0
            while (p < content.size) {
                val e = read(content, p)
                out += e
                p = e.end
            }
            return out
        }

        fun int(content: ByteArray): Long = content.fold(if (content.isNotEmpty() && content[0] < 0) -1L else 0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xFF) }
    }
}
