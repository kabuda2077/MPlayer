package com.theveloper.pixelplay.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.theveloper.pixelplay.data.model.OnlineSongMapper
import com.theveloper.pixelplay.presentation.viewmodel.ColorSchemePair
import com.theveloper.pixelplay.presentation.viewmodel.ThemeStateHolder
import com.theveloper.pixelplay.ui.theme.GoogleSansRounded
import com.theveloper.pixelplay.ui.theme.LocalPixelPlayDarkTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

private val EmptyUniformCardColorSchemeFlow = MutableStateFlow<ColorSchemePair?>(null).asStateFlow()

/**
 * Shared 4:3 gradient-fade 2-line media grid card used across Online recommendations,
 * Explore categories, and Library playlists. Extracts per-artwork dynamic colors via
 * [themeStateHolder] (matching the Album grid visual language) and blends the cover
 * smoothly from top to bottom into the extracted container tone.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UniformMediaGridCard(
    title: String,
    subtitle: String,
    artworkUri: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    themeStateHolder: ThemeStateHolder? = null,
    isSelected: Boolean = false,
    containerColorOverride: Color? = null,
    topStartBadge: (@Composable BoxScope.() -> Unit)? = null,
    topEndBadge: (@Composable BoxScope.() -> Unit)? = null
) {
    val cardShape = remember { AbsoluteSmoothCornerShape(20.dp, 60) }
    val resolvedArtwork = remember(artworkUri) {
        OnlineSongMapper.normalizeArtworkUrl(artworkUri)
    }

    val colorSchemeFlow = remember(resolvedArtwork, themeStateHolder) {
        if (!resolvedArtwork.isNullOrBlank() && themeStateHolder != null) {
            themeStateHolder.getAlbumColorSchemeFlow(resolvedArtwork)
        } else {
            EmptyUniformCardColorSchemeFlow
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

    val targetContainerColor = containerColorOverride
        ?: extractedScheme?.primaryContainer
        ?: currentMaterialColorScheme.surfaceContainerLow
    val targetTitleColor = if (containerColorOverride != null) {
        currentMaterialColorScheme.onSecondaryContainer
    } else {
        extractedScheme?.onPrimaryContainer ?: currentMaterialColorScheme.onSurface
    }
    val targetSubtitleColor = if (containerColorOverride != null) {
        currentMaterialColorScheme.onSecondaryContainer.copy(alpha = 0.8f)
    } else {
        extractedScheme?.onPrimaryContainer?.copy(alpha = 0.8f)
            ?: currentMaterialColorScheme.onSurfaceVariant
    }

    val animatedContainerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = tween(durationMillis = 260),
        label = "uniformCardContainerColor"
    )
    val animatedTitleColor by animateColorAsState(
        targetValue = targetTitleColor,
        animationSpec = tween(durationMillis = 260),
        label = "uniformCardTitleColor"
    )
    val animatedSubtitleColor by animateColorAsState(
        targetValue = targetSubtitleColor,
        animationSpec = tween(durationMillis = 260),
        label = "uniformCardSubtitleColor"
    )

    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 0.985f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "uniformCardSelectionScale"
    )
    val selectionBorderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.dp else 0.dp,
        animationSpec = tween(durationMillis = 220),
        label = "uniformCardSelectionBorder"
    )

    val gradientBrush = remember(animatedContainerColor) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to animatedContainerColor.copy(alpha = 0.00f),
                0.22f to animatedContainerColor.copy(alpha = 0.05f),
                0.48f to animatedContainerColor.copy(alpha = 0.22f),
                0.74f to animatedContainerColor.copy(alpha = 0.62f),
                0.92f to animatedContainerColor.copy(alpha = 0.90f),
                1.00f to animatedContainerColor
            )
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .scale(selectionScale)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = selectionBorderWidth,
                        color = currentMaterialColorScheme.primary,
                        shape = cardShape
                    )
                } else {
                    Modifier
                }
            )
            .clip(cardShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = animatedContainerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .background(color = animatedContainerColor, shape = cardShape)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
            ) {
                if (!resolvedArtwork.isNullOrBlank()) {
                    SmartImage(
                        model = resolvedArtwork,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        targetSize = SmartImageGridTargetSize,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(currentMaterialColorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = currentMaterialColorScheme.primary.copy(alpha = 0.65f),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(gradientBrush)
                )

                topStartBadge?.invoke(this)
                topEndBadge?.invoke(this)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = animatedTitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = animatedSubtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun UniformMediaPlatformBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}
