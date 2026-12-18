package com.harsh.desicrics

import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.ui.teams.TeamsUiState
import kotlin.test.Test
import kotlin.test.assertEquals

/** Teams the user has asked to join get their own section on the Teams screen (#107). */
class TeamsWaitingTest {

    private val strikers = TeamSummary("t1", "Andheri Strikers", "Mumbai", 14, TeamRole.ADMIN)
    private val kings = TeamSummary("t2", "Kothrud Kings", "Pune", 12)
    private val powai = TeamSummary("t3", "Powai XI", "Mumbai", 9)

    @Test
    fun aTeamBeingWaitedOnIsListedOnceUnderWaiting() {
        val state = TeamsUiState(loading = false, teams = listOf(strikers), requested = listOf(kings), browsed = listOf(strikers, kings, powai))
        assertEquals(listOf("t1"), state.mine.map { it.id })
        assertEquals(listOf("t2"), state.waiting.map { it.id })
        assertEquals(listOf("t3"), state.others.map { it.id })
    }

    @Test
    fun theSearchFiltersWaitingTeamsToo() {
        val state = TeamsUiState(loading = false, requested = listOf(kings), query = "powai")
        assertEquals(emptyList(), state.waiting)
        assertEquals(listOf("t2"), state.copy(query = "kothrud").waiting.map { it.id })
    }
}
