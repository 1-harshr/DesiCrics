package com.harsh.desicrics.ui.text

import androidx.compose.runtime.Composable
import com.harsh.desicrics.model.MatchEvent
import com.harsh.desicrics.resources.*
import com.harsh.desicrics.scoring.MatchState
import com.harsh.desicrics.scoring.Retirement
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What Undo takes back, for its confirmation: the ball ("0.3 · Dev to Rohan, FOUR"), or the event recorded
 * after it ("Strikers declared at 98/4", "Rohan retired hurt", "Bowler change to Amit", "Batters swapped ends").
 * [nextSeq] is the sequence number the next ball or event would get, so the last one is just before it.
 */
@Composable
fun undoText(state: MatchState, events: List<MatchEvent>, nextSeq: Int): String {
    val last = nextSeq - 1
    state.innings.flatMap { it.overs }.flatMap { it.balls }.lastOrNull { it.delivery.seq == last }?.let {
        return stringResource(Res.string.common_joined, it.ballNumber, commentaryText(it))
    }
    return events.lastOrNull { it.seq == last }?.let { eventText(state, it) } ?: stringResource(Res.string.undo_event)
}

@Composable
private fun eventText(state: MatchState, event: MatchEvent): String? {
    val innings = state.innings.firstOrNull { it.number == event.innings } ?: return null
    fun name(id: String?) = (innings.battingTeam.players + innings.bowlingTeam.players).firstOrNull { it.id == id }?.name
    return when (event) {
        is MatchEvent.Retire -> {
            val card = innings.batters.firstOrNull { it.player.id == event.playerId }
            val player = card?.player?.name ?: name(event.playerId) ?: return null
            // Hurt or not out is the engine's call, by the batter's score.
            val text = when {
                event.out -> Res.string.undo_retired_out
                card?.retired == Retirement.NOT_OUT -> Res.string.undo_retired_not_out
                else -> Res.string.undo_retired_hurt
            }
            stringResource(text, player)
        }
        is MatchEvent.Declare ->
            stringResource(Res.string.undo_declared, innings.battingTeam.name, "${innings.runs}/${innings.wickets}")
        is MatchEvent.ReplaceBowler ->
            name(event.bowlerId)?.let { stringResource(Res.string.undo_bowler_change_to, it) } ?: stringResource(Res.string.undo_bowler_change)
        is MatchEvent.SwapEnds -> stringResource(Res.string.undo_swap_ends)
        is MatchEvent.Penalty -> {
            val team = if (event.toBattingSide) innings.battingTeam else innings.bowlingTeam
            pluralStringResource(Res.plurals.undo_penalty, event.runs, event.runs, team.name)
        }
        is MatchEvent.ReviseTarget ->
            if (event.target == null) pluralStringResource(Res.plurals.undo_revised_overs, event.overs, event.overs)
            else pluralStringResource(Res.plurals.undo_revised_target, event.overs, event.overs, event.target!!)
        is MatchEvent.EndMatch ->
            state.result?.let { stringResource(Res.string.undo_end_match, resultText(state.match, it)) }
    }
}
