package com.ahmed.passwordvault.crypto

import java.io.ByteArrayOutputStream

/**
 * EncryptedBackup: optional export/import of the vault, still 100% offline.
 *
 *   "BK1" | salt(16) | iv(b64) | '|' | GCM(JSON) (b64)
 *   key = Argon2id(backupPassword, salt)
 *
 * The backup password is independent of the master password, so a backup restores
 * on any device even without the original phone/Keystore. A wrong password fails
 * the GCM tag check, and no entry names or counts are readable without the password.
 */
object EncryptedBackup {

    const val MAGIC = "BK1"

    fun export(entries: List<BackupEntry>, backupPassword: CharArray): ByteArray {
        val salt = VaultCrypto.randomSalt()
        val key = VaultCrypto.deriveMasterKey(toBytes(backupPassword), salt)
        val enc = VaultCrypto.encryptField(key, toJson(entries).toByteArray(Charsets.UTF_8), aad = MAGIC.toByteArray())
        return ByteArrayOutputStream().apply {
            write(MAGIC.toByteArray(Charsets.US_ASCII))
            write(salt)
            write(VaultCrypto.b64(enc.iv).toByteArray(Charsets.US_ASCII))
            write('|'.code)
            write(VaultCrypto.b64(enc.ciphertext + enc.tag).toByteArray(Charsets.US_ASCII))
        }.toByteArray() // caller saves via SAF/Downloads; bytes never leave the phone
    }

    fun import(file: ByteArray, backupPassword: CharArray): List<BackupEntry> {
        require(file.size > 3 + 16 && String(file, 0, 3, Charsets.US_ASCII) == MAGIC) { "not a vault backup file" }
        val salt = file.copyOfRange(3, 19)
        val parts = String(file, 19, file.size - 19, Charsets.US_ASCII).split('|')
        require(parts.size == 2) { "corrupted backup file" }
        val iv = VaultCrypto.unb64(parts[0])
        val ct = VaultCrypto.unb64(parts[1])
        val key = VaultCrypto.deriveMasterKey(toBytes(backupPassword), salt)
        val plain = VaultCrypto.decryptField(
            key,
            VaultCrypto.EncryptedField(iv, ct.copyOfRange(0, ct.size - 16), ct.copyOfRange(ct.size - 16, ct.size)),
            aad = MAGIC.toByteArray()
        )
        return BackupJson.fromJson(String(plain, Charsets.UTF_8))
    }

    data class BackupEntry(
        val title: String,
        val username: String,
        val password: String,
        val url: String?,
        val notes: String?,
        val updatedAt: Long,
    )

    internal fun toBytes(pw: CharArray): ByteArray = ByteArray(pw.size) { pw[it].code.toByte() }

    // JSON via BackupJson (org.json, built into Android).
    private fun toJson(entries: List<BackupEntry>): String = BackupJson.toJson(entries)
}
