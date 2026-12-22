package com.harsh.desicrics.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.harsh.desicrics.resources.Res
import com.harsh.desicrics.resources.common_cancel
import com.harsh.desicrics.resources.notifications_blocked_open_settings
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Turning notifications on when the app can't ask: only the phone's settings can (#183, #251). */
@Composable
internal fun NotificationsOffDialog(title: StringResource, body: StringResource, onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(body)) },
        confirmButton = { TextButton(onClick = onOpenSettings) { Text(stringResource(Res.string.notifications_blocked_open_settings)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
