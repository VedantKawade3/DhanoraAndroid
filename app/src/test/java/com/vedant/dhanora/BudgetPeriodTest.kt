package com.vedant.dhanora

import org.junit.Assert.assertEquals
import org.junit.Test

class BudgetPeriodTest {
    @Test
    fun showsLastIncludedDayAcrossYearBoundary() {
        assertEquals("2026-12-25 – 2026-12-31", budgetPeriod("2026-12-25", "2027-01-01"))
    }

    @Test
    fun showsLeapDayAndHandlesMissingEndDate() {
        assertEquals("2024-02-23 – 2024-02-29", budgetPeriod("2024-02-23", "2024-03-01"))
        assertEquals("2026-12-07", budgetPeriod("2026-12-07", ""))
    }
}
