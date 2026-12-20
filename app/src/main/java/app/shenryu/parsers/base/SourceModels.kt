package app.shenryu.parsers.base

import app.shenryu.core.model.ShowResponse

data class SourcePageResult(
    val items: List<ShowResponse>,
    val hasNextPage: Boolean,
)

data class SourceShowDetails(
    val title: String,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val author: String? = null,
    val status: String? = null,
)

sealed interface SourceFilterItem {
    val name: String

    data class Header(override val name: String) : SourceFilterItem
    data class Separator(override val name: String = "") : SourceFilterItem

    data class CheckBox(
        override val name: String,
        val state: Boolean,
        val onChange: (Boolean) -> Unit,
    ) : SourceFilterItem

    data class TriState(
        override val name: String,
        val state: Int,
        val onChange: (Int) -> Unit,
    ) : SourceFilterItem

    data class Text(
        override val name: String,
        val state: String,
        val onChange: (String) -> Unit,
    ) : SourceFilterItem

    data class Select(
        override val name: String,
        val values: List<String>,
        val state: Int,
        val onChange: (Int) -> Unit,
    ) : SourceFilterItem

    data class Sort(
        override val name: String,
        val values: List<String>,
        val selectedIndex: Int?,
        val ascending: Boolean,
        val onChange: (index: Int, ascending: Boolean) -> Unit,
    ) : SourceFilterItem

    data class Group(
        override val name: String,
        val children: List<SourceFilterItem>,
    ) : SourceFilterItem
}
