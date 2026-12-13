package com.ramitsuri.podcasts.android

import android.app.assist.AssistContent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import com.ramitsuri.podcasts.android.navigation.NavGraph
import com.ramitsuri.podcasts.android.navigation.deeplink.DeepLinkMatcher
import com.ramitsuri.podcasts.android.navigation.deeplink.DeepLinkPattern
import com.ramitsuri.podcasts.android.navigation.deeplink.DeepLinkRequest
import com.ramitsuri.podcasts.android.navigation.deeplink.KeyDecoder
import com.ramitsuri.podcasts.android.ui.AppTheme
import androidx.navigation3.runtime.rememberNavBackStack
import com.ramitsuri.podcasts.navigation.Navigator
import com.ramitsuri.podcasts.navigation.PLAYER_DEEP_LINK_URL
import com.ramitsuri.podcasts.navigation.Route
import com.ramitsuri.podcasts.navigation.deepLinkWithArgName
import com.ramitsuri.podcasts.navigation.deepLinkWithArgValue
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val playbackStateHolder by inject<PlaybackStateHolder>()
    private lateinit var navigator: Navigator
    private val deepLinkPatterns: List<DeepLinkPattern<out Route>> =
        listOf(
            DeepLinkPattern(Route.EpisodeDetails.serializer(), (Route.EpisodeDetails.deepLinkWithArgName.toUri())),
        )

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge()

        val expandPlayer = isExpandPlayerDeepLink(intent.data)
        val deepLinkRoute = routeFromDeepLink()

        setContent {
            val darkTheme = isSystemInDarkTheme()
            val playbackState by playbackStateHolder.state.collectAsStateWithLifecycle()
            val playingArtworkUrl = playbackState.playingEpisode?.podcastImageUrl

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle =
                        SystemBarStyle.auto(
                            Color.TRANSPARENT,
                            Color.TRANSPARENT,
                        ) { darkTheme },
                    navigationBarStyle =
                        SystemBarStyle.auto(
                            Color.TRANSPARENT,
                            Color.TRANSPARENT,
                        ) { darkTheme },
                )
                onDispose {}
            }

            AppTheme(
                darkTheme = darkTheme,
                playingArtworkUrl = playingArtworkUrl,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val initialRoutes = setOfNotNull(Route.Home, deepLinkRoute).toTypedArray()
                    @Suppress("UNCHECKED_CAST")
                    val backstack = rememberNavBackStack(*initialRoutes) as NavBackStack<Route>
                    navigator = remember(backstack) { Navigator(backstack) }
                    NavGraph(
                        navigator = navigator,
                        expandPlayer = expandPlayer,
                    )
                }
            }
        }
    }

    private fun isExpandPlayerDeepLink(uri: Uri?): Boolean {
        return uri?.toString() == PLAYER_DEEP_LINK_URL
    }

    private fun routeFromDeepLink(): Route? {
        val uri: Uri? = intent.data
        intent.data = null
        return uri?.let {
            val request = DeepLinkRequest(uri)

            val match =
                deepLinkPatterns.firstNotNullOfOrNull { pattern ->
                    DeepLinkMatcher(request, pattern).match()
                }

            match?.let {
                KeyDecoder(match.args)
                    .decodeSerializableValue(match.serializer)
            }
        }
    }

    override fun onProvideAssistContent(outContent: AssistContent) {
        super.onProvideAssistContent(outContent)
        val current = navigator.currentDestination as? Route.EpisodeDetails
        outContent.webUri = current?.deepLinkWithArgValue?.toUri()
    }
}
