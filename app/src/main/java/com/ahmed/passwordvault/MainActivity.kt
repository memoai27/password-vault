package com.ahmed.passwordvault

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.fragment.app.FragmentActivity
import com.ahmed.passwordvault.ui.VaultApp

/**
 * Entry point of the app. It only sets up the Compose content and hands over
 * to [VaultApp], which lives in the `ui` package.
 *
 * Extends FragmentActivity so androidx.biometric.BiometricPrompt can attach.
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                VaultApp()
            }
        }
    }
}
