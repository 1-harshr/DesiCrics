package com.harsh.desicrics

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.NotificationPrompt
import com.russhwolf.settings.SharedPreferencesSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The app asks to show notifications at most once after onboarding, and knows when Android won't ask again (#183). */
@RunWith(AndroidJUnit4::class)
class NotificationPromptTest {

    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("notification_prompt_test", Context.MODE_PRIVATE)
    private fun prompt() = NotificationPrompt(SharedPreferencesSettings(prefs))

    @Before
    fun clear() {
        prefs.edit().clear().commit()
    }

    @Test
    fun followingAsksOnceEvenAfterARestart() {
        assertTrue(prompt().askAfterFollowing(showRationale = false))
        assertFalse(prompt().askAfterFollowing(showRationale = true))
        assertFalse(prompt().askAfterFollowing(showRationale = false))
    }

    @Test
    fun followingAfterNotNowInOnboardingStillAsksOnce() {
        // "Not now" never showed the system dialog, so nothing is blocked.
        assertFalse(prompt().isBlocked(showRationale = false))
        assertTrue(prompt().askAfterFollowing(showRationale = false))
    }

    @Test
    fun oneDenialIsNotBlocked() {
        prompt().asking()
        // After one "Don't allow" Android offers to explain before asking again.
        assertFalse(prompt().isBlocked(showRationale = true))
        assertTrue(prompt().askAfterFollowing(showRationale = true))
    }

    @Test
    fun twoDenialsAreBlockedAndFollowingDoesNotAsk() {
        prompt().asking()
        // After the second, Android stops offering to explain and won't show the dialog.
        assertTrue(prompt().isBlocked(showRationale = false))
        assertFalse(prompt().askAfterFollowing(showRationale = false))
    }

    @Test
    fun aReturningUserOnANewPhoneIsAskedOnceAtSignIn() {
        // Onboarding was skipped, so nothing has asked on this phone (#251).
        assertTrue(prompt().askAtSignIn)
        prompt().asking()
        assertFalse(prompt().askAtSignIn)
    }

    @Test
    fun notNowInOnboardingStandsAtSignIn() {
        prompt().offered()
        assertFalse(prompt().askAtSignIn)
    }

    @Test
    fun followingWhileBlockedSaysSoOnce() {
        assertTrue(prompt().hintAfterFollowing())
        assertFalse(prompt().hintAfterFollowing())
    }
}
