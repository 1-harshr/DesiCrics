package com.harsh.desicrics.api

import com.harsh.desicrics.model.DirectoryKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommunityApiTest {

    @Test
    fun indianPhoneNumbers() {
        listOf("9876543210", "+919876543210", "+91 98765 43210", "919876543210", "09876543210").forEach {
            assertTrue(isIndianPhoneNumber(it), it)
        }
        listOf("12", "+9112", "987654321", "129876512345", "98765432101", "+9198765432101", "12abc34567890", "").forEach {
            assertFalse(isIndianPhoneNumber(it), it)
        }
    }

    @Test
    fun directoryContactNumberIsOptionalButMustBeTenDigits() {
        fun entry(phone: String) = DirectoryRequest(DirectoryKind.GROUND, "Oval Maidan", "Mumbai", phone)
        assertNull(entry("").validate())
        assertNull(entry("+919876543210").validate())
        assertEquals("Enter a 10-digit mobile number", entry("+9112").validate())
        assertEquals("Enter a 10-digit mobile number", entry("129876512345").validate())
    }
}
