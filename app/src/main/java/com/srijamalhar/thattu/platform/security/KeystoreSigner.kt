package com.srijamalhar.thattu.platform.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import com.srijamalhar.thattu.core.evidence.EvidenceSigner
import com.srijamalhar.thattu.core.evidence.ReportSeal
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.ProviderException
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * Signs report seals with an EC P-256 key that never leaves the phone's secure hardware.
 * Uses StrongBox when the phone has it, the Trusted Execution Environment otherwise.
 * The key is generated with an attestation challenge, so the hardware issues a certificate
 * chain that proves where the key lives (see core's KeyAttestation).
 */
class KeystoreSigner(private val alias: String = "thattu-evidence-attested") : EvidenceSigner {

    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    init {
        if (!keyStore.containsAlias(alias)) generate()
    }

    override val publicKeyDer: ByteArray
        get() = keyStore.getCertificate(alias).publicKey.encoded

    override fun sign(data: ByteArray): ByteArray =
        Signature.getInstance(ReportSeal.ALGORITHM).run {
            initSign(privateKey())
            update(data)
            sign()
        }

    /** The key's attestation certificates, leaf first, DER encoded. Empty on phones that cannot attest. */
    val attestationChain: List<ByteArray>
        get() = keyStore.getCertificateChain(alias)?.map { it.encoded }.orEmpty()

    /** "StrongBox", "TEE" or "software", for the report footer. */
    val securityLevel: String
        get() {
            val key = privateKey()
            val info = KeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE).getKeySpec(key, KeyInfo::class.java)
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                when (info.securityLevel) {
                    KeyProperties.SECURITY_LEVEL_STRONGBOX -> "StrongBox"
                    KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "TEE"
                    else -> "software"
                }
            } else {
                @Suppress("DEPRECATION")
                if (info.isInsideSecureHardware) "TEE" else "software"
            }
        }

    private fun privateKey(): PrivateKey = keyStore.getKey(alias, null) as PrivateKey

    private fun generate() {
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
        fun spec(strongBox: Boolean, attest: Boolean) = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
        )
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setIsStrongBoxBacked(strongBox)
            .apply { if (attest) setAttestationChallenge(ATTESTATION_CHALLENGE) }
            .build()
        // Best first: StrongBox with attestation, then the TEE with attestation, then without it.
        for ((strongBox, attest) in listOf(true to true, false to true, false to false)) {
            try {
                generator.initialize(spec(strongBox, attest))
                generator.generateKeyPair()
                return
            } catch (e: StrongBoxUnavailableException) {
                continue
            } catch (e: ProviderException) {
                // Some phones refuse attestation (or StrongBox attestation); try the next option.
                continue
            }
        }
        error("could not create the evidence key")
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"

        /** Ties the attestation to this app's evidence key; it shows up in the leaf certificate. */
        val ATTESTATION_CHALLENGE: ByteArray = "thattu1-evidence-key".toByteArray(Charsets.US_ASCII)
    }
}
