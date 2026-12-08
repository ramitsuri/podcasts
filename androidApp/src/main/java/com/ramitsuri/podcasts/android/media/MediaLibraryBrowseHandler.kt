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
import com.ramitsuri.podcasts.repositories.EpisodesRepository

internal object BrowseIds {
    const val ROOT = "root"
    const val TAB_QUEUE = "tab:queue"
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
}

internal class RepositoryBrowseDataSource(
    private val episodesRepository: EpisodesRepository,
) : BrowseDataSource {
    override suspend fun getQueue(): List<Episode> = episodesRepository.getQueue()

    override suspend fun getEpisode(id: String): Episode? = episodesRepository.getEpisode(id)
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
    ): MediaItem

    fun buildPlayableEpisodeItem(episode: Episode): MediaItem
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
                }
                .build()
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadata)
            .build()
    }

    override fun buildPlayableEpisodeItem(episode: Episode): MediaItem {
        val metadata =
            MediaMetadata.Builder()
                .setTitle(episode.title)
                .setArtist(episode.podcastName)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                .build()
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
) {
    constructor(
        context: Context,
        episodesRepository: EpisodesRepository,
    ) : this(
        dataSource = RepositoryBrowseDataSource(episodesRepository),
        mediaAdapter = AndroidBrowseMediaAdapter(context),
        rootTitle = context.getString(R.string.app_name),
        queueTabTitle = context.getString(R.string.library_queue),
    )

    fun getLibraryRoot(params: LibraryParams?): BrowseItemResult =
        BrowseItemResult.Item(
            item = buildRootItem(),
            requestedParams = params,
            rootStyleDefaults = RootStyleDefaults(),
        )

    suspend fun getItem(mediaId: String): BrowseItemResult =
        when (mediaId) {
            "" -> BrowseItemResult.Error(SessionError.ERROR_BAD_VALUE)
            BrowseIds.ROOT -> BrowseItemResult.Item(item = buildRootItem())
            BrowseIds.TAB_QUEUE -> BrowseItemResult.Item(item = buildQueueTabItem())
            else -> {
                if (mediaId.isBlank()) {
                    BrowseItemResult.Error(SessionError.ERROR_BAD_VALUE)
                } else {
                    dataSource.getEpisode(mediaId)
                        ?.let { BrowseItemResult.Item(item = mediaAdapter.buildPlayableEpisodeItem(it)) }
                        ?: BrowseItemResult.Error(SessionError.ERROR_BAD_VALUE)
                }
            }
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
            BrowseIds.ROOT -> paginate(listOf(buildQueueTabItem()), page, pageSize, params)
            BrowseIds.TAB_QUEUE ->
                paginate(
                    dataSource.getQueue().map(mediaAdapter::buildPlayableEpisodeItem),
                    page,
                    pageSize,
                    params,
                )
            else -> BrowseChildrenResult.Error(SessionError.ERROR_BAD_VALUE)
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
}
