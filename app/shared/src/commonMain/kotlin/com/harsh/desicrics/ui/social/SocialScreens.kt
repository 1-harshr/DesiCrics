package com.harsh.desicrics.ui.social
import com.harsh.desicrics.ui.system.LightStatusBarIcons
import com.harsh.desicrics.ui.system.rememberAskAfterFollowing
import com.harsh.desicrics.ui.text.relativeTime
import com.harsh.desicrics.designsystem.component.ErrorState

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.harsh.desicrics.designsystem.component.EmptyState
import com.harsh.desicrics.designsystem.component.IconTile
import com.harsh.desicrics.designsystem.component.ListCard
import com.harsh.desicrics.designsystem.component.ListRow

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harsh.desicrics.designsystem.component.Avatar
import com.harsh.desicrics.designsystem.component.DesiCard
import com.harsh.desicrics.designsystem.component.DesiScaffold
import com.harsh.desicrics.designsystem.component.DesiTextField
import com.harsh.desicrics.designsystem.component.FullScreenLoading
import com.harsh.desicrics.designsystem.component.GhostButton
import com.harsh.desicrics.designsystem.component.PlayerRow
import com.harsh.desicrics.designsystem.component.PrimaryButton
import com.harsh.desicrics.designsystem.component.SectionLabel
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.model.Notification
import com.harsh.desicrics.model.NotificationKind
import com.harsh.desicrics.model.PlayerPage
import com.harsh.desicrics.model.PlayerRole
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.FollowType
import com.harsh.desicrics.ui.onboarding.Suggestion
import com.harsh.desicrics.resources.*
import com.harsh.desicrics.ui.components.PhotoAvatar
import com.harsh.desicrics.ui.components.formatPublicCode
import com.harsh.desicrics.ui.home.HomeMatchCard
import com.harsh.desicrics.ui.teams.TeamRow
import com.harsh.desicrics.ui.teams.TeamList
import com.harsh.desicrics.ui.text.icon
import com.harsh.desicrics.designsystem.component.HeroButton
import com.harsh.desicrics.designsystem.component.HeroChip
import com.harsh.desicrics.designsystem.component.HeroChips
import com.harsh.desicrics.designsystem.component.HeroIdentity
import com.harsh.desicrics.api.ReportTarget
import com.harsh.desicrics.designsystem.component.HeroIconButton
import com.harsh.desicrics.designsystem.component.HeroScaffold
import com.harsh.desicrics.ui.safety.ReportSheet
import com.harsh.desicrics.ui.safety.ReportSubject
import com.harsh.desicrics.designsystem.component.SectionHeader
import com.harsh.desicrics.designsystem.icon.DesiIcons
import com.harsh.desicrics.ui.text.dayAndTime
import com.harsh.desicrics.ui.text.label
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun SearchScreen(
    onOpenTeam: (String) -> Unit,
    onOpenPlayer: (String) -> Unit,
    onOpenMatch: (String) -> Unit,
    onBack: () -> Unit,
    /** The player's city, for the teams and players suggested before anything is typed. */
    city: String = "",
    viewModel: SearchViewModel = koinViewModel { parametersOf(city) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Following is when notifications start to matter: ask once more then, if they're off (#183).
    val askAfterFollowing = rememberAskAfterFollowing()
    val onToggleFollow = { suggestion: Suggestion ->
        if (!suggestion.following) askAfterFollowing()
        viewModel.toggleFollow(suggestion)
    }
    val space = DesiTheme.space
    val results = state.results
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Ready to type on opening; not again on coming back from a result.
    var focused by rememberSaveable { mutableStateOf(false) }
    DesiScaffold(title = stringResource(Res.string.search_title), onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = space.screen, vertical = space.s4),
            verticalArrangement = Arrangement.spacedBy(space.s3),
        ) {
            item {
                LaunchedEffect(Unit) {
                    if (!focused) {
                        focus.requestFocus()
                        keyboard?.show()
                        focused = true
                    }
                }
                DesiTextField(
                    value = state.query,
                    onValueChange = viewModel::search,
                    label = stringResource(Res.string.search_hint),
                    modifier = Modifier.focusRequester(focus),
                    leadingIcon = DesiIcons.Search,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
                )
            }
            // Before anything is typed: who's top in their city, to follow from here (#253).
            val suggestions = state.suggestions.orEmpty()
            if (state.query.trim().length < 2 && suggestions.isNotEmpty()) {
                val open = { it: Suggestion -> if (it.type == FollowType.TEAM) onOpenTeam(it.id) else onOpenPlayer(it.id) }
                item {
                    FollowGroup(
                        stringResource(Res.string.search_suggest_teams, state.city),
                        DesiIcons.Shield,
                        suggestions.filter { it.type == FollowType.TEAM },
                        onToggleFollow,
                        open,
                    )
                }
                item {
                    FollowGroup(
                        stringResource(Res.string.search_suggest_players, state.city),
                        DesiIcons.Person,
                        suggestions.filter { it.type == FollowType.PLAYER },
                        onToggleFollow,
                        open,
                    )
                }
            }
            val nothing = results.teams.isEmpty() && results.players.isEmpty() && results.matches.isEmpty()
            if (state.failed && !state.searching) {
                // Not "nothing matches": the search never reached the server, so don't suggest it doesn't exist.
                item { ErrorState(stringResource(Res.string.error_search_title), stringResource(Res.string.error_connection_body), onRetry = viewModel::retry, compact = true) }
            } else if (state.query.trim().length >= 2 && !state.searching && nothing) {
                item { EmptyState(DesiIcons.Search, stringResource(Res.string.search_empty)) }
            }
            if (results.teams.isNotEmpty()) {
                item { SectionHeader(stringResource(Res.string.search_section_teams), icon = DesiIcons.Shield) }
                item { TeamList(results.teams, onOpenTeam) }
            }
            if (results.players.isNotEmpty()) {
                item { SectionHeader(stringResource(Res.string.search_section_players), icon = DesiIcons.Person) }
                item { PlayerList(results.players) { onOpenPlayer(it.profileId) } }
            }
            if (results.matches.isNotEmpty()) {
                item { SectionHeader(stringResource(Res.string.search_section_matches), icon = DesiIcons.Cricket) }
                items(results.matches, key = { "m-${it.id}" }) { HomeMatchCard(it, isMine = false, onClick = { onOpenMatch(it.id) }) }
            }
        }
    }
}

/** Players on one card, a row each: photo, name, role and city. */
@Composable
internal fun PlayerList(players: List<PlayerSummary>, trailing: (@Composable RowScope.(PlayerSummary) -> Unit)? = null, onClick: (PlayerSummary) -> Unit) {
    ListCard {
        players.forEachIndexed { index, player ->
            ListRow(
                title = player.name,
                subtitle = listOfNotNull(player.role?.let { stringResource(it.label) }, player.city.ifBlank { null }, player.code?.let(::formatPublicCode))
                    .joinToString(" · ").ifEmpty { null },
                leading = { PhotoAvatar(player.name, player.photoUrl, size = 44) },
                trailing = trailing?.let { content -> { content(player) } },
                divider = index > 0,
                onClick = { onClick(player) },
            )
        }
    }
}

@Composable
internal fun PlayerLine(player: PlayerSummary, onClick: () -> Unit) {
    PlayerRow(
        name = player.name,
        subtitle = listOfNotNull(player.role?.let { stringResource(it.label) }, player.city.ifBlank { null }).joinToString(" · ").ifEmpty { null },
        avatar = { PhotoAvatar(player.name, player.photoUrl) },
        onClick = onClick,
    )
}

@Composable
fun NotificationsScreen(
    onOpenMatch: (String) -> Unit,
    onBack: () -> Unit,
    onOpenTeam: (String) -> Unit = {},
    onOpenTournament: (String) -> Unit = {},
    onFind: (() -> Unit)? = null,
    onOpenCommunity: () -> Unit = {},
    viewModel: NotificationsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NotificationsContent(
        state, onOpenMatch, onBack, onRetry = viewModel::retry, onOpenTeam = onOpenTeam, onOpenTournament = onOpenTournament, onFind = onFind,
        onOpenCommunity = onOpenCommunity,
    )
}

@Composable
fun NotificationsContent(
    state: NotificationsUiState,
    onOpenMatch: (String) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit = {},
    onOpenTeam: (String) -> Unit = {},
    onOpenTournament: (String) -> Unit = {},
    /** Somewhere to go from an empty inbox: finding teams and players to follow. */
    onFind: (() -> Unit)? = null,
    /** Where a reply to the user's looking-for post is read. */
    onOpenCommunity: () -> Unit = {},
) {
    val space = DesiTheme.space
    DesiScaffold(title = stringResource(Res.string.notifications_title), onBack = onBack) { padding ->
        when {
            state.loading -> FullScreenLoading(Modifier.padding(padding))
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = space.screen, vertical = space.s4),
                verticalArrangement = Arrangement.spacedBy(space.s2),
            ) {
                if (state.loadFailed) {
                    item { ErrorState(stringResource(Res.string.error_notifications_title), stringResource(Res.string.error_connection_body), onRetry = onRetry, compact = true) }
                } else if (state.notifications.isEmpty()) {
                    item {
                        EmptyState(
                            DesiIcons.Notifications,
                            stringResource(Res.string.notifications_empty_title),
                            body = stringResource(Res.string.notifications_empty),
                            action = onFind?.let { find ->
                                { PrimaryButton(stringResource(Res.string.notifications_empty_find), find, Modifier.fillMaxWidth(), leadingIcon = DesiIcons.Search) }
                            },
                        )
                    }
                }
                items(state.notifications, key = { it.id }) { n ->
                    // Team and tournament news point at those, a reply to a post at the community page, everything else at a match.
                    NotificationRow(n, onClick = {
                        when {
                            n.kind == NotificationKind.LOOKING_FOR_REPLY -> onOpenCommunity()
                            else -> n.tournamentId?.let(onOpenTournament) ?: n.teamId?.let(onOpenTeam) ?: onOpenMatch(n.matchId)
                        }
                    })
                }
            }
        }
    }
}

/** A sentence that can wrap, with an icon for the kind of news, and a tint and dot while unread. */
@Composable
private fun NotificationRow(notification: Notification, onClick: () -> Unit) {
    val colors = DesiTheme.colors
    val unread = !notification.read
    Row(
        Modifier.fillMaxWidth().clip(DesiTheme.radius.md)
            .background(if (unread) colors.surface else Color.Transparent)
            .border(1.dp, if (unread) colors.line.copy(alpha = 0.7f) else Color.Transparent, DesiTheme.radius.md)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(DesiTheme.space.s3),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(DesiTheme.space.s3),
    ) {
        val (icon, tint) = when (notification.kind) {
            NotificationKind.MATCH_STARTED -> DesiIcons.Cricket to colors.event.wicket
            NotificationKind.MATCH_RESULT -> DesiIcons.Trophy to colors.brand
            NotificationKind.MILESTONE_RUNS -> DesiIcons.Bat to colors.event.four
            NotificationKind.MILESTONE_WICKETS -> DesiIcons.Ball to colors.event.six
            NotificationKind.FIXTURE_RESCHEDULED, NotificationKind.FIXTURE_SCHEDULED -> DesiIcons.Calendar to colors.event.extra
            NotificationKind.TEAM_JOIN_REQUEST -> DesiIcons.PersonAdd to colors.brand
            NotificationKind.TEAM_JOIN_ACCEPTED -> DesiIcons.Teams to colors.brand
            NotificationKind.ENTRY_REQUEST, NotificationKind.ENTRY_JOINED -> DesiIcons.PersonAdd to colors.brand
            NotificationKind.ENTRY_CONFIRMED, NotificationKind.SQUAD_PLACED -> DesiIcons.Trophy to colors.brand
            NotificationKind.ENTRY_REJECTED, NotificationKind.ENTRY_WITHDRAWN -> DesiIcons.Trophy to colors.muted
            NotificationKind.ENTRY_INVITED -> DesiIcons.Mail to colors.brand
            NotificationKind.ENTRY_PROMOTED -> DesiIcons.Clock to colors.brand
            NotificationKind.SQUAD_OFFER, NotificationKind.SQUAD_JOINED -> DesiIcons.Teams to colors.brand
            NotificationKind.ENTRY_CLOSING -> DesiIcons.Clock to colors.event.extra
            NotificationKind.TEAM_JOINED -> DesiIcons.GroupAdd to colors.brand
            NotificationKind.LOOKING_FOR_REPLY -> DesiIcons.Phone to colors.brand
        }
        IconTile(icon, tint = tint, container = tint.copy(alpha = 0.12f))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(notificationText(notification), style = if (unread) DesiTheme.type.bodyStrong else DesiTheme.type.body, color = colors.ink)
            Text(relativeTime(notification.createdAt), style = DesiTheme.type.caption, color = colors.muted)
        }
        if (unread) Box(Modifier.padding(top = 6.dp).size(8.dp).clip(DesiTheme.radius.full).background(colors.brand))
    }
}

/** The inbox stores facts; this words them in the user's language. */
@Composable
fun notificationText(n: Notification): String = when (n.kind) {
    NotificationKind.MATCH_STARTED -> stringResource(Res.string.notification_started, n.matchTitle)
    NotificationKind.MATCH_RESULT -> stringResource(Res.string.notification_result, n.matchTitle, n.detail.orEmpty())
    NotificationKind.MILESTONE_RUNS -> stringResource(Res.string.notification_runs, n.playerName.orEmpty(), n.value ?: 0, n.matchTitle)
    NotificationKind.MILESTONE_WICKETS -> stringResource(Res.string.notification_wickets, n.playerName.orEmpty(), n.value ?: 0, n.matchTitle)
    NotificationKind.FIXTURE_RESCHEDULED -> n.detail?.toLongOrNull()
        ?.let { stringResource(Res.string.notification_rescheduled, n.matchTitle, dayAndTime(it)) }
        ?: stringResource(Res.string.notification_rescheduled_unset, n.matchTitle)
    NotificationKind.FIXTURE_SCHEDULED -> n.detail?.toLongOrNull()
        ?.let { stringResource(Res.string.notification_scheduled, n.matchTitle, dayAndTime(it)) }
        ?: stringResource(Res.string.notification_rescheduled_unset, n.matchTitle)
    NotificationKind.TEAM_JOIN_REQUEST -> stringResource(Res.string.notification_join_request, n.playerName.orEmpty(), n.matchTitle)
    NotificationKind.TEAM_JOIN_ACCEPTED -> stringResource(Res.string.notification_join_accepted, n.matchTitle)
    NotificationKind.ENTRY_REQUEST -> stringResource(Res.string.notification_entry_request, n.playerName.orEmpty(), n.matchTitle)
    NotificationKind.ENTRY_JOINED -> stringResource(Res.string.notification_entry_joined, n.playerName.orEmpty(), n.matchTitle)
    NotificationKind.ENTRY_CONFIRMED ->
        if (n.detail == "team") stringResource(Res.string.notification_entry_confirmed_team, n.playerName.orEmpty(), n.matchTitle)
        else stringResource(Res.string.notification_join_accepted, n.matchTitle)
    NotificationKind.ENTRY_REJECTED ->
        if (n.detail == "team") stringResource(Res.string.notification_entry_rejected_team, n.matchTitle, n.playerName.orEmpty())
        else stringResource(Res.string.notification_entry_rejected_player, n.matchTitle)
    NotificationKind.SQUAD_PLACED -> stringResource(Res.string.notification_squad_placed, n.playerName.orEmpty(), n.matchTitle)
    NotificationKind.ENTRY_INVITED ->
        if (n.detail == "team") stringResource(Res.string.notification_entry_invited_team, n.playerName.orEmpty(), n.matchTitle)
        else stringResource(Res.string.notification_entry_invited_player, n.matchTitle)
    NotificationKind.ENTRY_WITHDRAWN -> stringResource(Res.string.notification_entry_withdrawn, n.playerName.orEmpty(), n.matchTitle)
    NotificationKind.ENTRY_PROMOTED -> stringResource(Res.string.notification_entry_promoted, n.matchTitle)
    NotificationKind.SQUAD_OFFER -> stringResource(Res.string.notification_squad_offer, n.playerName.orEmpty(), n.matchTitle)
    NotificationKind.SQUAD_JOINED -> stringResource(Res.string.notification_squad_joined, n.playerName.orEmpty(), n.matchTitle)
    NotificationKind.ENTRY_CLOSING -> pluralStringResource(Res.plurals.notification_entry_closing, n.value ?: 0, n.matchTitle, n.value ?: 0)
    NotificationKind.TEAM_JOINED -> stringResource(Res.string.notification_team_joined, n.playerName.orEmpty(), n.matchTitle)
    NotificationKind.LOOKING_FOR_REPLY ->
        if (n.matchTitle.isBlank()) stringResource(Res.string.notification_looking_for_reply, n.playerName.orEmpty())
        else stringResource(Res.string.notification_looking_for_reply_note, n.playerName.orEmpty(), n.matchTitle)
}

@Composable
fun PlayerScreen(
    profileId: String,
    myId: String?,
    onOpenTeam: (String) -> Unit,
    onOpenMatch: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: PlayerViewModel = koinViewModel { parametersOf(profileId, myId) },
    /** Extra sections below the header, e.g. career stats. */
    extra: @Composable (PlayerPage) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Following is when notifications start to matter: ask once more then, if they're off (#183).
    val askAfterFollowing = rememberAskAfterFollowing()
    val onFollow = {
        if (state.page?.following == false) askAfterFollowing()
        viewModel.toggleFollow()
    }
    var reporting by rememberSaveable { mutableStateOf(false) }
    PlayerContent(state, onFollow = onFollow, onOpenTeam, onOpenMatch, onBack, extra, onRetry = viewModel::retry, onReport = { reporting = true })
    val player = state.page?.player
    if (reporting && player != null) {
        ReportSheet(ReportSubject(ReportTarget.PLAYER, player.profileId, player.name, blockId = player.profileId.takeIf { !player.isPlaceholder }), onDismiss = { reporting = false })
    }
}

@Composable
fun PlayerContent(
    state: PlayerUiState,
    onFollow: () -> Unit,
    onOpenTeam: (String) -> Unit,
    onOpenMatch: (String) -> Unit,
    onBack: () -> Unit,
    extra: @Composable (PlayerPage) -> Unit = {},
    onRetry: () -> Unit = {},
    onReport: () -> Unit = {},
) {
    val page = state.page
    val space = DesiTheme.space
    val colors = DesiTheme.colors
    if (page == null) {
        DesiScaffold(title = "", onBack = onBack) { padding ->
            if (state.loading) FullScreenLoading(Modifier.padding(padding))
            else ErrorState(
                stringResource(Res.string.error_player_title),
                stringResource(Res.string.error_connection_body),
                Modifier.padding(padding),
                onRetry = onRetry,
            )
        }
        return
    }
    LightStatusBarIcons()
    HeroScaffold(
        title = page.player.name,
        onBack = onBack,
        actions = { if (!state.isMe) HeroIconButton(DesiIcons.Flag, stringResource(Res.string.report_action), onReport) },
        hero = {
            HeroIdentity(
                name = page.player.name,
                eyebrow = stringResource(Res.string.player_eyebrow),
                avatar = { PhotoAvatar(page.player.name, page.player.photoUrl, size = 72) },
            )
            HeroChips(
                listOf(
                    HeroChip(page.player.role?.let { stringResource(it.label) }.orEmpty(), page.player.role?.icon),
                    HeroChip(page.player.city, DesiIcons.Location),
                    HeroChip(pluralStringResource(Res.plurals.player_followers, page.followers, page.followers), DesiIcons.Teams),
                    HeroChip(stringResource(Res.string.team_placeholder).takeIf { page.player.isPlaceholder }.orEmpty(), DesiIcons.Info),
                ),
            )
            if (!state.isMe && !page.player.isPlaceholder) {
                HeroButton(
                    stringResource(if (page.following) Res.string.following else Res.string.follow),
                    onFollow,
                    Modifier.fillMaxWidth(),
                    icon = if (page.following) DesiIcons.CheckCircle else DesiIcons.Add,
                    filled = !page.following,
                )
            }
        },
    ) {
        extra(page)
        if (page.teams.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(space.s3)) {
                SectionHeader(stringResource(Res.string.player_section_teams), icon = DesiIcons.Shield)
                TeamList(page.teams, onOpenTeam)
            }
        }
        if (page.matches.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(space.s3)) {
                SectionHeader(stringResource(Res.string.player_section_matches), icon = DesiIcons.History)
                page.matches.forEach { HomeMatchCard(it, isMine = false, onClick = { onOpenMatch(it.id) }) }
            }
        }
    }
}

// Previews: sample players only; all labels come from string resources.

@Preview
@Composable
private fun PlayerPreview() = DesiTheme(darkTheme = false) {
    PlayerContent(
        PlayerUiState(loading = false, page = PlayerPage(PlayerSummary("p1", "Aarav Shah", "Mumbai", PlayerRole.BOWLER), followers = 12)),
        {}, {}, {}, {},
    )
}

@Preview
@Composable
private fun NotificationsPreview() = DesiTheme(darkTheme = true) {
    NotificationsContent(
        NotificationsUiState(
            loading = false,
            notifications = listOf(
                Notification("1", NotificationKind.MILESTONE_RUNS, "m1", "Strikers vs Royals", "Aarav", 50, createdAt = 0),
                Notification("2", NotificationKind.MATCH_STARTED, "m1", "Strikers vs Royals", createdAt = 0, read = true),
            ),
        ),
        {}, {},
    )
}

@Preview
@Composable
private fun NotificationsEmptyPreview() = DesiTheme(darkTheme = false) {
    NotificationsContent(NotificationsUiState(loading = false), {}, {}, onFind = {})
}

@Preview
@Composable
private fun NotificationsEmptyDarkPreview() = DesiTheme(darkTheme = true) {
    NotificationsContent(NotificationsUiState(loading = false), {}, {}, onFind = {})
}
