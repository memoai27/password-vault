package com.ahmed.passwordvault.ui

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ahmed.passwordvault.R
import com.ahmed.passwordvault.data.VaultEntry
import com.ahmed.passwordvault.data.VaultStore
import com.ahmed.passwordvault.data.WrongPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnlockScreen(store: VaultStore, onUnlocked: (ByteArray, List<VaultEntry>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val activity = remember(context) { context.findFragmentActivity() }
    val hasBio = remember(store) {
        store.hasBiometricSeal() && try {
            BiometricManager.from(context).canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            ) == BiometricManager.BIOMETRIC_SUCCESS
        } catch (e: Exception) {
            false
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.unlock_title)) }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.unlock_subtitle),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; error = null },
                label = { Text(stringResource(R.string.master_password)) },
                singleLine = true,
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            TextButton(
                onClick = { visible = !visible },
                modifier = Modifier.align(Alignment.Start)
            ) {
                Text(if (visible) stringResource(R.string.hide) else stringResource(R.string.show))
            }
            error?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.Start).padding(bottom = 8.dp)
                )
            }
            Button(
                onClick = {
                    if (!busy) {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                val unlockedVault = withContext(Dispatchers.Default) {
                                    store.unlockWithPassword(password.toCharArray())
                                }
                                onUnlocked(unlockedVault.key, unlockedVault.entries)
                            } catch (e: WrongPasswordException) {
                                error = context.getString(R.string.error_wrong_password)
                            } catch (e: Exception) {
                                error = context.getString(R.string.error_vault_open)
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                enabled = !busy && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.unlock_button))
                }
            }
            if (hasBio) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        val act = activity
                        if (act != null && !busy) {
                            error = null
                            val prompt = BiometricPrompt(
                                act,
                                ContextCompat.getMainExecutor(act),
                                object : BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                        busy = true
                                        scope.launch {
                                            try {
                                                val pair = withContext(Dispatchers.IO) {
                                                    val dek = store.unsealWithKeystore()
                                                    val loaded = store.entriesWithKey(dek)
                                                    dek to loaded
                                                }
                                                onUnlocked(pair.first, pair.second)
                                            } catch (e: Exception) {
                                                error = context.getString(R.string.error_biometric_failed)
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    }

                                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                        if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                                            errorCode != BiometricPrompt.ERROR_CANCELED &&
                                            errorCode != BiometricPrompt.ERROR_USER_CANCELED
                                        ) {
                                            error = context.getString(R.string.error_biometric_failed)
                                        }
                                    }
                                }
                            )
                            prompt.authenticate(biometricPromptInfo(context))
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.unlock_biometric))
                }
            }
        }
    }
}
