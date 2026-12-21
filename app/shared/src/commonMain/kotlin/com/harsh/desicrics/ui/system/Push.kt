package com.harsh.desicrics.ui.system

import androidx.compose.runtime.Composable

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
 * more, since that's when they matter. After that, or if the system has stopped asking, does nothing.
 */
@Composable
expect fun rememberAskAfterFollowing(): () -> Unit
