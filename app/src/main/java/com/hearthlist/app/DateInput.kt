package com.hearthlist.app

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shared strict parser for user-entered ISO calendar dates.
 * Rejects partial parses, non-padded values, and impossible calendar dates.
 */
object DateInput {
    fun parse(value: String): Date? {
        if (!value.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return null
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
        }
        val position = ParsePosition(0)
        val parsed = parser.parse(value, position) ?: return null
        return parsed.takeIf { position.index == value.length && position.errorIndex < 0 }
    }

    fun isValid(value: String): Boolean = parse(value) != null
}
