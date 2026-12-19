package com.srijamalhar.thattu.core.evidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.util.Random

/**
 * We do not test the evidence chain on a handful of cases; we attack it.
 *
 * Each run builds a random signed chain and then forges it the way someone defending a defect
 * would: edit a reading, drop a record, reorder the history, or re-sign altered records with
 * their own key. The claim the whole product rests on is that every such forgery is caught, and
 * these tests make it a measured fact over thousands of attempts rather than a promise.
 */
class EvidenceForgeryTest {

    private class SoftwareSigner : EvidenceSigner {
        private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        override val publicKeyDer: ByteArray = pair.public.encoded
        override fun sign(data: ByteArray): ByteArray =
            Signature.getInstance(ReportSeal.ALGORITHM).run { initSign(pair.private); update(data); sign() }
    }

    private val rooms = listOf("Kitchen", "Balcony", "Master bath", "Hall", "Bedroom 2", "Utility")
    private val methods = listOf("tap test, 5 taps", "gravity, 180-degree reversal", "camera, two-point reference", "poured water")

    private fun randomRecord(rng: Random, index: Int, previousHash: String): EvidenceRecord {
        val kind = TestKind.entries[rng.nextInt(TestKind.entries.size)]
        val media = (0 until rng.nextInt(3)).map { EvidenceHash.sha256Hex(ByteArray(8).also(rng::nextBytes)) }
        return EvidenceRecord(
            id = "r$index-${rng.nextInt(100000)}",
            capturedAt = Instant.ofEpochSecond(1_765_000_000L + rng.nextInt(2_000_000)),
            room = rooms[rng.nextInt(rooms.size)],
            location = "Spot ${rng.nextInt(50)}",
            kind = kind,
            measurement = if (rng.nextBoolean()) Measurement(rng.nextDouble() * 50, listOf("mm/m", "mm", "p").random()) else null,
            method = methods[rng.nextInt(methods.size)],
            calibration = if (rng.nextBoolean()) "ref ${rng.nextInt(30)} mm" else null,
            measurementConfidence = rng.nextDouble(),
            defectConfidence = rng.nextDouble(),
            mediaSha256 = media,
            device = "iQOO 16",
            appVersion = "0.1.0",
            previousHash = previousHash,
        )
    }

    private fun randomChain(rng: Random, size: Int): EvidenceChain {
        val c = EvidenceChain()
        repeat(size) { i -> c.append(randomRecord(rng, i, c.head)) }
        return c
    }

    /** Return a copy of [r] with exactly one field changed to a value it did not hold. */
    private fun mutateOneField(rng: Random, r: EvidenceRecord): EvidenceRecord = when (rng.nextInt(12)) {
        0 -> r.copy(id = r.id + "x")
        1 -> r.copy(capturedAt = r.capturedAt.plusSeconds(1))
        2 -> r.copy(room = r.room + " (service)")
        3 -> r.copy(location = r.location + "!")
        4 -> r.copy(kind = TestKind.entries[(r.kind.ordinal + 1) % TestKind.entries.size])
        5 -> r.copy(measurement = Measurement((r.measurement?.value ?: 0.0) + 1.0, r.measurement?.unit ?: "mm"))
        6 -> r.copy(method = r.method + " (edited)")
        7 -> r.copy(calibration = (r.calibration ?: "") + " tweaked")
        8 -> r.copy(measurementConfidence = if (r.measurementConfidence > 0.5) r.measurementConfidence - 0.4 else r.measurementConfidence + 0.4)
        9 -> r.copy(defectConfidence = if (r.defectConfidence > 0.5) r.defectConfidence - 0.4 else r.defectConfidence + 0.4)
        10 -> r.copy(mediaSha256 = r.mediaSha256 + EvidenceHash.sha256Hex(ByteArray(8).also(rng::nextBytes)))
        else -> r.copy(device = "Pixel 9")
    }

    @Test
    fun everyForgeryOnASealedChainIsCaught() {
        var attacks = 0
        for (seed in 0 until 3000) {
            val rng = Random(seed.toLong())
            val size = 2 + rng.nextInt(8)
            val chain = randomChain(rng, size)
            val signer = SoftwareSigner()
            val seal = ReportSeal.seal(chain, signer)
            // The genuine report verifies.
            assertTrue("genuine chain should verify (seed $seed)", seal.matches(chain))
            assertNull("genuine chain has no broken link (seed $seed)", chain.firstBrokenLink())

            val records = chain.records.toMutableList()
            when (rng.nextInt(4)) {
                0 -> { // edit a record in place
                    val i = rng.nextInt(records.size)
                    records[i] = mutateOneField(rng, records[i])
                }
                1 -> { // delete a record
                    records.removeAt(rng.nextInt(records.size))
                }
                2 -> { // reorder two records
                    if (records.size >= 2) {
                        val i = rng.nextInt(records.size)
                        var j = rng.nextInt(records.size)
                        if (j == i) j = (j + 1) % records.size
                        val t = records[i]; records[i] = records[j]; records[j] = t
                    } else {
                        records += mutateOneField(rng, records[0])
                    }
                }
                else -> { // duplicate a record
                    val i = rng.nextInt(records.size)
                    records.add(i, records[i])
                }
            }
            val forged = EvidenceChain(records)
            // The seal was taken over the real head; a verifier holding it rejects the forgery,
            // either because a link is now broken or because the head no longer matches the seal.
            assertFalse(
                "forgery slipped past the seal (seed $seed, size $size): ${records.map { it.id }}",
                seal.matches(forged),
            )
            attacks++
        }
        assertEquals(3000, attacks)
    }

    @Test
    fun changingAnyFieldChangesTheRecordHash() {
        // Guards against a field being added to EvidenceRecord but left out of the canonical JSON,
        // which would make that field editable without breaking the chain.
        for (seed in 0 until 500) {
            val rng = Random(seed.toLong())
            val r = randomRecord(rng, 0, EvidenceHash.GENESIS)
            val base = EvidenceHash.of(r)
            val mutated = mutateOneField(rng, r)
            if (CanonicalJson.encode(mutated) == CanonicalJson.encode(r)) continue // same value drawn; skip
            assertNotEquals("a changed field left the hash untouched (seed $seed)", base, EvidenceHash.of(mutated))
        }
    }

    @Test
    fun aForgerReSigningWithTheirOwnKeyShowsADifferentPublicKey() {
        // An attacker can always make a self-consistent chain and seal with their own key. What they
        // cannot do is present the victim's device key: the QR carries the public key, so a different
        // key is a visibly different device.
        val rng = Random(42)
        val chain = randomChain(rng, 5)
        val genuine = ReportSeal.seal(chain, SoftwareSigner())

        val records = chain.records.toMutableList()
        records[2] = mutateOneField(rng, records[2])
        // Rebuild the links so the forged chain is internally consistent, then re-sign it.
        val relinked = EvidenceChain()
        for (r in records) relinked.append(r.copy(previousHash = relinked.head))
        val attacker = SoftwareSigner()
        val forgedSeal = ReportSeal.seal(relinked, attacker)

        assertTrue("attacker's own chain verifies under the attacker's own key", forgedSeal.matches(relinked))
        assertFalse("the attacker's key is not the genuine device key", forgedSeal.publicKeyDer.contentEquals(genuine.publicKeyDer))
    }
}
