package com.harsh.desicrics.ui.profile
import com.harsh.desicrics.ui.system.NotificationStatus
import com.harsh.desicrics.ui.system.rememberNotificationStatus
import com.harsh.desicrics.ui.system.LightStatusBarIcons
import com.harsh.desicrics.designsystem.component.ErrorBanner
import com.harsh.desicrics.designsystem.component.ErrorState

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harsh.desicrics.api.SupportCategory
import com.harsh.desicrics.api.SupportRequest
import com.harsh.desicrics.designsystem.component.Avatar
import com.harsh.desicrics.designsystem.component.ChoiceChips
import com.harsh.desicrics.designsystem.component.DesiCard
import com.harsh.desicrics.designsystem.component.DesiScaffold
import com.harsh.desicrics.designsystem.component.DesiSheet
import com.harsh.desicrics.designsystem.component.DesiTextField
import com.harsh.desicrics.designsystem.component.DestructiveButton
import com.harsh.desicrics.designsystem.component.GhostButton
import com.harsh.desicrics.designsystem.component.PrimaryButton
import com.harsh.desicrics.designsystem.component.SegmentedControl
import com.harsh.desicrics.designsystem.component.MotifTile
import com.harsh.desicrics.designsystem.component.ThemePicker
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.designsystem.theme.DesiThemeSpec
import com.harsh.desicrics.designsystem.theme.DesiThemes
import com.harsh.desicrics.data.ThemePreference
import com.harsh.desicrics.data.AppMode
import com.harsh.desicrics.data.ModePreference
import com.harsh.desicrics.shell.AppModeSheet
import com.harsh.desicrics.shell.SignOutSheet
import com.harsh.desicrics.shell.label
import com.harsh.desicrics.model.BattingStyle
import com.harsh.desicrics.model.BowlingStyle
import com.harsh.desicrics.model.PlayerRole
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.UserProfile
import com.harsh.desicrics.resources.*
import com.harsh.desicrics.ui.components.PhotoAvatar
import com.harsh.desicrics.ui.home.HomeMatchCard
import com.harsh.desicrics.ui.stats.CareerSection
import com.harsh.desicrics.ui.teams.TeamList
import com.harsh.desicrics.ui.text.displayPhone
import com.harsh.desicrics.ui.text.icon
import com.harsh.desicrics.designsystem.component.EmptyState
import com.harsh.desicrics.designsystem.component.HeroChip
import com.harsh.desicrics.designsystem.component.HeroChips
import com.harsh.desicrics.designsystem.component.HeroIconButton
import com.harsh.desicrics.designsystem.component.HeroIdentity
import com.harsh.desicrics.designsystem.component.HeroScaffold
import com.harsh.desicrics.designsystem.component.IconTile
import com.harsh.desicrics.designsystem.component.ListCard
import com.harsh.desicrics.designsystem.component.ListRow
import com.harsh.desicrics.designsystem.component.SectionHeader
import com.harsh.desicrics.designsystem.icon.DesiIcons
import org.jetbrains.compose.resources.DrawableResource
import com.harsh.desicrics.ui.safety.BlockedPlayersSheet
import com.harsh.desicrics.ui.safety.rememberLegalPages
import com.harsh.desicrics.ui.text.label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private enum class ProfileTab { ABOUT, STATS, MATCHES, TEAMS }

private enum class SettingsSheet { THEME, MODE, CLAIM, SUPPORT, BLOCKED, SIGN_OUT, DELETE }

@Composable
fun ProfileScreen(
    profile: UserProfile,
    onEdit: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    onOpenMatch: (String) -> Unit = {},
    onOpenTeam: (String) -> Unit = {},
    onCompare: () -> Unit = {},
    onNewTeam: () -> Unit = {},
    onJoinTeam: () -> Unit = {},
    viewModel: ProfileViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val themes = koinInject<ThemePreference>()
    val modes = koinInject<ModePreference>()
    val mode by modes.mode.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf<SettingsSheet?>(null) }
    val notifications = rememberNotificationStatus()
    // Coming back from a team the user left or renamed, or a match they played.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val close = {
        sheet = null
        viewModel.clearResult()
    }
    ProfileContent(
        profile = profile,
        state = state,
        onEdit = onEdit,
        onSignOut = onSignOut,
        onBack = onBack,
        onOpenMatch = onOpenMatch,
        onOpenTeam = onOpenTeam,
        onNewTeam = onNewTeam,
        onJoinTeam = onJoinTeam,
        onClaimSuggested = viewModel::claim,
        // Each sheet starts clean, not with the outcome of an earlier claim or message.
        onSettings = {
            viewModel.clearResult()
            sheet = it
        },
        stats = { CareerSection(profile.uid, onCompare = onCompare, name = profile.name, onOpenMatch = onOpenMatch, heading = false, isMe = true) },
        onRetry = viewModel::refresh,
        mode = mode,
        notifications = notifications,
    )
    when (sheet) {
        null -> Unit
        SettingsSheet.THEME -> ThemeSheet(onSelect = themes::select, onDismiss = close)
        SettingsSheet.MODE -> AppModeSheet(mode, onSelect = { close(); modes.select(it) }, onDismiss = close)
        SettingsSheet.CLAIM -> ClaimSheet(state, onClaim = viewModel::claimByCode, onDismiss = close)
        SettingsSheet.SUPPORT -> SupportSheet(state, onSend = { category, message -> viewModel.contactSupport(category, message) }, onDismiss = close)
        SettingsSheet.BLOCKED -> BlockedPlayersSheet(onDismiss = close)
        SettingsSheet.SIGN_OUT -> SignOutSheet(onSignOut = { close(); onSignOut() }, onDismiss = close)
        SettingsSheet.DELETE -> DeleteAccountSheet(state, onDelete = viewModel::deleteAccount, onSignOut = { close(); onSignOut() }, onDismiss = close)
    }
}

@Composable
private fun ProfileContent(
    profile: UserProfile,
    state: ProfileUiState,
    onEdit: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    onOpenMatch: (String) -> Unit,
    onOpenTeam: (String) -> Unit,
    onClaimSuggested: (String) -> Unit,
    onSettings: (SettingsSheet) -> Unit,
    stats: @Composable () -> Unit = {},
    onRetry: () -> Unit = {},
    mode: AppMode = AppMode.FULL,
    onNewTeam: () -> Unit = {},
    onJoinTeam: () -> Unit = {},
    notifications: NotificationStatus? = null,
) {
    val colors = DesiTheme.colors
    val space = DesiTheme.space
    var tab by rememberSaveable { mutableStateOf(ProfileTab.ABOUT) }
    // The suggestion last tapped, so only its card shows the claim going through or failing.
    var claiming by remember { mutableStateOf<String?>(null) }
    LightStatusBarIcons()
    HeroScaffold(
        title = profile.name,
        onBack = null,
        actions = { HeroIconButton(DesiIcons.Edit, stringResource(Res.string.profile_edit), onEdit) },
        hero = {
            HeroIdentity(
                name = profile.name,
                eyebrow = stringResource(Res.string.profile_eyebrow),
                avatar = { PhotoAvatar(profile.name, profile.photoUrl, size = 72) },
            )
            HeroChips(
                listOf(
                    HeroChip(stringResource(profile.role.label), profile.role.icon),
                    HeroChip(profile.city, DesiIcons.Location),
                    HeroChip(stringResource(profile.battingStyle.label), DesiIcons.Bat),
                    HeroChip(if (profile.bowlingStyle == BowlingStyle.NONE) "" else stringResource(profile.bowlingStyle.label), DesiIcons.Ball),
                ),
            )
        },
    ) {
        state.claimable.forEach { player ->
            val mine = claiming == player.profileId
            ClaimSuggestion(
                player,
                saving = mine && state.saving,
                failed = mine && state.result == SettingsResult.CLAIM_FAILED,
                onClaim = {
                    claiming = player.profileId
                    onClaimSuggested(player.profileId)
                },
            )
        }
        SegmentedControl(
            options = ProfileTab.entries,
            selected = tab,
            label = { stringResource(it.label) },
            onSelect = { tab = it },
        )
        when (tab) {
            ProfileTab.ABOUT -> AboutTab(profile, onEdit, onSignOut, onSettings = {
                claiming = null
                onSettings(it)
            }, mode = mode, notifications = notifications)
            ProfileTab.STATS -> stats()
            ProfileTab.MATCHES -> ListTab(state.matches, Res.string.profile_no_matches, state.loadFailed, DesiIcons.History, onRetry) { matches ->
                Column(verticalArrangement = Arrangement.spacedBy(space.s3)) {
                    matches.forEach { HomeMatchCard(it, isMine = it.scorerUid == profile.uid, onClick = { onOpenMatch(it.id) }) }
                }
            }
            ProfileTab.TEAMS -> {
                if (state.requested.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(space.s3)) {
                        SectionHeader(stringResource(Res.string.teams_waiting), icon = DesiIcons.Clock)
                        TeamList(state.requested, onOpenTeam, requested = true)
                    }
                }
                ListTab(
                    state.teams, Res.string.teams_empty, state.loadFailed, DesiIcons.Shield, onRetry,
                    emptyAction = {
                        // Somewhere to go from "make one, or join with a code".
                        Column(verticalArrangement = Arrangement.spacedBy(space.s2)) {
                            PrimaryButton(stringResource(Res.string.teams_create), onNewTeam, Modifier.fillMaxWidth(), leadingIcon = DesiIcons.GroupAdd)
                            GhostButton(stringResource(Res.string.teams_join), onJoinTeam, Modifier.fillMaxWidth(), leadingIcon = DesiIcons.QrCode)
                        }
                    },
                ) { teams ->
                    TeamList(teams, onOpenTeam)
                }
            }
        }
    }
}

@Composable
private fun AboutTab(
    profile: UserProfile,
    onEdit: () -> Unit,
    onSignOut: () -> Unit,
    onSettings: (SettingsSheet) -> Unit,
    mode: AppMode,
    notifications: NotificationStatus?,
) {
    val colors = DesiTheme.colors
    val space = DesiTheme.space
    val legal = rememberLegalPages()
    val empty = stringResource(Res.string.common_empty_value)
    if (profile.code.isNotEmpty()) {
        com.harsh.desicrics.ui.components.PublicCodeCard(
            code = profile.code,
            label = stringResource(Res.string.profile_code),
            shareText = stringResource(Res.string.profile_code_share_text, com.harsh.desicrics.ui.components.formatPublicCode(profile.code)),
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(space.s3)) {
        SectionHeader(stringResource(Res.string.profile_section_details), icon = DesiIcons.Person, action = stringResource(Res.string.profile_edit_short), onAction = onEdit)
        ListCard {
            ListRow(if (profile.phone.isBlank()) empty else displayPhone(profile.phone, stringResource(Res.string.common_phone_prefix)), subtitle = stringResource(Res.string.profile_mobile), leading = { IconTile(DesiIcons.Phone) })
            ListRow(profile.email ?: empty, subtitle = stringResource(Res.string.profile_email), leading = { IconTile(DesiIcons.Mail) }, divider = true)
            ListRow(stringResource(profile.battingStyle.label), subtitle = stringResource(Res.string.profile_batting), leading = { IconTile(DesiIcons.Bat) }, divider = true)
            if (profile.bowlingStyle != BowlingStyle.NONE) {
                ListRow(stringResource(profile.bowlingStyle.label), subtitle = stringResource(Res.string.profile_bowling), leading = { IconTile(DesiIcons.Ball) }, divider = true)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(space.s3)) {
        SectionHeader(stringResource(Res.string.profile_settings), icon = DesiIcons.Settings)
        ListCard {
            ListRow(
                stringResource(Res.string.profile_theme),
                subtitle = stringResource(DesiTheme.spec.name),
                leading = { MotifTile(DesiTheme.motifs.ball) },
                onClick = { onSettings(SettingsSheet.THEME) },
            )
            ListRow(
                stringResource(Res.string.mode_title),
                subtitle = stringResource(mode.label),
                leading = { IconTile(DesiIcons.Swap) },
                divider = true,
                onClick = { onSettings(SettingsSheet.MODE) },
            )
            // The only way back to notifications once they're off, wherever they were turned off (#251).
            if (notifications != null) {
                ListRow(
                    stringResource(Res.string.profile_notifications),
                    subtitle = stringResource(if (notifications.on) Res.string.profile_notifications_on else Res.string.profile_notifications_off),
                    leading = { IconTile(DesiIcons.Notifications) },
                    divider = true,
                    onClick = if (notifications.on) notifications.openSettings else notifications.turnOn,
                )
            }
            ListRow(stringResource(Res.string.profile_claim), leading = { IconTile(DesiIcons.Badge) }, divider = true, onClick = { onSettings(SettingsSheet.CLAIM) })
            ListRow(stringResource(Res.string.profile_support), leading = { IconTile(DesiIcons.Support) }, divider = true, onClick = { onSettings(SettingsSheet.SUPPORT) })
            ListRow(stringResource(Res.string.blocked_title), leading = { IconTile(DesiIcons.Shield) }, divider = true, onClick = { onSettings(SettingsSheet.BLOCKED) })
            ListRow(stringResource(Res.string.legal_privacy), leading = { IconTile(DesiIcons.Info) }, divider = true, onClick = legal.privacy)
            ListRow(stringResource(Res.string.legal_terms), leading = { IconTile(DesiIcons.Info) }, divider = true, onClick = legal.terms)
            ListRow(stringResource(Res.string.profile_sign_out), leading = { IconTile(DesiIcons.Logout) }, divider = true, onClick = { onSettings(SettingsSheet.SIGN_OUT) })
            ListRow(
                stringResource(Res.string.profile_delete),
                leading = { IconTile(DesiIcons.Delete, tint = colors.event.wicket, container = colors.event.wicket.copy(alpha = 0.12f)) },
                titleColor = colors.event.wicket,
                divider = true,
                onClick = { onSettings(SettingsSheet.DELETE) },
            )
        }
    }
}

/** A list that's still loading (null), empty, or ready. */
@Composable
private fun <T> ColumnScope.ListTab(
    items: List<T>?,
    empty: StringResource,
    failed: Boolean,
    icon: DrawableResource,
    onRetry: () -> Unit,
    emptyAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.(List<T>) -> Unit,
) {
    when {
        items == null && failed -> ErrorState(stringResource(Res.string.error_list_title), stringResource(Res.string.error_connection_body), onRetry = onRetry, compact = true)
        items == null -> Unit
        items.isEmpty() -> EmptyState(icon, stringResource(empty), action = emptyAction)
        else -> content(items)
    }
}

/** A team added this user, by their verified number, before they had the app. */
@Composable
private fun ClaimSuggestion(player: PlayerSummary, saving: Boolean, failed: Boolean, onClaim: () -> Unit) {
    DesiCard(Modifier.fillMaxWidth()) {
        IconTile(DesiIcons.Badge)
        Text(stringResource(Res.string.profile_claimable_title), style = DesiTheme.type.bodyStrong, color = DesiTheme.colors.ink)
        Text(stringResource(Res.string.profile_claimable_body, player.name), style = DesiTheme.type.body, color = DesiTheme.colors.muted)
        if (failed) ErrorBanner(stringResource(Res.string.profile_claimable_failed))
        PrimaryButton(stringResource(Res.string.profile_claimable_action), onClick = onClaim, loading = saving, modifier = Modifier.fillMaxWidth())
    }
}

/** Every theme as a live preview; picking one restyles the app straight away, sheet included. */
@Composable
private fun ThemeSheet(onSelect: (DesiThemeSpec) -> Unit, onDismiss: () -> Unit) {
    DesiSheet(stringResource(Res.string.profile_theme), onDismiss, stringResource(Res.string.profile_theme_hint)) {
        ThemePicker(DesiThemes.all, selected = DesiTheme.spec, onSelect = onSelect)
        PrimaryButton(stringResource(Res.string.rules_done), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ClaimSheet(state: ProfileUiState, onClaim: (String) -> Unit, onDismiss: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    DesiSheet(stringResource(Res.string.profile_claim), onDismiss, stringResource(Res.string.profile_claim_hint)) {
        if (state.result == SettingsResult.CLAIMED) {
            Text(stringResource(Res.string.profile_claim_done), style = DesiTheme.type.body, color = DesiTheme.colors.brand)
            PrimaryButton(stringResource(Res.string.rules_done), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            return@DesiSheet
        }
        DesiTextField(
            value = code,
            onValueChange = { new -> code = new.filter { it.isLetterOrDigit() }.uppercase().take(8) },
            label = stringResource(Res.string.profile_claim_code),
            error = stringResource(Res.string.profile_claim_failed).takeIf { state.result == SettingsResult.CLAIM_FAILED },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
        )
        PrimaryButton(
            stringResource(Res.string.profile_claim_action),
            onClick = { onClaim(code) },
            enabled = code.length >= 6,
            loading = state.saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SupportSheet(state: ProfileUiState, onSend: (SupportCategory, String) -> Unit, onDismiss: () -> Unit) {
    var category by rememberSaveable { mutableStateOf(SupportCategory.BUG) }
    var message by rememberSaveable { mutableStateOf("") }
    DesiSheet(stringResource(Res.string.profile_support), onDismiss, stringResource(Res.string.profile_support_hint)) {
        if (state.result == SettingsResult.SUPPORT_SENT) {
            Text(stringResource(Res.string.profile_support_sent), style = DesiTheme.type.body, color = DesiTheme.colors.brand)
            PrimaryButton(stringResource(Res.string.rules_done), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            return@DesiSheet
        }
        SectionHeader(stringResource(Res.string.profile_support_category))
        ChoiceChips(SupportCategory.entries, selected = category, label = { stringResource(it.label) }, onSelect = { category = it })
        DesiTextField(
            value = message,
            onValueChange = { message = it.take(SupportRequest.MAX_MESSAGE) },
            label = stringResource(Res.string.profile_support_message),
            singleLine = false,
            error = stringResource(Res.string.teams_action_failed).takeIf { state.result == SettingsResult.SUPPORT_FAILED },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        PrimaryButton(
            stringResource(Res.string.profile_support_send),
            onClick = { onSend(category, message) },
            enabled = message.isNotBlank(),
            loading = state.saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DeleteAccountSheet(state: ProfileUiState, onDelete: () -> Unit, onSignOut: () -> Unit, onDismiss: () -> Unit) {
    DesiSheet(stringResource(Res.string.profile_delete_title), onDismiss) {
        Text(stringResource(Res.string.profile_delete_body), style = DesiTheme.type.body, color = DesiTheme.colors.ink)
        if (state.result == SettingsResult.DELETE_FAILED) {
            ErrorBanner(stringResource(Res.string.profile_delete_failed))
        }
        if (state.result == SettingsResult.DELETE_NEEDS_SIGN_IN) {
            // Nothing was deleted; after signing back in, deleting goes through (#179).
            ErrorBanner(stringResource(Res.string.profile_delete_sign_in_again))
            PrimaryButton(stringResource(Res.string.profile_sign_out), onClick = onSignOut, modifier = Modifier.fillMaxWidth())
        } else {
            DestructiveButton(stringResource(Res.string.profile_delete_confirm), onClick = onDelete, loading = state.saving, modifier = Modifier.fillMaxWidth())
        }
        GhostButton(stringResource(Res.string.common_cancel), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

private val ProfileTab.label: StringResource
    get() = when (this) {
        ProfileTab.ABOUT -> Res.string.profile_tab_about
        ProfileTab.STATS -> Res.string.profile_tab_stats
        ProfileTab.MATCHES -> Res.string.profile_tab_matches
        ProfileTab.TEAMS -> Res.string.profile_tab_teams
    }

private val SupportCategory.label: StringResource
    get() = when (this) {
        SupportCategory.BUG -> Res.string.support_bug
        SupportCategory.IDEA -> Res.string.support_idea
        SupportCategory.ACCOUNT -> Res.string.support_account
        SupportCategory.OTHER -> Res.string.support_other
    }

// Previews: sample player data only; all labels come from string resources.

private val PreviewProfile = UserProfile(
    uid = "preview",
    name = "Rohan Iyer",
    phone = "+91 98765 43210",
    email = null,
    city = "Mumbai",
    role = PlayerRole.ALL_ROUNDER,
    battingStyle = BattingStyle.LEFT_HAND,
    bowlingStyle = BowlingStyle.RIGHT_ARM_OFF_SPIN,
    createdAt = 0,
)

@Preview
@Composable
private fun ProfilePreview() = DesiTheme(darkTheme = false) {
    ProfileContent(PreviewProfile, ProfileUiState(), {}, {}, {}, {}, {}, {}, {}, notifications = NotificationStatus(on = true, turnOn = {}, openSettings = {}))
}

@Preview
@Composable
private fun ProfileClaimDarkPreview() = DesiTheme(darkTheme = true) {
    ProfileContent(
        PreviewProfile.copy(city = "", bowlingStyle = BowlingStyle.NONE),
        ProfileUiState(claimable = listOf(PlayerSummary("p1", "Rohan", isPlaceholder = true))),
        {}, {}, {}, {}, {}, {}, {},
        notifications = NotificationStatus(on = false, turnOn = {}, openSettings = {}),
    )
}
