package com.harsh.desicrics.service

import com.harsh.desicrics.cities.Cities
import com.harsh.desicrics.model.resultLine

import com.harsh.desicrics.api.DirectoryRequest
import com.harsh.desicrics.api.LookingForRequest
import com.harsh.desicrics.api.MatchDetails
import com.harsh.desicrics.api.RespondRequest
import com.harsh.desicrics.auth.FirebasePrincipal
import com.harsh.desicrics.model.DirectoryEntry
import com.harsh.desicrics.model.DirectoryKind
import com.harsh.desicrics.model.ExtraType
import com.harsh.desicrics.model.LookingForKind
import com.harsh.desicrics.model.LookingForPost
import com.harsh.desicrics.model.LookingForResponse
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.OverlayScore
import com.harsh.desicrics.model.PlayerRanking
import com.harsh.desicrics.model.TeamRanking
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.scoring.ScoringEngine
import com.harsh.desicrics.stats.Rankings
import com.harsh.desicrics.store.CommunityStore
import com.harsh.desicrics.store.CommunityStore.PostRow
import com.harsh.desicrics.store.CommunityStore.ResponseRow
import com.harsh.desicrics.store.MatchStore
import com.harsh.desicrics.store.PlayerStore
import com.harsh.desicrics.store.StatsStore
import com.harsh.desicrics.store.TeamStore
import com.harsh.desicrics.store.UserStore
import io.ktor.http.HttpStatusCode
import java.util.UUID

/** Phase 6: getting matches organised (looking for, directory) and city rankings. */
class CommunityService(
    private val community: CommunityStore,
    private val players: PlayerStore,
    private val teams: TeamStore,
    private val users: UserStore,
    private val matches: MatchStore,
    private val stats: StatsStore,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Tells [uids], who run a post, that someone replied; see [com.harsh.desicrics.live.Notifier.lookingForReply]. */
    private val notifyReply: suspend (uids: Set<String>, postId: String, note: String, replier: String, replierUid: String) -> Unit = { _, _, _, _, _ -> },
    /** Everyone with a block between them and this user; their posts, replies and entries are left out. */
    private val hiddenFrom: suspend (uid: String) -> Set<String> = { emptySet() },
) {
    // Looking for.

    suspend fun post(user: FirebasePrincipal, request: LookingForRequest): LookingForPost {
        request.validate()?.let { throw ApiException(HttpStatusCode.BadRequest, it) }
        // Nobody would ever see it: the lists start at today.
        if (request.date < today()) throw ApiException(HttpStatusCode.BadRequest, "Pick today or a later day")
        requireProfile(user)
        request.teamId?.let { teamId ->
            val team = teams.get(teamId) ?: throw ApiException(HttpStatusCode.NotFound, "Team not found")
            if (team.roleOf(user.uid) != TeamRole.ADMIN) throw ApiException(HttpStatusCode.Forbidden, "Only a team's admins can post for it")
        }
        val row = PostRow(UUID.randomUUID().toString(), user.uid, request.kind, Cities.India.canonical(request.city), request.date, request.note.trim(), request.teamId, open = true)
        community.addPost(row, clock())
        return view(row, withResponses = true)
    }

    /** Open posts in a city, from the start of today on (yesterday's are history), marked where [user] replied. */
    suspend fun open(user: FirebasePrincipal, city: String, kind: LookingForKind?): List<LookingForPost> {
        if (city.isBlank()) return emptyList()
        val hidden = hiddenFrom(user.uid)
        val rows = community.openPosts(Cities.India.canonical(city), kind, today()).filter { it.authorUid !in hidden }
        val posts = views(rows, withResponses = false)
        val replied = community.respondedTo(user.uid, posts.map { it.id })
        return posts.map { it.copy(responded = it.id in replied) }
    }

    /**
     * The start of today wherever the poster is. The app sends a day as midnight in the phone's time zone,
     * which is up to 14 hours before UTC midnight, so the cut-off allows for the earliest zone.
     */
    private fun today(): Long {
        val now = clock()
        return now - now % DAY - EARLIEST_ZONE
    }

    /** Posts the caller runs: their own, and their teams' when they're an admin, with the replies. */
    suspend fun mine(user: FirebasePrincipal): List<LookingForPost> {
        val adminOf = teams.forPlayer(user.uid).filter { it.myRole == TeamRole.ADMIN }.map { it.id }
        val hidden = hiddenFrom(user.uid)
        return views(community.postsBy(user.uid, adminOf), withResponses = true).map { post ->
            val seen = post.responses.filter { it.from.profileId !in hidden }
            post.copy(responses = seen, responseCount = seen.size)
        }
    }

    /** One response per person per post; whoever runs a post can't answer it. */
    suspend fun respond(user: FirebasePrincipal, postId: String, request: RespondRequest): LookingForPost {
        request.validate()?.let { throw ApiException(HttpStatusCode.BadRequest, it) }
        requireProfile(user)
        val hidden = hiddenFrom(user.uid)
        // Said to be closed, so a block isn't given away.
        val post = community.post(postId)?.takeIf { it.open && it.authorUid !in hidden } ?: throw ApiException(HttpStatusCode.NotFound, "That post is closed")
        if (runs(post, user)) throw ApiException(HttpStatusCode.BadRequest, "That's your own post")
        if (!community.respond(postId, ResponseRow(user.uid, request.message.trim(), request.phone.trim(), clock()))) {
            throw ApiException(HttpStatusCode.Conflict, "You've already answered this one")
        }
        // Whoever runs the post hears about it, not just when they next open their posts (#241).
        val admins = post.teamId?.let { teams.get(it) }?.members.orEmpty().filter { it.role == TeamRole.ADMIN }.map { it.player.profileId }
        val replier = players.summaries(listOf(user.uid))[user.uid]?.name.orEmpty()
        notifyReply((admins + post.authorUid).toSet() - user.uid - hidden, postId, post.note, replier, user.uid)
        return view(post, withResponses = false).copy(responded = true)
    }

    suspend fun close(user: FirebasePrincipal, postId: String): LookingForPost {
        val post = community.post(postId) ?: throw ApiException(HttpStatusCode.NotFound, "Post not found")
        if (!runs(post, user)) throw ApiException(HttpStatusCode.Forbidden, "Only whoever posted it can close it")
        community.close(postId)
        return view(post.copy(open = false), withResponses = true)
    }

    // Directory.

    suspend fun directory(user: FirebasePrincipal, city: String, kind: DirectoryKind?): List<DirectoryEntry> {
        if (city.isBlank()) return emptyList()
        val hidden = hiddenFrom(user.uid)
        return community.entries(Cities.India.canonical(city), kind).filter { it.addedBy !in hidden }
    }

    suspend fun addEntry(user: FirebasePrincipal, request: DirectoryRequest): DirectoryEntry {
        request.validate()?.let { throw ApiException(HttpStatusCode.BadRequest, it) }
        requireProfile(user)
        val entry = DirectoryEntry(UUID.randomUUID().toString(), request.kind, request.name.trim(), Cities.India.canonical(request.city), request.phone.trim(), request.notes.trim(), user.uid)
        community.addEntry(entry, clock())
        return entry
    }

    suspend fun removeEntry(user: FirebasePrincipal, id: String) {
        val entry = community.entry(id) ?: throw ApiException(HttpStatusCode.NotFound, "Not found")
        if (entry.addedBy != user.uid) throw ApiException(HttpStatusCode.Forbidden, "Only whoever added it can remove it")
        community.removeEntry(id)
    }

    // Rankings.

    suspend fun teamRankings(city: String): List<TeamRanking> {
        val local = community.teamIdsInCity(Cities.India.canonical(city)).toSet()
        if (local.isEmpty()) return emptyList()
        // Ratings come from every match between saved teams, so a visiting side's strength counts too.
        val ratings = Rankings.teams(matches.completedBetweenSavedTeams()).filterKeys { it in local }
        return ratings.entries.sortedByDescending { it.value.rating }.take(50).mapNotNull { (id, rating) ->
            teams.get(id)?.let { TeamRanking(TeamSummary(it.id, it.name, it.city, it.members.size, logoUrl = it.logoUrl, code = it.code), rating.rating, rating.played) }
        }
    }

    suspend fun playerRankings(city: String): List<PlayerRanking> {
        val profiles = stats.profilesInCity(Cities.India.canonical(city))
        if (profiles.isEmpty()) return emptyList()
        val ratings = Rankings.teams(matches.completedBetweenSavedTeams())
        val scored = stats.forProfiles(profiles).groupBy { it.profileId }
            .map { (profile, lines) -> Triple(profile, Rankings.playerScore(lines, ratings), lines.size) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(50)
        val summaries = players.summaries(scored.map { it.first })
        return scored.mapNotNull { (profile, score, count) -> summaries[profile]?.let { PlayerRanking(it, score, count) } }
    }

    // Stream overlay.

    /** The score bug: who's batting, the score, the chase or result, the batters and bowler, and this over. */
    fun overlay(details: MatchDetails): OverlayScore {
        val match = details.match
        val state = ScoringEngine.compute(match, details.deliveries, details.events)
        val innings = state.current
        fun batter(id: String?) = innings.batters.firstOrNull { it.player.id == id }?.let { "${it.player.name} ${it.runs} (${it.balls})" }
        val bowler = innings.bowlers.firstOrNull { it.player.id == innings.bowlerId }
            ?.let { "${it.player.name} ${it.wickets}-${it.runs} (${it.oversText})" }
        val detail = when {
            state.isComplete -> resultLine(match)
            innings.target != null -> "Need ${innings.runsNeeded} off ${innings.ballsRemaining} balls"
            else -> "Run rate ${"%.2f".format(innings.runRate)}"
        }
        return OverlayScore(
            title = "${match.teamA.name} vs ${match.teamB.name}",
            battingTeam = innings.battingTeam.name,
            score = innings.scoreText,
            overs = innings.oversText,
            detail = detail,
            striker = batter(innings.strikerId),
            nonStriker = batter(innings.nonStrikerId),
            bowler = bowler,
            thisOver = innings.currentOver.map { d ->
                when {
                    d.wicket != null -> "W"
                    d.extra == ExtraType.WIDE -> "wd"
                    d.extra == ExtraType.NO_BALL -> "nb"
                    d.extra != null -> "${d.extraRuns}${d.extra!!.shortName}"
                    d.runsOffBat == 0 -> "•"
                    else -> "${d.runsOffBat}"
                }
            },
        )
    }

    private fun resultLine(match: Match): String = match.result?.let { match.resultLine(it) } ?: ""

    private suspend fun views(rows: List<PostRow>, withResponses: Boolean): List<LookingForPost> {
        val counts = community.responseCounts(rows.map { it.id })
        val authors = players.summaries(rows.map { it.authorUid })
        return rows.mapNotNull { row ->
            val author = authors[row.authorUid] ?: return@mapNotNull null
            val team = row.teamId?.let { teams.get(it) }?.let { TeamSummary(it.id, it.name, it.city, it.members.size, logoUrl = it.logoUrl, code = it.code) }
            val responses = if (withResponses) responsesOf(row.id) else emptyList()
            LookingForPost(row.id, row.kind, row.city, row.date, row.note, author, team, counts[row.id] ?: 0, row.open, responses)
        }
    }

    /** The author runs a post, and so does every admin of the team it's for. */
    private suspend fun runs(post: PostRow, user: FirebasePrincipal): Boolean =
        post.authorUid == user.uid || post.teamId?.let { teams.get(it) }?.roleOf(user.uid) == TeamRole.ADMIN

    private suspend fun view(row: PostRow, withResponses: Boolean) = views(listOf(row), withResponses).single()

    private suspend fun responsesOf(postId: String): List<LookingForResponse> {
        val rows = community.responses(postId)
        val people = players.summaries(rows.map { it.uid })
        return rows.mapNotNull { r -> people[r.uid]?.let { LookingForResponse(it, r.message, r.phone, r.createdAt) } }
    }

    private suspend fun requireProfile(user: FirebasePrincipal) {
        if (users.get(user.uid) == null) throw ApiException(HttpStatusCode.Conflict, "Set up your profile first")
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
        const val EARLIEST_ZONE = 14 * 60 * 60 * 1000L
    }
}
