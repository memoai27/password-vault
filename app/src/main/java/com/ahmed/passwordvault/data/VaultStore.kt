package com.ahmed.passwordvault.data

import android.content.Context
import com.ahmed.passwordvault.crypto.VaultCrypto
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File

class WrongPasswordException(cause: Throwable? = null) : Exception("wrong password", cause)
class VaultCorruptException(message: String) : Exception(message)

/**
 * Local vault storage on top of fo's VaultCrypto.
 *
 * File: filesDir/vault.bin, exact VLT1 container:
 *   "VLT1" | salt(16) | ksIvLen(4 BE) | ksIv | sealedDekLen(4 BE) | sealedDek | GCM(json)
 * where GCM(json) is iv(12) | ciphertext | tag(16).
 *
 * The Argon2id key derived from the master password + salt is the vault key
 * (it encrypts the JSON payload with AES-256-GCM, AAD = "VLT1"). When
 * biometrics are enabled the same key is also sealed under the Android
 * Keystore key (ksIv + sealedDek) so BiometricPrompt can unlock without
 * re-deriving. Using the derived key directly as the vault key is what the
 * VLT1 header leaves room for (there is no separate password-wrapped DEK slot).
 */
class VaultStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "vault.bin")

    data class UnlockedVault(val key: ByteArray, val entries: List<VaultEntry>)

    fun vaultExists(): Boolean = file.exists() && file.length() > 4L

    fun hasBiometricSeal(): Boolean {
        return try {
            val blob = readBlob()
            blob.ksIv.isNotEmpty() && blob.sealedDek.isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }

    /** Creates a fresh vault and returns its key. */
    fun createVault(password: CharArray, entries: List<VaultEntry> = emptyList()): ByteArray {
        val salt = VaultCrypto.randomSalt()
        val key = VaultCrypto.deriveMasterKey(passwordToBytes(password), salt)
        val payload = encryptEntries(key, entries)
        var ksIv = ByteArray(0)
        var sealed = ByteArray(0)
        try {
            val pair = VaultCrypto.sealDekToKeystore(key)
            ksIv = pair.first
            sealed = pair.second
        } catch (_: Throwable) {
            // Keystore may need a BiometricPrompt first; password path still works.
        }
        writeBlob(Blob(salt, ksIv, sealed, payload))
        return key
    }

    fun unlockWithPassword(password: CharArray): UnlockedVault {
        val blob = readBlob()
        val key = VaultCrypto.deriveMasterKey(passwordToBytes(password), blob.salt)
        val entries = try {
            decryptEntries(key, blob)
        } catch (e: Exception) {
            throw WrongPasswordException(e)
        }
        return UnlockedVault(key, entries)
    }

    /** Must be called right after BiometricPrompt succeeds. */
    fun unsealWithKeystore(): ByteArray {
        val blob = readBlob()
        if (blob.ksIv.isEmpty() || blob.sealedDek.isEmpty()) {
            throw VaultCorruptException("no biometric key")
        }
        return VaultCrypto.unsealDekFromKeystore(blob.ksIv, blob.sealedDek)
    }

    fun entriesWithKey(key: ByteArray): List<VaultEntry> {
        val blob = readBlob()
        return try {
            decryptEntries(key, blob)
        } catch (e: Exception) {
            throw VaultCorruptException("cannot decrypt vault")
        }
    }

    fun saveEntries(key: ByteArray, entries: List<VaultEntry>) {
        val blob = readBlob()
        val payload = encryptEntries(key, entries)
        writeBlob(blob.copy(payload = payload))
    }

    fun changeMasterPassword(
        currentPassword: CharArray,
        newPassword: CharArray,
        entries: List<VaultEntry>,
    ): ByteArray {
        val blob = readBlob()
        val oldKey = VaultCrypto.deriveMasterKey(passwordToBytes(currentPassword), blob.salt)
        try {
            decryptEntries(oldKey, blob)
        } catch (e: Exception) {
            throw WrongPasswordException(e)
        }
        val newSalt = VaultCrypto.randomSalt()
        val newKey = VaultCrypto.deriveMasterKey(passwordToBytes(newPassword), newSalt)
        val payload = encryptEntries(newKey, entries)
        var ksIv = ByteArray(0)
        var sealed = ByteArray(0)
        try {
            val pair = VaultCrypto.sealDekToKeystore(newKey)
            ksIv = pair.first
            sealed = pair.second
        } catch (_: Throwable) {
        }
        writeBlob(Blob(newSalt, ksIv, sealed, payload))
        return newKey
    }

    fun enableBiometricSeal(key: ByteArray): Boolean {
        return try {
            val blob = readBlob()
            val pair = VaultCrypto.sealDekToKeystore(key)
            writeBlob(blob.copy(ksIv = pair.first, sealedDek = pair.second))
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun disableBiometricSeal() {
        val blob = readBlob()
        writeBlob(blob.copy(ksIv = ByteArray(0), sealedDek = ByteArray(0)))
    }

    fun wipe() {
        if (file.exists()) file.delete()
        val tmp = File(file.parentFile, "vault.bin.tmp")
        if (tmp.exists()) tmp.delete()
    }

    private data class Blob(
        val salt: ByteArray,
        val ksIv: ByteArray,
        val sealedDek: ByteArray,
        val payload: VaultCrypto.EncryptedField,
    )

    private fun encryptEntries(key: ByteArray, entries: List<VaultEntry>): VaultCrypto.EncryptedField {
        val json = VaultJson.toJson(entries).toByteArray(Charsets.UTF_8)
        return VaultCrypto.encryptField(key, json, aad = VaultCrypto.MAGIC.toByteArray(Charsets.US_ASCII))
    }

    private fun decryptEntries(key: ByteArray, blob: Blob): List<VaultEntry> {
        val plain = VaultCrypto.decryptField(
            key,
            blob.payload,
            aad = VaultCrypto.MAGIC.toByteArray(Charsets.US_ASCII),
        )
        return VaultJson.fromJson(String(plain, Charsets.UTF_8))
    }

    private fun readBlob(): Blob {
        if (!file.exists()) throw VaultCorruptException("vault file missing")
        val bytes = file.readBytes()
        if (bytes.size < 4 + 16 + 4 + 4 + 12 + 16) throw VaultCorruptException("vault file too short")
        if (String(bytes, 0, 4, Charsets.US_ASCII) != VaultCrypto.MAGIC) throw VaultCorruptException("bad magic")
        var offset = 4
        val salt = bytes.copyOfRange(offset, offset + 16)
        offset += 16
        val ksIvLen = readInt(bytes, offset)
        offset += 4
        if (ksIvLen < 0 || offset + ksIvLen > bytes.size) throw VaultCorruptException("bad ks iv length")
        val ksIv = bytes.copyOfRange(offset, offset + ksIvLen)
        offset += ksIvLen
        val sealedLen = readInt(bytes, offset)
        offset += 4
        if (sealedLen < 0 || offset + sealedLen > bytes.size) throw VaultCorruptException("bad sealed dek length")
        val sealedDek = bytes.copyOfRange(offset, offset + sealedLen)
        offset += sealedLen
        val rest = bytes.copyOfRange(offset, bytes.size)
        if (rest.size <= 12 + 16) throw VaultCorruptException("bad payload")
        val iv = rest.copyOfRange(0, 12)
        val ctAndTag = rest.copyOfRange(12, rest.size)
        val ct = ctAndTag.copyOfRange(0, ctAndTag.size - 16)
        val tag = ctAndTag.copyOfRange(ctAndTag.size - 16, ctAndTag.size)
        return Blob(salt, ksIv, sealedDek, VaultCrypto.EncryptedField(iv, ct, tag))
    }

    private fun writeBlob(blob: Blob) {
        val out = ByteArrayOutputStream()
        val data = DataOutputStream(out)
        val magic = VaultCrypto.MAGIC.toByteArray(Charsets.US_ASCII)
        data.write(magic, 0, magic.size)
        data.write(blob.salt, 0, blob.salt.size)
        data.writeInt(blob.ksIv.size)
        data.write(blob.ksIv, 0, blob.ksIv.size)
        data.writeInt(blob.sealedDek.size)
        data.write(blob.sealedDek, 0, blob.sealedDek.size)
        data.write(blob.payload.iv, 0, blob.payload.iv.size)
        data.write(blob.payload.ciphertext, 0, blob.payload.ciphertext.size)
        data.write(blob.payload.tag, 0, blob.payload.tag.size)
        data.flush()
        val bytes = out.toByteArray()
        val tmp = File(file.parentFile, "vault.bin.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) {
            file.writeBytes(bytes)
            tmp.delete()
        }
    }

    private fun readInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun passwordToBytes(password: CharArray): ByteArray =
        ByteArray(password.size) { password[it].code.toByte() }
}
