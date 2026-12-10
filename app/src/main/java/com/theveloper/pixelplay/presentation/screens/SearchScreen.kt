@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.theveloper.pixelplay.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import com.theveloper.pixelplay.R
import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.model.OnlineSearchPlatform
import com.theveloper.pixelplay.data.model.OnlineSearchResultItem
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.data.model.TransientOnlineSong
import com.theveloper.pixelplay.presentation.components.LibraryHeaderScaffold
import com.theveloper.pixelplay.presentation.components.ExpressiveScrollBar
import com.theveloper.pixelplay.presentation.components.MiniPlayerHeight
import com.theveloper.pixelplay.presentation.components.OnlineSongActionsSheet
import com.theveloper.pixelplay.presentation.components.PlaylistBottomSheet
import com.theveloper.pixelplay.presentation.components.SmartImage
import com.theveloper.pixelplay.presentation.components.SmartImageCompactListTargetSize
import com.theveloper.pixelplay.presentation.components.resolveMainScreenBottomGradientHeight
import com.theveloper.pixelplay.presentation.components.subcomps.EnhancedSongListItem
import com.theveloper.pixelplay.presentation.navigation.Screen
import com.theveloper.pixelplay.presentation.navigation.navigateSafely
import com.theveloper.pixelplay.presentation.online.EXPLORE_STYLE_CATEGORIES
import com.theveloper.pixelplay.presentation.online.ExploreCategoriesViewModel
import com.theveloper.pixelplay.presentation.online.ExploreCategorySpec
import com.theveloper.pixelplay.presentation.online.resolveExploreCategoryStyle
import com.theveloper.pixelplay.presentation.viewmodel.PlayerViewModel
import com.theveloper.pixelplay.presentation.viewmodel.PlaylistViewModel
import com.theveloper.pixelplay.ui.theme.GoogleSansRounded
import com.theveloper.pixelplay.ui.theme.LocalPixelPlayDarkTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

private data class SearchUiSlice(
    val onlineSearchResults: ImmutableList<OnlineSearchResultItem> = persistentListOf(),
    val onlineSearchPlatform: OnlineSearchPlatform = OnlineSearchPlatform.NETEASE,
    val onlineSearchLoading: Boolean = false,
    val canLoadMoreOnlineSearch: Boolean = false,
    val onlineSearchError: String? = null,
    val popularSearchTerms: ImmutableList<String> = persistentListOf(),
    val searchHistory: ImmutableList<String> = persistentListOf()
)

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
fun SearchScreen(
    paddingValues: PaddingValues,
    playerViewModel: PlayerViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    exploreCategoriesViewModel: ExploreCategoriesViewModel = hiltViewModel(),
    navController: NavController,
    onSearchBarActiveChange: (Boolean) -> Unit = {}
) {
    var searchQuery by rememberSaveable { mutableStateOf(playerViewModel.searchQuery) }
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val bottomGradientHeight = resolveMainScreenBottomGradientHeight(navBarCompactMode)
    val searchUiState by remember(playerViewModel) {
        playerViewModel.playerUiState
            .map { uiState ->
                SearchUiSlice(
                    onlineSearchResults = uiState.onlineSearchResults,
                    onlineSearchPlatform = uiState.onlineSearchPlatform,
                    onlineSearchLoading = uiState.onlineSearchLoading,
                    canLoadMoreOnlineSearch = uiState.canLoadMoreOnlineSearch,
                    onlineSearchError = uiState.onlineSearchError,
                    popularSearchTerms = uiState.popularSearchTerms,
                    searchHistory = uiState.searchHistory
                )
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = SearchUiSlice())
    val currentOnlinePlatform = searchUiState.onlineSearchPlatform
    val playerPlaybackSlice by remember(playerViewModel) {
        playerViewModel.stablePlayerState
            .map { it.currentSong?.id to it.isPlaying }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null to false)
    val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
    val exploreCovers by exploreCategoriesViewModel.coverMap.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchInputFocusRequester = remember { FocusRequester() }

    val explorePlatform = remember(currentOnlinePlatform) {
        if (currentOnlinePlatform == OnlineSearchPlatform.QQ) {
            OnlineBrowsePlatform.QQ
        } else {
            OnlineBrowsePlatform.NETEASE
        }
    }
    LaunchedEffect(explorePlatform) {
        exploreCategoriesViewModel.ensureCoversLoaded(explorePlatform)
    }

    LaunchedEffect(Unit) {
        onSearchBarActiveChange(false)
    }

    LaunchedEffect(playerViewModel, keyboardController) {
        playerViewModel.searchNavDoubleTapEvents.collect {
            delay(40L)
            searchInputFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    // Search debouncing and deduplication are centralized in SearchStateHolder.
    LaunchedEffect(searchQuery, currentOnlinePlatform) {
        playerViewModel.performSearch(searchQuery)
    }
    val onlineSearchResults = searchUiState.onlineSearchResults
    var selectedOnlineSongForActions by remember { mutableStateOf<TransientOnlineSong?>(null) }
    var materializedSongForPlaylist by remember { mutableStateOf<Song?>(null) }

    val dm = LocalPixelPlayDarkTheme.current

    val gradientColorsDark = listOf(
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
        Color.Transparent
    ).toImmutableList()

    val gradientColorsLight = listOf(
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f),
        Color.Transparent
    ).toImmutableList()

    val gradientColors = if (dm) gradientColorsDark else gradientColorsLight

    val gradientBrush = remember(gradientColors) {
        Brush.verticalGradient(colors = gradientColors)
    }
    val colorScheme = MaterialTheme.colorScheme
    val bottomGradientBrush = remember(colorScheme.surfaceContainerLowest) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.2f to Color.Transparent,
                0.8f to colorScheme.surfaceContainerLowest,
                1.0f to colorScheme.surfaceContainerLowest
            )
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            onSearchBarActiveChange(false)
        }
    }

    val headerContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)

    LibraryHeaderScaffold(
        gradientBrush = gradientBrush,
        headerContainerColor = headerContainerColor,
        searchBarVisible = false,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        modifier = Modifier.padding(start = 8.dp),
                        text = stringResource(R.string.nav_bar_search),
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
                        onClick = { navController.navigateSafely(Screen.Settings.route) }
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
        Column(modifier = Modifier.fillMaxSize()) {
            // Search input bar & platform switcher capsule
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SearchScreenSearchBar(
                    query = searchQuery,
                    onQueryChange = {
                        searchQuery = it
                        playerViewModel.updateSearchQuery(it)
                    },
                    onSearch = { query ->
                        keyboardController?.hide()
                        playerViewModel.recordSearchHistory(query)
                    },
                    onClear = {
                        searchQuery = ""
                        playerViewModel.updateSearchQuery("")
                    },
                    inputModifier = Modifier.focusRequester(searchInputFocusRequester),
                    modifier = Modifier.weight(1f)
                )

                SearchPlatformSwitcher(
                    currentPlatform = currentOnlinePlatform,
                    onPlatformSelected = { platform ->
                        playerViewModel.updateOnlineSearchPlatform(platform)
                    },
                    buttonColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            val searchListState = rememberLazyListState()
            val shouldLoadMore by remember {
                derivedStateOf {
                    val lastVisible = searchListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                    val total = searchListState.layoutInfo.totalItemsCount
                    total > 0 && lastVisible >= total - 3
                }
            }
            LaunchedEffect(
                shouldLoadMore,
                searchQuery,
                onlineSearchResults.size,
                searchUiState.onlineSearchLoading,
                searchUiState.canLoadMoreOnlineSearch
            ) {
                if (
                    shouldLoadMore &&
                    searchQuery.isNotBlank() &&
                    onlineSearchResults.isNotEmpty() &&
                    searchUiState.canLoadMoreOnlineSearch &&
                    !searchUiState.onlineSearchLoading
                ) {
                    playerViewModel.loadMoreOnlineSearchResults(searchQuery)
                }
            }

            val transientSongs = remember(onlineSearchResults) {
                onlineSearchResults.map { it.transientSong }
            }
            val queueName = remember(searchQuery) {
                searchQuery.trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { "Online Search: $it" }
                    ?: "Online Search"
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LazyColumn(
                    state = searchListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 0.dp,
                        bottom = MiniPlayerHeight + paddingValues.calculateBottomPadding() + 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                if (searchQuery.isBlank()) {
                    item(key = "search_start_content") {
                        SearchStartContent(
                            history = searchUiState.searchHistory,
                            suggestions = searchUiState.popularSearchTerms,
                            exploreCovers = exploreCovers,
                            onSuggestionClick = { suggestion ->
                                keyboardController?.hide()
                                searchQuery = suggestion
                                playerViewModel.updateSearchQuery(suggestion)
                                playerViewModel.recordSearchHistory(suggestion)
                            },
                            onDeleteHistoryItem = { query ->
                                playerViewModel.deleteSearchHistory(query)
                            },
                            onClearHistory = {
                                playerViewModel.clearSearchHistory()
                            },
                            onCategoryClick = { spec, resolvedTitle, resolvedSubtitle ->
                                navController.navigateSafely(
                                    Screen.OnlineCategoryPlaylists.createRoute(
                                        platform = explorePlatform.name,
                                        categoryKey = spec.key,
                                        title = resolvedTitle,
                                        subtitle = resolvedSubtitle
                                    )
                                )
                            }
                        )
                    }
                } else {
                    when {
                        searchUiState.onlineSearchLoading && onlineSearchResults.isEmpty() -> {
                            item(key = "search_online_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        }
                        searchUiState.onlineSearchError != null && onlineSearchResults.isEmpty() -> {
                            item(key = "search_online_error") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 48.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = searchUiState.onlineSearchError.orEmpty()
                                            .ifBlank { stringResource(R.string.search_online_error) },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                    FilledTonalButton(
                                        onClick = { playerViewModel.performSearch(searchQuery, force = true) },
                                        shape = CircleShape
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.auth_web_retry_action))
                                    }
                                }
                            }
                        }
                        onlineSearchResults.isEmpty() -> {
                            item(key = "search_online_empty") {
                                EmptySearchResults(
                                    searchQuery = searchQuery,
                                    colorScheme = MaterialTheme.colorScheme
                                )
                            }
                        }
                        else -> {
                            item(key = "search_online_top_spacer") {
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            itemsIndexed(
                                items = onlineSearchResults,
                                key = { index, item -> "online_${item.song.id}_${item.platform.name}_$index" },
                                contentType = { _, _ -> "online_search_song" }
                            ) { _, item ->
                                OnlineSearchResultRow(
                                    item = item,
                                    searchQuery = searchQuery,
                                    transientSongs = transientSongs,
                                    queueName = queueName,
                                    playerViewModel = playerViewModel,
                                    currentPlayingSongId = playerPlaybackSlice.first,
                                    isPlaying = playerPlaybackSlice.second,
                                    onSongMoreOptionsClick = { song -> selectedOnlineSongForActions = song }
                                )
                            }
                            if (searchUiState.onlineSearchLoading) {
                                item(key = "search_online_loading_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }

                if (searchQuery.isNotBlank()) {
                    ExpressiveScrollBar(
                        listState = searchListState,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(
                                top = 8.dp,
                                bottom = MiniPlayerHeight + paddingValues.calculateBottomPadding() + 24.dp,
                                end = 4.dp
                            )
                    )
                }
            }
        }
    }

    selectedOnlineSongForActions?.let { onlineSong ->
        val isFavorite = playerViewModel.transientFavoriteSongId(onlineSong)
            ?.let { it in favoriteSongIds } == true
        OnlineSongActionsSheet(
            song = onlineSong,
            isFavorite = isFavorite,
            onDismiss = { selectedOnlineSongForActions = null },
            onPlay = {
                playerViewModel.recordSearchHistory(searchQuery)
                playerViewModel.showAndPlayTransientSong(
                    onlineSong,
                    listOf(onlineSong),
                    "搜索单曲"
                )
                selectedOnlineSongForActions = null
            },
            onPlayNext = {
                playerViewModel.recordSearchHistory(searchQuery)
                playerViewModel.addTransientSongNextToQueue(onlineSong)
                selectedOnlineSongForActions = null
            },
            onAddToQueue = {
                playerViewModel.recordSearchHistory(searchQuery)
                playerViewModel.addTransientSongToQueue(onlineSong)
                selectedOnlineSongForActions = null
            },
            onDownload = {
                playerViewModel.downloadTransientSong(onlineSong)
                selectedOnlineSongForActions = null
            },
            onFavorite = {
                playerViewModel.favoriteTransientSong(onlineSong)
                selectedOnlineSongForActions = null
            },
            onAddToPlaylist = {
                selectedOnlineSongForActions = null
                playerViewModel.materializeTransientSong(onlineSong) { savedSong ->
                    materializedSongForPlaylist = savedSong
                }
            }
        )
    }

    materializedSongForPlaylist?.let { savedSong ->
        PlaylistBottomSheet(
            playlistUiState = playlistUiState,
            songs = listOf(savedSong),
            onDismiss = { materializedSongForPlaylist = null },
            bottomBarHeight = 0.dp,
            playerViewModel = playerViewModel,
            playlistViewModel = playlistViewModel
        )
    }
}

private val SearchSectionSpacing = 24.dp
private val SearchTitleToContentSpacing = 12.dp
private val SearchChipSpacing = 8.dp
private val SearchCardGridSpacing = 10.dp

@Composable
fun SearchPlatformSwitcher(
    currentPlatform: OnlineSearchPlatform,
    onPlatformSelected: (OnlineSearchPlatform) -> Unit,
    modifier: Modifier = Modifier,
    buttonColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    var expanded by remember { mutableStateOf(false) }
    val platforms = remember {
        listOf(
            OnlineSearchPlatform.NETEASE,
            OnlineSearchPlatform.QQ,
            OnlineSearchPlatform.KUGOU
        )
    }

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = CircleShape,
            color = buttonColor,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .height(56.dp)
                .widthIn(min = 66.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 14.dp)
            ) {
                SearchPlatformIcon(
                    platform = currentPlatform,
                    contentDescription = "切换平台",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            platforms.forEach { platform ->
                val isSelected = platform == currentPlatform
                DropdownMenuItem(
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            else Color.Transparent
                        ),
                    leadingIcon = {
                        SearchPlatformIcon(
                            platform = platform,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    text = {
                        Text(
                            text = platform.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        onPlatformSelected(platform)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun SearchPlatformIcon(
    platform: OnlineSearchPlatform,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current
) {
    val painter = when (platform) {
        OnlineSearchPlatform.NETEASE -> painterResource(R.drawable.netease_cloud_music_logo_icon_206716__1_)
        OnlineSearchPlatform.QQ -> painterResource(R.drawable.qq_music)
        OnlineSearchPlatform.KUGOU -> painterResource(R.drawable.ic_kugou_music)
    }
    Icon(
        painter = painter,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchScreenSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    inputModifier: Modifier = Modifier
) {
    val inputFieldColors = SearchBarDefaults.inputFieldColors(
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        cursorColor = MaterialTheme.colorScheme.primary
    )

    DockedSearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                modifier = inputModifier,
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                expanded = false,
                onExpandedChange = {},
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.search_cd_search_icon),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(
                            onClick = onClear,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.search_cd_clear_search_query),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                colors = inputFieldColors
            )
        },
        expanded = false,
        onExpandedChange = {},
        modifier = modifier.clip(RoundedCornerShape(28.dp)),
        colors = SearchBarDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            dividerColor = Color.Transparent,
            inputFieldColors = inputFieldColors
        ),
        content = {}
    )
}

private data class TrendingColorTheme(
    val containerColor: Color,
    val contentColor: Color,
    val rankColor: Color
)

private val LightTrendingThemes = listOf(
    TrendingColorTheme(
        containerColor = Color(0xFFEBF2FC),
        contentColor = Color(0xFF2C3E55),
        rankColor = Color(0xFF2563EB)
    ),
    TrendingColorTheme(
        containerColor = Color(0xFFE6F8F2),
        contentColor = Color(0xFF1E4B3E),
        rankColor = Color(0xFF059669)
    ),
    TrendingColorTheme(
        containerColor = Color(0xFFFFF0F5),
        contentColor = Color(0xFF5A2538),
        rankColor = Color(0xFFE11D48)
    ),
    TrendingColorTheme(
        containerColor = Color(0xFFF3EEFC),
        contentColor = Color(0xFF3E2D5E),
        rankColor = Color(0xFF7C3AED)
    ),
    TrendingColorTheme(
        containerColor = Color(0xFFFFF5EB),
        contentColor = Color(0xFF5A3E1E),
        rankColor = Color(0xFFEA580C)
    ),
    TrendingColorTheme(
        containerColor = Color(0xFFE6F7FA),
        contentColor = Color(0xFF164E63),
        rankColor = Color(0xFF0891B2)
    )
)

private val DarkTrendingThemes = listOf(
    TrendingColorTheme(
        containerColor = Color(0xFF1B2838),
        contentColor = Color(0xFFE2E8F0),
        rankColor = Color(0xFF60A5FA)
    ),
    TrendingColorTheme(
        containerColor = Color(0xFF142E26),
        contentColor = Color(0xFFE6F4EA),
        rankColor = Color(0xFF34D399)
    ),
    TrendingColorTheme(
        containerColor = Color(0xFF331B26),
        contentColor = Color(0xFFFCE7F3),
        rankColor = Color(0xFFF472B6)
    ),
    TrendingColorTheme(
        containerColor = Color(0xFF261C38),
        contentColor = Color(0xFFF3E8FF),
        rankColor = Color(0xFFA78BFA)
    ),
    TrendingColorTheme(
        containerColor = Color(0xFF332316),
        contentColor = Color(0xFFFEF3C7),
        rankColor = Color(0xFFFBBF24)
    ),
    TrendingColorTheme(
        containerColor = Color(0xFF132A32),
        contentColor = Color(0xFFCFFAFE),
        rankColor = Color(0xFF22D3EE)
    )
)

// Shuffle candy palette distribution across adjacent chips and the two rows.
private val TRENDING_COLOR_SEQUENCE = intArrayOf(0, 2, 1, 4, 3, 5, 4, 0, 2, 1)

@Composable
private fun TrendingChip(
    rank: Int,
    term: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalPixelPlayDarkTheme.current
    val themes = if (isDark) DarkTrendingThemes else LightTrendingThemes
    val colorIndex = TRENDING_COLOR_SEQUENCE[(rank - 1).mod(TRENDING_COLOR_SEQUENCE.size)]
    val theme = themes[colorIndex.mod(themes.size)]

    Surface(
        shape = CircleShape,
        color = theme.containerColor,
        contentColor = theme.contentColor,
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 17.dp, vertical = 10.5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.5.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                color = theme.rankColor,
                modifier = Modifier.offset(y = 2.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = term,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                color = theme.contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ExploreCategoryCard(
    spec: ExploreCategorySpec,
    coverUrls: List<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = resolveExploreCategoryStyle(spec.tone)
    val shape = remember { AbsoluteSmoothCornerShape(20.dp, 60) }
    val gradientBrush = remember(style.containerStart, style.containerEnd) {
        Brush.linearGradient(colors = listOf(style.containerStart, style.containerEnd))
    }

    Box(
        modifier = modifier
            .heightIn(min = 104.dp)
            .clip(shape)
            .background(gradientBrush)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            // Right-side visual: real angled cover art collage when loaded, soft icon watermark fallback
            if (coverUrls.isNotEmpty()) {
                val artShape = remember { AbsoluteSmoothCornerShape(12.dp, 60) }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 6.dp, y = 8.dp)
                        .size(width = 68.dp, height = 62.dp)
                ) {
                    if (coverUrls.size > 1) {
                        SmartImage(
                            model = coverUrls[1],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            targetSize = SmartImageCompactListTargetSize,
                            shape = artShape,
                            modifier = Modifier
                                .size(44.dp)
                                .align(Alignment.TopStart)
                                .graphicsLayer { rotationZ = -9f }
                                .clip(artShape)
                        )
                    }
                    Surface(
                        shape = artShape,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                        ),
                        modifier = Modifier
                            .size(54.dp)
                            .align(Alignment.BottomEnd)
                            .graphicsLayer { rotationZ = 8f }
                            .shadow(4.dp, artShape, clip = false)
                    ) {
                        SmartImage(
                            model = coverUrls.first(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            targetSize = SmartImageCompactListTargetSize,
                            shape = artShape,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .align(Alignment.BottomEnd)
                        .offset(x = 6.dp, y = 6.dp)
                        .clip(CircleShape)
                        .background(style.badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = null,
                        tint = style.accentColor.copy(alpha = 0.75f),
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer { rotationZ = -10f }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth(0.66f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(spec.titleRes),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold
                    ),
                    color = style.titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(spec.subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = style.subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        if (action != null) {
            action()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchStartContent(
    history: List<String>,
    suggestions: List<String>,
    exploreCovers: Map<String, List<String>>,
    onSuggestionClick: (String) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onCategoryClick: (ExploreCategorySpec, String, String) -> Unit
) {
    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.search_history_clear_dialog_title),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold
                )
            },
            text = { Text(text = stringResource(R.string.search_history_clear_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearHistory()
                        showClearDialog = false
                    }
                ) {
                    Text(
                        text = stringResource(R.string.search_history_clear_confirm),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(text = stringResource(R.string.search_history_cancel))
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        // 1. Trending searches
        Column(modifier = Modifier.fillMaxWidth()) {
            SearchSectionHeader(
                title = stringResource(R.string.search_popular_title),
                modifier = Modifier.padding(horizontal = 14.dp)
            )

            Spacer(modifier = Modifier.height(SearchTitleToContentSpacing))

            val terms = remember(suggestions) { suggestions.take(10) }
            val half = (terms.size + 1) / 2
            val row1 = remember(terms, half) { terms.take(half) }
            val row2 = remember(terms, half) { terms.drop(half) }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SearchChipSpacing)
            ) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(SearchChipSpacing)
                ) {
                    itemsIndexed(row1, key = { idx, term -> "trend_r1_${idx}_$term" }) { index, term ->
                        TrendingChip(
                            rank = index + 1,
                            term = term,
                            onClick = { onSuggestionClick(term) }
                        )
                    }
                }
                if (row2.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(SearchChipSpacing)
                    ) {
                        itemsIndexed(row2, key = { idx, term -> "trend_r2_${idx}_$term" }) { index, term ->
                            TrendingChip(
                                rank = index + half + 1,
                                term = term,
                                onClick = { onSuggestionClick(term) }
                            )
                        }
                    }
                }
            }
        }

        // 2. Search history
        if (history.isNotEmpty()) {
            val displayedHistory = remember(history) { history.take(8) }
            Spacer(modifier = Modifier.height(SearchSectionSpacing))

            Column(modifier = Modifier.fillMaxWidth()) {
                SearchSectionHeader(
                    title = stringResource(R.string.search_history_title),
                    modifier = Modifier.padding(horizontal = 14.dp),
                    action = {
                        IconButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.search_history_clear),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(SearchTitleToContentSpacing))

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(SearchChipSpacing)
                ) {
                    items(displayedHistory, key = { "history_$it" }) { historyItem ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onSuggestionClick(historyItem) }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, top = 5.dp, bottom = 5.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = historyItem,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 180.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable { onDeleteHistoryItem(historyItem) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.search_history_delete_single),
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Explore Categories (Artwork-backed Style Cards)
        Spacer(modifier = Modifier.height(SearchSectionSpacing))

        Column(modifier = Modifier.fillMaxWidth()) {
            SearchSectionHeader(
                title = stringResource(R.string.search_categories_title),
                modifier = Modifier.padding(horizontal = 14.dp)
            )

            Spacer(modifier = Modifier.height(SearchTitleToContentSpacing))

            val categoryRows = remember { EXPLORE_STYLE_CATEGORIES.chunked(2) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(SearchCardGridSpacing)
            ) {
                categoryRows.forEach { rowPair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SearchCardGridSpacing)
                    ) {
                        rowPair.forEach { category ->
                            val resolvedTitle = stringResource(category.titleRes)
                            val resolvedSubtitle = stringResource(category.subtitleRes)
                            ExploreCategoryCard(
                                spec = category,
                                coverUrls = exploreCovers[category.key].orEmpty(),
                                onClick = { onCategoryClick(category, resolvedTitle, resolvedSubtitle) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowPair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptySearchResults(searchQuery: String, colorScheme: ColorScheme) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = stringResource(R.string.search_cd_no_results),
            modifier = Modifier
                .size(80.dp)
                .padding(bottom = 16.dp),
            tint = colorScheme.primary.copy(alpha = 0.6f)
        )

        Text(
            text = if (searchQuery.isNotBlank()) {
                stringResource(R.string.search_no_results_for_query, searchQuery)
            } else {
                stringResource(R.string.search_nothing_found)
            },
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.search_try_different_or_filters),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun OnlineSearchResultRow(
    item: OnlineSearchResultItem,
    searchQuery: String,
    transientSongs: List<TransientOnlineSong>,
    queueName: String,
    playerViewModel: PlayerViewModel,
    currentPlayingSongId: String?,
    isPlaying: Boolean,
    onSongMoreOptionsClick: (TransientOnlineSong) -> Unit
) {
    val song = item.song
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 3.dp)
    ) {
        EnhancedSongListItem(
            song = song,
            isPlaying = isPlaying,
            isCurrentSong = currentPlayingSongId == song.id,
            albumArtSize = 42.dp,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
            customShape = RoundedCornerShape(14.dp),
            containerColorOverride = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f),
            onMoreOptionsClick = { onSongMoreOptionsClick(item.transientSong) },
            onClick = {
                playerViewModel.recordSearchHistory(searchQuery)
                val playbackQueue = if (transientSongs.any { it.song.id == song.id }) {
                    transientSongs
                } else {
                    listOf(item.transientSong)
                }
                playerViewModel.showAndPlayTransientSong(
                    item.transientSong,
                    playbackQueue,
                    queueName
                )
            },
            sourceLabel = item.platform.label
        )
    }
}
