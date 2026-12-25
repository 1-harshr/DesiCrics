package com.harsh.desicrics.ui.community
import androidx.compose.foundation.layout.imePadding
import com.harsh.desicrics.ui.components.CityField
import com.harsh.desicrics.designsystem.component.ErrorBanner
import com.harsh.desicrics.designsystem.component.ErrorState

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.ui.unit.dp
import com.harsh.desicrics.designsystem.component.EmptyState
import com.harsh.desicrics.designsystem.component.IconTile
import com.harsh.desicrics.designsystem.component.ListCard
import com.harsh.desicrics.designsystem.component.ListRow
import com.harsh.desicrics.designsystem.component.RankBadge
import com.harsh.desicrics.designsystem.component.SectionHeader
import com.harsh.desicrics.designsystem.component.Tag
import com.harsh.desicrics.designsystem.component.TagTone
import com.harsh.desicrics.designsystem.icon.DesiIcons
import com.harsh.desicrics.ui.components.PhotoAvatar
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harsh.desicrics.designsystem.component.ChoiceChips
import com.harsh.desicrics.designsystem.component.DesiCard
import com.harsh.desicrics.designsystem.component.DesiScaffold
import com.harsh.desicrics.designsystem.component.DesiSheet
import com.harsh.desicrics.designsystem.component.DesiTextField
import com.harsh.desicrics.designsystem.component.GhostButton
import com.harsh.desicrics.designsystem.component.PhoneNumberField
import com.harsh.desicrics.designsystem.component.PrimaryButton
import com.harsh.desicrics.designsystem.component.SegmentedControl
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.model.DirectoryKind
import com.harsh.desicrics.model.LookingForKind
import com.harsh.desicrics.model.LookingForPost
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.resources.*
import com.harsh.desicrics.api.ReportTarget
import com.harsh.desicrics.ui.safety.ReportSheet
import com.harsh.desicrics.ui.safety.ReportSubject
import com.harsh.desicrics.ui.social.PlayerLine
import com.harsh.desicrics.ui.teams.TeamRow
import com.harsh.desicrics.ui.text.displayPhone
import com.harsh.desicrics.ui.text.epochMillisAt
import com.harsh.desicrics.ui.text.dateLabel
import com.harsh.desicrics.ui.text.pickerMoment
import com.harsh.desicrics.util.nowMillis
import com.harsh.desicrics.api.isIndianPhoneNumber
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private sealed interface CommunitySheet {
    data object Post : CommunitySheet
    data class Respond(val post: LookingForPost) : CommunitySheet
    data object AddEntry : CommunitySheet
}

@Composable
fun CommunityScreen(
    city: String,
    myId: String,
    onOpenPlayer: (String) -> Unit,
    onOpenTeam: (String) -> Unit,
    onBack: () -> Unit,
    /** The user's mobile from their profile, to fill in a reply. */
    myPhone: String = "",
    viewModel: CommunityViewModel = koinViewModel { parametersOf(city) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<CommunitySheet?>(null) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    val space = DesiTheme.space
    val colors = DesiTheme.colors
    val prefix = stringResource(Res.string.common_phone_prefix)
    val dial = rememberDialer()
    var report by remember { mutableStateOf<ReportSubject?>(null) }
    val close = {
        sheet = null
        viewModel.clearError()
    }
    // A failure on the list (closing a post, removing an entry) mustn't greet the next sheet.
    val show = { next: CommunitySheet ->
        viewModel.clearError()
        sheet = next
    }

    DesiScaffold(title = stringResource(Res.string.community_title), onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = space.screen, vertical = space.s4),
            verticalArrangement = Arrangement.spacedBy(space.s3),
        ) {
            CityField(
                value = state.city,
                onValueChange = viewModel::setCity,
                label = stringResource(Res.string.community_city),
                leadingIcon = DesiIcons.Location,
                supportingText = stringResource(Res.string.community_city_hint).takeIf { state.city.isBlank() },
            )
            SegmentedControl(CommunityTab.entries, selected = state.tab, label = { stringResource(it.label) }, onSelect = viewModel::setTab)
            if (state.actionFailed && sheet == null) {
                ErrorBanner(
                    stringResource(Res.string.community_list_action_failed),
                    action = stringResource(Res.string.match_dismiss),
                    onAction = viewModel::clearError,
                )
            }
            if (state.failed) ErrorState(stringResource(Res.string.error_community_title), stringResource(Res.string.error_connection_body), onRetry = viewModel::retry, compact = true)
            when (state.tab) {
                CommunityTab.LOOKING_FOR -> {
                    PrimaryButton(stringResource(Res.string.looking_for_post), onClick = { show(CommunitySheet.Post) }, enabled = state.city.isNotBlank(), modifier = Modifier.fillMaxWidth(), leadingIcon = DesiIcons.Add)
                    // Posts you run (yours, and your teams' if you're an admin) are listed below, with their replies.
                    val mine = state.myPosts.map { it.id }.toSet()
                    val others = state.posts.filter { it.author.profileId != myId && it.id !in mine }
                    if (!state.loading && state.city.isNotBlank() && others.isEmpty()) {
                        // Your own posts are left out above, so once you've posted, say no one else has.
                        val empty = if (mine.isEmpty()) stringResource(Res.string.looking_for_empty) else stringResource(Res.string.looking_for_empty_others, state.city.trim())
                        EmptyState(DesiIcons.Search, empty)
                    }
                    others.forEach { post ->
                        PostCard(post) {
                            ReportButton { report = ReportSubject(ReportTarget.POST, post.id, post.team?.name ?: post.author.name, blockId = post.author.profileId) }
                            when {
                                post.responded || post.id in state.answered -> Text(stringResource(Res.string.looking_for_responded), style = DesiTheme.type.caption, color = colors.brand)
                                else -> TextButton(onClick = { show(CommunitySheet.Respond(post)) }) {
                                    Text(stringResource(Res.string.looking_for_respond), style = DesiTheme.type.button, color = colors.brand)
                                }
                            }
                        }
                    }
                    if (state.myPosts.isNotEmpty()) {
                        SectionHeader(stringResource(Res.string.looking_for_mine), Modifier.padding(top = space.s4), icon = DesiIcons.History)
                        state.myPosts.forEach { post ->
                            val open = post.id in expanded
                            PostCard(post, repliesOpen = open, onToggleReplies = { expanded = if (open) expanded - post.id else expanded + post.id }) {
                                if (post.open) {
                                    TextButton(onClick = { viewModel.close(post.id) }) {
                                        Text(stringResource(Res.string.looking_for_close), style = DesiTheme.type.button, color = colors.muted)
                                    }
                                } else Text(stringResource(Res.string.looking_for_closed), style = DesiTheme.type.caption, color = colors.muted)
                            }
                            // The replies, with numbers to call: only whoever runs the post ever sees these.
                            if (open) post.responses.forEach { reply ->
                                Row(Modifier.padding(start = space.s4), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        stringResource(Res.string.looking_for_reply_line, reply.from.name, displayPhone(reply.phone, prefix), reply.message),
                                        style = DesiTheme.type.body,
                                        color = colors.ink,
                                        modifier = Modifier.weight(1f),
                                    )
                                    CallButton(reply.from.name, reply.phone, dial)
                                    ReportButton { report = ReportSubject(ReportTarget.PLAYER, reply.from.profileId, reply.from.name, blockId = reply.from.profileId) }
                                }
                            }
                        }
                    }
                }
                CommunityTab.RANKINGS -> {
                    SegmentedControl(
                        listOf(false, true),
                        selected = state.rankPlayers,
                        label = { stringResource(if (it) Res.string.rankings_players else Res.string.rankings_teams) },
                        onSelect = viewModel::setRankPlayers,
                    )
                    Text(stringResource(Res.string.rankings_hint), style = DesiTheme.type.caption, color = colors.muted)
                    val empty = if (state.rankPlayers) state.playerRankings.isEmpty() else state.teamRankings.isEmpty()
                    if (!state.loading && state.city.isNotBlank() && empty) EmptyState(DesiIcons.Leaderboard, stringResource(Res.string.rankings_empty))
                    if (!empty) ListCard {
                        if (state.rankPlayers) {
                            state.playerRankings.forEachIndexed { i, row ->
                                RankRow(i + 1, "${row.score}", row.player.name, row.player.city, row.player.photoUrl) { onOpenPlayer(row.player.profileId) }
                            }
                        } else {
                            state.teamRankings.forEachIndexed { i, row ->
                                RankRow(i + 1, "${row.rating}", row.team.name, row.team.city, row.team.logoUrl) { onOpenTeam(row.team.id) }
                            }
                        }
                    }
                }
                CommunityTab.DIRECTORY -> {
                    ChoiceChips(DirectoryKind.entries, selected = state.directoryKind, label = { stringResource(it.label) }, onSelect = viewModel::setDirectoryKind)
                    PrimaryButton(stringResource(Res.string.directory_add), onClick = { show(CommunitySheet.AddEntry) }, enabled = state.city.isNotBlank(), modifier = Modifier.fillMaxWidth(), leadingIcon = DesiIcons.Add)
                    if (!state.loading && state.city.isNotBlank() && state.directory.isEmpty()) EmptyState(state.directoryKind.icon, stringResource(Res.string.directory_empty))
                    if (state.directory.isNotEmpty()) ListCard {
                        state.directory.forEachIndexed { index, entry ->
                            ListRow(
                                title = entry.name,
                                subtitle = listOf(displayPhone(entry.phone, prefix), entry.notes).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { null },
                                leading = { IconTile(entry.kind.icon) },
                                trailing = {
                                    if (entry.phone.isNotBlank()) CallButton(entry.name, entry.phone, dial)
                                    if (entry.addedBy == myId) {
                                        androidx.compose.material3.IconButton(onClick = { viewModel.removeEntry(entry.id) }) {
                                            Icon(painterResource(DesiIcons.Delete), stringResource(Res.string.directory_remove), tint = colors.muted)
                                        }
                                    } else ReportButton { report = ReportSubject(ReportTarget.DIRECTORY, entry.id, entry.name, blockId = entry.addedBy) }
                                },
                                divider = index > 0,
                                // Calling is what the directory is for: the whole row dials.
                                onClick = if (entry.phone.isNotBlank()) ({ dial(entry.phone) }) else null,
                            )
                        }
                    }
                }
            }
        }
    }

    report?.let { subject -> ReportSheet(subject, onDismiss = { report = null }, onBlocked = viewModel::retry) }
    when (val current = sheet) {
        null -> Unit
        CommunitySheet.Post -> PostSheet(state.adminTeams, state.saving, state.actionFailed, onPost = { kind, date, note, team ->
            viewModel.post(kind, date, note, team, onDone = close)
        }, onDismiss = close)
        is CommunitySheet.Respond -> RespondSheet(current.post, myPhone, state.saving, state.actionFailed, state.alreadyAnswered, onSend = { message, phone ->
            viewModel.respond(current.post.id, message, phone, onDone = close)
        }, onDismiss = close)
        CommunitySheet.AddEntry -> AddEntrySheet(state.directoryKind, state.saving, state.actionFailed, onAdd = { kind, name, phone, notes ->
            viewModel.addEntry(kind, name, phone, notes, onDone = close)
        }, onDismiss = close)
    }
}

@Composable
private fun PostCard(
    post: LookingForPost,
    repliesOpen: Boolean = false,
    /** Set when the caller may read the replies; otherwise the count is plain text. */
    onToggleReplies: (() -> Unit)? = null,
    action: @Composable () -> Unit,
) {
    val colors = DesiTheme.colors
    DesiCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(DesiTheme.space.s3)) {
            IconTile(post.kind.icon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s1)) {
                Text(stringResource(post.kind.label), style = DesiTheme.type.bodyStrong, color = colors.ink)
                Text(
                    stringResource(Res.string.looking_for_by, post.team?.name ?: post.author.name, dateLabel(post.date), post.city),
                    style = DesiTheme.type.caption,
                    color = colors.muted,
                )
                if (post.note.isNotBlank()) Text(post.note, style = DesiTheme.type.body, color = colors.ink)
                if (post.responseCount > 0) {
                    val count = pluralStringResource(Res.plurals.looking_for_responses, post.responseCount, post.responseCount)
                    if (onToggleReplies != null) {
                        Tag(
                            count,
                            Modifier.clip(DesiTheme.radius.full).clickable(onClickLabel = stringResource(Res.string.looking_for_show_replies), onClick = onToggleReplies),
                            tone = TagTone.BRAND,
                            icon = if (repliesOpen) DesiIcons.ExpandLess else DesiIcons.ExpandMore,
                        )
                    } else Text(count, style = DesiTheme.type.caption, color = colors.muted)
                }
            }
        }
        Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) { action() }
    }
}

/** Opens the phone's dialer with a number filled in. Nothing happens on a device that can't call. */
@Composable
private fun rememberDialer(): (String) -> Unit {
    val uris = LocalUriHandler.current
    return remember(uris) {
        { phone -> runCatching { uris.openUri("tel:" + phone.filter { it.isDigit() || it == '+' }) } }
    }
}

@Composable
private fun CallButton(name: String, phone: String, dial: (String) -> Unit) {
    androidx.compose.material3.IconButton(onClick = { dial(phone) }) {
        Icon(painterResource(DesiIcons.Phone), stringResource(Res.string.community_call, name), tint = DesiTheme.colors.brand)
    }
}

@Composable
private fun ReportButton(onClick: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick) {
        Icon(painterResource(DesiIcons.Flag), stringResource(Res.string.report_action), tint = DesiTheme.colors.muted)
    }
}

/** A place in a city ranking: badge, photo or logo, name and city, then the score. */
@Composable
private fun RankRow(place: Int, value: String, name: String, city: String, photo: String?, onClick: () -> Unit) {
    ListRow(
        title = name,
        subtitle = city.ifBlank { null },
        leading = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesiTheme.space.s3)) {
                RankBadge(place, size = 28.dp)
                PhotoAvatar(name, photo, size = 40)
            }
        },
        trailing = { Text(value, style = DesiTheme.type.scoreMd, color = if (place == 1) DesiTheme.colors.brand else DesiTheme.colors.ink) },
        divider = place > 1,
        onClick = onClick,
    )
}

private val LookingForKind.icon: DrawableResource
    get() = when (this) {
        LookingForKind.OPPONENT -> DesiIcons.Swap
        LookingForKind.PLAYER -> DesiIcons.PersonAdd
        LookingForKind.GROUND -> DesiIcons.Stadium
        LookingForKind.UMPIRE -> DesiIcons.Whistle
        LookingForKind.SCORER -> DesiIcons.Edit
    }

private val DirectoryKind.icon: DrawableResource
    get() = when (this) {
        DirectoryKind.GROUND -> DesiIcons.Stadium
        DirectoryKind.UMPIRE -> DesiIcons.Whistle
        DirectoryKind.SCORER -> DesiIcons.Edit
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostSheet(
    teams: List<TeamSummary>,
    saving: Boolean,
    failed: Boolean,
    onPost: (LookingForKind, Long, String, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(LookingForKind.OPPONENT) }
    var note by rememberSaveable { mutableStateOf("") }
    var team by remember { mutableStateOf<TeamSummary?>(null) }
    // Past days are greyed out: the lists start at today, so nobody would see a post for one.
    val today = remember { pickerMoment(nowMillis()).dayUtcMillis }
    val date = rememberDatePickerState(selectableDates = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= today
        }
    })
    DesiSheet(stringResource(Res.string.looking_for_post_title), onDismiss) {
        ChoiceChips(LookingForKind.entries, selected = kind, label = { stringResource(it.label) }, onSelect = { kind = it })
        if (teams.isNotEmpty()) {
            SectionHeader(stringResource(Res.string.looking_for_as_team), icon = DesiIcons.Shield)
            val myself = stringResource(Res.string.looking_for_myself)
            ChoiceChips(listOf<TeamSummary?>(null) + teams, selected = team, label = { it?.name ?: myself }, onSelect = { team = it })
        }
        SectionHeader(stringResource(Res.string.looking_for_date), icon = DesiIcons.Calendar)
        DatePicker(date, title = null, headline = null, showModeToggle = false)
        DesiTextField(value = note, onValueChange = { note = it.take(500) }, label = stringResource(Res.string.looking_for_note), singleLine = false)
        if (failed) ErrorBanner(stringResource(Res.string.community_action_failed))
        PrimaryButton(
            stringResource(Res.string.looking_for_send),
            onClick = { date.selectedDateMillis?.let { onPost(kind, epochMillisAt(it, 0, 0), note, team?.id) } },
            enabled = date.selectedDateMillis != null,
            loading = saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun RespondSheet(
    post: LookingForPost,
    myPhone: String,
    saving: Boolean,
    failed: Boolean,
    alreadyAnswered: Boolean,
    onSend: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val prefix = stringResource(Res.string.common_phone_prefix)
    var message by rememberSaveable { mutableStateOf("") }
    // Digits only, without the country code, as on the profile; their profile's number to start with.
    var phone by rememberSaveable { mutableStateOf(myPhone.trim().removePrefix(prefix).filter { it.isDigit() }.take(MOBILE_DIGITS)) }
    val phoneOk = isIndianPhoneNumber(phone)
    DesiSheet(stringResource(Res.string.looking_for_respond_title, post.team?.name ?: post.author.name), onDismiss) {
        DesiTextField(value = message, onValueChange = { message = it.take(500) }, label = stringResource(Res.string.looking_for_message), singleLine = false)
        PhoneNumberField(
            value = phone,
            onValueChange = { phone = it },
            label = stringResource(Res.string.looking_for_phone),
            countryCode = prefix,
            countryLabel = stringResource(Res.string.common_phone_country),
            placeholder = stringResource(Res.string.common_phone_placeholder),
        )
        if (alreadyAnswered) {
            ErrorBanner(stringResource(Res.string.looking_for_already_responded), icon = DesiIcons.Info, warning = true)
        } else if (failed) {
            ErrorBanner(stringResource(Res.string.community_action_failed))
        }
        PrimaryButton(
            stringResource(Res.string.looking_for_respond_send),
            onClick = { onSend(message, prefix + phone) },
            enabled = message.isNotBlank() && phoneOk && !alreadyAnswered,
            loading = saving,
            modifier = Modifier.fillMaxWidth(),
        )
        // Say what's missing rather than leave a grey button.
        val missing = when {
            message.isBlank() -> Res.string.looking_for_respond_need_message
            !phoneOk -> Res.string.looking_for_respond_need_phone
            else -> null
        }
        if (missing != null) Text(stringResource(missing), style = DesiTheme.type.caption, color = DesiTheme.colors.muted)
    }
}

private const val MOBILE_DIGITS = 10

@Composable
private fun AddEntrySheet(
    initialKind: DirectoryKind,
    saving: Boolean,
    failed: Boolean,
    onAdd: (DirectoryKind, String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    // Asked, not taken from the tab behind the sheet, so an umpire added from Grounds isn't filed as a ground.
    var kind by rememberSaveable { mutableStateOf(initialKind) }
    var name by rememberSaveable { mutableStateOf("") }
    // Digits only, without the country code, as on the profile.
    var phone by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var checked by rememberSaveable { mutableStateOf(false) }
    val prefix = stringResource(Res.string.common_phone_prefix)
    val number = if (phone.isEmpty()) "" else prefix + phone
    val phoneValid = number.isEmpty() || isIndianPhoneNumber(number)
    DesiSheet(stringResource(Res.string.directory_add), onDismiss) {
        SectionHeader(stringResource(Res.string.directory_kind))
        ChoiceChips(DirectoryKind.entries, selected = kind, label = { stringResource(it.singular) }, onSelect = { kind = it })
        DesiTextField(
            value = name,
            onValueChange = { name = it.take(100) },
            label = stringResource(Res.string.directory_name),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
        PhoneNumberField(
            value = phone,
            onValueChange = { phone = it },
            label = stringResource(Res.string.directory_phone),
            countryCode = prefix,
            countryLabel = stringResource(Res.string.common_phone_country),
            placeholder = stringResource(Res.string.common_phone_placeholder),
            error = stringResource(Res.string.directory_phone_invalid).takeIf { checked && !phoneValid },
        )
        DesiTextField(value = notes, onValueChange = { notes = it.take(500) }, label = stringResource(Res.string.directory_notes), singleLine = false)
        if (failed) ErrorBanner(stringResource(Res.string.community_action_failed))
        PrimaryButton(
            stringResource(Res.string.directory_save),
            onClick = {
                checked = true
                if (phoneValid) onAdd(kind, name, number, notes)
            },
            enabled = name.isNotBlank(),
            loading = saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val CommunityTab.label: StringResource
    get() = when (this) {
        CommunityTab.LOOKING_FOR -> Res.string.community_tab_looking_for
        CommunityTab.RANKINGS -> Res.string.community_tab_rankings
        CommunityTab.DIRECTORY -> Res.string.community_tab_directory
    }

private val LookingForKind.label: StringResource
    get() = when (this) {
        LookingForKind.OPPONENT -> Res.string.looking_for_opponent
        LookingForKind.PLAYER -> Res.string.looking_for_player
        LookingForKind.GROUND -> Res.string.looking_for_ground
        LookingForKind.UMPIRE -> Res.string.looking_for_umpire
        LookingForKind.SCORER -> Res.string.looking_for_scorer
    }

/** One of a kind, for the add sheet: "Ground" where the tab says "Grounds". */
private val DirectoryKind.singular: StringResource
    get() = when (this) {
        DirectoryKind.GROUND -> Res.string.directory_kind_ground
        DirectoryKind.UMPIRE -> Res.string.directory_kind_umpire
        DirectoryKind.SCORER -> Res.string.directory_kind_scorer
    }

private val DirectoryKind.label: StringResource
    get() = when (this) {
        DirectoryKind.GROUND -> Res.string.directory_ground
        DirectoryKind.UMPIRE -> Res.string.directory_umpire
        DirectoryKind.SCORER -> Res.string.directory_scorer
    }
