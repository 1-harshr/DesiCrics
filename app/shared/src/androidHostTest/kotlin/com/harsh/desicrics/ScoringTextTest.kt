package com.harsh.desicrics

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.DismissalKind
import com.harsh.desicrics.model.ExtraType
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchEvent
import com.harsh.desicrics.model.Player
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.model.Wicket
import com.harsh.desicrics.scoring.BallEvent
import com.harsh.desicrics.scoring.ScoringEngine
import com.harsh.desicrics.ui.text.ballFor
import com.harsh.desicrics.ui.text.commentaryText
import com.harsh.desicrics.ui.text.undoText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** How a ball reads in the over strip and the commentary. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ScoringTextTest {

    @get:Rule
    val compose = createComposeRule()

    private val chetan = Player("a1", "Chetan")
    private val pavan = Player("b1", "Pavan")
    private val rohit = Player("b2", "Rohit")
    private val runOut = Wicket(DismissalKind.RUN_OUT, "a1")

    private fun ball(extra: ExtraType? = null, extraRuns: Int = 0, runsOffBat: Int = 0, wicket: Wicket? = null) =
        Delivery(0, 1, "a1", "a2", "b1", runsOffBat = runsOffBat, extra = extra, extraRuns = extraRuns, wicket = wicket)

    private fun labels(vararg deliveries: Delivery): List<String> {
        val out = mutableListOf<String>()
        compose.setContent { deliveries.forEach { out += ballFor(it).label } }
        compose.waitForIdle()
        return out
    }

    private fun commentary(vararg balls: Pair<Delivery, Player?>): List<String> {
        val out = mutableListOf<String>()
        compose.setContent { balls.forEach { (d, fielder) -> out += commentaryText(BallEvent("0.3", d, chetan, pavan, chetan, fielder)) } }
        compose.waitForIdle()
        return out
    }

    @Test
    fun aWicketOffAnExtraKeepsTheExtraInTheStrip() {
        assertEquals(
            listOf("W", "1W", "wdW", "2wdW", "2nbW", "1lbW"),
            labels(
                ball(wicket = Wicket(DismissalKind.BOWLED, "a1")),
                ball(runsOffBat = 1, wicket = runOut),
                ball(ExtraType.WIDE, 1, wicket = Wicket(DismissalKind.STUMPED, "a1", "b2")),
                ball(ExtraType.WIDE, 2, wicket = runOut),
                ball(ExtraType.NO_BALL, 2, wicket = runOut),
                ball(ExtraType.LEG_BYE, 1, wicket = runOut),
            ),
        )
    }

    @Test
    fun theCommentarySaysTheExtraBeforeTheWicket() {
        assertEquals(
            listOf(
                "Pavan to Chetan, wide, OUT! Chetan st Rohit b Pavan",
                "Pavan to Chetan, wide, 2 runs, then OUT! Chetan run out (Rohit)",
                "Pavan to Chetan, no-ball, 1 bye, then OUT! Chetan run out",
                "Pavan to Chetan, 1 run, then OUT! Chetan run out",
            ),
            commentary(
                ball(ExtraType.WIDE, 1, wicket = Wicket(DismissalKind.STUMPED, "a1", "b2")) to rohit,
                ball(ExtraType.WIDE, 2, wicket = runOut) to rohit,
                ball(ExtraType.NO_BALL, 2, wicket = runOut) to null,
                ball(runsOffBat = 1, wicket = runOut) to null,
            ),
        )
    }

    @Test
    fun undoNamesTheEventItTakesBack() {
        val xmen = Team("Xmen", listOf("Rohan", "Aarav", "Kabir").mapIndexed { i, n -> Player("a$i", n) })
        val royals = Team("Royals", listOf("Esha", "Amit", "Gaurav").mapIndexed { i, n -> Player("b$i", n) })
        val match = Match("m", "me", 0, xmen, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "me")
        val balls = listOf(Delivery(0, 1, "a0", "a1", "b0", runsOffBat = 1), Delivery(1, 1, "a1", "a0", "b0", wicket = Wicket(DismissalKind.BOWLED, "a1")))
        val cases = listOf(
            emptyList<MatchEvent>() to "0.2 · Esha to Aarav, OUT! Aarav b Esha",
            listOf(MatchEvent.Declare(2, 1)) to "Xmen declared at 1/1",
            listOf(MatchEvent.ReplaceBowler(2, 1, "b1")) to "Bowler change to Amit",
            listOf(MatchEvent.SwapEnds(2, 1)) to "Batters swapped ends",
            listOf(MatchEvent.Retire(2, 1, "a0", out = false)) to "Rohan retired hurt",
            listOf(MatchEvent.Penalty(2, 1, toBattingSide = true, runs = 5)) to "5 penalty runs to Xmen",
        )
        val texts = mutableListOf<String>()
        compose.setContent {
            cases.forEach { (events, _) -> texts += undoText(ScoringEngine.compute(match, balls, events), events, balls.size + events.size) }
        }
        compose.waitForIdle()
        assertEquals(cases.map { it.second }, texts)
    }
}
