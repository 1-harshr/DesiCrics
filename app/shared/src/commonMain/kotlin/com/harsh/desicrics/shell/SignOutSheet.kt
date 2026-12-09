package com.harsh.desicrics.shell

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.harsh.desicrics.designsystem.component.DesiSheet
import com.harsh.desicrics.designsystem.component.DestructiveButton
import com.harsh.desicrics.designsystem.component.GhostButton
import com.harsh.desicrics.designsystem.icon.DesiIcons
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.resources.Res
import com.harsh.desicrics.resources.common_cancel
import com.harsh.desicrics.resources.profile_sign_out
import com.harsh.desicrics.resources.profile_sign_out_body
import com.harsh.desicrics.resources.profile_sign_out_title
import org.jetbrains.compose.resources.stringResource

/** Asks before signing out, since the row sits in a long settings list. Both modes' settings open it. */
@Composable
fun SignOutSheet(onSignOut: () -> Unit, onDismiss: () -> Unit) {
    DesiSheet(stringResource(Res.string.profile_sign_out_title), onDismiss) {
        Text(stringResource(Res.string.profile_sign_out_body), style = DesiTheme.type.body, color = DesiTheme.colors.ink)
        DestructiveButton(stringResource(Res.string.profile_sign_out), onClick = onSignOut, leadingIcon = DesiIcons.Logout, modifier = Modifier.fillMaxWidth())
        GhostButton(stringResource(Res.string.common_cancel), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
}
