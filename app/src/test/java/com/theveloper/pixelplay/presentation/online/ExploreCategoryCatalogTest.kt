package com.theveloper.pixelplay.presentation.online

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ExploreCategoryCatalogTest {

    @Test
    fun allCategories_haveUniqueKeysAndNonBlankPlatformMappings() {
        val keys = ALL_EXPLORE_CATEGORIES.map { it.key }
        assertThat(keys).containsNoDuplicates()
        assertThat(EXPLORE_STYLE_CATEGORIES).hasSize(8)

        ALL_EXPLORE_CATEGORIES.forEach { spec ->
            assertThat(spec.neteaseCategory).isNotEmpty()
            assertThat(spec.qqQuery).isNotEmpty()
            assertThat(findExploreCategory(spec.key)).isEqualTo(spec)
        }
    }

    @Test
    fun findExploreCategory_resolvesLegacyAliasesAndNeteaseCategories() {
        assertThat(findExploreCategory("电音派对")?.key).isEqualTo("电子舞曲")
        assertThat(findExploreCategory("轻松治愈")?.key).isEqualTo("轻音治愈")
        assertThat(findExploreCategory("ACG")?.key).isEqualTo("动漫游戏")
        assertThat(findExploreCategory("unknown-category")).isNull()
    }
}
