package com.srijamalhar.thattu.core.evidence

import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Signs bytes with a key the app never sees in plain form.
 * On the phone this is backed by Android Keystore (StrongBox where available).
 */
interface EvidenceSigner {
    /** X.509 DER encoding of the EC P-256 public key. */
    val publicKeyDer: ByteArray

    /** SHA256withECDSA signature, DER encoded. */
    fun sign(data: ByteArray): ByteArray
}

/**
 * The seal printed as a QR code on every report: the chain's head hash, signed.
 * Anyone holding the report's records can recompute the head and check the signature.
 */
data class ReportSeal(val headHash: String, val signature: ByteArray, val publicKeyDer: ByteArray) {

    fun toQrPayload(): String = listOf(PREFIX, headHash, b64(signature), b64(publicKeyDer)).joinToString(":")

    /** True when the signature matches [headHash] under the embedded public key. */
    fun isValid(): Boolean = runCatching {
        Signature.getInstance(ALGORITHM).run {
            initVerify(publicKey(publicKeyDer))
            update(headHash.toByteArray(Charsets.US_ASCII))
            verify(signature)
        }
    }.getOrDefault(false)

    /** True when the seal is valid and [chain] still hashes to the sealed head. */
    fun matches(chain: EvidenceChain): Boolean = isValid() && chain.firstBrokenLink() == null && chain.head == headHash

    override fun equals(other: Any?): Boolean =
        other is ReportSeal && headHash == other.headHash &&
            signature.contentEquals(other.signature) && publicKeyDer.contentEquals(other.publicKeyDer)

    override fun hashCode(): Int = headHash.hashCode()

    companion object {
        const val PREFIX = "thattu1"
        const val ALGORITHM = "SHA256withECDSA"

        fun seal(chain: EvidenceChain, signer: EvidenceSigner): ReportSeal {
            val head = chain.head
            return ReportSeal(head, signer.sign(head.toByteArray(Charsets.US_ASCII)), signer.publicKeyDer)
        }

        fun fromQrPayload(payload: String): ReportSeal? {
            val parts = payload.split(":")
            if (parts.size != 4 || parts[0] != PREFIX || parts[1].length != 64) return null
            return runCatching { ReportSeal(parts[1], unb64(parts[2]), unb64(parts[3])) }.getOrNull()
        }

        private fun publicKey(der: ByteArray): PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(der))
        private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
        private fun unb64(s: String) = Base64.getUrlDecoder().decode(s)
    }
}
