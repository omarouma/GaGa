package app.gagachat.feature.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gagachat.core.common.network.NetworkMonitor
import app.gagachat.core.common.result.AppResult
import app.gagachat.core.data.repository.GroupRepository
import app.gagachat.core.model.Group
import app.gagachat.core.ui.state.ScreenState
import app.gagachat.core.ui.util.toScreenStateError
import app.gagachat.core.ui.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** State for the join-by-invite dialog. */
data class JoinInviteState(
    val isBusy: Boolean = false,
    val error: String? = null,
)

/** Lists the groups the current user belongs to (Master Spec §C). */
@HiltViewModel
class GroupsViewModel @Inject constructor(
    private val groupRepository: GroupRepository,
    private val networkMonitor: NetworkMonitor,
) : ViewModel() {

    private val _state = MutableStateFlow<ScreenState<List<Group>>>(ScreenState.Initial)
    val state: StateFlow<ScreenState<List<Group>>> = _state.asStateFlow()

    private val _join = MutableStateFlow(JoinInviteState())
    val join: StateFlow<JoinInviteState> = _join.asStateFlow()

    private var loaded = false

    init {
        viewModelScope.launch {
            groupRepository.groups.collect { groups ->
                _state.value = when {
                    groups.isNotEmpty() -> ScreenState.Content(groups)
                    loaded -> ScreenState.Empty
                    else -> _state.value
                }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            if (!loaded) _state.value = ScreenState.Loading
            when (val result = groupRepository.refresh()) {
                is AppResult.Success -> loaded = true
                is AppResult.Failure -> if (!loaded) {
                    _state.value = result.error.toScreenStateError(networkMonitor.isCurrentlyOnline())
                }
                AppResult.Loading -> Unit
            }
        }
    }

    /**
     * Redeems an invite code. On success the new group is already in the local
     * cache (the repository refreshes it), so [onJoined] can navigate straight to
     * the group's chat without waiting for another round trip.
     */
    fun joinByInvite(code: String, onJoined: (String) -> Unit) {
        val trimmed = code.trim().uppercase()
        if (trimmed.isBlank()) {
            _join.value = JoinInviteState(error = "Enter an invite code")
            return
        }
        viewModelScope.launch {
            _join.value = JoinInviteState(isBusy = true)
            when (val result = groupRepository.joinByInvite(trimmed)) {
                is AppResult.Success -> {
                    _join.value = JoinInviteState()
                    loaded = true
                    refresh()
                    onJoined(result.data)
                }
                is AppResult.Failure ->
                    _join.value = JoinInviteState(error = result.error.toUserMessage())
                AppResult.Loading -> Unit
            }
        }
    }

    /** Clears a stale join error when the dialog is dismissed or reopened. */
    fun clearJoinError() {
        if (_join.value.error != null && !_join.value.isBusy) _join.value = JoinInviteState()
    }
}
