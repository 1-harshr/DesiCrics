package com.harsh.desicrics.ui.tournament

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.harsh.desicrics.designsystem.component.DesiSheet
import com.harsh.desicrics.designsystem.component.DestructiveButton
import com.harsh.desicrics.designsystem.component.ErrorBanner
import com.harsh.desicrics.designsystem.component.GhostButton
import com.harsh.desicrics.designsystem.component.PrimaryButton
import com.harsh.desicrics.designsystem.icon.DesiIcons
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.model.AuctionStatus
import com.harsh.desicrics.model.TournamentPlayer
import com.harsh.desicrics.model.TournamentTeam
import com.harsh.desicrics.resources.*
import org.jetbrains.compose.resources.stringResource

/** Tournament actions that are hard to take back, each asked about in a sheet before it happens. */
internal sealed interface TournamentConfirm {
    /** Organisers: fixes the teams, makes the fixtures and ends the chance of an auction. */
    data object Start : TournamentConfirm
    /** Takes a player out of a team's squad. */
    data class RemovePlayer(val entry: TournamentPlayer) : TournamentConfirm
    /** Organisers take a confirmed team out before the start. */
    data class RemoveTeam(val team: TournamentTeam) : TournamentConfirm
    /** A team's admin takes their own team out before the start. */
    data class WithdrawTeam(val team: TournamentTeam) : TournamentConfirm
    /** The caller leaves the tournament as a player. */
    data object Leave : TournamentConfirm
}

/**
 * Says what [confirm] will do, with the action and Cancel. [onConfirm] runs the action; the sheet stays
 * up until the screen closes it, so a refusal shows here.
 */
@Composable
internal fun TournamentConfirmSheet(
    confirm: TournamentConfirm,
    state: TournamentUiState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val t = state.details?.tournament
    val (title, body) = when (confirm) {
        TournamentConfirm.Start -> stringResource(Res.string.tournament_start_confirm_title) to listOfNotNull(
            stringResource(Res.string.tournament_start_confirm_body),
            // Once started there's no setting one up; one already set up stays.
            stringResource(Res.string.tournament_start_confirm_no_auction).takeIf { state.auction == null },
        ).joinToString(" ")
        is TournamentConfirm.RemovePlayer -> {
            val team = confirm.entry.teamId?.let { id -> t?.teams?.firstOrNull { it.teamId == id }?.name }.orEmpty()
            stringResource(Res.string.entry_remove_confirm_title, confirm.entry.player.name) to stringResource(
                if (t?.started == true) Res.string.entry_remove_confirm_started else Res.string.entry_remove_confirm_body,
                team,
            )
        }
        is TournamentConfirm.RemoveTeam ->
            stringResource(Res.string.entry_remove_team_confirm_title, confirm.team.name) to stringResource(Res.string.entry_remove_team_confirm_body)
        is TournamentConfirm.WithdrawTeam ->
            stringResource(Res.string.entry_withdraw_confirm_title, confirm.team.name) to stringResource(Res.string.entry_withdraw_confirm_body)
        TournamentConfirm.Leave -> stringResource(Res.string.entry_leave_confirm_title) to stringResource(Res.string.entry_leave_confirm_body)
    }
    DesiSheet(title, onDismiss) {
        Text(body, style = DesiTheme.type.body, color = DesiTheme.colors.ink)
        val auction = state.auction?.state?.status
        if (confirm == TournamentConfirm.Start && auction != null && auction != AuctionStatus.FINISHED) {
            ErrorBanner(stringResource(Res.string.tournament_start_confirm_auction_unfinished), warning = true, icon = DesiIcons.Auction)
        }
        // Only a failure of this sheet's own action, not one already on the screen behind it.
        var tapped by remember { mutableStateOf(false) }
        if (tapped && state.actionFailed) ErrorBanner(stringResource(Res.string.tournament_action_failed))
        val confirmNow = { tapped = true; onConfirm() }
        when (confirm) {
            TournamentConfirm.Start -> PrimaryButton(
                stringResource(Res.string.tournament_start),
                onClick = confirmNow,
                loading = tapped && state.saving,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = DesiIcons.Play,
            )
            else -> DestructiveButton(
                stringResource(
                    when (confirm) {
                        is TournamentConfirm.WithdrawTeam -> Res.string.entry_withdraw
                        TournamentConfirm.Leave -> Res.string.entry_leave
                        else -> Res.string.tournament_remove
                    },
                ),
                onClick = confirmNow,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.saving,
                loading = tapped && state.saving,
            )
        }
        GhostButton(stringResource(Res.string.common_cancel), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
}
