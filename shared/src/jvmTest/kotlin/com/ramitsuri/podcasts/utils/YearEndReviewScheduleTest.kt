package com.ramitsuri.podcasts.utils

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class YearEndReviewScheduleTest {
    private val newYorkTimeZone = TimeZone.of("America/New_York")

    @Test
    fun `returns null on November 30 at 23_59_59 local`() {
        val now = LocalDateTime.parse("2026-11-30T23:59:59").toInstant(newYorkTimeZone)

        assertNull(activeReviewYear(now, newYorkTimeZone))
    }

    @Test
    fun `returns current year on December 1 at 00_00_00 local`() {
        val now = LocalDateTime.parse("2026-12-01T00:00:00").toInstant(newYorkTimeZone)

        assertEquals(2026, activeReviewYear(now, newYorkTimeZone))
    }

    @Test
    fun `returns current year on December 31 at 23_59_59 local`() {
        val now = LocalDateTime.parse("2026-12-31T23:59:59").toInstant(newYorkTimeZone)

        assertEquals(2026, activeReviewYear(now, newYorkTimeZone))
    }

    @Test
    fun `returns previous year on January 1 at 00_00_00 local`() {
        val now = LocalDateTime.parse("2027-01-01T00:00:00").toInstant(newYorkTimeZone)

        assertEquals(2026, activeReviewYear(now, newYorkTimeZone))
    }

    @Test
    fun `returns previous year on January 10 at 23_59_59 local`() {
        val now = LocalDateTime.parse("2027-01-10T23:59:59").toInstant(newYorkTimeZone)

        assertEquals(2026, activeReviewYear(now, newYorkTimeZone))
    }

    @Test
    fun `returns null on January 11 at 00_00_00 local`() {
        val now = LocalDateTime.parse("2027-01-11T00:00:00").toInstant(newYorkTimeZone)

        assertNull(activeReviewYear(now, newYorkTimeZone))
    }

    @Test
    fun `evaluates schedule in local timezone rather than UTC`() {
        val beforeLocalDecStartUtc = Instant.parse("2026-12-01T04:59:59Z")
        val atLocalDecStartUtc = Instant.parse("2026-12-01T05:00:00Z")
        val beforeLocalJanEndUtc = Instant.parse("2027-01-11T04:59:59Z")
        val atLocalJanEndUtc = Instant.parse("2027-01-11T05:00:00Z")

        assertEquals(2026, activeReviewYear(beforeLocalDecStartUtc, TimeZone.UTC))
        assertNull(activeReviewYear(beforeLocalDecStartUtc, newYorkTimeZone))
        assertEquals(2026, activeReviewYear(atLocalDecStartUtc, newYorkTimeZone))

        assertEquals(2026, activeReviewYear(beforeLocalJanEndUtc, newYorkTimeZone))
        assertNull(activeReviewYear(beforeLocalJanEndUtc, TimeZone.UTC))
        assertNull(activeReviewYear(atLocalJanEndUtc, newYorkTimeZone))
    }
}
