package com.harsh.desicrics.data

import com.harsh.desicrics.model.TeamSummary
import com.russhwolf.settings.Settings
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The user's own teams as last loaded, kept on the phone so Teams still lists them with no connection, as
 * Home does its matches (#242). Saved for one user at a time and cleared on sign-out.
 */
class TeamsCache(private val settings: Settings) {

    /** The saved teams, if they belong to [uid]. */
    fun get(uid: String): List<TeamSummary>? = settings.getStringOrNull(KEY)
        ?.takeIf { settings.getStringOrNull(UID_KEY) == uid }
        ?.let { saved -> runCatching { json.decodeFromString(serializer, saved) }.getOrNull() }

    fun put(uid: String, teams: List<TeamSummary>) {
        settings.putString(UID_KEY, uid)
        settings.putString(KEY, json.encodeToString(serializer, teams))
    }

    fun clear() {
        settings.remove(KEY)
        settings.remove(UID_KEY)
    }

    private companion object {
        const val KEY = "my_teams_cache"
        const val UID_KEY = "my_teams_cache_uid"
        val serializer = ListSerializer(TeamSummary.serializer())
        // Teams saved by an older version still read after fields are added or removed.
        val json = Json { ignoreUnknownKeys = true }
    }
}
