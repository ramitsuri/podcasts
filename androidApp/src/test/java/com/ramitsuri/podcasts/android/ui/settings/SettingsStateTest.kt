package com.ramitsuri.podcasts.android.ui.settings

import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.model.RemoveDownloadsAfter
import com.ramitsuri.podcasts.utils.Constants
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class SettingsStateTest {
    @Test
    fun `removeDownloadsAfterLabelRes maps each duration option to expected string resource`() {
        assertEquals(
            R.string.settings_remove_after_24_hours,
            removeDownloadsAfterLabelRes(RemoveDownloadsAfter.TWENTY_FOUR_HOURS),
        )
        assertEquals(
            R.string.settings_remove_after_7_days,
            removeDownloadsAfterLabelRes(RemoveDownloadsAfter.SEVEN_DAYS),
        )
        assertEquals(
            R.string.settings_remove_after_30_days,
            removeDownloadsAfterLabelRes(RemoveDownloadsAfter.THIRTY_DAYS),
        )
        assertEquals(
            R.string.settings_remove_after_90_days,
            removeDownloadsAfterLabelRes(RemoveDownloadsAfter.NINETY_DAYS),
        )
    }

    @Test
    fun `hasFetchedBefore distinguishes sentinel timestamp from real fetch instants`() {
        assertFalse(hasFetchedBefore(Constants.NEVER_FETCHED_TIME))
        assertTrue(hasFetchedBefore(Instant.fromEpochSeconds(1_710_609_953)))
    }
}
