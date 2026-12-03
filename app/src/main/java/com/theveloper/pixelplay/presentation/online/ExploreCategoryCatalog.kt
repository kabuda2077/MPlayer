package com.theveloper.pixelplay.presentation.online

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import com.theveloper.pixelplay.R
import com.theveloper.pixelplay.ui.theme.LocalPixelPlayDarkTheme

enum class ExploreCategoryTone {
    PRIMARY,
    SECONDARY,
    TERTIARY,
    WARM,
    COOL,
    ROSE,
    SAGE,
    INDIGO
}

@Immutable
data class ExploreCategoryStyle(
    val containerStart: Color,
    val containerEnd: Color,
    val titleColor: Color,
    val subtitleColor: Color,
    val badgeBg: Color,
    val accentColor: Color
)

@Immutable
data class ExploreCategorySpec(
    val key: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val neteaseCategory: String,
    val qqQuery: String,
    val icon: ImageVector,
    val tone: ExploreCategoryTone,
    val legacyAliases: Set<String> = emptySet()
)

val EXPLORE_STYLE_CATEGORIES: List<ExploreCategorySpec> = listOf(
    ExploreCategorySpec(
        key = "华语流行",
        titleRes = R.string.explore_style_mandopop,
        subtitleRes = R.string.explore_style_mandopop_sub,
        neteaseCategory = "华语",
        qqQuery = "华语流行",
        icon = Icons.Rounded.MusicNote,
        tone = ExploreCategoryTone.PRIMARY
    ),
    ExploreCategorySpec(
        key = "欧美潮流",
        titleRes = R.string.explore_style_western,
        subtitleRes = R.string.explore_style_western_sub,
        neteaseCategory = "欧美",
        qqQuery = "欧美流行",
        icon = Icons.Rounded.Headphones,
        tone = ExploreCategoryTone.SECONDARY
    ),
    ExploreCategorySpec(
        key = "摇滚力量",
        titleRes = R.string.explore_style_rock,
        subtitleRes = R.string.explore_style_rock_sub,
        neteaseCategory = "摇滚",
        qqQuery = "摇滚",
        icon = Icons.Rounded.GraphicEq,
        tone = ExploreCategoryTone.COOL
    ),
    ExploreCategorySpec(
        key = "说唱嘻哈",
        titleRes = R.string.explore_style_hiphop,
        subtitleRes = R.string.explore_style_hiphop_sub,
        neteaseCategory = "说唱",
        qqQuery = "说唱",
        icon = Icons.Rounded.Whatshot,
        tone = ExploreCategoryTone.WARM
    ),
    ExploreCategorySpec(
        key = "民谣原声",
        titleRes = R.string.explore_style_folk,
        subtitleRes = R.string.explore_style_folk_sub,
        neteaseCategory = "民谣",
        qqQuery = "民谣",
        icon = Icons.Rounded.Album,
        tone = ExploreCategoryTone.SAGE
    ),
    ExploreCategorySpec(
        key = "电子舞曲",
        titleRes = R.string.explore_style_electronic,
        subtitleRes = R.string.explore_style_electronic_sub,
        neteaseCategory = "电子",
        qqQuery = "电音EDM",
        icon = Icons.Rounded.Equalizer,
        tone = ExploreCategoryTone.INDIGO,
        legacyAliases = setOf("电音派对")
    ),
    ExploreCategorySpec(
        key = "动漫游戏",
        titleRes = R.string.explore_style_acg,
        subtitleRes = R.string.explore_style_acg_sub,
        neteaseCategory = "ACG",
        qqQuery = "ACG二次元",
        icon = Icons.Rounded.AutoAwesome,
        tone = ExploreCategoryTone.ROSE
    ),
    ExploreCategorySpec(
        key = "轻音治愈",
        titleRes = R.string.explore_style_chill,
        subtitleRes = R.string.explore_style_chill_sub,
        neteaseCategory = "轻音乐",
        qqQuery = "轻音乐",
        icon = Icons.Rounded.NightsStay,
        tone = ExploreCategoryTone.TERTIARY,
        legacyAliases = setOf("轻松治愈")
    )
)

val ALL_EXPLORE_CATEGORIES: List<ExploreCategorySpec> = EXPLORE_STYLE_CATEGORIES

fun findExploreCategory(key: String): ExploreCategorySpec? {
    val trimmed = key.trim()
    if (trimmed.isEmpty()) return null
    return ALL_EXPLORE_CATEGORIES.firstOrNull { spec ->
        spec.key == trimmed ||
            spec.neteaseCategory == trimmed ||
            trimmed in spec.legacyAliases
    }
}

@Composable
fun resolveExploreCategoryStyle(tone: ExploreCategoryTone): ExploreCategoryStyle {
    val isDark = LocalPixelPlayDarkTheme.current
    val cs = MaterialTheme.colorScheme
    val baseSurface = cs.surfaceContainerHigh

    val (tintSeed, accentSeed) = when (tone) {
        ExploreCategoryTone.PRIMARY -> cs.primaryContainer to cs.primary
        ExploreCategoryTone.SECONDARY -> cs.secondaryContainer to cs.secondary
        ExploreCategoryTone.TERTIARY -> cs.tertiaryContainer to cs.tertiary
        ExploreCategoryTone.WARM -> Color(if (isDark) 0xFF5A3825 else 0xFFFFE5D4) to Color(if (isDark) 0xFFFFB58A else 0xFFC25E28)
        ExploreCategoryTone.COOL -> Color(if (isDark) 0xFF233B4D else 0xFFD9EEFA) to Color(if (isDark) 0xFF8FD0FA else 0xFF216488)
        ExploreCategoryTone.ROSE -> Color(if (isDark) 0xFF52293C else 0xFFFFDFE9) to Color(if (isDark) 0xFFFFA8CB else 0xFFB83B6D)
        ExploreCategoryTone.SAGE -> Color(if (isDark) 0xFF254235 else 0xFFD9F3E4) to Color(if (isDark) 0xFF94D8B5 else 0xFF286E4E)
        ExploreCategoryTone.INDIGO -> Color(if (isDark) 0xFF2C3258 else 0xFFE2E6FF) to Color(if (isDark) 0xFFAAB4FF else 0xFF4553A6)
    }

    val startTintRatio = if (isDark) 0.58f else 0.72f
    val endTintRatio = if (isDark) 0.34f else 0.45f
    val containerStart = lerp(baseSurface, tintSeed, startTintRatio)
    val containerEnd = lerp(cs.surfaceContainer, tintSeed, endTintRatio)

    // Harmonize slightly with primaryContainer so all cards live coherently under Material You dynamic theme
    val harmonizedStart = lerp(containerStart, cs.primaryContainer, if (isDark) 0.14f else 0.10f)
    val harmonizedEnd = lerp(containerEnd, cs.secondaryContainer, if (isDark) 0.10f else 0.08f)

    return ExploreCategoryStyle(
        containerStart = harmonizedStart,
        containerEnd = harmonizedEnd,
        titleColor = cs.onSurface,
        subtitleColor = cs.onSurfaceVariant,
        badgeBg = accentSeed.copy(alpha = if (isDark) 0.22f else 0.14f),
        accentColor = lerp(accentSeed, cs.primary, 0.22f)
    )
}
