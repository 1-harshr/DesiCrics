package com.harsh.desicrics.live

import com.harsh.desicrics.api.MatchDetails
import com.harsh.desicrics.model.FollowType
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.Notification
import com.harsh.desicrics.model.NotificationKind
import com.harsh.desicrics.model.endingLine
import com.harsh.desicrics.model.resultLine
import com.harsh.desicrics.scoring.ScoringEngine
import com.harsh.desicrics.store.SocialStore
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** Sends push messages to devices; each call returns the tokens the push service says are gone, so they can be dropped. */
interface PushSender {
    /** A message the phone shows as a notification. */
    suspend fun send(tokens: List<String>, title: String, body: String, data: Map<String, String>): List<String>

    /** A silent message the app handles itself, e.g. to update a live score it's already showing. */
    suspend fun sendData(tokens: List<String>, data: Map<String, String>): List<String>
}

/** Used when no push credentials are configured: the inbox still fills, nothing is pushed. */
object LoggingPushSender : PushSender {
    private val log = LoggerFactory.getLogger(LoggingPushSender::class.java)

    override suspend fun send(tokens: List<String>, title: String, body: String, data: Map<String, String>): List<String> {
        // Only the count: the title and body name people and teams.
        log.info("Push (not configured) to {} devices", tokens.size)
        return emptyList()
    }

    override suspend fun sendData(tokens: List<String>, data: Map<String, String>): List<String> = emptyList()
}

/**
 * Tells followers about the matches they care about: when one starts, when it ends, and when a followed
 * player passes 50 or 100 runs or takes 5 wickets. Each goes in the inbox and, where a device is
 * registered, out as a push. The scorer isn't told about their own match, and nobody is told the same thing
 * about a match twice.
 */
class Notifier(
    private val social: SocialStore,
    private val push: PushSender,
    private val clock: () -> Long = System::currentTimeMillis,
) : MatchListener {

    override suspend fun changed(before: MatchDetails?, after: MatchDetails) {
        val match = after.match
        val title = "${match.teamA.name} vs ${match.teamB.name}"
        val matchFollowers = followersOf(match) - match.scorerUid
        // A fixture starts when its squads and toss are in, not when the tournament schedules it.
        val started = (before == null && match.status != MatchStatus.SCHEDULED) ||
            (before?.match?.status == MatchStatus.SCHEDULED && match.status == MatchStatus.IN_PROGRESS)
        when {
            started -> notify(matchFollowers, NotificationKind.MATCH_STARTED, match, title, message = "$title has started")
            before != null && before.match.status != MatchStatus.COMPLETED && match.status == MatchStatus.COMPLETED -> {
                val result = resultSummary(match)
                notify(matchFollowers, NotificationKind.MATCH_RESULT, match, title, detail = result, message = "$title: $result")
            }
        }
        if (before != null) milestones(before, after, title)
        liveProgress(before, after, matchFollowers)
    }

    /**
     * Keeps followers' live score notification current: an update at the end of each over and at each
     * wicket (not every ball, to go easy on batteries), and an "ended" message when the match is over.
     * Silent data messages, not inbox entries; the app shows one quiet notification per match.
     */
    private suspend fun liveProgress(before: MatchDetails?, after: MatchDetails, followers: Set<String>) {
        val match = after.match
        // Finished, or put back on the schedule by an undo: either way there's no live score to show.
        val ended = before?.match?.status == MatchStatus.IN_PROGRESS && match.status != MatchStatus.IN_PROGRESS
        val ball = after.deliveries.lastOrNull()?.takeIf { after.deliveries.size > (before?.deliveries?.size ?: 0) }
        val overDone = ball != null && ball.isLegal && (match.innings.lastOrNull()?.legalBalls ?: 0) % 6 == 0
        if (!ended && (match.status != MatchStatus.IN_PROGRESS || ball == null || (!overDone && ball.wicket == null))) return
        val tokens = social.pushTokens(followers).values.flatten()
        if (tokens.isEmpty()) return
        sendLive(tokens, match, ended)
    }

    /**
     * [uid] stopped following a team or player. Their live score notification goes for each of [live] (the
     * team's or player's matches in progress, with rosters) they no longer follow some other way (#221).
     */
    suspend fun unfollowed(uid: String, live: List<Match>) {
        val stale = live.filter { it.status == MatchStatus.IN_PROGRESS && uid !in followersOf(it) }
        if (stale.isEmpty()) return
        val tokens = social.pushTokens(listOf(uid)).values.flatten()
        if (tokens.isEmpty()) return
        stale.forEach { sendLive(tokens, it, ended = true) }
    }

    private suspend fun sendLive(tokens: List<String>, match: Match, ended: Boolean) {
        val data = mapOf(
            "type" to if (ended) "live_ended" else "live",
            "matchId" to match.id,
            "title" to "${match.teamA.name} vs ${match.teamB.name}",
            "score" to match.scoreSummary,
        )
        runCatching { push.sendData(tokens, data) }
            .onSuccess { gone -> social.deletePushTokens(gone) }
            .onFailure { log.warn("Live push failed", it) }
    }

    private suspend fun milestones(before: MatchDetails, after: MatchDetails, title: String) {
        val was = ScoringEngine.compute(before.match, before.deliveries, before.events)
        val now = ScoringEngine.compute(after.match, after.deliveries, after.events)
        fun profileOf(playerId: String) = (after.match.teamA.players + after.match.teamB.players).firstOrNull { it.id == playerId }?.profileId
        for (innings in now.innings) {
            val earlier = was.innings.firstOrNull { it.number == innings.number }
            for (card in innings.batters) {
                val previous = earlier?.batters?.firstOrNull { it.player.id == card.player.id }?.runs ?: 0
                val reached = RUN_MILESTONES.lastOrNull { previous < it && card.runs >= it } ?: continue
                val profile = profileOf(card.player.id) ?: continue
                val followers = social.followers(FollowType.PLAYER, listOf(profile)) - after.match.scorerUid
                notify(
                    followers, NotificationKind.MILESTONE_RUNS, after.match, title, card.player.name, reached, detail = card.player.id,
                    message = "${card.player.name} reached $reached in $title", subjectUid = profile,
                )
            }
            for (card in innings.bowlers) {
                val previous = earlier?.bowlers?.firstOrNull { it.player.id == card.player.id }?.wickets ?: 0
                if (previous >= WICKET_MILESTONE || card.wickets < WICKET_MILESTONE) continue
                val profile = profileOf(card.player.id) ?: continue
                val followers = social.followers(FollowType.PLAYER, listOf(profile)) - after.match.scorerUid
                notify(
                    followers, NotificationKind.MILESTONE_WICKETS, after.match, title, card.player.name, card.wickets, detail = card.player.id,
                    message = "${card.player.name} took ${card.wickets} wickets in $title", subjectUid = profile,
                )
            }
        }
    }

    /**
     * Who won, then the scores: "Royals won by 6 wickets · Strikers 145/6 (20.0) · Royals 146/4 (18.2)". A match
     * that stopped early already ends its summary with how (#218).
     */
    private fun resultSummary(match: Match): String {
        val result = match.result ?: return match.scoreSummary
        if (match.endingLine(result) != null) return match.scoreSummary
        return listOf(match.resultLine(result), match.scoreSummary).filter { it.isNotBlank() }.joinToString(" · ")
    }

    /**
     * A fixture's start time was set, moved or cleared by the organiser [by]: everyone else following either team or
     * a player in it hears, with the new time. A first time reads as the schedule, not a change (#260).
     */
    suspend fun rescheduled(match: Match, previous: Long?, by: String) {
        val title = "${match.teamA.name} vs ${match.teamB.name}"
        val at = match.scheduledAt
        val (kind, message) = when {
            at == null -> NotificationKind.FIXTURE_RESCHEDULED to "$title no longer has a start time"
            previous == null -> NotificationKind.FIXTURE_SCHEDULED to "$title: ${pushTime(at)}"
            else -> NotificationKind.FIXTURE_RESCHEDULED to "$title moved to ${pushTime(at)}"
        }
        notify(
            followersOf(match) - by,
            kind,
            match,
            title,
            detail = at?.toString().orEmpty(),
            message = message,
            // Each new time is news.
            once = false,
        )
    }

    /**
     * "Sat 5 Dec, 4:00 pm". Pushes are worded on the server, which doesn't know each phone's time zone, so this is
     * India's time; the inbox shows the same time in the phone's own zone.
     */
    private fun pushTime(epochMillis: Long): String =
        PUSH_TIME.format(Instant.ofEpochMilli(epochMillis).atZone(PUSH_ZONE)).replace("AM", "am").replace("PM", "pm")

    /**
     * Team news for [uids]: someone asking to join or joining with the code (to the admins), or being let
     * in (to them). Tapping it opens the team. [subjectUid] is the player it names.
     */
    suspend fun teamNotice(uids: Set<String>, kind: NotificationKind, teamId: String, teamName: String, playerName: String, subjectUid: String?) {
        val at = clock()
        // Asking, taking it back and asking again tells the admins once a day, not each time.
        val uids = if (kind == NotificationKind.TEAM_JOIN_REQUEST) uids - social.toldAboutTeam(uids, kind, teamId, playerName, at - JOIN_REQUEST_QUIET_MS) else uids
        if (uids.isEmpty()) return
        social.addNotifications(
            uids.associateWith { Notification(UUID.randomUUID().toString(), kind, matchId = "", matchTitle = teamName, playerName = playerName, createdAt = at, teamId = teamId) },
            subjectUid,
        )
        val tokens = social.pushTokens(uids).values.flatten()
        if (tokens.isEmpty()) return
        val message = when (kind) {
            NotificationKind.TEAM_JOIN_ACCEPTED -> "You're in $teamName"
            NotificationKind.TEAM_JOINED -> "$playerName joined $teamName"
            else -> "$playerName wants to join $teamName"
        }
        runCatching { push.send(tokens, "DesiCrics", message, mapOf("teamId" to teamId)) }
            .onSuccess { gone -> social.deletePushTokens(gone) }
            .onFailure { log.warn("Push failed", it) }
    }

    /**
     * [replier] answered the looking-for post [postId]; [uids] run it (its author and, for a team's post,
     * the team's admins). Tapping it opens the community page, where the reply is under their posts.
     * [replierUid] is recorded so deleting the replier's account clears their name from it.
     */
    suspend fun lookingForReply(uids: Set<String>, postId: String, note: String, replier: String, replierUid: String) {
        if (uids.isEmpty()) return
        val at = clock()
        social.addNotifications(
            uids.associateWith {
                Notification(UUID.randomUUID().toString(), NotificationKind.LOOKING_FOR_REPLY, matchId = "", matchTitle = note, playerName = replier, detail = postId, createdAt = at)
            },
            replierUid,
        )
        val tokens = social.pushTokens(uids).values.flatten()
        if (tokens.isEmpty()) return
        runCatching { push.send(tokens, "DesiCrics", "$replier replied to your post", mapOf("postId" to postId)) }
            .onSuccess { gone -> social.deletePushTokens(gone) }
            .onFailure { log.warn("Push failed", it) }
    }

    /**
     * Tournament entries: someone asking or joining (to the organisers), or what became of an entry (to the
     * team's admins or the player). [name] is the team or player; [detail] says which. Tapping it opens
     * the tournament. [subjectUid] is the player [name] is, when it's a person and not a team.
     */
    suspend fun tournamentNotice(
        uids: Set<String>,
        kind: NotificationKind,
        tournamentId: String,
        tournamentName: String,
        name: String,
        detail: String,
        value: Int? = null,
        subjectUid: String? = null,
    ) {
        if (uids.isEmpty()) return
        val at = clock()
        social.addNotifications(
            uids.associateWith {
                Notification(
                    UUID.randomUUID().toString(), kind, matchId = "", matchTitle = tournamentName, playerName = name, value = value, detail = detail,
                    createdAt = at, tournamentId = tournamentId,
                )
            },
            subjectUid,
        )
        val tokens = social.pushTokens(uids).values.flatten()
        if (tokens.isEmpty()) return
        val team = detail == "team"
        val message = when (kind) {
            NotificationKind.ENTRY_REQUEST -> "$name wants to join $tournamentName"
            NotificationKind.ENTRY_JOINED -> "$name joined $tournamentName"
            NotificationKind.ENTRY_CONFIRMED -> if (team) "$name is in $tournamentName" else "You're in $tournamentName"
            NotificationKind.ENTRY_REJECTED -> if (team) "$tournamentName didn't take $name this time" else "$tournamentName didn't take your entry this time"
            NotificationKind.SQUAD_PLACED -> "You're in $name's squad for $tournamentName"
            NotificationKind.ENTRY_INVITED -> if (team) "$name is invited to $tournamentName" else "You're invited to play in $tournamentName"
            NotificationKind.ENTRY_WITHDRAWN -> "$name left $tournamentName"
            NotificationKind.ENTRY_CLOSING -> "Entries for $tournamentName close within a day; $value waiting for you"
            NotificationKind.SQUAD_OFFER -> "$name want you in their squad for $tournamentName"
            NotificationKind.SQUAD_JOINED -> "$name joined your squad for $tournamentName"
            NotificationKind.ENTRY_PROMOTED -> "A place opened in $tournamentName" + if (team) " for $name" else ""
            else -> tournamentName
        }
        runCatching { push.send(tokens, "DesiCrics", message, mapOf("tournamentId" to tournamentId)) }
            .onSuccess { gone -> social.deletePushTokens(gone) }
            .onFailure { log.warn("Push failed", it) }
    }

    private suspend fun followersOf(match: Match): Set<String> {
        val teams = listOfNotNull(match.teamA.teamId, match.teamB.teamId)
        val players = (match.teamA.players + match.teamB.players).mapNotNull { it.profileId }
        return social.followers(FollowType.TEAM, teams) + social.followers(FollowType.PLAYER, players)
    }

    private suspend fun notify(
        uids: Set<String>,
        kind: NotificationKind,
        match: Match,
        title: String,
        playerName: String? = null,
        value: Int? = null,
        detail: String? = null,
        message: String,
        once: Boolean = true,
        subjectUid: String? = null,
    ) {
        val uids = when {
            !once -> uids
            // A result is told again only if it differs from the last one each follower heard: a wrong winning ball
            // undone and the right one scored, or that correction itself put back (#256).
            kind == NotificationKind.MATCH_RESULT -> {
                val last = social.latestMatchDetails(uids, kind, match.id)
                uids.filterTo(mutableSetOf()) { last[it] != setOf(detail?.take(200)) }
            }
            // Undoing a ball and scoring it again crosses the same line again; followers hear the first time only
            // (#219). A milestone's detail is the player, so two players of the same name are told apart (#267).
            else -> uids - social.toldAboutMatch(uids, kind, match.id, playerName, value, detail)
        }
        if (uids.isEmpty()) return
        val at = clock()
        social.addNotifications(
            uids.associateWith { Notification(UUID.randomUUID().toString(), kind, match.id, title, playerName, value, detail, at) },
            subjectUid,
        )
        val tokens = social.pushTokens(uids).values.flatten()
        if (tokens.isEmpty()) return
        // A push failure mustn't fail the scorer's ball; the inbox already has it.
        runCatching { push.send(tokens, "DesiCrics", message, mapOf("matchId" to match.id)) }
            .onSuccess { gone -> social.deletePushTokens(gone) }
            .onFailure { log.warn("Push failed", it) }
    }

    private companion object {
        val RUN_MILESTONES = listOf(50, 100)
        const val WICKET_MILESTONE = 5
        /** How long after telling admins about someone's join request a fresh one from them stays quiet. */
        const val JOIN_REQUEST_QUIET_MS = 24 * 60 * 60 * 1000L
        val log = LoggerFactory.getLogger(Notifier::class.java)
        val PUSH_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
        val PUSH_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", Locale.ENGLISH)
    }
}
