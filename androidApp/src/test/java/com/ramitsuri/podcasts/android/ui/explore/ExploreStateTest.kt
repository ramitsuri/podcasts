package com.ramitsuri.podcasts.android.ui.explore

import kotlin.test.Test
import kotlin.test.assertEquals

class ExploreStateTest {
    @Test
    fun `filterSelectorItems returns all items when query is blank`() {
        val items = listOf("Arts", "Education", "True Crime")

        assertEquals(items, filterSelectorItems(allItems = items, query = ""))
        assertEquals(items, filterSelectorItems(allItems = items, query = "   "))
    }

    @Test
    fun `filterSelectorItems matches case-insensitively and trims query`() {
        val items = listOf("Arts", "Education", "True Crime", "Video-Games")

        assertEquals(
            listOf("True Crime"),
            filterSelectorItems(allItems = items, query = "  crime "),
        )
        assertEquals(
            listOf("Education"),
            filterSelectorItems(allItems = items, query = "EDU"),
        )
    }
}
