package app.gagachat.feature.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gagachat.core.data.preferences.NotificationCentrePreferences
import app.gagachat.core.data.repository.NotificationHistoryRepository
import app.gagachat.core.database.dao.ConversationDao
import app.gagachat.core.model.ContentPreview
import app.gagachat.core.model.ConversationAlertSettings
import app.gagachat.core.model.FocusSchedule
import app.gagachat.core.model.NotificationPriority
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One row in the per-chat alert list. */
data class ChatAlertRow(
    val conversationId: String,
    val title: String,
    val isGroup: Boolean,
    val isMuted: Boolean,
    val muteUntilEpochMs: Long?,
    val mentionsOnly: Boolean,
    val adminOnly: Boolean,
    val priority: NotificationPriority?,
)

/**
 * Backs the Notification Centre settings screen: the in-app focus schedule and
 * the per-chat alert overrides.
 *
 * Both are real, persisted settings that the delivery pipeline
 * (`NotificationCentre`) reads on every notification, so changing them here
 * immediately changes what alerts and how.
 */
@HiltViewModel
class NotificationCentreViewModel @Inject constructor(
    private val centrePreferences: NotificationCentrePreferences,
    private val conversationDao: ConversationDao,
    private val history: NotificationHistoryRepository,
) : ViewModel() {

    val focus: StateFlow<FocusSchedule> = centrePreferences.focusSchedule
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FocusSchedule())

    val unreadCount: StateFlow<Int> = history.observeUnreadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val chats: StateFlow<List<ChatAlertRow>> = conversationDao.observeAll()
        .map { conversations ->
            conversations.map { conversation ->
                val settings = centrePreferences.conversationSettings(conversation.id).first()
                ChatAlertRow(
                    conversationId = conversation.id,
                    title = conversation.title?.takeIf { it.isNotBlank() }
                        ?: if (conversation.type == "group") "Group chat" else "Direct chat",
                    isGroup = conversation.type == "group",
                    isMuted = conversation.isMuted || settings.isMuted(System.currentTimeMillis()),
                    muteUntilEpochMs = settings.muteUntilEpochMs,
                    mentionsOnly = settings.mentionsOnly,
                    adminOnly = settings.adminOnly,
                    priority = settings.priority,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun conversationSettings(conversationId: String): Flow<ConversationAlertSettings> =
        centrePreferences.conversationSettings(conversationId)

    // ---- Focus schedule -----------------------------------------------------

    fun setFocusEnabled(enabled: Boolean) = launch { centrePreferences.setFocusEnabled(enabled) }

    fun setFocusWindow(startMinute: Int, endMinute: Int) =
        launch { centrePreferences.setFocusWindow(startMinute, endMinute) }

    fun toggleFocusDay(dayIndex: Int) = launch {
        val current = focus.value.daysMask
        val bit = 1 shl dayIndex.coerceIn(0, 6)
        centrePreferences.setFocusDays(current xor bit)
    }

    fun setFocusAllowCalls(value: Boolean) = launch { centrePreferences.setFocusAllowCalls(value) }

    fun setFocusAllowPriorityContacts(value: Boolean) =
        launch { centrePreferences.setFocusAllowPriorityContacts(value) }

    fun setFocusAllowMentions(value: Boolean) = launch { centrePreferences.setFocusAllowMentions(value) }

    // ---- Per-chat overrides -------------------------------------------------

    fun muteFor(conversationId: String, durationMs: Long) = launch {
        centrePreferences.muteConversation(conversationId, durationMs)
    }

    fun unmute(conversationId: String) = launch {
        centrePreferences.unmuteConversation(conversationId)
    }

    fun setMentionsOnly(conversationId: String, value: Boolean) = update(conversationId) {
        it.copy(mentionsOnly = value)
    }

    fun setAdminOnly(conversationId: String, value: Boolean) = update(conversationId) {
        it.copy(adminOnly = value)
    }

    fun setSoundEnabled(conversationId: String, value: Boolean) = update(conversationId) {
        it.copy(soundEnabled = value)
    }

    fun setVibrationEnabled(conversationId: String, value: Boolean) = update(conversationId) {
        it.copy(vibrationEnabled = value)
    }

    fun setAllowDuringDnd(conversationId: String, value: Boolean) = update(conversationId) {
        it.copy(allowDuringDnd = value)
    }

    fun setPriority(conversationId: String, priority: NotificationPriority?) = update(conversationId) {
        it.copy(priority = priority)
    }

    fun setPreview(conversationId: String, preview: ContentPreview?) = update(conversationId) {
        it.copy(preview = preview)
    }

    fun reset(conversationId: String) = launch {
        centrePreferences.resetConversationSettings(conversationId)
        conversationDao.setMuted(conversationId, false)
    }

    /** Sets (or clears) the per-conversation ringtone / message tone. */
    fun setCustomSound(conversationId: String, uri: String?) = launch {
        centrePreferences.setCustomSound(conversationId, uri)
    }

    // ---- Privacy ------------------------------------------------------------

    val requireUnlockForSensitive: StateFlow<Boolean> = centrePreferences.requireUnlockForSensitive
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val contentExpiryMinutes: StateFlow<Int> = centrePreferences.contentExpiryMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun setRequireUnlockForSensitive(value: Boolean) =
        launch { centrePreferences.setRequireUnlockForSensitive(value) }

    fun setContentExpiryMinutes(minutes: Int) =
        launch { centrePreferences.setContentExpiryMinutes(minutes) }

    fun markAllRead() = launch { history.markAllRead() }

    fun clearHistory() = launch { history.clear() }

    private fun update(conversationId: String, transform: (ConversationAlertSettings) -> ConversationAlertSettings) =
        launch {
            val current = centrePreferences.conversationSettings(conversationId).first()
            centrePreferences.saveConversationSettings(conversationId, transform(current))
        }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { runCatching { block() } }
    }
}
