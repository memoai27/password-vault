package com.ahmed.passwordvault.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ahmed.passwordvault.R
import com.ahmed.passwordvault.data.VaultBackup
import com.ahmed.passwordvault.data.VaultEntry
import com.ahmed.passwordvault.data.VaultStore
import com.ahmed.passwordvault.data.WrongPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    entries: List<VaultEntry>,
    key: ByteArray,
    store: VaultStore,
    pickerActive: MutableState<Boolean>,
    onEntriesChanged: (List<VaultEntry>) -> Unit,
    onKeyChanged: (ByteArray) -> Unit,
    onLock: () -> Unit,
    onWiped: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var message by remember { mutableStateOf<String?>(null) }
    var hasBio by remember { mutableStateOf(store.hasBiometricSeal()) }

    var showChange by remember { mutableStateOf(false) }
    var curPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var newPw2 by remember { mutableStateOf("") }
    var changeBusy by remember { mutableStateOf(false) }
    var changeError by remember { mutableStateOf<String?>(null) }

    var showExport by remember { mutableStateOf(false) }
    var exportPw by remember { mutableStateOf("") }
    var exportPw2 by remember { mutableStateOf("") }
    var exportBusy by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var pendingExport by remember { mutableStateOf<ByteArray?>(null) }

    var pendingImport by remember { mutableStateOf<ByteArray?>(null) }
    var showImportPw by remember { mutableStateOf(false) }
    var importPw by remember { mutableStateOf("") }
    var importBusy by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var showReplace by remember { mutableStateOf(false) }
    var pendingReplace by remember { mutableStateOf<List<VaultEntry>?>(null) }

    var showWipe by remember { mutableStateOf(false) }

    val createDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        pickerActive.value = false
        val bytes = pendingExport
        pendingExport = null
        if (uri != null && bytes != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        true
                    } catch (e: Exception) {
                        false
                    }
                }
                message = context.getString(if (ok) R.string.export_done else R.string.export_failed)
            }
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        pickerActive.value = false
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    } catch (e: Exception) {
                        null
                    }
                }
                if (bytes == null || bytes.isEmpty()) {
                    message = context.getString(R.string.import_failed)
                } else {
                    pendingImport = bytes
                    showImportPw = true
                }
            }
        }
    }

    LaunchedEffect(message) {
        val current = message
        if (current != null) {
            snackbarHostState.showSnackbar(current)
            message = null
        }
    }

    val applyImport: (List<VaultEntry>) -> Unit = { imported ->
        scope.launch {
            try {
                withContext(Dispatchers.IO) { store.saveEntries(key, imported) }
                onEntriesChanged(imported)
                message = context.getString(R.string.import_done)
            } catch (e: Exception) {
                message = context.getString(R.string.import_failed)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(stringResource(R.string.settings_security), style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { showChange = true; changeError = null },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.change_master_password))
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    if (hasBio) {
                        scope.launch {
                            withContext(Dispatchers.IO) { store.disableBiometricSeal() }
                            hasBio = store.hasBiometricSeal()
                            message = context.getString(R.string.biometric_disabled)
                        }
                    } else {
                        val act = context.findFragmentActivity()
                        if (act == null) {
                            message = context.getString(R.string.biometric_unavailable)
                        } else {
                            pickerActive.value = true
                            val prompt = BiometricPrompt(
                                act,
                                ContextCompat.getMainExecutor(act),
                                object : BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                        pickerActive.value = false
                                        scope.launch {
                                            val ok = withContext(Dispatchers.IO) { store.enableBiometricSeal(key) }
                                            hasBio = store.hasBiometricSeal()
                                            message = context.getString(if (ok) R.string.biometric_enabled else R.string.biometric_enable_failed)
                                        }
                                    }

                                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                        pickerActive.value = false
                                        if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                                            errorCode != BiometricPrompt.ERROR_CANCELED &&
                                            errorCode != BiometricPrompt.ERROR_USER_CANCELED
                                        ) {
                                            message = context.getString(R.string.biometric_enable_failed)
                                        }
                                    }
                                }
                            )
                            prompt.authenticate(biometricPromptInfo(context))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(if (hasBio) R.string.biometric_disable else R.string.biometric_enable))
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(stringResource(R.string.settings_backup), style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { showExport = true; exportError = null },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.export_backup))
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    pickerActive.value = true
                    openDocLauncher.launch(arrayOf("*/*"))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.import_backup))
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(stringResource(R.string.settings_session), style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onLock,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.lock_now))
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(stringResource(R.string.settings_danger), style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showWipe = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.wipe_vault))
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(stringResource(R.string.settings_about), style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(stringResource(R.string.about_text), style = MaterialTheme.typography.bodySmall)
        }
    }

    if (showChange) {
        AlertDialog(
            onDismissRequest = { if (!changeBusy) showChange = false },
            title = { Text(stringResource(R.string.change_master_password)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = curPw,
                        onValueChange = { curPw = it; changeError = null },
                        label = { Text(stringResource(R.string.current_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPw,
                        onValueChange = { newPw = it; changeError = null },
                        label = { Text(stringResource(R.string.new_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPw2,
                        onValueChange = { newPw2 = it; changeError = null },
                        label = { Text(stringResource(R.string.confirm_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    changeError?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !changeBusy,
                    onClick = {
                        when {
                            newPw.length < 6 -> changeError = context.getString(R.string.error_password_short)
                            newPw != newPw2 -> changeError = context.getString(R.string.error_password_mismatch)
                            else -> {
                                changeBusy = true
                                changeError = null
                                scope.launch {
                                    try {
                                        val newKey = withContext(Dispatchers.Default) {
                                            store.changeMasterPassword(curPw.toCharArray(), newPw.toCharArray(), entries)
                                        }
                                        onKeyChanged(newKey)
                                        hasBio = store.hasBiometricSeal()
                                        showChange = false
                                        curPw = ""
                                        newPw = ""
                                        newPw2 = ""
                                        message = context.getString(R.string.password_changed)
                                    } catch (e: WrongPasswordException) {
                                        changeError = context.getString(R.string.error_wrong_password)
                                    } catch (e: Exception) {
                                        changeError = context.getString(R.string.password_change_failed)
                                    } finally {
                                        changeBusy = false
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showChange = false },
                    enabled = !changeBusy
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showExport) {
        AlertDialog(
            onDismissRequest = { if (!exportBusy) showExport = false },
            title = { Text(stringResource(R.string.export_backup)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.backup_password_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = exportPw,
                        onValueChange = { exportPw = it; exportError = null },
                        label = { Text(stringResource(R.string.backup_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = exportPw2,
                        onValueChange = { exportPw2 = it; exportError = null },
                        label = { Text(stringResource(R.string.backup_password_confirm)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    exportError?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !exportBusy,
                    onClick = {
                        when {
                            exportPw.length < 4 -> exportError = context.getString(R.string.backup_password_required)
                            exportPw != exportPw2 -> exportError = context.getString(R.string.error_password_mismatch)
                            else -> {
                                exportBusy = true
                                exportError = null
                                scope.launch {
                                    try {
                                        val bytes = withContext(Dispatchers.Default) {
                                            VaultBackup.export(entries, exportPw.toCharArray())
                                        }
                                        pendingExport = bytes
                                        showExport = false
                                        exportPw = ""
                                        exportPw2 = ""
                                        pickerActive.value = true
                                        createDocLauncher.launch("password-vault-backup.bk1")
                                    } catch (e: Exception) {
                                        exportError = context.getString(R.string.export_failed)
                                    } finally {
                                        exportBusy = false
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showExport = false },
                    enabled = !exportBusy
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showImportPw) {
        AlertDialog(
            onDismissRequest = { if (!importBusy) showImportPw = false },
            title = { Text(stringResource(R.string.import_backup)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.import_password_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = importPw,
                        onValueChange = { importPw = it; importError = null },
                        label = { Text(stringResource(R.string.backup_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    importError?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !importBusy,
                    onClick = {
                        val bytes = pendingImport
                        if (bytes == null) {
                            showImportPw = false
                        } else if (importPw.isEmpty()) {
                            importError = context.getString(R.string.backup_password_required)
                        } else {
                            importBusy = true
                            importError = null
                            scope.launch {
                                try {
                                    val imported = withContext(Dispatchers.Default) {
                                        VaultBackup.restore(bytes, importPw.toCharArray())
                                    }
                                    showImportPw = false
                                    importPw = ""
                                    if (entries.isNotEmpty()) {
                                        pendingReplace = imported
                                        showReplace = true
                                    } else {
                                        applyImport(imported)
                                    }
                                } catch (e: Exception) {
                                    importError = context.getString(R.string.import_error)
                                } finally {
                                    importBusy = false
                                }
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showImportPw = false; pendingImport = null },
                    enabled = !importBusy
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showReplace) {
        AlertDialog(
            onDismissRequest = { showReplace = false; pendingReplace = null },
            title = { Text(stringResource(R.string.import_replace_title)) },
            text = { Text(stringResource(R.string.import_replace_message)) },
            confirmButton = {
                TextButton(onClick = {
                    val imported = pendingReplace
                    showReplace = false
                    pendingReplace = null
                    pendingImport = null
                    if (imported != null) applyImport(imported)
                }) {
                    Text(stringResource(R.string.import_replace_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showReplace = false
                    pendingReplace = null
                    pendingImport = null
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showWipe) {
        AlertDialog(
            onDismissRequest = { showWipe = false },
            title = { Text(stringResource(R.string.wipe_title)) },
            text = { Text(stringResource(R.string.wipe_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showWipe = false
                    scope.launch {
                        withContext(Dispatchers.IO) { store.wipe() }
                        ClipboardHelper.clear(context)
                        onWiped()
                    }
                }) {
                    Text(stringResource(R.string.wipe_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipe = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
