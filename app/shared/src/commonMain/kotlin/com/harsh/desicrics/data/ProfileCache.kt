package com.harsh.desicrics.data

import com.harsh.desicrics.model.UserProfile
import com.russhwolf.settings.Settings
import kotlinx.serialization.json.Json

/**
 * The signed-in user's profile as last loaded, kept on the phone so the app opens straight away, and still
 * opens with no connection, while the server copy loads behind it (#78). Cleared on sign-out.
 */
class ProfileCache(private val settings: Settings) {

    /** The saved profile, if it belongs to [uid]. */
    fun get(uid: String): UserProfile? = settings.getStringOrNull(KEY)
        ?.let { saved -> runCatching { json.decodeFromString(UserProfile.serializer(), saved) }.getOrNull() }
        ?.takeIf { it.uid == uid }

    fun put(profile: UserProfile) = settings.putString(KEY, json.encodeToString(UserProfile.serializer(), profile))

    fun clear() = settings.remove(KEY)

    private companion object {
        const val KEY = "profile_cache"
        // A profile saved by an older version still reads after fields are added or removed.
        val json = Json { ignoreUnknownKeys = true }
    }
}
