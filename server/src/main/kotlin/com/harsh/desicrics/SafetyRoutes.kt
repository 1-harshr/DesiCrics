package com.harsh.desicrics

import com.harsh.desicrics.api.ReportRequest
import com.harsh.desicrics.service.SafetyService
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route

fun Route.safetyRoutes(safety: SafetyService) {
    post("/reports") {
        safety.report(call.user, call.receive<ReportRequest>())
        call.respond(HttpStatusCode.NoContent)
    }
    route("/blocks") {
        get { call.respond(safety.blocked(call.user)) }
        put("/{uid}") {
            safety.block(call.user, call.parameters["uid"].orEmpty())
            call.respond(HttpStatusCode.NoContent)
        }
        delete("/{uid}") {
            safety.unblock(call.user, call.parameters["uid"].orEmpty())
            call.respond(HttpStatusCode.NoContent)
        }
    }
}
