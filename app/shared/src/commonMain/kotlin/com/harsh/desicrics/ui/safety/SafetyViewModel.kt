package com.harsh.desicrics.ui.safety

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.harsh.desicrics.api.ReportReason
import com.harsh.desicrics.api.ReportTarget
import com.harsh.desicrics.data.SafetyRepository
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.ui.teams.attempt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SafetyUiState(
    val saving: Boolean = false,
    val failed: Boolean = false,
    val reported: Boolean = false,
    /** Blocked from the open sheet, so the screen behind can load again without them. */
    val justBlocked: Boolean = false,
    /** Null until loaded. */
    val blocked: List<PlayerSummary>? = null,
)

/** Behind the report sheet and the list of blocked players. */
class SafetyViewModel(private val repository: SafetyRepository) : ViewModel() {
    private val _state = MutableStateFlow(SafetyUiState())
    val state: StateFlow<SafetyUiState> = _state

    /** Each sheet starts clean, not with the outcome of the last one. */
    fun reset() = _state.update { it.copy(failed = false, reported = false, justBlocked = false) }

    fun report(target: ReportTarget, targetId: String, reason: ReportReason, note: String) =
        act({ repository.report(target, targetId, reason, note) }) { it.copy(reported = true) }

    fun block(profileId: String) = act({ repository.setBlocked(profileId, true) }) { it.copy(justBlocked = true) }

    fun unblock(profileId: String) = act({ repository.setBlocked(profileId, false) }) { state ->
        state.copy(blocked = state.blocked?.filter { it.profileId != profileId })
    }

    fun loadBlocked() {
        _state.update { it.copy(failed = false) }
        viewModelScope.launch {
            attempt { repository.blocked() }.fold(
                onSuccess = { list -> _state.update { it.copy(blocked = list) } },
                onFailure = { _state.update { it.copy(failed = true) } },
            )
        }
    }

    private fun act(call: suspend () -> Unit, done: (SafetyUiState) -> SafetyUiState) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, failed = false) }
        viewModelScope.launch {
            val ok = attempt { call() }.isSuccess
            _state.update { state -> state.copy(saving = false, failed = !ok).let { if (ok) done(it) else it } }
        }
    }
}
