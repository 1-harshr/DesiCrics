package com.harsh.desicrics.ui.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.harsh.desicrics.designsystem.component.ListCard
import com.harsh.desicrics.designsystem.component.ListRow
import com.harsh.desicrics.designsystem.component.PillButton
import com.harsh.desicrics.designsystem.component.SectionHeader
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.resources.Res
import com.harsh.desicrics.resources.follow
import com.harsh.desicrics.resources.following
import com.harsh.desicrics.ui.components.PhotoAvatar
import com.harsh.desicrics.ui.onboarding.Suggestion
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.stringResource

/**
 * Teams or players to follow under a heading, each with a Follow pill: onboarding's follow step and Search
 * before anything is typed. [onOpen], when given, opens the team or player from its row.
 */
@Composable
internal fun FollowGroup(
    title: String,
    icon: DrawableResource,
    items: List<Suggestion>,
    onToggleFollow: (Suggestion) -> Unit,
    onOpen: ((Suggestion) -> Unit)? = null,
) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(DesiTheme.space.s3)) {
        SectionHeader(title, icon = icon)
        ListCard {
            items.forEachIndexed { i, item ->
                ListRow(
                    title = item.name,
                    subtitle = item.subtitle.ifBlank { null },
                    leading = { PhotoAvatar(item.name, item.photoUrl) },
                    trailing = {
                        PillButton(stringResource(if (item.following) Res.string.following else Res.string.follow), { onToggleFollow(item) }, selected = item.following)
                    },
                    divider = i > 0,
                    onClick = onOpen?.let { open -> { open(item) } },
                )
            }
        }
    }
}
