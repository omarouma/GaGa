package app.gagachat.feature.chat.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gagachat.core.model.TranslateResult
import app.gagachat.core.network.rest.TranslateApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * GaGa Language Bridge (Signature Features 2.4).
 *
 * Backs the per-message "Translate" action. The original message is never
 * modified; the translated text is shown alongside it. Every request goes
 * through the authenticated `translate-message` Edge Function, so the provider
 * credentials stay server-side.
 */
data class TranslateUiState(
    val target: String = "en",
    val source: String = "auto",
    val loading: Boolean = false,
    val result: TranslateResult? = null,
    val error: String? = null,
)

@HiltViewModel
class TranslateViewModel @Inject constructor(
    private val translateApi: TranslateApi,
) : ViewModel() {

    private val _state = MutableStateFlow(TranslateUiState())
    val state: StateFlow<TranslateUiState> = _state.asStateFlow()
    private var activeJob: Job? = null
    private var requestSequence: Long = 0L

    fun setTarget(code: String) {
        if (code == _state.value.target) return
        activeJob?.cancel()
        requestSequence += 1
        _state.value = _state.value.copy(target = code, loading = false, result = null, error = null)
    }

    fun translate(text: String) {
        val snapshot = _state.value
        val body = text.trim()
        if (body.isEmpty()) {
            _state.value = snapshot.copy(error = "Nothing to translate")
            return
        }
        // Keep the client limit aligned with the Edge Function's 5,000-character cap.
        if (body.length > 5_000) {
            _state.value = snapshot.copy(error = "This text is too long. Translate up to 5,000 characters at a time.")
            return
        }
        if (snapshot.loading) return
        activeJob?.cancel()
        val requestId = ++requestSequence
        _state.value = snapshot.copy(loading = true, error = null, result = null)
        activeJob = viewModelScope.launch {
            try {
                val result = withTimeout(25_000L) {
                    translateApi.translate(body, snapshot.target, snapshot.source)
                }
                if (requestId == requestSequence) {
                    _state.value = _state.value.copy(loading = false, result = result, error = null)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                if (requestId == requestSequence) {
                    _state.value = _state.value.copy(
                        loading = false,
                        error = if (throwable is TimeoutCancellationException) {
                            "Translation timed out. Please try again."
                        } else {
                            friendly(throwable)
                        },
                    )
                }
            }
        }
    }

    fun reset() {
        activeJob?.cancel()
        activeJob = null
        requestSequence += 1
        _state.value = TranslateUiState()
    }

    private fun friendly(throwable: Throwable): String = when {
        throwable.message?.contains("not_configured", ignoreCase = true) == true ->
            "Translation is not enabled on this server yet."
        throwable.message?.contains("unauthorized", ignoreCase = true) == true ->
            "Please sign in again to translate."
        throwable.message?.contains("timeout", ignoreCase = true) == true ->
            "Translation timed out. Please try again."
        throwable.message?.contains("text_too_long", ignoreCase = true) == true ->
            "This text is too long. Translate up to 5,000 characters at a time."
        else -> "Couldn't translate right now. Please try again."
    }
}
