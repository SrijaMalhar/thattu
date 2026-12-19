package com.srijamalhar.thattu.core.evidence

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.cert.CertificateFactory
import java.time.Instant
import java.util.Base64

class KeyAttestationTest {

    private fun chain(prefix: String): List<ByteArray> = (0..3).map { i ->
        val pem = javaClass.getResource("/attestation/${prefix}_cert$i.pem")!!.readText()
        Base64.getMimeDecoder().decode(pem.substringAfter("-----BEGIN CERTIFICATE-----").substringBefore("-----END CERTIFICATE-----"))
    }

    private fun leafKey(der: ByteArray): ByteArray =
        CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(der)).publicKey.encoded

    private val whileCurrent = Instant.parse("2026-12-19T00:00:00Z")

    @Test
    fun aTeeKeyChainedToGooglesRootIsTrustworthy() {
        val tee = chain("tee")
        val r = KeyAttestation.verify(tee, sealPublicKeyDer = leafKey(tee[0]), at = whileCurrent)
        assertTrue(r.problems.toString(), r.chainValid)
        assertTrue(r.rootTrusted)
        assertTrue(r.keyMatches)
        assertEquals(KeySecurityLevel.TEE, r.keyLevel)
        assertArrayEquals("abc".toByteArray(), r.challenge)
        assertTrue(r.trustworthy)
        assertTrue(r.problems.isEmpty())
    }

    @Test
    fun aDifferentSealKeyIsRejected() {
        val tee = chain("tee")
        val other = leafKey(chain("testroot_strongbox")[0])
        val r = KeyAttestation.verify(tee, sealPublicKeyDer = other, at = whileCurrent)
        assertFalse(r.keyMatches)
        assertFalse(r.trustworthy)
        assertTrue(r.problems.contains("attested key is not the seal key"))
    }

    @Test
    fun aChainEndingInSomeoneElsesRootIsNotTrusted() {
        val other = chain("testroot_strongbox")
        val r = KeyAttestation.verify(other, sealPublicKeyDer = leafKey(other[0]), at = whileCurrent)
        assertTrue(r.problems.toString(), r.chainValid)
        assertEquals(KeySecurityLevel.STRONGBOX, r.keyLevel)
        assertFalse(r.rootTrusted)
        assertFalse(r.trustworthy)
        assertEquals(listOf("chain does not end in a Google attestation root"), r.problems)
    }

    @Test
    fun aLeafSplicedOntoAnotherChainBreaksTheLink() {
        val tee = chain("tee")
        val spliced = listOf(chain("testroot_strongbox")[0]) + tee.drop(1)
        val r = KeyAttestation.verify(spliced, sealPublicKeyDer = leafKey(spliced[0]), at = whileCurrent)
        assertFalse(r.chainValid)
        assertTrue(r.rootTrusted)
        assertFalse(r.trustworthy)
        assertTrue(r.problems.toString(), r.problems.contains("certificate 1 is not signed by certificate 2"))
    }

    @Test
    fun expiredIntermediatesAndGarbageAreNotTrusted() {
        val tee = chain("tee")
        val late = KeyAttestation.verify(tee, leafKey(tee[0]), at = Instant.parse("2029-01-01T00:00:00Z"))
        assertFalse(late.chainValid)
        assertFalse(late.trustworthy)
        val junk = KeyAttestation.verify(listOf(byteArrayOf(1, 2, 3)), null)
        assertFalse(junk.trustworthy)
        assertEquals(listOf("certificates could not be read"), junk.problems)
    }

    @Test
    fun derReadsHighTagNumbersAndLongLengths() {
        // [704] is encoded with a two-byte tag number; 300 bytes need a two-byte length.
        val body = ByteArray(300) { 7 }
        val bytes = byteArrayOf(0xBF.toByte(), 0x85.toByte(), 0x40, 0x82.toByte(), 0x01, 0x2C) + body
        val e = KeyAttestation.Der.read(bytes, 0)
        assertEquals(704, e.tag)
        assertEquals(300, e.content.size)
        assertEquals(-1L, KeyAttestation.Der.int(byteArrayOf(0xFF.toByte())))
        assertEquals(256L, KeyAttestation.Der.int(byteArrayOf(0x01, 0x00)))
    }
}
