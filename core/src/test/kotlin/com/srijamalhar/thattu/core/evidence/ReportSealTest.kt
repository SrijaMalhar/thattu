package com.srijamalhar.thattu.core.evidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.time.Instant

class ReportSealTest {

    /** Software key standing in for Android Keystore. */
    private class SoftwareSigner : EvidenceSigner {
        private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        override val publicKeyDer: ByteArray = pair.public.encoded
        override fun sign(data: ByteArray): ByteArray =
            Signature.getInstance(ReportSeal.ALGORITHM).run { initSign(pair.private); update(data); sign() }
    }

    private fun chain(): EvidenceChain {
        val c = EvidenceChain()
        for (i in 0 until 3) {
            c.append(
                EvidenceRecord(
                    "r$i", Instant.parse("2026-12-16T10:0$i:00Z"), "Balcony", "Spot $i", TestKind.SLOPE,
                    Measurement(4.0 + i, "mm/m"), "gravity, 180-degree reversal", null, 0.95, 0.6,
                    emptyList(), "test", "0.1.0", c.head,
                ),
            )
        }
        return c
    }

    @Test
    fun sealSurvivesTheQrRoundTrip() {
        val c = chain()
        val seal = ReportSeal.seal(c, SoftwareSigner())
        val back = ReportSeal.fromQrPayload(seal.toQrPayload())
        assertEquals(seal, back)
        assertTrue(back!!.matches(c))
    }

    @Test
    fun qrPayloadFitsAQrCode() {
        assertTrue(ReportSeal.seal(chain(), SoftwareSigner()).toQrPayload().length < 400)
    }

    @Test
    fun tamperedChainNoLongerMatches() {
        val c = chain()
        val seal = ReportSeal.seal(c, SoftwareSigner())
        val records = c.records.toMutableList()
        records[2] = records[2].copy(measurement = Measurement(1.0, "mm/m"))
        assertFalse(seal.matches(EvidenceChain(records)))
    }

    @Test
    fun forgedHeadFailsTheSignature() {
        val seal = ReportSeal.seal(chain(), SoftwareSigner())
        assertFalse(seal.copy(headHash = "f".repeat(64)).isValid())
    }

    @Test
    fun malformedPayloadIsRejected() {
        assertNull(ReportSeal.fromQrPayload("hello"))
        assertNull(ReportSeal.fromQrPayload("thattu1:abc:def:ghi"))
    }
}
