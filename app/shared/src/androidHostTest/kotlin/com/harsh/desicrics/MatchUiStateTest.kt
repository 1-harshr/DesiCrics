package com.harsh.desicrics

import com.harsh.desicrics.api.MatchDetails
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.Player
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.scoring.DeliveryError
import com.harsh.desicrics.ui.match.MatchUiState
import com.harsh.desicrics.ui.match.ScoringError
import com.harsh.desicrics.ui.match.withSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** How the match screen's state takes in what the server sends. */
class MatchUiStateTest {

    private val match = Match(
        "m", "me", 0,
        Team("Andheri Strikers", listOf(Player("a0", "Rohan"), Player("a1", "Aarav"))),
        Team("Powai XI", listOf(Player("b0", "Esha"), Player("b1", "Farhan"))),
        5, TeamSide.A, TossDecision.BAT, scorerUid = "me",
    )

    @Test
    fun aMatchThatLoadsAfterFailingDropsTheLoadError() {
        val failed = MatchUiState(loading = false, error = ScoringError.LoadFailed)
        val loaded = failed.withSnapshot(MatchDetails(match, emptyList()), uid = "me")
        assertNull(loaded.error)
        assertEquals(match, loaded.match)
    }

    @Test
    fun aRefusedBallStaysUntilDismissed() {
        val refused = ScoringError.Rejected(DeliveryError.entries.first())
        val state = MatchUiState(loading = false, error = refused).withSnapshot(MatchDetails(match, emptyList()), uid = "me")
        assertEquals(refused, state.error)
    }
}
