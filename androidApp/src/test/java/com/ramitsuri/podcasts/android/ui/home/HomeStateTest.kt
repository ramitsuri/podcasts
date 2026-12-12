package com.ramitsuri.podcasts.android.ui.home

import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.HomeViewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeStateTest {
    @Test
    fun `shouldRequestNextHomePage returns false when episodes list is empty or no items visible`() {
        assertFalse(
            shouldRequestNextHomePage(
                hasEpisodes = false,
                lastVisibleItemIndex = 0,
                totalItemsCount = 1,
            ),
        )
        assertFalse(
            shouldRequestNextHomePage(
                hasEpisodes = true,
                lastVisibleItemIndex = null,
                totalItemsCount = 21,
            ),
        )
    }

    @Test
    fun `shouldRequestNextHomePage triggers when within 10 items of end`() {
        assertFalse(
            shouldRequestNextHomePage(
                hasEpisodes = true,
                lastVisibleItemIndex = 9,
                totalItemsCount = 21,
            ),
        )
        assertTrue(
            shouldRequestNextHomePage(
                hasEpisodes = true,
                lastVisibleItemIndex = 10,
                totalItemsCount = 21,
            ),
        )
        assertTrue(
            shouldRequestNextHomePage(
                hasEpisodes = true,
                lastVisibleItemIndex = 4,
                totalItemsCount = 6,
            ),
        )
    }

    @Test
    fun `playingStateFor returns playing state only for matching episode`() {
        val playingState =
            HomeViewState(
                currentlyPlayingEpisodeId = "e1",
                currentlyPlayingEpisodeState = PlayingState.PLAYING,
            )
        assertEquals(PlayingState.PLAYING, playingState.playingStateFor("e1"))
        assertEquals(PlayingState.NOT_PLAYING, playingState.playingStateFor("e2"))

        val loadingState =
            HomeViewState(
                currentlyPlayingEpisodeId = "e1",
                currentlyPlayingEpisodeState = PlayingState.LOADING,
            )
        assertEquals(PlayingState.LOADING, loadingState.playingStateFor("e1"))

        val idleState =
            HomeViewState(
                currentlyPlayingEpisodeId = null,
                currentlyPlayingEpisodeState = PlayingState.PLAYING,
            )
        assertEquals(PlayingState.NOT_PLAYING, idleState.playingStateFor("e1"))
    }
}
