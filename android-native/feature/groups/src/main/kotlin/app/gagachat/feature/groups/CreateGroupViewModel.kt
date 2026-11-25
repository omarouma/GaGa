package app.gagachat.feature.groups

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gagachat.core.common.di.DispatcherProvider
import app.gagachat.core.common.result.AppResult
import app.gagachat.core.data.repository.AuthRepository
import app.gagachat.core.data.repository.FriendsRepository
import app.gagachat.core.data.repository.GroupRepository
import app.gagachat.core.model.CircleType
import app.gagachat.core.model.Friend
import app.gagachat.core.model.GroupPrivacy
import app.gagachat.core.model.GroupSettings
import app.gagachat.core.network.storage.SupabaseStorageApi
import app.gagachat.core.ui.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class CreateGroupUiState(
    val step: Int = 0,
    val name: String = "",
    val description: String = "",
    val avatar: String? = null,
    val circleType: CircleType = CircleType.GENERAL,
    val privacy: GroupPrivacy = GroupPrivacy.PRIVATE,
    val welcomeMessage: String = "",
    val rules: String = "",
    val friends: List<Friend> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val isCreating: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val error: String? = null,
) {
    val canContinueFromDetails: Boolean get() = name.isNotBlank()
}

/**
 * Create-group wizard (Group Spec §2): Details → Members → Review.
 *
 * Identity is created through the existing atomic `gaga_group_create` RPC; the
 * optional photo and the initial privacy / welcome / rules are then written
 * through the same repositories the group hub uses, so a freshly created group
 * opens with a fully persisted configuration.
 */
@HiltViewModel
class CreateGroupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val groupRepository: GroupRepository,
    private val friendsRepository: FriendsRepository,
    private val authRepository: AuthRepository,
    private val storageApi: SupabaseStorageApi,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {

    private val _state = MutableStateFlow(CreateGroupUiState())
    val state: StateFlow<CreateGroupUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { friendsRepository.refresh() }
        viewModelScope.launch {
            friendsRepository.friends.collect { friends ->
                _state.update { it.copy(friends = friends) }
            }
        }
    }

    fun onNameChange(value: String) = _state.update { it.copy(name = value, error = null) }
    fun onDescriptionChange(value: String) = _state.update { it.copy(description = value, error = null) }
    fun onCircleTypeChange(value: CircleType) = _state.update { it.copy(circleType = value, error = null) }
    fun onPrivacyChange(value: GroupPrivacy) = _state.update { it.copy(privacy = value, error = null) }
    fun onWelcomeChange(value: String) = _state.update { it.copy(welcomeMessage = value) }
    fun onRulesChange(value: String) = _state.update { it.copy(rules = value) }

    fun toggleMember(userId: String) = _state.update {
        val next = if (it.selectedIds.contains(userId)) it.selectedIds - userId else it.selectedIds + userId
        it.copy(selectedIds = next)
    }

    fun next() = _state.update { it.copy(step = (it.step + 1).coerceAtMost(2), error = null) }

    fun back(): Boolean {
        val step = _state.value.step
        if (step == 0) return false
        _state.update { it.copy(step = step - 1, error = null) }
        return true
    }

    /** Uploads the picked photo under the caller's folder in the avatars bucket. */
    fun uploadAvatar(uri: Uri, onUploaded: (String) -> Unit) {
        val uid = authRepository.sessionFlow.value?.userId.orEmpty()
        if (uid.isBlank()) {
            _state.update { it.copy(error = "Your session has expired. Please sign in again.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isUploadingAvatar = true, error = null) }
            val url = withContext(dispatchers.io) {
                runCatching {
                    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val extension = when {
                        mime.contains("png") -> "png"
                        mime.contains("webp") -> "webp"
                        mime.contains("gif") -> "gif"
                        else -> "jpg"
                    }
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read the selected image")
                    storageApi.uploadToBucket(
                        bucket = "avatars",
                        objectPath = "$uid/group-new-${System.currentTimeMillis()}.$extension",
                        bytes = bytes,
                        mime = mime,
                    )
                }.getOrNull()
            }
            _state.update {
                it.copy(
                    isUploadingAvatar = false,
                    avatar = url ?: it.avatar,
                    error = if (url == null) "Could not upload photo. Please try again." else null,
                )
            }
            if (url != null) onUploaded(url)
        }
    }

    fun create(onCreated: (String) -> Unit) {
        val snapshot = _state.value
        if (snapshot.name.isBlank()) {
            _state.update { it.copy(step = 0, error = "Please enter a group name") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isCreating = true, error = null) }
            when (
                val result = groupRepository.createGroup(
                    name = snapshot.name,
                    description = snapshot.description.ifBlank { null },
                    memberIds = snapshot.selectedIds.toList(),
                    circleType = snapshot.circleType,
                )
            ) {
                is AppResult.Success -> {
                    val groupId = result.data.id
                    // Best-effort follow-ups: the group already exists, so a
                    // failure here must not block opening the conversation.
                    snapshot.avatar?.let { avatar ->
                        groupRepository.updateGroup(groupId, null, null, avatar, null)
                    }
                    groupRepository.updateGroupSettings(
                        groupId,
                        GroupSettings(
                            groupId = groupId,
                            privacy = snapshot.privacy,
                            welcomeMessage = snapshot.welcomeMessage.trim().takeIf { it.isNotBlank() },
                            rules = snapshot.rules.trim().takeIf { it.isNotBlank() },
                        ),
                    )
                    _state.update { it.copy(isCreating = false) }
                    onCreated(groupId)
                }
                is AppResult.Failure -> _state.update {
                    it.copy(isCreating = false, error = result.error.toUserMessage())
                }
                AppResult.Loading -> Unit
            }
        }
    }
}
