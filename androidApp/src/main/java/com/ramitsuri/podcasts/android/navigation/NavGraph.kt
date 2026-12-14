package com.ramitsuri.podcasts.android.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.composables.core.BottomSheet
import com.composables.core.SheetDetent
import com.composables.core.rememberBottomSheetState
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.backuprestore.BackupRestoreScreen
import com.ramitsuri.podcasts.android.ui.backuprestore.BackupRestoreViewModel
import com.ramitsuri.podcasts.android.ui.components.ScreenEventListener
import com.ramitsuri.podcasts.android.ui.episode.EpisodeDetailsScreen
import com.ramitsuri.podcasts.android.ui.explore.ExploreScreen
import com.ramitsuri.podcasts.android.ui.home.HomeScreen
import com.ramitsuri.podcasts.android.ui.importsub.ImportSubscriptionsScreen
import com.ramitsuri.podcasts.android.ui.importsub.ImportSubscriptionsViewModel
import com.ramitsuri.podcasts.android.ui.library.LibraryScreen
import com.ramitsuri.podcasts.android.ui.player.PlayerScreen
import com.ramitsuri.podcasts.android.ui.player.PlayerShareAction
import com.ramitsuri.podcasts.android.ui.player.PlayerViewModel
import com.ramitsuri.podcasts.android.ui.podcast.PodcastDetailsScreen
import com.ramitsuri.podcasts.android.ui.review.YearEndReviewScreen
import com.ramitsuri.podcasts.android.ui.search.SearchScreen
import com.ramitsuri.podcasts.android.ui.settings.SettingsScreen
import com.ramitsuri.podcasts.android.ui.utils.DockBottomMargin
import com.ramitsuri.podcasts.android.ui.utils.DockCornerRadius
import com.ramitsuri.podcasts.android.ui.utils.DockHorizontalInset
import com.ramitsuri.podcasts.android.ui.utils.DockSeamEdge
import com.ramitsuri.podcasts.android.ui.utils.clipDockShadowAtSeam
import com.ramitsuri.podcasts.android.ui.utils.dockShadow
import com.ramitsuri.podcasts.android.ui.utils.LocalBottomDockPadding
import com.ramitsuri.podcasts.android.ui.utils.resolveBottomDockPadding
import com.ramitsuri.podcasts.android.ui.utils.resolveBottomSheetPeekHeight
import com.ramitsuri.podcasts.android.ui.utils.resolveSnackbarBottomPadding
import com.ramitsuri.podcasts.android.utils.sharePodcast
import com.ramitsuri.podcasts.navigation.LibraryTab
import com.ramitsuri.podcasts.navigation.Navigator
import com.ramitsuri.podcasts.navigation.Route
import com.ramitsuri.podcasts.navigation.Route.BackupRestore
import com.ramitsuri.podcasts.navigation.Route.EpisodeDetails
import com.ramitsuri.podcasts.navigation.Route.Explore
import com.ramitsuri.podcasts.navigation.Route.Home
import com.ramitsuri.podcasts.navigation.Route.ImportSubscriptions
import com.ramitsuri.podcasts.navigation.Route.Library
import com.ramitsuri.podcasts.navigation.Route.PodcastDetails
import com.ramitsuri.podcasts.navigation.Route.Search
import com.ramitsuri.podcasts.navigation.Route.Settings
import com.ramitsuri.podcasts.navigation.Route.YearEndReview
import com.ramitsuri.podcasts.navigation.sharePodcastInfo
import com.ramitsuri.podcasts.viewmodel.EpisodeDetailsViewModel
import com.ramitsuri.podcasts.viewmodel.ExploreViewModel
import com.ramitsuri.podcasts.viewmodel.HomeViewModel
import com.ramitsuri.podcasts.viewmodel.LibraryViewModel
import com.ramitsuri.podcasts.viewmodel.PodcastDetailsViewModel
import com.ramitsuri.podcasts.viewmodel.SearchViewModel
import com.ramitsuri.podcasts.viewmodel.SettingsViewModel
import com.ramitsuri.podcasts.viewmodel.YearEndReviewViewModel
import com.ramitsuri.podcasts.widget.AppWidget.Companion.addWidget
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.math.roundToInt

@Composable
fun NavGraph(
    modifier: Modifier = Modifier,
    navigator: Navigator,
    expandPlayer: Boolean = false,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var bottomSheetPeekHeight by remember { mutableStateOf(0.dp) }
    val bottomSheetDetentPeek =
        SheetDetent(identifier = "peek") { _, _ ->
            bottomSheetPeekHeight
        }
    val fullyExpandedDetent =
        remember {
            SheetDetent(identifier = "expanded") { containerHeight, _ ->
                containerHeight
            }
        }

    val bottomSheetState =
        rememberBottomSheetState(
            initialDetent = bottomSheetDetentPeek,
            detents = listOf(bottomSheetDetentPeek, fullyExpandedDetent),
        )
    val sheetExpandProgress =
        if (bottomSheetState.isIdle && bottomSheetState.currentDetent == bottomSheetDetentPeek) {
            0f
        } else {
            bottomSheetState.progress
        }
    var canShowBottomNav by remember(bottomSheetState) { mutableStateOf(true) }
    var canShowPlayer by remember(bottomSheetState) { mutableStateOf(true) }

    val coroutineScope = rememberCoroutineScope()

    fun expandOrCollapsePlayer(expand: Boolean) {
        coroutineScope.launch {
            if (expand) {
                bottomSheetState.animateTo(fullyExpandedDetent)
            } else {
                bottomSheetState.animateTo(bottomSheetDetentPeek)
            }
        }
    }

    LaunchedEffect(expandPlayer) {
        if (expandPlayer) {
            expandOrCollapsePlayer(expand = true)
        }
    }

    var scrollToTop by remember { mutableStateOf(false) }
    var pendingLibraryTabRequest by remember { mutableStateOf<LibraryTabRequest?>(null) }
    var nextLibraryTabRequestId by remember { mutableIntStateOf(0) }

    fun navigateToLibrary(tab: LibraryTab) {
        nextLibraryTabRequestId += 1
        pendingLibraryTabRequest = LibraryTabRequest(id = nextLibraryTabRequestId, tab = tab)
        navigator.navigate(Library(initialTab = tab))
    }

    val playerViewModel =
        viewModel<PlayerViewModel>(
            factory = PlayerViewModel.factory(),
        )
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()
    val bottomSheetVisible = playerState.hasEverBeenPlayed && canShowPlayer
    var showPlayerShareChooser by remember { mutableStateOf(false) }
    LaunchedEffect(playerViewModel) {
        playerViewModel.shareActions.collect { action ->
            val shareInfo = playerViewModel.state.value.episode.sharePodcastInfo() ?: return@collect
            when (action) {
                PlayerShareAction.ShowChooser -> showPlayerShareChooser = true
                PlayerShareAction.SystemShare -> context.sharePodcast(shareInfo)
            }
        }
    }

    var bottomBarOffsetFraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(navigator.currentDestination) {
        bottomBarOffsetFraction = 0f
    }

    var navBarFootprintPx by remember { mutableIntStateOf(0) }
    var miniPlayerPeekHeightPx by remember { mutableIntStateOf(0) }
    val effectiveNavBarFootprintDp =
        if (canShowBottomNav) {
            with(density) { navBarFootprintPx.toDp() }
        } else {
            0.dp
        }
    val miniPlayerPeekHeightDp = with(density) { miniPlayerPeekHeightPx.toDp() }
    val navigationBarsBottomPadding =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    bottomSheetPeekHeight =
        resolveBottomSheetPeekHeight(
            bottomSheetVisible = bottomSheetVisible,
            canShowBottomNav = canShowBottomNav,
            bottomBarOffsetFraction = bottomBarOffsetFraction,
            navigationBarsBottomPadding = navigationBarsBottomPadding,
            navBarFootprint = effectiveNavBarFootprintDp,
            miniPlayerPeekHeight = miniPlayerPeekHeightDp,
        )
    val dockBottomPadding =
        resolveBottomDockPadding(
            canShowBottomNav = canShowBottomNav,
            bottomBarOffsetFraction = bottomBarOffsetFraction,
            bottomSheetVisible = bottomSheetVisible,
            navigationBarsBottomPadding = navigationBarsBottomPadding,
            navBarFootprint = effectiveNavBarFootprintDp,
            miniPlayerPeekHeight = miniPlayerPeekHeightDp,
        )

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier =
            Modifier
                .fillMaxSize(),
        bottomBar = {
            AnimatedVisibility(
                visible = canShowBottomNav,
                enter = slideInVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { navBarFootprintPx },
                exit = slideOutVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { navBarFootprintPx },
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned {
                                navBarFootprintPx = it.size.height
                            }
                            .offset {
                                val sheetOffset = (navBarFootprintPx * sheetExpandProgress).roundToInt()
                                val scrollOffset = (navBarFootprintPx * bottomBarOffsetFraction).roundToInt()
                                IntOffset(
                                    x = 0,
                                    y = sheetOffset + scrollOffset,
                                )
                            }
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(
                                start = DockHorizontalInset,
                                end = DockHorizontalInset,
                                bottom = DockBottomMargin,
                            ),
                ) {
                    BottomNavBar(
                        hasMiniPlayer = bottomSheetVisible,
                        bottomBarOffsetFraction = bottomBarOffsetFraction,
                        dockGap = effectiveNavBarFootprintDp * bottomBarOffsetFraction,
                        selectedNavDestination = navigator.currentDestination,
                        onHomeTabClicked = {
                            if (!navigator.navigateToMainDestination(BottomNavItem.HOME)) {
                                scrollToTop = true
                            }
                        },
                        onExploreClicked = {
                            navigator.navigateToMainDestination(BottomNavItem.EXPLORE)
                        },
                        onLibraryClicked = {
                            navigator.navigateToMainDestination(BottomNavItem.LIBRARY)
                        },
                    )
                }
            }
        },
    ) { _ ->
        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(playerViewModel, snackbarHostState) {
            playerViewModel.errors.collectLatest {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result =
                    snackbarHostState.showSnackbar(
                        message = context.getString(R.string.player_playback_error),
                        actionLabel = context.getString(R.string.retry),
                        duration = SnackbarDuration.Long,
                    )
                if (result == SnackbarResult.ActionPerformed) {
                    playerViewModel.onPlayClicked()
                }
            }
        }
        LaunchedEffect(playerState.playingState, snackbarHostState) {
            if (playerState.playingState.isPlaying) {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
        }

        val entryProvider: (Route) -> NavEntry<Route> =
            entryProvider {
                entry<Home>(
                    metadata = topLevelAnimationMetaData,
                ) {
                    val viewModel = koinViewModel<HomeViewModel>()
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    HomeScreen(
                        state = state,
                        scrollToTop = scrollToTop,
                        onScrolledToTop = { scrollToTop = false },
                        onBottomBarOffsetFractionChanged = { fraction ->
                            bottomBarOffsetFraction = fraction
                        },
                        onSettingsClicked = {
                            navigator.navigate(Settings)
                        },
                        onImportSubscriptionsClicked = {
                            navigator.navigate(ImportSubscriptions)
                        },
                        onPodcastClicked = { podcastId ->
                            navigator.navigate(
                                PodcastDetails(podcastId, false),
                            )
                        },
                        onPodcastHasNewSeen = viewModel::markPodcastHasNewSeen,
                        onMorePodcastsClicked = {
                            navigateToLibrary(LibraryTab.SUBSCRIPTIONS)
                        },
                        onEpisodeClicked = { episodeId, podcastId ->
                            navigator.navigate(
                                EpisodeDetails(episodeId, podcastId),
                            )
                        },
                        onEpisodePlayClicked = viewModel::onEpisodePlayClicked,
                        onEpisodePauseClicked = viewModel::onEpisodePauseClicked,
                        onEpisodeAddToQueueClicked = viewModel::onEpisodeAddToQueueClicked,
                        onEpisodeRemoveFromQueueClicked = viewModel::onEpisodeRemoveFromQueueClicked,
                        onEpisodeDownloadClicked = viewModel::onEpisodeDownloadClicked,
                        onEpisodeRemoveDownloadClicked = viewModel::onEpisodeRemoveDownloadClicked,
                        onEpisodeCancelDownloadClicked = viewModel::onEpisodeCancelDownloadClicked,
                        onEpisodePlayedClicked = viewModel::onEpisodePlayedClicked,
                        onEpisodeNotPlayedClicked = viewModel::onEpisodeNotPlayedClicked,
                        onEpisodeFavoriteClicked = viewModel::onEpisodeMarkFavorite,
                        onEpisodeNotFavoriteClicked = viewModel::onEpisodeMarkNotFavorite,
                        onNextPageRequested = viewModel::onNextPageRequested,
                        onYearEndReviewClicked = { year ->
                            navigator.navigate(YearEndReview(year))
                        },
                        onRefresh = viewModel::onRefresh,
                        modifier =
                            Modifier
                                .background(MaterialTheme.colorScheme.background),
                    )
                }

                entry<Explore>(
                    metadata = topLevelAnimationMetaData,
                ) {
                    val viewModel = koinViewModel<ExploreViewModel>()
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    ExploreScreen(
                        state = state,
                        onBottomBarOffsetFractionChanged = { fraction ->
                            bottomBarOffsetFraction = fraction
                        },
                        onSettingsClicked = { navigator.navigate(Settings) },
                        onPodcastClicked = { podcastId ->
                            navigator.navigate(
                                PodcastDetails(podcastId, true),
                            )
                        },
                        onSearchClicked = { navigator.navigate(Search) },
                        onLanguageClicked = viewModel::onLanguageClicked,
                        onCategoryClicked = viewModel::onCategoryClicked,
                        onRefresh = viewModel::onRefresh,
                        modifier =
                            Modifier
                                .background(MaterialTheme.colorScheme.background),
                    )
                }

                entry<Library>(
                    metadata = topLevelAnimationMetaData,
                ) { args ->
                    val viewModel =
                        koinViewModel<LibraryViewModel>(
                            parameters = { parametersOf(args.initialTab) },
                        )
                    LaunchedEffect(pendingLibraryTabRequest) {
                        pendingLibraryTabRequest?.let { request ->
                            viewModel.onTabSelected(request.tab)
                            pendingLibraryTabRequest = null
                        }
                    }
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    LibraryScreen(
                        state = state,
                        onBottomBarOffsetFractionChanged = { fraction ->
                            bottomBarOffsetFraction = fraction
                        },
                        onSettingsClicked = { navigator.navigate(Settings) },
                        onTabSelected = viewModel::onTabSelected,
                        onPodcastClicked = { podcastId ->
                            navigator.navigate(
                                PodcastDetails(podcastId, false),
                            )
                        },
                        onEpisodeClicked = { episodeId, podcastId ->
                            navigator.navigate(
                                EpisodeDetails(episodeId, podcastId),
                            )
                        },
                        onEpisodePlayClicked = viewModel::onEpisodePlayClicked,
                        onEpisodePauseClicked = viewModel::onEpisodePauseClicked,
                        onEpisodeAddToQueueClicked = viewModel::onEpisodeAddToQueueClicked,
                        onEpisodeRemoveFromQueueClicked = viewModel::onEpisodeRemoveFromQueueClicked,
                        onEpisodeDownloadClicked = viewModel::onEpisodeDownloadClicked,
                        onEpisodeRemoveDownloadClicked = viewModel::onEpisodeRemoveDownloadClicked,
                        onEpisodeCancelDownloadClicked = viewModel::onEpisodeCancelDownloadClicked,
                        onEpisodePlayedClicked = viewModel::onEpisodePlayedClicked,
                        onEpisodeNotPlayedClicked = viewModel::onEpisodeNotPlayedClicked,
                        onEpisodeFavoriteClicked = viewModel::onEpisodeMarkFavorite,
                        onEpisodeNotFavoriteClicked = viewModel::onEpisodeMarkNotFavorite,
                        onEpisodesRearranged = viewModel::onEpisodeRearrangementRequested,
                        onEpisodesSortRequested = viewModel::onEpisodesSortRequested,
                        modifier =
                            Modifier
                                .background(MaterialTheme.colorScheme.background),
                    )
                }

                entry<Search> {
                    val viewModel = koinViewModel<SearchViewModel>()
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    SearchScreen(
                        state = state,
                        onBack = { navigator.goBack() },
                        onPodcastClicked = { podcastId ->
                            navigator.navigate(
                                PodcastDetails(podcastId, true),
                            )
                        },
                        onSearchTermUpdated = viewModel::onSearchTermUpdated,
                        onSearchRequested = viewModel::search,
                        onSearchCleared = viewModel::clearSearch,
                        modifier =
                            Modifier
                                .screen(),
                    )
                }

                entry<ImportSubscriptions> {
                    val viewModel =
                        viewModel<ImportSubscriptionsViewModel>(
                            factory = ImportSubscriptionsViewModel.factory(),
                        )
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    ImportSubscriptionsScreen(
                        viewState = state,
                        onSubscriptionsDataFilePicked = viewModel::onSubscriptionDataFilePicked,
                        onSubscribeAllPodcasts = viewModel::subscribeAllPodcasts,
                        onSuggestionAccepted = viewModel::onSuggestionAccepted,
                        onBack = { navigator.goBack() },
                        modifier =
                            Modifier
                                .screen(),
                    )
                }

                entry<EpisodeDetails> { args ->
                    val viewModel =
                        koinViewModel<EpisodeDetailsViewModel>(
                            parameters = { parametersOf(args.episodeId, args.podcastId) },
                        )
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    EpisodeDetailsScreen(
                        state = state,
                        onBottomBarOffsetFractionChanged = { fraction ->
                            bottomBarOffsetFraction = fraction
                        },
                        onBack = { navigator.goBack() },
                        onPodcastNameClicked = { podcastId ->
                            navigator.navigate(
                                PodcastDetails(podcastId, false),
                            )
                        },
                        onEpisodePlayClicked = viewModel::onEpisodePlayClicked,
                        onEpisodePauseClicked = viewModel::onEpisodePauseClicked,
                        onEpisodeAddToQueueClicked = viewModel::onEpisodeAddToQueueClicked,
                        onEpisodeRemoveFromQueueClicked = viewModel::onEpisodeRemoveFromQueueClicked,
                        onEpisodeDownloadClicked = viewModel::onEpisodeDownloadClicked,
                        onEpisodeRemoveDownloadClicked = viewModel::onEpisodeRemoveDownloadClicked,
                        onEpisodeCancelDownloadClicked = viewModel::onEpisodeCancelDownloadClicked,
                        onEpisodePlayedClicked = viewModel::onEpisodePlayedClicked,
                        onEpisodeNotPlayedClicked = viewModel::onEpisodeNotPlayedClicked,
                        onEpisodeFavoriteClicked = viewModel::onEpisodeMarkFavorite,
                        onEpisodeNotFavoriteClicked = viewModel::onEpisodeMarkNotFavorite,
                        modifier =
                            Modifier
                                .background(MaterialTheme.colorScheme.background),
                    )
                }

                entry<PodcastDetails> { args ->
                    val viewModel =
                        koinViewModel<PodcastDetailsViewModel>(
                            parameters = { parametersOf(args.refreshPodcast, args.podcastId) },
                        )
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    PodcastDetailsScreen(
                        state = state,
                        onBottomBarOffsetFractionChanged = { fraction ->
                            bottomBarOffsetFraction = fraction
                        },
                        onBack = { navigator.goBack() },
                        onSubscribeClicked = viewModel::onSubscribeClicked,
                        onUnsubscribeClicked = viewModel::onUnsubscribeClicked,
                        toggleAutoDownloadClicked = viewModel::toggleAutoDownloadClicked,
                        toggleAutoAddToQueueClicked = viewModel::toggleAutoAddToQueueClicked,
                        toggleShowCompletedEpisodesClicked = viewModel::toggleShowCompletedEpisodes,
                        onEpisodeClicked = { episodeId, podcastId ->
                            navigator.navigate(
                                EpisodeDetails(episodeId, podcastId),
                            )
                        },
                        onEpisodeSelectionChanged = viewModel::onEpisodeSelectionChanged,
                        onEpisodePlayClicked = viewModel::onEpisodePlayClicked,
                        onEpisodePauseClicked = viewModel::onEpisodePauseClicked,
                        onEpisodeAddToQueueClicked = viewModel::onEpisodeAddToQueueClicked,
                        onEpisodeRemoveFromQueueClicked = viewModel::onEpisodeRemoveFromQueueClicked,
                        onEpisodeDownloadClicked = viewModel::onEpisodeDownloadClicked,
                        onEpisodeRemoveDownloadClicked = viewModel::onEpisodeRemoveDownloadClicked,
                        onEpisodeCancelDownloadClicked = viewModel::onEpisodeCancelDownloadClicked,
                        onEpisodePlayedClicked = viewModel::onEpisodePlayedClicked,
                        onEpisodeNotPlayedClicked = viewModel::onEpisodeNotPlayedClicked,
                        onEpisodeFavoriteClicked = viewModel::onEpisodeMarkFavorite,
                        onEpisodeNotFavoriteClicked = viewModel::onEpisodeMarkNotFavorite,
                        onEpisodeSortOrderClicked = viewModel::onSortOrderClicked,
                        onSelectAllEpisodesClicked = viewModel::onSelectAllEpisodes,
                        onUnselectAllEpisodesClicked = viewModel::onUnselectAllEpisodes,
                        onMarkSelectedEpisodesAsPlayed = viewModel::onMarkSelectedAsPlayed,
                        onMarkSelectedEpisodesAsNotPlayed = viewModel::onMarkSelectedAsNotPlayed,
                        onNextPageRequested = viewModel::onNextPageRequested,
                        onLoadOlderEpisodesRequested = viewModel::onLoadOlderEpisodesRequested,
                        onSearchTermUpdated = viewModel::onSearchTermUpdated,
                        modifier =
                            Modifier
                                .background(MaterialTheme.colorScheme.background),
                    )
                }

                entry<Settings> {
                    val viewModel = koinViewModel<SettingsViewModel>()
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    SettingsScreen(
                        state = state,
                        onBack = { navigator.goBack() },
                        toggleAutoPlayNextInQueue = viewModel::toggleAutoPlayNextInQueue,
                        onFetchRequested = viewModel::fetch,
                        onRemoveCompletedAfterSelected = viewModel::setRemoveCompletedAfter,
                        onRemoveUnfinishedAfterSelected = viewModel::setRemoveUnfinishedAfter,
                        onVersionClicked = viewModel::onVersionClicked,
                        onBackupRestoreClicked = { navigator.navigate(BackupRestore) },
                        toggleShouldDownloadOnWifiOnly = viewModel::toggleShouldDownloadOnWifiOnly,
                        toggleRemoveFavoritesWhenAutoRemoving = viewModel::toggleRemoveFavoritesWhenAutoRemoving,
                        onAddWidgetClicked = {
                            coroutineScope.launch {
                                context.addWidget()
                            }
                        },
                        modifier =
                            Modifier
                                .screen(),
                    )
                }

                entry<YearEndReview> { args ->
                    ScreenEventListener(
                        onStart = {
                            canShowPlayer = false
                            canShowBottomNav = false
                        },
                        onStop = {
                            canShowPlayer = true
                            canShowBottomNav = true
                        },
                    )
                    val viewmodel =
                        koinViewModel<YearEndReviewViewModel>(
                            parameters = { parametersOf(args.year) },
                        )
                    val state by viewmodel.state.collectAsStateWithLifecycle()

                    YearEndReviewScreen(
                        state = state,
                        onBack = { navigator.goBack() },
                        onNextPage = viewmodel::onNextPage,
                        onPreviousPage = viewmodel::onPreviousPage,
                    )
                }

                entry<BackupRestore> {
                    ScreenEventListener(
                        onStart = {
                            canShowPlayer = false
                            canShowBottomNav = false
                        },
                        onStop = {
                            canShowPlayer = true
                            canShowBottomNav = true
                        },
                    )
                    val viewmodel =
                        viewModel<BackupRestoreViewModel>(
                            factory = BackupRestoreViewModel.factory(),
                        )
                    val state by viewmodel.state.collectAsStateWithLifecycle()

                    BackupRestoreScreen(
                        state = state,
                        onRestoreFilePicked = viewmodel::onRestoreFilePicked,
                        onBackupFilePicked = viewmodel::onBackupFilePicked,
                        onBack = navigator::goBack,
                        modifier =
                            Modifier
                                .screen(),
                    )
                }
            }

        CompositionLocalProvider(LocalBottomDockPadding provides dockBottomPadding) {
            Box(modifier = modifier.fillMaxSize()) {
                NavDisplay(
                    backStack = navigator.backstack,
                    entryProvider = entryProvider,
                    onBack = { navigator.goBack() },
                    entryDecorators =
                        listOf(
                            rememberSaveableStateHolderNavEntryDecorator(),
                            rememberViewModelStoreNavEntryDecorator(),
                        ),
                )

                if (sheetExpandProgress != 0f) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.5f.times(sheetExpandProgress)))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { expandOrCollapsePlayer(expand = false) },
                                ),
                    )
                }
                BottomSheet(
                    state = bottomSheetState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (bottomSheetVisible) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            PlayerScreen(
                                expandProgress = sheetExpandProgress,
                                state = playerState,
                                navBarFootprint = effectiveNavBarFootprintDp,
                                bottomBarOffsetFraction = bottomBarOffsetFraction,
                                navigationBarsBottomPadding = navigationBarsBottomPadding,
                                miniPlayerPeekHeight = miniPlayerPeekHeightDp,
                                showShareChooser = showPlayerShareChooser,
                                onNotExpandedHeightKnown = {
                                    miniPlayerPeekHeightPx = it
                                },
                                onCollapseClicked = {
                                    expandOrCollapsePlayer(expand = false)
                                },
                                onEpisodeTitleClicked = {
                                    expandOrCollapsePlayer(expand = false)
                                    val episodeId = playerState.episodeId
                                    val podcastId = playerState.podcastId
                                    if (episodeId != null && podcastId != null) {
                                        navigator.navigate(
                                            EpisodeDetails(episodeId, podcastId),
                                        )
                                    }
                                },
                                onPodcastNameClicked = {
                                    expandOrCollapsePlayer(expand = false)
                                    val id = playerState.podcastId
                                    if (id != null) {
                                        navigator.navigate(
                                            PodcastDetails(id, false),
                                        )
                                    }
                                },
                                onGoToQueueClicked = {
                                    expandOrCollapsePlayer(expand = false)
                                    navigateToLibrary(LibraryTab.QUEUE)
                                },
                                onShareClicked = playerViewModel::onShareClicked,
                                onDismissShareChooser = { showPlayerShareChooser = false },
                                onReplayClicked = playerViewModel::onReplayRequested,
                                onPauseClicked = playerViewModel::onPauseClicked,
                                onPlayClicked = playerViewModel::onPlayClicked,
                                onSkipClicked = playerViewModel::onSkipRequested,
                                onSeekValueChange = playerViewModel::onSeekRequested,
                                onPlaybackSpeedSet = playerViewModel::onSpeedChangeRequested,
                                onToggleTrimSilence = playerViewModel::toggleTrimSilence,
                                onTimerDecrement = playerViewModel::onSleepTimerDecreaseRequested,
                                onTimerIncrement = playerViewModel::onSleepTimerIncreaseRequested,
                                onTimerCanceled = playerViewModel::onSleepTimerCancelRequested,
                                onEndOfEpisodeTimerSet = playerViewModel::onSleepTimerEndOfEpisodeRequested,
                                onCustomTimerSet = playerViewModel::onSleepTimerCustomRequested,
                                onNotExpandedPlayerClicked = {
                                    expandOrCollapsePlayer(expand = true)
                                },
                                onFavoriteClicked = playerViewModel::onFavoriteClicked,
                                onNotFavoriteClicked = playerViewModel::onNotFavoriteClicked,
                            )
                        }
                    }
                }
                BackHandler(sheetExpandProgress == 1f) {
                    expandOrCollapsePlayer(false)
                }
                val snackbarBottomPadding =
                    resolveSnackbarBottomPadding(
                        dockBottomPadding = dockBottomPadding,
                        expandedNavigationBarsBottomPadding = navigationBarsBottomPadding,
                        sheetExpandProgress = sheetExpandProgress,
                    )
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = snackbarBottomPadding),
                )
            }
        }
    }
}

@Composable
private fun BottomNavBar(
    hasMiniPlayer: Boolean,
    bottomBarOffsetFraction: Float = 0f,
    dockGap: Dp,
    selectedNavDestination: Route?,
    onHomeTabClicked: () -> Unit,
    onExploreClicked: () -> Unit,
    onLibraryClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val topCornerRadius =
        if (hasMiniPlayer) {
            lerp(0.dp, DockCornerRadius, bottomBarOffsetFraction.coerceIn(0f, 1f))
        } else {
            DockCornerRadius
        }
    val navBarShape =
        RoundedCornerShape(
            topStart = topCornerRadius,
            topEnd = topCornerRadius,
            bottomStart = DockCornerRadius,
            bottomEnd = DockCornerRadius,
        )
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .clipDockShadowAtSeam(edge = DockSeamEdge.Top, gap = if (hasMiniPlayer) dockGap else 1000.dp)
                .dockShadow(shape = navBarShape),
        shape = navBarShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        NavigationBar(
            containerColor = Color.Transparent,
            windowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            BottomNavItem.entries.forEach { item ->
                val selected = selectedNavDestination == item.route
                NavBarItem(
                    icon = {
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.icon,
                            contentDescription = stringResource(id = item.labelRes),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(item.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    selected = selected,
                    onClick = {
                        when (item) {
                            BottomNavItem.HOME -> onHomeTabClicked()
                            BottomNavItem.EXPLORE -> onExploreClicked()
                            BottomNavItem.LIBRARY -> onLibraryClicked()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun Modifier.screen() =
    background(MaterialTheme.colorScheme.background)
        .statusBarsPadding()
        .displayCutoutPadding()

private fun Navigator.navigateToMainDestination(to: BottomNavItem): Boolean {
    if (currentDestination == to.route) {
        return false
    }
    navigate(to.route)
    return true
}

private data class LibraryTabRequest(
    val id: Int,
    val tab: LibraryTab,
)

private val topLevelAnimationMetaData: Map<String, Any>
    get() =
        NavDisplay.transitionSpec {
            EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished
        } +
            NavDisplay.popTransitionSpec {
                EnterTransition.None togetherWith
                    fadeOut(tween(300))
            } +
            NavDisplay.predictivePopTransitionSpec {
                EnterTransition.None togetherWith
                    fadeOut(tween(300))
            }
