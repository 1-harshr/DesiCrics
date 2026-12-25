package com.harsh.desicrics.api

import kotlinx.serialization.Serializable

// Reporting and blocking.
//   POST   /reports        ReportRequest → 204
//   GET    /blocks         → List<PlayerSummary>, the people the caller blocked
//   PUT    /blocks/{uid}   → 204
//   DELETE /blocks/{uid}   → 204

/** What a report is about: a person, a team (its name or logo), a Looking-for post or a directory entry. */
@Serializable
enum class ReportTarget { PLAYER, TEAM, POST, DIRECTORY }

@Serializable
enum class ReportReason { ABUSE, SPAM, FAKE, PHOTO, OTHER }

@Serializable
data class ReportRequest(val target: ReportTarget, val targetId: String, val reason: ReportReason, val note: String = "") {
    fun validate(): String? = when {
        targetId.isBlank() || targetId.length > 128 -> "Say what you're reporting"
        note.length > MAX_NOTE -> "That note is too long"
        else -> null
    }

    companion object {
        const val MAX_NOTE = 1000
    }
}
