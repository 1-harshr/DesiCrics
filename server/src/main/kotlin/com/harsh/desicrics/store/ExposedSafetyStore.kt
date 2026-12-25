package com.harsh.desicrics.store

import com.harsh.desicrics.api.ReportRequest
import com.harsh.desicrics.db.BlocksTable
import com.harsh.desicrics.db.ReportsTable
import com.harsh.desicrics.db.query
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll

class ExposedSafetyStore(private val db: Database) : SafetyStore {
    override suspend fun report(id: String, uid: String, request: ReportRequest, at: Long) {
        db.query {
            ReportsTable.insert {
                it[this.id] = id
                it[reporterUid] = uid
                it[target] = request.target
                it[targetId] = request.targetId
                it[reason] = request.reason
                it[note] = request.note.trim()
                it[createdAt] = at
            }
        }
    }

    override suspend fun block(uid: String, blockedUid: String, at: Long) {
        try {
            db.query {
                BlocksTable.insert {
                    it[this.uid] = uid
                    it[this.blockedUid] = blockedUid
                    it[createdAt] = at
                }
            }
        } catch (e: Exception) {
            // Already blocked is what we wanted.
            if (!e.isUniqueViolation()) throw e
        }
    }

    override suspend fun unblock(uid: String, blockedUid: String) {
        db.query { BlocksTable.deleteWhere { (BlocksTable.uid eq uid) and (BlocksTable.blockedUid eq blockedUid) } }
    }

    override suspend fun blockedBy(uid: String): List<String> = db.query {
        BlocksTable.select(BlocksTable.blockedUid).where { BlocksTable.uid eq uid }
            .orderBy(BlocksTable.createdAt, SortOrder.DESC).map { it[BlocksTable.blockedUid] }
    }

    override suspend fun hiddenFrom(uid: String): Set<String> = db.query {
        BlocksTable.selectAll().where { (BlocksTable.uid eq uid) or (BlocksTable.blockedUid eq uid) }
            .map { if (it[BlocksTable.uid] == uid) it[BlocksTable.blockedUid] else it[BlocksTable.uid] }.toSet()
    }
}
