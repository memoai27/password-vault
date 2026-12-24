package com.ahmed.passwordvault.data

data class VaultEntry(
    val id: String,
    val title: String,
    val username: String,
    val password: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
)
