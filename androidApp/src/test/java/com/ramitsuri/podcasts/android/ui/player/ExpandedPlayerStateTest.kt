package com.ramitsuri.podcasts.android.ui.player

import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.components.fromIndexToIntSpeed
import com.ramitsuri.podcasts.android.ui.components.fromIndexToSleepMinutes
import com.ramitsuri.podcasts.android.ui.components.fromIntSpeedToIndex
import com.ramitsuri.podcasts.android.ui.components.fromSleepMinutesToIndex
import com.ramitsuri.podcasts.android.ui.components.intSpeedToSpeedForDisplay
import com.ramitsuri.podcasts.android.utils.formatHoursMinutesSeconds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ExpandedPlayerStateTest {
    @Test
    fun `formatShowAndPublishDate joins non-blank show and publish date cleanly`() {
        assertEquals(
            "Decoder with Nilay Patel · 5 days ago",
            formatShowAndPublishDate("Decoder with Nilay Patel", "5 days ago"),
        )
        assertEquals(
            "Decoder with Nilay Patel",
            formatShowAndPublishDate("  Decoder with Nilay Patel  ", null),
        )
        assertEquals(
            "Decoder with Nilay Patel",
            formatShowAndPublishDate("Decoder with Nilay Patel", "   "),
        )
        assertEquals(
            "5 days ago",
            formatShowAndPublishDate("", "5 days ago"),
        )
        assertEquals("", formatShowAndPublishDate(" ", null))
    }

    @Test
    fun `formatPlaybackSpeed formats tenths to Xx string`() {
        assertEquals("0.5x", intSpeedToSpeedForDisplay(5, showX = true))
        assertEquals("0.8x", intSpeedToSpeedForDisplay(8, showX = true))
        assertEquals("1.0x", intSpeedToSpeedForDisplay(10, showX = true))
        assertEquals("1.5x", intSpeedToSpeedForDisplay(15, showX = true))
        assertEquals("2.0x", intSpeedToSpeedForDisplay(20, showX = true))
        assertEquals("3.0x", intSpeedToSpeedForDisplay(30, showX = true))
    }

    @Test
    fun `formatHoursMinutesSeconds formats sub-hour and multi-hour durations without 24h wrap`() {
        assertEquals("00:00", 0.seconds.formatHoursMinutesSeconds())
        assertEquals("05:09", (5.minutes + 9.seconds).formatHoursMinutesSeconds())
        assertEquals("59:59", (59.minutes + 59.seconds).formatHoursMinutesSeconds())
        assertEquals("01:02:03", (1.hours + 2.minutes + 3.seconds).formatHoursMinutesSeconds())
        assertEquals("25:02:03", (25.hours + 2.minutes + 3.seconds).formatHoursMinutesSeconds())
    }

    @Test
    fun `resolvePlayerShareOptions gates notification journal option on privilege and share info`() {
        assertEquals(
            emptyList(),
            resolvePlayerShareOptions(hasShareInfo = false, allowSharingToNotificationJournal = true),
        )
        assertEquals(
            listOf(PlayerShareOption.Share(R.string.episode_controller_share)),
            resolvePlayerShareOptions(hasShareInfo = true, allowSharingToNotificationJournal = false),
        )
        assertEquals(
            listOf(
                PlayerShareOption.Share(R.string.episode_controller_share),
                PlayerShareOption.ShareWithNotificationJournal(
                    R.string.episode_controller_share_notification_journal,
                ),
            ),
            resolvePlayerShareOptions(hasShareInfo = true, allowSharingToNotificationJournal = true),
        )
    }

    @Test
    fun `speed index and display helpers round-trip and clamp bounds`() {
        assertEquals(0, fromIntSpeedToIndex(5))
        assertEquals(0, fromIntSpeedToIndex(2))
        assertEquals(5, fromIntSpeedToIndex(10))
        assertEquals(25, fromIntSpeedToIndex(30))
        assertEquals(25, fromIntSpeedToIndex(40))
        assertEquals(10, fromIndexToIntSpeed(5))
        assertEquals("1.2x", intSpeedToSpeedForDisplay(12, showX = true))
        assertEquals("1.2", intSpeedToSpeedForDisplay(12, showX = false))
    }

    @Test
    fun `sleep timer index helpers round-trip and clamp bounds`() {
        assertEquals(0, fromSleepMinutesToIndex(5))
        assertEquals(0, fromSleepMinutesToIndex(1))
        assertEquals(5, fromSleepMinutesToIndex(30))
        assertEquals(17, fromSleepMinutesToIndex(90))
        assertEquals(17, fromSleepMinutesToIndex(120))
        assertEquals(30, fromIndexToSleepMinutes(5))
    }
}
