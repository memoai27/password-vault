package com.ahmed.passwordvault.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.ahmed.passwordvault.R
import com.ahmed.passwordvault.data.VaultEntry
import com.ahmed.passwordvault.data.VaultStore
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditScreen(
    initial: VaultEntry?,
    entries: List<VaultEntry>,
    store: VaultStore,
    key: ByteArray,
    onBack: () -> Unit,
    onSaved: (List<VaultEntry>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val keyId = initial?.id
    var title by remember(keyId) { mutableStateOf(initial?.title ?: "") }
    var username by remember(keyId) { mutableStateOf(initial?.username ?: "") }
    var password by remember(keyId) { mutableStateOf(initial?.password ?: "") }
    var notes by remember(keyId) { mutableStateOf(initial?.notes ?: "") }
    var showPassword by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var showGenerator by remember { mutableStateOf(false) }
    val screenTitle = if (initial == null) stringResource(R.string.add_entry) else stringResource(R.string.edit_entry)

    val copyPassword: () -> Unit = {
        if (password.isNotEmpty()) {
            ClipboardHelper.copy(context, context.getString(R.string.password_label), password)
            val copied = password
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.copied_30s))
            }
            Handler(Looper.getMainLooper()).postDelayed(
                { ClipboardHelper.clearIfMatches(context.applicationContext, copied) },
                30_000L
            )
        }
    }

    val save: () -> Unit = {
        if (!saving) {
            if (title.isBlank()) {
                error = context.getString(R.string.error_title_required)
            } else {
                saving = true
                error = null
                val now = System.currentTimeMillis()
                val entry = if (initial != null) {
                    initial.copy(
                        title = title.trim(),
                        username = username.trim(),
                        password = password,
                        notes = notes,
                        updatedAt = now,
                    )
                } else {
                    VaultEntry(
                        id = UUID.randomUUID().toString(),
                        title = title.trim(),
                        username = username.trim(),
                        password = password,
                        notes = notes,
                        createdAt = now,
                        updatedAt = now,
                    )
                }
                val updated = if (initial != null) {
                    entries.map { if (it.id == entry.id) entry else it }
                } else {
                    entries + entry
                }
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { store.saveEntries(key, updated) }
                        onSaved(updated)
                    } catch (e: Exception) {
                        error = context.getString(R.string.error_save)
                    } finally {
                        saving = false
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(screenTitle) },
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
            OutlinedTextField(
                value = title,
                onValueChange = { title = it; error = null },
                label = { Text(stringResource(R.string.title_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(stringResource(R.string.username_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.password_label)) },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = { showPassword = !showPassword }) {
                    Text(if (showPassword) stringResource(R.string.hide) else stringResource(R.string.show))
                }
                TextButton(onClick = copyPassword) {
                    Text(stringResource(R.string.copy))
                }
                TextButton(onClick = { showGenerator = true }) {
                    Text(stringResource(R.string.generate))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.notes_label)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            )
            error?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = { save() },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.save))
            }
        }
    }

    if (showGenerator) {
        PasswordGeneratorDialog(
            onDismiss = { showGenerator = false },
            onUse = { generated ->
                password = generated
                showGenerator = false
            }
        )
    }
}

@Composable
fun PasswordGeneratorDialog(onDismiss: () -> Unit, onUse: (String) -> Unit) {
    var length by remember { mutableStateOf(16) }
    var uppercase by remember { mutableStateOf(true) }
    var digits by remember { mutableStateOf(true) }
    var symbols by remember { mutableStateOf(true) }
    var generated by remember { mutableStateOf(PasswordGenerator.generate(16, true, true, true)) }

    LaunchedEffect(length, uppercase, digits, symbols) {
        generated = PasswordGenerator.generate(length, uppercase, digits, symbols)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.generator_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.generator_preview),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = generated,
                    style = MaterialTheme.typography.bodyLarge,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                Text(stringResource(R.string.generator_length, length))
                Slider(
                    value = length.toFloat(),
                    onValueChange = { length = it.roundToInt() },
                    valueRange = 8f..64f,
                    steps = 55
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = uppercase, onCheckedChange = { uppercase = it })
                    Text(
                        text = stringResource(R.string.generator_uppercase),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = digits, onCheckedChange = { digits = it })
                    Text(
                        text = stringResource(R.string.generator_digits),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = symbols, onCheckedChange = { symbols = it })
                    Text(
                        text = stringResource(R.string.generator_symbols),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onUse(generated) }) {
                Text(stringResource(R.string.generator_use))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
