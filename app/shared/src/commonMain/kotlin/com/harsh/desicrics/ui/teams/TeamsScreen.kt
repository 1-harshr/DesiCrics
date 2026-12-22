package com.harsh.desicrics.ui.teams
import com.harsh.desicrics.ui.components.CityField
import com.harsh.desicrics.designsystem.component.ErrorBanner
import com.harsh.desicrics.designsystem.component.ErrorState

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import com.harsh.desicrics.designsystem.component.ActionTile
import com.harsh.desicrics.designsystem.component.EmptyState
import com.harsh.desicrics.designsystem.component.ListCard
import com.harsh.desicrics.designsystem.component.ListRow
import com.harsh.desicrics.designsystem.component.SectionHeader
import com.harsh.desicrics.designsystem.component.Tag
import com.harsh.desicrics.designsystem.component.TagTone
import com.harsh.desicrics.designsystem.icon.DesiIcons
import org.jetbrains.compose.resources.painterResource

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harsh.desicrics.designsystem.component.Avatar
import com.harsh.desicrics.designsystem.component.BallSpinner
import com.harsh.desicrics.designsystem.component.DesiCard
import com.harsh.desicrics.designsystem.component.DesiScaffold
import com.harsh.desicrics.designsystem.component.DesiSheet
import com.harsh.desicrics.designsystem.component.DesiTextField
import com.harsh.desicrics.designsystem.component.GhostButton
import com.harsh.desicrics.designsystem.component.PrimaryButton
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.resources.*
import com.harsh.desicrics.ui.components.PhotoAvatar
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun TeamsScreen(
    onOpenTeam: (teamId: String) -> Unit,
    onBack: () -> Unit,
    /** From a join link: open the join sheet with this code filled in. */
    joinCode: String? = null,
    /** From an empty teams list elsewhere: open the new team sheet straight away. */
    create: Boolean = false,
    viewModel: TeamsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf(if (joinCode != null) JOIN else if (create) CREATE else null) }
    // Coming back from a team the user left or renamed.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    TeamsContent(
        state,
        onOpenTeam,
        onCreate = { sheet = CREATE },
        onJoin = { sheet = JOIN },
        onBack = onBack,
        onRetry = viewModel::refresh,
        onSearch = viewModel::search,
        onLoadMore = viewModel::loadMore,
        onRetryBrowse = viewModel::retryBrowse,
    )
    val close = {
        sheet = null
        viewModel.clearErrors()
    }
    // Opens the team once it's made or found, even if the screen was recreated while that happened.
    LaunchedEffect(state.opened) {
        state.opened?.let { teamId ->
            viewModel.teamOpened()
            close()
            onOpenTeam(teamId)
        }
    }
    when (sheet) {
        CREATE -> TeamDetailsSheet(
            title = stringResource(Res.string.teams_create_title),
            action = stringResource(Res.string.teams_create_action),
            saving = state.saving,
            failed = state.actionFailed,
            onSave = viewModel::create,
            onDismiss = close,
        )
        JOIN -> JoinTeamSheet(
            initialCode = joinCode.orEmpty(),
            saving = state.saving,
            failed = state.joinFailed,
            onJoin = viewModel::join,
            onDismiss = close,
        )
    }
}

private const val CREATE = "create"
private const val JOIN = "join"

@Composable
fun TeamsContent(
    state: TeamsUiState,
    onOpenTeam: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit = {},
    onSearch: (String) -> Unit = {},
    onLoadMore: () -> Unit = {},
    onRetryBrowse: () -> Unit = {},
) {
    val space = DesiTheme.space
    val searching = state.query.isNotBlank()
    val mine = state.mine
    val waiting = state.waiting
    val others = state.others
    DesiScaffold(title = stringResource(Res.string.teams_title), onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = space.screen, vertical = space.s4),
            verticalArrangement = Arrangement.spacedBy(space.s3),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(space.s3)) {
                    ActionTile(DesiIcons.GroupAdd, stringResource(Res.string.teams_create), onCreate, Modifier.weight(1f))
                    ActionTile(DesiIcons.QrCode, stringResource(Res.string.teams_join), onJoin, Modifier.weight(1f))
                }
            }
            item {
                DesiTextField(
                    value = state.query,
                    onValueChange = { onSearch(it.take(60)) },
                    label = stringResource(Res.string.teams_search),
                    leadingIcon = DesiIcons.Search,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
                )
            }
            // One message when offline, not one per list (#242): the user's teams, if they failed with nothing
            // kept to show; else that they're from last time; and else the browse below.
            if (state.loadFailed) {
                item { ErrorState(stringResource(Res.string.error_teams_title), stringResource(Res.string.error_connection_body), onRetry = onRetry, retrying = state.loading, compact = true) }
            } else if (state.stale) {
                item {
                    ErrorBanner(
                        stringResource(Res.string.teams_offline_body),
                        title = stringResource(Res.string.home_error_title),
                        icon = DesiIcons.CloudOff,
                        action = stringResource(Res.string.common_try_again),
                        onAction = onRetry,
                        warning = true,
                    )
                }
            }
            if (!searching && !state.loading && state.teams.isEmpty() && state.requested.isEmpty() && !state.loadFailed) {
                item { EmptyState(DesiIcons.Shield, stringResource(Res.string.teams_empty_title), body = stringResource(Res.string.teams_empty)) }
            }
            if (mine.isNotEmpty()) {
                item { SectionHeader(stringResource(Res.string.teams_yours), icon = DesiIcons.Shield, modifier = Modifier.padding(top = space.s2)) }
                item { TeamList(mine, onOpenTeam) }
            }
            if (waiting.isNotEmpty()) {
                item { SectionHeader(stringResource(Res.string.teams_waiting), icon = DesiIcons.Clock, modifier = Modifier.padding(top = space.s2)) }
                item { TeamList(waiting, onOpenTeam, requested = true) }
            }
            if (others.isNotEmpty()) {
                item { SectionHeader(stringResource(Res.string.teams_others), icon = DesiIcons.Teams, modifier = Modifier.padding(top = space.s2)) }
                item { TeamList(others, onOpenTeam) }
            }
            // Asks for the next page when the list scrolls down to here.
            if (!state.browsedAll && !state.browseFailed && state.browsed.isNotEmpty()) {
                item(key = "more") {
                    LaunchedEffect(state.browsed.size, state.query) { onLoadMore() }
                }
            }
            when {
                // Already said above.
                state.browseFailed && (state.loadFailed || state.stale) -> Unit
                state.browseFailed -> item {
                    ErrorState(stringResource(Res.string.error_other_teams_title), stringResource(Res.string.error_connection_body), onRetry = onRetryBrowse, compact = true)
                }
                state.browsing -> item {
                    Box(Modifier.fillMaxWidth().padding(vertical = space.s4), contentAlignment = Alignment.Center) { BallSpinner(size = 28.dp) }
                }
                searching && mine.isEmpty() && waiting.isEmpty() && others.isEmpty() -> item {
                    EmptyState(DesiIcons.Search, stringResource(Res.string.teams_no_match))
                }
            }
        }
    }
}

/** Teams on one card, a row each; [requested] marks them as ones the user is waiting to join. */
@Composable
internal fun TeamList(teams: List<TeamSummary>, onOpenTeam: (String) -> Unit, requested: Boolean = false) {
    ListCard {
        teams.forEachIndexed { index, team -> TeamListRow(team, divider = index > 0, onClick = { onOpenTeam(team.id) }, requested = requested) }
    }
}

@Composable
private fun TeamListRow(team: TeamSummary, divider: Boolean, onClick: () -> Unit, requested: Boolean = false) {
    val count = pluralStringResource(Res.plurals.teams_member_count, team.memberCount, team.memberCount)
    ListRow(
        title = team.name,
        subtitle = listOf(team.city, count).filter { it.isNotBlank() }.joinToString(" · "),
        leading = { PhotoAvatar(team.name, team.logoUrl, size = 44) },
        trailing = {
            if (team.myRole == TeamRole.ADMIN) Tag(stringResource(Res.string.teams_role_admin), tone = TagTone.BRAND)
            if (requested) Tag(stringResource(Res.string.team_requested), tone = TagTone.WARN, icon = DesiIcons.Clock)
            Icon(painterResource(DesiIcons.ChevronRight), null, tint = DesiTheme.colors.muted, modifier = Modifier.size(DesiTheme.size.iconSmall))
        },
        divider = divider,
        onClick = onClick,
    )
}

/** One team on its own card, for pickers and search results. */
@Composable
internal fun TeamRow(team: TeamSummary, onClick: () -> Unit) {
    ListCard { TeamListRow(team, divider = false, onClick = onClick) }
}

/** Name and city, for a new team or renaming one. */
@Composable
internal fun TeamDetailsSheet(
    title: String,
    action: String,
    saving: Boolean,
    failed: Boolean,
    onSave: (name: String, city: String) -> Unit,
    onDismiss: () -> Unit,
    initialName: String = "",
    initialCity: String = "",
    /** The server's reason, shown instead of the connection message when [failed]. */
    error: String? = null,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var city by rememberSaveable { mutableStateOf(initialCity) }
    DesiSheet(title, onDismiss) {
        DesiTextField(
            value = name,
            onValueChange = { name = it.take(60) },
            label = stringResource(Res.string.teams_name),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
        CityField(value = city, onValueChange = { city = it }, label = stringResource(Res.string.teams_city))
        if (failed) ErrorBanner(error ?: stringResource(Res.string.teams_action_failed))
        PrimaryButton(action, onClick = { onSave(name, city) }, enabled = name.isNotBlank(), loading = saving, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
internal fun JoinTeamSheet(saving: Boolean, failed: Boolean, onJoin: (String) -> Unit, onDismiss: () -> Unit, initialCode: String = "") {
    var code by rememberSaveable { mutableStateOf(initialCode) }
    DesiSheet(stringResource(Res.string.teams_join_title), onDismiss, stringResource(Res.string.teams_join_hint)) {
        DesiTextField(
            value = code,
            onValueChange = { new -> code = new.filter { it.isLetterOrDigit() }.uppercase().take(8) },
            label = stringResource(Res.string.teams_join_any_code),
            error = stringResource(Res.string.teams_join_no_team).takeIf { failed },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
        )
        PrimaryButton(
            stringResource(Res.string.teams_join_action),
            onClick = { onJoin(code) },
            enabled = code.length >= 6,
            loading = saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// Previews: sample team names only; all labels come from string resources.

@Preview
@Composable
private fun TeamsPreview() = DesiTheme(darkTheme = false) {
    TeamsContent(
        TeamsUiState(
            loading = false,
            teams = listOf(TeamSummary("t1", "Andheri Strikers", "Mumbai", 14, TeamRole.ADMIN), TeamSummary("t2", "Powai XI", "", 9)),
            requested = listOf(TeamSummary("t3", "Kothrud Kings", "Pune", 12)),
        ),
        {}, {}, {}, {},
    )
}

@Preview
@Composable
private fun TeamsEmptyDarkPreview() = DesiTheme(darkTheme = true) { TeamsContent(TeamsUiState(loading = false), {}, {}, {}, {}) }
