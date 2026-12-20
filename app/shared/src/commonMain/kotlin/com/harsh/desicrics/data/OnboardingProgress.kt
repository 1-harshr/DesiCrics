package com.harsh.desicrics.data

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whose onboarding isn't finished yet, and the step they'd reached. Onboarding saves the profile partway
 * through, so without this an app swiped away after that point would open on Home and never show the rest
 * (#77). Kept in local settings, so it outlasts the app being closed, unlike the screen's saved state.
 */
class OnboardingProgress(private val settings: Settings) {

    private val uid = MutableStateFlow(settings.getStringOrNull(KEY_UID))

    /** The account whose onboarding was started and not finished, if any. */
    val unfinished: StateFlow<String?> = uid.asStateFlow()

    /** The step last shown, by name. */
    val step: String? get() = settings.getStringOrNull(KEY_STEP)

    /** Called when [account] has no profile yet; a different account's progress is dropped. */
    fun start(account: String) {
        if (uid.value == account) return
        settings.putString(KEY_UID, account)
        settings.remove(KEY_STEP)
        uid.value = account
    }

    fun saveStep(step: String) {
        if (uid.value != null) settings.putString(KEY_STEP, step)
    }

    fun finish() {
        settings.remove(KEY_UID)
        settings.remove(KEY_STEP)
        uid.value = null
    }

    private companion object {
        const val KEY_UID = "onboarding_uid"
        const val KEY_STEP = "onboarding_step"
    }
}
