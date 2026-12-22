package com.harsh.desicrics

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.messaging.RemoteMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * The silent live-score messages the server's Notifier sends, delivered to the real PushService, checked
 * against what Android ends up showing.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class PushServiceTest {

    /** Each test gets a new Application, which starts Koin again; the global one has to go first. */
    @After
    fun tearDown() = stopKoin()

    private val manager get() = ApplicationProvider.getApplicationContext<android.content.Context>().getSystemService(NotificationManager::class.java)

    private fun deliver(data: Map<String, String>) {
        val service = Robolectric.buildService(PushService::class.java).create().get()
        service.onMessageReceived(RemoteMessage.Builder("test@fcm.googleapis.com").setData(data).build())
    }

    private fun live(type: String, score: String) =
        mapOf("type" to type, "matchId" to "m1", "title" to "Strikers vs Royals", "score" to score)

    @Test
    fun liveScoresUpdateOneQuietNotificationAndGoWhenTheMatchEnds() {
        deliver(live("live", "Strikers 36/0 (1.0)"))
        var shown = manager.activeNotifications.filter { it.tag == "m1" }
        assertEquals(1, shown.size)
        val first = shown.single().notification
        assertEquals("live_scores", first.channelId)
        assertEquals("Strikers 36/0 (1.0)", first.extras.getString(Notification.EXTRA_TEXT))
        // It can be swiped away, and a match nobody scores any more stops showing it (#221).
        assertTrue(first.flags and Notification.FLAG_ONGOING_EVENT == 0)
        assertEquals(PushService.LIVE_TIMEOUT_MS, first.timeoutAfter)
        assertTrue(PushService.LIVE_TIMEOUT_MS <= 60 * 60 * 1000L)
        // The quiet channel: no sound or pop-up for every over.
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel("live_scores").importance)

        // The next over replaces it rather than adding another.
        deliver(live("live", "Strikers 52/1 (2.0)"))
        shown = manager.activeNotifications.filter { it.tag == "m1" }
        assertEquals(1, shown.size)
        assertEquals("Strikers 52/1 (2.0)", shown.single().notification.extras.getString(Notification.EXTRA_TEXT))

        deliver(live("live_ended", "Strikers 140/6 (20.0) · Royals 120/9 (20.0)"))
        assertTrue(manager.activeNotifications.none { it.tag == "m1" })
    }

    @Test
    fun eachMatchHasItsOwnLiveNotification() {
        deliver(live("live", "Strikers 10/0 (1.0)"))
        deliver(live("live", "Kings 8/1 (1.0)").plus("matchId" to "m2"))
        assertEquals(setOf("m1", "m2"), manager.activeNotifications.mapNotNull { it.tag }.toSet())
    }

    /** What Android starts when a push it showed in the background is tapped: the launcher, with the data as extras. */
    private fun backgroundTap(vararg data: Pair<String, String>) = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
        putExtra("google.message_id", "0:1")
        data.forEach { (key, value) -> putExtra(key, value) }
    }

    @Test
    fun tappingAPushShownInTheBackgroundOpensWhatItIsAbout() {
        assertEquals("/m/m1", MainActivity.linkPath(backgroundTap("matchId" to "m1")))
        assertEquals("/team/t1", MainActivity.linkPath(backgroundTap("teamId" to "t1")))
        assertEquals("/t/tour1", MainActivity.linkPath(backgroundTap("tournamentId" to "tour1")))
        assertEquals("/community/post1", MainActivity.linkPath(backgroundTap("postId" to "post1")))
    }

    @Test
    fun reopeningFromRecentsDoesNotOpenThePushAgain() {
        // A fresh start from the tap opens it; Recents replaying that same intent later doesn't (#257).
        assertEquals("/m/m1", MainActivity.launchLink(backgroundTap("matchId" to "m1")))
        assertNull(MainActivity.launchLink(backgroundTap("matchId" to "m1").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
        val shared = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/join/AB3XY9"))
        assertNull(MainActivity.launchLink(shared.addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
    }

    @Test
    fun openingTheAppFromItsIconOpensNoLink() {
        assertNull(MainActivity.linkPath(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)))
    }

    @Test
    fun aSharedLinkStillOpensItsPath() {
        assertEquals("/m/m2", MainActivity.linkPath(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/m/m2"))))
    }

    @Test
    fun theDefaultChannelExistsBeforeAnyPush() {
        // Created when the app starts, so a push Firebase shows in the background has a proper channel.
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, manager.getNotificationChannel("match_updates").importance)
    }
}
