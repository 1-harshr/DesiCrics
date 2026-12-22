package com.harsh.desicrics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.DismissalKind
import com.harsh.desicrics.model.FixtureInfo
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.Stage
import com.harsh.desicrics.model.MatchRules
import com.harsh.desicrics.model.RetiredReturn
import com.harsh.desicrics.model.RuleMode
import com.harsh.desicrics.model.MatchEnding
import com.harsh.desicrics.model.MatchEvent
import com.harsh.desicrics.model.Player
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.model.Wicket
import com.harsh.desicrics.scoring.ScoringEngine
import com.harsh.desicrics.scoring.withScore
import com.harsh.desicrics.ui.match.MatchActions
import com.harsh.desicrics.ui.match.MatchContent
import com.harsh.desicrics.ui.match.MatchUiState
import com.harsh.desicrics.model.ExtraType
import kotlin.test.assertEquals
import com.harsh.desicrics.ui.match.Selection
import com.harsh.desicrics.ui.match.ScoringError
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.annotation.Config

/** The match screen's own behaviour: which tab it opens on, and what each shows. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class MatchScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun setUp() {
        startKoin { modules(module { single { ApiConfig("http://localhost") } }) }
    }

    @After
    fun tearDown() = stopKoin()

    private val strikers = Team("Andheri Strikers", listOf("Rohan", "Aarav", "Kabir").mapIndexed { i, n -> Player("a$i", n) })
    private val royals = Team("Powai XI", listOf("Esha", "Farhan", "Gaurav").mapIndexed { i, n -> Player("b$i", n) })
    private var declared = 0
    /** Wickets the screen recorded, as (dismissal, runs, ball, runs as). */
    private val wickets = mutableListOf<List<Any?>>()
    private val actions = MatchActions(
        {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _, _ -> },
        { kind, _, _, runs, ball, runsAs -> wickets += listOf(kind, runs, ball, runsAs) }, {}, {}, { _, _ -> }, {}, {}, { _, _ -> }, { _, _ -> }, { declared++ }, { _, _ -> }, {}, {})

    /** Two balls into the first innings, scored by this phone. */
    private fun live(): MatchUiState {
        val base = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "me")
        val deliveries = listOf(Delivery(0, 1, "a0", "a1", "b0", runsOffBat = 4), Delivery(1, 1, "a0", "a1", "b0", runsOffBat = 1))
        val match = base.withScore(ScoringEngine.compute(base, deliveries))
        return MatchUiState(loading = false, match = match, deliveries = deliveries, state = ScoringEngine.compute(match, deliveries), isScorer = true)
    }

    /** Two balls, then Powai concede: finished, watched by someone who isn't scoring it. */
    private fun finished(): MatchUiState {
        val base = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "someone")
        val deliveries = listOf(Delivery(0, 1, "a0", "a1", "b0", runsOffBat = 4), Delivery(1, 1, "a0", "a1", "b0", runsOffBat = 1))
        val events = listOf(MatchEvent.EndMatch(2, 1, MatchEnding.CONCEDED, winner = TeamSide.A))
        val match = base.withScore(ScoringEngine.compute(base, deliveries, events))
        return MatchUiState(loading = false, match = match, deliveries = deliveries, events = events, state = ScoringEngine.compute(match, deliveries, events))
    }

    @Test
    fun finishedMatchOpensOnItsScorecardAndLiveShowsTheResult() {
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(finished(), actions) } }
        val result = "Andheri Strikers won · Powai XI conceded"
        // The scorecard, under the scoreboard's result line.
        compose.onAllNodesWithText("not out").fetchSemanticsNodes().isNotEmpty().let { check(it) }
        compose.onAllNodesWithText(result).assertCountEquals(1)

        compose.onNodeWithText("Live").performClick()
        compose.onAllNodesWithText(result).assertCountEquals(2)
        compose.onAllNodesWithText("Only the scorer", substring = true).assertCountEquals(0)
    }

    @Test
    fun declaringAsksFirst() {
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(live(), actions) } }
        compose.onNodeWithContentDescription("Match options").performClick()
        compose.onNodeWithText("Declare").performClick()
        compose.onNodeWithText("Declare the innings?").assertExists()
        check(declared == 0)

        compose.onNodeWithText("Cancel").performClick()
        compose.onAllNodesWithText("Declare the innings?").assertCountEquals(0)
        check(declared == 0)

        compose.onNodeWithContentDescription("Match options").performClick()
        compose.onNodeWithText("Declare").performClick()
        // The options sheet has gone, so the only Declare left is the dialog's button.
        compose.onNodeWithText("Declare the innings?").assertExists()
        compose.onNodeWithText("Declare").performClick()
        check(declared == 1)
    }

    @Test
    fun aStumpingOffAWideIsRecordedAsAWide() {
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(live(), actions) } }
        compose.onNodeWithText("OUT").performClick()
        compose.onNodeWithText("Wide").performClick()
        compose.onNodeWithText("Stumped").performClick()
        compose.onNodeWithText("Out").performClick()
        assertEquals(listOf(listOf<Any?>(DismissalKind.STUMPED, 0, ExtraType.WIDE, null)), wickets)
    }

    @Test
    fun runsBeforeARunOutCanBeByes() {
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(live(), actions) } }
        compose.onNodeWithText("OUT").performClick()
        compose.onNodeWithText("Run out").performClick()
        // The chip in the sheet, not the run pad's key behind it.
        compose.onAllNodes(hasText("1") and hasClickAction()).onLast().performClick()
        compose.onNodeWithText("Byes").performClick()
        compose.onNodeWithText("Out").performClick()
        assertEquals(listOf(listOf<Any?>(DismissalKind.RUN_OUT, 1, null, ExtraType.BYE)), wickets)
    }

    /** Off a no-ball the runs are off the bat or byes, as on the No-ball sheet; leg byes aren't offered (#236). */
    @Test
    fun runsBeforeARunOutOffANoBallAreByesNotLegByes() {
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(live(), actions) } }
        compose.onNodeWithText("OUT").performClick()
        compose.onNodeWithText("Run out").performClick()
        compose.onAllNodes(hasText("1") and hasClickAction()).onLast().performClick()
        compose.onNodeWithText("Leg byes").performClick()
        compose.onNodeWithText("No-ball").performClick()
        compose.onAllNodesWithText("Leg byes").assertCountEquals(0)
        compose.onNodeWithText("Out").performClick()
        assertEquals(listOf(listOf<Any?>(DismissalKind.RUN_OUT, 1, ExtraType.NO_BALL, ExtraType.BYE)), wickets)
    }

    @Test
    fun wicketSheetAndItsChoicesSurviveARotation() {
        var wicket: List<Any?>? = null
        val actions = MatchActions(
            {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _, _ -> },
            { kind, out, fielder, runs, ball, runsAs -> wicket = listOf(kind, out, fielder, runs, ball, runsAs) },
            {}, {}, { _, _ -> }, {}, {}, { _, _ -> }, { _, _ -> }, {}, { _, _ -> }, {}, {},
        )
        val restore = StateRestorationTester(compose)
        restore.setContent { DesiTheme(reduceMotion = true) { MatchContent(live(), actions) } }
        compose.onNodeWithText("OUT").performClick()
        compose.onNodeWithText("Run out").performClick()
        // The non-striker is also on the crease card behind the sheet; the sheet's is the last one.
        compose.onAllNodesWithText("Aarav").onLast().performClick()
        compose.onNodeWithText("Farhan").performClick()

        restore.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Wicket").assertExists()
        compose.onNodeWithText("Out").performClick()
        check(wicket == listOf(DismissalKind.RUN_OUT, "a1", "b1", 0, null, null)) { "Recorded $wicket" }
    }

    /** Saving an open extras sheet crashed the app on a rotation or going to the background (#233). */
    @Test
    fun noBallSheetAndItsByesChoiceSurviveARotation() {
        var extra: List<Any?>? = null
        val actions = MatchActions(
            {}, {}, {}, {}, { _, _ -> }, {}, {}, { type, runs, byes, _ -> extra = listOf(type, runs, byes) },
            { _, _, _, _, _, _ -> }, {}, {}, { _, _ -> }, {}, {}, { _, _ -> }, { _, _ -> }, {}, { _, _ -> }, {}, {},
        )
        val restore = StateRestorationTester(compose)
        restore.setContent { DesiTheme(reduceMotion = true) { MatchContent(live(), actions) } }
        compose.onNodeWithText("Nb").performClick()
        compose.onNodeWithText("Byes").performClick()

        restore.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("The runs were").assertExists()
        compose.onNodeWithText("Nb+1").performClick()
        assertEquals(listOf<Any?>(ExtraType.NO_BALL, 1, true), extra)
    }

    @Test
    fun bowlerSheetOpensAgainWhenTheOverEndsAgainAfterAnUndo() {
        val base = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "me")
        val over = List(6) { Delivery(it, 1, "a0", "a1", "b0") }
        val match = base.withScore(ScoringEngine.compute(base, over))
        val overDone = MatchUiState(loading = false, match = match, deliveries = over, state = ScoringEngine.compute(match, over), isScorer = true)
        var ui by mutableStateOf(overDone)
        val actions = MatchActions(
            {}, {}, {}, { ui = ui.copy(selection = Selection(bowlerId = it)) }, { _, _ -> }, {}, {}, { _, _, _, _ -> }, { _, _, _, _, _, _ -> },
            {}, {}, { _, _ -> }, {}, {}, { _, _ -> }, { _, _ -> }, {}, { _, _ -> }, {}, {},
        )
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(ui, actions) } }
        compose.onNodeWithText("Who's bowling?").assertExists()
        compose.onNodeWithText("Farhan").performClick()
        compose.onAllNodesWithText("Who's bowling?").assertCountEquals(0)

        // The next ball and then the over's last ball are undone, and that last ball is scored again:
        // the same gap, before the same ball, comes back.
        ui = overDone
        compose.onNodeWithText("Who's bowling?").assertExists()
    }

    @Test
    fun undoingARetirementSaysWhoRetired() {
        val events = listOf(MatchEvent.Retire(2, 1, "a0", out = false))
        val ui = live().let { it.copy(events = events, state = ScoringEngine.compute(it.match!!, it.deliveries, events)) }
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(ui, actions) } }
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("Rohan retired hurt").assertExists()
    }

    @Test
    fun retiringTheLastBatterAsksBeforeEndingTheInnings() {
        // Two batters, both in, and retired batters can't come back: retiring either ends the innings.
        val pair = Team("Tigers", listOf(Player("t0", "Dinesh"), Player("t1", "Mohit")))
        val rules = MatchRules(retiredReturn = RetiredReturn.NEVER, retiredReturnMode = RuleMode.ENFORCE)
        val base = Match("m", "me", 0, pair, royals, 5, TeamSide.A, TossDecision.BAT, rules = rules, scorerUid = "me")
        val deliveries = listOf(Delivery(0, 1, "t0", "t1", "b0", runsOffBat = 4))
        val match = base.withScore(ScoringEngine.compute(base, deliveries))
        val ui = MatchUiState(loading = false, match = match, deliveries = deliveries, state = ScoringEngine.compute(match, deliveries), isScorer = true)
        check(ui.retireEndsInnings("t0", out = false))
        check(!live().retireEndsInnings("a0", out = false)) { "Kabir is still to bat" }

        val retired = mutableListOf<Pair<String, Boolean>>()
        val actions = MatchActions(
            {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _, _ -> }, { _, _, _, _, _, _ -> },
            {}, {}, { id, out -> retired += id to out }, {}, {}, { _, _ -> }, { _, _ -> }, {}, { _, _ -> }, {}, {},
        )
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(ui, actions) } }
        compose.onNodeWithText("Dinesh").performClick()
        compose.onNodeWithText("Retired hurt").performClick()
        compose.onNodeWithText("No one is left to bat, so this ends the Tigers innings at 4/0.").assertExists()
        check(retired.isEmpty())
        compose.onNodeWithText("Retired hurt").performClick()
        check(retired == listOf("t0" to false)) { "Retired $retired" }
    }

    @Test
    fun padKeysReadAsButtonsWithTheirFullNames() {
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(live(), actions) } }
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        listOf("Wide", "No-ball", "Bye", "Leg bye", "Out").forEach { compose.onNodeWithContentDescription(it).assert(button) }
        compose.onNodeWithText("6").assert(button)
    }

    @Test
    fun followersSeeANewBatterComingRatherThanTheScorersButton() {
        val base = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "someone")
        val deliveries = listOf(Delivery(0, 1, "a0", "a1", "b0", wicket = Wicket(DismissalKind.BOWLED, "a0")))
        val match = base.withScore(ScoringEngine.compute(base, deliveries))
        val ui = MatchUiState(loading = false, match = match, deliveries = deliveries, state = ScoringEngine.compute(match, deliveries))
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(ui, actions) } }
        compose.onNodeWithText("New batter coming in").assertExists()
        compose.onAllNodesWithText("Choose the striker").assertCountEquals(0)
    }

    @Test
    fun theBowlerIsntOfferedAsKeeperForAStumping() {
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(live(), actions) } }
        compose.onNodeWithText("OUT").performClick()
        // Esha is bowling: on the crease card, and a fielder who can take a catch.
        compose.onNodeWithText("Caught").performClick()
        compose.onAllNodesWithText("Esha").assertCountEquals(2)
        compose.onNodeWithText("Stumped").performClick()
        compose.onAllNodesWithText("Esha").assertCountEquals(1)
        compose.onNodeWithText("Farhan").assertExists()
    }

    @Test
    fun aLiveFixtureSaysWhichTournamentAndStageAndLinksToIt() {
        val opened = mutableListOf<String>()
        val actions = MatchActions(
            {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _, _, _ -> }, { _, _, _, _, _, _ -> },
            {}, {}, { _, _ -> }, {}, {}, { _, _ -> }, { _, _ -> }, {}, { _, _ -> }, {}, {},
            onOpenTournament = { opened += it },
        )
        val ui = live().let {
            val match = it.match!!.copy(fixture = FixtureInfo("t1", Stage.SEMIFINAL, round = 3, number = 1))
            it.copy(match = match, state = ScoringEngine.compute(match, it.deliveries), isScorer = false, tournamentName = "Monsoon Knockout Cup")
        }
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(ui, actions) } }
        compose.onNodeWithText("Semi-final · Monsoon Knockout Cup").performClick()
        check(opened == listOf("t1")) { "Opened $opened" }
    }

    @Test
    fun aRefusedReopenSaysWhyOnTheFinishedMatch() {
        // The scorer tried to reopen a tournament fixture whose next round has started (#74).
        val refused = finished().let { it.copy(match = it.match!!.copy(scorerUid = "me"), isScorer = true, error = ScoringError.NextRoundStarted) }
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(refused, actions) } }
        compose.onNodeWithText("Live").performClick()
        compose.onNodeWithText("The next round has already started", substring = true).assertExists()
    }
}
