package com.harsh.desicrics

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.messaging.RemoteMessage
import com.harsh.desicrics.data.SignedIn
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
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

    private var signedIn = true

    /** Firebase can't sign in here, so whether someone is signed in is the test's say. */
    @Before
    fun fakeSignIn() = loadKoinModules(module { single<SignedIn> { SignedIn { signedIn } } })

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
    fun nothingIsShownOnceSignedOut() {
        deliver(live("live", "Strikers 10/0 (1.0)"))
        // Signed out offline: the server still has the token for a while (#258).
        signedIn = false
        deliver(live("live", "Strikers 20/0 (2.0)"))
        deliver(live("live", "Kings 8/1 (1.0)").plus("matchId" to "m2"))
        assertEquals(listOf("Strikers 10/0 (1.0)"), manager.activeNotifications.map { it.notification.extras.getString(Notification.EXTRA_TEXT) })
        // An ended match's score still goes.
        deliver(live("live_ended", "Strikers 140/6 (20.0)"))
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test
    fun signingOutClearsTheTray() {
        deliver(live("live", "Strikers 10/0 (1.0)"))
        FcmPushTokens(ApplicationProvider.getApplicationContext()).clearShown()
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test
    fun theTokenThrownAwayLaterClearsWhatCameInMeanwhile() = runBlocking {
        val steps = mutableListOf<String>()
        // Back online and still signed out: the token goes, then what Android showed for the old account (#258).
        assertTrue(ForgetPushTokenWorker.forgetIfSignedOut(SignedIn { false }, { steps += "delete" }, { steps += "clear" }))
        assertEquals(listOf("delete", "clear"), steps)
        // Still offline: try again later, and leave the tray.
        steps.clear()
        assertEquals(false, ForgetPushTokenWorker.forgetIfSignedOut(SignedIn { false }, { error("No connection") }, { steps += "clear" }))
        assertTrue(steps.isEmpty())
        // Someone signed in since: the token and the tray are theirs.
        assertTrue(ForgetPushTokenWorker.forgetIfSignedOut(SignedIn { true }, { steps += "delete" }, { steps += "clear" }))
        assertTrue(steps.isEmpty())
    }

    @Test
    fun aPushTappedWhileSignedOutOpensNothing() {
        // It was for the account that left; kept, it would open for whoever signs in next (#259).
        assertNull(MainActivity.linkPath(backgroundTap("matchId" to "m1"), signedIn = false))
        assertNull(MainActivity.launchLink(backgroundTap("teamId" to "t1"), signedIn = false))
        // A shared link is anyone's, so it still waits for sign-in (#220).
        assertEquals("/m/m2", MainActivity.launchLink(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/m/m2")), signedIn = false))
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
