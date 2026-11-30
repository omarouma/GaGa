package app.gagachat.core.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.gagachat.core.model.ContentPreview
import app.gagachat.core.model.ConversationAlertSettings
import app.gagachat.core.model.FocusSchedule
import app.gagachat.core.model.NotificationPriority
import app.gagachat.core.network.session.SessionStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.notificationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "gaga_notifications",
)

/** Serializable mirror of [ConversationAlertSettings] for DataStore persistence. */
@Serializable
private data class StoredConversationSettings(
    val muteUntilEpochMs: Long? = null,
    val mentionsOnly: Boolean = false,
    val adminOnly: Boolean = false,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val priority: String? = null,
    val allowDuringDnd: Boolean = false,
    val preview: String? = null,
    val customSoundUri: String? = null,
    val vibrationPattern: List<Long>? = null,
) {
    fun toModel() = ConversationAlertSettings(
        muteUntilEpochMs = muteUntilEpochMs,
        mentionsOnly = mentionsOnly,
        adminOnly = adminOnly,
        soundEnabled = soundEnabled,
        vibrationEnabled = vibrationEnabled,
        priority = priority?.let { name -> NotificationPriority.entries.firstOrNull { it.name == name } },
        allowDuringDnd = allowDuringDnd,
        preview = preview?.let { name -> ContentPreview.entries.firstOrNull { it.name == name } },
        customSoundUri = customSoundUri,
        vibrationPattern = vibrationPattern,
    )

    companion object {
        fun fromModel(s: ConversationAlertSettings) = StoredConversationSettings(
            muteUntilEpochMs = s.muteUntilEpochMs,
            mentionsOnly = s.mentionsOnly,
            adminOnly = s.adminOnly,
            soundEnabled = s.soundEnabled,
            vibrationEnabled = s.vibrationEnabled,
            priority = s.priority?.name,
            allowDuringDnd = s.allowDuringDnd,
            preview = s.preview?.name,
            customSoundUri = s.customSoundUri,
            vibrationPattern = s.vibrationPattern,
        )
    }
}

/**
 * Persists the Notification Centre's per-conversation overrides and the GaGa
 * focus schedule.
 *
 * Per-conversation settings are keyed by **owner + conversation** so that
 * switching accounts on a shared device never leaks one user's mute/ringtone
 * choices to another. Everything is device-local; nothing here is uploaded.
 */
@Singleton
class NotificationCentrePreferences @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessionStore: SessionStore,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // ---- Focus schedule ------------------------------------------------------

    private val focusEnabledKey = booleanPreferencesKey("focus_enabled")
    private val focusStartKey = intPreferencesKey("focus_start_minute")
    private val focusEndKey = intPreferencesKey("focus_end_minute")
    private val focusDaysKey = intPreferencesKey("focus_days_mask")
    private val focusAllowCallsKey = booleanPreferencesKey("focus_allow_calls")
    private val focusAllowPriorityKey = booleanPreferencesKey("focus_allow_priority")
    private val focusAllowMentionsKey = booleanPreferencesKey("focus_allow_mentions")

    val focusSchedule: Flow<FocusSchedule> = context.notificationDataStore.data.map { p ->
        FocusSchedule(
            enabled = p[focusEnabledKey] ?: false,
            startMinute = p[focusStartKey] ?: (22 * 60),
            endMinute = p[focusEndKey] ?: (7 * 60),
            daysMask = p[focusDaysKey] ?: 0b111_1111,
            allowCalls = p[focusAllowCallsKey] ?: true,
            allowPriorityContacts = p[focusAllowPriorityKey] ?: true,
            allowMentions = p[focusAllowMentionsKey] ?: true,
        )
    }

    suspend fun setFocusEnabled(value: Boolean) =
        context.notificationDataStore.edit { it[focusEnabledKey] = value }

    suspend fun setFocusWindow(startMinute: Int, endMinute: Int) =
        context.notificationDataStore.edit {
            it[focusStartKey] = startMinute.coerceIn(0, 24 * 60 - 1)
            it[focusEndKey] = endMinute.coerceIn(0, 24 * 60 - 1)
        }

    suspend fun setFocusDays(mask: Int) =
        context.notificationDataStore.edit { it[focusDaysKey] = mask and 0b111_1111 }

    suspend fun setFocusAllowCalls(value: Boolean) =
        context.notificationDataStore.edit { it[focusAllowCallsKey] = value }

    suspend fun setFocusAllowPriorityContacts(value: Boolean) =
        context.notificationDataStore.edit { it[focusAllowPriorityKey] = value }

    suspend fun setFocusAllowMentions(value: Boolean) =
        context.notificationDataStore.edit { it[focusAllowMentionsKey] = value }

    // ---- Privacy -------------------------------------------------------------

    private val requireUnlockKey = booleanPreferencesKey("privacy_require_unlock")
    private val contentExpiryKey = intPreferencesKey("privacy_content_expiry_minutes")

    /**
     * When true (the default) sensitive notifications never show their content
     * until the device has been unlocked with the user's PIN / pattern /
     * biometrics. The lock screen only shows the sender.
     */
    val requireUnlockForSensitive: Flow<Boolean> = context.notificationDataStore.data
        .map { it[requireUnlockKey] ?: true }

    suspend fun setRequireUnlockForSensitive(value: Boolean) =
        context.notificationDataStore.edit { it[requireUnlockKey] = value }

    /**
     * Minutes after which a posted notification is removed from the shade
     * ("notification content expiration"). 0 = keep until dismissed.
     */
    val contentExpiryMinutes: Flow<Int> = context.notificationDataStore.data
        .map { (it[contentExpiryKey] ?: 0).coerceIn(0, 24 * 60) }

    suspend fun setContentExpiryMinutes(minutes: Int) =
        context.notificationDataStore.edit { it[contentExpiryKey] = minutes.coerceIn(0, 24 * 60) }

    // ---- Per-conversation overrides -----------------------------------------

    private fun conversationKey(userId: String, conversationId: String) =
        stringPreferencesKey("notif_conv_${userId}_$conversationId")

    fun conversationSettings(conversationId: String): Flow<ConversationAlertSettings> =
        context.notificationDataStore.data.map { p ->
            val userId = sessionStore.userId().orEmpty()
            val raw = if (userId.isBlank() || conversationId.isBlank()) null
            else p[conversationKey(userId, conversationId)]
            raw?.let { runCatching { json.decodeFromString<StoredConversationSettings>(it).toModel() }.getOrNull() }
                ?: ConversationAlertSettings()
        }

    suspend fun saveConversationSettings(conversationId: String, settings: ConversationAlertSettings) {
        val userId = sessionStore.userId() ?: return
        if (conversationId.isBlank()) return
        val encoded = json.encodeToString(StoredConversationSettings.fromModel(settings))
        context.notificationDataStore.edit { it[conversationKey(userId, conversationId)] = encoded }
    }

    /** Removes every override for a conversation, restoring global defaults. */
    suspend fun resetConversationSettings(conversationId: String) {
        val userId = sessionStore.userId() ?: return
        context.notificationDataStore.edit { it.remove(conversationKey(userId, conversationId)) }
    }

    /** Mutes a conversation for [durationMs]; `Long.MAX_VALUE` means forever. */
    suspend fun muteConversation(conversationId: String, durationMs: Long) {
        val current = conversationSettingsSnapshot(conversationId)
        val until = if (durationMs == Long.MAX_VALUE) Long.MAX_VALUE
        else System.currentTimeMillis() + durationMs
        saveConversationSettings(conversationId, current.copy(muteUntilEpochMs = until))
    }

    suspend fun unmuteConversation(conversationId: String) {
        val current = conversationSettingsSnapshot(conversationId)
        saveConversationSettings(conversationId, current.copy(muteUntilEpochMs = null))
    }

    /** Sets (or clears, with null) the custom ringtone / message tone URI. */
    suspend fun setCustomSound(conversationId: String, uri: String?) {
        val current = conversationSettingsSnapshot(conversationId)
        saveConversationSettings(conversationId, current.copy(customSoundUri = uri))
    }

    private suspend fun conversationSettingsSnapshot(conversationId: String): ConversationAlertSettings {
        val userId = sessionStore.userId() ?: return ConversationAlertSettings()
        val prefs = context.notificationDataStore.data.first()
        val raw = prefs[conversationKey(userId, conversationId)] ?: return ConversationAlertSettings()
        return runCatching { json.decodeFromString<StoredConversationSettings>(raw).toModel() }
            .getOrDefault(ConversationAlertSettings())
    }
}
