package com.harsh.desicrics

import com.harsh.desicrics.model.PlayerPage
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.PublicTeamPage
import com.harsh.desicrics.model.SearchResults
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.model.TodayFeed
import com.harsh.desicrics.service.ApiException
import com.harsh.desicrics.service.SocialService
import com.harsh.desicrics.service.StatsService
import com.harsh.desicrics.service.TeamService
import com.harsh.desicrics.service.TournamentService
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route

/**
 * Read-only browsing for the web app (docs/web.md), with no sign-in: matches, tournaments, search, teams and
 * players. Account IDs and the public team and player codes are left out, as are join codes and requests; a
 * join code someone already has can be looked up for its team's name.
 */
fun Route.publicBrowseRoutes(social: SocialService, teams: TeamService, tournaments: TournamentService, stats: StatsService) {
    route("/public") {
        get("/feed") { call.respond(social.publicFeed(call.request.queryParameters["city"].orEmpty()).forPublic()) }
        get("/matches") {
            val q = call.request.queryParameters
            call.respond(social.publicPage(q["status"], q["before"], q["id"], q["city"].orEmpty()).map { it.forPublic() })
        }
        get("/tournaments") { call.respond(tournaments.browse(call.request.queryParameters["city"].orEmpty())) }
        get("/search") {
            val query = call.request.queryParameters["q"].orEmpty()
            call.respond(social.search(query).forPublic().copy(tournaments = tournaments.search(query)))
        }
        get("/teams/{id}") { call.respond(teams.publicPage(call.parameters["id"].orEmpty()).forPublic()) }
        // The team an invite link is for, so the app can name it on the sign-in screen (#254).
        get("/join/{code}") { call.respond(teams.forJoinCode(call.parameters["code"].orEmpty())) }
        get("/players/{id}") { call.respond(social.publicPlayerPage(call.parameters["id"].orEmpty()).forPublic()) }
        get("/players/{id}/stats") {
            val query = call.request.queryParameters
            call.respond(stats.career(call.parameters["id"].orEmpty(), query.season(), query.format(), query.zone()))
        }
    }

    // Link previews for the web app's /teams/{id} and /players/{id} pages. Those paths are the app's signed-in
    // API, so the proxy sends preview fetchers (WhatsApp and the like) here instead (docs/deploy.md).
    get("/preview/teams/{id}") {
        val team = try {
            teams.publicPage(call.parameters["id"].orEmpty())
        } catch (e: ApiException) {
            call.respondText(page("Team not found", "<h1>Team not found</h1>"), ContentType.Text.Html, HttpStatusCode.NotFound)
            return@get
        }
        call.respondText(teamPreviewPage(team), ContentType.Text.Html)
    }
    get("/preview/players/{id}") {
        val player = try {
            social.publicPlayerPage(call.parameters["id"].orEmpty())
        } catch (e: ApiException) {
            call.respondText(page("Player not found", "<h1>Player not found</h1>"), ContentType.Text.Html, HttpStatusCode.NotFound)
            return@get
        }
        call.respondText(playerPreviewPage(player), ContentType.Text.Html)
    }
}

/** A team's name in the title and Open Graph tags, with its city, squad size and record as the description. */
internal fun teamPreviewPage(page: PublicTeamPage): String {
    val team = page.team
    val record = page.record.takeIf { it.played > 0 }?.let { "Played ${it.played} · Won ${it.won}" }
    val description = listOfNotNull(team.city.takeIf { it.isNotBlank() }, team.members.size.let { if (it == 1) "1 player" else "$it players" }, record).joinToString(" · ")
    val body = "<h1>${team.name.escapeHtml()}</h1><p class=\"muted\">${description.escapeHtml()}</p><p class=\"muted\">On DesiCrics</p>"
    return page(team.name, body, description = description)
}

/** A player's name in the title and Open Graph tags, with their city and teams as the description. */
internal fun playerPreviewPage(page: PlayerPage): String {
    val player = page.player
    val teams = page.teams.map { it.name }.takeIf { it.isNotEmpty() }?.joinToString(", ")
    val description = listOfNotNull(player.city.takeIf { it.isNotBlank() }, teams).joinToString(" · ")
    val body = "<h1>${player.name.escapeHtml()}</h1><p class=\"muted\">${description.escapeHtml()}</p><p class=\"muted\">On DesiCrics</p>"
    return page(player.name, body, description = description)
}

private fun TodayFeed.forPublic() = TodayFeed(
    live = live.map { it.forPublic() },
    upcoming = upcoming.map { it.forPublic() },
    recent = recent.map { it.forPublic() },
)

private fun PlayerSummary.forPublic() = copy(code = null)

private fun TeamSummary.forPublic() = copy(code = "")

private fun SearchResults.forPublic() = SearchResults(
    teams = teams.map { it.forPublic() },
    players = players.map { it.forPublic() },
    matches = matches.map { it.forPublic() },
)

private fun PlayerPage.forPublic() = copy(player = player.forPublic(), teams = teams.map { it.forPublic() }, matches = matches.map { it.forPublic() })

private fun PublicTeamPage.forPublic() = copy(
    team = team.copy(members = team.members.map { it.copy(player = it.player.forPublic()) }),
    matches = matches.map { it.forPublic() },
)
