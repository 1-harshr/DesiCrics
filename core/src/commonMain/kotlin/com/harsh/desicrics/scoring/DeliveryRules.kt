package com.harsh.desicrics.scoring

import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.DismissalKind
import com.harsh.desicrics.model.MatchEnding
import com.harsh.desicrics.model.ExtraType
import com.harsh.desicrics.model.InningsScore
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchEvent
import com.harsh.desicrics.model.MatchRules
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.RuleMode

/**
 * Why [delivery] can't be the next ball given the match so far, or null if it can: either it makes no
 * sense, or it breaks a match rule the scorer chose to enforce. Checked on the device before sending and
 * again on the server, so a buggy or hostile client can't corrupt a scorecard.
 */
fun MatchState.validate(delivery: Delivery, nextSeq: Int): DeliveryError? =
    deliveryError(delivery, nextSeq) ?: ruleBreaks(delivery).firstOrNull { it.mode == RuleMode.ENFORCE }?.error

/** Match rules set to warn that [delivery] breaks. The app asks the scorer before recording it. */
fun MatchState.warnings(delivery: Delivery): List<DeliveryError> =
    ruleBreaks(delivery).filter { it.mode == RuleMode.WARN }.map { it.error }

/** A match rule a ball would break, and how firmly the match holds it. */
data class RuleBreak(val error: DeliveryError, val mode: RuleMode)

/**
 * The rule [bowlerId] would break by bowling the next ball, if any, so the bowler picker can hide or flag them.
 * [RuleMode.OFF] rules never show up here.
 */
fun MatchState.bowlerRuleBreak(bowlerId: String): RuleBreak? {
    val rules = match.rules
    val card = current.bowlers.firstOrNull { it.player.id == bowlerId }
    return when {
        rules.consecutiveOversMode != RuleMode.OFF && bowlerId == current.previousOverBowlerId ->
            RuleBreak(DeliveryError.CONSECUTIVE_OVERS, rules.consecutiveOversMode)
        rules.bowlerOverLimitMode != RuleMode.OFF && card != null &&
            card.legalBalls >= rules.overLimit(current.maxBalls / 6, current.bowlingTeam.players.size) * 6 ->
            RuleBreak(DeliveryError.BOWLER_OVER_LIMIT, rules.bowlerOverLimitMode)
        else -> null
    }
}

/**
 * The rule a [kind] dismissal on the next ball would break, if any, so the wicket sheet can hide or flag it:
 * on a free hit the batter can only be out the ways a no-ball allows. [RuleMode.OFF] rules never show up here.
 */
fun MatchState.dismissalRuleBreak(kind: DismissalKind): RuleBreak? =
    RuleBreak(DeliveryError.NOT_OUT_ON_FREE_HIT, match.rules.freeHitMode).takeIf {
        it.mode != RuleMode.OFF && current.isFreeHit && !kind.possibleOn(ExtraType.NO_BALL)
    }

/** Every rule [delivery] breaks that the match hasn't switched off. */
private fun MatchState.ruleBreaks(delivery: Delivery): List<RuleBreak> {
    val rules = match.rules
    val innings = current
    val crease = listOfNotNull(delivery.strikerId, delivery.nonStrikerId)
    return listOfNotNull(
        RuleBreak(DeliveryError.RETIRED_CANNOT_RETURN, rules.retiredReturnMode)
            .takeIf { crease.any { it in innings.returnBlocked } },
        RuleBreak(DeliveryError.MUST_RETIRE, rules.retireAtMode).takeIf {
            innings.batters.any { it.player.id in crease && it.runs >= rules.retireAtRuns && it.retiredAtWickets == null }
        },
        bowlerRuleBreak(delivery.bowlerId),
        delivery.wicket?.kind?.let { dismissalRuleBreak(it) },
    ).filter { it.mode != RuleMode.OFF }
}

private fun MatchState.deliveryError(delivery: Delivery, nextSeq: Int): DeliveryError? {
    val innings = current
    val batting = innings.battingTeam.players.map { it.id }.toSet()
    val bowling = innings.bowlingTeam.players.map { it.id }.toSet()
    val out = innings.batters.filter { it.isOut }.map { it.player.id }.toSet()
    val crease = setOfNotNull(delivery.strikerId, delivery.nonStrikerId)

    return when {
        isComplete -> DeliveryError.MATCH_OVER
        delivery.seq != nextSeq -> DeliveryError.STALE
        delivery.innings != innings.number -> DeliveryError.WRONG_INNINGS
        delivery.strikerId == delivery.nonStrikerId -> DeliveryError.SAME_BATTER
        // Batting alone is only for the last batter, when the match lets the last man stand.
        delivery.nonStrikerId == null && (!match.rules.lastManStands || innings.canComeIn.any { it.id != delivery.strikerId }) ->
            DeliveryError.NON_STRIKER_MISSING
        !batting.containsAll(crease) -> DeliveryError.BATTER_NOT_IN_TEAM
        crease.any { it in out } -> DeliveryError.BATTER_ALREADY_OUT
        innings.strikerId != null && innings.strikerId != delivery.strikerId -> DeliveryError.WRONG_STRIKER
        innings.nonStrikerId != null && innings.nonStrikerId != delivery.nonStrikerId -> DeliveryError.WRONG_NON_STRIKER
        delivery.bowlerId !in bowling -> DeliveryError.BOWLER_NOT_IN_TEAM
        // Mid-over bowler changes go through MatchEvent.ReplaceBowler. Whether one bowler can bowl two overs
        // in a row is a match rule (ruleBreaks), since small local sides often have to.
        innings.bowlerId != null && innings.bowlerId != delivery.bowlerId -> DeliveryError.OVER_NOT_FINISHED
        delivery.runsOffBat !in 0..7 -> DeliveryError.RUNS_OUT_OF_RANGE
        delivery.zone != null && delivery.runsOffBat == 0 -> DeliveryError.ZONE_WITHOUT_RUNS
        else -> extrasError(delivery, match.rules) ?: wicketError(delivery, bowling)
    }
}

/** English message for API error responses; the app shows its own localised text for [validate]. */
fun MatchState.rejectionReason(delivery: Delivery, nextSeq: Int): String? = validate(delivery, nextSeq)?.message

/** Why [event] can't be recorded next, or null if it can. */
fun MatchState.validate(event: MatchEvent, nextSeq: Int): DeliveryError? {
    val innings = current
    // A fixture without squads reads as two empty innings, all out, so it looks finished; before the start
    // the only questions are whether anything has been played and whether it already has an ending.
    if (event is MatchEvent.EndMatch && event.beforeStart) {
        val played = this.innings.any { it.legalBalls > 0 || it.runs > 0 || it.batters.isNotEmpty() }
        return when {
            event.seq != nextSeq -> DeliveryError.STALE
            result?.ending != null -> DeliveryError.MATCH_OVER
            played -> DeliveryError.END_INVALID
            else -> endError(event)
        }
    }
    return when {
        isComplete -> DeliveryError.MATCH_OVER
        event.seq != nextSeq -> DeliveryError.STALE
        event.innings != innings.number -> DeliveryError.WRONG_INNINGS
        else -> when (event) {
            is MatchEvent.Retire ->
                DeliveryError.BATTER_NOT_AT_CREASE.takeIf { event.playerId != innings.strikerId && event.playerId != innings.nonStrikerId }
            // The batter in can change ends before a new batter walks in to face, e.g. they crossed before a
            // catch: the empty end moves with the swap (#235). With nobody in, or nobody left to come in, there's
            // nothing to swap.
            is MatchEvent.SwapEnds -> DeliveryError.BATTERS_MISSING.takeIf {
                val empty = listOf(innings.strikerId, innings.nonStrikerId).count { it == null }
                empty == 2 || (empty == 1 && innings.canComeIn.isEmpty())
            }
            is MatchEvent.ReplaceBowler -> when {
                innings.bowlerId == null -> DeliveryError.NO_BOWLER_TO_REPLACE
                event.bowlerId != null && innings.bowlingTeam.players.none { it.id == event.bowlerId } -> DeliveryError.BOWLER_NOT_IN_TEAM
                else -> null
            }
            is MatchEvent.Penalty -> DeliveryError.PENALTY_OUT_OF_RANGE.takeIf { event.runs !in 1..10 }
            is MatchEvent.Declare -> event.newBatterId?.let { id ->
                when {
                    innings.battingTeam.players.none { it.id == id } -> DeliveryError.BATTER_NOT_IN_TEAM
                    innings.batters.any { it.player.id == id && it.isOut } -> DeliveryError.BATTER_ALREADY_OUT
                    id == innings.strikerId || id == innings.nonStrikerId -> DeliveryError.SAME_BATTER
                    match.rules.retiredReturnMode == RuleMode.ENFORCE && id in innings.returnBlocked -> DeliveryError.RETIRED_CANNOT_RETURN
                    else -> null
                }
            }
            // Before-start endings were handled above, so this one is during play.
            is MatchEvent.EndMatch -> if (event.beforeStart) DeliveryError.END_INVALID else endError(event)
            is MatchEvent.ReviseTarget -> when {
                event.overs !in 1..match.oversPerInnings || event.overs * 6 < innings.legalBalls -> DeliveryError.REVISED_OVERS_INVALID
                // The first innings has no target to revise; the chase must have one.
                (innings.number == 1) != (event.target == null) -> DeliveryError.REVISED_TARGET_INVALID
                event.target != null && event.target !in 1..MAX_TARGET -> DeliveryError.REVISED_TARGET_INVALID
                else -> null
            }
        }
    }
}

/** English message for API error responses. */
fun MatchState.rejectionReason(event: MatchEvent, nextSeq: Int): String? = validate(event, nextSeq)?.message

/**
 * Before a ball is bowled a match can be a walkover or called off; once play has started it can be abandoned or
 * conceded. A walkover or concession needs a winner, an abandonment can't have one.
 */
private fun endError(event: MatchEvent.EndMatch): DeliveryError? {
    val allowed = if (event.beforeStart) setOf(MatchEnding.WALKOVER, MatchEnding.ABANDONED) else setOf(MatchEnding.CONCEDED, MatchEnding.ABANDONED)
    return when {
        event.ending !in allowed -> DeliveryError.END_INVALID
        (event.ending == MatchEnding.ABANDONED) != (event.winner == null) -> DeliveryError.END_INVALID
        else -> null
    }
}

private fun extrasError(delivery: Delivery, rules: MatchRules): DeliveryError? {
    val extra = delivery.extra
    if (delivery.isWideOrNoBall &&
        (delivery.extraPenalty != rules.penalty(extra!!) || delivery.countsAsBall != rules.countsAsBall(extra))
    ) {
        return DeliveryError.EXTRA_NOT_PER_RULES
    }
    val penalty = delivery.extraPenalty
    return when (extra) {
        null -> DeliveryError.EXTRA_RUNS_ON_LEGAL_BALL.takeIf { delivery.extraRuns != 0 }
        ExtraType.WIDE -> DeliveryError.INVALID_WIDE.takeIf { delivery.runsOffBat != 0 || delivery.extraRuns !in penalty..penalty + 4 }
        // Runs off the bat, or byes or leg byes, which count as no-ball extras; not both.
        ExtraType.NO_BALL -> DeliveryError.INVALID_NO_BALL.takeIf {
            delivery.extraRuns !in penalty..penalty + 4 || (delivery.extraRuns > penalty && delivery.runsOffBat != 0)
        }
        ExtraType.BYE, ExtraType.LEG_BYE ->
            DeliveryError.INVALID_BYES.takeIf { delivery.runsOffBat != 0 || delivery.extraRuns !in 1..4 }
    } ?: DeliveryError.EXTRA_NOT_PER_RULES.takeIf { !delivery.isWideOrNoBall && delivery.countsAsBall }
}

private fun wicketError(delivery: Delivery, bowling: Set<String>): DeliveryError? {
    val wicket = delivery.wicket ?: return null
    val kind = wicket.kind
    return when {
        wicket.playerOutId != delivery.strikerId && wicket.playerOutId != delivery.nonStrikerId ->
            DeliveryError.OUT_PLAYER_NOT_AT_CREASE
        kind.strikerOnly && wicket.playerOutId != delivery.strikerId -> DeliveryError.ONLY_STRIKER_CAN_BE_OUT
        !kind.possibleOn(delivery.extra) -> DeliveryError.DISMISSAL_NOT_POSSIBLE_ON_EXTRA
        !kind.allowsRuns && delivery.runsRun > 0 -> DeliveryError.NO_RUNS_ON_DISMISSAL
        wicket.fielderId != null && !kind.hasFielder -> DeliveryError.FIELDER_NOT_ALLOWED
        wicket.fielderId != null && wicket.fielderId !in bowling -> DeliveryError.FIELDER_NOT_IN_TEAM
        else -> null
    }
}

enum class DeliveryError(val message: String) {
    MATCH_OVER("This match is already over"),
    END_INVALID("That isn't a way this match can end"),
    STALE("The scorecard changed. Refresh and try again"),
    WRONG_INNINGS("That ball is for the wrong innings"),
    SAME_BATTER("Striker and non-striker must be different players"),
    BATTER_NOT_IN_TEAM("Both batters must be from the batting side"),
    BATTER_ALREADY_OUT("That batter is already out"),
    WRONG_STRIKER("Wrong striker for this ball"),
    WRONG_NON_STRIKER("Wrong non-striker for this ball"),
    BOWLER_NOT_IN_TEAM("The bowler must be from the fielding side"),
    OVER_NOT_FINISHED("The over isn't finished yet"),
    RUNS_OUT_OF_RANGE("Runs off the bat must be between 0 and 7"),
    EXTRA_RUNS_ON_LEGAL_BALL("A legal ball can't have extra runs"),
    INVALID_WIDE("A wide is its penalty plus up to 4 runs, with nothing off the bat"),
    INVALID_NO_BALL("A no-ball is the match's penalty plus runs off the bat or up to 4 byes, not both"),
    EXTRA_NOT_PER_RULES("That extra doesn't match this match's rules"),
    NON_STRIKER_MISSING("Pick a non-striker. Only the last batter can bat alone, and only if the match allows it"),
    INVALID_BYES("Byes and leg byes are 1–4 runs with nothing off the bat"),
    OUT_PLAYER_NOT_AT_CREASE("Only a batter at the crease can be out"),
    ONLY_STRIKER_CAN_BE_OUT("Only the striker can be out that way"),
    DISMISSAL_NOT_POSSIBLE_ON_EXTRA("That dismissal isn't possible on this kind of ball"),
    NO_RUNS_ON_DISMISSAL("No runs count on that dismissal"),
    FIELDER_NOT_ALLOWED("That dismissal doesn't have a fielder"),
    FIELDER_NOT_IN_TEAM("The fielder must be from the fielding side"),
    BATTER_NOT_AT_CREASE("That batter isn't at the crease"),
    BATTERS_MISSING("Pick both batters first"),
    NO_BOWLER_TO_REPLACE("Nobody is bowling yet"),
    PENALTY_OUT_OF_RANGE("Penalty runs must be between 1 and 10"),
    REVISED_OVERS_INVALID("Revised overs must be no more than the match's and no fewer than already bowled"),
    REVISED_TARGET_INVALID("Only the chase has a target, and it needs one"),
    ZONE_WITHOUT_RUNS("Only a shot with runs off the bat goes on the wagon wheel"),

    // Match rules; these apply only as strictly as the scorer set them.
    RETIRED_CANNOT_RETURN("The match rules don't let that retired batter back in yet"),
    MUST_RETIRE("A batter has reached the retirement score and must retire"),
    BOWLER_OVER_LIMIT("That bowler has bowled all their overs"),
    CONSECUTIVE_OVERS("That bowler bowled the previous over"),
    NOT_OUT_ON_FREE_HIT("It's a free hit: the batter can't be out that way"),
}

/** Highest revised target the app accepts; a sanity bound, not a cricket rule. */
const val MAX_TARGET = 999

/** The match row with its denormalised summary, status and result refreshed from [state]. */
fun Match.withScore(state: MatchState): Match = copy(
    scoreSummary = state.scoreSummary,
    // A fixture stays scheduled until it's started; once a ball is bowled it can't be.
    status = when {
        state.isComplete -> MatchStatus.COMPLETED
        status == MatchStatus.SCHEDULED -> MatchStatus.SCHEDULED
        else -> MatchStatus.IN_PROGRESS
    },
    result = state.result,
    // An innings that never got going when the match was called off has no score to show.
    innings = state.innings.filter { state.result?.ending == null || it.legalBalls > 0 || it.runs > 0 }.map {
        InningsScore(it.battingSide, it.runs, it.wickets, it.legalBalls, it.target, it.maxBalls, allOut = it.wickets >= it.allOutWickets)
    },
)
