package com.harsh.desicrics

import com.harsh.desicrics.db.DatabaseFactory
import com.harsh.desicrics.db.NoSqlLogger
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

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
}
