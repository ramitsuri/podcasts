package com.ramitsuri.podcasts.android.media

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource

private const val HTTP_TIMEOUT_MS = 15_000

internal fun mediaUserAgent(versionName: String): String = "Podcasts/$versionName (Android)"

@OptIn(UnstableApi::class)
internal fun createHttpDataSourceFactory(versionName: String): DefaultHttpDataSource.Factory =
    DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(HTTP_TIMEOUT_MS)
        .setReadTimeoutMs(HTTP_TIMEOUT_MS)
        .setUserAgent(mediaUserAgent(versionName))
