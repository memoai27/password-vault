package com.ahmed.passwordvault.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * VaultCrypto: field-level crypto for the local password vault.
 *
 * Design (two unlock paths, one data key):
 *  - The real data key (DEK, AES-256, random 32 bytes) encrypts the vault JSON.
 *  - Path 1: DEK wrapped under Argon2id(masterPassword + salt). Derivation is
 *    memory-hard so brute-forcing the file offline stays expensive.
 *  - Path 2: DEK sealed under a hardware-backed Android Keystore key gated by
 *    BiometricPrompt, so fingerprint/face unlocks without re-deriving.
 *  - Argon2id comes from Bouncy Castle (vetted implementation), never hand-rolled.
 */
object VaultCrypto {

    const val MAGIC = "VLT1"
    private const val KEYSTORE_ALIAS = "vault_master_keystore"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_LEN = 12
    private const val SALT_LEN = 16

    // --- Argon2id via Bouncy Castle ---------------------------------------------

    /** 64 MiB, 3 passes, 1 lane: roughly a second on mid-range phones, 32-byte key. */
    fun deriveMasterKey(
        password: ByteArray,
        salt: ByteArray,
        memoryKib: Int = 65536,
        iterations: Int = 3,
        parallelism: Int = 1,
        outputLen: Int = 32,
    ): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt)
            .withMemoryAsKB(memoryKib)
            .withIterations(iterations)
            .withParallelism(parallelism)
            .build()
        val generator = Argon2BytesGenerator()
        generator.init(params)
        val out = ByteArray(outputLen)
        generator.generateBytes(password, out, 0, out.size)
        return out
    }

    fun randomSalt(): ByteArray = ByteArray(SALT_LEN).also { SecureRandom().nextBytes(it) }

    fun newDek(): ByteArray = ByteArray(32).also { SecureRandom().nextBytes(it) }

    // --- AES-256-GCM field encryption -------------------------------------------

    data class EncryptedField(val iv: ByteArray, val ciphertext: ByteArray, val tag: ByteArray)

    fun encryptField(key: ByteArray, plain: ByteArray, aad: ByteArray? = null): EncryptedField {
        val iv = ByteArray(GCM_IV_LEN).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        aad?.let { cipher.updateAAD(it) }
        val out = cipher.doFinal(plain) // JCA appends the 16-byte tag
        return EncryptedField(
            iv,
            out.copyOfRange(0, out.size - GCM_TAG_BITS / 8),
            out.copyOfRange(out.size - GCM_TAG_BITS / 8, out.size)
        )
    }

    fun decryptField(key: ByteArray, field: EncryptedField, aad: ByteArray? = null): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, field.iv))
        aad?.let { cipher.updateAAD(it) }
        return cipher.doFinal(field.ciphertext + field.tag) // throws AEADBadTagException on wrong key
    }

    // --- Android Keystore sealing (biometric unlock path) ------------------------

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEYSTORE_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true) // enforced while BiometricPrompt auths
                .setInvalidatedByBiometricEnrollment(true)
                .build()
        )
        return gen.generateKey()
    }

    /** Wraps the DEK under the Keystore key. Call from the BiometricPrompt success callback. */
    fun sealDekToKeystore(dek: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
        return cipher.iv to cipher.doFinal(dek)
    }

    fun unsealDekFromKeystore(iv: ByteArray, wrapped: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(wrapped)
    }

    // --- Vault blob shape ---------------------------------------------------------
    // "VLT1" | salt(16) | ksIvLen | ksIv | sealedDekLen | sealedDek | GCM(json)
    // Nothing is ever stored in the clear; the whole payload is one GCM blob under
    // the DEK, and the DEK is reachable only through password or biometrics.

    fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)
}
