package com.harsh.desicrics.simple

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harsh.desicrics.designsystem.component.BrandStatusBar
import com.harsh.desicrics.designsystem.component.ChoiceChips
import com.harsh.desicrics.designsystem.component.DesiSheet
import com.harsh.desicrics.designsystem.component.ErrorBanner
import com.harsh.desicrics.designsystem.component.ErrorState
import com.harsh.desicrics.designsystem.component.FullScreenLoading
import com.harsh.desicrics.designsystem.component.GhostButton
import com.harsh.desicrics.designsystem.component.ListCard
import com.harsh.desicrics.designsystem.component.ListRow
import com.harsh.desicrics.designsystem.component.OverStrip
import com.harsh.desicrics.designsystem.component.PadKey
import com.harsh.desicrics.designsystem.component.PadKeyStyle
import com.harsh.desicrics.designsystem.component.PrimaryButton
import com.harsh.desicrics.designsystem.component.RunPad
import com.harsh.desicrics.designsystem.component.SegmentedControl
import com.harsh.desicrics.designsystem.component.TonalButton
import com.harsh.desicrics.designsystem.icon.DesiIcons
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.DismissalKind
import com.harsh.desicrics.model.ExtraType
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchRules
import com.harsh.desicrics.model.Player
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.resources.Res
import com.harsh.desicrics.resources.share_result_action
import com.harsh.desicrics.resources.simple_share_result_text
import com.harsh.desicrics.resources.simple_done
import com.harsh.desicrics.resources.match_must_retire
import com.harsh.desicrics.resources.scoring_retire_not_out_hint
import com.harsh.desicrics.resources.scoring_retire_not_out
import com.harsh.desicrics.resources.scoring_over_limit_reached
import com.harsh.desicrics.resources.scoring_bowled_last_over
import com.harsh.desicrics.resources.simple_change_batter_hint
import com.harsh.desicrics.resources.simple_change_batter
import com.harsh.desicrics.resources.scoring_swap_ends_hint
import com.harsh.desicrics.resources.scoring_swap_ends
import com.harsh.desicrics.resources.scoring_change_bowler
import com.harsh.desicrics.resources.common_back
import com.harsh.desicrics.resources.common_cancel
import com.harsh.desicrics.resources.common_joined
import com.harsh.desicrics.resources.error_connection_body
import com.harsh.desicrics.resources.error_match_missing_title
import com.harsh.desicrics.resources.error_match_title
import com.harsh.desicrics.resources.match_dismiss
import com.harsh.desicrics.resources.match_first_innings_score
import com.harsh.desicrics.resources.match_innings_first
import com.harsh.desicrics.resources.match_innings_label
import com.harsh.desicrics.resources.match_innings_second
import com.harsh.desicrics.resources.match_need
import com.harsh.desicrics.resources.match_not_found
import com.harsh.desicrics.resources.match_not_your_match
import com.harsh.desicrics.resources.match_overs_of
import com.harsh.desicrics.resources.match_pick_players_first
import com.harsh.desicrics.resources.match_title
import com.harsh.desicrics.resources.match_undo_last_ball
import com.harsh.desicrics.resources.score_saving
import com.harsh.desicrics.resources.scoring_error_save_failed
import com.harsh.desicrics.resources.scoring_error_next_round_started
import com.harsh.desicrics.resources.scoring_key_no_ball
import com.harsh.desicrics.resources.scoring_key_out
import com.harsh.desicrics.resources.scoring_key_undo
import com.harsh.desicrics.resources.scoring_key_wide
import com.harsh.desicrics.resources.match_load_failed
import com.harsh.desicrics.resources.scoring_pick_bowler
import com.harsh.desicrics.resources.scoring_pick_non_striker
import com.harsh.desicrics.resources.scoring_pick_striker
import com.harsh.desicrics.resources.scoring_rule_warning_record
import com.harsh.desicrics.resources.scoring_rule_warning_title
import com.harsh.desicrics.resources.scoring_wicket_ball
import com.harsh.desicrics.resources.scoring_wicket_ball_legal
import com.harsh.desicrics.resources.scoring_wicket_ball_no_ball
import com.harsh.desicrics.resources.scoring_wicket_ball_wide
import com.harsh.desicrics.resources.scoring_wicket_confirm
import com.harsh.desicrics.resources.scoring_wicket_how
import com.harsh.desicrics.resources.scoring_wicket_runs
import com.harsh.desicrics.resources.scoring_wicket_title
import com.harsh.desicrics.resources.scoring_wicket_who
import com.harsh.desicrics.resources.simple_batter_figures
import com.harsh.desicrics.resources.simple_batting
import com.harsh.desicrics.resources.simple_bowler_figures
import com.harsh.desicrics.resources.simple_bowling
import com.harsh.desicrics.resources.simple_pick
import com.harsh.desicrics.resources.simple_on_strike_description
import com.harsh.desicrics.resources.simple_on_strike_name
import com.harsh.desicrics.resources.scoring_key_wide_description
import com.harsh.desicrics.resources.scoring_key_no_ball_description
import com.harsh.desicrics.resources.scoring_key_out_description
import com.harsh.desicrics.resources.simple_this_over
import com.harsh.desicrics.resources.undo_event
import com.harsh.desicrics.scoring.BatterCard
import com.harsh.desicrics.scoring.BowlerCard
import com.harsh.desicrics.scoring.InningsState
import com.harsh.desicrics.scoring.MatchState
import com.harsh.desicrics.scoring.ScoringEngine
import com.harsh.desicrics.scoring.DeliveryError
import com.harsh.desicrics.scoring.bowlerRuleBreak
import com.harsh.desicrics.scoring.dismissalRuleBreak
import com.harsh.desicrics.model.RuleMode
import com.harsh.desicrics.ui.match.MatchUiState
import com.harsh.desicrics.ui.match.MatchViewModel
import com.harsh.desicrics.ui.match.ScoringError
import com.harsh.desicrics.ui.text.thisOver
import com.harsh.desicrics.ui.system.LightStatusBarIcons
import com.harsh.desicrics.ui.system.rememberShareText
import com.harsh.desicrics.ui.text.ballFor
import com.harsh.desicrics.ui.text.batterStatusText
import com.harsh.desicrics.ui.text.label
import com.harsh.desicrics.ui.text.resultText
import com.harsh.desicrics.ui.text.undoText
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun SimpleMatchScreen(
    matchId: String,
    onBack: () -> Unit,
    viewModel: MatchViewModel = koinViewModel { parametersOf(matchId) },
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    LightStatusBarIcons()
    val shareText = rememberShareText()
    val shareMessage = ui.state?.let { state ->
        state.result?.let { result ->
            val match = state.match
            stringResource(Res.string.simple_share_result_text, stringResource(Res.string.match_title, match.teamA.name, match.teamB.name), resultText(match, result), viewModel.shareLink)
        }
    }
    SimpleMatchContent(
        ui,
        SimpleMatchActions(
            onBack = onBack,
            onStriker = viewModel::selectStriker,
            onNonStriker = viewModel::selectNonStriker,
            onBowler = viewModel::selectBowler,
            onReplaceBowler = viewModel::replaceBowler,
            onSwapEnds = viewModel::swapEnds,
            onRetire = { viewModel.retire(it, out = false) },
            onRuns = { viewModel.recordRuns(it) },
            onExtra = { viewModel.recordExtra(it, 0) },
            onWicket = { kind, out, runs, ball -> viewModel.recordWicket(kind, out, fielderId = null, runsCompleted = runs, ball = ball) },
            onUndo = viewModel::undo,
            onDismissError = viewModel::dismissError,
            onRetry = viewModel::retry,
            onRecordPending = viewModel::recordPendingBall,
            onDropPending = viewModel::dropPendingBall,
            onShare = { shareMessage?.let(shareText) },
        ),
    )
}

/** What the Simple scoring screen can ask for. */
internal class SimpleMatchActions(
    val onBack: () -> Unit,
    val onStriker: (playerId: String) -> Unit,
    val onNonStriker: (playerId: String) -> Unit,
    val onBowler: (playerId: String) -> Unit,
    /** Someone else bowls from here on; a bowler not yet carried by a ball is just picked again. */
    val onReplaceBowler: (playerId: String) -> Unit,
    val onSwapEnds: () -> Unit,
    /** Retired not out, for a batter the match's rules send off at a score. */
    val onRetire: (playerId: String) -> Unit,
    val onRuns: (Int) -> Unit,
    /** A wide or no-ball with nothing else run. */
    val onExtra: (ExtraType) -> Unit,
    /** How they got out and who, the runs completed first (a run out), and [ExtraType.WIDE] or [ExtraType.NO_BALL] when the ball wasn't legal. */
    val onWicket: (DismissalKind, playerOutId: String, runsCompleted: Int, ball: ExtraType?) -> Unit,
    val onUndo: () -> Unit,
    val onDismissError: () -> Unit,
    val onRetry: () -> Unit,
    val onRecordPending: () -> Unit,
    val onDropPending: () -> Unit,
    /** Sends the result and a link to the scorecard. */
    val onShare: () -> Unit,
)

private enum class Pick { STRIKER, NON_STRIKER, BOWLER, REPLACE_BOWLER }

/** What the scorer can do with a batter at the crease. */
private enum class BatterOption { CHANGE, SWAP_ENDS, RETIRE }

/** Batters on the run limit who haven't retired yet; once they come back, the limit doesn't apply again. */
private fun InningsState.mustRetire(rules: MatchRules): Set<String> =
    if (rules.retireAtMode == RuleMode.OFF) emptySet()
    else batters.filter { it.runs >= rules.retireAtRuns && it.retiredAtWickets == null }.map { it.player.id }.toSet()

/** Below this the match screen scrolls as one, pad and all: about a phone held sideways. */
private val SHORT_SCREEN = 520.dp

/** The ways out Simple mode offers; the rarer ones stay in Full mode. */
private val SimpleDismissals = listOf(
    DismissalKind.BOWLED, DismissalKind.CAUGHT, DismissalKind.RUN_OUT, DismissalKind.LBW, DismissalKind.STUMPED, DismissalKind.HIT_WICKET,
)

/**
 * The match in Simple mode: the score, who's in, this over and a run pad with only the keys most games
 * need. The scorer is asked for the openers, each new batter and each new bowler as they're needed.
 */
@Composable
internal fun SimpleMatchContent(ui: MatchUiState, actions: SimpleMatchActions) {
    val state = ui.state
    Column(Modifier.fillMaxSize().background(DesiTheme.colors.bg)) {
        BrandStatusBar()
        when {
            ui.loading -> FullScreenLoading()
            ui.notFound || state == null -> ErrorState(
                title = stringResource(if (ui.notFound) Res.string.error_match_missing_title else Res.string.error_match_title),
                body = stringResource(if (ui.notFound) Res.string.match_not_found else Res.string.error_connection_body),
                onRetry = actions.onRetry.takeIf { !ui.notFound },
                secondary = { GhostButton(stringResource(Res.string.common_back), onClick = actions.onBack, modifier = Modifier.fillMaxWidth(), leadingIcon = DesiIcons.Back) },
            )
            else -> Live(ui, state, actions)
        }
    }
}

@Composable
private fun ColumnScope.Live(ui: MatchUiState, state: MatchState, actions: SimpleMatchActions) {
    val innings = state.current
    // Saveable, so an open sheet or dialog, and the choices in it, survive turning the phone (#237).
    var picking by rememberSaveable { mutableStateOf<Pick?>(null) }
    var wicket by rememberSaveable { mutableStateOf(false) }
    // The batter whose row was tapped, for what can be done with them.
    var batterOptions by rememberSaveable { mutableStateOf<Pick?>(null) }
    val mustRetire = innings.mustRetire(state.match.rules)
    fun optionsFor(pick: Pick): List<BatterOption> = buildList {
        if (!ui.canEdit) return@buildList
        // Only a pick no ball has carried yet can be changed; after that it's on the scorecard.
        val held = if (pick == Pick.STRIKER) innings.strikerId else innings.nonStrikerId
        if (held == null) add(BatterOption.CHANGE)
        if (ui.canSwapEnds) add(BatterOption.SWAP_ENDS)
        // Simple mode has no retirements otherwise, but a match whose rules send a batter off at a score needs it.
        if ((if (pick == Pick.STRIKER) ui.strikerId else ui.nonStrikerId) in mustRetire) add(BatterOption.RETIRE)
    }
    val scoring = ui.isScorer && !state.isComplete
    // The pick the scorer has to make before the next ball. It opens by itself once per gap.
    val needed = when {
        !ui.isScorer || !ui.canEdit || ui.pendingBall != null -> null
        ui.strikerId == null -> Pick.STRIKER
        ui.nonStrikerId == null && !ui.battingAlone -> Pick.NON_STRIKER
        ui.bowlerId == null -> Pick.BOWLER
        else -> null
    }
    // Everyone's in. The gap last opened is forgotten then, so the same gap coming back (an undo, then the ball
    // scored again) opens its picker again (#187).
    val allIn = ui.strikerId != null && (ui.nonStrikerId != null || ui.battingAlone) && ui.bowlerId != null
    var autoOpened by remember { mutableStateOf<Pair<Pick, Int>?>(null) }
    LaunchedEffect(allIn, needed, ui.nextSeq, picking == null) {
        if (allIn) autoOpened = null
        val gap = needed?.let { it to ui.nextSeq } ?: return@LaunchedEffect
        if (picking == null && autoOpened != gap) {
            autoOpened = gap
            picking = needed
        }
    }

    // Undo names the ball and asks first, so one stray tap can't take back a wicket or reopen a finished match.
    var undoSeq by rememberSaveable { mutableStateOf<Int?>(null) }
    val askUndo = { undoSeq = ui.nextSeq }

    // A short screen (a phone on its side) can't fit the header and the pad with room between, so the whole
    // screen scrolls as one there and every key can be reached (#189). Otherwise the pad stays put at the bottom.
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val short = maxHeight < SHORT_SCREEN
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().then(if (short) Modifier.verticalScroll(scroll) else Modifier)) {
            Header(state, actions.onBack)
            Column(
                Modifier.fillMaxWidth().then(if (short) Modifier else Modifier.weight(1f).verticalScroll(scroll)).padding(DesiTheme.space.screen),
                verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s3),
            ) {
                if (!state.isComplete) {
                    Crease(
                        ui,
                        innings,
                        state.match.rules,
                        onPick = { pick -> picking = pick.takeIf { ui.canEdit } },
                        onOpen = { pick ->
                            when (pick) {
                                Pick.STRIKER, Pick.NON_STRIKER -> batterOptions = pick
                                else -> picking = Pick.REPLACE_BOWLER
                            }
                        },
                        canOpen = { pick -> if (pick == Pick.BOWLER) ui.canEdit else optionsFor(pick).isNotEmpty() },
                    )
                }
                if (ui.saving) Text(stringResource(Res.string.score_saving), style = DesiTheme.type.caption, color = DesiTheme.colors.muted)
                if (!ui.isScorer && !state.isComplete) Text(stringResource(Res.string.match_not_your_match), style = DesiTheme.type.caption, color = DesiTheme.colors.muted)
                if (state.isComplete) {
                    state.innings.forEach { InningsSummary(it) }
                    PrimaryButton(stringResource(Res.string.simple_done), onClick = actions.onBack, modifier = Modifier.fillMaxWidth())
                    TonalButton(stringResource(Res.string.share_result_action), onClick = actions.onShare, modifier = Modifier.fillMaxWidth(), leadingIcon = DesiIcons.Share)
                }
                if (state.isComplete && ui.canUndo) {
                    GhostButton(stringResource(Res.string.match_undo_last_ball), onClick = askUndo, modifier = Modifier.fillMaxWidth(), leadingIcon = DesiIcons.History)
                }
                // The pad (and its error line) is gone once it's over, so a refused undo says why here.
                if (state.isComplete) ui.error?.let { ScoringErrorLine(it, actions.onDismissError) }
            }
            if (scoring) Pad(ui, actions, onOut = { wicket = true }, onUndo = askUndo)
        }
    }

    picking?.let { pick ->
        val players = when (pick) {
            Pick.STRIKER -> innings.canComeIn.filter { it.id != ui.nonStrikerId }
            Pick.NON_STRIKER -> innings.canComeIn.filter { it.id != ui.strikerId }
            // Bowlers an enforced rule rules out aren't offered, as in Full mode.
            Pick.BOWLER, Pick.REPLACE_BOWLER -> innings.bowlingTeam.players.filter {
                state.bowlerRuleBreak(it.id)?.mode != RuleMode.ENFORCE && (pick == Pick.BOWLER || it.id != ui.bowlerId)
            }
        }
        val bowledLast = stringResource(Res.string.scoring_bowled_last_over)
        val allBowled = stringResource(Res.string.scoring_over_limit_reached)
        // A warned rule just says why next to their name.
        val notes = if (pick == Pick.BOWLER || pick == Pick.REPLACE_BOWLER) {
            players.mapNotNull { player ->
                when {
                    state.bowlerRuleBreak(player.id)?.error == DeliveryError.BOWLER_OVER_LIMIT -> player.id to allBowled
                    player.id == innings.previousOverBowlerId -> player.id to bowledLast
                    else -> null
                }
            }.toMap()
        } else {
            emptyMap()
        }
        PlayerSheet(pick, players, notes, onPick = {
            when (pick) {
                Pick.STRIKER -> actions.onStriker(it.id)
                Pick.NON_STRIKER -> actions.onNonStriker(it.id)
                Pick.BOWLER -> actions.onBowler(it.id)
                Pick.REPLACE_BOWLER -> actions.onReplaceBowler(it.id)
            }
            picking = null
        }, onDismiss = { picking = null })
    }
    batterOptions?.let { pick ->
        val player = innings.battingTeam.players.firstOrNull { it.id == if (pick == Pick.STRIKER) ui.strikerId else ui.nonStrikerId }
        val options = optionsFor(pick)
        if (player == null || options.isEmpty()) {
            batterOptions = null
            return@let
        }
        OptionsSheet(player.name, options, onPick = { option ->
            batterOptions = null
            when (option) {
                BatterOption.CHANGE -> picking = pick
                BatterOption.SWAP_ENDS -> actions.onSwapEnds()
                BatterOption.RETIRE -> actions.onRetire(player.id)
            }
        }, onDismiss = { batterOptions = null })
    }
    if (wicket) {
        val batting = innings.battingTeam.players
        val striker = batting.firstOrNull { it.id == ui.strikerId }
        if (striker == null) {
            wicket = false
        } else {
            // Ways out an enforced rule rules out (a free hit) aren't offered.
            val dismissals = SimpleDismissals.filter { state.dismissalRuleBreak(it)?.mode != RuleMode.ENFORCE }
            WicketSheet(striker, batting.firstOrNull { it.id == ui.nonStrikerId }, dismissals, onOut = { kind, out, runs, ball ->
                actions.onWicket(kind, out.id, runs, ball)
                wicket = false
            }, onDismiss = { wicket = false })
        }
    }
    if (undoSeq == ui.nextSeq && ui.canUndo) {
        AlertDialog(
            onDismissRequest = { undoSeq = null },
            title = { Text(stringResource(Res.string.scoring_key_undo)) },
            text = { Text(undoText(state, ui.events, ui.nextSeq)) },
            confirmButton = {
                TextButton(onClick = {
                    undoSeq = null
                    actions.onUndo()
                }) { Text(stringResource(Res.string.scoring_key_undo)) }
            },
            dismissButton = { TextButton(onClick = { undoSeq = null }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }
    ui.pendingBall?.let { pending ->
        AlertDialog(
            onDismissRequest = actions.onDropPending,
            title = { Text(stringResource(Res.string.scoring_rule_warning_title)) },
            text = { Text(pending.warnings.map { stringResource(it.label) }.joinToString("\n")) },
            confirmButton = { TextButton(onClick = actions.onRecordPending) { Text(stringResource(Res.string.scoring_rule_warning_record)) } },
            dismissButton = { TextButton(onClick = actions.onDropPending) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }
}

/** The green header: the teams, then the batting side's score and how the innings stands, or the result. */
@Composable
private fun Header(state: MatchState, onBack: () -> Unit) {
    val colors = DesiTheme.colors
    val onGreen = colors.onBrandStrong
    val innings = state.current
    val match = state.match
    val result = state.result
    Column(
        Modifier.fillMaxWidth().background(colors.brandStrong).padding(start = DesiTheme.space.screen, end = DesiTheme.space.screen, bottom = DesiTheme.space.s5),
        verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s1),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.offset(x = -DesiTheme.space.s3)) {
                Icon(painterResource(DesiIcons.Back), stringResource(Res.string.common_back), tint = onGreen)
            }
            Text(
                stringResource(Res.string.match_title, match.teamA.name, match.teamB.name),
                style = DesiTheme.type.titleMd,
                color = onGreen,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        val inningsName = stringResource(if (innings.number == 1) Res.string.match_innings_first else Res.string.match_innings_second)
        Text(
            stringResource(Res.string.match_innings_label, innings.battingTeam.name, inningsName).uppercase(),
            style = DesiTheme.type.label,
            color = onGreen.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(DesiTheme.space.s2)) {
            Text(innings.scoreText, style = DesiTheme.type.scoreXl, color = onGreen)
            Text(
                stringResource(Res.string.match_overs_of, innings.oversText, innings.maxBalls / 6),
                style = DesiTheme.type.data,
                color = onGreen.copy(alpha = 0.8f),
                modifier = Modifier.padding(bottom = DesiTheme.space.s2),
            )
        }
        val line = when {
            result != null -> resultText(match, result)
            else -> innings.runsNeeded?.let { pluralStringResource(Res.plurals.match_need, innings.ballsRemaining, it, innings.ballsRemaining) }
        }
        if (line != null) Text(line, style = DesiTheme.type.bodyStrong, color = onGreen)
        if (state.innings.size > 1) {
            val first = state.innings.first()
            Text(
                stringResource(Res.string.match_first_innings_score, first.battingTeam.name, first.scoreText, first.oversText),
                style = DesiTheme.type.caption,
                color = onGreen.copy(alpha = 0.7f),
            )
        }
    }
}

/** Both batters and the bowler, with a Pick button where someone's needed, then this over. */
@Composable
private fun Crease(ui: MatchUiState, innings: InningsState, rules: MatchRules, onPick: (Pick) -> Unit, onOpen: (Pick) -> Unit, canOpen: (Pick) -> Boolean) {
    val batting = stringResource(Res.string.simple_batting)
    val mustRetire = innings.mustRetire(rules)
    fun batter(id: String?) = innings.batters.firstOrNull { it.player.id == id }
    ListCard {
        listOf(Pick.STRIKER to ui.strikerId, Pick.NON_STRIKER to ui.nonStrikerId).forEach { (pick, id) ->
            // A last batter on their own leaves the other end empty, and that's not a gap to fill.
            if (pick == Pick.NON_STRIKER && id == null && ui.battingAlone) return@forEach
            val card = batter(id)
            // A batter just picked has no card until they face a ball, but is in already.
            val name = card?.player?.name ?: innings.battingTeam.players.firstOrNull { it.id == id }?.name
            Slot(
                name = name,
                role = if (id in mustRetire) stringResource(Res.string.match_must_retire, rules.retireAtRuns) else batting,
                figures = card?.let { stringResource(Res.string.simple_batter_figures, it.runs, it.balls) },
                onStrike = pick == Pick.STRIKER,
                divider = pick != Pick.STRIKER,
                onClick = slotClick(filled = name != null, pick, ui.isScorer, onPick, onOpen, canOpen),
            )
        }
        val bowler = innings.bowlers.firstOrNull { it.player.id == ui.bowlerId }
        val bowlerName = bowler?.player?.name ?: innings.bowlingTeam.players.firstOrNull { it.id == ui.bowlerId }?.name
        Slot(
            name = bowlerName,
            role = stringResource(Res.string.simple_bowling),
            figures = bowler?.let { stringResource(Res.string.simple_bowler_figures, it.wickets, it.runs, it.oversText) },
            divider = true,
            onClick = slotClick(filled = bowlerName != null, Pick.BOWLER, ui.isScorer, onPick, onOpen, canOpen),
        )
    }
    val thisOver = innings.thisOver(ui.bowlerId)
    if (thisOver.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s2)) {
            Text(stringResource(Res.string.simple_this_over).uppercase(), style = DesiTheme.type.label, color = DesiTheme.colors.muted)
            OverStrip(thisOver.map { ballFor(it) })
        }
    }
}

/** An empty row picks someone; a filled one opens what can be changed, when there's anything. */
private fun slotClick(filled: Boolean, pick: Pick, isScorer: Boolean, onPick: (Pick) -> Unit, onOpen: (Pick) -> Unit, canOpen: (Pick) -> Boolean): (() -> Unit)? =
    when {
        !filled -> if (isScorer) ({ onPick(pick) }) else null
        canOpen(pick) -> ({ onOpen(pick) })
        else -> null
    }

/** A batter or bowler, or Pick where nobody is in yet. [onClick] picks someone, or for a filled row, opens what can be changed. */
@Composable
private fun Slot(name: String?, role: String, figures: String?, divider: Boolean, onClick: (() -> Unit)?, onStrike: Boolean = false) {
    val colors = DesiTheme.colors
    if (name == null) {
        ListRow(stringResource(Res.string.simple_pick), subtitle = role, divider = divider, titleColor = colors.brand, onClick = onClick)
        return
    }
    ListRow(
        if (onStrike) stringResource(Res.string.simple_on_strike_name, name) else name,
        subtitle = role,
        titleDescription = if (onStrike) stringResource(Res.string.simple_on_strike_description, name) else null,
        divider = divider,
        trailing = { if (figures != null) Text(figures, style = DesiTheme.type.data, color = colors.ink) },
        onClick = onClick,
    )
}

/** The keys most games need: runs, wide, no-ball, out and undo. */
@Composable
private fun ScoringErrorLine(error: ScoringError, onDismiss: () -> Unit) {
    val text = when (error) {
        is ScoringError.Rejected -> stringResource(error.error.label)
        ScoringError.SaveFailed -> stringResource(Res.string.scoring_error_save_failed)
        ScoringError.LoadFailed -> stringResource(Res.string.match_load_failed)
        ScoringError.NextRoundStarted -> stringResource(Res.string.scoring_error_next_round_started)
    }
    ErrorBanner(text, action = stringResource(Res.string.match_dismiss), onAction = onDismiss)
}

@Composable
private fun Pad(ui: MatchUiState, actions: SimpleMatchActions, onOut: () -> Unit, onUndo: () -> Unit) {
    val colors = DesiTheme.colors
    val canScore = ui.canScore
    val keys = listOf(
        PadKey("0", "0", enabled = canScore), PadKey("1", "1", enabled = canScore),
        PadKey("2", "2", enabled = canScore), PadKey("3", "3", enabled = canScore),
        PadKey("4", "4", PadKeyStyle.Four, enabled = canScore), PadKey("6", "6", PadKeyStyle.Six, enabled = canScore),
        PadKey("wd", stringResource(Res.string.scoring_key_wide), PadKeyStyle.Extra, enabled = canScore, description = stringResource(Res.string.scoring_key_wide_description)),
        PadKey("nb", stringResource(Res.string.scoring_key_no_ball), PadKeyStyle.Extra, enabled = canScore, description = stringResource(Res.string.scoring_key_no_ball_description)),
        PadKey("out", stringResource(Res.string.scoring_key_out), PadKeyStyle.Wicket, enabled = canScore, description = stringResource(Res.string.scoring_key_out_description)),
        PadKey("undo", stringResource(Res.string.scoring_key_undo), PadKeyStyle.Utility, enabled = ui.canUndo),
    )
    Column(Modifier.fillMaxWidth().background(colors.surface)) {
        HorizontalDivider(color = colors.line)
        Column(
            Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(DesiTheme.space.screen),
            verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s3),
        ) {
            ui.error?.let { ScoringErrorLine(it, actions.onDismissError) }
            if (!canScore && !ui.saving && ui.error == null) {
                Text(stringResource(Res.string.match_pick_players_first), style = DesiTheme.type.body, color = colors.muted)
            }
            RunPad(keys, enabled = !ui.saving, onKey = { key ->
                when (key.id) {
                    "wd" -> actions.onExtra(ExtraType.WIDE)
                    "nb" -> actions.onExtra(ExtraType.NO_BALL)
                    "out" -> onOut()
                    "undo" -> onUndo()
                    else -> actions.onRuns(key.id.toInt())
                }
            })
        }
    }
}

@Composable
private fun PlayerSheet(pick: Pick, players: List<Player>, notes: Map<String, String>, onPick: (Player) -> Unit, onDismiss: () -> Unit) {
    val title = when (pick) {
        Pick.STRIKER -> Res.string.scoring_pick_striker
        Pick.NON_STRIKER -> Res.string.scoring_pick_non_striker
        Pick.BOWLER -> Res.string.scoring_pick_bowler
        Pick.REPLACE_BOWLER -> Res.string.scoring_change_bowler
    }
    DesiSheet(stringResource(title), onDismiss) {
        ListCard {
            players.forEachIndexed { index, player ->
                ListRow(player.name, subtitle = notes[player.id], divider = index > 0, onClick = { onPick(player) })
            }
        }
    }
}

/** Who made the most runs, fewest balls breaking a tie, leaving out anyone who didn't face a ball. */
internal fun InningsState.topBatters(count: Int = 3): List<BatterCard> =
    batters.filter { it.balls > 0 || it.runs > 0 }.sortedWith(compareByDescending<BatterCard> { it.runs }.thenBy { it.balls }).take(count)

/** Who took the most wickets, fewest runs breaking a tie. */
internal fun InningsState.topBowlers(count: Int = 2): List<BowlerCard> =
    bowlers.filter { it.legalBalls > 0 || it.runs > 0 }.sortedWith(compareByDescending<BowlerCard> { it.wickets }.thenBy { it.runs }).take(count)

/** A finished innings in short: the score, its top batters, and the bowlers who did best against them. */
@Composable
private fun InningsSummary(innings: InningsState) {
    val batters = innings.topBatters()
    val bowlers = innings.topBowlers()
    Column(verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s2)) {
        Text(
            stringResource(Res.string.match_first_innings_score, innings.battingTeam.name, innings.scoreText, innings.oversText).uppercase(),
            style = DesiTheme.type.label,
            color = DesiTheme.colors.muted,
        )
        if (batters.isEmpty() && bowlers.isEmpty()) return@Column
        val bowling = stringResource(Res.string.simple_bowling)
        ListCard {
            // How each one's innings ended, as on the scorecard, so a batter who was out doesn't read as still in (#190).
            batters.forEachIndexed { index, card ->
                SummaryRow(card.player.name, batterStatusText(card), stringResource(Res.string.simple_batter_figures, card.runs, card.balls), divider = index > 0)
            }
            bowlers.forEachIndexed { index, card ->
                SummaryRow(card.player.name, bowling, stringResource(Res.string.simple_bowler_figures, card.wickets, card.runs, card.oversText), divider = index > 0 || batters.isNotEmpty())
            }
        }
    }
}

@Composable
private fun SummaryRow(name: String, role: String, figures: String, divider: Boolean) =
    ListRow(name, subtitle = role, divider = divider, trailing = { Text(figures, style = DesiTheme.type.data, color = DesiTheme.colors.ink) })

/** What can be done with a batter, each with a line on what it means. */
@Composable
private fun OptionsSheet(title: String, options: List<BatterOption>, onPick: (BatterOption) -> Unit, onDismiss: () -> Unit) {
    DesiSheet(title, onDismiss) {
        ListCard {
            options.forEachIndexed { index, option ->
                val (label, hint) = when (option) {
                    BatterOption.CHANGE -> Res.string.simple_change_batter to Res.string.simple_change_batter_hint
                    BatterOption.SWAP_ENDS -> Res.string.scoring_swap_ends to Res.string.scoring_swap_ends_hint
                    BatterOption.RETIRE -> Res.string.scoring_retire_not_out to Res.string.scoring_retire_not_out_hint
                }
                ListRow(stringResource(label), subtitle = stringResource(hint), divider = index > 0, onClick = { onPick(option) })
            }
        }
    }
}

/**
 * What kind of ball it was, how they were out, and for a run out, which batter and the runs completed first (#85).
 * Off a wide those runs are wides; otherwise they're the batter's. Fielders, byes and leg byes are left to Full mode.
 */
@Composable
private fun WicketSheet(striker: Player, nonStriker: Player?, dismissals: List<DismissalKind>, onOut: (DismissalKind, Player, runs: Int, ball: ExtraType?) -> Unit, onDismiss: () -> Unit) {
    // Saveable, so the choices so far survive turning the phone. Players are kept by ID.
    var ball by rememberSaveable { mutableStateOf<ExtraType?>(null) }
    var kind by rememberSaveable { mutableStateOf<DismissalKind?>(null) }
    var outId by rememberSaveable { mutableStateOf(striker.id) }
    var runs by rememberSaveable { mutableStateOf(0) }
    val out = if (outId == nonStriker?.id) nonStriker else striker
    DesiSheet(stringResource(Res.string.scoring_wicket_title), onDismiss) {
        Text(stringResource(Res.string.scoring_wicket_ball), style = DesiTheme.type.bodyStrong, color = DesiTheme.colors.ink)
        SegmentedControl(
            listOf(null, ExtraType.WIDE, ExtraType.NO_BALL),
            selected = ball,
            label = {
                stringResource(
                    when (it) {
                        ExtraType.WIDE -> Res.string.scoring_wicket_ball_wide
                        ExtraType.NO_BALL -> Res.string.scoring_wicket_ball_no_ball
                        else -> Res.string.scoring_wicket_ball_legal
                    },
                )
            },
            onSelect = { picked ->
                ball = picked
                // Stumped off a no-ball can't happen, so a way out the new ball rules out is cleared.
                if (kind?.possibleOn(picked) == false) kind = null
            },
        )
        Text(stringResource(Res.string.scoring_wicket_how), style = DesiTheme.type.bodyStrong, color = DesiTheme.colors.ink)
        ChoiceChips(dismissals.filter { it.possibleOn(ball) }, kind, label = { stringResource(it.label) }, onSelect = { picked ->
            kind = picked
            if (picked.strikerOnly) outId = striker.id
        })
        val chosen = kind
        if (chosen != null && !chosen.strikerOnly && nonStriker != null) {
            Text(stringResource(Res.string.scoring_wicket_who), style = DesiTheme.type.bodyStrong, color = DesiTheme.colors.ink)
            ChoiceChips(listOf(striker, nonStriker), out, label = { it.name }, onSelect = { outId = it.id })
        }
        if (chosen?.allowsRuns == true) {
            Text(stringResource(Res.string.scoring_wicket_runs), style = DesiTheme.type.bodyStrong, color = DesiTheme.colors.ink)
            ChoiceChips(listOf(0, 1, 2, 3), runs, label = { "$it" }, onSelect = { runs = it })
        }
        PrimaryButton(
            stringResource(Res.string.scoring_wicket_confirm),
            onClick = { chosen?.let { onOut(it, if (it.strikerOnly) striker else out, if (it.allowsRuns) runs else 0, ball) } },
            enabled = chosen != null,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// Previews: sample teams and balls only; all labels come from string resources.

private val PreviewMatch = Match(
    id = "preview", createdBy = "me", createdAt = 0,
    teamA = Team("Andheri Strikers", listOf("Rohan", "Aarav", "Kabir", "Ishaan").mapIndexed { i, n -> Player("a$i", n) }),
    teamB = Team("Powai XI", listOf("Dev", "Esha", "Farhan").mapIndexed { i, n -> Player("b$i", n) }),
    oversPerInnings = 5, tossWinner = TeamSide.A, tossDecision = TossDecision.BAT, scorerUid = "me",
)

internal fun simplePreviewUi(runs: List<Int> = listOf(1, 4, 0, 6, 1)): MatchUiState {
    val deliveries = runs.mapIndexed { i, r -> Delivery(i, 1, if (i % 2 == 0) "a0" else "a1", if (i % 2 == 0) "a1" else "a0", "b0", runsOffBat = r, timestamp = 0) }
    return MatchUiState(
        loading = false, match = PreviewMatch, deliveries = deliveries, isScorer = true,
        state = ScoringEngine.compute(PreviewMatch, deliveries, emptyList()),
    )
}

internal val SimplePreviewActions = SimpleMatchActions({}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _, _, _ -> }, {}, {}, {}, {}, {}, {})

@Preview
@Composable
private fun SimpleMatchPreview() = DesiTheme(darkTheme = false) { SimpleMatchContent(simplePreviewUi(), SimplePreviewActions) }
