package com.theveloper.pixelplay.presentation.screens

import android.text.format.Formatter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.theveloper.pixelplay.R
import com.theveloper.pixelplay.data.download.DownloadEntity
import com.theveloper.pixelplay.data.download.DownloadStatus
import com.theveloper.pixelplay.data.plugin.PluginQuality
import com.theveloper.pixelplay.presentation.components.CollapsibleCommonTopBar
import com.theveloper.pixelplay.presentation.components.MiniPlayerHeight
import com.theveloper.pixelplay.presentation.components.OptimizedAlbumArt
import com.theveloper.pixelplay.presentation.viewmodel.DownloadManagerViewModel
import com.theveloper.pixelplay.ui.theme.GoogleSansRounded
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private enum class DownloadFilter(val label: Int) {
    ALL(R.string.download_filter_all),
    ACTIVE(R.string.download_filter_active),
    COMPLETED(R.string.download_status_completed),
    ATTENTION(R.string.download_filter_attention);

    fun matches(status: Int): Boolean = when (this) {
        ALL -> true
        ACTIVE -> DownloadStatus.isActive(status)
        COMPLETED -> status == DownloadStatus.COMPLETED
        ATTENTION -> status == DownloadStatus.FAILED || status == DownloadStatus.CANCELED
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadManagerScreen(
    onBackClick: () -> Unit,
    viewModel: DownloadManagerViewModel = hiltViewModel()
) {
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val sizeLabel = Formatter.formatShortFileSize(context, stats.totalSizeBytes)
    val hasActiveDownloads = downloads.any { DownloadStatus.isActive(it.status) }
    val hasRetryableDownloads = downloads.any { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED }
    val hasFinishedProblemRecords = hasRetryableDownloads
    val hasCompletedDownloads = downloads.any { it.status == DownloadStatus.COMPLETED }
    var selectedFilter by rememberSaveable { mutableStateOf(DownloadFilter.ALL) }
    val visibleDownloads = remember(downloads, selectedFilter) {
        downloads.filter { selectedFilter.matches(it.status) }
    }
    val filterCounts = remember(downloads) {
        DownloadFilter.entries.associateWith { filter ->
            downloads.count { filter.matches(it.status) }
        }
    }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showCancelAllConfirm by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var pendingCancelEntity by remember { mutableStateOf<DownloadEntity?>(null) }
    var pendingDeleteEntity by remember { mutableStateOf<DownloadEntity?>(null) }

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = 168.dp

    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }
    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }
    var collapseFraction by remember { mutableStateOf(0f) }

    LaunchedEffect(topBarHeight.value) {
        collapseFraction = 1f - (
            (topBarHeight.value - minTopBarHeightPx) / (maxTopBarHeightPx - minTopBarHeightPx)
        ).coerceIn(0f, 1f)
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0
                if (!isScrollingDown && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)) {
                    return Offset.Zero
                }
                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight
                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch { topBarHeight.snapTo(newHeight) }
                }
                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val shouldExpand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2
            val canExpand = lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
            val targetValue = if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx
            if (topBarHeight.value != targetValue) {
                coroutineScope.launch {
                    topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection)
    ) {
        if (downloads.isEmpty()) {
            EmptyDownloadsState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = currentTopBarHeightDp,
                        bottom = MiniPlayerHeight + navigationBarBottomPadding + 24.dp,
                        start = 28.dp,
                        end = 28.dp
                    )
            )
        } else {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = currentTopBarHeightDp + 8.dp,
                    bottom = MiniPlayerHeight + navigationBarBottomPadding + 18.dp
                ),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                item(key = "downloads_summary") {
                    DownloadSummaryRow(
                        count = stats.completedCount,
                        sizeLabel = sizeLabel,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                item(key = "downloads_summary_spacer") {
                    Spacer(Modifier.height(12.dp))
                }

                item(key = "downloads_filter_tabs") {
                    DownloadFilterSegmentedBar(
                        selectedFilter = selectedFilter,
                        filterCounts = filterCounts,
                        onSelectFilter = { selectedFilter = it },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                item(key = "downloads_filter_spacer") {
                    Spacer(Modifier.height(12.dp))
                }

                if (visibleDownloads.isEmpty()) {
                    item(key = "downloads_filtered_empty") {
                        FilteredEmptyDownloadsState(
                            onShowAll = { selectedFilter = DownloadFilter.ALL },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 56.dp)
                        )
                    }
                } else {
                    itemsIndexed(
                        items = visibleDownloads,
                        key = { _, item -> item.contentUriString }
                    ) { index, entity ->
                        DownloadItemCard(
                            entity = entity,
                            shape = groupedDownloadCardShape(index, visibleDownloads.size),
                            onCancel = { pendingCancelEntity = entity },
                            onRetry = { viewModel.retry(entity) },
                            onDelete = { pendingDeleteEntity = entity },
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .padding(top = if (index == 0) 0.dp else 2.dp)
                        )
                    }
                }
            }
        }

        CollapsibleCommonTopBar(
            title = stringResource(R.string.download_manager_title),
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = onBackClick,
            expandedTitleStartPadding = 20.dp,
            collapsedTitleStartPadding = 68.dp,
            actions = {
                if (downloads.isNotEmpty()) {
                    FilledIconButton(
                        onClick = { showOptionsSheet = true },
                        modifier = Modifier.padding(end = 12.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.common_more_options)
                        )
                    }
                }
            }
        )
    }

    if (showOptionsSheet) {
        DownloadOptionsBottomSheet(
            onDismiss = { showOptionsSheet = false },
            statsCount = stats.completedCount,
            sizeLabel = sizeLabel,
            hasActiveDownloads = hasActiveDownloads,
            hasRetryableDownloads = hasRetryableDownloads,
            hasFinishedProblemRecords = hasFinishedProblemRecords,
            hasCompletedDownloads = hasCompletedDownloads,
            onRetryAll = {
                showOptionsSheet = false
                viewModel.retryFailedAndCanceled()
            },
            onCancelAll = {
                showOptionsSheet = false
                showCancelAllConfirm = true
            },
            onClearProblems = {
                showOptionsSheet = false
                viewModel.clearFailedAndCanceled()
            },
            onDeleteAll = {
                showOptionsSheet = false
                showDeleteAllConfirm = true
            }
        )
    }

    if (showCancelAllConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelAllConfirm = false },
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(R.string.download_cancel_all_title),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold
                )
            },
            text = { Text(stringResource(R.string.download_cancel_all_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelAllConfirm = false
                        viewModel.cancelAllActive()
                    }
                ) {
                    Text(stringResource(R.string.download_cancel_all_active))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelAllConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(R.string.download_delete_all_title),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = { Text(stringResource(R.string.download_delete_all_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAllConfirm = false
                        viewModel.deleteCompletedDownloads()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.common_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    pendingCancelEntity?.let { entity ->
        AlertDialog(
            onDismissRequest = { pendingCancelEntity = null },
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(R.string.download_cancel_item_title),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(stringResource(R.string.download_cancel_item_body, entity.title))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingCancelEntity = null
                        viewModel.cancel(entity)
                    }
                ) {
                    Text(stringResource(R.string.download_cancel_item_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCancelEntity = null }) {
                    Text(stringResource(R.string.download_keep_downloading))
                }
            }
        )
    }

    pendingDeleteEntity?.let { entity ->
        val isCompletedFile = entity.status == DownloadStatus.COMPLETED
        AlertDialog(
            onDismissRequest = { pendingDeleteEntity = null },
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(
                        if (isCompletedFile) R.string.download_delete_item_title
                        else R.string.download_remove_record_title
                    ),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = if (isCompletedFile) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    stringResource(
                        if (isCompletedFile) R.string.download_delete_item_body
                        else R.string.download_remove_record_body,
                        entity.title
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteEntity = null
                        viewModel.delete(entity)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.common_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEntity = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun DownloadSummaryRow(
    count: Int,
    sizeLabel: String,
    modifier: Modifier = Modifier
) {
    val (sizeNumber, sizeUnit) = remember(sizeLabel) { splitFormattedSize(sizeLabel) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        DownloadStatSplitTile(
            label = stringResource(R.string.download_stat_songs_label),
            value = count.toString(),
            unit = stringResource(R.string.download_stat_songs_unit),
            shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp, topEnd = 8.dp, bottomEnd = 8.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
        DownloadStatSplitTile(
            label = stringResource(R.string.download_stat_storage_label),
            value = sizeNumber,
            unit = sizeUnit,
            shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 24.dp, bottomEnd = 24.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun DownloadStatSplitTile(
    label: String,
    value: String,
    unit: String,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 24.sp,
                        lineHeight = 28.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.alignByBaseline()
                )
                if (unit.isNotBlank()) {
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            lineHeight = 16.sp
                        ),
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.alignByBaseline()
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadFilterSegmentedBar(
    selectedFilter: DownloadFilter,
    filterCounts: Map<DownloadFilter, Int>,
    onSelectFilter: (DownloadFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val filters = DownloadFilter.entries
    val selectedIndex = filters.indexOf(selectedFilter).coerceAtLeast(0)
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val segmentWidth = maxWidth / filters.size
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "download_filter_indicator"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface)
            )

            Row(modifier = Modifier.fillMaxSize()) {
                filters.forEachIndexed { index, filter ->
                    val selected = index == selectedIndex
                    val count = filterCounts[filter] ?: 0
                    val baseLabel = stringResource(filter.label)
                    val label = if (count > 0) "$baseLabel $count" else baseLabel
                    val textColor by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(durationMillis = 150),
                        label = "download_filter_text_color"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (!selected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectFilter(filter)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            fontFamily = GoogleSansRounded,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadOptionsBottomSheet(
    onDismiss: () -> Unit,
    statsCount: Int,
    sizeLabel: String,
    hasActiveDownloads: Boolean,
    hasRetryableDownloads: Boolean,
    hasFinishedProblemRecords: Boolean,
    hasCompletedDownloads: Boolean,
    onRetryAll: () -> Unit,
    onCancelAll: () -> Unit,
    onClearProblems: () -> Unit,
    onDeleteAll: () -> Unit
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Expanded)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Text(
                    text = stringResource(R.string.download_options_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${stringResource(R.string.download_summary_title, statsCount)} · ${stringResource(R.string.download_summary_size, sizeLabel)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            DownloadSheetActionRow(
                icon = Icons.Rounded.Refresh,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                title = stringResource(R.string.download_retry_failed_canceled),
                subtitle = stringResource(R.string.download_retry_subtitle),
                enabled = hasRetryableDownloads,
                onClick = onRetryAll
            )

            DownloadSheetActionRow(
                icon = Icons.Rounded.Close,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                title = stringResource(R.string.download_cancel_all_active),
                subtitle = stringResource(R.string.download_cancel_subtitle),
                enabled = hasActiveDownloads,
                onClick = onCancelAll
            )

            DownloadSheetActionRow(
                icon = Icons.Rounded.ClearAll,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                title = stringResource(R.string.download_clear_failed_canceled),
                subtitle = stringResource(R.string.download_clear_subtitle),
                enabled = hasFinishedProblemRecords,
                onClick = onClearProblems
            )

            DownloadSheetActionRow(
                icon = Icons.Rounded.DeleteOutline,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                title = stringResource(R.string.download_delete_all_downloaded),
                subtitle = stringResource(R.string.download_delete_subtitle),
                enabled = hasCompletedDownloads,
                onClick = onDeleteAll
            )
        }
    }
}

@Composable
private fun DownloadSheetActionRow(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.42f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = contentColor.copy(alpha = 0.78f)
                )
            }
        }
    }
}

@Composable
private fun EmptyDownloadsState(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.download_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.download_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun FilteredEmptyDownloadsState(
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = stringResource(R.string.download_filter_empty_title),
            style = MaterialTheme.typography.titleMedium,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.download_filter_empty_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(2.dp))
        FilledTonalButton(
            onClick = onShowAll,
            shape = CircleShape,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        ) {
            Text(
                text = stringResource(R.string.download_show_all),
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun DownloadItemCard(
    entity: DownloadEntity,
    shape: Shape,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isActive = DownloadStatus.isActive(entity.status)
    val isFailedOrCanceled = entity.status == DownloadStatus.FAILED || entity.status == DownloadStatus.CANCELED
    val sizeText = if (entity.sizeBytes > 0L) Formatter.formatShortFileSize(context, entity.sizeBytes) else ""
    val rawQuality = entity.actualQuality?.takeIf { it.isNotBlank() }
        ?: entity.requestedQuality.takeIf { it != "preferred" && it.isNotBlank() }
    val qualityBadge = rawQuality?.let { PluginQuality.displayFor(it) }
    val baseMetaText = listOfNotNull(
        entity.artist.takeIf { it.isNotBlank() },
        sizeText.takeIf { it.isNotBlank() }
    ).joinToString(" · ")
    val activeProgressText = when (entity.status) {
        DownloadStatus.QUEUED -> stringResource(R.string.download_status_queued)
        DownloadStatus.DOWNLOADING -> "${(entity.progress.coerceIn(0f, 1f) * 100).toInt()}%"
        else -> null
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val subtitleAnnotated = buildAnnotatedString {
        if (baseMetaText.isNotBlank()) {
            append(baseMetaText)
        }
        if (activeProgressText != null) {
            if (baseMetaText.isNotBlank()) {
                append(" · ")
            }
            withStyle(
                SpanStyle(
                    color = primaryColor,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            ) {
                append(activeProgressText)
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = if (isActive) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OptimizedAlbumArt(
                    uri = entity.albumArtUriString,
                    title = entity.title,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = entity.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isFailedOrCanceled) {
                            DownloadInlineBadge(
                                text = downloadStatusLabel(entity.status),
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        } else if (!qualityBadge.isNullOrBlank()) {
                            DownloadInlineBadge(
                                text = qualityBadge,
                                containerColor = if (isActive) {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (subtitleAnnotated.isNotEmpty()) {
                        Text(
                            text = subtitleAnnotated,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (entity.status) {
                        DownloadStatus.QUEUED,
                        DownloadStatus.DOWNLOADING -> {
                            FilledIconButton(
                                onClick = onCancel,
                                modifier = Modifier.size(36.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.common_cancel),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DownloadStatus.FAILED,
                        DownloadStatus.CANCELED -> {
                            FilledIconButton(
                                onClick = onRetry,
                                modifier = Modifier.size(36.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.download_retry),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            FilledIconButton(
                                onClick = onDelete,
                                modifier = Modifier.size(36.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.common_delete),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DownloadStatus.COMPLETED -> {
                            FilledIconButton(
                                onClick = onDelete,
                                modifier = Modifier.size(36.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.common_delete),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (entity.status == DownloadStatus.QUEUED) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round
                )
            } else if (entity.status == DownloadStatus.DOWNLOADING) {
                LinearProgressIndicator(
                    progress = { entity.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
            }

            if (!entity.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = entity.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadInlineBadge(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = containerColor,
        contentColor = contentColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun downloadStatusLabel(status: Int): String = when (status) {
    DownloadStatus.QUEUED -> stringResource(R.string.download_status_queued)
    DownloadStatus.DOWNLOADING -> stringResource(R.string.download_status_downloading)
    DownloadStatus.COMPLETED -> stringResource(R.string.download_status_completed)
    DownloadStatus.FAILED -> stringResource(R.string.download_status_failed)
    DownloadStatus.CANCELED -> stringResource(R.string.download_status_canceled)
    else -> stringResource(R.string.download_status_unknown)
}

private fun groupedDownloadCardShape(index: Int, total: Int): RoundedCornerShape = when {
    total <= 1 -> RoundedCornerShape(24.dp)
    index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
    index == total - 1 -> RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    else -> RoundedCornerShape(8.dp)
}

private fun splitFormattedSize(formatted: String): Pair<String, String> {
    val trimmed = formatted.trim()
    val match = Regex("""^([0-9.,]+)\s*(.*)$""").matchEntire(trimmed)
    return if (match != null) {
        match.groupValues[1] to match.groupValues[2].trim()
    } else {
        trimmed to ""
    }
}
