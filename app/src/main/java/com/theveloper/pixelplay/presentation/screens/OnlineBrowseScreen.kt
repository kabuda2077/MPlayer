package com.theveloper.pixelplay.presentation.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dataset
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import com.theveloper.pixelplay.R
import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.model.RecommendationPage
import com.theveloper.pixelplay.data.model.RecommendationSection
import com.theveloper.pixelplay.data.model.RecommendationSectionKind
import com.theveloper.pixelplay.data.model.RecommendationSongItem
import com.theveloper.pixelplay.data.model.RemoteChartReference
import com.theveloper.pixelplay.data.model.RemotePlaylistReference
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import com.theveloper.pixelplay.presentation.components.LibraryHeaderHorizontalPadding
import com.theveloper.pixelplay.presentation.components.LibraryHeaderScaffold
import com.theveloper.pixelplay.presentation.components.MiniPlayerHeight
import com.theveloper.pixelplay.presentation.components.ShimmerBox
import com.theveloper.pixelplay.data.model.OnlineSongMapper
import com.theveloper.pixelplay.presentation.components.SmartImage
import com.theveloper.pixelplay.presentation.components.SmartImageGridTargetSize
import com.theveloper.pixelplay.presentation.components.SmartImageHeroTargetSize
import com.theveloper.pixelplay.presentation.components.UniformMediaGridCard
import com.theveloper.pixelplay.presentation.components.resolveMainScreenBottomGradientHeight
import com.theveloper.pixelplay.presentation.navigation.Screen
import com.theveloper.pixelplay.presentation.navigation.navigateSafely
import com.theveloper.pixelplay.presentation.online.OnlineBrowseViewModel
import com.theveloper.pixelplay.presentation.viewmodel.ColorSchemePair
import com.theveloper.pixelplay.presentation.viewmodel.PlayerViewModel
import com.theveloper.pixelplay.presentation.viewmodel.ThemeStateHolder
import com.theveloper.pixelplay.ui.theme.GoogleSansRounded
import com.theveloper.pixelplay.ui.theme.LocalPixelPlayDarkTheme
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineBrowseScreen(
    navController: NavController,
    paddingValues: PaddingValues,
    playerViewModel: PlayerViewModel,
    viewModel: OnlineBrowseViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val bottomGradientHeight = resolveMainScreenBottomGradientHeight(navBarCompactMode)
    val dm = LocalPixelPlayDarkTheme.current
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val headerColor = primaryContainer.copy(alpha = 0.4f)
    val gradient = Brush.verticalGradient(
        listOf(
            primaryContainer.copy(alpha = if (dm) 0.5f else 0.25f),
            Color.Transparent
        )
    )
    val surfaceLowest = MaterialTheme.colorScheme.surfaceContainerLowest
    val bottomGradientBrush = remember(surfaceLowest) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.2f to Color.Transparent,
                0.8f to surfaceLowest,
                1.0f to surfaceLowest
            )
        )
    }

    LibraryHeaderScaffold(
        gradientBrush = gradient,
        headerContainerColor = headerColor,
        searchBarVisible = false,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.online_browse_title),
                        modifier = Modifier.padding(start = 8.dp),
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 40.sp,
                        letterSpacing = 1.sp
                    )
                },
                actions = {
                    FilledIconButton(
                        modifier = Modifier.padding(end = 14.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        onClick = {
                            navController.navigateSafely(Screen.Settings.route)
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.rounded_settings_24),
                            contentDescription = stringResource(R.string.library_cd_open_settings)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        },
        bottomOverlay = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .height(bottomGradientHeight)
                    .background(brush = bottomGradientBrush)
            )
        }
    ) {
        Crossfade(
            targetState = Pair(state.isLoading && state.pages.isEmpty(), state.pages.isEmpty() && state.error != null),
            label = "browse_crossfade"
        ) { (showShimmer, showError) ->
            when {
                showShimmer -> {
                    OnlineBrowseShimmer(paddingValues)
                }
                showError -> {
                    OnlineBrowseError(message = state.error.orEmpty(), onRetry = { viewModel.refresh(true) })
                }
                else -> {
                    RecommendationPageContent(
                        pages = state.pages,
                        loadingPlatforms = state.loadingPlatforms,
                        platformErrors = state.platformErrors,
                        loadingPlayTileKey = state.loadingPlayTileKey,
                        onRetry = { viewModel.refresh(true) },
                        onPlayPlaylist = { playlist, tileKey ->
                            viewModel.playPlaylist(playlist, tileKey, playerViewModel)
                        },
                        onPlayDailyShuffle = {
                            viewModel.playDailyMixShuffled(playerViewModel)
                        },
                        navController = navController,
                        playerViewModel = playerViewModel,
                        paddingValues = paddingValues
                    )
                }
            }
        }
    }
}

@Composable
private fun OnlineBrowseShimmer(paddingValues: PaddingValues) {
    val bottomContentPadding = paddingValues.calculateBottomPadding() + MiniPlayerHeight + 36.dp
    val heroShape = remember {
        AbsoluteSmoothCornerShape(
            cornerRadiusTL = 20.dp,
            smoothnessAsPercentTL = 60,
            cornerRadiusTR = 20.dp,
            smoothnessAsPercentTR = 60,
            cornerRadiusBL = 20.dp,
            smoothnessAsPercentBL = 60,
            cornerRadiusBR = 20.dp,
            smoothnessAsPercentBR = 60
        )
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 14.dp,
                end = 14.dp,
                top = 8.dp,
                bottom = bottomContentPadding
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Action bar shimmer: Left capsule button (120x42), Right segmented pair (42x42 each)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShimmerBox(
                modifier = Modifier
                    .width(120.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(26.dp))
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ShimmerBox(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp, topEnd = 8.dp, bottomEnd = 8.dp))
                )
                ShimmerBox(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 26.dp, bottomEnd = 26.dp))
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Daily Hero Card Shimmer (160dp)
        ShimmerBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(heroShape)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Section Title Shimmer
        ShimmerBox(
            modifier = Modifier
                .width(100.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(6.dp))
        )

        // Playlists Grid Shimmer (Figure 2 style)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShimmerBox(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(0.85f)
                    .clip(RoundedCornerShape(20.dp))
            )
            ShimmerBox(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(0.85f)
                    .clip(RoundedCornerShape(20.dp))
            )
        }
    }
}

private sealed interface RecommendationTile {
    val key: String
}

private data class SectionTile(
    val page: RecommendationPage,
    val section: RecommendationSection
) : RecommendationTile {
    override val key: String = "section_${page.platform.name}_${section.id}"
}

private data class PlaylistTile(
    val page: RecommendationPage,
    val playlist: RemotePlaylistReference
) : RecommendationTile {
    override val key: String = "playlist_${page.platform.name}_${playlist.remoteId}"
}

private data class PendingDailyTile(
    val platform: OnlineBrowsePlatform,
    val failed: Boolean
) : RecommendationTile {
    override val key: String = "daily_pending_${platform.name}"
}

@Composable
private fun RecommendationPageContent(
    pages: List<RecommendationPage>,
    loadingPlatforms: Set<OnlineBrowsePlatform>,
    platformErrors: Map<OnlineBrowsePlatform, String>,
    loadingPlayTileKey: String?,
    onRetry: () -> Unit,
    onPlayPlaylist: (RemotePlaylistReference, String) -> Unit,
    onPlayDailyShuffle: () -> Unit,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    paddingValues: PaddingValues
) {
    var selectedPlatformFilter by rememberSaveable { mutableStateOf<OnlineBrowsePlatform?>(null) }

    val allDailyTiles = remember(pages, loadingPlatforms, platformErrors) {
        buildList<RecommendationTile> {
            pages.forEach { page ->
                page.sections
                    .filter { it.kind == RecommendationSectionKind.DAILY_SONGS }
                    .filter { it.items.any { item -> item is RecommendationSongItem } }
                    .forEach { add(SectionTile(page, it)) }

                // QQ's Daily 30 is returned by Home Feed as a playlist card
                page.sections
                    .flatMap { it.items }
                    .filterIsInstance<RemotePlaylistReference>()
                    .filter(::isQqDaily30)
                    .forEach { add(PlaylistTile(page, it)) }
            }
            OnlineBrowsePlatform.entries.forEach { platform ->
                val hasDailyTile = any { tile ->
                    when (tile) {
                        is SectionTile -> tile.page.platform == platform
                        is PlaylistTile -> tile.page.platform == platform
                        is PendingDailyTile -> tile.platform == platform
                    }
                }
                if (!hasDailyTile && (platform in loadingPlatforms || platform in platformErrors)) {
                    add(PendingDailyTile(platform, failed = platform in platformErrors))
                }
            }
        }.distinctBy { it.key }.sortedBy { tile ->
            when (tile) {
                is SectionTile -> tile.page.platform.ordinal
                is PlaylistTile -> tile.page.platform.ordinal
                is PendingDailyTile -> tile.platform.ordinal
            }
        }
    }

    val allPlaylistTiles = remember(pages) {
        buildList<RecommendationTile> {
            OnlineBrowsePlatform.entries.forEach { platform ->
                pages.filter { it.platform == platform }.forEach { page ->
                    page.sections
                        .filter { it.kind == RecommendationSectionKind.NEW_SONGS }
                        .filter { it.items.any { item -> item is RecommendationSongItem } }
                        .forEach { add(SectionTile(page, it)) }
                }

                pages.flatMap { page ->
                    page.sections.flatMap { section ->
                        section.items
                            .filterIsInstance<RemotePlaylistReference>()
                            .filter { it.platform == platform && !isQqDaily30(it) }
                            .map { PlaylistTile(page, it) }
                    }
                }
                    .distinctBy { it.playlist.remoteId }
                    .take(5)
                    .forEach { add(it) }
            }
        }.distinctBy { it.key }.take(10)
    }

    val allCharts = remember(pages) {
        pages.flatMap { page ->
            page.sections.flatMap { section ->
                section.items.filterIsInstance<RemoteChartReference>().map { page to it }
            }
        }.distinctBy { "${it.first.platform.name}_${it.second.remoteId}" }
    }

    // Platform filtering
    val dailyTiles = remember(allDailyTiles, selectedPlatformFilter) {
        if (selectedPlatformFilter == null) allDailyTiles
        else allDailyTiles.filter { tile ->
            when (tile) {
                is SectionTile -> tile.page.platform == selectedPlatformFilter
                is PlaylistTile -> tile.playlist.platform == selectedPlatformFilter
                is PendingDailyTile -> tile.platform == selectedPlatformFilter
            }
        }
    }

    val playlistTiles = remember(allPlaylistTiles, selectedPlatformFilter) {
        if (selectedPlatformFilter == null) allPlaylistTiles
        else allPlaylistTiles.filter { tile ->
            when (tile) {
                is SectionTile -> tile.page.platform == selectedPlatformFilter
                is PlaylistTile -> tile.playlist.platform == selectedPlatformFilter
                is PendingDailyTile -> tile.platform == selectedPlatformFilter
            }
        }
    }

    val charts = remember(allCharts, selectedPlatformFilter) {
        if (selectedPlatformFilter == null) allCharts
        else allCharts.filter { it.first.platform == selectedPlatformFilter }
    }

    val bottomContentPadding = paddingValues.calculateBottomPadding() + MiniPlayerHeight + 36.dp
    val chunkedPlaylistTiles = remember(playlistTiles) { playlistTiles.chunked(2) }
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        // 0. Action & Filter Row (Aligned with LibraryActionRow layout)
        OnlineActionBar(
            onShuffleClick = onPlayDailyShuffle,
            selectedPlatform = selectedPlatformFilter,
            onPlatformSelect = { selectedPlatformFilter = it },
            onRefresh = onRetry,
            isRefreshing = loadingPlatforms.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = 6.dp,
                    start = 10.dp,
                    end = 10.dp
                )
                .heightIn(min = 56.dp)
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Daily Recommendation Banner Carousel (Card format, swipe to switch platforms, no title)
                if (dailyTiles.isNotEmpty()) {
                    item(key = "daily_section_pager") {
                        DailyRecommendationPager(
                            tiles = dailyTiles,
                            loadingPlayTileKey = loadingPlayTileKey,
                            themeStateHolder = playerViewModel.themeStateHolder,
                            onClick = { tile ->
                                if (tile is PendingDailyTile) onRetry()
                                else navigateToRecommendationTile(navController, tile)
                            },
                            onPlayClick = { tile ->
                                when (tile) {
                                    is SectionTile -> {
                                        val songs = tile.section.items.filterIsInstance<RecommendationSongItem>().map { it.transientSong }
                                        if (songs.isNotEmpty()) {
                                            playerViewModel.showAndPlayTransientSong(
                                                song = songs.first(),
                                                contextSongs = songs,
                                                queueName = tile.section.title
                                            )
                                        } else {
                                            navigateToRecommendationTile(navController, tile)
                                        }
                                    }
                                    is PlaylistTile -> {
                                        onPlayPlaylist(tile.playlist, tile.key)
                                    }
                                    is PendingDailyTile -> onRetry()
                                }
                            }
                        )
                    }
                }

                // 2. Playlists 2-Column Grid (Figure 2 Style AlbumGridItemRedesigned)
                if (playlistTiles.isNotEmpty()) {
                    item(key = "playlist_section_title") {
                        RecommendationSectionTitle("推荐歌单")
                    }
                    items(chunkedPlaylistTiles, key = { row -> "pl_row_${row.firstOrNull()?.key ?: row.hashCode()}" }) { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            row.forEach { entry ->
                                RecommendationTileCard(
                                    tile = entry,
                                    themeStateHolder = playerViewModel.themeStateHolder,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    navigateToRecommendationTile(navController, entry)
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                // 3. Ranked Charts (Full-width Horizontal Cards with Top 3)
                if (charts.isNotEmpty()) {
                    item(key = "charts_section_title") {
                        RecommendationSectionTitle("排行榜单")
                    }
                    items(charts, key = { (page, chart) -> "chart_${page.platform.name}_${chart.remoteId}" }) { (page, chart) ->
                        RecommendationChartCard(
                            chart = chart,
                            showPlatformBadge = true,
                            onClick = {
                                navController.navigateSafely(
                                    Screen.OnlineCollection.createRoute(
                                        kind = "chart",
                                        platform = page.platform.name,
                                        id = chart.remoteId,
                                        title = chart.title,
                                        coverUrl = chart.previewArtworkUris.firstOrNull() ?: chart.artworkUri
                                    )
                                )
                            }
                        )
                    }
                }
            }


        }
    }
}

@Composable
private fun OnlineActionBar(
    onShuffleClick: () -> Unit,
    selectedPlatform: OnlineBrowsePlatform?,
    onPlatformSelect: (OnlineBrowsePlatform?) -> Unit,
    onRefresh: () -> Unit,
    isRefreshing: Boolean = false,
    modifier: Modifier = Modifier
) {
    var showFilterMenu by remember { mutableStateOf(false) }
    var refreshRotation by remember { mutableFloatStateOf(0f) }
    val animatedRotation by animateFloatAsState(
        targetValue = refreshRotation,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "refresh_rotation"
    )

    val rotationAngle = if (isRefreshing) {
        val infiniteTransition = rememberInfiniteTransition(label = "refresh_infinite")
        val spinningAngle by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(1000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "refresh_spin"
        )
        spinningAngle
    } else {
        animatedRotation
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalButton(
            onClick = onShuffleClick,
            shape = RoundedCornerShape(26.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            ),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 6.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier.height(42.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.common_shuffle_play),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.common_shuffle),
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Option 2 Segmented Pair: [ Platform Cycle Toggle ] + [ Refresh ↻ ] (matching LibraryActionRow)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val tooltipText = when (selectedPlatform) {
                null -> "全部平台"
                OnlineBrowsePlatform.NETEASE -> "网易云音乐"
                OnlineBrowsePlatform.QQ -> "QQ 音乐"
            }

            FilledTonalIconButton(
                onClick = {
                    val nextPlatform = when (selectedPlatform) {
                        null -> OnlineBrowsePlatform.NETEASE
                        OnlineBrowsePlatform.NETEASE -> OnlineBrowsePlatform.QQ
                        OnlineBrowsePlatform.QQ -> null
                    }
                    onPlatformSelect(nextPlatform)
                },
                shape = RoundedCornerShape(
                    topStart = 26.dp,
                    bottomStart = 26.dp,
                    topEnd = 8.dp,
                    bottomEnd = 8.dp
                ),
                modifier = Modifier.size(42.dp)
            ) {
                when (selectedPlatform) {
                    null -> {
                        Icon(
                            imageVector = Icons.Rounded.Dataset,
                            contentDescription = tooltipText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    OnlineBrowsePlatform.NETEASE -> {
                        Icon(
                            painter = painterResource(R.drawable.netease_cloud_music_logo_icon_206716__1_),
                            contentDescription = tooltipText,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    OnlineBrowsePlatform.QQ -> {
                        Icon(
                            painter = painterResource(R.drawable.qq_music),
                            contentDescription = tooltipText,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            FilledTonalIconButton(
                onClick = {
                    refreshRotation += 360f
                    onRefresh()
                },
                shape = RoundedCornerShape(
                    topStart = 8.dp,
                    bottomStart = 8.dp,
                    topEnd = 26.dp,
                    bottomEnd = 26.dp
                ),
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "刷新内容",
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(rotationAngle)
                )
            }
        }
    }
}

private val EmptyDailyHeroColorSchemeFlow = MutableStateFlow<ColorSchemePair?>(null).asStateFlow()

private data class DailyHeroDateParts(
    val monthText: String,
    val dayText: String,
    val weekdayShort: String
)

private fun currentDailyHeroDateParts(): DailyHeroDateParts {
    val cal = Calendar.getInstance()
    val month = cal.get(Calendar.MONTH) + 1
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val weekday = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> "MON"
        Calendar.TUESDAY -> "TUE"
        Calendar.WEDNESDAY -> "WED"
        Calendar.THURSDAY -> "THU"
        Calendar.FRIDAY -> "FRI"
        Calendar.SATURDAY -> "SAT"
        else -> "SUN"
    }
    return DailyHeroDateParts(
        monthText = month.toString().padStart(2, '0'),
        dayText = day.toString().padStart(2, '0'),
        weekdayShort = weekday
    )
}

@Composable
private fun DailyRecommendationPager(
    tiles: List<RecommendationTile>,
    loadingPlayTileKey: String?,
    themeStateHolder: ThemeStateHolder,
    onClick: (RecommendationTile) -> Unit,
    onPlayClick: (RecommendationTile) -> Unit
) {
    if (tiles.isEmpty()) return

    val isLooping = tiles.size > 1
    val virtualMultiplier = 1000
    val pageCount = if (isLooping) tiles.size * virtualMultiplier else tiles.size
    val initialPage = if (isLooping) (virtualMultiplier / 2) * tiles.size else 0

    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { pageCount }
    )

    Box(
        modifier = Modifier.fillMaxWidth()
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
            pageSpacing = 12.dp
        ) { pageIndex ->
            val actualIndex = if (isLooping) pageIndex.mod(tiles.size) else pageIndex
            val tile = tiles.getOrNull(actualIndex) ?: return@HorizontalPager
            DailyHeroCard(
                tile = tile,
                isLoadingPlay = tile.key == loadingPlayTileKey,
                themeStateHolder = themeStateHolder,
                onClick = { onClick(tile) },
                onPlayClick = { onPlayClick(tile) }
            )
        }

        if (tiles.size > 1) {
            var indicatorVisible by remember { mutableStateOf(true) }

            LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress) {
                if (pagerState.isScrollInProgress) {
                    indicatorVisible = true
                } else {
                    indicatorVisible = true
                    delay(2000L)
                    indicatorVisible = false
                }
            }

            val indicatorAlpha by animateFloatAsState(
                targetValue = if (indicatorVisible) 1f else 0f,
                animationSpec = tween(durationMillis = 350),
                label = "indicator_alpha"
            )

            if (indicatorAlpha > 0f) {
                val currentActualIndex = pagerState.currentPage.mod(tiles.size)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                        .graphicsLayer { alpha = indicatorAlpha },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(tiles.size) { index ->
                        val isSelected = currentActualIndex == index
                        val width by animateDpAsState(
                            targetValue = if (isSelected) 18.dp else 6.dp,
                            animationSpec = tween(300),
                            label = "indicator_width"
                        )
                        val color = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .height(6.dp)
                                .width(width)
                                .clip(CircleShape)
                                .background(color)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyHeroCard(
    tile: RecommendationTile,
    isLoadingPlay: Boolean,
    themeStateHolder: ThemeStateHolder,
    onClick: () -> Unit,
    onPlayClick: () -> Unit
) {
    val artworkUri = when (tile) {
        is SectionTile -> tile.section.items.filterIsInstance<RecommendationSongItem>().firstOrNull()?.artworkUri
        is PlaylistTile -> tile.playlist.artworkUri
        is PendingDailyTile -> null
    }

    val platform = when (tile) {
        is SectionTile -> tile.page.platform
        is PlaylistTile -> tile.playlist.platform
        is PendingDailyTile -> tile.platform
    }

    val title = when (tile) {
        is SectionTile -> tile.section.title
        is PlaylistTile -> tile.playlist.title
        is PendingDailyTile -> if (tile.platform == OnlineBrowsePlatform.QQ) "每日30首" else "每日推荐"
    }

    val heroArtwork = remember(artworkUri) {
        OnlineSongMapper.upgradeArtworkUrlForHero(artworkUri)
    }

    val colorSchemeFlow = remember(heroArtwork, themeStateHolder) {
        if (!heroArtwork.isNullOrBlank()) {
            themeStateHolder.getAlbumColorSchemeFlow(heroArtwork)
        } else {
            EmptyDailyHeroColorSchemeFlow
        }
    }
    val albumColorSchemePair by colorSchemeFlow.collectAsStateWithLifecycle()
    val systemIsDark = LocalPixelPlayDarkTheme.current
    val currentMaterialColorScheme = MaterialTheme.colorScheme

    val extractedScheme = remember(albumColorSchemePair, systemIsDark) {
        albumColorSchemePair?.let { pair ->
            if (systemIsDark) pair.dark else pair.light
        }
    }

    val animatedContainerColor by animateColorAsState(
        targetValue = extractedScheme?.primaryContainer ?: currentMaterialColorScheme.surfaceContainerHigh,
        animationSpec = tween(durationMillis = 260),
        label = "dailyHeroContainerColor"
    )
    val animatedOnContainerColor by animateColorAsState(
        targetValue = extractedScheme?.onPrimaryContainer ?: currentMaterialColorScheme.onSurface,
        animationSpec = tween(durationMillis = 260),
        label = "dailyHeroOnContainerColor"
    )
    val animatedPlayBg by animateColorAsState(
        targetValue = extractedScheme?.primary ?: currentMaterialColorScheme.primary,
        animationSpec = tween(durationMillis = 260),
        label = "dailyHeroPlayBg"
    )
    val animatedPlayFg by animateColorAsState(
        targetValue = extractedScheme?.onPrimary ?: currentMaterialColorScheme.onPrimary,
        animationSpec = tween(durationMillis = 260),
        label = "dailyHeroPlayFg"
    )

    val gradientBrush = remember(animatedContainerColor) {
        Brush.horizontalGradient(
            colorStops = arrayOf(
                0.00f to animatedContainerColor,
                0.35f to animatedContainerColor,
                0.47f to animatedContainerColor.copy(alpha = 0.91f),
                0.60f to animatedContainerColor.copy(alpha = 0.62f),
                0.76f to animatedContainerColor.copy(alpha = 0.22f),
                0.94f to animatedContainerColor.copy(alpha = 0.00f)
            )
        )
    }

    val todayDate = remember { currentDailyHeroDateParts() }
    val heroShape = remember { AbsoluteSmoothCornerShape(20.dp, 60) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(164.dp)
            .clip(heroShape)
            .clickable(onClick = onClick),
        shape = heroShape,
        colors = CardDefaults.cardColors(
            containerColor = animatedContainerColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(animatedContainerColor)
        ) {
            if (!heroArtwork.isNullOrBlank()) {
                SmartImage(
                    model = heroArtwork,
                    contentDescription = null,
                    targetSize = SmartImageHeroTargetSize,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .fillMaxWidth(0.64f),
                    contentScale = ContentScale.Crop
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(gradientBrush)
            )

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth(0.68f)
                    .padding(start = 14.dp, top = 12.dp, end = 12.dp),
                horizontalAlignment = Alignment.Start
            ) {
                val tightLineHeightStyle = remember {
                    LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both
                    )
                }
                val noFontPaddingStyle = remember { PlatformTextStyle(includeFontPadding = false) }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(animatedOnContainerColor.copy(alpha = 0.12f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = platform.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = animatedOnContainerColor.copy(alpha = 0.88f),
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 26.sp,
                        lineHeight = 26.sp,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Black,
                        platformStyle = noFontPaddingStyle,
                        lineHeightStyle = tightLineHeightStyle
                    ),
                    color = animatedOnContainerColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val dateColor = animatedOnContainerColor.copy(alpha = 0.56f)
                Row(
                    modifier = Modifier.offset(x = 1.dp, y = (-3).dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = todayDate.monthText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            lineHeight = 18.sp,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Black,
                            platformStyle = noFontPaddingStyle,
                            lineHeightStyle = tightLineHeightStyle
                        ),
                        color = dateColor,
                        modifier = Modifier.alignByBaseline()
                    )
                    Text(
                        text = "/",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            lineHeight = 12.sp,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            platformStyle = noFontPaddingStyle,
                            lineHeightStyle = tightLineHeightStyle
                        ),
                        color = animatedOnContainerColor.copy(alpha = 0.42f),
                        modifier = Modifier
                            .alignByBaseline()
                            .padding(horizontal = 3.dp)
                    )
                    Text(
                        text = todayDate.dayText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            lineHeight = 18.sp,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Black,
                            platformStyle = noFontPaddingStyle,
                            lineHeightStyle = tightLineHeightStyle
                        ),
                        color = dateColor,
                        modifier = Modifier.alignByBaseline()
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = todayDate.weekdayShort,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            letterSpacing = 0.8.sp,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            platformStyle = noFontPaddingStyle,
                            lineHeightStyle = tightLineHeightStyle
                        ),
                        color = dateColor,
                        modifier = Modifier.alignByBaseline()
                    )
                }
            }

            if (tile !is PendingDailyTile) {
                FilledIconButton(
                    onClick = onPlayClick,
                    enabled = !isLoadingPlay,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 16.dp)
                        .size(44.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = animatedPlayBg,
                        contentColor = animatedPlayFg
                    ),
                    shape = CircleShape
                ) {
                    if (isLoadingPlay) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = animatedPlayFg,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "立即播放",
                            modifier = Modifier.size(25.dp)
                        )
                    }
                }
            } else if (tile.failed) {
                Text(
                    text = "加载失败，点击重试",
                    style = MaterialTheme.typography.labelMedium,
                    color = currentMaterialColorScheme.error,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                )
            }
        }
    }
}

private fun isQqDaily30(playlist: RemotePlaylistReference): Boolean =
    playlist.platform == OnlineBrowsePlatform.QQ && playlist.title.contains("每日30")

private fun navigateToRecommendationTile(
    navController: NavController,
    tile: RecommendationTile
) {
    when (tile) {
        is PendingDailyTile -> Unit
        is SectionTile -> {
            val cover = tile.section.items.filterIsInstance<RecommendationSongItem>().firstOrNull()?.artworkUri
            navController.navigateSafely(
                Screen.OnlineCollection.createRoute(
                    kind = "section",
                    platform = tile.page.platform.name,
                    id = tile.section.id,
                    title = tile.section.title,
                    coverUrl = cover
                )
            )
        }
        is PlaylistTile -> navController.navigateSafely(
            Screen.OnlineCollection.createRoute(
                kind = "playlist",
                platform = tile.page.platform.name,
                id = tile.playlist.remoteId,
                title = tile.playlist.title,
                coverUrl = tile.playlist.artworkUri
            )
        )
    }
}

/**
 * Figure 2 Style Playlist Grid Card (Modeled after AlbumGridItemRedesigned)
 */
@Composable
private fun RecommendationTileCard(
    tile: RecommendationTile,
    themeStateHolder: com.theveloper.pixelplay.presentation.viewmodel.ThemeStateHolder,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val artworkUri = when (tile) {
        is SectionTile -> tile.section.items.filterIsInstance<RecommendationSongItem>().firstOrNull()?.artworkUri
        is PlaylistTile -> tile.playlist.artworkUri
        is PendingDailyTile -> null
    }

    val title = when (tile) {
        is SectionTile -> tile.section.title
        is PlaylistTile -> tile.playlist.title
        is PendingDailyTile -> ""
    }

    val platform = when (tile) {
        is SectionTile -> tile.page.platform
        is PlaylistTile -> tile.playlist.platform
        is PendingDailyTile -> tile.platform
    }

    val songCountText = when (tile) {
        is SectionTile -> "${tile.section.items.size} 首歌曲"
        is PlaylistTile -> if (tile.playlist.songCount > 0) "${tile.playlist.songCount} 首歌曲" else "精选歌单"
        is PendingDailyTile -> ""
    }

    UniformMediaGridCard(
        title = title,
        subtitle = songCountText,
        artworkUri = artworkUri,
        themeStateHolder = themeStateHolder,
        onClick = onClick,
        modifier = modifier,
        topStartBadge = {
            PlatformBadge(
                platform = platform,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            )
        }
    )
}

@Composable
private fun RecommendationSectionTitle(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold
        ),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(top = 4.dp, bottom = 0.dp)
    )
}

@Composable
private fun RecommendationChartCard(
    chart: RemoteChartReference,
    modifier: Modifier = Modifier,
    showPlatformBadge: Boolean = true,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Left: Chart Cover Art (90x90 dp)
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .clip(RoundedCornerShape(14.dp))
            ) {
                val coverUrl = remember(chart.previewArtworkUris, chart.artworkUri) {
                    OnlineSongMapper.normalizeArtworkUrl(chart.previewArtworkUris.firstOrNull() ?: chart.artworkUri)
                }
                if (!coverUrl.isNullOrBlank()) {
                    SmartImage(
                        model = coverUrl,
                        contentDescription = chart.title,
                        targetSize = SmartImageGridTargetSize,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Dark gradient overlay at bottom
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))
                            )
                        )
                )

                Text(
                    text = chart.title,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (showPlatformBadge) {
                    PlatformBadge(
                        platform = chart.platform,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                    )
                }
            }

            // Right: Top 3 Tracks
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (chart.previewTracks.isNotEmpty()) {
                    chart.previewTracks.take(3).forEachIndexed { index, track ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Black
                                ),
                                color = if (index == 0) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.width(18.dp)
                            )
                            val onSurfaceColor = MaterialTheme.colorScheme.onSurface
                            val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = onSurfaceColor)) {
                                        append(track.title)
                                    }
                                    if (track.artist.isNotBlank()) {
                                        withStyle(
                                            SpanStyle(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Normal,
                                                color = onSurfaceVariantColor
                                            )
                                        ) {
                                            append(" - ${track.artist}")
                                        }
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = chart.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "点击查看最新榜单热门曲目",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlatformBadge(platform: OnlineBrowsePlatform, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(platform.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun OnlineBrowseError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(message.ifBlank { "在线内容暂时无法加载" }, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onRetry) { Text("重试") }
    }
}
