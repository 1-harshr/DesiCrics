package com.harsh.desicrics.store

import com.harsh.desicrics.api.EntrySettingsRequest
import com.harsh.desicrics.api.MatchDetails
import com.harsh.desicrics.api.SupportRequest
import com.harsh.desicrics.model.AuctionEvent
import com.harsh.desicrics.model.AuctionSettings
import com.harsh.desicrics.model.AuctionStatus
import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.DirectoryEntry
import com.harsh.desicrics.model.DirectoryKind
import com.harsh.desicrics.model.EntryStatus
import com.harsh.desicrics.model.FollowType
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchEvent
import com.harsh.desicrics.model.LookingForKind
import com.harsh.desicrics.model.Notification
import com.harsh.desicrics.model.NotificationKind
import com.harsh.desicrics.model.OrganiserRole
import com.harsh.desicrics.model.Player
import com.harsh.desicrics.model.PlayerMatchLine
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.model.Tournament
import com.harsh.desicrics.model.TournamentSummary
import com.harsh.desicrics.model.TournamentTeam
import com.harsh.desicrics.model.UserProfile

/**
 * Persistence boundary. Routes and services only see these interfaces, so any SQL database works by
 * changing DATABASE_URL, and a non-SQL store only needs new implementations of these interfaces.
 */
interface UserStore {
    suspend fun get(uid: String): UserProfile?
    suspend fun upsert(profile: UserProfile)
}

interface MatchStore {
    /**
     * A page of matches, newest first. A non-blank [city] keeps those of that city's teams and hosts, whatever [scope].
     * With no [status] ("All"), live matches come first on the first page and are left out of the 30 the page otherwise holds.
     */
    suspend fun feedPage(status: com.harsh.desicrics.model.MatchStatus?, before: Long?, afterId: String, uid: String, scope: String?, city: String? = null): List<Match>
    suspend fun recent(limit: Int): List<Match>

    /**
     * The [limit] newest-made scheduled matches (of [city]'s teams and hosts, when it isn't blank), plus every
     * other scheduled fixture of the tournaments among them, so a league that makes all its matchdays at once
     * keeps Matchday 1 when the window only reaches its last ones. In no particular order.
     */
    suspend fun upcoming(limit: Int, city: String? = null): List<Match>

    suspend fun details(matchId: String): MatchDetails?

    /** Newest first: matches [profileId] played in, scored or created. */
    suspend fun forPlayer(profileId: String, limit: Int): List<Match>
    /** Matches the saved team played or is due to play, newest first. */
    suspend fun forTeam(teamId: String, limit: Int): List<Match>
    /** Every completed match the saved team played, without rosters, newest first. */
    suspend fun completedForTeamSummaries(teamId: String): List<Match>

    /** A tournament's fixtures (without rosters), by round. */
    suspend fun forTournament(tournamentId: String): List<Match>

    /** Turns a scheduled fixture into a match in play with [match]'s squads and toss. False if it had already started. */
    suspend fun startFixture(match: Match): Boolean

    suspend fun setSchedule(matchId: String, scheduledAt: Long?)

    /** Deletes those of [matchIds] that are still scheduled fixtures, nothing played; returns how many went. */
    suspend fun deleteScheduled(matchIds: Collection<String>): Int

    /** Makes [uid] the match's scorer, e.g. the organiser who records a walkover. */
    suspend fun setScorer(matchId: String, uid: String)

    /** Profile IDs who played in each of [matchIds]. */
    suspend fun profileIds(matchIds: Collection<String>): Map<String, Set<String>>

    /** Newest first: matches either of whose teams is named like [query]. */
    suspend fun search(query: String, limit: Int): List<Match>

    /** Completed matches between two saved teams, for city rankings. */
    suspend fun completedBetweenSavedTeams(): List<Match>

    /** Match rows (without rosters) where saved teams [teamId] and [otherId] played each other. */
    suspend fun between(teamId: String, otherId: String): List<Match>

    /** Newest first: up to [limit] completed matches saved team [teamId] played, with their balls. */
    suspend fun completedForTeam(teamId: String, limit: Int): List<MatchDetails>

    /** Profile IDs who played for [teamId] in its latest match. */
    suspend fun lastSquad(teamId: String): List<String>

    /** Saves the match and its roster together. */
    suspend fun create(match: Match)

    /**
     * Saves the ball and the refreshed match row in one transaction.
     * Returns false if a ball with the same sequence number already exists.
     */
    suspend fun addDelivery(match: Match, delivery: Delivery): Boolean

    /** Saves the event and the refreshed match row in one transaction. Returns false if [MatchEvent.seq] is taken. */
    suspend fun addEvent(match: Match, event: MatchEvent): Boolean

    /**
     * Removes the ball or event numbered [seq] and saves the refreshed match row in one transaction.
     * Returns false if neither existed.
     */
    suspend fun removeEntry(match: Match, seq: Int): Boolean

    /** Adds a player to one side of an existing match, after the current squad. */
    suspend fun addPlayer(matchId: String, side: TeamSide, player: Player)

    /** Saves a handover code for the match, replacing any earlier one. False if [code] is already in use. */
    suspend fun saveHandover(matchId: String, code: String, expiresAt: Long): Boolean

    /**
     * Uses up [code]: if it's still valid at [now], [newScorer] becomes the match's scorer. Returns the
     * match ID, or null if the code is unknown or expired.
     */
    suspend fun takeHandover(code: String, now: Long, newScorer: String): String?

    /** Matches with balls bowled but no per-innings scores, i.e. scored before scores were stored. */
    suspend fun idsMissingInningsScores(): List<String>

    /** Saves the match row's score fields (summary, status, result, innings). */
    suspend fun updateScore(match: Match)
}

/** Players across matches: users and the placeholders team admins add. See [com.harsh.desicrics.model.PlayerSummary]. */
interface PlayerStore {
    /** Creates or refreshes the player row of a user from their profile. */
    suspend fun syncUser(profile: UserProfile)

    /** False if [claimCode] is taken; the caller retries with another. */
    suspend fun createPlaceholder(id: String, name: String, phone: String, claimCode: String, createdBy: String, at: Long): Boolean

    suspend fun summaries(ids: Collection<String>): Map<String, PlayerSummary>

    /** Users (not placeholders) whose name contains [query], or whose phone ends with its digits. */
    suspend fun search(query: String, limit: Int): List<PlayerSummary>

    /** Unclaimed placeholders created with [phone] (normalised to its last 10 digits). */
    suspend fun placeholdersWithPhone(phone: String): List<PlayerSummary>

    /** The placeholder with this claim code, if any. */
    suspend fun placeholderByCode(code: String): PlayerSummary?

    suspend fun claimCodes(ids: Collection<String>): Map<String, String>

    /**
     * Moves everything [placeholderId] did to [userId] (team places, match appearances) and deletes the
     * placeholder, in one transaction. Returns false if it was no longer a placeholder.
     */
    suspend fun merge(placeholderId: String, userId: String): Boolean

    /** Clears a deleted account's personal data, follows, inbox and push tokens, keeping the rows old scorecards point at. */
    suspend fun anonymise(uid: String, at: Long)
}

interface TeamStore {
    /** Saves the team with [adminId] as its first admin. False if [team]'s join code is taken. */
    suspend fun create(team: SavedTeam, adminId: String, at: Long, lineup: List<com.harsh.desicrics.api.SquadPlayer> = emptyList()): Boolean

    /** With every member's role and summary, the join code, and placeholders' claim codes left for the caller to strip. */
    suspend fun get(teamId: String): SavedTeam?

    suspend fun forPlayer(profileId: String): List<TeamSummary>

    suspend fun rename(teamId: String, name: String, city: String)

    /** False if they were already a member. */
    suspend fun addMember(teamId: String, profileId: String, role: TeamRole, at: Long): Boolean

    /**
     * Whether the team already has an unclaimed placeholder for this person: one with the same phone
     * number, or, when [phone] is blank, one with the same name (any case) and no number.
     */
    suspend fun hasPlaceholder(teamId: String, name: String, phone: String): Boolean

    suspend fun setRole(teamId: String, profileId: String, role: TeamRole)

    suspend fun removeMember(teamId: String, profileId: String)

    /** A match, tournament or looking-for post names the team, so [deleteIfUnused] would keep it. */
    suspend fun inUse(teamId: String): Boolean

    /**
     * Deletes the team with its members, join requests, follows and notifications, unless a match,
     * tournament or looking-for post still names it. False if it's in use and was kept.
     */
    suspend fun deleteIfUnused(teamId: String): Boolean

    suspend fun byJoinCode(code: String): String?

    /** False if [code] is taken. */
    suspend fun setJoinCode(teamId: String, code: String): Boolean

    suspend fun setLogo(teamId: String, url: String?)

    /** Teams whose name contains [query], or with that code; every team for a blank one. By name, a page at a time. */
    suspend fun search(query: String, limit: Int, offset: Long = 0): List<TeamSummary>

    /** Teams [profileId] belongs to, for removing them when the account is deleted. */
    suspend fun teamIdsOf(profileId: String): List<String>

    /** Teams [profileId] has asked to join and is still waiting on, by name. */
    suspend fun requestedBy(profileId: String): List<TeamSummary>

    /** False if they'd already asked. */
    suspend fun addJoinRequest(teamId: String, profileId: String, at: Long): Boolean

    /** Who's asking to join, oldest first. */
    suspend fun joinRequests(teamId: String): List<String>

    suspend fun hasJoinRequest(teamId: String, profileId: String): Boolean

    /** False if there was no such request. */
    suspend fun deleteJoinRequest(teamId: String, profileId: String): Boolean
}

interface SupportStore {
    suspend fun save(id: String, uid: String, request: SupportRequest, at: Long)
}

/** Reports and blocks. */
interface SafetyStore {
    suspend fun report(id: String, uid: String, request: com.harsh.desicrics.api.ReportRequest, at: Long)
    /** Does nothing if they're already blocked. */
    suspend fun block(uid: String, blockedUid: String, at: Long)
    suspend fun unblock(uid: String, blockedUid: String)
    /** Who [uid] blocked, latest first. */
    suspend fun blockedBy(uid: String): List<String>
    /** Everyone with a block between them and [uid], whoever made it. */
    suspend fun hiddenFrom(uid: String): Set<String>
}

/** Follows, the notification inbox and push tokens. */
interface SocialStore {
    suspend fun follow(uid: String, type: FollowType, targetId: String, at: Long)
    suspend fun unfollow(uid: String, type: FollowType, targetId: String)
    suspend fun follows(uid: String): List<Pair<FollowType, String>>
    /** Users following any of [targetIds] of [type]. */
    suspend fun followers(type: FollowType, targetIds: Collection<String>): Set<String>
    suspend fun followerCount(type: FollowType, targetId: String): Int

    /** Stores each recipient's notification; [subjectUid] is the user they name, if any (see [com.harsh.desicrics.db.NotificationsTable.subjectUid]). */
    suspend fun addNotifications(notifications: Map<String, Notification>, subjectUid: String? = null)
    suspend fun notifications(uid: String, limit: Int): List<Notification>
    /** Those of [uids] who were sent a [kind] notice about [playerName] and [teamId] at or after [since]. */
    suspend fun toldAboutTeam(uids: Collection<String>, kind: NotificationKind, teamId: String, playerName: String, since: Long): Set<String>
    /**
     * Those of [uids] who were already sent a [kind] notice about [matchId], for the same [playerName] and [value],
     * and, when [detail] isn't null, with that same detail.
     */
    suspend fun toldAboutMatch(uids: Collection<String>, kind: NotificationKind, matchId: String, playerName: String?, value: Int?, detail: String? = null): Set<String>
    /**
     * For each of [uids] sent a [kind] notice about [matchId], the details of the latest one: usually one, more only
     * when several were sent in the same millisecond.
     */
    suspend fun latestMatchDetails(uids: Collection<String>, kind: NotificationKind, matchId: String): Map<String, Set<String?>>
    suspend fun unreadCount(uid: String): Int
    suspend fun markAllRead(uid: String, at: Long)

    suspend fun savePushToken(uid: String, token: String, platform: String, at: Long)
    suspend fun pushTokens(uids: Collection<String>): Map<String, List<String>>
    suspend fun deletePushTokens(tokens: Collection<String>)
    /** Removes [token] if it is registered to [uid]; someone else's registration of it is left alone. */
    suspend fun deletePushToken(uid: String, token: String)
}

interface TournamentStore {
    suspend fun create(tournament: Tournament)
    /** With its organisers (named) and entered teams. */
    suspend fun get(tournamentId: String): Tournament?
    /** Tournaments [uid] organises, plays in, or that a team they belong to is in. */
    suspend fun forUser(uid: String): List<TournamentSummary>
    /**
     * Tournaments that haven't started and take teams or players before [now], in [city] (any case) unless
     * it's blank; soonest start first, then newest.
     */
    suspend fun open(city: String, now: Long, limit: Int): List<TournamentSummary>
    /** Every tournament in [city] (any case) unless it's blank, newest first, with whether it started and finished. */
    suspend fun browse(city: String, limit: Int): List<TournamentSummary>
    /** Tournaments whose name contains [query] (any case), newest first, as [browse] describes them. */
    suspend fun search(query: String, limit: Int): List<TournamentSummary>
    /** False if the team was already entered. */
    suspend fun addTeam(tournamentId: String, team: TournamentTeam): Boolean
    suspend fun setTeamStatus(tournamentId: String, teamId: String, status: EntryStatus)
    /** Removes the team and its squad; players who entered on their own go back to the pool. */
    suspend fun removeTeam(tournamentId: String, teamId: String)
    suspend fun setEntry(tournamentId: String, settings: EntrySettingsRequest)
    /** False if the player is already in the tournament, in the pool or a squad. */
    suspend fun addPlayer(tournamentId: String, profileId: String, teamId: String?, status: EntryStatus, fromPool: Boolean, addedBy: String, at: Long): Boolean
    /**
     * Puts [profileIds] in [teamId]'s squad: new players are added, pool players move in, and anyone already
     * in another squad is left where they are.
     */
    suspend fun fillSquad(tournamentId: String, teamId: String, profileIds: Collection<String>, addedBy: String, at: Long)
    /** Moves a player to [teamId]'s squad (dropping their offers), or the pool when it's null. */
    suspend fun setPlayer(tournamentId: String, profileId: String, teamId: String?, status: EntryStatus)
    /** Also drops any squad offers to them. */
    suspend fun removePlayer(tournamentId: String, profileId: String)
    /** False if that team has already asked. */
    suspend fun addOffer(tournamentId: String, profileId: String, teamId: String, offeredBy: String, at: Long): Boolean
    suspend fun removeOffer(tournamentId: String, profileId: String, teamId: String)
    /**
     * Tournaments whose entry closes after [from] and by [until], not yet reminded, marked reminded as
     * they're returned, so each is reminded once.
     */
    suspend fun claimReminders(from: Long, until: Long): List<String>
    /** Notes a squad change made after the start. */
    suspend fun addSquadChange(tournamentId: String, teamId: String, profileId: String, added: Boolean, by: String, at: Long)
    suspend fun addOrganiser(tournamentId: String, uid: String, role: OrganiserRole)
    /** Fixes the teams' groups, drops unconfirmed teams and players, and marks it started. False if it already was. */
    suspend fun markStarted(tournamentId: String, teams: List<TournamentTeam>): Boolean
}

/** The stats projection: one line per linked player per completed match. */
interface StatsStore {
    /** Replaces every line of [matchId] with [lines] (none, if it's no longer complete). */
    suspend fun replace(matchId: String, lines: List<PlayerMatchLine>)
    suspend fun forProfiles(profileIds: Collection<String>): List<PlayerMatchLine>
    suspend fun forTournament(tournamentId: String): List<PlayerMatchLine>
    /** Completed matches with no lines yet, e.g. finished before stats existed. */
    suspend fun completedMatchesWithoutLines(): List<String>
    /** Profile IDs of users who live in [city] (any case). */
    suspend fun profilesInCity(city: String): List<String>
}

/** Small uploaded pictures: profile photos and team logos. */
interface ImageStore {
    suspend fun save(id: String, ownerUid: String, contentType: String, bytes: ByteArray, at: Long)
    /** The content type and bytes, or null. */
    suspend fun get(id: String): Pair<String, ByteArray>?
}

/** "Looking for" posts and the directory. Rows come back raw; the service attaches people and teams. */
interface CommunityStore {
    data class PostRow(
        val id: String, val authorUid: String, val kind: LookingForKind, val city: String, val date: Long,
        val note: String, val teamId: String?, val open: Boolean,
    )
    data class ResponseRow(val uid: String, val message: String, val phone: String, val createdAt: Long)

    suspend fun addPost(post: PostRow, at: Long)
    suspend fun post(id: String): PostRow?
    /** Open posts in [city] (any case) from [fromDate] on, soonest first. */
    suspend fun openPosts(city: String, kind: LookingForKind?, fromDate: Long): List<PostRow>
    /** Posts [uid] wrote or that are for one of [teamIds], newest first. */
    suspend fun postsBy(uid: String, teamIds: Collection<String> = emptyList()): List<PostRow>
    suspend fun close(id: String)
    /** False if they already responded. */
    suspend fun respond(postId: String, response: ResponseRow): Boolean
    suspend fun responses(postId: String): List<ResponseRow>
    suspend fun responseCounts(postIds: Collection<String>): Map<String, Int>
    /** Which of [postIds] [uid] has responded to. */
    suspend fun respondedTo(uid: String, postIds: Collection<String>): Set<String>

    suspend fun addEntry(entry: DirectoryEntry, at: Long)
    suspend fun entries(city: String, kind: DirectoryKind?): List<DirectoryEntry>
    suspend fun entry(id: String): DirectoryEntry?
    suspend fun removeEntry(id: String)

    /** Saved teams based in [city] (any case). */
    suspend fun teamIdsInCity(city: String): List<String>
}

/** Player auctions: one per tournament, its pool, and its append-only event log. Rows come back raw; the service attaches people. */
interface AuctionStore {
    data class AuctionRow(
        val id: String, val tournamentId: String, val tournamentName: String, val settings: AuctionSettings,
        val status: AuctionStatus, val createdBy: String, val createdAt: Long,
    )
    data class PlayerRow(
        val profileId: String, val basePrice: Int, val category: String?, val requested: Boolean,
        val retainedBy: String?, val retainedPrice: Int?, val addedAt: Long,
    )

    /** False if the tournament already has an auction. */
    suspend fun create(auction: AuctionRow): Boolean
    suspend fun get(auctionId: String): AuctionRow?
    suspend fun idForTournament(tournamentId: String): String?
    suspend fun updateSettings(auctionId: String, settings: AuctionSettings)
    /** Auctions in any of [statuses], e.g. live ones whose clock needs restarting. */
    suspend fun idsWithStatus(statuses: Collection<AuctionStatus>): List<String>

    /** The pool, oldest first. */
    suspend fun players(auctionId: String): List<PlayerRow>
    /** False if they're already in the pool. */
    suspend fun addPlayer(auctionId: String, player: PlayerRow): Boolean
    suspend fun updatePlayer(auctionId: String, player: PlayerRow)
    /** False if they weren't in the pool. */
    suspend fun removePlayer(auctionId: String, profileId: String): Boolean

    /** In order. */
    suspend fun events(auctionId: String): List<AuctionEvent>
    /** Appends [event] and sets the auction's [status] in one transaction. False if [AuctionEvent.seq] is taken. */
    suspend fun addEvent(auctionId: String, event: AuctionEvent, status: AuctionStatus, by: String?, at: Long): Boolean
}
