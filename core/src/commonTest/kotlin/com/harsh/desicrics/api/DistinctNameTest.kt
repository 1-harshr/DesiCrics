package com.harsh.desicrics.api

import kotlin.test.Test
import kotlin.test.assertEquals

/** A second player of a name in one team is numbered, so the two can be told apart (#238). */
class DistinctNameTest {

    @Test
    fun aNewNameStaysAsItIs() = assertEquals("Rahul", distinctName("Rahul", listOf("Asha", "Rahul (2)")))

    @Test
    fun aRepeatedNameGetsTheFirstFreeNumber() {
        assertEquals("Rahul (2)", distinctName("Rahul", listOf(" rahul ")))
        assertEquals("Rahul (3)", distinctName("Rahul", listOf("Rahul", "Rahul (2)")))
    }

    @Test
    fun theNumberFitsWithinAMatchsNameLimit() {
        val long = "R".repeat(CreateMatchRequest.MAX_NAME)
        assertEquals("R".repeat(CreateMatchRequest.MAX_NAME - 4) + " (2)", distinctName(long, listOf(long)))
    }
}
