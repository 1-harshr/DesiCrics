package com.harsh.desicrics

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.harsh.desicrics.data.AuthRepository
import com.harsh.desicrics.data.SignedIn
import com.harsh.desicrics.data.SocialRepository
import com.harsh.desicrics.widget.MatchWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Match and team updates from the server. In the background Android shows them itself, and tapping one opens
 * the app with the push's data as extras, which [MainActivity] turns into a link; in the foreground this shows
 * them. Either way tapping one opens its match, team or tournament through the same link handling as a shared
 * /m/ link.
 */
class PushService : FirebaseMessagingService() {

    private val social: SocialRepository by inject()
    private val auth: AuthRepository by inject()
    private val signedIn: SignedIn by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        // Before sign-in there's nobody to register it for; the app registers it after sign-in instead.
        if (auth.currentUser == null) return
        scope.launch { runCatching { social.savePushToken(token) } }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val type = message.data["type"]
        if (type == "live_ended") {
            message.data["matchId"]?.let { NotificationManagerCompat.from(this).cancel(it, LIVE_ID) }
            refreshWidget()
            return
        }
        // Signed out: whatever still arrives (the token couldn't be dropped offline) was for the account that left (#258).
        if (!signedIn()) return
        when (type) {
            "live" -> showLiveScore(message.data).also { refreshWidget() }
            else -> showUpdate(message)
        }
    }

    private fun showUpdate(message: RemoteMessage) {
        val body = message.notification?.body ?: return
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(message.notification?.title ?: getString(R.string.app_name))
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(openLink(linkFor(message.data::get), body.hashCode()))
            .build()
        post(null, body.hashCode(), notification)
    }

    /**
     * One quiet notification per followed match, updated in place each over and wicket until it ends, stops
     * being live, or they unfollow.
     */
    private fun showLiveScore(data: Map<String, String>) {
        val matchId = data["matchId"] ?: return
        val notification = NotificationCompat.Builder(this, LIVE_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(data["title"] ?: getString(R.string.app_name))
            .setContentText(data["score"])
            // Not ongoing: it can be swiped away on every Android version (#221).
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            // Each update renews this. If the scorer stops scoring without ending the match, the stale score
            // goes once no over or wicket has come in for a while.
            .setTimeoutAfter(LIVE_TIMEOUT_MS)
            .setContentIntent(openLink("/m/$matchId", matchId.hashCode()))
            .build()
        post(matchId, LIVE_ID, notification)
    }


    /** Opens [path] through the same link handling as a shared /m/ link. */
    private fun openLink(path: String?, requestCode: Int): PendingIntent {
        val open = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            if (path != null) data = Uri.parse(BuildConfig.PUBLIC_URL.trimEnd('/') + path)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(this, requestCode, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun post(tag: String?, id: Int, notification: Notification) {
        val manager = NotificationManagerCompat.from(this)
        if (manager.areNotificationsEnabled()) runCatching { manager.notify(tag, id, notification) }
    }

    private fun refreshWidget() {
        scope.launch { runCatching { MatchWidget.refresh(applicationContext) } }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** Also the default channel in the manifest, for pushes Firebase shows while the app is in the background. */
        const val CHANNEL = "match_updates"
        const val LIVE_CHANNEL = "live_scores"
        /** Live scores are told apart by their match ID tag; the ID itself is shared. */
        const val LIVE_ID = 1

        /**
         * Where tapping a push goes: tournament and team news open those, a reply to a looking-for post the
         * community page; everything else opens its match.
         * [data] reads the push's data, from the message here or from the extras of the intent Android starts
         * when a push it showed in the background is tapped.
         */
        fun linkFor(data: (String) -> String?): String? =
            data("tournamentId")?.let { "/t/$it" } ?: data("teamId")?.let { "/team/$it" } ?: data("postId")?.let { "/community/$it" } ?: data("matchId")?.let { "/m/$it" }
        /** Longer than an over or an innings break usually takes, so a match being scored keeps its notification. */
        const val LIVE_TIMEOUT_MS = 45 * 60 * 1000L

        /** Both channels, created when the app starts so a background push already has its own. */
        fun createChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.notifications_channel), NotificationManager.IMPORTANCE_DEFAULT))
            manager.createNotificationChannel(NotificationChannel(LIVE_CHANNEL, context.getString(R.string.live_scores_channel), NotificationManager.IMPORTANCE_LOW))
        }
    }
}
