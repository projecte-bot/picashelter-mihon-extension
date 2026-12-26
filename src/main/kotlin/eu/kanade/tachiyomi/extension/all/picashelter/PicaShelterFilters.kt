package eu.kanade.tachiyomi.extension.all.picashelter

import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList

/**
 * 搜索 / 浏览筛选项。
 *
 * 站点前端（GalleryBrowse）支持：
 *   sort       latest / rating / favorites / view_count / oldest
 *   time_range all / 7d / 30d
 *   category   EH 分类（Doujinshi / Manga / Cosplay / ...）
 *   label      内容标签（uncensored / full_color / ...）
 *   q          关键词搜索
 *   uploader   上传者
 *   tag        可重复的 namespace:value（如 female:巨乳）
 *   show_bl    是否包含 BL
 *
 * 这里全部以 Mihon / 归心 通用的 Filter 子类表达。
 */
internal class SortFilter : Filter.Select<String>(
    "排序",
    arrayOf("最新", "评分", "收藏", "浏览", "最早"),
)

internal class TimeRangeFilter : Filter.Select<String>(
    "时间范围",
    arrayOf("全部", "最近 7 天", "最近 30 天"),
)

internal class CategoryFilter : Filter.Select<String>(
    "分类",
    arrayOf("全部", "同人志", "漫画", "Cosplay", "画师 CG", "非 H", "其他"),
)

internal class ContentLabelFilter : Filter.Select<String>(
    "内容标签",
    arrayOf(
        "全部",
        "无修正",
        "全彩",
        "条漫",
        "短篇",
        "长篇",
        "NTR",
        "百合 / GL",
        "扶她",
        "萝莉",
        "熟女",
        "制服",
        "BL / 耽美",
    ),
)

internal class HideBlFilter : Filter.CheckBox("仅显示非 BL", false)

internal class UploaderFilter : Filter.Text("上传者（精确匹配）")

internal class TagsFilter : Filter.Text("标签（namespace:值，空格分隔，如 female:巨乳）")

internal object PicaShelterFilters {
    val SORTS = arrayOf("latest", "rating", "favorites", "view_count", "oldest")
    val TIME_RANGES = arrayOf("all", "7d", "30d")
    val CATEGORIES = arrayOf("Doujinshi", "Manga", "Cosplay", "Artist CG", "Non-H", "Misc")
    val LABELS = arrayOf(
        "uncensored",
        "full_color",
        "webtoon",
        "short",
        "long",
        "ntr",
        "gl",
        "futanari",
        "loli",
        "milf",
        "school",
        "bl",
    )

    fun build(): FilterList = FilterList(
        SortFilter(),
        TimeRangeFilter(),
        CategoryFilter(),
        ContentLabelFilter(),
        HideBlFilter(),
        UploaderFilter(),
        TagsFilter(),
    )
}
