package com.harsh.desicrics.data

import com.harsh.desicrics.model.TodayFeed
import com.russhwolf.settings.Settings
import kotlinx.serialization.json.Json

/**
 * The Home feed as last loaded, kept on the phone so Home still shows the user's matches and fixtures when the
 * app starts with no connection (#205). Saved for one user at a time and cleared on sign-out.
 */
class HomeFeedCache(private val settings: Settings) {

    /** The saved feed, if it belongs to [uid]. */
    fun get(uid: String): TodayFeed? = settings.getStringOrNull(KEY)
        ?.takeIf { settings.getStringOrNull(UID_KEY) == uid }
        ?.let { saved -> runCatching { json.decodeFromString(TodayFeed.serializer(), saved) }.getOrNull() }

    /** Keeps the user's own matches, the part of the feed Home shows. */
    fun put(uid: String, feed: TodayFeed) {
        val own = TodayFeed(mine = feed.mine, myRecent = feed.myRecent, unreadNotifications = feed.unreadNotifications)
        settings.putString(UID_KEY, uid)
        settings.putString(KEY, json.encodeToString(TodayFeed.serializer(), own))
    }

    fun clear() {
        settings.remove(KEY)
        settings.remove(UID_KEY)
    }

    private companion object {
        const val KEY = "home_feed_cache"
        const val UID_KEY = "home_feed_cache_uid"
        // A feed saved by an older version still reads after fields are added or removed.
        val json = Json { ignoreUnknownKeys = true }
    }
}
