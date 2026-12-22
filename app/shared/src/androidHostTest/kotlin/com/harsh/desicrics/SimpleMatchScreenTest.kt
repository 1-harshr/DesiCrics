package com.harsh.desicrics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.simple.SimpleMatchActions
import com.harsh.desicrics.simple.SimpleMatchContent
import com.harsh.desicrics.simple.SimplePreviewActions
import com.harsh.desicrics.simple.simplePreviewUi
import com.harsh.desicrics.ui.match.MatchUiState
import com.harsh.desicrics.ui.match.Selection
import com.harsh.desicrics.model.DismissalKind
import com.harsh.desicrics.model.ExtraType
import com.harsh.desicrics.model.MatchRules
import com.harsh.desicrics.model.Wicket
import com.harsh.desicrics.model.RuleMode
import com.harsh.desicrics.scoring.ScoringEngine
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Simple mode's match screen: what the scorer sees and can do between balls. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SimpleMatchScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun setUp() {
        startKoin { modules(module { single { ApiConfig("http://localhost") } }) }
    }

    @After
    fun tearDown() = stopKoin()

    /** Openers picked but no ball bowled yet: they show straight away, not "Pick" (#86). */
    @Test
    fun pickedOpenersShowBeforeTheFirstBall() {
        val ui = simplePreviewUi(emptyList()).copy(selection = Selection(strikerId = "a0", nonStrikerId = "a1", bowlerId = "b0"))
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(ui, SimplePreviewActions) } }
        compose.onNodeWithText("Rohan *").assertExists()
        compose.onNodeWithText("Aarav").assertExists()
        compose.onNodeWithText("Dev").assertExists()
    }

    private var undos = 0
    private var swaps = 0
    private var shares = 0
    private var backs = 0
    private val replaced = mutableListOf<String>()
    private val retired = mutableListOf<String>()
    private val wickets = mutableListOf<List<Any?>>()
    private val actions = SimpleMatchActions(
        onBack = { backs++ }, onStriker = {}, onNonStriker = {}, onBowler = {}, onReplaceBowler = { replaced += it }, onSwapEnds = { swaps++ }, onRetire = { retired += it },
        onRuns = {}, onExtra = {}, onWicket = { kind, out, runs, ball -> wickets += listOf(kind, out, runs, ball) }, onUndo = { undos++ }, onDismissError = {}, onRetry = {}, onRecordPending = {}, onDropPending = {}, onShare = { shares++ },
    )

    /** Undo names the ball and asks before taking it back (#88). */
    @Test
    fun undoAsksFirstAndNamesTheBall() {
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(simplePreviewUi(), actions) } }
        compose.onNodeWithText("Undo").performClick()
        assertEquals(0, undos)
        // The last of five balls: Rohan takes a single off Dev.
        compose.onNodeWithText("0.5 · Dev to Rohan, 1 run").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(0, undos)
        compose.onNodeWithText("0.5 · Dev to Rohan, 1 run").assertDoesNotExist()
        compose.onNodeWithText("Undo").performClick()
        compose.onAllNodesWithText("Undo").filter(hasClickAction())[1].performClick()
        assertEquals(1, undos)
    }

    /** A wrong opener can be changed before the first ball, and the openers can swap ends (#89). */
    @Test
    fun aPickedBatterCanBeChangedOrSwapped() {
        val ui = simplePreviewUi(emptyList()).copy(selection = Selection(strikerId = "a0", nonStrikerId = "a1", bowlerId = "b0"))
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(ui, actions) } }
        compose.onNodeWithText("Rohan *").performClick()
        compose.onNodeWithText("Change batter").performClick()
        compose.onNodeWithText("Who's on strike?").assertExists()
        compose.onNodeWithText("Kabir").assertExists()
    }

    @Test
    fun battersInPlayCanSwapEndsButNotBeChanged() {
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(simplePreviewUi(), actions) } }
        compose.onNodeWithText("Aarav *").performClick()
        compose.onNodeWithText("Change batter").assertDoesNotExist()
        compose.onNodeWithText("Swap ends").performClick()
        assertEquals(1, swaps)
    }

    @Test
    fun theBowlerCanBeChanged() {
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(simplePreviewUi(), actions) } }
        compose.onNodeWithText("Dev").performClick()
        compose.onNodeWithText("Change bowler").assertExists()
        compose.onNodeWithText("Esha").performClick()
        assertEquals(listOf("b1"), replaced)
    }

    /** Dev bowled the first over of a match where nobody bowls two in a row: the picker leaves him out (#159). */
    @Test
    fun theBowlerPickerFollowsTheMatchRules() {
        val base = simplePreviewUi(listOf(1, 1, 1, 1, 1, 1))
        val match = base.match!!.copy(rules = MatchRules(consecutiveOversMode = RuleMode.ENFORCE))
        val ui = base.copy(match = match, state = ScoringEngine.compute(match, base.deliveries, emptyList()))
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(ui, actions) } }
        // The picker opens by itself at the end of the over.
        compose.onNodeWithText("Who's bowling?").assertExists()
        compose.onNodeWithText("Esha").assertExists()
        compose.onNodeWithText("Dev").assertDoesNotExist()
    }

    @Test
    fun aWarnedRuleIsNotedNextToTheBowler() {
        val base = simplePreviewUi(listOf(1, 1, 1, 1, 1, 1))
        val match = base.match!!.copy(rules = MatchRules(consecutiveOversMode = RuleMode.WARN))
        val ui = base.copy(match = match, state = ScoringEngine.compute(match, base.deliveries, emptyList()))
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(ui, actions) } }
        compose.onNodeWithText("Bowled the last over").assertExists()
    }

    /** A batter the rules send off at a score can be retired, or no ball could be scored (#159). */
    @Test
    fun aBatterAtTheRetirementScoreCanRetire() {
        val base = simplePreviewUi(listOf(6, 0))
        val match = base.match!!.copy(rules = MatchRules(retireAtRuns = 5, retireAtMode = RuleMode.ENFORCE))
        val ui = base.copy(match = match, state = ScoringEngine.compute(match, base.deliveries, emptyList()))
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(ui, actions) } }
        compose.onNodeWithText("Reached 5 · must retire").assertExists()
        // Rohan hit a six, then Aarav faced a dot: Rohan's at the other end.
        compose.onNodeWithText("Rohan").performClick()
        compose.onNodeWithText("Retired not out").performClick()
        assertEquals(listOf("a0"), retired)
    }

    /** A stumping off a wide is a wide, not a legal ball (#85). */
    @Test
    fun aStumpingOffAWideIsRecordedAsAWide() {
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(simplePreviewUi(), actions) } }
        compose.onNodeWithText("OUT").performClick()
        compose.onNodeWithText("Wide").performClick()
        compose.onNodeWithText("Stumped").performClick()
        compose.onNodeWithText("Out").performClick()
        // Aarav is on strike after Rohan's single off the fifth ball.
        assertEquals(listOf(listOf<Any?>(DismissalKind.STUMPED, "a1", 0, ExtraType.WIDE)), wickets)
    }

    /** The single they completed before the run out counts (#85). */
    @Test
    fun runsCompletedBeforeARunOutCount() {
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(simplePreviewUi(), actions) } }
        compose.onNodeWithText("OUT").performClick()
        compose.onNodeWithText("Run out").performClick()
        compose.onNodeWithText("Runs completed before the wicket").assertExists()
        // The chip in the sheet, not the run pad's key behind it.
        compose.onAllNodes(hasText("1") and hasClickAction()).onLast().performClick()
        compose.onNodeWithText("Out").performClick()
        assertEquals(listOf(listOf<Any?>(DismissalKind.RUN_OUT, "a1", 1, null)), wickets)
    }

    /** Turning the phone keeps the Wicket sheet open with its choices so far (#237). */
    @Test
    fun theWicketSheetAndItsChoicesSurviveARotation() {
        val restore = StateRestorationTester(compose)
        restore.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(simplePreviewUi(), actions) } }
        compose.onNodeWithText("OUT").performClick()
        compose.onNodeWithText("No-ball").performClick()
        compose.onNodeWithText("Run out").performClick()
        // Rohan is the non-striker; the sheet's chip is the last of his names on screen.
        compose.onAllNodesWithText("Rohan").onLast().performClick()
        compose.onAllNodes(hasText("1") and hasClickAction()).onLast().performClick()

        restore.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Out").performClick()
        assertEquals(listOf(listOf<Any?>(DismissalKind.RUN_OUT, "a0", 1, ExtraType.NO_BALL)), wickets)
    }

    /** The Undo question stays up when the phone turns (#237). */
    @Test
    fun theUndoQuestionSurvivesARotation() {
        val restore = StateRestorationTester(compose)
        restore.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(simplePreviewUi(), actions) } }
        compose.onNodeWithText("Undo").performClick()

        restore.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("0.5 · Dev to Rohan, 1 run").assertExists()
        compose.onAllNodesWithText("Undo").filter(hasClickAction())[1].performClick()
        assertEquals(1, undos)
    }

    /** After an undo, the same gap scored again opens its picker again, as it did the first time (#187). */
    @Test
    fun thePickerOpensAgainAfterAnUndoAndRescore() {
        val overDone = simplePreviewUi(listOf(1, 1, 1, 1, 1, 1))
        // The next bowler picked, then that pick and the last ball undone: everyone's in again.
        val undone = simplePreviewUi(listOf(1, 1, 1, 1, 1))
        var ui by mutableStateOf(overDone)
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(ui, actions) } }
        compose.onNodeWithText("Who's bowling?").assertExists()
        compose.onNodeWithText("Esha").performClick()
        compose.onNodeWithText("Who's bowling?").assertDoesNotExist()
        ui = undone
        compose.waitForIdle()
        // The sixth ball scored again.
        ui = overDone
        compose.onNodeWithText("Who's bowling?").assertExists()
    }

    /** On a phone held sideways the screen scrolls, so OUT and Undo can still be reached (#189). */
    @Test
    @Config(qualifiers = "w891dp-h411dp-xxhdpi")
    fun everyKeyCanBeReachedInLandscape() {
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(simplePreviewUi(), actions) } }
        compose.onNodeWithText("Undo").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("OUT").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("How out?").assertExists()
    }

    /** A batter who was out reads as out in the summary, not as still batting (#190). */
    @Test
    fun theSummarySaysHowEachBatterGotOut() {
        val ui = simplePreviewUi(listOf(6, 0, 0, 0, 0, 0))
        val match = ui.match!!.copy(oversPerInnings = 1)
        val chase = ui.deliveries.first().copy(innings = 2, strikerId = "b0", nonStrikerId = "b1", bowlerId = "a2")
        val deliveries = ui.deliveries + listOf(
            chase.copy(seq = 6, runsOffBat = 4),
            chase.copy(seq = 7, runsOffBat = 0, wicket = Wicket(DismissalKind.BOWLED, "b0")),
            chase.copy(seq = 8, strikerId = "b2", runsOffBat = 4),
        )
        val done = ui.copy(match = match, deliveries = deliveries, state = ScoringEngine.compute(match, deliveries, emptyList()))
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(done, actions) } }
        compose.onNodeWithText("b Kabir").assertExists()
        compose.onAllNodesWithText("not out").assertCountEquals(3)
        compose.onAllNodesWithText("Batting").assertCountEquals(0)
    }

    /** A 6-run first innings, then a one-over chase won with two fours. */
    private fun finished(): MatchUiState {
        val ui = simplePreviewUi(listOf(6, 0, 0, 0, 0, 0))
        val match = ui.match!!.copy(oversPerInnings = 1)
        val deliveries = ui.deliveries + listOf(4, 4).mapIndexed { i, r ->
            ui.deliveries.first().copy(seq = 6 + i, innings = 2, strikerId = "b0", nonStrikerId = "b1", bowlerId = "a2", runsOffBat = r)
        }
        return ui.copy(match = match, deliveries = deliveries, state = ScoringEngine.compute(match, deliveries, emptyList()))
    }

    /** A finished match sums up each innings and offers Done and Share, not just Undo (#87). */
    @Test
    fun aFinishedMatchShowsASummaryWithDoneAndShare() {
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(finished(), actions) } }
        // Top batter and bowler of each innings.
        compose.onNodeWithText("Rohan").assertExists()
        // Dev bowled the first innings and opened the chase.
        compose.onAllNodesWithText("Dev").assertCountEquals(2)
        compose.onNodeWithText("8 (2)").assertExists()
        compose.onNodeWithText("Kabir").assertExists()
        compose.onNodeWithText("Share the result").performScrollTo().performClick()
        assertEquals(1, shares)
        compose.onNodeWithText("Done").performScrollTo().performClick()
        assertEquals(1, backs)
        assertEquals(0, undos)
    }
}
