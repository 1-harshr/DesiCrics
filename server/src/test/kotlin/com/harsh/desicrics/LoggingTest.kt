package com.harsh.desicrics

import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.harsh.desicrics.db.DatabaseFactory
import com.harsh.desicrics.db.NoSqlLogger
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import ch.qos.logback.classic.Logger as LogbackLogger

/** Logs must not carry people's names, numbers, emails or push tokens (#250). */
class LoggingTest {

    @Test
    fun `the shipped log config logs at INFO, not DEBUG or TRACE`() {
        val root = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)
        assertTrue(root.isInfoEnabled)
        assertFalse(root.isDebugEnabled)
    }

    @Test
    fun `Exposed doesn't log SQL statements`() {
        assertFalse(LoggerFactory.getLogger("Exposed").isDebugEnabled)
        assertSame(NoSqlLogger, DatabaseFactory.exposedConfig().sqlLogger)
    }

    @Test
    fun `request logs leave out the query string`() {
        val root = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as LogbackLogger
        val seen = ListAppender<ILoggingEvent>().apply { start() }
        root.addAppender(seen)
        try {
            apiTest { client ->
                client.setUpProfile("asha")
                client.get("/players/search?q=Kabir%20Mehta") { bearerAuth("test-asha") }
            }
        } finally {
            root.detachAppender(seen)
        }
        val messages = synchronized(seen) { seen.list.map { it.formattedMessage } }
        assertTrue(messages.any { "/players/search" in it }, "The request is logged")
        assertTrue(messages.none { "Kabir" in it }, "Without what was searched for")
    }
}
