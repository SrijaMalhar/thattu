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

class WitnessTest {

    private class SoftwareSigner : EvidenceSigner {
        private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        override val publicKeyDer: ByteArray = pair.public.encoded
        override fun sign(data: ByteArray): ByteArray =
            Signature.getInstance(ReportSeal.ALGORITHM).run { initSign(pair.private); update(data); sign() }
    }

    private val owner = SoftwareSigner()
    private val neighbour = SoftwareSigner()
    private val at = Instant.parse("2026-12-20T11:00:00Z")

    private fun flat(): EvidenceChain = EvidenceChain().apply {
        listOf(0.91, 0.12).forEachIndexed { i, p ->
            append(
                EvidenceRecord(
                    "r$i", Instant.parse("2026-12-20T10:0$i:00Z"), "Bathroom", "Tile B$i", TestKind.TAP, Measurement(p, "p_hollow"),
                    "tap test", null, 0.9, p, emptyList(), "iQOO 16", "0.2.0", head,
                ),
            )
        }
    }

    /** Owner shows the QR, neighbour signs, owner appends the record and seals. */
    private fun witnessed(): Pair<EvidenceChain, WitnessStatement> {
        val chain = flat()
        val head = Witness.parseRequest(Witness.requestPayload(chain.head))!!
        val statement = Witness.decode(Witness.encode(Witness.sign(head, "Society secretary, Block B", neighbour)))!!
        chain.append(Witness.record(statement, chain, owner.publicKeyDer, at, "iQOO 16", "0.2.0")!!)
        return chain to statement
    }

    @Test
    fun aCoSignedReportShowsTwoIndependentKeys() {
        val (chain, statement) = witnessed()
        val seal = ReportSeal.seal(chain, owner)
        val bundle = ReportBundle.decode(ReportBundle.encode(chain.records, seal, emptyList()))!!
        val check = ReportBundle.check(bundle, at)
        assertTrue(check.intact)
        assertEquals(2, check.independentKeys)
        val w = check.witnesses.single()
        assertTrue(w.valid)
        assertEquals("Society secretary, Block B", w.role)
        assertEquals(Witness.fingerprint(statement.publicKeyDer), w.keyFingerprint)
    }

    @Test
    fun removingTheWitnessRecordBreaksTheSeal() {
        val (chain, _) = witnessed()
        val seal = ReportSeal.seal(chain, owner)
        val withoutWitness = chain.records.filter { it.kind != TestKind.WITNESS }
        val check = ReportBundle.check(ReportBundle.decode(ReportBundle.encode(withoutWitness, seal, emptyList()))!!, at)
        assertFalse(check.intact)
        assertFalse(check.headMatches)
    }

    @Test
    fun aWitnessForAnOlderHeadOrAForgedSignatureIsRefused() {
        val chain = flat()
        val stale = Witness.sign(EvidenceChain(chain.records.take(1)).head, "Neighbour", neighbour)
        assertNull(Witness.record(stale, chain, owner.publicKeyDer, at, "x", "y"))
        val good = Witness.sign(chain.head, "Neighbour", neighbour)
        val forged = WitnessStatement(good.head, "Builder site engineer", good.signature, good.publicKeyDer, emptyList())
        assertFalse(Witness.isValid(forged)) // the role is part of what was signed
        assertNull(Witness.record(forged, chain, owner.publicKeyDer, at, "x", "y"))
    }

    @Test
    fun theOwnerCannotWitnessThemselves() {
        val chain = flat()
        assertNull(Witness.record(Witness.sign(chain.head, "Me again", owner), chain, owner.publicKeyDer, at, "x", "y"))
    }

    @Test
    fun aTamperedWitnessRecordIsNotCounted() {
        val (chain, _) = witnessed()
        val records = chain.records.toMutableList()
        val w = records.last()
        records[records.lastIndex] = w.copy(location = "Builder site engineer")
        val rechained = EvidenceChain(records.take(records.lastIndex)).apply { append(records.last()) }
        val check = Witness.check(rechained.records, owner.publicKeyDer)
        assertFalse(check.single().valid)
        assertEquals(1, Witness.independentKeys(check))
    }

    @Test
    fun witnessCertificatesTravelInTheBundleAndOldBundlesStayUnchanged() {
        val (chain, statement) = witnessed()
        val seal = ReportSeal.seal(chain, owner)
        val fp = Witness.fingerprint(statement.publicKeyDer)
        val text = ReportBundle.encode(chain.records, seal, emptyList(), mapOf(fp to listOf(byteArrayOf(1, 2, 3))))
        assertEquals(listOf(1, 2, 3), ReportBundle.decode(text)!!.witnessAttestation[fp]!!.single().map { it.toInt() })
        assertFalse(ReportBundle.encode(chain.records, seal, emptyList()).contains("witness_attestation"))
        assertNotNull(Witness.parseRequest("thattu-witness1:" + "a".repeat(64)))
        assertNull(Witness.parseRequest("thattu1:" + "a".repeat(64)))
    }
}

/** The co-signed sample the web verifier also checks (docs/demo/test/witness.test.js): same answer in both. */
class WitnessFixtureTest {
    @Test
    fun theSharedCoSignedSampleShowsTwoIndependentKeys() {
        val text = java.io.File("../docs/demo/test/fixtures/witnessed.thattu.json").readText()
        val check = ReportBundle.check(ReportBundle.decode(text)!!, Instant.parse("2026-12-21T00:00:00Z"))
        assertTrue(check.intact)
        assertEquals(2, check.independentKeys)
        assertEquals("Society secretary, Block B", check.witnesses.single().role)
    }
}
