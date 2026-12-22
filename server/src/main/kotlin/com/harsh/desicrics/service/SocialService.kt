package com.harsh.desicrics.service

import com.harsh.desicrics.api.PushTokenRequest
import com.harsh.desicrics.auth.FirebasePrincipal
import com.harsh.desicrics.live.Notifier
import com.harsh.desicrics.model.Follow
import com.harsh.desicrics.model.FollowType
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.Notification
import com.harsh.desicrics.model.PlayerPage
import com.harsh.desicrics.model.SearchResults
import com.harsh.desicrics.model.TodayFeed
import com.harsh.desicrics.store.MatchStore
import com.harsh.desicrics.store.PlayerStore
import com.harsh.desicrics.store.SocialStore
import com.harsh.desicrics.store.TeamStore
import io.ktor.http.HttpStatusCode

/** Following teams and players, and what that changes: the home feed, search, player pages and the inbox. */
class SocialService(
    private val social: SocialStore,
    private val matches: MatchStore,
    private val teams: TeamStore,
    private val players: PlayerStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val notifier: Notifier? = null,
) {
    /**
     * The caller's own unfinished matches first, then everyone's live, upcoming and recent ones. Within
     * each, matches involving a team or player they follow (or play for) come first.
     */
    suspend fun feed(user: FirebasePrincipal): TodayFeed {
        val all = matches.recent(FEED_SIZE)
        // With their tournaments' earlier fixtures, so a big league's first matchdays aren't cut (#198).
        val scheduled = matches.upcoming(FEED_SIZE)
        val follows = social.follows(user.uid)
        val teamIds = follows.filter { it.first == FollowType.TEAM }.map { it.second }.toSet() + teams.forPlayer(user.uid).map { it.id }
        val playerIds = follows.filter { it.first == FollowType.PLAYER }.map { it.second }.toSet() + user.uid
        val squads = matches.profileIds((all + scheduled).map { it.id }.distinct())
        fun Match.followed() = teamA.teamId in teamIds || teamB.teamId in teamIds || squads[id].orEmpty().any { it in playerIds }
        fun List<Match>.followedFirst() = sortedByDescending { it.followed() }

        val own = matches.forPlayer(user.uid, FEED_SIZE)
        val ownScheduled = own.filter { it.status == MatchStatus.SCHEDULED }
        // A big league's organiser can have more fixtures than the newest-made window holds, which would cut
        // its first matchdays; the rest of those tournaments' fixtures fill it in (#198).
        val ownEarlier = if (own.size < FEED_SIZE) emptyList() else {
            val ids = own.map { it.id }.toSet()
            ownScheduled.mapNotNull { it.fixture?.tournamentId }.distinct().flatMap { matches.forTournament(it) }
                .filter { it.status == MatchStatus.SCHEDULED && it.id !in ids && (it.createdBy == user.uid || it.scorerUid == user.uid) }
        }
        // Live ones first, then the rest in the order they're due, Matchday 1 first (#198).
        val mine = own.filter { it.status == MatchStatus.IN_PROGRESS } + (ownScheduled + ownEarlier).sortedWith(UPCOMING).take(FEED_SIZE)
        return TodayFeed(
            mine = mine,
            myRecent = own.filter { it.status == MatchStatus.COMPLETED }.take(MY_RECENT_SIZE),
            live = all.filter { it.status == MatchStatus.IN_PROGRESS && it !in mine }.followedFirst(),
            upcoming = scheduled.sortedWith(UPCOMING).take(FEED_SIZE).followedFirst(),
            recent = all.filter { it.status == MatchStatus.COMPLETED }.followedFirst().take(RECENT_SIZE),
            unreadNotifications = social.unreadCount(user.uid),
        )
    }

    suspend fun page(uid: String, scope: String?, status: String?, before: String?, id: String?): List<Match> {
        val filter = statusFilter(status)
        val time = cursor(before, id)
        if (scope != null && scope !in listOf("following", "city")) throw ApiException(HttpStatusCode.BadRequest, "Invalid feed scope")
        return matches.feedPage(filter, time, id.orEmpty(), uid, scope)
    }

    /** For the web app, which nobody signs in to: live, upcoming and recent matches, in [city] unless it's blank. */
    suspend fun publicFeed(city: String): TodayFeed {
        val place = city.trim().take(100)
        suspend fun of(status: MatchStatus) = matches.feedPage(status, null, "", uid = "", scope = null, city = place)
        return TodayFeed(
            live = of(MatchStatus.IN_PROGRESS),
            upcoming = matches.upcoming(PUBLIC_UPCOMING_SIZE, place).sortedWith(UPCOMING).take(PUBLIC_UPCOMING_SIZE),
            recent = of(MatchStatus.COMPLETED).take(RECENT_SIZE),
        )
    }

    /** The web app's "more matches": a page of everyone's, in [city] unless it's blank. */
    suspend fun publicPage(status: String?, before: String?, id: String?, city: String): List<Match> =
        matches.feedPage(statusFilter(status), cursor(before, id), id.orEmpty(), uid = "", scope = null, city = city.trim().take(100))

    /** A player as anyone sees them on the web: no follow state. */
    suspend fun publicPlayerPage(profileId: String): PlayerPage {
        val player = players.summaries(listOf(profileId))[profileId] ?: throw ApiException(HttpStatusCode.NotFound, "Player not found")
        return PlayerPage(
            player = player,
            teams = teams.forPlayer(profileId).map { it.copy(myRole = null) },
            matches = matches.forPlayer(profileId, limit = 20),
            followers = social.followerCount(FollowType.PLAYER, profileId),
        )
    }

    private fun statusFilter(status: String?): MatchStatus? =
        status?.let { MatchStatus.entries.find { s -> s.name == it } ?: throw ApiException(HttpStatusCode.BadRequest, "Invalid match status") }

    /** The time half of a page cursor; it comes with the last match's ID or not at all. */
    private fun cursor(before: String?, id: String?): Long? {
        val time = before?.toLongOrNull()
        if ((before != null && time == null) || (time == null) != (id == null)) throw ApiException(HttpStatusCode.BadRequest, "Invalid cursor")
        return time
    }

    suspend fun search(query: String): SearchResults {
        if (query.trim().length < 2) return SearchResults()
        return SearchResults(
            teams = teams.search(query, SEARCH_SIZE),
            players = players.search(query, SEARCH_SIZE),
            matches = matches.search(query, SEARCH_SIZE),
        )
    }

    suspend fun playerPage(user: FirebasePrincipal, profileId: String): PlayerPage {
        val player = players.summaries(listOf(profileId))[profileId] ?: throw ApiException(HttpStatusCode.NotFound, "Player not found")
        return PlayerPage(
            player = player,
            teams = teams.forPlayer(profileId).map { it.copy(myRole = null) },
            matches = matches.forPlayer(profileId, limit = 20),
            following = social.follows(user.uid).contains(FollowType.PLAYER to profileId),
            followers = social.followerCount(FollowType.PLAYER, profileId),
        )
    }

    suspend fun follows(user: FirebasePrincipal): List<Follow> {
        val follows = social.follows(user.uid)
        val playerNames = players.summaries(follows.filter { it.first == FollowType.PLAYER }.map { it.second })
        return follows.mapNotNull { (type, id) ->
            when (type) {
                FollowType.PLAYER -> playerNames[id]?.let { Follow(type, id, it.name) }
                FollowType.TEAM -> teams.get(id)?.let { Follow(type, id, it.name) }
            }
        }
    }

    suspend fun follow(user: FirebasePrincipal, type: FollowType, targetId: String) {
        val exists = when (type) {
            FollowType.PLAYER -> players.summaries(listOf(targetId)).isNotEmpty()
            FollowType.TEAM -> teams.get(targetId) != null
        }
        if (!exists) throw ApiException(HttpStatusCode.NotFound, "Nothing to follow there")
        if (type == FollowType.PLAYER && targetId == user.uid) throw ApiException(HttpStatusCode.BadRequest, "You can't follow yourself")
        social.follow(user.uid, type, targetId, clock())
    }

    /** Also clears the live score notification of any of their matches in progress, so it doesn't linger (#221). */
    suspend fun unfollow(user: FirebasePrincipal, type: FollowType, targetId: String) {
        social.unfollow(user.uid, type, targetId)
        if (notifier == null) return
        val recent = when (type) {
            FollowType.PLAYER -> matches.forPlayer(targetId, LIVE_LOOKBACK)
            FollowType.TEAM -> matches.forTeam(targetId, LIVE_LOOKBACK)
        }
        val live = recent.filter { it.status == MatchStatus.IN_PROGRESS }.mapNotNull { matches.details(it.id)?.match }
        notifier.unfollowed(user.uid, live)
    }

    suspend fun notifications(user: FirebasePrincipal): List<Notification> = social.notifications(user.uid, limit = 100)

    suspend fun markRead(user: FirebasePrincipal) = social.markAllRead(user.uid, clock())

    suspend fun savePushToken(user: FirebasePrincipal, request: PushTokenRequest) {
        if (request.token.isBlank() || request.token.length > 512) throw ApiException(HttpStatusCode.BadRequest, "Invalid push token")
        social.savePushToken(user.uid, request.token, request.platform.take(10), clock())
    }

    /** On sign-out: this phone stops getting the account's notifications (#182). */
    suspend fun removePushToken(user: FirebasePrincipal, request: PushTokenRequest) =
        social.deletePushToken(user.uid, request.token)

    private companion object {
        /** How many of a team's or player's latest matches to look through for live ones. */
        const val LIVE_LOOKBACK = 20
        const val FEED_SIZE = 100
        const val RECENT_SIZE = 30
        const val PUBLIC_UPCOMING_SIZE = 30
        const val MY_RECENT_SIZE = 3
        const val SEARCH_SIZE = 20

        /**
         * Soonest first; fixtures without a time yet go last, in playing order (Matchday 1 before 2), since a
         * league's matchdays are all made at the start.
         */
        val UPCOMING: Comparator<Match> = compareBy<Match> { it.scheduledAt ?: Long.MAX_VALUE }
            .thenBy { it.fixture?.round ?: 0 }
            .thenBy { it.fixture?.number ?: 0 }
    }
}
