package com.srijamalhar.thattu.core.evidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.time.Instant

class ReportBundleTest {

    private class SoftwareSigner : EvidenceSigner {
        private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        override val publicKeyDer: ByteArray = pair.public.encoded
        override fun sign(data: ByteArray): ByteArray =
            Signature.getInstance(ReportSeal.ALGORITHM).run { initSign(pair.private); update(data); sign() }
    }

    private val now = Instant.parse("2026-12-20T12:00:00Z")

    private fun chain(): EvidenceChain {
        val c = EvidenceChain()
        val rows = listOf(
            Triple(TestKind.TAP, Measurement(0.9234567891, "p_hollow"), "Tile \"B3\"\nnear door"), // long decimals, quotes, newline
            Triple(TestKind.DRAIN, Measurement(-3.25, "mm/m"), "ಶೌಚಾಲಯ floor"), // Kannada text survives
            Triple(TestKind.NOTE, null, "Main door"),
        )
        rows.forEachIndexed { i, (kind, m, location) ->
            c.append(
                EvidenceRecord(
                    "r$i", Instant.parse("2026-12-20T10:0$i:00Z"), "Bathroom", location, kind, m, "test", if (i == 1) "180-degree reversal" else null,
                    0.95, 0.6, if (i == 0) listOf("ab".repeat(32)) else emptyList(), "iQOO 16", "0.2.0", c.head,
                ),
            )
        }
        return c
    }

    @Test
    fun aBundleRoundTripsAndChecksOut() {
        val c = chain()
        val text = ReportBundle.encode(c.records, ReportSeal.seal(c, SoftwareSigner()), emptyList())
        val decoded = ReportBundle.decode(text)
        assertNotNull(decoded)
        val check = ReportBundle.check(decoded!!, now)
        assertEquals(3, check.records)
        assertTrue(check.intact)
        assertNull(check.attestation)
        assertTrue(check.clockIssues.isEmpty())
        assertEquals("ಶೌಚಾಲಯ floor", decoded.records[1].location)
    }

    @Test
    fun anEditedRecordInTheFileIsCaught() {
        val c = chain()
        val text = ReportBundle.encode(c.records, ReportSeal.seal(c, SoftwareSigner()), emptyList())
        val edited = text.replace("\"value\":-3.25", "\"value\":12.5")
        val check = ReportBundle.check(ReportBundle.decode(edited)!!, now)
        assertFalse(check.intact)
        assertEquals(2, check.firstBrokenLink)
        assertTrue(check.sealValid)
    }

    @Test
    fun aRecordDroppedFromTheEndNoLongerMatchesTheSeal() {
        val c = chain()
        val seal = ReportSeal.seal(c, SoftwareSigner())
        val check = ReportBundle.check(ReportBundle.decode(ReportBundle.encode(c.records.dropLast(1), seal, emptyList()))!!, now)
        assertNull(check.firstBrokenLink)
        assertFalse(check.headMatches)
        assertFalse(check.intact)
    }

    @Test
    fun attestationIsCheckedAgainstTheSealKey() {
        val c = chain()
        val fakeChain = listOf(ByteArray(10))
        val text = ReportBundle.encode(c.records, ReportSeal.seal(c, SoftwareSigner()), fakeChain)
        val check = ReportBundle.check(ReportBundle.decode(text)!!, now)
        assertTrue(check.intact)
        assertFalse(check.attestation!!.trustworthy)
    }

    @Test
    fun junkIsNotABundle() {
        assertNull(ReportBundle.decode("hello"))
        assertNull(ReportBundle.decode("{\"format\":\"other\"}"))
    }
}
