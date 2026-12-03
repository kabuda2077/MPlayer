package com.theveloper.pixelplay.data.plugin

import com.google.common.truth.Truth.assertThat
import com.theveloper.pixelplay.presentation.plugin.resolveEffectiveQualityForPlatform
import org.junit.jupiter.api.Test

class PluginAudioSourceResolverPlanTest {

    @Test
    fun `fallback attempts match origin target quality across all platforms without capping by fallback defaults`() {
        val plan = PluginAudioSourceResolver.buildAttemptPlan(
            sources = listOf(PluginSource.NETEASE, PluginSource.KUGOU, PluginSource.QQ_MUSIC),
            targetQuality = PluginQuality.HIRES
        )

        // First tier tries target quality HIRES on origin first, then fallback platforms at the same quality
        assertThat(plan.take(3).map { it.targetSource to it.quality }).containsExactly(
            PluginSource.NETEASE to PluginQuality.HIRES,
            PluginSource.KUGOU to PluginQuality.HIRES,
            PluginSource.QQ_MUSIC to PluginQuality.HIRES
        ).inOrder()

        // Never requests higher than the song's origin target quality (e.g. does not jump to MASTER/ATMOS+)
        assertThat(plan.all { it.quality.rank <= PluginQuality.HIRES.rank }).isTrue()
        assertThat(plan.all { it.targetPreferredQuality == PluginQuality.HIRES }).isTrue()
    }

    @Test
    fun `descending order preserves origin first at every quality tier`() {
        val plan = PluginAudioSourceResolver.buildAttemptPlan(
            sources = listOf(PluginSource.QQ_MUSIC, PluginSource.NETEASE, PluginSource.KUGOU),
            targetQuality = PluginQuality.LOSSLESS
        )

        assertThat(plan.map { it.targetSource to it.quality }).containsExactly(
            PluginSource.QQ_MUSIC to PluginQuality.LOSSLESS,
            PluginSource.NETEASE to PluginQuality.LOSSLESS,
            PluginSource.KUGOU to PluginQuality.LOSSLESS,
            PluginSource.QQ_MUSIC to PluginQuality.HIGH,
            PluginSource.NETEASE to PluginQuality.HIGH,
            PluginSource.KUGOU to PluginQuality.HIGH,
            PluginSource.QQ_MUSIC to PluginQuality.LOW,
            PluginSource.NETEASE to PluginQuality.LOW,
            PluginSource.KUGOU to PluginQuality.LOW
        ).inOrder()
    }

    @Test
    fun `effective platform quality clamps unsupported configured quality to highest supported below it`() {
        val neteaseSupported = listOf(
            PluginQuality.MASTER,
            PluginQuality.ATMOS,
            PluginQuality.HIRES,
            PluginQuality.HI_RES,
            PluginQuality.LOSSLESS,
            PluginQuality.HIGH,
            PluginQuality.LOW
        )

        assertThat(
            resolveEffectiveQualityForPlatform(PluginQuality.ATMOS_PLUS, neteaseSupported)
        ).isEqualTo(PluginQuality.ATMOS)

        assertThat(
            resolveEffectiveQualityForPlatform(PluginQuality.HIRES, neteaseSupported)
        ).isEqualTo(PluginQuality.HIRES)
    }
}
