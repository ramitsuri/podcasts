package com.ramitsuri.podcasts.android.media

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.ParcelFileDescriptor
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.ramitsuri.podcasts.model.Podcast
import com.ramitsuri.podcasts.repositories.PodcastsRepository
import com.ramitsuri.podcasts.utils.imageRequest
import com.ramitsuri.podcasts.utils.normalizeImageUrlOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.context.GlobalContext
import java.io.FileNotFoundException

internal data class AlbumArtRequestUri(
    val scheme: String?,
    val authority: String?,
    val pathSegments: List<String>,
)

internal object AlbumArtUriRouter {
    private const val PATH_PODCAST = "podcast"
    private const val MIME_IMAGE_ANY = "image/*"

    fun parsePodcastId(
        uri: AlbumArtRequestUri,
        expectedAuthority: String,
    ): Long? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority != expectedAuthority) {
            return null
        }
        if (uri.pathSegments.size != 2 || uri.pathSegments[0] != PATH_PODCAST) {
            return null
        }
        val idSegment = uri.pathSegments[1]
        if (idSegment.isEmpty() || !idSegment.all { it.isDigit() }) {
            return null
        }
        return idSegment.toLongOrNull()
    }

    fun getType(
        uri: AlbumArtRequestUri,
        expectedAuthority: String,
    ): String? =
        if (parsePodcastId(uri, expectedAuthority) != null) {
            MIME_IMAGE_ANY
        } else {
            null
        }

    fun artworkUriString(
        authority: String,
        podcastId: Long,
    ): String = "${ContentResolver.SCHEME_CONTENT}://$authority/$PATH_PODCAST/$podcastId"
}

internal class AlbumArtContentHandler<T>(
    private val resolvePodcast: suspend (Long) -> Podcast?,
    private val isOnline: () -> Boolean,
    private val openCached: (String) -> T?,
    private val fetchAndCache: suspend (String) -> Unit,
) {
    suspend fun openArtwork(
        uri: AlbumArtRequestUri,
        mode: String,
        expectedAuthority: String,
    ): T {
        if (mode != MODE_READ_ONLY) {
            throw SecurityException("Read-only provider does not support mode: $mode")
        }
        val podcastId =
            AlbumArtUriRouter.parsePodcastId(uri, expectedAuthority)
                ?: throw FileNotFoundException("Invalid album art URI")
        val podcast =
            resolvePodcast(podcastId)
                ?: throw FileNotFoundException("Podcast not found: $podcastId")
        val normalizedUrl =
            normalizeImageUrlOrNull(podcast.artwork.ifBlank { podcast.image })
                ?: throw FileNotFoundException("No artwork URL for podcast: $podcastId")

        openCached(normalizedUrl)?.let { return it }

        if (!isOnline()) {
            throw FileNotFoundException("Offline and artwork not cached for podcast: $podcastId")
        }

        fetchAndCache(normalizedUrl)
        return openCached(normalizedUrl)
            ?: throw FileNotFoundException("Failed to fetch artwork for podcast: $podcastId")
    }

    private companion object {
        const val MODE_READ_ONLY = "r"
    }
}

class AlbumArtContentProvider : ContentProvider() {
    // Do not resolve Koin in onCreate(): ContentProvider.onCreate() runs before Application.onCreate().
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? {
        val pkg = context?.packageName ?: return null
        return AlbumArtUriRouter.getType(
            uri = uri.toRequestUri(),
            expectedAuthority = authority(pkg),
        )
    }

    override fun openFile(
        uri: Uri,
        mode: String,
    ): ParcelFileDescriptor {
        val appContext = context?.applicationContext ?: throw FileNotFoundException("Context unavailable")
        val handler = createHandler(appContext)
        return runBlocking(Dispatchers.IO) {
            handler.openArtwork(
                uri = uri.toRequestUri(),
                mode = mode,
                expectedAuthority = authority(appContext.packageName),
            )
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    @OptIn(ExperimentalCoilApi::class)
    private fun createHandler(appContext: Context): AlbumArtContentHandler<ParcelFileDescriptor> =
        AlbumArtContentHandler(
            resolvePodcast = { podcastId ->
                val repository =
                    GlobalContext.getOrNull()?.getOrNull<PodcastsRepository>()
                        ?: return@AlbumArtContentHandler null
                repository.get(podcastId)
            },
            isOnline = { isNetworkOnline(appContext) },
            openCached = { key ->
                appContext.imageLoader.diskCache?.openSnapshot(key)?.use { snapshot ->
                    ParcelFileDescriptor.open(snapshot.data.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
                }
            },
            fetchAndCache = { key ->
                withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                    try {
                        appContext.imageLoader.execute(appContext.imageRequest(key).build())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Fall through so the follow-up cache lookup throws FileNotFoundException.
                    }
                }
            },
        )

    private fun Uri.toRequestUri(): AlbumArtRequestUri =
        AlbumArtRequestUri(
            scheme = scheme,
            authority = authority,
            pathSegments = pathSegments,
        )

    private fun isNetworkOnline(context: Context): Boolean {
        val connectivityManager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    companion object {
        private const val AUTHORITY_SUFFIX = "albumart"
        private const val FETCH_TIMEOUT_MS = 10_000L

        fun authority(packageName: String): String = "$packageName.$AUTHORITY_SUFFIX"

        fun artworkUriString(
            packageName: String,
            podcastId: Long,
        ): String = AlbumArtUriRouter.artworkUriString(authority(packageName), podcastId)
    }
}
