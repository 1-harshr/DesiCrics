package com.harsh.desicrics.ui.text

import com.harsh.desicrics.designsystem.component.groupMobileDigits

private const val MOBILE_DIGITS = 10

/**
 * A stored mobile number the way it's read out: "+91 98765 43210", whether it was saved with the country
 * code ("+919876543210") or without ("9876543210"). Anything else, like a number from another country,
 * shows as it was saved. [prefix] is the home country code, "+91".
 */
fun displayPhone(phone: String, prefix: String): String {
    val trimmed = phone.trim()
    val local = when {
        trimmed.startsWith(prefix) -> trimmed.removePrefix(prefix)
        trimmed.startsWith("+") -> return trimmed
        else -> trimmed
    }.filter { it.isDigit() }
    return if (local.length == MOBILE_DIGITS) "$prefix ${groupMobileDigits(local)}" else trimmed
}
