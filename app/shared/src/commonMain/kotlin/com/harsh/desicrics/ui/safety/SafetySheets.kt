package com.harsh.desicrics.ui.safety

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harsh.desicrics.api.ReportReason
import com.harsh.desicrics.api.ReportRequest
import com.harsh.desicrics.api.ReportTarget
import com.harsh.desicrics.designsystem.component.ChoiceChips
import com.harsh.desicrics.designsystem.component.DesiSheet
import com.harsh.desicrics.designsystem.component.DesiTextField
import com.harsh.desicrics.designsystem.component.DestructiveButton
import com.harsh.desicrics.designsystem.component.EmptyState
import com.harsh.desicrics.designsystem.component.ErrorBanner
import com.harsh.desicrics.designsystem.component.ListCard
import com.harsh.desicrics.designsystem.component.ListRow
import com.harsh.desicrics.designsystem.component.PrimaryButton
import com.harsh.desicrics.designsystem.icon.DesiIcons
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.resources.*
import com.harsh.desicrics.ui.components.PhotoAvatar
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Something to report, and who to offer to block with it: null for a team, which nobody in particular is behind. */
data class ReportSubject(val target: ReportTarget, val id: String, val name: String, val blockId: String? = null)

/** Report [subject], block whoever is behind it, or both. [onBlocked] runs once they're blocked, to load the screen again. */
@Composable
fun ReportSheet(subject: ReportSubject, onDismiss: () -> Unit, onBlocked: () -> Unit = {}, viewModel: SafetyViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(subject) { viewModel.reset() }
    LaunchedEffect(state.justBlocked) { if (state.justBlocked) onBlocked() }
    val close = {
        viewModel.reset()
        onDismiss()
    }
    DesiSheet(stringResource(Res.string.report_title, subject.name), close, stringResource(Res.string.report_hint)) {
        ReportForm(
            state = state,
            canBlock = subject.blockId != null,
            onReport = { reason, note -> viewModel.report(subject.target, subject.id, reason, note) },
            onBlock = { subject.blockId?.let(viewModel::block) },
            onDone = close,
        )
    }
}

@Composable
private fun ReportForm(state: SafetyUiState, canBlock: Boolean, onReport: (ReportReason, String) -> Unit, onBlock: () -> Unit, onDone: () -> Unit) {
    var reason by rememberSaveable { mutableStateOf(ReportReason.ABUSE) }
    var note by rememberSaveable { mutableStateOf("") }
    if (state.reported) {
        Text(stringResource(Res.string.report_sent), style = DesiTheme.type.body, color = DesiTheme.colors.brand)
    } else {
        ChoiceChips(ReportReason.entries, selected = reason, label = { stringResource(it.label) }, onSelect = { reason = it })
        DesiTextField(
            value = note,
            onValueChange = { note = it.take(ReportRequest.MAX_NOTE) },
            label = stringResource(Res.string.report_note),
            singleLine = false,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        PrimaryButton(stringResource(Res.string.report_send), onClick = { onReport(reason, note) }, loading = state.saving, modifier = Modifier.fillMaxWidth())
    }
    if (state.failed) ErrorBanner(stringResource(Res.string.teams_action_failed))
    if (canBlock) {
        if (state.justBlocked) {
            Text(stringResource(Res.string.block_done), style = DesiTheme.type.body, color = DesiTheme.colors.brand)
        } else {
            Text(stringResource(Res.string.block_hint), style = DesiTheme.type.caption, color = DesiTheme.colors.muted)
            DestructiveButton(stringResource(Res.string.block_action), onClick = onBlock, enabled = !state.saving, modifier = Modifier.fillMaxWidth())
        }
    }
    if (state.reported || state.justBlocked) PrimaryButton(stringResource(Res.string.rules_done), onClick = onDone, modifier = Modifier.fillMaxWidth())
}

/** Everyone the user blocked, to unblock them. */
@Composable
fun BlockedPlayersSheet(onDismiss: () -> Unit, viewModel: SafetyViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadBlocked() }
    DesiSheet(stringResource(Res.string.blocked_title), onDismiss, stringResource(Res.string.block_hint)) {
        val blocked = state.blocked
        if (state.failed) ErrorBanner(stringResource(Res.string.teams_action_failed))
        if (blocked?.isEmpty() == true) EmptyState(DesiIcons.Shield, stringResource(Res.string.blocked_empty))
        if (!blocked.isNullOrEmpty()) ListCard {
            blocked.forEachIndexed { index, player ->
                ListRow(
                    title = player.name,
                    subtitle = player.city.ifBlank { null },
                    leading = { PhotoAvatar(player.name, player.photoUrl, size = 40) },
                    trailing = {
                        TextButton(onClick = { viewModel.unblock(player.profileId) }, enabled = !state.saving) {
                            Text(stringResource(Res.string.unblock_action), style = DesiTheme.type.button, color = DesiTheme.colors.brand)
                        }
                    },
                    divider = index > 0,
                )
            }
        }
    }
}

private val ReportReason.label: StringResource
    get() = when (this) {
        ReportReason.ABUSE -> Res.string.report_reason_abuse
        ReportReason.SPAM -> Res.string.report_reason_spam
        ReportReason.FAKE -> Res.string.report_reason_fake
        ReportReason.PHOTO -> Res.string.report_reason_photo
        ReportReason.OTHER -> Res.string.report_reason_other
    }

@Preview
@Composable
private fun ReportFormPreview() = DesiTheme(darkTheme = false) {
    androidx.compose.foundation.layout.Column { ReportForm(SafetyUiState(), canBlock = true, { _, _ -> }, {}, {}) }
}

@Preview
@Composable
private fun ReportSentDarkPreview() = DesiTheme(darkTheme = true) {
    androidx.compose.foundation.layout.Column { ReportForm(SafetyUiState(reported = true), canBlock = true, { _, _ -> }, {}, {}) }
}
