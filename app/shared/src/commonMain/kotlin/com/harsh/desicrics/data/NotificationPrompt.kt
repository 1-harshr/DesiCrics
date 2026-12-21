package com.harsh.desicrics.data

import com.russhwolf.settings.Settings

/**
 * When the app may ask to show notifications, kept on the phone (#183). Onboarding asks once, and "Not now"
 * stands: the app never asks on its own at launch. It asks again at most once more, when they follow a team
 * or player, since that's when notifications start to matter. Once the system has stopped showing its
 * dialog, asking does nothing, so the app sends them to settings instead.
 */
class NotificationPrompt(private val settings: Settings) {

    /** The system dialog has been shown at least once on this phone. */
    val asked: Boolean get() = settings.getBoolean(ASKED, false)

    /** The one ask after following has been used. */
    val askedAfterFollowing: Boolean get() = settings.getBoolean(ASKED_AFTER_FOLLOWING, false)

    /**
     * The system won't show its dialog again: it was shown before and the platform no longer offers to
     * explain why ([showRationale] false), which Android does after a second "Don't allow".
     */
    fun isBlocked(showRationale: Boolean): Boolean = asked && !showRationale

    /** About to show the system dialog. */
    fun asking() = settings.putBoolean(ASKED, true)

    /**
     * They just followed someone: whether to ask now. True once at most, and never when the system would
     * refuse to show its dialog. Saying yes uses up the ask, so a rotation or restart doesn't ask again.
     */
    fun askAfterFollowing(showRationale: Boolean): Boolean {
        if (askedAfterFollowing || isBlocked(showRationale)) return false
        settings.putBoolean(ASKED_AFTER_FOLLOWING, true)
        asking()
        return true
    }

    private companion object {
        const val ASKED = "notifications_asked"
        const val ASKED_AFTER_FOLLOWING = "notifications_asked_after_following"
    }
}
