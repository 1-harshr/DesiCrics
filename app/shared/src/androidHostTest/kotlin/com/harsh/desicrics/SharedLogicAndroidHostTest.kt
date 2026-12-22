package com.harsh.desicrics

import com.harsh.desicrics.api.SquadPlayer
import com.harsh.desicrics.data.api.ApiException
import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchEvent
import com.harsh.desicrics.model.DismissalKind
import com.harsh.desicrics.model.Wicket
import com.harsh.desicrics.model.Player
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.navigation.JoinTeamRoute
import com.harsh.desicrics.navigation.MatchRoute
import com.harsh.desicrics.navigation.TournamentRoute
import com.harsh.desicrics.navigation.routeFor
import com.harsh.desicrics.navigation.CommunityRoute
import com.harsh.desicrics.navigation.openLink
import com.harsh.desicrics.navigation.HomeRoute
import androidx.navigation3.runtime.NavKey
import com.harsh.desicrics.scoring.ScoringEngine
import com.harsh.desicrics.ui.components.publicCodeIn
import com.harsh.desicrics.simple.topBatters
import com.harsh.desicrics.simple.topBowlers
import com.harsh.desicrics.ui.match.MatchUiState
import com.harsh.desicrics.ui.match.Selection
import com.harsh.desicrics.ui.match.stillValid
import com.harsh.desicrics.ui.match.afterSave
import com.harsh.desicrics.ui.match.withSnapshot
import com.harsh.desicrics.api.MatchDetails
import com.harsh.desicrics.ui.match.withNewBatter
import com.harsh.desicrics.ui.text.thisOver
import com.harsh.desicrics.model.ExtraType
import com.harsh.desicrics.ui.newmatch.NewMatchFormState
import com.harsh.desicrics.ui.newmatch.SideForm
import com.harsh.desicrics.ui.teams.refusal
import com.harsh.desicrics.ui.text.ClockTime
import com.harsh.desicrics.ui.text.PickerMoment
import com.harsh.desicrics.ui.text.clockTime
import com.harsh.desicrics.ui.text.displayPhone
import com.harsh.desicrics.ui.text.epochMillisAt
import com.harsh.desicrics.ui.text.pickerMoment
import io.ktor.http.HttpStatusCode
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedLogicAndroidHostTest {

    @Test
    fun linksOpenTheRightScreen() {
        assertEquals(JoinTeamRoute("AB3XY9"), routeFor("/join/AB3XY9"))
        assertEquals(MatchRoute("m-1"), routeFor("/m/m-1/"))
        assertEquals(TournamentRoute("t-1"), routeFor("/t/t-1"))
        assertEquals(CommunityRoute, routeFor("/community/post-1"))
        assertNull(routeFor("/join/"))
        assertNull(routeFor("/somewhere/else"))
    }

    @Test
    fun aLinkToTheScreenAlreadyShowingDoesNotStackACopy() {
        val stack = mutableListOf<NavKey>(HomeRoute, MatchRoute("m-1"))
        stack.openLink(MatchRoute("m-1"))
        assertEquals(listOf(HomeRoute, MatchRoute("m-1")), stack)
        stack.openLink(MatchRoute("m-2"))
        stack.openLink(MatchRoute("m-1"))
        assertEquals(listOf(HomeRoute, MatchRoute("m-1"), MatchRoute("m-2"), MatchRoute("m-1")), stack)
    }

    @Test
    fun removingAPlayerKeepsTheCaptainAndKeeper() {
        val side = SideForm("Strikers", listOf("A", "B", "C", "D").map { SquadPlayer(it) }, captain = 3, keeper = 1)
        val withoutA = side.without(0)
        assertEquals("D", withoutA.players[withoutA.captain!!].name)
        assertEquals("B", withoutA.players[withoutA.keeper!!].name)
        assertNull(side.without(3).captain)
    }

    @Test
    fun aSavedTeamIsntOfferedToBothSides() {
        val teams = listOf(TeamSummary("t1", "Andheri Strikers", "Mumbai", 11), TeamSummary("t2", "Powai XI", "Mumbai", 9))
        val form = NewMatchFormState(teamA = SideForm("Andheri Strikers", teamId = "t1"))
        assertEquals(listOf("t2"), form.pickable(TeamSide.B, teams).map { it.id })
        assertEquals(listOf("t1", "t2"), form.pickable(TeamSide.A, teams).map { it.id })
        val other = NewMatchFormState(teamB = SideForm("Powai XI", teamId = "t2"))
        assertEquals(listOf("t1"), other.pickable(TeamSide.A, teams).map { it.id })
    }

    @Test
    fun onlyTheServersRefusalsAreShownAsTheyAre() {
        assertEquals("Make someone else an admin first", ApiException(HttpStatusCode.Conflict, "Make someone else an admin first").refusal())
        assertEquals("Only team admins can do that", ApiException(HttpStatusCode.Forbidden, "Only team admins can do that").refusal())
        assertNull(ApiException(HttpStatusCode.InternalServerError, "Something went wrong on our side").refusal())
        assertNull(IOException("timeout").refusal())
    }

    @Test
    fun aTeamsPublicCodeIsToldApartFromAnInviteCode() {
        assertEquals("02407967", publicCodeIn("0240 7967"))
        assertEquals("02407967", publicCodeIn("0240-7967"))
        assertNull(publicCodeIn("AB3XY9"))
        assertNull(publicCodeIn("0240796"))
        assertNull(publicCodeIn("AB3XY967"))
    }

    @Test
    fun aScheduledTimeOpensThePickersOnItsOwnDayAndTime() {
        val day = 1_795_305_600_000L // 22 Nov 2026, as a date picker gives it (UTC midnight).
        assertEquals(PickerMoment(day, 18, 45), pickerMoment(epochMillisAt(day, 18, 45)))
        // Just after midnight, where the UTC day would be the one before east of Greenwich.
        assertEquals(PickerMoment(day, 0, 15), pickerMoment(epochMillisAt(day, 0, 15)))
    }

    @Test
    fun undoingADeclarationPutsBackTheNewBatterItCarried() {
        val strikers = Team("Andheri Strikers", listOf("Rohan", "Aarav", "Kabir").mapIndexed { i, n -> Player("a$i", n) })
        val royals = Team("Powai XI", listOf("Esha", "Farhan", "Gaurav").mapIndexed { i, n -> Player("b$i", n) })
        val match = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "me")
        val out = Delivery(0, 1, "a0", "a1", "b0", wicket = Wicket(DismissalKind.BOWLED, "a0"))
        val afterUndo = ScoringEngine.compute(match, listOf(out)).current
        val restored = Selection().withNewBatter("a2", afterUndo).stillValid(afterUndo, ballAdded = false)
        assertEquals("a2", restored.strikerId)
        assertNull(restored.nonStrikerId)
        assertEquals(Selection(), Selection().withNewBatter(null, afterUndo))
    }

    @Test
    fun timesReadOnATwelveHourClock() {
        assertEquals(ClockTime(4, "30", pm = true), clockTime(16, 30))
        assertEquals(ClockTime(9, "05", pm = false), clockTime(9, 5))
        assertEquals(ClockTime(12, "00", pm = false), clockTime(0, 0))
        assertEquals(ClockTime(12, "15", pm = true), clockTime(12, 15))
        assertEquals(ClockTime(11, "59", pm = true), clockTime(23, 59))
    }

    @Test
    fun undoingABallHandsBackTheBowlerItCarriedWhenNobodyIsBowling() {
        val strikers = Team("Andheri Strikers", listOf("Rohan", "Aarav", "Kabir").mapIndexed { i, n -> Player("a$i", n) })
        val royals = Team("Powai XI", listOf("Esha", "Farhan", "Gaurav").mapIndexed { i, n -> Player("b$i", n) })
        val match = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "me")
        val first = Delivery(0, 1, "a0", "a1", "b0")
        // A bowler change from before changes carried the new bowler leaves nobody bowling.
        val cleared = listOf(MatchEvent.ReplaceBowler(1, 1))
        val second = Delivery(2, 1, "a0", "a1", "b1")
        val afterUndo = ScoringEngine.compute(match, listOf(first), cleared).current
        assertNull(afterUndo.bowlerId)
        assertEquals("b1", Selection().stillValid(afterUndo, ballAdded = false, undone = second).bowlerId)
        // A pick made since wins, and a bowler the scorecard already has needs no pick.
        assertEquals("b2", Selection(bowlerId = "b2").stillValid(afterUndo, ballAdded = false, undone = second).bowlerId)
        val bowling = ScoringEngine.compute(match, listOf(first)).current
        assertNull(Selection().stillValid(bowling, ballAdded = false, undone = second).bowlerId)
    }

    @Test
    fun undoingTheFirstBallKeepsTheBattersItWasBowledTo() {
        val strikers = Team("Andheri Strikers", listOf("Rohan", "Aarav", "Kabir").mapIndexed { i, n -> Player("a$i", n) })
        val royals = Team("Powai XI", listOf("Esha", "Farhan", "Gaurav").mapIndexed { i, n -> Player("b$i", n) })
        val match = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "me")
        val first = Delivery(0, 1, "a0", "a1", "b0")
        val start = ScoringEngine.compute(match, emptyList()).current
        assertEquals(Selection("a0", "a1", "b0"), Selection().stillValid(start, ballAdded = false, undone = first))
        // After a wicket, undoing the new batter's first ball keeps the new batter.
        val out = Delivery(0, 1, "a0", "a1", "b0", wicket = Wicket(DismissalKind.BOWLED, "a0"))
        val newBatter = Delivery(1, 1, "a2", "a1", "b0")
        val afterWicket = ScoringEngine.compute(match, listOf(out)).current
        val kept = Selection().stillValid(afterWicket, ballAdded = false, undone = newBatter)
        assertEquals("a2", kept.strikerId)
        assertNull(kept.nonStrikerId)
        // A batter the scorecard already has at the crease isn't picked again.
        val inPlay = ScoringEngine.compute(match, listOf(first)).current
        assertEquals(Selection(), Selection().stillValid(inPlay, ballAdded = false, undone = Delivery(1, 1, "a0", "a1", "b0")))
    }

    /** Undoing a wicket puts back the batter who faced it, not the one picked after it (#234). */
    @Test
    fun undoingAWicketPutsBackTheBatterWhoFacedIt() {
        val strikers = Team("Andheri Strikers", listOf("Rohan", "Aarav", "Kabir", "Ishaan").mapIndexed { i, n -> Player("a$i", n) })
        val royals = Team("Powai XI", listOf("Esha", "Farhan", "Gaurav").mapIndexed { i, n -> Player("b$i", n) })
        val match = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "me")
        // Rohan out first ball; Kabir walks in and is caught; Ishaan is picked to replace him.
        val first = Delivery(0, 1, "a0", "a1", "b0", wicket = Wicket(DismissalKind.BOWLED, "a0"))
        val caught = Delivery(1, 1, "a2", "a1", "b0", wicket = Wicket(DismissalKind.CAUGHT, "a2"))
        val afterUndo = ScoringEngine.compute(match, listOf(first)).current
        val restored = Selection(strikerId = "a3").stillValid(afterUndo, ballAdded = false, undone = caught)
        assertEquals("a2", restored.strikerId)
        assertNull(restored.nonStrikerId)
        // A new batter picked for the gap a non-striker run out left goes too.
        val runOut = Delivery(1, 1, "a2", "a1", "b0", runsOffBat = 1, wicket = Wicket(DismissalKind.RUN_OUT, "a1"))
        assertEquals("a2", Selection(strikerId = "a3").stillValid(afterUndo, ballAdded = false, undone = runOut).strikerId)
    }

    /** Undoing the first innings' last ball keeps the chase's openers and bowler for when it starts again (#188). */
    @Test
    fun undoingOverTheInningsBreakKeepsTheChasePicks() {
        val strikers = Team("Andheri Strikers", listOf("Rohan", "Aarav", "Kabir").mapIndexed { i, n -> Player("a$i", n) })
        val royals = Team("Powai XI", listOf("Esha", "Farhan", "Gaurav").mapIndexed { i, n -> Player("b$i", n) })
        val match = Match("m", "me", 0, strikers, royals, 1, TeamSide.A, TossDecision.BAT, scorerUid = "me")
        val over = List(6) { Delivery(it, 1, "a0", "a1", "b0") }
        val chasePicks = Selection(strikerId = "b1", nonStrikerId = "b2", bowlerId = "a2")
        val atBreak = MatchUiState(loading = false, match = match).withSnapshot(MatchDetails(match, over), uid = "me").copy(selection = chasePicks)
        assertEquals(2, atBreak.state!!.current.number)

        val undone = atBreak.afterSave(MatchDetails(match, over.dropLast(1)), uid = "me")
        assertEquals(1, undone.state!!.current.number)
        // The first innings' crease and bowler are on the scorecard; nothing to pick there.
        assertEquals(Selection(), undone.selection)

        val again = undone.afterSave(MatchDetails(match, over), uid = "me")
        assertEquals(chasePicks, again.selection)
        assertNull(again.laterPicks)
    }

    @Test
    fun aFinishedOverClearsFromTheStripOnceTheNextBowlerIsPicked() {
        val strikers = Team("Andheri Strikers", listOf("Rohan", "Aarav", "Kabir").mapIndexed { i, n -> Player("a$i", n) })
        val royals = Team("Powai XI", listOf("Esha", "Farhan", "Gaurav").mapIndexed { i, n -> Player("b$i", n) })
        val match = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "me")
        val over = (0 until 6).map { Delivery(it, 1, if (it % 2 == 0) "a0" else "a1", if (it % 2 == 0) "a1" else "a0", "b0", runsOffBat = 1) }
        val done = ScoringEngine.compute(match, over).current
        // Until the next bowler is picked, the strip still shows the over just bowled.
        assertEquals(6, done.thisOver(null).size)
        assertEquals(emptyList(), done.thisOver("b1"))
        // A wide to start the next over is that over's first ball.
        val wide = Delivery(6, 1, "a0", "a1", "b1", extra = ExtraType.WIDE, extraRuns = 1)
        assertEquals(listOf(wide), ScoringEngine.compute(match, over + wide).current.thisOver("b1"))
    }

    /** Batters picked before the first ball swap ends between themselves; once in, the swap is recorded (#89, #235). */
    @Test
    fun battersChangeEnds() {
        val strikers = Team("Andheri Strikers", listOf("Rohan", "Aarav", "Kabir").mapIndexed { i, n -> Player("a$i", n) })
        val royals = Team("Powai XI", listOf("Esha", "Farhan", "Gaurav").mapIndexed { i, n -> Player("b$i", n) })
        val match = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "me")
        fun ui(deliveries: List<Delivery>, selection: Selection) =
            MatchUiState(loading = false, match = match, deliveries = deliveries, state = ScoringEngine.compute(match, deliveries), isScorer = true, selection = selection)

        val picked = ui(emptyList(), Selection(strikerId = "a0", nonStrikerId = "a1", bowlerId = "b0"))
        assertTrue(picked.canSwapEnds)
        assertEquals(Selection(strikerId = "a1", nonStrikerId = "a0", bowlerId = "b0"), picked.swappedPicks)
        // One opener picked: nothing to swap with.
        assertFalse(ui(emptyList(), Selection(strikerId = "a0")).canSwapEnds)

        val single = Delivery(0, 1, "a0", "a1", "b0", runsOffBat = 1)
        val inPlay = ui(listOf(single), Selection())
        assertTrue(inPlay.canSwapEnds)
        assertNull(inPlay.swappedPicks)

        // Aarav out, Kabir picked to replace him next to Rohan, who's been in: the swap is recorded, and Kabir
        // takes the other end with it.
        val wicket = Delivery(1, 1, "a1", "a0", "b0", wicket = Wicket(DismissalKind.BOWLED, "a1"))
        val newBatter = ui(listOf(single, wicket), Selection(strikerId = "a2", bowlerId = "b0"))
        assertTrue(newBatter.canSwapEnds)
        assertNull(newBatter.swappedPicks)
        val swap = MatchEvent.SwapEnds(2, 1)
        val swapped = newBatter.afterSave(MatchDetails(match, listOf(single, wicket), listOf(swap)), uid = "me")
        assertEquals("a0", swapped.strikerId)
        assertEquals("a2", swapped.nonStrikerId)
        assertTrue(swapped.canScore)
        // Undoing the swap puts them back.
        val undone = swapped.afterSave(MatchDetails(match, listOf(single, wicket)), uid = "me")
        assertEquals("a2", undone.strikerId)
        assertEquals("a0", undone.nonStrikerId)
    }

    /** The finished-match summary leads with the most runs and wickets; ties go to fewer balls or runs (#87). */
    @Test
    fun theSummaryPicksTheTopBattersAndBowlers() {
        val strikers = Team("Andheri Strikers", listOf("Rohan", "Aarav", "Kabir", "Ishaan").mapIndexed { i, n -> Player("a$i", n) })
        val royals = Team("Powai XI", listOf("Esha", "Farhan", "Gaurav").mapIndexed { i, n -> Player("b$i", n) })
        val match = Match("m", "me", 0, strikers, royals, 5, TeamSide.A, TossDecision.BAT, scorerUid = "me")
        val balls = listOf(
            Delivery(0, 1, "a0", "a1", "b0", runsOffBat = 4),
            Delivery(1, 1, "a0", "a1", "b0", runsOffBat = 0),
            Delivery(2, 1, "a0", "a1", "b0", wicket = Wicket(DismissalKind.BOWLED, "a0")),
            Delivery(3, 1, "a2", "a1", "b0", runsOffBat = 4),
            Delivery(4, 1, "a2", "a1", "b0", runsOffBat = 1),
            Delivery(5, 1, "a1", "a2", "b0", runsOffBat = 0),
            Delivery(6, 1, "a2", "a1", "b1", wicket = Wicket(DismissalKind.BOWLED, "a2")),
            Delivery(7, 1, "a3", "a1", "b1", runsOffBat = 1),
        )
        val innings = ScoringEngine.compute(match, balls).current
        // Kabir's 5 first; Rohan's 4 off 3 beats Ishaan's 1; Aarav faced a ball but made nothing.
        assertEquals(listOf("a2", "a0", "a3"), innings.topBatters().map { it.player.id })
        assertEquals(listOf("a2", "a0", "a3", "a1"), innings.topBatters(count = 5).map { it.player.id })
        // A wicket each: Farhan's one for one beats Esha's one for nine.
        assertEquals(listOf("b1", "b0"), innings.topBowlers().map { it.player.id })
    }

    @Test
    fun mobileNumbersReadTheSameHoweverTheyWereSaved() {
        assertEquals("+91 98765 43210", displayPhone("+919876543210", "+91"))
        assertEquals("+91 98765 43210", displayPhone("9876543210", "+91"))
        assertEquals("+91 98765 43210", displayPhone("+91 98765 43210", "+91"))
        // A number from elsewhere, or one that isn't a mobile, stays as it was saved.
        assertEquals("+447700900123", displayPhone("+447700900123", "+91"))
        assertEquals("12345", displayPhone("12345", "+91"))
    }
}
