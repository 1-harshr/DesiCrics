package com.harsh.desicrics.ui.match
import com.harsh.desicrics.model.AbandonReason
import com.harsh.desicrics.model.MatchEnding
import com.harsh.desicrics.api.EndBeforeStartRequest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.harsh.desicrics.api.HandoverCode
import com.harsh.desicrics.api.SquadRequest
import com.harsh.desicrics.api.StartFixtureRequest
import com.harsh.desicrics.api.MatchDetails
import com.harsh.desicrics.api.TournamentError
import com.harsh.desicrics.data.api.ApiException
import com.harsh.desicrics.data.AuthRepository
import com.harsh.desicrics.data.MatchRepository
import com.harsh.desicrics.data.SocialRepository
import com.harsh.desicrics.data.TeamRepository
import com.harsh.desicrics.data.TournamentRepository
import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.DismissalKind
import com.harsh.desicrics.model.ExtraType
import com.harsh.desicrics.model.FieldZone
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchEvent
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.TeamMember
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.model.Tournament
import com.harsh.desicrics.model.TournamentDetails
import com.harsh.desicrics.model.TournamentTeam
import com.harsh.desicrics.tournament.TournamentEngine
import com.harsh.desicrics.ui.teams.attempt
import kotlinx.coroutines.Job
import com.harsh.desicrics.model.Wicket
import com.harsh.desicrics.scoring.DeliveryError
import com.harsh.desicrics.scoring.InningsState
import com.harsh.desicrics.scoring.MatchState
import com.harsh.desicrics.scoring.ScoringEngine
import com.harsh.desicrics.scoring.validate
import com.harsh.desicrics.scoring.warnings
import com.harsh.desicrics.util.nowMillis
import com.harsh.desicrics.util.whileWatched
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Players the scorer picked for slots the engine left empty (innings start, after a wicket, new over). */
data class Selection(
    val strikerId: String? = null,
    val nonStrikerId: String? = null,
    val bowlerId: String? = null,
)

/**
 * Keeps the scorer's picks that still apply after a save, e.g. a new striker picked before the other
 * batter retired. A pick is dropped once the engine fills that slot or the player can't come in, and
 * the bowler pick after any new ball, so a finished over always asks who bowls next. Undoing [undone]
 * hands back its batters and bowler for any slot that leaves empty, e.g. both openers after undoing the
 * innings' first ball, as they were picked before it was bowled. Its batters win over a batter picked
 * since: that pick filled a gap the undone ball made, such as a new batter after a wicket (#234).
 */
internal fun Selection.stillValid(innings: InningsState, ballAdded: Boolean, undone: Delivery? = null): Selection {
    val canComeIn = innings.canComeIn.map { it.id }.toSet()
    val back = undone?.takeIf { it.innings == innings.number }
    val striker = listOf(back?.strikerId, strikerId).firstOrNull { innings.strikerId == null && it != null && it in canComeIn }
    val nonStriker = listOf(back?.nonStrikerId, nonStrikerId)
        .firstOrNull { innings.nonStrikerId == null && it != null && it in canComeIn && it != striker }
    return Selection(
        strikerId = striker,
        nonStrikerId = nonStriker,
        bowlerId = if (innings.bowlerId != null || ballAdded) null else bowlerId ?: undone?.bowlerId,
    )
}

/**
 * Picks made for [innings] (the openers and opening bowler of the next one) before an undo took the match back
 * over the innings break. They wait for that innings to start again, so re-scoring the ball doesn't ask for them
 * all over again (#188).
 */
data class LaterPicks(val innings: Int, val selection: Selection)

/** [playerId] picked again for the crease's empty slot, e.g. after undoing a declaration that carried them. */
internal fun Selection.withNewBatter(playerId: String?, innings: InningsState): Selection = when {
    playerId == null -> this
    innings.strikerId == null -> copy(strikerId = playerId)
    innings.nonStrikerId == null -> copy(nonStrikerId = playerId)
    else -> this
}

/** Why the last action didn't go through. The screen picks the text. */
sealed interface ScoringError {
    /** The engine rejected the ball before it was sent. */
    data class Rejected(val error: DeliveryError) : ScoringError
    data object SaveFailed : ScoringError
    data object LoadFailed : ScoringError
    /** A finished tournament fixture can't be reopened: a fixture its result decided has already started. */
    data object NextRoundStarted : ScoringError
}

/**
 * The team as it plays in [tournament]: its tournament squad, which can include players from the pool who
 * aren't members. Teams entered before squads existed have none, and pick from all their members.
 */
private fun SavedTeam.inSquad(tournament: Tournament?): SavedTeam {
    val squad = tournament?.squad(id).orEmpty().map { it.player }
    if (squad.isEmpty()) return this
    val roles = members.associate { it.player.profileId to it.role }
    val ids = squad.map { it.profileId }.toSet()
    return copy(members = squad.map { TeamMember(it, roles[it.profileId] ?: TeamRole.MEMBER) }, lastSquad = lastSquad.filter { it in ids })
}

/** What starting a scheduled fixture needs: the teams to pick squads from, and whether the caller organises it. */
data class FixtureSetup(
    val canStart: Boolean,
    val teamA: SavedTeam?,
    val teamB: SavedTeam?,
    val starting: Boolean = false,
    val failed: Boolean = false,
    /**
     * A reopened fixture in the round before decides who plays this one, so it can't start or end yet: known
     * when the setup loads, or when the server refused.
     */
    val waiting: Boolean = false,
    /** The tournament, or a team the caller needs to start it, didn't load. */
    val loadFailed: Boolean = false,
    /** Still loading, the first time or after [loadFailed]. */
    val loading: Boolean = false,
    /** How many groups the fixture's tournament has, so a one-group league says "Matchday 2", not "Group A". */
    val groups: Int = 1,
)

/**
 * The first load is still running, so whether the caller can start the fixture isn't known yet: a spinner,
 * not "hasn't started yet", which would read as "you can't start it" (#210). A retry after a failure keeps
 * the error on show with its own spinner instead.
 */
internal val FixtureSetup?.checking: Boolean
    get() = this == null || (loading && !loadFailed)

/**
 * Loads what starting a scheduled [match] needs. A tournament that doesn't load leaves the caller's part
 * unknown, and a team that doesn't load leaves an organiser unable to pick its squad: either is a failure
 * worth retrying, rather than quietly turning the organiser into a viewer.
 */
internal suspend fun fixtureSetup(
    match: Match,
    uid: String?,
    tournament: suspend (id: String) -> TournamentDetails,
    team: suspend (id: String) -> SavedTeam,
): FixtureSetup {
    val tournamentId = match.fixture?.tournamentId
    var failed = false
    val details = tournamentId?.let { id -> attempt { tournament(id) }.onFailure { failed = true }.getOrNull() }
    val loaded = details?.tournament
    val organiser = if (tournamentId == null) match.createdBy == uid else loaded?.isOrganiser(uid) == true
    var teamFailed = false
    suspend fun load(id: String?) = id?.let { attempt { team(it).inSquad(loaded) }.onFailure { teamFailed = true }.getOrNull() }
    val teamA = load(match.teamA.teamId)
    val teamB = load(match.teamB.teamId)
    // A friendly match starts from its own lineups, so only a fixture needs its teams.
    // Said up front rather than only when Start is refused (#244).
    val waiting = details != null && TournamentEngine.waitsForReopened(details.tournament, details.fixtures, match)
    return FixtureSetup(
        organiser, teamA, teamB,
        waiting = waiting,
        loadFailed = failed || (organiser && tournamentId != null && teamFailed),
        groups = loaded?.groups ?: 1,
    )
}

/** A ball that breaks match rules set to warn, waiting for the scorer to record it anyway or drop it. */
data class PendingBall(val delivery: Delivery, val warnings: List<DeliveryError>)

data class MatchUiState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val match: Match? = null,
    val deliveries: List<Delivery> = emptyList(),
    val events: List<MatchEvent> = emptyList(),
    val state: MatchState? = null,
    val isScorer: Boolean = false,
    val selection: Selection = Selection(),
    /** A ball or undo is being saved; scoring is paused until the server confirms. */
    val saving: Boolean = false,
    /** The latest refresh failed; the last good scorecard stays on screen. */
    val offline: Boolean = false,
    val reconciling: Boolean = false,
    val confirmedAt: Long? = null,
    val error: ScoringError? = null,
    val pendingBall: PendingBall? = null,
    /** Shown to the scorer until dismissed, so someone else can take over. */
    val handoverCode: HandoverCode? = null,
    val handoverFailed: Boolean = false,
    /** For a tournament fixture that hasn't started: whether the caller can start it, and its two saved teams. */
    val fixture: FixtureSetup? = null,
    /** The name of the tournament a fixture belongs to, once loaded, for the scoreboard. */
    val tournamentName: String? = null,
    /** The tournament a fixture belongs to, once loaded: its groups and seeds. */
    val tournament: Tournament? = null,
    /** The next innings' picks, kept while an undo has the match back before the innings break. */
    val laterPicks: LaterPicks? = null,
    /** That tournament's fixtures, as loaded with it, so a playoff after a league goes by league finish. */
    val tournamentFixtures: List<Match> = emptyList(),
) {
    /**
     * The team a finished knockout fixture sent through without winning it (a tie, no result or call-off goes
     * to the higher seed), once its tournament has loaded, so the result can say who went through and why.
     */
    val throughOnSeed: TournamentTeam?
        get() {
            val tournament = tournament ?: return null
            val result = state?.result ?: return null
            val finished = state.match.copy(status = MatchStatus.COMPLETED, result = result)
            val fixtures = tournamentFixtures.map { if (it.id == finished.id) finished else it }
            return runCatching { TournamentEngine.throughOnSeed(tournament, finished, fixtures) }.getOrNull()
        }

    val strikerId: String? get() = state?.current?.strikerId ?: selection.strikerId
    val nonStrikerId: String? get() = state?.current?.nonStrikerId ?: selection.nonStrikerId
    val bowlerId: String? get() = state?.current?.bowlerId ?: selection.bowlerId

    /** The last batter is on their own, which the match's rules allow. */
    val battingAlone: Boolean
        get() {
            val innings = state?.current ?: return false
            return state.match.rules.lastManStands && strikerId != null && nonStrikerId == null &&
                innings.canComeIn.none { it.id != strikerId }
        }

    val canScore: Boolean
        get() = isScorer && state?.isComplete == false && !saving && !reconciling &&
            strikerId != null && (nonStrikerId != null || battingAlone) && bowlerId != null

    val canUndo: Boolean get() = isScorer && (deliveries.isNotEmpty() || events.isNotEmpty()) && !saving && !reconciling

    /** The scorer can retire batters, swap ends and so on between balls. */
    val canEdit: Boolean get() = isScorer && state?.isComplete == false && !saving && !reconciling

    /**
     * Both batters are in and can change ends. When both were just picked it only swaps the picks; otherwise
     * the swap is recorded, and a new batter picked next to one who's been in takes the other end with it (#235).
     */
    val canSwapEnds: Boolean
        get() = state?.current != null && canEdit && strikerId != null && nonStrikerId != null

    /** The picks with ends swapped, when no ball has been bowled to either batter yet, so there's nothing to record. */
    internal val swappedPicks: Selection?
        get() {
            val innings = state?.current ?: return null
            if (innings.strikerId != null || innings.nonStrikerId != null) return null
            return selection.copy(strikerId = selection.nonStrikerId, nonStrikerId = selection.strikerId)
        }

    val nextSeq: Int get() = (deliveries.map { it.seq } + events.map { it.seq }).maxOrNull()?.plus(1) ?: 0

    /**
     * Retiring [playerId] now would leave nobody to bat, so it would end the innings (in the chase, the
     * match). The engine decides, with the match's rules on who may come back.
     */
    fun retireEndsInnings(playerId: String, out: Boolean): Boolean {
        val match = match ?: return false
        val current = state?.current ?: return false
        if (state.isComplete) return false
        val after = ScoringEngine.compute(match, deliveries, events + MatchEvent.Retire(nextSeq, current.number, playerId, out))
        return after.isComplete || after.current.number != current.number
    }
}

class MatchViewModel(
    private val matchId: String,
    private val matchRepository: MatchRepository,
    authRepository: AuthRepository,
    private val social: SocialRepository,
    private val tournaments: TournamentRepository,
    private val teams: TeamRepository,
) : ViewModel() {

    /** The public scorecard anyone can open. */
    val shareLink: String = social.matchLink(matchId)
    val overlayLink: String = social.overlayLink(matchId)


    private val uid = authRepository.currentUser?.uid

    private val _state = MutableStateFlow(MatchUiState())
    val state: StateFlow<MatchUiState> = _state

    /** Bumped after each write to restart polling, so an in-flight poll can't roll back what we just saved. */
    private val refreshes = MutableStateFlow(0)

    init {
        // The live scorecard runs only while the screen is on show; it catches up when it comes back.
        viewModelScope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            _state.whileWatched { refreshes.flatMapLatest { matchRepository.observeMatch(matchId) } }.collect { result ->
                result.fold(
                    onSuccess = { snapshot ->
                        _state.update { current ->
                            when {
                                snapshot == null -> current.copy(loading = false, notFound = true)
                                // Don't let a poll overwrite the local state mid-save.
                                current.saving -> current
                                else -> current.withSnapshot(snapshot).copy(offline = false).also {
                                    if (snapshot.match.status == MatchStatus.SCHEDULED) loadFixtureSetup(snapshot.match)
                                    else snapshot.match.fixture?.let { loadTournamentName(it.tournamentId) }
                                }
                            }
                        }
                    },
                    onFailure = {
                        _state.update {
                            if (it.match == null) it.copy(loading = false, error = ScoringError.LoadFailed) else it.copy(offline = true)
                        }
                    },
                )
            }
        }
    }

    fun selectStriker(playerId: String) = _state.update { it.copy(selection = it.selection.copy(strikerId = playerId)) }

    fun selectNonStriker(playerId: String) = _state.update { it.copy(selection = it.selection.copy(nonStrikerId = playerId)) }

    fun selectBowler(playerId: String) = _state.update { it.copy(selection = it.selection.copy(bowlerId = playerId)) }

    fun dismissError() = _state.update { it.copy(error = null) }

    /** Starts watching the match again after it failed to load. */
    fun retry() {
        _state.update { it.copy(loading = true, error = null) }
        refreshes.update { it + 1 }
    }

    /** [zone] is where the shot went, when the match keeps a wagon wheel. */
    fun recordRuns(runs: Int, zone: FieldZone? = null) = record(runsOffBat = runs, zone = zone)

    /**
     * On a no-ball [runs] came off the bat, or were run as byes or leg byes when [byes], which the laws count as
     * no-ball extras. [zone] is where a shot off the bat went, when the match keeps a wagon wheel.
     */
    fun recordExtra(extra: ExtraType, runs: Int, byes: Boolean = false, zone: FieldZone? = null) {
        val penalty = _state.value.match?.rules?.penalty(extra) ?: return
        when (extra) {
            // A wide is worth its penalty plus whatever the batters ran.
            ExtraType.WIDE -> record(extra = extra, extraRuns = penalty + runs)
            ExtraType.NO_BALL ->
                if (byes) record(extra = extra, extraRuns = penalty + runs)
                else record(runsOffBat = runs, extra = extra, extraRuns = penalty, zone = zone.takeIf { runs > 0 })
            ExtraType.BYE, ExtraType.LEG_BYE -> record(extra = extra, extraRuns = runs)
        }
    }

    /**
     * [runsCompleted] only counts for dismissals that allow runs, like a run out; every other one ends the ball
     * with no runs. [ball] is [ExtraType.WIDE] or [ExtraType.NO_BALL] when the wicket fell off one, null for a
     * legal ball. [runsAs] is [ExtraType.BYE] or [ExtraType.LEG_BYE] when the completed runs weren't off the bat.
     */
    fun recordWicket(
        kind: DismissalKind,
        playerOutId: String,
        fielderId: String?,
        runsCompleted: Int = 0,
        ball: ExtraType? = null,
        runsAs: ExtraType? = null,
    ) {
        val rules = _state.value.match?.rules ?: return
        val runs = if (kind.allowsRuns) runsCompleted else 0
        val wicket = Wicket(kind, playerOutId, fielderId)
        val byes = runsAs == ExtraType.BYE || runsAs == ExtraType.LEG_BYE
        when (ball) {
            ExtraType.WIDE -> record(extra = ball, extraRuns = rules.penalty(ball) + runs, wicket = wicket)
            ExtraType.NO_BALL ->
                if (byes) record(extra = ball, extraRuns = rules.penalty(ball) + runs, wicket = wicket)
                else record(runsOffBat = runs, extra = ball, extraRuns = rules.penalty(ball), wicket = wicket)
            else ->
                if (byes && runs > 0) record(extra = runsAs, extraRuns = runs, wicket = wicket)
                else record(runsOffBat = runs, wicket = wicket)
        }
    }

    private fun record(
        runsOffBat: Int = 0,
        extra: ExtraType? = null,
        extraRuns: Int = 0,
        wicket: Wicket? = null,
        zone: FieldZone? = null,
    ) {
        val ui = _state.value
        if (!ui.canScore) return
        val match = ui.match ?: return
        val wideOrNoBall = extra == ExtraType.WIDE || extra == ExtraType.NO_BALL
        val delivery = Delivery(
            seq = ui.nextSeq,
            innings = ui.state!!.current.number,
            strikerId = ui.strikerId!!,
            nonStrikerId = ui.nonStrikerId,
            bowlerId = ui.bowlerId!!,
            runsOffBat = runsOffBat,
            extra = extra,
            extraRuns = extraRuns,
            wicket = wicket,
            timestamp = nowMillis(),
            extraPenalty = if (extra != null && wideOrNoBall) match.rules.penalty(extra) else 1,
            countsAsBall = wideOrNoBall && match.rules.countsAsBall(extra),
            zone = zone,
        )
        // The same check the server runs, so a mistake shows straight away and in the user's language.
        ui.state.validate(delivery, delivery.seq)?.let { error ->
            _state.update { it.copy(error = ScoringError.Rejected(error)) }
            return
        }
        val warnings = ui.state.warnings(delivery)
        if (warnings.isNotEmpty()) {
            _state.update { it.copy(pendingBall = PendingBall(delivery, warnings)) }
            return
        }
        save { matchRepository.recordDelivery(match.id, delivery) }
    }

    /** The scorer read the warning and wants the ball recorded anyway. */
    fun recordPendingBall() {
        val ui = _state.value
        val pending = ui.pendingBall ?: return
        val match = ui.match ?: return
        _state.update { it.copy(pendingBall = null) }
        // Still checked: the scorecard may have changed while the warning was up.
        ui.state?.validate(pending.delivery, ui.nextSeq)?.let { error ->
            _state.update { it.copy(error = ScoringError.Rejected(error)) }
            return
        }
        save { matchRepository.recordDelivery(match.id, pending.delivery) }
    }

    fun dropPendingBall() = _state.update { it.copy(pendingBall = null) }

    fun startHandover() {
        val match = _state.value.match ?: return
        if (!_state.value.isScorer) return
        viewModelScope.launch {
            try {
                val code = matchRepository.startHandover(match.id)
                _state.update { it.copy(handoverCode = code, handoverFailed = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(handoverFailed = true) }
            }
        }
    }

    fun dismissHandover() = _state.update { it.copy(handoverCode = null, handoverFailed = false) }

    private var tournamentNameRequested = false

    /**
     * Loads the fixture's tournament for the scoreboard, once: its name, groups and seeds. Without it the
     * scoreboard shows just the stage.
     */
    private fun loadTournamentName(tournamentId: String) {
        if (tournamentNameRequested) return
        tournamentNameRequested = true
        viewModelScope.launch {
            try {
                val details = tournaments.details(tournamentId)
                _state.update { it.copy(tournamentName = details.tournament.name, tournament = details.tournament, tournamentFixtures = details.fixtures) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Try again with the next snapshot.
                tournamentNameRequested = false
            }
        }
    }

    private var fixtureJob: Job? = null

    /** Loads what starting a scheduled fixture needs, once; after a failure, again with each snapshot or a Retry. */
    private fun loadFixtureSetup(match: Match) {
        val current = _state.value.fixture
        if ((current != null && !current.loadFailed) || fixtureJob?.isActive == true) return
        _state.update { it.copy(fixture = (it.fixture ?: FixtureSetup(canStart = false, teamA = null, teamB = null)).copy(loading = true)) }
        fixtureJob = viewModelScope.launch {
            val setup = fixtureSetup(match, uid, { tournaments.details(it) }, { teams.team(it) })
            _state.update { it.copy(fixture = setup) }
        }
    }

    /** Tries loading the fixture's setup again after it failed. */
    fun retryFixtureSetup() {
        _state.value.match?.takeIf { it.status == MatchStatus.SCHEDULED }?.let(::loadFixtureSetup)
    }

    /** Starts the fixture with these squads and toss; the caller becomes its scorer. */
    fun startFixture(teamA: SquadRequest, teamB: SquadRequest, tossWinner: TeamSide, tossDecision: TossDecision) {
        val ui = _state.value
        val setup = ui.fixture ?: return
        if (setup.starting) return
        _state.update { it.copy(fixture = setup.copy(starting = true, failed = false, waiting = false)) }
        viewModelScope.launch {
            try {
                val details = tournaments.startFixture(matchId, StartFixtureRequest(teamA, teamB, tossWinner, tossDecision))
                _state.update { it.withSnapshot(details).copy(fixture = null) }
                refreshes.update { it + 1 }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val waiting = e is ApiException && e.message == TournamentError.EARLIER_ROUND_REOPENED.message
                _state.update { it.copy(fixture = setup.copy(starting = false, failed = true, waiting = waiting)) }
            }
        }
    }

    fun undo() {
        val ui = _state.value
        if (!ui.canUndo) return
        val match = ui.match ?: return
        save { matchRepository.undoLast(match.id) }
    }

    /** Retired hurt can bat again later; retired out counts as a wicket. */
    fun retire(playerId: String, out: Boolean) = recordEvent { seq, innings -> MatchEvent.Retire(seq, innings, playerId, out) }

    /** Penalty runs to the batting side go on this innings; to the fielding side, on their own innings. */
    fun awardPenalty(toBattingSide: Boolean, runs: Int) =
        recordEvent { seq, innings -> MatchEvent.Penalty(seq, innings, toBattingSide, runs) }

    fun swapEnds() {
        val ui = _state.value
        if (!ui.canEdit) return
        val picks = ui.swappedPicks ?: return recordEvent { seq, innings -> MatchEvent.SwapEnds(seq, innings) }
        _state.update { it.copy(selection = picks) }
    }

    /**
     * Ends the current innings; in the chase that concedes the match. A new batter picked but yet to face goes
     * with it, so the scorecard lists them as not out.
     */
    fun declare() {
        val ui = _state.value
        val innings = ui.state?.current
        val newBatter = when {
            innings?.strikerId == null -> ui.selection.strikerId
            innings.nonStrikerId == null -> ui.selection.nonStrikerId
            else -> null
        }
        recordEvent { seq, number -> MatchEvent.Declare(seq, number, newBatterId = newBatter) }
    }

    /** Stops the match during play: abandoned for [reason], or conceded so [winner] wins. Undo reopens it. */
    fun endMatch(ending: MatchEnding, winner: TeamSide?, reason: AbandonReason?) =
        recordEvent { seq, innings -> MatchEvent.EndMatch(seq, innings, ending, winner, reason) }

    /** A walkover or call-off for a fixture that never starts. Only whoever could start it may do this. */
    fun endBeforeStart(ending: MatchEnding, winner: TeamSide?, reason: AbandonReason?) {
        val setup = _state.value.fixture ?: return
        if (!setup.canStart || setup.starting) return
        _state.update { it.copy(fixture = setup.copy(starting = true, failed = false, waiting = false)) }
        viewModelScope.launch {
            try {
                val details = tournaments.endBeforeStart(matchId, EndBeforeStartRequest(ending, winner, reason))
                _state.update { it.withSnapshot(details).copy(fixture = null) }
                refreshes.update { it + 1 }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val waiting = e is ApiException && e.message == TournamentError.EARLIER_ROUND_REOPENED.message
                _state.update { it.copy(fixture = setup.copy(starting = false, failed = true, waiting = waiting)) }
            }
        }
    }

    /** Rain: new overs for this innings (both, in the first), and in the chase a new target. */
    fun reviseTarget(overs: Int, target: Int?) = recordEvent { seq, innings -> MatchEvent.ReviseTarget(seq, innings, overs, target) }

    /**
     * [playerId] finishes the over in place of the current bowler (an injury, say). A bowler only picked on
     * this phone, not yet carried by a ball, is just picked again.
     */
    fun replaceBowler(playerId: String) {
        if (_state.value.state?.current?.bowlerId == null) return selectBowler(playerId)
        recordEvent { seq, innings -> MatchEvent.ReplaceBowler(seq, innings, playerId) }
    }

    /** A latecomer or substitute joins [side]; they show up in the player pickers straight away. */
    fun addPlayer(side: TeamSide, name: String) {
        val ui = _state.value
        val match = ui.match ?: return
        if (!ui.isScorer || name.isBlank()) return
        save { matchRepository.addPlayer(match.id, side, name.trim()) }
    }

    private fun recordEvent(make: (seq: Int, innings: Int) -> MatchEvent) {
        val ui = _state.value
        if (!ui.canEdit) return
        val match = ui.match ?: return
        val state = ui.state ?: return
        val event = make(ui.nextSeq, state.current.number)
        state.validate(event, event.seq)?.let { error ->
            _state.update { it.copy(error = ScoringError.Rejected(error)) }
            return
        }
        save { matchRepository.recordEvent(match.id, event) }
    }

    /** Sends the change and shows the server's scorecard straight away instead of waiting for the next poll. */
    private fun save(write: suspend () -> MatchDetails) {
        if (_state.value.saving || _state.value.reconciling) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val details = write()
                _state.update { it.afterSave(details, uid) }
                refreshes.update { it + 1 }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = if (e is ApiException && e.message == TournamentError.NEXT_ROUND_STARTED.message) ScoringError.NextRoundStarted else ScoringError.SaveFailed
                _state.update { it.copy(saving = false, reconciling = true, error = error) }
                refreshes.update { it + 1 }
            }
        }
    }

    private fun MatchUiState.withSnapshot(details: MatchDetails) = withSnapshot(details, uid)
}

/**
 * The state once the server has saved a ball, event or undo and sent back [details], with the scorer's picks
 * that still apply carried over (see [stillValid]).
 */
internal fun MatchUiState.afterSave(details: MatchDetails, uid: String?): MatchUiState {
    val next = withSnapshot(details, uid).copy(saving = false)
    val innings = next.state?.current ?: return next.copy(selection = Selection(), laterPicks = null)
    val before = state?.current?.number ?: innings.number
    val ballAdded = details.deliveries.size > deliveries.size
    val undone = deliveries.lastOrNull().takeIf { details.deliveries.size < deliveries.size }
    val added = details.events.filter { e -> events.none { it.seq == e.seq } }
    val removed = events.filter { e -> details.events.none { it.seq == e.seq } }
    // Undoing a declaration puts back the new batter who went with it.
    val undoneDeclare = removed.lastOrNull() as? MatchEvent.Declare
    // A new batter picked but yet to face changes ends with the batter in, whether the swap is made or undone (#235).
    val swapped = (added + removed).count { it is MatchEvent.SwapEnds } % 2 == 1
    val kept = if (swapped) selection.copy(strikerId = selection.nonStrikerId, nonStrikerId = selection.strikerId) else selection
    val backOverBreak = innings.number < before
    val nextInnings = innings.number > before
    val picks = when {
        // The picks for the innings just undone wait for it; this one's come back from what was undone.
        backOverBreak -> Selection().withNewBatter(undoneDeclare?.newBatterId, innings).stillValid(innings, ballAdded, undone)
        nextInnings && laterPicks?.innings == innings.number -> laterPicks.selection.stillValid(innings, ballAdded = false)
        else -> kept.withNewBatter(undoneDeclare?.newBatterId, innings).stillValid(innings, ballAdded, undone)
    }
    val later = when {
        backOverBreak -> LaterPicks(before, selection)
        nextInnings -> null
        else -> laterPicks
    }
    return next.copy(selection = picks, laterPicks = later)
}

/**
 * The state with the server's latest [details], as seen by [uid]. A match that failed to load has now
 * loaded, so that error goes; others, about a ball, stay until dismissed.
 */
internal fun MatchUiState.withSnapshot(details: MatchDetails, uid: String?) = copy(
    loading = false,
    match = details.match,
    confirmedAt = nowMillis(),
    reconciling = false,
    deliveries = details.deliveries,
    events = details.events,
    state = ScoringEngine.compute(details.match, details.deliveries, details.events),
    // Nobody scores a fixture until it's started with squads and a toss.
    isScorer = details.match.scorerUid == uid && details.match.status != MatchStatus.SCHEDULED,
    error = error.takeUnless { it == ScoringError.LoadFailed },
)
