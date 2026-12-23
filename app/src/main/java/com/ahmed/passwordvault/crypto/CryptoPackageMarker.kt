package com.ahmed.passwordvault.crypto

/**
 * Marker for the crypto package — fo's area.
 *
 * Put the vault code here (same package: `com.ahmed.passwordvault.crypto`):
 *  - encrypted vault storage (AES-256-GCM)
 *  - key derivation from the master password (Argon2id)
 *  - Android Keystore key + BiometricPrompt unlock
 *  - optional encrypted backup / restore
 *
 * Nothing cryptographic is implemented yet; this file only keeps the package
 * present in the build until fo's files land. Delete it once they do.
 */
internal object CryptoPackageMarker
