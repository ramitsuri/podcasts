package com.ramitsuri.podcasts.utils

import android.content.Context
import androidx.core.net.toUri
import coil.request.ImageRequest

private const val HTTP_SCHEME_PREFIX = "http://"
private const val HTTPS_SCHEME_PREFIX = "https://"

fun normalizeImageUrl(url: String): String =
    if (url.startsWith(HTTP_SCHEME_PREFIX, ignoreCase = true)) {
        HTTPS_SCHEME_PREFIX + url.substring(HTTP_SCHEME_PREFIX.length)
    } else {
        url
    }

fun normalizeImageUrlOrNull(url: String): String? = normalizeImageUrl(url).takeIf { it.isNotBlank() }

fun Context.imageRequest(url: String): ImageRequest.Builder {
    return normalizeImageUrl(url)
        .toUri()
        .let { uri ->
            ImageRequest.Builder(this)
                .data(uri)
                .setHeader("User-Agent", "Podcasts")
        }
}
