package com.ahmed.passwordvault

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import com.ahmed.passwordvault.ui.VaultApp

/**
 * Entry point of the app. It only sets up the Compose content and hands over
 * to [VaultApp], which lives in the `ui` package (Agent 2's area).
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                VaultApp()
            }
        }
    }
}
