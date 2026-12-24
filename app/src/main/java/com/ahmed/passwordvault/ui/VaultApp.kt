package com.ahmed.passwordvault.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ahmed.passwordvault.data.VaultEntry
import com.ahmed.passwordvault.data.VaultStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface Screen {
    object Setup : Screen
    object Unlock : Screen
    object List : Screen
    data class Edit(val entryId: String?) : Screen
    object Settings : Screen
}

/**
 * Root composable of the app. Holds the unlocked session (key + entries) in
 * memory and switches between the screens. Locks as soon as the app goes to
 * the background.
 */
@Composable
fun VaultApp() {
    val context = LocalContext.current
    val store = remember { VaultStore(context.applicationContext) }
    val scope = rememberCoroutineScope()

    var screen by remember {
        mutableStateOf<Screen>(if (store.vaultExists()) Screen.Unlock else Screen.Setup)
    }
    var unlocked by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf<ByteArray?>(null) }
    var entries by remember { mutableStateOf<List<VaultEntry>>(emptyList()) }
    val pickerActive = remember { mutableStateOf(false) }

    val lockNow: () -> Unit = {
        unlocked = false
        key = null
        entries = emptyList()
        screen = Screen.Unlock
        ClipboardHelper.clear(context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && unlocked && !pickerActive.value) {
                lockNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = unlocked && screen != Screen.List) {
        screen = Screen.List
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val current = screen
        when {
            current is Screen.Setup && !unlocked -> SetupScreen(
                store = store,
                onReady = { newKey, loaded ->
                    key = newKey
                    entries = loaded
                    unlocked = true
                    screen = Screen.List
                }
            )

            !unlocked -> UnlockScreen(
                store = store,
                onUnlocked = { newKey, loaded ->
                    key = newKey
                    entries = loaded
                    unlocked = true
                    screen = Screen.List
                }
            )

            current is Screen.List -> VaultListScreen(
                entries = entries,
                onAdd = { screen = Screen.Edit(null) },
                onOpen = { id -> screen = Screen.Edit(id) },
                onDelete = { id ->
                    val updated = entries.filterNot { it.id == id }
                    entries = updated
                    val activeKey = key
                    if (activeKey != null) {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                runCatching { store.saveEntries(activeKey, updated) }
                            }
                        }
                    }
                },
                onSettings = { screen = Screen.Settings },
                onLock = { lockNow() }
            )

            current is Screen.Edit && key != null -> EntryEditScreen(
                initial = entries.firstOrNull { it.id == current.entryId },
                entries = entries,
                store = store,
                key = key!!,
                onBack = { screen = Screen.List },
                onSaved = { updated ->
                    entries = updated
                    screen = Screen.List
                }
            )

            current is Screen.Settings && key != null -> SettingsScreen(
                entries = entries,
                key = key!!,
                store = store,
                pickerActive = pickerActive,
                onEntriesChanged = { entries = it },
                onKeyChanged = { key = it },
                onLock = { lockNow() },
                onWiped = {
                    key = null
                    entries = emptyList()
                    unlocked = false
                    screen = Screen.Setup
                },
                onBack = { screen = Screen.List }
            )

            else -> UnlockScreen(
                store = store,
                onUnlocked = { newKey, loaded ->
                    key = newKey
                    entries = loaded
                    unlocked = true
                    screen = Screen.List
                }
            )
        }
    }
}
