package hu.kadam.boomerang.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import hu.kadam.boomerang.R
import hu.kadam.boomerang.app
import hu.kadam.boomerang.data.Thought
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The list view: open thoughts on top, checked-off ones below, struck through. */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            BoomerangTheme {
                ListScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Safety net: if anything got lost (e.g. a force-stop cleared the alarm), restore it here.
        app.appScope.launch { app.repository.processDue() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListScreen() {
    val context = LocalContext.current
    val repo = context.app.repository
    val scope = rememberCoroutineScope()
    val thoughtsFlow = remember { repo.observeAll() }
    val thoughts by thoughtsFlow.collectAsState(initial = null)

    var notificationsOk by remember { mutableStateOf(true) }
    var batteryOk by remember { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf(false) }
    var delayMinutes by remember { mutableIntStateOf(context.app.settings.returnDelayMinutes) }
    var pickDelay by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Thought?>(null) }
    var repeating by remember { mutableStateOf<Thought?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val deletedText = stringResource(R.string.deleted)
    val undoText = stringResource(R.string.undo)
    // Deletes right away; the snackbar's Undo puts the thought back.
    val delete: (Thought) -> Unit = { thought ->
        scope.launch {
            val removed = repo.delete(thought.id) ?: return@launch
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(deletedText, undoText) == SnackbarResult.ActionPerformed) {
                repo.restore(removed)
            }
        }
    }

    // Ticks every 15 s so the "in 12 min" countdowns stay current, and restarts on every change
    // to the list so a thought that just came back doesn't show a stale countdown.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(thoughts) {
        while (true) {
            now = System.currentTimeMillis()
            delay(15_000)
        }
    }

    // Re-check permissions on every return (e.g. coming back from Settings).
    LifecycleResumeEffect(Unit) {
        notificationsOk = context.app.notifier.canPost()
        batteryOk = isIgnoringBatteryOptimizations(context)
        onPauseOrDispose { }
    }

    // Ask for the notification permission on first launch (and until it's granted).
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { notificationsOk = context.app.notifier.canPost() }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !context.app.notifier.canPost()) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val all = thoughts.orEmpty()
    val open = all.filter { !it.done && !it.recurring }
    // Recurring: the ones currently due first, then by their next return.
    val recurring = all.filter { it.recurring }
        .sortedWith(compareBy<Thought> { it.done }.thenBy { it.nextFireAt ?: Long.MAX_VALUE })
    val done = all.filter { it.done && !it.recurring }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tile),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.app_name))
                    }
                },
                actions = {
                    // Shows the current return delay; tap to change it.
                    TextButton(onClick = { pickDelay = true }) {
                        Text(stringResource(R.string.delay_button, formatDuration(context, delayMinutes)))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (!notificationsOk) {
                item {
                    Banner(
                        text = stringResource(R.string.banner_notifications),
                        button = stringResource(R.string.banner_notifications_button),
                        onClick = { openNotificationSettings(context) },
                    )
                }
            }
            if (!batteryOk) {
                item {
                    Banner(
                        text = stringResource(R.string.banner_battery),
                        button = stringResource(R.string.banner_battery_button),
                        onClick = { requestIgnoreBatteryOptimizations(context) },
                    )
                }
            }

            if (thoughts != null && open.isEmpty() && done.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.list_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                    )
                }
            }

            if (open.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.list_open)) }
                items(open, key = { it.id }) { thought ->
                    ThoughtRow(
                        thought,
                        now = now,
                        onToggle = { scope.launch { repo.markDone(thought.id) } },
                        onEditText = { editing = thought },
                        onEditRepeat = { repeating = thought },
                        onDelete = { delete(thought) },
                    )
                }
            }

            if (recurring.isNotEmpty()) {
                if (open.isNotEmpty()) {
                    item { HorizontalDivider(Modifier.padding(top = 16.dp, bottom = 4.dp)) }
                }
                item { SectionHeader(stringResource(R.string.list_recurring)) }
                items(recurring, key = { it.id }) { thought ->
                    ThoughtRow(
                        thought,
                        now = now,
                        onToggle = {
                            scope.launch {
                                if (thought.done) repo.reopen(thought.id) else repo.markDone(thought.id)
                            }
                        },
                        onEditText = { editing = thought },
                        onEditRepeat = { repeating = thought },
                        onDelete = { delete(thought) },
                    )
                }
            }

            if (done.isNotEmpty()) {
                if (open.isNotEmpty() || recurring.isNotEmpty()) {
                    item { HorizontalDivider(Modifier.padding(top = 16.dp, bottom = 4.dp)) }
                }
                item { SectionHeader(stringResource(R.string.list_done)) }
                items(done, key = { it.id }) { thought ->
                    ThoughtRow(
                        thought,
                        now = now,
                        onToggle = { scope.launch { repo.reopen(thought.id) } },
                        onEditText = { editing = thought },
                        onEditRepeat = { repeating = thought },
                        onDelete = { delete(thought) },
                    )
                }
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        OutlinedButton(onClick = { confirmDelete = true }) {
                            Text(stringResource(R.string.delete_done))
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_done_confirm_title)) },
            text = { Text(stringResource(R.string.delete_done_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { repo.deleteDone() }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (pickDelay) {
        DurationDialog(
            title = stringResource(R.string.delay_title),
            text = stringResource(R.string.delay_text),
            initialMinutes = delayMinutes,
            onSave = {
                delayMinutes = it
                context.app.settings.returnDelayMinutes = it
                pickDelay = false
            },
            onDismiss = { pickDelay = false },
        )
    }

    editing?.let { thought ->
        EditDialog(
            initial = thought.text,
            onSave = { text ->
                editing = null
                scope.launch { repo.updateText(thought.id, text) }
            },
            onDismiss = { editing = null },
        )
    }

    repeating?.let { thought ->
        DurationDialog(
            title = stringResource(R.string.repeat_title),
            text = stringResource(R.string.repeat_text),
            // A thought that doesn't repeat yet starts from "1 day".
            initialMinutes = thought.repeatMinutes ?: (24 * 60),
            onSave = { minutes ->
                repeating = null
                scope.launch { repo.setRecurrence(thought.id, minutes) }
            },
            onDismiss = { repeating = null },
            onTurnOff = if (thought.recurring) {
                {
                    repeating = null
                    scope.launch { repo.setRecurrence(thought.id, null) }
                }
            } else null,
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp, start = 4.dp),
    )
}

/** Edits a thought's text (opened with a long press on a row). */
@Composable
private fun EditDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    // Cursor at the end of the text, keyboard up right away.
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val text = value.text
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }, enabled = text.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/**
 * One thought row. Tapping toggles it between open and done ([onToggle]); a long press opens a
 * small menu to edit its text ([onEditText]), set how it repeats ([onEditRepeat]) or delete it
 * ([onDelete]).
 */
@Composable
private fun ThoughtRow(
    thought: Thought,
    now: Long,
    onToggle: () -> Unit,
    onEditText: () -> Unit,
    onEditRepeat: () -> Unit,
    onDelete: () -> Unit,
) {
    val isDone = thought.done
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (isDone) MaterialTheme.colorScheme.surface
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onToggle, onLongClick = { menuOpen = true }),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, end = 16.dp)) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Checkbox(checked = isDone, onCheckedChange = { onToggle() })
                }
                Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                    Text(
                        text = thought.text,
                        style = MaterialTheme.typography.bodyLarge,
                        // A done recurring thought isn't finished, just waiting: no strike-through.
                    textDecoration = if (isDone && !thought.recurring) TextDecoration.LineThrough else null,
                        color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = metaLine(LocalContext.current, thought, now),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_edit_text)) },
                onClick = { menuOpen = false; onEditText() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_repeat)) },
                onClick = { menuOpen = false; onEditRepeat() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_delete)) },
                onClick = { menuOpen = false; onDelete() },
            )
        }
    }
}

@Composable
private fun Banner(text: String, button: String, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text, color = MaterialTheme.colorScheme.onErrorContainer)
            FilledTonalButton(onClick = onClick, modifier = Modifier.padding(top = 8.dp)) { Text(button) }
        }
    }
}


/**
 * The small line under a thought.
 * - Ordinary: capture time, its "+" code and, while on its way back, the countdown:
 *   "Today 18:20 · +60 · in 42 min".
 * - Recurring: its rhythm and, while on its way back (or waiting for its next occurrence), the
 *   countdown: "↻ every 3 d · in 2 d 4 h".
 */
private fun metaLine(context: Context, thought: Thought, now: Long): String {
    val parts = mutableListOf<String>()
    val repeat = thought.repeatMinutes
    if (repeat != null) {
        parts += context.getString(R.string.recur_meta, formatDuration(context, repeat))
    } else {
        parts += formatTime(context, thought.createdAt)
        thought.timeCodeMinutes?.let { parts += formatTimeCode(it) }
    }
    val next = thought.nextFireAt
    if ((!thought.done || thought.recurring) && next != null && next > now) {
        parts += formatCountdown(context, next - now)
    }
    return parts.joinToString(" · ")
}

/** "Today 14:05", "Dec 9, 18:30", or for an earlier year "Dec 9, 2025, 18:30". */
private fun formatTime(context: Context, millis: Long): String {
    val locale = Locale.getDefault()
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    return when {
        time.toLocalDate() == today -> "${context.getString(R.string.today)} ${DateTimeFormatter.ofPattern("HH:mm", locale).format(time)}"
        time.year == today.year -> DateTimeFormatter.ofPattern("MMM d, HH:mm", locale).format(time)
        else -> DateTimeFormatter.ofPattern("MMM d, yyyy, HH:mm", locale).format(time)
    }
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

@SuppressLint("BatteryLife")
private fun requestIgnoreBatteryOptimizations(context: Context) {
    val intent = Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
        .setData("package:${context.packageName}".toUri())
    runCatching { context.startActivity(intent) }.onFailure {
        // If the OEM blocks the direct dialog, open the full list instead.
        context.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

private fun openNotificationSettings(context: Context) {
    context.startActivity(
        Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName),
    )
}
