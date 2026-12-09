package com.ramitsuri.podcasts.navigation

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigatorTest {
    private lateinit var navigator: Navigator

    @Test
    fun `Initial state with default start route`() {
        navigator = Navigator()

        assertEquals(1, navigator.backstack.size)
        assertEquals(Route.Home, navigator.backstack[0])
    }

    @Test
    fun `Initial state with custom start route`() {
        navigator = Navigator(Route.Settings)

        assertEquals(2, navigator.backstack.size)
        assertEquals(Route.Home, navigator.backstack[0])
        assertEquals(Route.Settings, navigator.backstack[1])
    }

    @Test
    fun `Initial state with Home as start route`() {
        navigator = Navigator(Route.Home)

        assertEquals(1, navigator.backstack.size)
        assertEquals(Route.Home, navigator.backstack[0])
    }

    @Test
    fun `getBackstack returns correct list`() {
        navigator = Navigator(Route.Settings)
        val backstack = navigator.backstack

        assertEquals(listOf(Route.Home, Route.Settings), backstack)
    }

    @Test
    fun `getCurrentDestination initial state`() {
        navigator = Navigator()

        assertEquals(Route.Home, navigator.currentDestination)
    }

    @Test
    fun `getCurrentDestination initial state with non null start route`() {
        navigator = Navigator(Route.Settings)

        assertEquals(Route.Settings, navigator.currentDestination)
    }

    @Test
    fun `getCurrentDestination after navigation`() {
        navigator = Navigator()

        assertEquals(Route.Home, navigator.currentDestination)
        navigator.navigate(Route.Settings)
        assertEquals(Route.Settings, navigator.currentDestination)
        navigator.goBack()
        assertEquals(Route.Home, navigator.currentDestination)
    }

    @Test
    fun `navigate to a new TopLevelRoute removes everything but Home`() {
        navigator = Navigator()
        navigator.navigate(Route.Library())
        navigator.navigate(Route.Settings)
        navigator.navigate(Route.Explore)

        assertEquals(listOf(Route.Home, Route.Explore), navigator.backstack)
    }

    @Test
    fun `navigate to a new TopLevelRoute multiple times`() {
        navigator = Navigator()
        navigator.navigate(Route.Library())
        navigator.navigate(Route.Explore)
        navigator.navigate(Route.Library())

        assertEquals(listOf(Route.Home, Route.Library()), navigator.backstack)
    }

    @Test
    fun `navigate to an existing non TopLevelRoute`() {
        navigator = Navigator()

        navigator.navigate(Route.Library())
        navigator.navigate(Route.Settings)
        navigator.navigate(Route.BackupRestore)
        navigator.navigate(Route.Settings)

        assertEquals(listOf(Route.Home, Route.Library(), Route.Settings), navigator.backstack)
    }

    @Test
    fun `navigate to the current destination returns false`() {
        navigator = Navigator()

        navigator.navigate(Route.Library())
        val navigated = navigator.navigate(Route.Library())

        assertFalse(navigated)
    }

    @Test
    fun `all Route Library instances compare equal regardless of initialTab`() {
        val subscriptions = Route.Library(LibraryTab.SUBSCRIPTIONS)
        val queue = Route.Library(LibraryTab.QUEUE)
        val history = Route.Library(LibraryTab.HISTORY)

        assertEquals(subscriptions, queue)
        assertEquals(subscriptions, history)
        assertEquals(subscriptions.hashCode(), queue.hashCode())
        assertEquals(subscriptions.hashCode(), history.hashCode())
    }

    @Test
    fun `navigate to Library with different initialTab while already on Library returns false without duplicating`() {
        navigator = Navigator()

        navigator.navigate(Route.Library(LibraryTab.SUBSCRIPTIONS))
        val navigated = navigator.navigate(Route.Library(LibraryTab.QUEUE))

        assertFalse(navigated)
        assertEquals(listOf(Route.Home, Route.Library()), navigator.backstack)
    }

    @Test
    fun `navigate to Home as a TopLevelRoute, everything should be cleared`() {
        navigator = Navigator()

        navigator.navigate(Route.Library())
        navigator.navigate(Route.Settings)
        navigator.navigate(Route.BackupRestore)
        navigator.navigate(Route.Home)

        assertEquals(listOf(Route.Home), navigator.backstack)
    }

    @Test
    fun `navigate to an existing route deep in stack`() {
        // Navigate to a TopLevelRoute that is already in the backstack but not at the top.
        navigator = Navigator()

        navigator.navigate(Route.Library())
        navigator.navigate(Route.Settings)
        navigator.navigate(Route.BackupRestore)
        navigator.navigate(Route.PodcastDetails(2, false))
        navigator.navigate(Route.Library(LibraryTab.QUEUE))

        assertEquals(listOf(Route.Home, Route.Library()), navigator.backstack)
    }

    @Suppress("JoinDeclarationAndAssignment")
    @Test
    fun `navigate returns true on success`() {
        navigator = Navigator()

        var navigated: Boolean

        navigated = navigator.navigate(Route.Settings)
        assertTrue(navigated)

        navigated = navigator.navigate(Route.BackupRestore)
        assertTrue(navigated)

        navigated = navigator.navigate(Route.Home)
        assertTrue(navigated)

        navigated = navigator.navigate(Route.Library())
        assertTrue(navigated)

        navigated = navigator.navigate(Route.Library(LibraryTab.DOWNLOADS))
        assertFalse(navigated)
    }

    @Test
    fun `goBack from a multi entry backstack`() {
        navigator = Navigator()

        navigator.navigate(Route.Home)
        navigator.navigate(Route.Library())
        navigator.navigate(Route.PodcastDetails(1, false))
        navigator.navigate(Route.Settings)
        navigator.navigate(Route.EpisodeDetails("ep1", 1))
        navigator.navigate(Route.BackupRestore)

        navigator.goBack()
        assertEquals(Route.EpisodeDetails("ep1", 1), navigator.currentDestination)
        navigator.goBack()
        assertEquals(Route.Settings, navigator.currentDestination)
        navigator.goBack()
        assertEquals(Route.PodcastDetails(1, false), navigator.currentDestination)
        navigator.goBack()
        assertEquals(Route.Library(), navigator.currentDestination)
        navigator.goBack()
        assertEquals(Route.Home, navigator.currentDestination)
    }

    @Test
    fun `goBack when backstack has one entry`() {
        navigator = Navigator()

        navigator.goBack()
        assertTrue(navigator.backstack.isEmpty())
    }

    @Test
    fun `goBack on an empty backstack`() {
        navigator = Navigator()

        navigator.goBack()
        navigator.goBack()
        assertTrue(navigator.backstack.isEmpty())
    }

    @Test
    fun `Chained navigations and goBack calls`() {
        navigator = Navigator()

        navigator.navigate(Route.Library())
        navigator.navigate(Route.Settings)
        navigator.navigate(Route.Explore)
        navigator.navigate(Route.Search)
        navigator.goBack()
        navigator.navigate(Route.Settings)
        navigator.goBack()
        navigator.navigate(Route.EpisodeDetails("episodeId", 1))
        navigator.navigate(Route.PodcastDetails(1, false))

        assertEquals(
            listOf(
                Route.Home,
                Route.Explore,
                Route.EpisodeDetails("episodeId", 1),
                Route.PodcastDetails(1, false),
            ),
            navigator.backstack,
        )
    }
}
