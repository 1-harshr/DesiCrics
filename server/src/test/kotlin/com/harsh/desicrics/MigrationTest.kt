package com.harsh.desicrics

import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.flywaydb.core.Flyway

class MigrationTest {

    @Test
    fun existingUsersAndTeamsGetUniquePublicCodes() {
        val db = freshDatabase()
        fun flyway(target: String) = Flyway.configure().dataSource(db.url, db.user, db.password).target(target).load()
        flyway("17").migrate()
        DriverManager.getConnection(db.url, db.user, db.password).use { connection ->
            connection.createStatement().use { statement ->
                for (i in 1..50) {
                    statement.execute("INSERT INTO users (uid, name, phone, city, role, batting_style, bowling_style, created_at) VALUES ('u$i', 'User $i', '', '', 'BATTER', 'RIGHT_HAND', 'NONE', 0)")
                    statement.execute("INSERT INTO teams (id, name, city, join_code, created_by, created_at) VALUES ('t$i', 'Team $i', '', 'J$i', 'u$i', 0)")
                }
            }
            // Only as far as the codes: these memberless teams would be cleared by V25.
            flyway("18").migrate()
            for (table in listOf("users", "teams")) {
                val codes = connection.createStatement().use { statement ->
                    statement.executeQuery("SELECT code FROM $table").use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }
                }
                assertEquals(50, codes.toSet().size, "$table codes are unique")
                assertTrue(codes.all { it.length == 8 && it.all(Char::isDigit) }, "$table codes are 8 digits")
            }
        }
    }

    @Test
    fun emptyTeamsThatNothingNamesAreRemoved() {
        val db = freshDatabase()
        fun flyway(target: String) = Flyway.configure().dataSource(db.url, db.user, db.password).target(target).load()
        flyway("24").migrate()
        DriverManager.getConnection(db.url, db.user, db.password).use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("INSERT INTO users (uid, name, phone, city, role, batting_style, bowling_style, created_at, code) VALUES ('u1', 'Asha', '', '', 'BATTER', 'RIGHT_HAND', 'NONE', 0, '10000001')")
                statement.execute("INSERT INTO players (id, user_uid, name, phone, created_by, created_at) VALUES ('u1', 'u1', 'Asha', '', 'u1', 0)")
                for ((i, id) in listOf("empty", "kept", "posted").withIndex()) {
                    statement.execute("INSERT INTO teams (id, name, city, join_code, created_by, created_at, code) VALUES ('$id', '$id', '', 'J$i', 'u1', 0, '2000000$i')")
                }
                statement.execute("INSERT INTO team_members (team_id, player_id, role, joined_at) VALUES ('kept', 'u1', 'ADMIN', 0)")
                statement.execute("INSERT INTO looking_for_posts (id, author_uid, kind, city, for_date, note, team_id, created_at) VALUES ('lf', 'u1', 'PLAYER', '', 0, '', 'posted', 0)")
                statement.execute("INSERT INTO follows (uid, target_type, target_id, created_at) VALUES ('u1', 'TEAM', 'empty', 0)")
            }
            flyway("latest").migrate()
            fun ids(sql: String) = connection.createStatement().use { statement ->
                statement.executeQuery(sql).use { rows -> buildSet { while (rows.next()) add(rows.getString(1)) } }
            }
            // Members or a post keep a team; the empty one goes, and so does its follow.
            assertEquals(setOf("kept", "posted"), ids("SELECT id FROM teams"))
            assertEquals(emptySet(), ids("SELECT target_id FROM follows"))
        }
    }
}
