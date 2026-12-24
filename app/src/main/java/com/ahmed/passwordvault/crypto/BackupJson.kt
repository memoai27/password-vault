package com.ahmed.passwordvault.crypto

import org.json.JSONArray
import org.json.JSONObject

/**
 * Backup JSON via org.json (built into Android, no extra dependency).
 * Escapes handled by the platform; nothing hand-rolled.
 */
internal object BackupJson {

    fun toJson(entries: List<EncryptedBackup.BackupEntry>): String =
        JSONArray().apply {
            entries.forEach { e ->
                put(JSONObject().apply {
                    put("title", e.title)
                    put("username", e.username)
                    put("password", e.password)
                    put("url", e.url ?: JSONObject.NULL)
                    put("notes", e.notes ?: JSONObject.NULL)
                    put("updatedAt", e.updatedAt)
                })
            }
        }.toString()

    fun fromJson(json: String): List<EncryptedBackup.BackupEntry> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            EncryptedBackup.BackupEntry(
                title = o.getString("title"),
                username = o.getString("username"),
                password = o.getString("password"),
                url = o.optStringOrNull("url"),
                notes = o.optStringOrNull("notes"),
                updatedAt = o.getLong("updatedAt"),
            )
        }
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (isNull(key)) null else getString(key)
}
