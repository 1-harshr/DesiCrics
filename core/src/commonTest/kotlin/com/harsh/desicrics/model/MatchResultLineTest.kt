package com.harsh.desicrics.model

import kotlin.test.Test
import kotlin.test.assertEquals

/** The result line the server puts in notifications says who won, not only the scores (#218). */
class MatchResultLineTest {

    private val match = Match("m", "u", 0, Team("Strikers", emptyList()), Team("Royals", emptyList()), 20, TeamSide.A, TossDecision.BAT)

    @Test
    fun aChaseWonSaysByHowManyWickets() =
        assertEquals("Royals won by 6 wickets", match.resultLine(MatchResult(TeamSide.B, 6, MarginUnit.WICKETS)))

    @Test
    fun aDefendedTotalSaysByHowManyRuns() =
        assertEquals("Strikers won by 1 run", match.resultLine(MatchResult(TeamSide.A, 1, MarginUnit.RUNS)))

    @Test
    fun aTieSaysSo() = assertEquals("Match tied", match.resultLine(MatchResult.Tie))

    @Test
    fun anEarlyEndingUsesItsOwnLine() =
        assertEquals("Royals won by walkover", match.resultLine(MatchResult(TeamSide.B, ending = MatchEnding.WALKOVER)))
}
