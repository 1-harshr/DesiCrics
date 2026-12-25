package com.harsh.desicrics.data

import com.harsh.desicrics.api.ReportReason
import com.harsh.desicrics.api.ReportRequest
import com.harsh.desicrics.api.ReportTarget
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.PlayerSummary

/** Reporting and blocking, and the pages that say how DesiCrics treats people and their data. */
class SafetyRepository(private val api: DesiCricsApi, private val config: ApiConfig) {
    suspend fun report(target: ReportTarget, targetId: String, reason: ReportReason, note: String) =
        api.report(ReportRequest(target, targetId, reason, note.trim()))

    suspend fun setBlocked(profileId: String, blocked: Boolean) = api.setBlocked(profileId, blocked)

    suspend fun blocked(): List<PlayerSummary> = api.blocked()

    val privacyLink: String get() = "${config.publicUrl.trimEnd('/')}/privacy"
    val termsLink: String get() = "${config.publicUrl.trimEnd('/')}/terms"
}
