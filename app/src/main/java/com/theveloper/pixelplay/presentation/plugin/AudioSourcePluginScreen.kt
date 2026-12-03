package com.theveloper.pixelplay.presentation.plugin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.theveloper.pixelplay.R
import com.theveloper.pixelplay.data.database.PluginEntity
import com.theveloper.pixelplay.data.plugin.PluginQuality
import com.theveloper.pixelplay.data.plugin.PluginRuntimeState
import com.theveloper.pixelplay.data.plugin.PluginScriptContent
import com.theveloper.pixelplay.data.plugin.PluginSource
import com.theveloper.pixelplay.presentation.components.CollapsibleCommonTopBar
import com.theveloper.pixelplay.presentation.components.MiniPlayerHeight
import com.theveloper.pixelplay.ui.theme.GoogleSansRounded
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioSourcePluginScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    viewModel: AudioSourcePluginViewModel = hiltViewModel()
) {
    val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
    var showUrlDialog by remember { mutableStateOf(false) }
    var updateSourcePlugin by remember { mutableStateOf<PluginEntity?>(null) }
    var selectedPluginForOptions by remember { mutableStateOf<PluginEntity?>(null) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var qualitySheetInitialSource by remember { mutableStateOf<PluginSource?>(null) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.importPlugin(uri)
    }

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        onMessage(message)
        viewModel.clearMessage()
    }

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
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
    val sortedPlugins = remember(uiState.plugins) {
        uiState.plugins.sortedByDescending { it.createdAt }
    }
    val activePlugin = remember(uiState.plugins) {
        uiState.plugins.firstOrNull { it.enabled }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection)
    ) {
        LazyColumn(
            state = lazyListState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = currentTopBarHeightDp + 8.dp,
                bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 18.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (uiState.plugins.isEmpty()) {
                item(key = "plugin_empty_hero") {
                    PluginEmptyHeroCard(
                        busy = uiState.busy,
                        onImportUrl = { showUrlDialog = true },
                        onImportFile = { importer.launch("*/*") }
                    )
                }
            } else {
                item(key = "plugin_import_header") {
                    PluginImportHeaderCard(
                        busy = uiState.busy,
                        onImportUrl = { showUrlDialog = true },
                        onImportFile = { importer.launch("*/*") }
                    )
                }

                item(key = "plugin_playback_quality_section") {
                    AnimatedVisibility(
                        visible = activePlugin != null,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) + fadeIn(animationSpec = tween(150)),
                        exit = shrinkVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) + fadeOut(animationSpec = tween(120))
                    ) {
                        PluginPlaybackQualitySection(
                            runtimeState = uiState.runtimeState,
                            preferredQualities = uiState.preferredQualities,
                            enabled = !uiState.busy,
                            onOpenQualitySheet = { source ->
                                qualitySheetInitialSource = source
                                showQualitySheet = true
                            }
                        )
                    }
                }

                item(key = "plugin_installed_group") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "已安装 · ${uiState.plugins.size}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 12.dp, top = 4.dp)
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            sortedPlugins.forEachIndexed { index, plugin ->
                                PluginCard(
                                    shape = groupedPluginCardShape(index, sortedPlugins.size),
                                    plugin = plugin,
                                    runtimeState = uiState.runtimeState,
                                    busy = uiState.busy,
                                    onEnable = { viewModel.enablePlugin(plugin.id) },
                                    onDisable = { viewModel.disablePlugin(plugin.id) },
                                    onOptionsClick = { selectedPluginForOptions = plugin },
                                    onCheckUpdate = {
                                        if (plugin.sourceUrl.isNullOrBlank()) updateSourcePlugin = plugin
                                        else viewModel.checkUpdate(plugin.id)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }


        CollapsibleCommonTopBar(
            title = stringResource(R.string.plugin_screen_title),
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = onBack,
            expandedTitleStartPadding = 20.dp,
            collapsedTitleStartPadding = 68.dp
        )
    }

    if (showQualitySheet && activePlugin != null) {
        PluginQualityBottomSheet(
            runtimeState = uiState.runtimeState,
            preferredQualities = uiState.preferredQualities,
            enabled = !uiState.busy && uiState.runtimeState.initialized,
            initialSource = qualitySheetInitialSource,
            onDismiss = {
                showQualitySheet = false
                qualitySheetInitialSource = null
            },
            onQualitySelected = viewModel::setPreferredQuality
        )
    }

    selectedPluginForOptions?.let { plugin ->
        PluginOptionsBottomSheet(
            plugin = plugin,
            enabled = !uiState.busy,
            onDismiss = { selectedPluginForOptions = null },
            onEditSource = {
                selectedPluginForOptions = null
                updateSourcePlugin = plugin
            },
            onCheckUpdate = {
                selectedPluginForOptions = null
                if (plugin.sourceUrl.isNullOrBlank()) updateSourcePlugin = plugin
                else viewModel.checkUpdate(plugin.id)
            },
            onDelete = {
                selectedPluginForOptions = null
                viewModel.deletePlugin(plugin.id)
            }
        )
    }

    if (showUrlDialog || updateSourcePlugin != null) {
        val plugin = updateSourcePlugin
        PluginUrlDialog(
            initialUrl = plugin?.sourceUrl.orEmpty(),
            forUpdate = plugin != null,
            onDismiss = { showUrlDialog = false; updateSourcePlugin = null },
            onSubmit = { url ->
                if (plugin == null) viewModel.importFromUrl(url) else viewModel.checkUpdate(plugin.id, url)
                showUrlDialog = false
                updateSourcePlugin = null
            }
        )
    }

    uiState.pendingUpdate?.let { update ->
        val current = uiState.plugins.firstOrNull { it.id == update.pluginId }
        AlertDialog(
            onDismissRequest = viewModel::dismissUpdate,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "发现脚本更新",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(update.metadata.name, fontWeight = FontWeight.SemiBold)
                    Text("${current?.version.orEmpty().ifBlank { "未标注版本" }} → ${update.metadata.version.ifBlank { "未标注版本" }}")
                    if (current?.version == update.metadata.version) Text("版本号未变，但脚本内容已变化。")
                    Text("来源：${update.sourceUrl}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (current?.enabled == true) "更新后会重新加载当前音源。" else "更新后保留当前启用状态。")
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::applyUpdate, enabled = !uiState.busy) {
                    Text(if (uiState.busy) "更新中…" else "更新")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissUpdate, enabled = !uiState.busy) { Text("稍后") }
            }
        )
    }
}

@Composable
private fun PluginImportHeaderCard(
    busy: Boolean,
    onImportUrl: () -> Unit,
    onImportFile: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Extension,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "导入与扩展音源",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "为在线歌曲提供播放与搜索解析来源",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onImportUrl,
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("链接导入", fontWeight = FontWeight.SemiBold)
                }
                FilledTonalButton(
                    onClick = onImportFile,
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("本地文件", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PluginEmptyHeroCard(
    busy: Boolean,
    onImportUrl: () -> Unit,
    onImportFile: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Extension,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "导入你的第一个音源",
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "导入音源脚本后，在线搜歌与推荐歌单即可自动解析播放。每次可启用一个音源。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onImportUrl,
                    enabled = !busy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("链接导入", fontWeight = FontWeight.SemiBold)
                }
                FilledTonalButton(
                    onClick = onImportFile,
                    enabled = !busy,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("本地文件", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun groupedPluginCardShape(index: Int, total: Int): RoundedCornerShape = when {
    total <= 1 -> RoundedCornerShape(24.dp)
    index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
    index == total - 1 -> RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    else -> RoundedCornerShape(8.dp)
}

@Composable
private fun PluginCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(24.dp),
    plugin: PluginEntity,
    runtimeState: PluginRuntimeState,
    busy: Boolean,
    onEnable: () -> Unit,
    onDisable: () -> Unit,
    onOptionsClick: () -> Unit,
    onCheckUpdate: () -> Unit
) {
    val cardColor by animateColorAsState(
        targetValue = if (plugin.enabled) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pluginCardColor"
    )

    val iconContainerColor by animateColorAsState(
        targetValue = if (plugin.enabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pluginIconContainerColor"
    )

    val iconTint by animateColorAsState(
        targetValue = if (plugin.enabled) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pluginIconTint"
    )

    Surface(
        shape = shape,
        color = cardColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = iconContainerColor,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Extension,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plugin.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val connectingText = when {
                        !plugin.enabled -> null
                        !runtimeState.errorMessage.isNullOrBlank() -> null
                        runtimeState.pluginId == plugin.id && runtimeState.initializing -> "正在连接音源…"
                        runtimeState.pluginId != plugin.id -> "正在准备音源…"
                        else -> null
                    }
                    val detail = listOf(plugin.version, plugin.author)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    val subtitleText = connectingText ?: detail
                    if (subtitleText.isNotBlank()) {
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (connectingText != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Switch(
                    checked = plugin.enabled,
                    onCheckedChange = { checked ->
                        if (!busy) {
                            if (checked) onEnable() else onDisable()
                        }
                    }
                )
            }

            PluginErrorText(plugin, runtimeState)

            Spacer(Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onCheckUpdate,
                    enabled = !busy,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("检查更新", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = onOptionsClick,
                    enabled = !busy,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PluginOptionsBottomSheet(
    plugin: PluginEntity,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onEditSource: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDelete: () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                Text(
                    text = plugin.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.plugin_options_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(4.dp))

            PluginSheetActionRow(
                icon = Icons.Rounded.Refresh,
                iconTint = MaterialTheme.colorScheme.primary,
                iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                title = stringResource(R.string.plugin_check_update),
                subtitle = if (plugin.sourceUrl.isNullOrBlank()) "配置直链后可检查更新" else "从已关联直链检查最新内容",
                enabled = enabled,
                onClick = onCheckUpdate
            )

            PluginSheetActionRow(
                icon = Icons.Rounded.Link,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                iconContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                title = stringResource(R.string.plugin_edit_source),
                subtitle = if (plugin.sourceUrl.isNullOrBlank()) "尚未设置更新链接" else plugin.sourceUrl.orEmpty(),
                enabled = enabled,
                onClick = onEditSource
            )

            val canDelete = !plugin.enabled
            PluginSheetActionRow(
                icon = Icons.Rounded.DeleteOutline,
                iconTint = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                iconContainerColor = if (canDelete) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                title = stringResource(R.string.plugin_delete),
                subtitle = if (plugin.enabled) stringResource(R.string.plugin_delete_disabled_hint) else stringResource(R.string.plugin_delete_confirm_hint),
                enabled = enabled && canDelete,
                isDestructive = canDelete,
                onClick = onDelete
            )
        }
    }
}

@Composable
private fun PluginSheetActionRow(
    icon: ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    iconContainerColor: androidx.compose.ui.graphics.Color,
    title: String,
    subtitle: String,
    enabled: Boolean,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.42f),
        color = androidx.compose.ui.graphics.Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = iconContainerColor,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isDestructive) MaterialTheme.colorScheme.error.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PluginUrlDialog(
    initialUrl: String,
    forUpdate: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (forUpdate) "设置更新链接" else "从链接导入",
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("填写 JavaScript 脚本直链。保存后可从此链接检查更新。")
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; error = null },
                    label = { Text("脚本链接") },
                    placeholder = { Text("https://example.com/source.js") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { error?.let { Text(it) } },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = url.isNotBlank(),
                onClick = {
                    runCatching { PluginScriptContent.normalizeUrl(url) }.fold(
                        onSuccess = onSubmit,
                        onFailure = { error = it.message }
                    )
                }
            ) {
                Text(if (forUpdate) "保存并检查" else "导入")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun PluginErrorText(plugin: PluginEntity, state: PluginRuntimeState) {
    val errorMessage = if (plugin.enabled) state.errorMessage?.takeIf { it.isNotBlank() } else null
    AnimatedVisibility(
        visible = errorMessage != null,
        enter = expandVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ) + fadeIn(animationSpec = tween(150)),
        exit = shrinkVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ) + fadeOut(animationSpec = tween(100))
    ) {
        if (errorMessage != null) {
            Column {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

internal data class PlatformQualitySummary(
    val source: PluginSource,
    val supportedQualities: List<PluginQuality>,
    val effectiveQuality: PluginQuality
)

internal fun buildPlatformQualitySummaries(
    state: PluginRuntimeState,
    preferredQualities: Map<PluginSource, PluginQuality>
): List<PlatformQualitySummary> {
    val caps = state.capabilities.sources.values
        .mapNotNull { cap ->
            val pluginSource = PluginSource.fromAlias(cap.source) ?: return@mapNotNull null
            pluginSource to cap
        }
        .sortedBy { (source, _) ->
            MUSIC_SOURCE_ORDER.indexOf(source.lxSource).takeIf { index -> index >= 0 } ?: Int.MAX_VALUE
        }

    return caps.map { (source, cap) ->
        val supportedSet = cap.normalizedQualities()
        val orderedSupported = PluginQuality.preferenceOrder.filter { it in supportedSet }
        val configured = preferredQualities[source] ?: PluginQuality.HIGH
        val effective = resolveEffectiveQualityForPlatform(configured, orderedSupported)
        PlatformQualitySummary(
            source = source,
            supportedQualities = orderedSupported,
            effectiveQuality = effective
        )
    }
}

internal fun resolveEffectiveQualityForPlatform(
    configured: PluginQuality,
    supportedQualities: List<PluginQuality>
): PluginQuality {
    if (supportedQualities.isEmpty()) return configured
    if (configured in supportedQualities) return configured
    return supportedQualities.firstOrNull { it.rank <= configured.rank }
        ?: supportedQualities.last()
}

@Composable
private fun PluginPlaybackQualitySection(
    runtimeState: PluginRuntimeState,
    preferredQualities: Map<PluginSource, PluginQuality>,
    enabled: Boolean,
    onOpenQualitySheet: (PluginSource?) -> Unit
) {
    val liveSummaries = remember(runtimeState.capabilities, preferredQualities) {
        buildPlatformQualitySummaries(runtimeState, preferredQualities)
    }
    var lastStableSummaries by remember { mutableStateOf(liveSummaries) }
    LaunchedEffect(liveSummaries) {
        if (liveSummaries.isNotEmpty()) {
            lastStableSummaries = liveSummaries
        }
    }
    val isTransitioning = liveSummaries.isEmpty() && (!runtimeState.initialized || runtimeState.initializing)
    val summaries = if (isTransitioning && lastStableSummaries.isNotEmpty()) {
        lastStableSummaries
    } else {
        liveSummaries
    }
    val distinctQualities = remember(summaries) {
        summaries.map { it.effectiveQuality }.distinct()
    }
    val showPerPlatformBar = summaries.size > 1 && distinctQualities.size > 1
    val singleQualityLabel = when {
        distinctQualities.size == 1 -> distinctQualities.first().displayName
        else -> (preferredQualities[PluginSource.NETEASE] ?: PluginQuality.HIGH).displayName
    }

    val topCardShape = if (showPerPlatformBar) {
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
    } else {
        RoundedCornerShape(24.dp)
    }
    val bottomBarShape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 24.dp, bottomEnd = 24.dp)

    Column(
        modifier = Modifier.animateContentSize(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "播放音质",
            style = MaterialTheme.typography.labelMedium,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, top = 4.dp)
        )

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Surface(
                onClick = { onOpenQualitySheet(null) },
                enabled = enabled,
                shape = topCardShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.55f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier.size(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "默认音质",
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "按平台配置首选播放与下载音质",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!showPerPlatformBar) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest
                        ) {
                            Text(
                                text = singleQualityLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            if (showPerPlatformBar) {
                Surface(
                    shape = bottomBarShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (enabled) 1f else 0.55f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        summaries.forEach { summary ->
                            Surface(
                                onClick = { onOpenQualitySheet(summary.source) },
                                enabled = enabled,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = summary.source.shortDisplayName(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = summary.effectiveQuality.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun PluginSource.shortDisplayName(): String = when (this) {
    PluginSource.NETEASE -> "网易云"
    PluginSource.QQ_MUSIC -> "QQ"
    PluginSource.KUGOU -> "酷狗"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PluginQualityBottomSheet(
    runtimeState: PluginRuntimeState,
    preferredQualities: Map<PluginSource, PluginQuality>,
    enabled: Boolean,
    initialSource: PluginSource?,
    onDismiss: () -> Unit,
    onQualitySelected: (PluginSource, PluginQuality) -> Unit
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Expanded)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        PluginQualityBottomSheetContent(
            runtimeState = runtimeState,
            preferredQualities = preferredQualities,
            enabled = enabled,
            initialSource = initialSource,
            onQualitySelected = onQualitySelected
        )
    }
}

@Composable
internal fun PluginQualityBottomSheetContent(
    runtimeState: PluginRuntimeState,
    preferredQualities: Map<PluginSource, PluginQuality>,
    enabled: Boolean,
    onQualitySelected: (PluginSource, PluginQuality) -> Unit,
    initialSource: PluginSource? = null
) {
    val summaries = remember(runtimeState.capabilities, preferredQualities) {
        buildPlatformQualitySummaries(runtimeState, preferredQualities)
    }
    val sourceKey = summaries.joinToString("|") { it.source.lxSource }
    var selectedSource by remember(sourceKey, initialSource) {
        mutableStateOf(
            initialSource?.takeIf { target -> summaries.any { it.source == target } }
                ?: summaries.firstOrNull()?.source
        )
    }
    if (selectedSource !in summaries.map { it.source }) {
        selectedSource = summaries.firstOrNull()?.source
    }
    val activeSummary = summaries.firstOrNull { it.source == selectedSource }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = "平台与音质",
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            activeSummary?.let { summary ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = summary.effectiveQuality.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (summaries.isEmpty()) {
            Text(
                text = "音源就绪后，这里会显示可用平台和音质。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
            return
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "支持平台",
                style = MaterialTheme.typography.labelLarge,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            PluginPlatformSegmentedTabs(
                sources = summaries.map { it.source },
                selectedSource = activeSummary?.source,
                onSelectSource = { selectedSource = it }
            )
        }

        if (activeSummary != null) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "首选音质",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                val rows = activeSummary.supportedQualities.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { pair ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            pair.forEach { quality ->
                                PluginQualityOptionTile(
                                    label = quality.displayName,
                                    selected = quality == activeSummary.effectiveQuality,
                                    enabled = enabled,
                                    onClick = { onQualitySelected(activeSummary.source, quality) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginPlatformSegmentedTabs(
    sources: List<PluginSource>,
    selectedSource: PluginSource?,
    onSelectSource: (PluginSource) -> Unit
) {
    if (sources.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val selectedIndex = sources.indexOf(selectedSource).coerceAtLeast(0)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val segmentWidth = maxWidth / sources.size
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "pluginPlatformTabOffset"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                sources.forEach { source ->
                    val isSelected = source == sources[selectedIndex]
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(durationMillis = 160),
                        label = "pluginPlatformTabText_${source.lxSource}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectSource(source)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = source.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = GoogleSansRounded,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginQualityOptionTile(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier
            .height(46.dp)
            .alpha(if (enabled) 1f else 0.5f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = GoogleSansRounded,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "已选择",
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private val MUSIC_SOURCE_ORDER = listOf("wy", "tx", "kg")
