package com.harsh.desicrics.data

import com.harsh.desicrics.data.api.DesiCricsApi

/**
 * Names for what a link opened before signing in is for, so the sign-in screen can say (#254). Uses the
 * public pages, which need no account.
 */
class LinkPreviewRepository(private val api: DesiCricsApi) {
    suspend fun teamName(joinCode: String): String = api.teamForJoinCode(joinCode).name

    /** The two sides' names, A then B. */
    suspend fun matchTeams(matchId: String): Pair<String, String> = api.publicMatch(matchId).match.let { it.teamA.name to it.teamB.name }

    suspend fun tournamentName(tournamentId: String): String = api.publicTournament(tournamentId).tournament.name
}
