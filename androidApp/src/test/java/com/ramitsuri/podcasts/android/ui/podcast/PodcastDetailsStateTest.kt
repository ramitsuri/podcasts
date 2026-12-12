package com.ramitsuri.podcasts.android.ui.podcast

import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.PodcastDetailsViewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PodcastDetailsStateTest {
    @Test
    fun `shouldRequestNextPodcastPage returns false when episodes empty or no visible item`() {
        assertFalse(
            shouldRequestNextPodcastPage(
                hasEpisodes = false,
                lastVisibleItemIndex = 0,
                totalItemsCount = 1,
            ),
        )
        assertFalse(
            shouldRequestNextPodcastPage(
                hasEpisodes = true,
                lastVisibleItemIndex = null,
                totalItemsCount = 20,
            ),
        )
    }

    @Test
    fun `shouldRequestNextPodcastPage triggers within prefetch offset of end`() {
        assertFalse(
            shouldRequestNextPodcastPage(
                hasEpisodes = true,
                lastVisibleItemIndex = 8,
                totalItemsCount = 20,
            ),
        )
        assertTrue(
            shouldRequestNextPodcastPage(
                hasEpisodes = true,
                lastVisibleItemIndex = 9,
                totalItemsCount = 20,
            ),
        )
    }

    @Test
    fun `playingStateFor returns playingState only for matching episode`() {
        val state =
            PodcastDetailsViewState(
                currentlyPlayingEpisodeId = "e1",
                playingState = PlayingState.PLAYING,
            )

        assertEquals(PlayingState.PLAYING, state.playingStateFor("e1"))
        assertEquals(PlayingState.NOT_PLAYING, state.playingStateFor("e2"))
    }
}
