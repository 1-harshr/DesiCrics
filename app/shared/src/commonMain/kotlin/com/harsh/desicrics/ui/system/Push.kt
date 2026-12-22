package com.harsh.desicrics.ui.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.harsh.desicrics.data.NotificationPrompt
import com.harsh.desicrics.resources.Res
import com.harsh.desicrics.resources.notifications_off_body
import com.harsh.desicrics.resources.notifications_off_title
import com.harsh.desicrics.ui.components.NotificationsOffDialog
import org.koin.compose.koinInject

/**
 * Once per signed-in session: hands this device's push token to [onToken] for the server. Never asks to show
 * notifications; onboarding and following someone do that (#183). Does nothing if push isn't set up.
 */
@Composable
expect fun RegisterForPush(onToken: suspend (String) -> Unit)

/**
 * Asking to show notifications, for onboarding. Null when there's nothing to ask: they're already allowed, or
 * the platform doesn't need permission.
 */
class NotificationPermission(
    /** Shows the system dialog; its answer goes to the `onResult` it was made with. */
    val ask: () -> Unit,
    /** The system won't show its dialog any more, so only the phone's settings can turn them on. Read when tapped. */
    val isBlocked: () -> Boolean,
    /** Opens this app's notification settings. */
    val openSettings: () -> Unit,
)

@Composable
expect fun rememberNotificationPermission(onResult: (allowed: Boolean) -> Unit): NotificationPermission?

/**
 * For a follow button: the first time they follow a team or player without notifications allowed, asks once
 * more, since that's when they matter. If the system won't ask (it has stopped, or they're turned off in the
 * phone's settings), says so once and offers the settings instead (#251). Otherwise does nothing.
 */
@Composable
fun rememberAskAfterFollowing(): () -> Unit {
    var off by rememberSaveable { mutableStateOf(false) }
    val status = rememberNotificationStatus()
    if (off && status != null) {
        NotificationsOffDialog(
            title = Res.string.notifications_off_title,
            body = Res.string.notifications_off_body,
            onOpenSettings = {
                off = false
                status.openSettings()
            },
            onDismiss = { off = false },
        )
    }
    return rememberPlatformAskAfterFollowing(onOff = { off = true })
}

/** The platform half of [rememberAskAfterFollowing]: asks, or calls [onOff] when only the settings can help. */
@Composable
expect fun rememberPlatformAskAfterFollowing(onOff: () -> Unit): () -> Unit

/** Whether this phone shows the app's notifications, for a settings row. */
class NotificationStatus(
    val on: Boolean,
    /** Asks, if the system still will; otherwise opens this app's notification settings. */
    val turnOn: () -> Unit,
    /** Opens this app's notification settings. */
    val openSettings: () -> Unit,
)

/** Kept current as they come back from the phone's settings. Null where the platform has no notifications. */
@Composable
expect fun rememberNotificationStatus(): NotificationStatus?

/**
 * Signed in to an account that was already set up, so onboarding and its notifications step were skipped: on a
 * phone that has never asked, asks once (#251). A "Not now" in onboarding on this phone stands (#183).
 */
@Composable
fun AskForNotificationsOnce() {
    val prompt = koinInject<NotificationPrompt>()
    val permission = rememberNotificationPermission {}
    LaunchedEffect(permission != null) {
        if (permission != null && prompt.askAtSignIn && !permission.isBlocked()) permission.ask()
    }
}
