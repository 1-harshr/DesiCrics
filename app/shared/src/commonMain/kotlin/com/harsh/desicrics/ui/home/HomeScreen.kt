package com.harsh.desicrics.ui.home
import com.harsh.desicrics.designsystem.component.BallSpinner
import com.harsh.desicrics.designsystem.component.LocalNavBarClearance
import com.harsh.desicrics.ui.text.dayLabel
import com.harsh.desicrics.designsystem.component.EmptyState
import com.harsh.desicrics.designsystem.component.ActionTile
import com.harsh.desicrics.ui.match.resultIcon
import com.harsh.desicrics.ui.text.resultText
import com.harsh.desicrics.designsystem.component.CardResult
import com.harsh.desicrics.designsystem.component.ErrorBanner

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harsh.desicrics.designsystem.component.Avatar
import com.harsh.desicrics.designsystem.component.DesiSheet
import com.harsh.desicrics.designsystem.component.DesiTextField
import com.harsh.desicrics.designsystem.component.PrimaryButton
import com.harsh.desicrics.designsystem.component.LiveBadge
import com.harsh.desicrics.designsystem.component.MatchCard
import com.harsh.desicrics.designsystem.component.SectionHeader
import com.harsh.desicrics.designsystem.component.TeamLine
import com.harsh.desicrics.designsystem.icon.DesiIcons
import com.harsh.desicrics.designsystem.icon.DesiIllustrations
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.util.nowMillis
import androidx.compose.ui.graphics.Color
import com.harsh.desicrics.model.InningsScore
import com.harsh.desicrics.model.MarginUnit
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchResult
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.Player
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TodayFeed
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.resources.*
import com.harsh.desicrics.scoring.formatOvers
import com.harsh.desicrics.ui.components.PhotoAvatar
import com.harsh.desicrics.ui.text.matchStatusText
import com.harsh.desicrics.ui.text.oversText
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HomeScreen(
    playerName: String,
    playerPhoto: String?,
    onNewMatch: () -> Unit,
    onOpenMatch: (matchId: String) -> Unit,
    onProfile: () -> Unit,
    onTeams: () -> Unit,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    onTournaments: () -> Unit,
    onLeaderboards: () -> Unit,
    onCommunity: () -> Unit,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val takeOver by viewModel.takeOver.collectAsStateWithLifecycle()
    var takingOver by rememberSaveable { mutableStateOf(false) }
    HomeContent(state, playerName, viewModel.currentUid, onNewMatch, onOpenMatch, onProfile, onTakeOver = { takingOver = true }, onTeams = onTeams,
        onSearch = onSearch, onNotifications = onNotifications, onTournaments = onTournaments,
        onLeaderboards = onLeaderboards, onCommunity = onCommunity, playerPhoto = playerPhoto, onRefresh = viewModel::refresh)
    // Opens the match once this user scores it, even if the screen was recreated while that happened.
    LaunchedEffect(takeOver.matchId) {
        takeOver.matchId?.let { matchId ->
            viewModel.resetTakeOver()
            takingOver = false
            onOpenMatch(matchId)
        }
    }
    if (takingOver) {
        TakeOverSheet(
            state = takeOver,
            onSubmit = viewModel::takeOver,
            onDismiss = {
                takingOver = false
                viewModel.resetTakeOver()
            },
        )
    }
}

/** Enter the code from the scorer's phone to carry on scoring here. */
@Composable
private fun TakeOverSheet(state: TakeOverState, onSubmit: (String) -> Unit, onDismiss: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    DesiSheet(stringResource(Res.string.home_take_over), onDismiss, stringResource(Res.string.home_take_over_hint)) {
        DesiTextField(
            value = code,
            onValueChange = { new -> code = new.filter { it.isDigit() }.take(6) },
            label = stringResource(Res.string.home_take_over_code),
            error = stringResource(Res.string.home_take_over_failed).takeIf { state.failed },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (code.length == 6) onSubmit(code) }),
        )
        PrimaryButton(
            text = stringResource(Res.string.home_take_over_submit),
            onClick = { onSubmit(code) },
            enabled = code.length == 6,
            loading = state.saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Home without its ViewModel, so previews and tests can render any state: a greeting with search and the
 * inbox, the "start a match" card, then the Today feed: the user's own match, live, upcoming and recent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(
    state: HomeUiState,
    playerName: String,
    currentUid: String?,
    onNewMatch: () -> Unit,
    onOpenMatch: (matchId: String) -> Unit,
    onProfile: () -> Unit,
    onTakeOver: () -> Unit = {},
    onTeams: () -> Unit = {},
    onSearch: () -> Unit = {},
    onNotifications: () -> Unit = {},
    onTournaments: () -> Unit = {},
    onLeaderboards: () -> Unit = {},
    onCommunity: () -> Unit = {},
    playerPhoto: String? = null,
    onRefresh: () -> Unit = {},
) {
    val space = DesiTheme.space
    val feed = state.feed
    // "Your match" for one, "Your matches" when an organiser has several going at once (#199).
    val mineTitle = pluralStringResource(Res.plurals.home_section_mine, feed.mine.size)
    val myRecentTitle = stringResource(Res.string.home_section_my_recent)

    // A pull fetches the feed now; if that fails the offline banner below says so.
    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().background(DesiTheme.colors.bg),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = space.screen, end = space.screen, bottom = space.s8 + LocalNavBarClearance.current),
            verticalArrangement = Arrangement.spacedBy(space.s4),
        ) {
            item { Greeting(playerName, playerPhoto, feed.unreadNotifications, onProfile, onSearch, onNotifications) }
            item { StartMatchCard(onNewMatch) }
            if (state.loadFailed) {
                // With nothing loaded yet there's no old feed to show, and an empty one would claim you have no matches (#205).
                val body = if (state.loaded) Res.string.home_error_body else Res.string.home_error_nothing_body
                item { ErrorBanner(stringResource(body), title = stringResource(Res.string.home_error_title), icon = DesiIcons.CloudOff, warning = true) }
            }
            when {
                state.loading -> item {
                    Box(Modifier.fillMaxWidth().padding(space.s8), contentAlignment = Alignment.Center) {
                        BallSpinner()
                    }
                }
                // A match you just finished counts: it shows under your recent ones instead (#27).
                state.loaded && feed.mine.isEmpty() && feed.myRecent.isEmpty() -> item { EmptyMatches() }
            }
            feedSection("mine", mineTitle, feed.mine, currentUid, onOpenMatch, first = true)
            feedSection("my-recent", myRecentTitle, feed.myRecent, currentUid, onOpenMatch, first = feed.mine.isEmpty())
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(space.s3)) {
                    ActionTile(DesiIcons.Shield, stringResource(Res.string.teams_title), onTeams, Modifier.weight(1f))
                    ActionTile(DesiIcons.Swap, stringResource(Res.string.home_take_over), onTakeOver, Modifier.weight(1f))
                }
            }
            item { Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) }
        }
    }
}

private fun LazyListScope.feedSection(
    key: String,
    title: String,
    matches: List<Match>,
    currentUid: String?,
    onOpenMatch: (String) -> Unit,
    first: Boolean = false,
) {
    if (matches.isEmpty()) return
    item(key = "section-$key") {
        SectionHeader(title, if (first) Modifier else Modifier.padding(top = DesiTheme.space.s4))
    }
    items(matches, key = { "$key-${it.id}" }) { HomeMatchCard(it, isMine = it.scorerUid == currentUid, onClick = { onOpenMatch(it.id) }) }
}

@Composable
private fun Greeting(playerName: String, playerPhoto: String?, unread: Int, onProfile: () -> Unit, onSearch: () -> Unit, onNotifications: () -> Unit) {
    val colors = DesiTheme.colors
    val profileLabel = stringResource(Res.string.home_profile)
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = DesiTheme.space.s4, bottom = DesiTheme.space.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.app_name).uppercase(), style = DesiTheme.type.label, color = colors.brand)
            Text(
                stringResource(Res.string.home_greeting, playerName.trim().substringBefore(' ')),
                style = DesiTheme.type.scoreLg,
                color = colors.ink,
                // One line, so a long first name ends in "…" instead of wrapping out of sight.
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onSearch) {
            Icon(painterResource(DesiIcons.Search), contentDescription = stringResource(Res.string.home_search), tint = colors.ink)
        }
        IconButton(onClick = onNotifications) {
            BadgedBox(badge = { if (unread > 0) Badge(containerColor = colors.event.wicket) { Text("${unread.coerceAtMost(99)}") } }) {
                Icon(
                    painterResource(DesiIcons.Notifications),
                    contentDescription = pluralStringResource(Res.plurals.home_notifications, unread, unread),
                    tint = colors.ink,
                )
            }
        }
        PhotoAvatar(
            playerName,
            playerPhoto,
            size = 44,
            modifier = Modifier
                .padding(start = DesiTheme.space.s2)
                .clip(DesiTheme.radius.full)
                .clickable(role = Role.Button, onClick = onProfile)
                .semantics { contentDescription = profileLabel },
        )
    }
}

/** The main action: a green card with the ball, like the sign-in header. */
@Composable
private fun StartMatchCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = DesiTheme.colors
    Box(
        modifier
            .fillMaxWidth()
            .clip(DesiTheme.radius.lg)
            .background(colors.brandStrong)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Image(
            painterResource(DesiIllustrations.BallHero),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .requiredWidth(150.dp)
                .aspectRatio(54f / 34f)
                // Let the ball run off the card's edge.
                .offset(x = 36.dp, y = DesiTheme.space.s4),
        )
        Column(
            Modifier.padding(DesiTheme.space.s5).padding(end = 96.dp),
            verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s2),
        ) {
            Text(stringResource(Res.string.home_start_title), style = DesiTheme.type.titleLg, color = colors.onBrandStrong)
            Text(stringResource(Res.string.home_start_body), style = DesiTheme.type.body, color = colors.onBrandStrong.copy(alpha = 0.8f))
            Row(
                Modifier
                    .padding(top = DesiTheme.space.s2)
                    .clip(DesiTheme.radius.full)
                    .background(colors.onBrandStrong)
                    .padding(start = DesiTheme.space.s4, end = DesiTheme.space.s3, top = DesiTheme.space.s2, bottom = DesiTheme.space.s2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesiTheme.space.s1),
            ) {
                Text(stringResource(Res.string.home_start_action), style = DesiTheme.type.button, color = colors.brandStrong)
                Icon(painterResource(DesiIcons.Forward), contentDescription = null, tint = colors.brandStrong, modifier = Modifier.size(DesiTheme.size.iconSmall))
            }
        }
    }
}

@Composable
private fun EmptyMatches() {
    EmptyState(DesiIcons.Cricket, stringResource(Res.string.home_empty_title), body = stringResource(Res.string.home_empty_body))
}

/** A match in the feed: each team's score in batting order, with the chase, toss or result underneath. */
@Composable
internal fun HomeMatchCard(match: Match, isMine: Boolean, onClick: () -> Unit) {
    val battingOrder = listOf(match.battingFirst, match.battingFirst.other)
    val current = match.innings.lastOrNull()?.battingSide
    val teams = battingOrder.map { side ->
        val innings = match.innings.firstOrNull { it.battingSide == side }
        TeamLine(
            name = match.team(side).name,
            score = innings?.let { "${it.runs}/${it.wickets}" },
            overs = innings?.let { formatOvers(it.legalBalls) },
            batting = match.status == MatchStatus.IN_PROGRESS && side == current,
            won = match.result?.winner?.let { it == side },
        )
    }
    val overs = oversText(match.oversPerInnings)
    MatchCard(
        teams = teams,
        status = {
            when {
                // The strip at the foot already says how it ended; up top, when it was played.
                match.status == MatchStatus.COMPLETED -> StatusLabel(dayLabel(match.createdAt))
                // Its time went by without anyone starting it, so it isn't upcoming any more.
                match.isOverdue(nowMillis()) -> StatusLabel(stringResource(Res.string.home_status_overdue), DesiTheme.colors.event.extra)
                match.status == MatchStatus.SCHEDULED -> StatusLabel(stringResource(Res.string.home_section_upcoming))
                match.innings.isEmpty() -> StatusLabel(stringResource(Res.string.home_status_not_started))
                else -> LiveBadge()
            }
        },
        meta = when {
            !isMine -> overs
            // Once it's over, the scoring is in the past.
            match.status == MatchStatus.COMPLETED -> stringResource(Res.string.home_meta_scored, overs)
            else -> stringResource(Res.string.home_meta_scoring, overs)
        },
        footer = matchStatusText(match),
        result = match.result?.let { CardResult(resultText(match, it), neutral = it.winner == null, icon = resultIcon(it)) },
        onClick = onClick,
    )
}

@Composable
private fun StatusLabel(text: String, color: Color = DesiTheme.colors.muted) {
    Text(text.uppercase(), style = DesiTheme.type.label, color = color)
}

// Previews: sample teams and scores only; all labels come from string resources.

private fun previewTeam(name: String) = Team(name, listOf(Player("$name-1", "Player")))

private val PreviewLive = Match(
    id = "live", createdBy = "me", createdAt = 0,
    teamA = previewTeam("Andheri Strikers"), teamB = previewTeam("Powai XI"),
    oversPerInnings = 20, tossWinner = TeamSide.B, tossDecision = TossDecision.BAT, status = MatchStatus.IN_PROGRESS,
    innings = listOf(InningsScore(TeamSide.B, 168, 7, 120), InningsScore(TeamSide.A, 142, 6, 100)),
)

private val PreviewNotStarted = PreviewLive.copy(id = "new", createdBy = "someone", innings = emptyList(), oversPerInnings = 10)

private val PreviewDone = PreviewLive.copy(
    id = "done", status = MatchStatus.COMPLETED,
    innings = listOf(InningsScore(TeamSide.B, 168, 7, 120), InningsScore(TeamSide.A, 151, 9, 120)),
    result = MatchResult(TeamSide.B, 17, MarginUnit.RUNS),
)

@Preview
@Composable
private fun HomePreview() = DesiTheme(darkTheme = false) {
    HomeContent(HomeUiState(loading = false, feed = TodayFeed(mine = listOf(PreviewNotStarted), live = listOf(PreviewLive), recent = listOf(PreviewDone), unreadNotifications = 3)), "Rohan Iyer", "me", {}, {}, {})
}

@Preview
@Composable
private fun HomeDarkPreview() = DesiTheme(darkTheme = true) {
    HomeContent(HomeUiState(loading = false, feed = TodayFeed(live = listOf(PreviewLive), recent = listOf(PreviewDone))), "Rohan Iyer", "me", {}, {}, {})
}

@Preview
@Composable
private fun HomeEmptyPreview() = DesiTheme(darkTheme = false) {
    HomeContent(HomeUiState(loading = false), "Zoya", null, {}, {}, {})
}

@Preview
@Composable
private fun HomeOfflinePreview() = DesiTheme(darkTheme = false) {
    HomeContent(HomeUiState(loading = false, feed = TodayFeed(recent = listOf(PreviewDone)), loadFailed = true), "Rohan Iyer", "me", {}, {}, {})
}
