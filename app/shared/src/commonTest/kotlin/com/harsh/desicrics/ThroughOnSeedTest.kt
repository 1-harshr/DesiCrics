package com.harsh.desicrics

import com.harsh.desicrics.model.AbandonReason
import com.harsh.desicrics.model.FixtureInfo
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchEnding
import com.harsh.desicrics.model.MatchEvent
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.Stage
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.model.Tournament
import com.harsh.desicrics.model.TournamentFormat
import com.harsh.desicrics.model.TournamentTeam
import com.harsh.desicrics.scoring.ScoringEngine
import com.harsh.desicrics.ui.match.MatchUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A knockout fixture that ended without a winner names, on its own page, who went through as the higher seed (#97). */
class ThroughOnSeedTest {

    private val cup = Tournament(
        "t", "QA Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 10, createdBy = "org",
        teams = listOf(TournamentTeam("a", "Wakad Warriors", seed = 1), TournamentTeam("b", "Powai XI", seed = 4)),
    )

    private fun fixture(stage: Stage) = Match(
        "m", "org", 0, Team("Powai XI", emptyList(), teamId = "b"), Team("Wakad Warriors", emptyList(), teamId = "a"), 10, TeamSide.A, TossDecision.BAT,
        status = MatchStatus.COMPLETED, fixture = FixtureInfo("t", stage, 1, 1),
    )

    private fun ended(match: Match, ending: MatchEnding, winner: TeamSide? = null): MatchUiState {
        val events = listOf(MatchEvent.EndMatch(0, 1, ending, winner, AbandonReason.RAIN.takeIf { winner == null }, beforeStart = true))
        return MatchUiState(match = match, events = events, state = ScoringEngine.compute(match, emptyList(), events), tournament = cup)
    }

    @Test
    fun aCalledOffQuarterFinalNamesTheHigherSeed() {
        assertEquals("a", ended(fixture(Stage.QUARTERFINAL), MatchEnding.ABANDONED).throughOnSeed?.teamId)
    }

    @Test
    fun aWalkoverOrAnUnloadedTournamentNeedsNoExplaining() {
        assertNull(ended(fixture(Stage.QUARTERFINAL), MatchEnding.WALKOVER, TeamSide.A).throughOnSeed)
        assertNull(ended(fixture(Stage.QUARTERFINAL), MatchEnding.ABANDONED).copy(tournament = null).throughOnSeed)
    }

    @Test
    fun aLeagueNoResultIsAPointEach() {
        assertNull(ended(fixture(Stage.LEAGUE), MatchEnding.ABANDONED).throughOnSeed)
    }
}
