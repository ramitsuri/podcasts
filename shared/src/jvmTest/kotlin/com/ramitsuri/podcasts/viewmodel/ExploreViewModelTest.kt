package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.TrendingPodcastsDao
import com.ramitsuri.podcasts.model.Category
import com.ramitsuri.podcasts.model.TrendingPodcast
import com.ramitsuri.podcasts.repositories.TrendingPodcastsRepository
import com.ramitsuri.podcasts.settings.Settings
import com.ramitsuri.podcasts.utils.CategoryHelper
import com.ramitsuri.podcasts.utils.LanguageHelper
import com.ramitsuri.podcasts.utils.PodcastsApiMockEngine
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.koin.test.get
import org.koin.test.mock.declare
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock

class ExploreViewModelTest : BaseTest() {
    @Test
    fun stateGroupsTrendingPodcastsBySortedSelectedCategories() =
        runBlocking {
            val settings = get<Settings>()
            val clock = get<Clock>()
            settings.setLastTrendingPodcastsFetchTime(clock.now())
            settings.setTrendingPodcastsCategories(listOf("Sports", "Education", "Music"))

            get<TrendingPodcastsDao>().insert(
                listOf(
                    trendingPodcast(id = 1, title = "Edu Show", categories = listOf(Category(20, "Education"))),
                    trendingPodcast(id = 2, title = "Sports Show", categories = listOf(Category(86, "Sports"))),
                    trendingPodcast(
                        id = 3,
                        title = "Dual Show",
                        categories = listOf(Category(20, "Education"), Category(86, "Sports")),
                    ),
                ),
            )

            val viewModel = createViewModel()
            val loaded = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        if (state.podcastsByCategory["Education"]?.size == 2) {
                            loaded.complete(Unit)
                        }
                    }
                }

            withTimeout(WAIT_TIMEOUT_MS) { loaded.await() }

            val state = viewModel.state.value
            assertEquals(listOf("Education", "Music", "Sports"), state.selectedCategories)
            assertEquals(listOf("Education", "Music", "Sports"), state.podcastsByCategory.keys.toList())
            assertEquals(listOf("Edu Show", "Dual Show"), state.podcastsByCategory["Education"]?.map { it.title })
            assertEquals(emptyList(), state.podcastsByCategory["Music"])
            assertEquals(listOf("Sports Show", "Dual Show"), state.podcastsByCategory["Sports"]?.map { it.title })

            collectorJob.cancel()
        }

    @Test
    fun onLanguageClickedTogglesSelectionAndEnforcesLimit() =
        runBlocking {
            val settings = get<Settings>()
            val clock = get<Clock>()
            settings.setLastTrendingPodcastsFetchTime(clock.now())
            settings.setTrendingPodcastsLanguages(listOf("English"))

            val viewModel = createViewModel()
            val collectorJob = launch(Dispatchers.Unconfined) { viewModel.state.collect() }
            awaitCondition { viewModel.state.value.selectedLanguages == listOf("English") }

            viewModel.onLanguageClicked("Spanish")
            awaitCondition { viewModel.state.value.selectedLanguages == listOf("English", "Spanish") }

            // Third language is ignored because max languages is 2.
            viewModel.onLanguageClicked("French")
            delay(SETTLE_DELAY_MS)
            assertEquals(listOf("English", "Spanish"), viewModel.state.value.selectedLanguages)

            viewModel.onLanguageClicked("English")
            awaitCondition { viewModel.state.value.selectedLanguages == listOf("Spanish") }

            collectorJob.cancel()
        }

    @Test
    fun onCategoryClickedTogglesSelectionAndEnforcesLimit() =
        runBlocking {
            val settings = get<Settings>()
            val clock = get<Clock>()
            settings.setLastTrendingPodcastsFetchTime(clock.now())
            settings.setTrendingPodcastsCategories(listOf("Arts", "Books", "Comedy", "Design"))

            val viewModel = createViewModel()
            val collectorJob = launch(Dispatchers.Unconfined) { viewModel.state.collect() }
            awaitCondition { viewModel.state.value.selectedCategories.size == 4 }

            viewModel.onCategoryClicked("Education")
            awaitCondition { viewModel.state.value.selectedCategories.size == 5 }

            // Sixth category is ignored because max categories is 5.
            viewModel.onCategoryClicked("History")
            delay(SETTLE_DELAY_MS)
            assertFalse("History" in viewModel.state.value.selectedCategories)

            viewModel.onCategoryClicked("Arts")
            awaitCondition { "Arts" !in viewModel.state.value.selectedCategories }

            collectorJob.cancel()
        }

    @Test
    fun onRefreshFetchesTrendingPodcastsFromRepository() =
        runBlocking {
            val mockEngine = PodcastsApiMockEngine().apply { respondWithSuccess = true }
            declare<HttpClientEngine> { mockEngine.engine }
            val settings = get<Settings>()
            val clock = get<Clock>()
            settings.setLastTrendingPodcastsFetchTime(clock.now())

            val viewModel = createViewModel()
            val collectorJob = launch(Dispatchers.Unconfined) { viewModel.state.collect() }
            awaitCondition { viewModel.state.value.selectedCategories.isNotEmpty() }
            assertTrue(viewModel.state.value.podcastsByCategory.values.all { it.isEmpty() })

            viewModel.onRefresh()
            awaitCondition {
                !viewModel.state.value.isRefreshing &&
                    viewModel.state.value.podcastsByCategory.values.any { it.isNotEmpty() }
            }

            assertFalse(viewModel.state.value.isRefreshing)
            assertTrue(viewModel.state.value.podcastsByCategory.values.flatten().isNotEmpty())

            collectorJob.cancel()
        }

    private fun createViewModel(): ExploreViewModel =
        ExploreViewModel(
            trendingPodcastsRepository = get<TrendingPodcastsRepository>(),
            settings = get<Settings>(),
            clock = get<Clock>(),
            languageHelper = stubLanguageHelper(),
            categoryHelper = get<CategoryHelper>(),
        )

    private suspend fun awaitCondition(condition: () -> Boolean) {
        withTimeout(WAIT_TIMEOUT_MS) {
            while (!condition()) {
                delay(20L)
            }
        }
    }

    private fun trendingPodcast(
        id: Long,
        title: String,
        categories: List<Category>,
    ) = TrendingPodcast(
        id = id,
        title = title,
        description = "",
        author = "Author",
        url = "",
        image = "",
        artwork = "",
        trendScore = 1,
        categories = categories,
    )

    private fun stubLanguageHelper(): LanguageHelper =
        object : LanguageHelper {
            override fun getAvailableLanguages(): List<String> = listOf("English", "Spanish", "French")

            override fun getLanguageCodesForLanguages(languages: List<String>): List<String> =
                languages.map { it.lowercase().take(2) }

            override fun getDefaultLanguages(): List<String> = listOf("English")
        }

    companion object {
        private const val WAIT_TIMEOUT_MS = 2_000L
        private const val SETTLE_DELAY_MS = 100L
    }
}
