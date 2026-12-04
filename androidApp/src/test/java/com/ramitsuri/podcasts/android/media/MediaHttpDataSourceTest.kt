package com.ramitsuri.podcasts.android.media

import androidx.media3.datasource.DefaultHttpDataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class MediaHttpDataSourceTest {
    @Test
    fun `user agent formats version name as Podcasts version Android`() {
        assertEquals("Podcasts/6.4 (Android)", mediaUserAgent("6.4"))
        assertEquals("Podcasts/6.4-debug (Android)", mediaUserAgent("6.4-debug"))
    }

    @Test
    fun `createHttpDataSourceFactory creates a DefaultHttpDataSource`() {
        val factory: DefaultHttpDataSource.Factory = createHttpDataSourceFactory("6.4")
        assertNotNull(factory.createDataSource())
    }
}
