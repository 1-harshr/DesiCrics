package com.harsh.desicrics.ui.system

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.harsh.desicrics.data.NotificationPrompt
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
actual fun RegisterForPush(onToken: suspend (String) -> Unit) {
    val scope = rememberCoroutineScope()
    // The token is worth sending even if notifications are refused: they can be allowed later in settings.
    LaunchedEffect(Unit) {
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> scope.launch { runCatching { onToken(token) } } }
        }
    }
}

@Composable
actual fun rememberNotificationPermission(onResult: (allowed: Boolean) -> Unit): NotificationPermission? {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val prompt = koinInject<NotificationPrompt>()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    val needed = remember(context) { context.needsNotificationPermission() }
    if (!needed) return null
    return NotificationPermission(
        ask = {
            prompt.asking()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        isBlocked = { prompt.isBlocked(activity.showsRationale()) },
        openSettings = { context.openNotificationSettings() },
    )
}

@Composable
actual fun rememberPlatformAskAfterFollowing(onOff: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val prompt = koinInject<NotificationPrompt>()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return {
        val asks = context.needsNotificationPermission()
        val blocked = asks && prompt.isBlocked(activity.showsRationale())
        when {
            context.notificationsOn() -> Unit
            asks && prompt.askAfterFollowing(activity.showsRationale()) -> launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            // Asking won't show anything, or they're switched off in settings: say so, once (#251).
            (blocked || !asks) && prompt.hintAfterFollowing() -> onOff()
        }
    }
}

@Composable
actual fun rememberNotificationStatus(): NotificationStatus? {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val prompt = koinInject<NotificationPrompt>()
    var on by remember(context) { mutableStateOf(context.notificationsOn()) }
    // Back from the phone's settings, or the system dialog: show what they chose.
    LifecycleResumeEffect(context) {
        on = context.notificationsOn()
        onPauseOrDispose {}
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { on = context.notificationsOn() }
    return NotificationStatus(
        on = on,
        turnOn = {
            if (context.needsNotificationPermission() && !prompt.isBlocked(activity.showsRationale())) {
                prompt.asking()
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                context.openNotificationSettings()
            }
        },
        openSettings = { context.openNotificationSettings() },
    )
}

/** Notifications from the app reach the screen: allowed, and not switched off in the phone's settings. */
private fun Context.notificationsOn() = NotificationManagerCompat.from(this).areNotificationsEnabled()

/** Android 13 and up ask before showing notifications. */
private fun Context.needsNotificationPermission() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

/** After one "Don't allow", Android offers to explain before asking again; after two it stops showing the dialog. */
private fun Activity?.showsRationale() = this != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)

private fun Context.openNotificationSettings() {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
}
