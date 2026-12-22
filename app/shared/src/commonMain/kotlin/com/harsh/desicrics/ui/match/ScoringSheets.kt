package com.harsh.desicrics.ui.match
import com.harsh.desicrics.designsystem.component.EmptyState
import com.harsh.desicrics.designsystem.component.ErrorBanner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.harsh.desicrics.designsystem.component.ChoiceChips
import com.harsh.desicrics.designsystem.component.DesiSheet
import com.harsh.desicrics.designsystem.component.DesiTextField
import com.harsh.desicrics.designsystem.component.GhostButton
import com.harsh.desicrics.designsystem.component.NumberStepper
import com.harsh.desicrics.designsystem.component.PadKey
import com.harsh.desicrics.designsystem.component.PlayerRow
import com.harsh.desicrics.designsystem.component.PrimaryButton
import com.harsh.desicrics.designsystem.component.RunPad
import com.harsh.desicrics.designsystem.component.SectionHeader
import com.harsh.desicrics.designsystem.component.SegmentedControl
import com.harsh.desicrics.designsystem.component.WagonWheel
import com.harsh.desicrics.designsystem.icon.DesiIcons
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.model.DismissalKind
import com.harsh.desicrics.model.ExtraType
import com.harsh.desicrics.model.FieldZone
import com.harsh.desicrics.model.Player
import com.harsh.desicrics.resources.*
import com.harsh.desicrics.scoring.InningsState
import com.harsh.desicrics.scoring.MAX_TARGET
import com.harsh.desicrics.ui.text.label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A list of players to tap, e.g. the next batter or the bowler, with an optional note under each
 * ([notes] by player ID). [onAddPlayer], when given, lets the scorer add a latecomer or substitute who
 * then appears in the list. [empty] says why nobody is listed.
 */
@Composable
internal fun PlayerSheet(
    title: String,
    players: List<Player>,
    onPick: (Player) -> Unit,
    onDismiss: () -> Unit,
    notes: Map<String, String> = emptyMap(),
    onAddPlayer: ((name: String) -> Unit)? = null,
    empty: StringResource = Res.string.scoring_no_players,
) {
    DesiSheet(title, onDismiss) {
        if (players.isEmpty()) {
            EmptyState(DesiIcons.Teams, stringResource(empty))
        }
        Column(Modifier.fillMaxWidth().clip(DesiTheme.radius.md)) {
            players.forEach { player ->
                PlayerRow(player.name, subtitle = notes[player.id], onClick = { onPick(player) })
            }
        }
        if (onAddPlayer != null) AddPlayerField(onAddPlayer)
    }
}

@Composable
private fun AddPlayerField(onAdd: (String) -> Unit) {
    val colors = DesiTheme.colors
    var name by rememberSaveable { mutableStateOf("") }
    val add = {
        if (name.isNotBlank()) onAdd(name.trim())
        name = ""
    }
    Column(verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s2)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesiTheme.space.s2)) {
            DesiTextField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(Res.string.scoring_add_new_player),
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
            )
            Box(
                Modifier
                    .size(DesiTheme.size.touchTarget)
                    .clip(DesiTheme.radius.full)
                    .background(if (name.isBlank()) colors.sunk else colors.brand)
                    .clickable(enabled = name.isNotBlank(), role = Role.Button, onClick = add),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(DesiIcons.Add),
                    contentDescription = stringResource(Res.string.scoring_add_new_player),
                    tint = if (name.isBlank()) colors.muted else colors.onBrand,
                )
            }
        }
        Text(stringResource(Res.string.scoring_add_new_player_hint), style = DesiTheme.type.caption, color = colors.muted)
    }
}

/** One choice in an [OptionsSheet]. */
internal class SheetOption(val title: String, val hint: String, val onClick: () -> Unit)

/** A short list of things to do, each with a line on what it means, e.g. retire a batter. */
@Composable
internal fun OptionsSheet(title: String, options: List<SheetOption>, onDismiss: () -> Unit) {
    DesiSheet(title, onDismiss) {
        Column(Modifier.fillMaxWidth().clip(DesiTheme.radius.md)) {
            options.forEach { option ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = option.onClick)
                        .padding(vertical = DesiTheme.space.s3),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(option.title, style = DesiTheme.type.bodyStrong, color = DesiTheme.colors.ink)
                    Text(option.hint, style = DesiTheme.type.caption, color = DesiTheme.colors.muted)
                }
            }
        }
    }
}

/**
 * Asks how many runs came off an extra, as a row of big keys. [penalty] is what a wide or no-ball adds itself.
 * On a no-ball the runs can be off the bat or run as byes ([onPick]'s `byes`), which count as no-ball extras.
 */
@Composable
internal fun ExtraRunsSheet(type: ExtraType, penalty: Int, onPick: (runs: Int, byes: Boolean) -> Unit, onDismiss: () -> Unit) {
    var byes by rememberSaveable { mutableStateOf(false) }
    val (title, hint, options) = when (type) {
        ExtraType.WIDE -> Triple(
            Res.string.scoring_wide_title,
            if (penalty == 0) stringResource(Res.string.scoring_wide_hint_free) else pluralStringResource(Res.plurals.scoring_wide_hint, penalty, penalty),
            listOf(0, 1, 2, 3, 4),
        )
        ExtraType.NO_BALL -> Triple(
            Res.string.scoring_no_ball_title,
            if (penalty == 0) stringResource(Res.string.scoring_no_ball_hint_free) else pluralStringResource(Res.plurals.scoring_no_ball_hint, penalty, penalty),
            if (byes) listOf(0, 1, 2, 3, 4) else listOf(0, 1, 2, 3, 4, 6),
        )
        ExtraType.BYE -> Triple(Res.string.scoring_bye_title, stringResource(Res.string.scoring_byes_hint), listOf(1, 2, 3, 4))
        ExtraType.LEG_BYE -> Triple(Res.string.scoring_leg_bye_title, stringResource(Res.string.scoring_byes_hint), listOf(1, 2, 3, 4))
    }
    // A wide or no-ball always carries its own run, so its keys read "Wd", "Wd+1"… rather than a bare 0.
    val short = when (type) {
        ExtraType.WIDE -> stringResource(Res.string.scoring_key_wide)
        ExtraType.NO_BALL -> stringResource(Res.string.scoring_key_no_ball)
        ExtraType.BYE, ExtraType.LEG_BYE -> null
    }
    val labels = options.map { runs ->
        when {
            short == null -> "$runs"
            runs == 0 -> short
            else -> stringResource(Res.string.scoring_extra_plus, short, runs)
        }
    }
    DesiSheet(stringResource(title), onDismiss, hint) {
        if (type == ExtraType.NO_BALL) {
            SectionHeader(stringResource(Res.string.scoring_runs_source))
            SegmentedControl(
                listOf(false, true),
                selected = byes,
                label = { stringResource(if (it) Res.string.scoring_runs_byes else Res.string.scoring_runs_off_bat) },
                onSelect = { byes = it },
            )
        }
        RunPad(
            keys = options.mapIndexed { i, runs -> PadKey("$runs", labels[i]) },
            onKey = { onPick(it.id.toInt(), byes) },
        )
    }
}

/**
 * How a batter got out: the kind of ball (legal, wide or no-ball), the dismissal, then (for a run out) who and
 * how many runs were completed and whether they were off the bat, then the fielder if the dismissal has one.
 * Only the striker can be out any way but run out. [nonStriker] is null when the last batter is batting alone.
 * [dismissals] are the ways out the next ball allows, e.g. on a free hit only those a no-ball does; the kind of
 * ball narrows them further, e.g. stumped off a wide but not off a no-ball. [bowlerId] can't be the keeper for a stumping.
 */
@Composable
internal fun WicketSheet(
    striker: Player,
    nonStriker: Player?,
    fielders: List<Player>,
    onConfirm: (DismissalKind, playerOut: Player, fielder: Player?, runsCompleted: Int, ball: ExtraType?, runsAs: ExtraType?) -> Unit,
    onDismiss: () -> Unit,
    dismissals: List<DismissalKind> = DismissalKind.entries,
    bowlerId: String? = null,
) {
    // Saveable, so the choices so far survive a rotation. Players are kept by ID.
    var ball by rememberSaveable { mutableStateOf<ExtraType?>(null) }
    val possible = dismissals.filter { it.possibleOn(ball) }
    var kind by rememberSaveable { mutableStateOf(dismissals.first()) }
    var outId by rememberSaveable { mutableStateOf(striker.id) }
    val out = if (outId == nonStriker?.id) nonStriker else striker
    var runs by rememberSaveable { mutableStateOf(0) }
    var runsAs by rememberSaveable { mutableStateOf<ExtraType?>(null) }
    var fielderId by rememberSaveable { mutableStateOf<String?>(null) }
    // The bowler can take a catch or run someone out, but can't keep wicket to their own ball.
    val choices = if (kind == DismissalKind.STUMPED) fielders.filter { it.id != bowlerId } else fielders
    val fielder = choices.firstOrNull { it.id == fielderId }

    DesiSheet(stringResource(Res.string.scoring_wicket_title), onDismiss) {
        SectionHeader(stringResource(Res.string.scoring_wicket_ball))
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
                // Off a wide every run is a wide, and off a no-ball byes and leg byes are both byes; switching
                // keeps only a dismissal the new ball allows.
                if (picked == ExtraType.WIDE) runsAs = null
                if (picked == ExtraType.NO_BALL && runsAs == ExtraType.LEG_BYE) runsAs = ExtraType.BYE
                if (!kind.possibleOn(picked)) {
                    dismissals.firstOrNull { it.possibleOn(picked) }?.let { kind = it }
                }
            },
        )
        SectionHeader(stringResource(Res.string.scoring_wicket_how), Modifier.padding(top = DesiTheme.space.s2))
        ChoiceChips(
            options = possible,
            selected = kind,
            label = { stringResource(it.label) },
            onSelect = {
                kind = it
                if (!it.hasFielder) fielderId = null
            },
        )
        if (!kind.strikerOnly && nonStriker != null) {
            SectionHeader(stringResource(Res.string.scoring_wicket_who), Modifier.padding(top = DesiTheme.space.s2))
            SegmentedControl(listOf(striker, nonStriker), selected = out, label = { it.name }, onSelect = { outId = it.id })
        }
        if (kind.allowsRuns) {
            SectionHeader(stringResource(Res.string.scoring_wicket_runs), Modifier.padding(top = DesiTheme.space.s2), icon = DesiIcons.Swap)
            ChoiceChips(listOf(0, 1, 2, 3), selected = runs, label = { "$it" }, onSelect = { runs = it })
            // Off a wide they're all wides. Off a no-ball they may have been byes, which go down as no-ball
            // extras like the No-ball sheet's (#236); off a legal ball, byes or leg byes.
            if (runs > 0 && ball != ExtraType.WIDE) {
                SectionHeader(stringResource(Res.string.scoring_runs_source), Modifier.padding(top = DesiTheme.space.s2))
                SegmentedControl(
                    if (ball == ExtraType.NO_BALL) listOf(null, ExtraType.BYE) else listOf(null, ExtraType.BYE, ExtraType.LEG_BYE),
                    selected = runsAs,
                    label = {
                        stringResource(
                            when (it) {
                                ExtraType.BYE -> Res.string.scoring_runs_byes
                                ExtraType.LEG_BYE -> Res.string.scoring_runs_leg_byes
                                else -> Res.string.scoring_runs_off_bat
                            },
                        )
                    },
                    onSelect = { runsAs = it },
                )
            }
        }
        if (kind.hasFielder) {
            val label = if (kind == DismissalKind.STUMPED) Res.string.scoring_wicket_keeper else Res.string.scoring_wicket_fielder
            SectionHeader(stringResource(label), Modifier.padding(top = DesiTheme.space.s2))
            // Tap the selected fielder again to clear it.
            ChoiceChips(choices, selected = fielder, label = { it.name }, onSelect = { fielderId = if (fielder == it) null else it.id })
        }
        PrimaryButton(
            text = stringResource(Res.string.scoring_wicket_confirm),
            onClick = {
                val playerOut = if (kind.strikerOnly || nonStriker == null) striker else out
                val completed = if (kind.allowsRuns) runs else 0
                onConfirm(kind, playerOut, fielder?.takeIf { kind.hasFielder }, completed, ball, runsAs.takeIf { completed > 0 && ball != ExtraType.WIDE })
            },
            modifier = Modifier.fillMaxWidth().padding(top = DesiTheme.space.s2),
        )
    }
}

/** A ball that breaks rules the match set to warn: what it breaks, then record it anyway or think again. */
@Composable
internal fun RuleWarningSheet(pending: PendingBall, onRecord: () -> Unit, onCancel: () -> Unit) {
    DesiSheet(stringResource(Res.string.scoring_rule_warning_title), onCancel) {
        pending.warnings.forEach { warning ->
            Text(stringResource(warning.label), style = DesiTheme.type.body, color = DesiTheme.colors.ink)
        }
        PrimaryButton(
            text = stringResource(Res.string.scoring_rule_warning_record),
            onClick = onRecord,
            modifier = Modifier.fillMaxWidth().padding(top = DesiTheme.space.s2),
        )
        GhostButton(stringResource(Res.string.scoring_rule_warning_cancel), onClick = onCancel, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * Rain: the innings' new overs, no fewer than already bowled, and in the chase the new target. The target is
 * typed because it can move by dozens of runs.
 */
@Composable
internal fun ReviseTargetSheet(innings: InningsState, matchOvers: Int, onRevise: (overs: Int, target: Int?) -> Unit, onDismiss: () -> Unit) {
    val minOvers = ((innings.legalBalls + 5) / 6).coerceAtLeast(1)
    var overs by rememberSaveable { mutableStateOf((innings.maxBalls / 6).coerceIn(minOvers, matchOvers)) }
    var target by rememberSaveable { mutableStateOf(innings.target?.toString().orEmpty()) }
    val chase = innings.target != null
    val parsedTarget = target.toIntOrNull()?.takeIf { it in 1..MAX_TARGET }

    DesiSheet(stringResource(Res.string.match_revise), onDismiss, stringResource(Res.string.match_revise_hint)) {
        NumberStepper(
            value = overs,
            onValueChange = { overs = it },
            label = stringResource(Res.string.match_revise_overs_label),
            decreaseLabel = stringResource(Res.string.match_revise_overs_fewer),
            increaseLabel = stringResource(Res.string.match_revise_overs_more),
            range = minOvers..matchOvers,
        )
        if (chase) {
            DesiTextField(
                value = target,
                onValueChange = { new -> target = new.filter { it.isDigit() }.take(3) },
                label = stringResource(Res.string.match_revise_target),
                supportingText = stringResource(Res.string.match_revise_target_hint),
                error = stringResource(Res.string.match_revise_target_invalid).takeIf { parsedTarget == null },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            )
        } else {
            Text(stringResource(Res.string.match_revise_first_innings_note), style = DesiTheme.type.caption, color = DesiTheme.colors.muted)
        }
        PrimaryButton(
            text = stringResource(Res.string.match_revise_save),
            onClick = { onRevise(overs, if (chase) parsedTarget else null) },
            enabled = !chase || parsedTarget != null,
            modifier = Modifier.fillMaxWidth().padding(top = DesiTheme.space.s2),
        )
    }
}

/** Where a scoring shot went: tap a sector of the field, or skip. Skipping still records the runs. */
@Composable
internal fun ZoneSheet(runs: Int, onPick: (FieldZone?) -> Unit, onDismiss: () -> Unit) {
    val labels = FieldZone.Clockwise.map { stringResource(it.label) }
    DesiSheet(pluralStringResource(Res.plurals.scoring_zone_title, runs, runs), onDismiss, stringResource(Res.string.scoring_zone_hint)) {
        WagonWheel(labels = labels, onSector = { onPick(FieldZone.Clockwise[it]) })
        GhostButton(stringResource(Res.string.scoring_zone_skip), onClick = { onPick(null) }, modifier = Modifier.fillMaxWidth())
    }
}

/** The handover code, big enough to read off from across the pitch. */
@Composable
internal fun HandoverSheet(code: String?, onDismiss: () -> Unit) {
    DesiSheet(stringResource(Res.string.match_handover), onDismiss) {
        if (code == null) {
            ErrorBanner(stringResource(Res.string.match_handover_failed))
        } else {
            Text(
                code.chunked(3).joinToString(" "),
                style = DesiTheme.type.scoreXl,
                color = DesiTheme.colors.ink,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Text(stringResource(Res.string.match_handover_code_hint), style = DesiTheme.type.body, color = DesiTheme.colors.muted)
        }
        PrimaryButton(text = stringResource(Res.string.rules_done), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

/** Penalty runs to either side: the team, then how many (5 by default, as in the laws). */
@Composable
internal fun PenaltySheet(
    battingTeam: String,
    fieldingTeam: String,
    onAward: (toBattingSide: Boolean, runs: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var toBatting by rememberSaveable { mutableStateOf(true) }
    var runs by rememberSaveable { mutableStateOf(5) }
    DesiSheet(stringResource(Res.string.match_penalty), onDismiss, stringResource(Res.string.match_penalty_hint)) {
        SectionHeader(stringResource(Res.string.match_penalty_to))
        SegmentedControl(listOf(true, false), selected = toBatting, label = { if (it) battingTeam else fieldingTeam }, onSelect = { toBatting = it })
        if (!toBatting) {
            Text(stringResource(Res.string.match_penalty_fielding_note), style = DesiTheme.type.caption, color = DesiTheme.colors.muted)
        }
        NumberStepper(
            value = runs,
            onValueChange = { runs = it },
            label = stringResource(Res.string.match_penalty_runs),
            decreaseLabel = stringResource(Res.string.match_penalty_fewer),
            increaseLabel = stringResource(Res.string.match_penalty_more),
            range = 1..10,
        )
        PrimaryButton(
            text = stringResource(Res.string.match_penalty_award, runs),
            onClick = { onAward(toBatting, runs) },
            modifier = Modifier.fillMaxWidth().padding(top = DesiTheme.space.s2),
        )
    }
}
