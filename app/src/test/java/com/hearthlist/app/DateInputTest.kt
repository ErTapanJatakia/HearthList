package com.hearthlist.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DateInputTest {
    @Test fun acceptsValidIsoDates() {
        assertTrue(DateInput.isValid("2024-02-29"))
        assertTrue(DateInput.isValid("2026-12-09"))
    }

    @Test fun rejectsImpossibleCalendarDates() {
        assertFalse(DateInput.isValid("2025-02-29"))
        assertFalse(DateInput.isValid("2026-04-31"))
        assertFalse(DateInput.isValid("2026-13-01"))
    }

    @Test fun rejectsPartialAndNonPaddedDates() {
        assertFalse(DateInput.isValid("2026-1-09"))
        assertFalse(DateInput.isValid("2026-12-09extra"))
        assertFalse(DateInput.isValid(" 2026-12-09"))
        assertFalse(DateInput.isValid(""))
    }

    @Test fun parseReturnsOnlyFullyValidatedDates() {
        assertNotNull(DateInput.parse("2024-02-29"))
        assertNull(DateInput.parse("2024-02-30"))
        assertNull(DateInput.parse("2024-02-29T10:00"))
    }
}
