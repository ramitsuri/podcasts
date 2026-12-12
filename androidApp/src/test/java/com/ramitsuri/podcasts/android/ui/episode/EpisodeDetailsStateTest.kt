package com.ramitsuri.podcasts.android.ui.episode

import kotlin.test.Test
import kotlin.test.assertEquals

class EpisodeDetailsStateTest {
    @Test
    fun `formatEpisodeSubtitle joins non-blank author and publish date`() {
        assertEquals(
            "Spotify Studios · 5 days ago",
            formatEpisodeSubtitle(author = "Spotify Studios", publishedDate = "5 days ago"),
        )
    }

    @Test
    fun `formatEpisodeSubtitle omits blank author or null publish date without dangling separator`() {
        assertEquals(
            "5 days ago",
            formatEpisodeSubtitle(author = "   ", publishedDate = "5 days ago"),
        )
        assertEquals(
            "Spotify Studios",
            formatEpisodeSubtitle(author = "Spotify Studios", publishedDate = null),
        )
        assertEquals(
            "",
            formatEpisodeSubtitle(author = "", publishedDate = null),
        )
    }
}
