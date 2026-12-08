package com.ramitsuri.podcasts.android.media

import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.EpisodeSortOrder
import com.ramitsuri.podcasts.model.Podcast
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.PodcastsRepository

internal object BrowseIds {
    const val ROOT = "root"
    const val TAB_QUEUE = "tab:queue"
    const val TAB_HOME = "tab:home"
    const val TAB_SUBSCRIPTIONS = "tab:subscriptions"
    const val TAB_DOWNLOADS = "tab:downloads"
    const val PODCAST_PREFIX = "podcast:"

    fun podcast(id: Long): String = "$PODCAST_PREFIX$id"

    fun parsePodcastId(mediaId: String): Long? =
        if (mediaId.startsWith(PODCAST_PREFIX)) {
            mediaId.removePrefix(PODCAST_PREFIX).toLongOrNull()
        } else {
            null
        }
}

@OptIn(UnstableApi::class)
internal data class RootStyleDefaults(
    val playableStyle: Int = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
    val browsableStyle: Int = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
)

internal sealed interface BrowseItemResult {
    data class Item(
        val item: MediaItem,
        val requestedParams: LibraryParams? = null,
        val rootStyleDefaults: RootStyleDefaults? = null,
    ) : BrowseItemResult

    data class Error(
        val errorCode: Int,
    ) : BrowseItemResult
}

internal sealed interface BrowseChildrenResult {
    data class Items(
        val items: ImmutableList<MediaItem>,
        val requestedParams: LibraryParams? = null,
    ) : BrowseChildrenResult

    data class Error(
        val errorCode: Int,
    ) : BrowseChildrenResult
}

internal interface BrowseDataSource {
    suspend fun getQueue(): List<Episode>

    suspend fun getEpisode(id: String): Episode?

    suspend fun getSubscribedPodcasts(): List<Podcast>

    suspend fun getPodcast(id: Long): Podcast?

    suspend fun getEpisodesForPodcasts(
        podcastIds: List<Long>,
        page: Long,
        showCompleted: Boolean,
    ): List<Episode>

    suspend fun getEpisodesForPodcast(
        podcastId: Long,
        sortOrder: EpisodeSortOrder,
        page: Long,
        showCompleted: Boolean,
    ): List<Episode>

    suspend fun getDownloadedUncompletedEpisodes(): List<Episode>
}

internal class RepositoryBrowseDataSource(
    private val episodesRepository: EpisodesRepository,
    private val podcastsRepository: PodcastsRepository,
) : BrowseDataSource {
    override suspend fun getQueue(): List<Episode> = episodesRepository.getQueue()

    override suspend fun getEpisode(id: String): Episode? = episodesRepository.getEpisode(id)

    override suspend fun getSubscribedPodcasts(): List<Podcast> = podcastsRepository.getAllSubscribed()

    override suspend fun getPodcast(id: Long): Podcast? = podcastsRepository.get(id)

    override suspend fun getEpisodesForPodcasts(
        podcastIds: List<Long>,
        page: Long,
        showCompleted: Boolean,
    ): List<Episode> = episodesRepository.getEpisodesForPodcasts(podcastIds, page, showCompleted)

    override suspend fun getEpisodesForPodcast(
        podcastId: Long,
        sortOrder: EpisodeSortOrder,
        page: Long,
        showCompleted: Boolean,
    ): List<Episode> =
        episodesRepository.getEpisodesForPodcast(
            podcastId = podcastId,
            sortOrder = sortOrder,
            page = page,
            showCompleted = showCompleted,
            searchTerm = "",
        )

    override suspend fun getDownloadedUncompletedEpisodes(): List<Episode> =
        episodesRepository.getDownloadedUncompleted()
}

internal interface BrowseMediaAdapter {
    fun buildRootParams(
        requestedParams: LibraryParams?,
        styleDefaults: RootStyleDefaults,
    ): LibraryParams?

    fun buildBrowsableItem(
        mediaId: String,
        title: String,
        @DrawableRes iconResId: Int? = null,
        browsableContentStyle: Int? = null,
    ): MediaItem

    fun buildPodcastItem(podcast: Podcast): MediaItem

    fun buildPlayableEpisodeItem(
        episode: Episode,
        inPodcastFolder: Boolean,
    ): MediaItem
}

@OptIn(UnstableApi::class)
internal class AndroidBrowseMediaAdapter(
    context: Context,
) : BrowseMediaAdapter {
    private val appContext = context.applicationContext

    override fun buildRootParams(
        requestedParams: LibraryParams?,
        styleDefaults: RootStyleDefaults,
    ): LibraryParams {
        val extras =
            Bundle().apply {
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, styleDefaults.playableStyle)
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, styleDefaults.browsableStyle)
            }
        return LibraryParams.Builder()
            .setOffline(requestedParams?.isOffline ?: false)
            .setRecent(requestedParams?.isRecent ?: false)
            .setSuggested(requestedParams?.isSuggested ?: false)
            .setExtras(extras)
            .build()
    }

    override fun buildBrowsableItem(
        mediaId: String,
        title: String,
        @DrawableRes iconResId: Int?,
        browsableContentStyle: Int?,
    ): MediaItem {
        val artworkUri =
            iconResId?.let { resId ->
                resourceArtworkUriString(appContext.packageName, resId).toUri()
            }
        val metadata =
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .apply {
                    if (artworkUri != null) {
                        setArtworkUri(artworkUri)
                    }
                    if (browsableContentStyle != null) {
                        setExtras(
                            Bundle().apply {
                                putInt(
                                    MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
                                    browsableContentStyle,
                                )
                            },
                        )
                    }
                }
                .build()
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadata)
            .build()
    }

    override fun buildPodcastItem(podcast: Podcast): MediaItem {
        val artworkUri = AlbumArtContentProvider.artworkUriString(appContext.packageName, podcast.id).toUri()
        val metadata =
            MediaMetadata.Builder()
                .setTitle(podcast.title)
                .setArtworkUri(artworkUri)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST)
                .build()
        return MediaItem.Builder()
            .setMediaId(BrowseIds.podcast(podcast.id))
            .setMediaMetadata(metadata)
            .build()
    }

    override fun buildPlayableEpisodeItem(
        episode: Episode,
        inPodcastFolder: Boolean,
    ): MediaItem {
        val metadata =
            EpisodeBrowseMetadata.from(
                episode = episode,
                context = appContext,
                inPodcastFolder = inPodcastFolder,
            ).toMediaMetadata()
        return MediaItem.Builder()
            .setMediaId(episode.id)
            .setMediaMetadata(metadata)
            .build()
    }

    companion object {
        internal fun resourceArtworkUriString(
            packageName: String,
            @DrawableRes resId: Int,
        ): String = "${ContentResolver.SCHEME_ANDROID_RESOURCE}://$packageName/$resId"
    }
}

@OptIn(UnstableApi::class)
internal class MediaLibraryBrowseHandler(
    private val dataSource: BrowseDataSource,
    private val mediaAdapter: BrowseMediaAdapter,
    private val rootTitle: String,
    private val queueTabTitle: String,
    private val homeTabTitle: String,
    private val subscriptionsTabTitle: String,
    private val downloadsTabTitle: String,
) {
    constructor(
        context: Context,
        episodesRepository: EpisodesRepository,
        podcastsRepository: PodcastsRepository,
    ) : this(
        dataSource = RepositoryBrowseDataSource(episodesRepository, podcastsRepository),
        mediaAdapter = AndroidBrowseMediaAdapter(context),
        rootTitle = context.getString(R.string.app_name),
        queueTabTitle = context.getString(R.string.library_queue),
        homeTabTitle = context.getString(R.string.nav_home),
        subscriptionsTabTitle = context.getString(R.string.subscriptions),
        downloadsTabTitle = context.getString(R.string.library_downloads),
    )

    fun getLibraryRoot(params: LibraryParams?): BrowseItemResult =
        BrowseItemResult.Item(
            item = buildRootItem(),
            requestedParams = params,
            rootStyleDefaults = RootStyleDefaults(),
        )

    suspend fun getItem(mediaId: String): BrowseItemResult =
        when {
            mediaId.isBlank() -> BrowseItemResult.Error(SessionError.ERROR_BAD_VALUE)
            mediaId == BrowseIds.ROOT -> BrowseItemResult.Item(item = buildRootItem())
            mediaId == BrowseIds.TAB_QUEUE -> BrowseItemResult.Item(item = buildQueueTabItem())
            mediaId == BrowseIds.TAB_HOME -> BrowseItemResult.Item(item = buildHomeTabItem())
            mediaId == BrowseIds.TAB_SUBSCRIPTIONS -> BrowseItemResult.Item(item = buildSubscriptionsTabItem())
            mediaId == BrowseIds.TAB_DOWNLOADS -> BrowseItemResult.Item(item = buildDownloadsTabItem())
            mediaId.startsWith(BrowseIds.PODCAST_PREFIX) ->
                getSubscribedPodcast(mediaId)
                    ?.let { BrowseItemResult.Item(item = mediaAdapter.buildPodcastItem(it)) }
                    ?: BrowseItemResult.Error(SessionError.ERROR_BAD_VALUE)
            else ->
                dataSource.getEpisode(mediaId)
                    ?.let {
                        BrowseItemResult.Item(
                            item = mediaAdapter.buildPlayableEpisodeItem(it, inPodcastFolder = false),
                        )
                    }
                    ?: BrowseItemResult.Error(SessionError.ERROR_BAD_VALUE)
        }

    suspend fun getChildren(
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): BrowseChildrenResult {
        if (page < 0 || pageSize <= 0) {
            return BrowseChildrenResult.Error(SessionError.ERROR_BAD_VALUE)
        }
        return when (parentId) {
            BrowseIds.ROOT ->
                paginate(
                    listOf(
                        buildQueueTabItem(),
                        buildHomeTabItem(),
                        buildSubscriptionsTabItem(),
                        buildDownloadsTabItem(),
                    ),
                    page,
                    pageSize,
                    params,
                )
            BrowseIds.TAB_QUEUE ->
                paginate(
                    dataSource.getQueue().map { mediaAdapter.buildPlayableEpisodeItem(it, inPodcastFolder = false) },
                    page,
                    pageSize,
                    params,
                )
            BrowseIds.TAB_HOME -> {
                val subscribedIds = dataSource.getSubscribedPodcasts().map { it.id }
                val episodes =
                    if (subscribedIds.isEmpty()) {
                        emptyList()
                    } else {
                        dataSource.getEpisodesForPodcasts(
                            podcastIds = subscribedIds,
                            page = BROWSE_EPISODE_PAGE,
                            showCompleted = false,
                        )
                    }
                paginate(
                    episodes.map { mediaAdapter.buildPlayableEpisodeItem(it, inPodcastFolder = false) },
                    page,
                    pageSize,
                    params,
                )
            }
            BrowseIds.TAB_SUBSCRIPTIONS -> {
                val podcasts =
                    dataSource
                        .getSubscribedPodcasts()
                        .sortedForBrowse()
                        .map(mediaAdapter::buildPodcastItem)
                paginate(podcasts, page, pageSize, params)
            }
            BrowseIds.TAB_DOWNLOADS ->
                paginate(
                    dataSource
                        .getDownloadedUncompletedEpisodes()
                        .map { mediaAdapter.buildPlayableEpisodeItem(it, inPodcastFolder = false) },
                    page,
                    pageSize,
                    params,
                )
            else -> {
                if (parentId.startsWith(BrowseIds.PODCAST_PREFIX)) {
                    val podcast =
                        getSubscribedPodcast(parentId)
                            ?: return BrowseChildrenResult.Error(SessionError.ERROR_BAD_VALUE)
                    val episodes =
                        dataSource.getEpisodesForPodcast(
                            podcastId = podcast.id,
                            sortOrder = podcast.episodeSortOrder,
                            page = BROWSE_EPISODE_PAGE,
                            showCompleted = podcast.showCompletedEpisodes,
                        )
                    paginate(
                        episodes.map { mediaAdapter.buildPlayableEpisodeItem(it, inPodcastFolder = true) },
                        page,
                        pageSize,
                        params,
                    )
                } else {
                    BrowseChildrenResult.Error(SessionError.ERROR_BAD_VALUE)
                }
            }
        }
    }

    fun toLibraryItemResult(result: BrowseItemResult): LibraryResult<MediaItem> =
        when (result) {
            is BrowseItemResult.Item -> {
                val libraryParams =
                    result.rootStyleDefaults?.let { styleDefaults ->
                        mediaAdapter.buildRootParams(result.requestedParams, styleDefaults)
                    } ?: result.requestedParams
                LibraryResult.ofItem(result.item, libraryParams)
            }

            is BrowseItemResult.Error -> LibraryResult.ofError(result.errorCode)
        }

    fun toLibraryItemListResult(result: BrowseChildrenResult): LibraryResult<ImmutableList<MediaItem>> =
        when (result) {
            is BrowseChildrenResult.Items -> LibraryResult.ofItemList(result.items, result.requestedParams)
            is BrowseChildrenResult.Error -> LibraryResult.ofError(result.errorCode)
        }

    private fun buildRootItem(): MediaItem =
        mediaAdapter.buildBrowsableItem(
            mediaId = BrowseIds.ROOT,
            title = rootTitle,
        )

    private fun buildQueueTabItem(): MediaItem =
        mediaAdapter.buildBrowsableItem(
            mediaId = BrowseIds.TAB_QUEUE,
            title = queueTabTitle,
            iconResId = R.drawable.ic_auto_tab_queue,
        )

    private fun buildHomeTabItem(): MediaItem =
        mediaAdapter.buildBrowsableItem(
            mediaId = BrowseIds.TAB_HOME,
            title = homeTabTitle,
            iconResId = R.drawable.ic_auto_tab_home,
        )

    private fun buildSubscriptionsTabItem(): MediaItem =
        mediaAdapter.buildBrowsableItem(
            mediaId = BrowseIds.TAB_SUBSCRIPTIONS,
            title = subscriptionsTabTitle,
            iconResId = R.drawable.ic_auto_tab_subscriptions,
            browsableContentStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM,
        )

    private fun buildDownloadsTabItem(): MediaItem =
        mediaAdapter.buildBrowsableItem(
            mediaId = BrowseIds.TAB_DOWNLOADS,
            title = downloadsTabTitle,
            iconResId = R.drawable.ic_auto_tab_downloads,
        )

    private fun paginate(
        items: List<MediaItem>,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): BrowseChildrenResult {
        val fromIndexLong = page.toLong() * pageSize.toLong()
        if (fromIndexLong >= items.size.toLong()) {
            return BrowseChildrenResult.Items(ImmutableList.of(), params)
        }
        val fromIndex = fromIndexLong.toInt()
        val toIndex = minOf(fromIndexLong + pageSize.toLong(), items.size.toLong()).toInt()
        return BrowseChildrenResult.Items(ImmutableList.copyOf(items.subList(fromIndex, toIndex)), params)
    }

    private suspend fun getSubscribedPodcast(mediaId: String): Podcast? {
        val podcastId = BrowseIds.parsePodcastId(mediaId) ?: return null
        return dataSource.getPodcast(podcastId)?.takeIf { it.subscribed }
    }

    internal companion object {
        const val BROWSE_EPISODE_PAGE = 1L

        fun List<Podcast>.sortedForBrowse(): List<Podcast> = sortedBy { it.title.lowercase() }
    }
}
