package com.ramitsuri.podcasts.utils

import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal fun activeReviewYear(
    now: Instant,
    timeZone: TimeZone,
): Int? {
    val date = now.toLocalDateTime(timeZone).date
    return when (date.month) {
        Month.DECEMBER -> date.year
        Month.JANUARY if date.day <= YEAR_END_REVIEW_END_DAY_IN_JANUARY -> date.year - 1
        else -> null
    }
}

private const val YEAR_END_REVIEW_END_DAY_IN_JANUARY = 10
