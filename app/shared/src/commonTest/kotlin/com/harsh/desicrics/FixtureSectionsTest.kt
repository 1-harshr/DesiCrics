package com.harsh.desicrics

import com.harsh.desicrics.model.FixtureInfo
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.Stage
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.ui.tournament.fixtureSections
import kotlin.test.Test
import kotlin.test.assertEquals

/** How the Fixtures tab splits a tournament's fixtures into sections (#98). */
class FixtureSectionsTest {

    private fun fixture(id: String, stage: Stage, round: Int, group: Int? = null) = Match(
        id = id, createdBy = "u", createdAt = 0,
        teamA = Team("A", emptyList()), teamB = Team("B", emptyList()),
        oversPerInnings = 5, tossWinner = TeamSide.A, tossDecision = TossDecision.BAT,
        status = MatchStatus.SCHEDULED,
        fixture = FixtureInfo("x", stage, round, 1, group),
    )

    @Test
    fun aGroupLeagueHasASectionPerGroupInEachRound() {
        val fixtures = listOf(
            fixture("a1", Stage.LEAGUE, 1, 0),
            fixture("b1", Stage.LEAGUE, 1, 1),
            fixture("a2", Stage.LEAGUE, 2, 0),
            fixture("a3", Stage.LEAGUE, 3, 0),
            fixture("b2", Stage.LEAGUE, 2, 1),
        )
        // Matchday 1 first, as it's played first (#198); Group A before Group B within a matchday.
        assertEquals(listOf(listOf("a1"), listOf("b1"), listOf("a2"), listOf("b2"), listOf("a3")), fixtureSections(fixtures).map { s -> s.map { it.id } })
    }

    @Test
    fun knockoutRoundsStayWhole() {
        val fixtures = listOf(
            fixture("s1", Stage.SEMIFINAL, 4),
            fixture("s2", Stage.SEMIFINAL, 4),
            fixture("f", Stage.FINAL, 5),
            fixture("l", Stage.LEAGUE, 3, 1),
        )
        // The latest knockout round first, then the league it came from.
        assertEquals(listOf(listOf("f"), listOf("s1", "s2"), listOf("l")), fixtureSections(fixtures).map { s -> s.map { it.id } })
    }
}
