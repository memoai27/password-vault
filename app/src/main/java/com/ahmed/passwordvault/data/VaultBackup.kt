package com.ahmed.passwordvault.data

import com.ahmed.passwordvault.crypto.EncryptedBackup
import java.util.UUID

/** Bridges UI entries to fo's encrypted BK1 backup. */
object VaultBackup {

    fun export(entries: List<VaultEntry>, backupPassword: CharArray): ByteArray {
        val backupEntries = entries.map {
            EncryptedBackup.BackupEntry(
                title = it.title,
                username = it.username,
                password = it.password,
                url = null,
                notes = it.notes,
                updatedAt = it.updatedAt,
            )
        }
        return EncryptedBackup.export(backupEntries, backupPassword)
    }

    fun restore(bytes: ByteArray, backupPassword: CharArray): List<VaultEntry> {
        val now = System.currentTimeMillis()
        return EncryptedBackup.`import`(bytes, backupPassword).map { b ->
            VaultEntry(
                id = UUID.randomUUID().toString(),
                title = b.title,
                username = b.username,
                password = b.password,
                notes = b.notes ?: "",
                createdAt = if (b.updatedAt > 0L) b.updatedAt else now,
                updatedAt = if (b.updatedAt > 0L) b.updatedAt else now,
            )
        }
    }
}
