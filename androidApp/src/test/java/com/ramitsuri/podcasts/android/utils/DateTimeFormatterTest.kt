package com.ramitsuri.podcasts.android.utils

import kotlin.test.Test
import kotlin.test.assertEquals

class DateTimeFormatterTest {
    private val templates =
        DurationTemplates(
            minFormat = { minutes -> "$minutes min" },
            hourFormat = { hours -> "$hours hr" },
            hourAndMinFormat = { hours, minutes -> "$hours hr $minutes min" },
        )

    @Test
    fun `formatMinutes formats zero, negative, under-hour, exact-hour, and hour-and-minute durations`() {
        assertEquals("0 min", formatMinutes(minutes = 0L, suffix = "", templates = templates))
        assertEquals("0 min", formatMinutes(minutes = -5L, suffix = "", templates = templates))
        assertEquals("45 min", formatMinutes(minutes = 45L, suffix = "", templates = templates))
        assertEquals("1 hr", formatMinutes(minutes = 60L, suffix = "", templates = templates))
        assertEquals("1 hr 5 min", formatMinutes(minutes = 65L, suffix = "", templates = templates))
        assertEquals("2 hr left", formatMinutes(minutes = 120L, suffix = " left", templates = templates))
        assertEquals("2 hr 15 min left", formatMinutes(minutes = 135L, suffix = " left", templates = templates))
    }
}
