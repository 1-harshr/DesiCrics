package com.harsh.desicrics.service

import com.harsh.desicrics.api.ReportRequest
import com.harsh.desicrics.api.ReportTarget
import com.harsh.desicrics.auth.FirebasePrincipal
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.store.CommunityStore
import com.harsh.desicrics.store.PlayerStore
import com.harsh.desicrics.store.SafetyStore
import com.harsh.desicrics.store.TeamStore
import io.ktor.http.HttpStatusCode
import org.slf4j.LoggerFactory
import java.util.UUID

/**
 * Reporting and blocking. Reports are kept for whoever runs DesiCrics to read (docs/play-store.md). Two people
 * with a block between them don't see each other's Looking-for posts, replies or directory entries, whichever of
 * them did the blocking; scorecards are a record of the match and stay as they are.
 */
class SafetyService(
    private val safety: SafetyStore,
    private val players: PlayerStore,
    private val teams: TeamStore,
    private val community: CommunityStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun report(user: FirebasePrincipal, request: ReportRequest) {
        request.validate()?.let { throw ApiException(HttpStatusCode.BadRequest, it) }
        val exists = when (request.target) {
            ReportTarget.PLAYER -> players.summaries(listOf(request.targetId)).isNotEmpty()
            ReportTarget.TEAM -> teams.get(request.targetId) != null
            ReportTarget.POST -> community.post(request.targetId) != null
            ReportTarget.DIRECTORY -> community.entry(request.targetId) != null
        }
        if (!exists) throw ApiException(HttpStatusCode.NotFound, "Nothing to report there")
        val id = UUID.randomUUID().toString()
        safety.report(id, user.uid, request, clock())
        log.warn("Report {}: {} {} for {}", id, request.target, request.targetId, request.reason)
    }

    suspend fun block(user: FirebasePrincipal, uid: String) {
        if (uid == user.uid) throw ApiException(HttpStatusCode.BadRequest, "You can't block yourself")
        val player = players.summaries(listOf(uid))[uid]
        if (player == null || player.isPlaceholder) throw ApiException(HttpStatusCode.NotFound, "Player not found")
        safety.block(user.uid, uid, clock())
    }

    suspend fun unblock(user: FirebasePrincipal, uid: String) = safety.unblock(user.uid, uid)

    suspend fun blocked(user: FirebasePrincipal): List<PlayerSummary> {
        val ids = safety.blockedBy(user.uid)
        val people = players.summaries(ids)
        return ids.mapNotNull { people[it] }
    }

    private companion object {
        val log = LoggerFactory.getLogger(SafetyService::class.java)
    }
}
