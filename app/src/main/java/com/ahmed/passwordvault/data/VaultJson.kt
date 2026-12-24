package com.ahmed.passwordvault.data

import org.json.JSONArray
import org.json.JSONObject

/** JSON shape of the decrypted vault payload: {"entries": [...]} */
internal object VaultJson {

    fun toJson(entries: List<VaultEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("title", entry.title)
                    put("username", entry.username)
                    put("password", entry.password)
                    put("notes", entry.notes)
                    put("createdAt", entry.createdAt)
                    put("updatedAt", entry.updatedAt)
                }
            )
        }
        return JSONObject().put("entries", array).toString()
    }

    fun fromJson(json: String): List<VaultEntry> {
        val root = JSONObject(json)
        val array = root.optJSONArray("entries") ?: return emptyList()
        val out = ArrayList<VaultEntry>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            out.add(
                VaultEntry(
                    id = obj.optString("id", ""),
                    title = obj.optString("title", ""),
                    username = obj.optString("username", ""),
                    password = obj.optString("password", ""),
                    notes = obj.optString("notes", ""),
                    createdAt = obj.optLong("createdAt", 0L),
                    updatedAt = obj.optLong("updatedAt", 0L),
                )
            )
        }
        return out
    }
}
