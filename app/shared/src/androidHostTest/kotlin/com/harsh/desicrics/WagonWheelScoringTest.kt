package com.harsh.desicrics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.ExtraType
import com.harsh.desicrics.model.FieldZone
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchRules
import com.harsh.desicrics.model.Player
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.scoring.ScoringEngine
import com.harsh.desicrics.scoring.withScore
import com.harsh.desicrics.ui.match.MatchActions
import com.harsh.desicrics.ui.match.MatchContent
import com.harsh.desicrics.ui.match.MatchUiState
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

/** With the wagon wheel on, runs ask where the ball went; the field never sits on the scoring pad. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class WagonWheelScoringTest {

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

    /** Every ball the screen recorded, as (runs, zone). */
    private val recorded = mutableListOf<Pair<Int, FieldZone?>>()

    /** Every no-ball the screen recorded, as (runs, byes, zone). */
    private val noBalls = mutableListOf<Triple<Int, Boolean, FieldZone?>>()
    private var ui by mutableStateOf(MatchUiState())

    /** One ball in, scored by this phone; each ball the screen records is added, so the screen moves on. */
    private fun score(rules: MatchRules) {
        val base = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, rules = rules, scorerUid = "me")
        fun uiFor(deliveries: List<Delivery>): MatchUiState {
            val match = base.withScore(ScoringEngine.compute(base, deliveries))
            return MatchUiState(loading = false, match = match, deliveries = deliveries, state = ScoringEngine.compute(match, deliveries), isScorer = true)
        }
        ui = uiFor(listOf(Delivery(0, 1, "a0", "a1", "b0", runsOffBat = 1)))
        val actions = MatchActions(
            {}, {}, {}, {},
            onRuns = { runs, zone ->
                recorded += runs to zone
                ui = uiFor(ui.deliveries + Delivery(ui.nextSeq, 1, ui.strikerId!!, ui.nonStrikerId, "b0", runsOffBat = runs, zone = zone))
            },
            {}, {},
            { type, runs, byes, zone -> if (type == ExtraType.NO_BALL) noBalls += Triple(runs, byes, zone) },
            { _, _, _, _, _, _ -> },
            onUndo = { ui = uiFor(ui.deliveries.dropLast(1)) },
            {}, { _, _ -> }, {}, {}, { _, _ -> }, { _, _ -> }, {}, { _, _ -> }, {}, {},
        )
        compose.setContent { DesiTheme(reduceMotion = true) { MatchContent(ui, actions) } }
    }

    /** The field in the "where did it go" sheet: the node offering a custom action per part of the field. */
    private val sheetField = SemanticsMatcher("offers the field's parts") { node ->
        node.config.getOrElseNullable(SemanticsActions.CustomActions) { null }?.any { it.label == "Cover" } == true
    }

    private fun tapZone(name: String) {
        val action = compose.onNode(sheetField).fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == name }
        compose.runOnIdle { action.action() }
    }

    private fun tapKey(label: String) = compose.onAllNodes(hasText(label) and hasClickAction()).onFirst().performClick()

    @Test
    fun theFieldIsNotOnTheScoringPad() {
        score(MatchRules.Relaxed)
        compose.onNode(sheetField).assertDoesNotExist()
    }

    @Test
    fun runsAskWhereTheBallWentAndTakeThePickedZone() {
        score(MatchRules.Relaxed)
        tapKey("4")
        assertEquals(0, recorded.size)
        tapZone("Cover")
        assertEquals<List<Pair<Int, FieldZone?>>>(listOf(4 to FieldZone.COVER), recorded)
    }

    @Test
    fun skipScoresTheRunsWithoutAZone() {
        score(MatchRules.Relaxed)
        tapKey("2")
        compose.onNodeWithText("Skip").performClick()
        assertEquals<List<Pair<Int, FieldZone?>>>(listOf(2 to null), recorded)
    }

    @Test
    fun closingTheSheetStillScoresTheRuns() {
        score(MatchRules.Relaxed)
        tapKey("3")
        // The scrim's own close action: a tap at its centre would land on the field in the sheet.
        compose.onNodeWithContentDescription("Close sheet").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals<List<Pair<Int, FieldZone?>>>(listOf(3 to null), recorded)
    }

    @Test
    fun aDotBallGoesStraightIn() {
        score(MatchRules.Relaxed)
        tapKey("0")
        assertEquals<List<Pair<Int, FieldZone?>>>(listOf(0 to null), recorded)
        compose.onNode(sheetField).assertDoesNotExist()
    }

    @Test
    fun withTheWagonWheelOffRunsGoStraightIn() {
        score(MatchRules())
        tapKey("4")
        assertEquals<List<Pair<Int, FieldZone?>>>(listOf(4 to null), recorded)
        compose.onNode(sheetField).assertDoesNotExist()
    }

    @Test
    fun runsOffTheBatOnANoBallAskWhereTheyWent() {
        score(MatchRules.Relaxed)
        tapKey("Nb")
        tapKey("Nb+2")
        assertEquals(0, noBalls.size)
        tapZone("Cover")
        assertEquals<List<Triple<Int, Boolean, FieldZone?>>>(listOf(Triple(2, false, FieldZone.COVER)), noBalls)
    }

    @Test
    fun byesOffANoBallTakeNoZone() {
        score(MatchRules.Relaxed)
        tapKey("Nb")
        tapKey("Byes")
        tapKey("Nb+2")
        assertEquals<List<Triple<Int, Boolean, FieldZone?>>>(listOf(Triple(2, true, null)), noBalls)
        compose.onNode(sheetField).assertDoesNotExist()
    }
}
