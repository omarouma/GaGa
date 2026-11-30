package app.gagachat.feature.settings.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gagachat.core.model.ContentPreview
import app.gagachat.core.model.ConversationAlertSettings
import app.gagachat.core.model.FocusSchedule
import app.gagachat.core.model.NotificationPriority
import app.gagachat.core.ui.component.GagaDivider
import app.gagachat.core.ui.component.GagaScaffold
import app.gagachat.core.ui.component.GagaSectionHeader
import app.gagachat.core.ui.component.GagaSettingsRow
import app.gagachat.core.ui.theme.GagaDimens
import kotlinx.coroutines.flow.Flow

private val DAY_LABELS = listOf("M", "T", "W", "T", "F", "S", "S")

/**
 * Notification Centre: GaGa's own focus schedule and per-chat alert overrides.
 *
 * Everything here is persisted and read by the delivery pipeline on every
 * notification, so a change takes effect on the very next alert.
 */
@Composable
fun NotificationCentreScreen(
    onBack: () -> Unit,
    viewModel: NotificationCentreViewModel = hiltViewModel(),
) {
    val focus by viewModel.focus.collectAsStateWithLifecycle()
    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val unread by viewModel.unreadCount.collectAsStateWithLifecycle()
    val requireUnlock by viewModel.requireUnlockForSensitive.collectAsStateWithLifecycle()
    val expiry by viewModel.contentExpiryMinutes.collectAsStateWithLifecycle()

    var editingStart by remember { mutableStateOf(false) }
    var editingEnd by remember { mutableStateOf(false) }
    var editingChat by remember { mutableStateOf<ChatAlertRow?>(null) }

    if (editingStart || editingEnd) {
        TimePickerDialog(
            title = if (editingStart) "Focus starts at" else "Focus ends at",
            initialMinute = if (editingStart) focus.startMinute else focus.endMinute,
            onDismiss = { editingStart = false; editingEnd = false },
            onPick = { minute ->
                if (editingStart) viewModel.setFocusWindow(minute, focus.endMinute)
                else viewModel.setFocusWindow(focus.startMinute, minute)
                editingStart = false
                editingEnd = false
            },
        )
    }

    editingChat?.let { row ->
        ChatAlertDialog(
            row = row,
            settingsFlow = viewModel.conversationSettings(row.conversationId),
            onDismiss = { editingChat = null },
            onMute = { duration -> viewModel.muteFor(row.conversationId, duration) },
            onUnmute = { viewModel.unmute(row.conversationId) },
            onMentionsOnly = { viewModel.setMentionsOnly(row.conversationId, it) },
            onAdminOnly = { viewModel.setAdminOnly(row.conversationId, it) },
            onSound = { viewModel.setSoundEnabled(row.conversationId, it) },
            onVibration = { viewModel.setVibrationEnabled(row.conversationId, it) },
            onAllowDnd = { viewModel.setAllowDuringDnd(row.conversationId, it) },
            onPriority = { viewModel.setPriority(row.conversationId, it) },
            onPreview = { viewModel.setPreview(row.conversationId, it) },
            onCustomSound = { viewModel.setCustomSound(row.conversationId, it) },
            onReset = {
                viewModel.reset(row.conversationId)
                editingChat = null
            },
        )
    }

    GagaScaffold(title = "Notification Centre", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            // ---- Summary -----------------------------------------------------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Notifications, contentDescription = null)
                Column(modifier = Modifier.padding(start = GagaDimens.space12)) {
                    Text(
                        text = if (unread == 0) "You're all caught up" else "$unread unread notification${if (unread == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "History is kept on this device and capped at 500 entries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GagaDimens.space16),
                horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8),
            ) {
                AssistChip(
                    onClick = viewModel::markAllRead,
                    label = { Text("Mark all read") },
                    leadingIcon = { Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
                AssistChip(
                    onClick = viewModel::clearHistory,
                    label = { Text("Clear history") },
                    leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }

            GagaDivider()

            // ---- Focus mode --------------------------------------------------
            GagaSectionHeader(text = "Focus mode")
            GagaSettingsRow(
                title = "Focus mode",
                subtitle = "Silence alerts during a daily window. Calls, security alerts and mentions can still break through.",
                leadingIcon = Icons.Filled.Bedtime,
                trailing = {
                    Switch(checked = focus.enabled, onCheckedChange = viewModel::setFocusEnabled)
                },
            )
            if (focus.enabled) {
                GagaSettingsRow(
                    title = "Starts at",
                    subtitle = formatMinute(focus.startMinute),
                    onClick = { editingStart = true },
                )
                GagaSettingsRow(
                    title = "Ends at",
                    subtitle = formatMinute(focus.endMinute),
                    onClick = { editingEnd = true },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space8),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DAY_LABELS.forEachIndexed { index, label ->
                        val selected = focus.daysMask and (1 shl index) != 0
                        DayChip(
                            label = label,
                            selected = selected,
                            onClick = { viewModel.toggleFocusDay(index) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                GagaSettingsRow(
                    title = "Allow calls",
                    subtitle = "Incoming calls still ring during focus",
                    trailing = {
                        Switch(checked = focus.allowCalls, onCheckedChange = viewModel::setFocusAllowCalls)
                    },
                )
                GagaSettingsRow(
                    title = "Allow priority chats",
                    subtitle = "Chats marked as priority still alert",
                    trailing = {
                        Switch(
                            checked = focus.allowPriorityContacts,
                            onCheckedChange = viewModel::setFocusAllowPriorityContacts,
                        )
                    },
                )
                GagaSettingsRow(
                    title = "Allow mentions",
                    subtitle = "@mentions still alert",
                    trailing = {
                        Switch(
                            checked = focus.allowMentions,
                            onCheckedChange = viewModel::setFocusAllowMentions,
                        )
                    },
                )
            }

            GagaDivider()

            // ---- Privacy -----------------------------------------------------
            GagaSectionHeader(text = "Privacy")
            GagaSettingsRow(
                title = "Hide content until unlocked",
                subtitle = "Sensitive messages show only the sender on the lock screen until you unlock the device.",
                leadingIcon = Icons.Filled.Lock,
                trailing = {
                    Switch(
                        checked = requireUnlock,
                        onCheckedChange = viewModel::setRequireUnlockForSensitive,
                    )
                },
            )
            Text(
                text = "Notification content expiry",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(
                    start = GagaDimens.space16,
                    end = GagaDimens.space16,
                    top = GagaDimens.space8,
                ),
            )
            Text(
                text = "Old alerts disappear from the shade automatically. One-time passcodes are always hidden until unlock.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = GagaDimens.space16),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space8),
                horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8),
            ) {
                listOf(0 to "Never", 15 to "15m", 60 to "1h", 24 * 60 to "24h").forEach { (minutes, label) ->
                    AssistChip(
                        onClick = { viewModel.setContentExpiryMinutes(minutes) },
                        label = { Text(label) },
                        leadingIcon = if (expiry == minutes) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                    )
                }
            }

            GagaDivider()

            // ---- Per-chat overrides ------------------------------------------
            GagaSectionHeader(text = "Per-chat alerts")
            Text(
                text = "Choose how each chat and group alerts you. Overrides apply on top of the global switches.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space4),
            )
            if (chats.isEmpty()) {
                Text(
                    text = "No chats yet. Once you start a conversation it will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(GagaDimens.space16),
                )
            } else {
                chats.forEach { row ->
                    GagaSettingsRow(
                        title = row.title,
                        subtitle = chatSubtitle(row),
                        onClick = { editingChat = row },
                    )
                }
            }
            Spacer(modifier = Modifier.height(GagaDimens.space32))
        }
    }
}

private fun chatSubtitle(row: ChatAlertRow): String {
    val parts = mutableListOf<String>()
    if (row.isMuted) {
        val until = row.muteUntilEpochMs
        parts += if (until == null || until == Long.MAX_VALUE) "Muted" else "Muted until ${formatTimestamp(until)}"
    }
    if (row.mentionsOnly) parts += "Mentions only"
    if (row.adminOnly) parts += "Admin announcements only"
    row.priority?.let { parts += "Priority: ${it.name.lowercase()}" }
    if (parts.isEmpty()) parts += "Default alerts"
    return parts.joinToString(" \u00b7 ")
}

private fun formatTimestamp(epochMs: Long): String {
    val calendar = java.util.Calendar.getInstance().apply { timeInMillis = epochMs }
    val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
    val minute = calendar.get(java.util.Calendar.MINUTE).toString().padStart(2, '0')
    return "$hour:$minute"
}

private fun formatMinute(minuteOfDay: Int): String {
    val hour = (minuteOfDay / 60) % 24
    val minute = minuteOfDay % 60
    return "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
}

@Composable
private fun DayChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .height(36.dp)
            .background(
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TimePickerDialog(
    title: String,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items((0 until 48).toList()) { index ->
                    val minute = index * 30
                    Text(
                        text = formatMinute(minute),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (minute == initialMinute) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(minute) }
                            .padding(vertical = GagaDimens.space12),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ChatAlertDialog(
    row: ChatAlertRow,
    settingsFlow: Flow<ConversationAlertSettings>,
    onDismiss: () -> Unit,
    onMute: (Long) -> Unit,
    onUnmute: () -> Unit,
    onMentionsOnly: (Boolean) -> Unit,
    onAdminOnly: (Boolean) -> Unit,
    onSound: (Boolean) -> Unit,
    onVibration: (Boolean) -> Unit,
    onAllowDnd: (Boolean) -> Unit,
    onPriority: (NotificationPriority?) -> Unit,
    onPreview: (ContentPreview?) -> Unit,
    onCustomSound: (String?) -> Unit,
    onReset: () -> Unit,
) {
    val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = ConversationAlertSettings())
    val muted = row.isMuted
    val context = LocalContext.current
    val ringtonePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = result.data?.getParcelableExtra<android.net.Uri>(
                android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI,
            )
            onCustomSound(uri?.toString())
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("Mute", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8),
                ) {
                    listOf(
                        "1h" to 3_600_000L,
                        "8h" to 8 * 3_600_000L,
                        "24h" to 24 * 3_600_000L,
                        "7d" to 7 * 24 * 3_600_000L,
                    ).forEach { (label, duration) ->
                        AssistChip(onClick = { onMute(duration) }, label = { Text(label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8)) {
                    AssistChip(onClick = { onMute(Long.MAX_VALUE) }, label = { Text("Always") })
                    if (muted) {
                        AssistChip(onClick = onUnmute, label = { Text("Unmute") })
                    }
                }

                GagaDivider()

                ToggleRow("Mentions only", settings.mentionsOnly, onMentionsOnly)
                if (row.isGroup) {
                    ToggleRow("Admin announcements only", settings.adminOnly, onAdminOnly)
                }
                ToggleRow("Sound", settings.soundEnabled, onSound)
                ToggleRow("Vibration", settings.vibrationEnabled, onVibration)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8),
                ) {
                    AssistChip(
                        onClick = {
                            val intent = android.content.Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(
                                    android.media.RingtoneManager.EXTRA_RINGTONE_TYPE,
                                    android.media.RingtoneManager.TYPE_NOTIFICATION,
                                )
                                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                putExtra(
                                    android.media.RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                                    android.media.RingtoneManager.getDefaultUri(
                                        android.media.RingtoneManager.TYPE_NOTIFICATION,
                                    ),
                                )
                                putExtra(
                                    android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                    settings.customSoundUri?.let(android.net.Uri::parse),
                                )
                            }
                            runCatching { ringtonePicker.launch(intent) }
                        },
                        label = { Text(if (settings.customSoundUri == null) "Choose ringtone" else "Change ringtone") },
                    )
                    if (settings.customSoundUri != null) {
                        AssistChip(onClick = { onCustomSound(null) }, label = { Text("Default tone") })
                    }
                }
                ToggleRow("Allow during focus / DND", settings.allowDuringDnd, onAllowDnd)

                GagaDivider()

                Text("Priority", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8)) {
                    NotificationPriority.entries.forEach { priority ->
                        AssistChip(
                            onClick = { onPriority(if (settings.priority == priority) null else priority) },
                            label = { Text(priority.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }

                Text("Preview", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8)) {
                    ContentPreview.entries.forEach { preview ->
                        AssistChip(
                            onClick = { onPreview(if (settings.preview == preview) null else preview) },
                            label = { Text(preview.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = { TextButton(onClick = onReset) { Text("Reset") } },
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = GagaDimens.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Suppress("unused")
private fun FocusSchedule.summary(): String =
    "${formatMinute(startMinute)} \u2013 ${formatMinute(endMinute)}"
