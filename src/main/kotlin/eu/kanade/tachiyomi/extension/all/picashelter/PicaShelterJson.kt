package eu.kanade.tachiyomi.extension.all.picashelter

import eu.kanade.tachiyomi.source.model.SManga
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * PicaShelter JSON → Mihon 模型 的纯转换层。
 *
 * 只使用 Mihon 0.21.x（旧扩展 API）与归心内置 Mihon 运行时共同拥有的字段：
 * SManga.url/title/thumbnail_url/artist/author/status/description/genre/initialized
 * 这样同一份 APK 既能被官方 Mihon（v0.21.3 及相近版本）加载，也能被归心的
 * “Mihon 漫画源”加载。
 */
internal object PicaShelterJson {

    private val CONTENT_LABEL_NAMES = mapOf(
        "bl" to "BL / 耽美",
        "gl" to "百合 / GL",
        "ntr" to "NTR",
        "non_con" to "强制",
        "incest" to "乱伦",
        "orgy" to "乱交",
        "defloration" to "破处",
        "femdom" to "女性主导",
        "pregnancy" to "孕妇",
        "loli" to "萝莉",
        "shota" to "正太",
        "futanari" to "扶她",
        "milf" to "熟女",
        "kemonomimi" to "兽耳",
        "monster" to "怪物娘",
        "sisters" to "姐妹",
        "tentacle" to "触手",
        "sm" to "SM 调教",
        "genderbend" to "性转",
        "footjob" to "足交",
        "guro" to "猎奇",
        "full_color" to "全彩",
        "uncensored" to "无修正",
        "webtoon" to "条漫",
        "school" to "制服",
        "ahegao" to "阿黑颜",
        "doujinshi" to "同人志",
        "cosplay" to "写真",
        "short" to "短篇",
        "long" to "长篇",
    )

    private val LANGUAGE_NAMES = mapOf(
        "Japanese" to "日语",
        "Chinese" to "简体中文",
        "ChineseTR" to "繁体中文",
        "ChineseHK" to "繁体中文",
        "English" to "英语",
        "Korean" to "韩语",
    )

    fun nullableString(json: JSONObject, key: String): String? {
        if (!json.has(key) || json.isNull(key)) return null
        return json.optString(key).takeIf { it.isNotBlank() }
    }

    /** 站点前端优先展示 cn_title；没有时用 jp_title，最后用 title。 */
    fun titleOf(item: JSONObject): String {
        return nullableString(item, "cn_title")
            ?: nullableString(item, "jp_title")
            ?: nullableString(item, "title")
            ?: "未知作品"
    }

    fun idOf(item: JSONObject): String? =
        nullableString(item, "_id") ?: nullableString(item, "gallery_id")

    fun galleryIdOf(item: JSONObject): String? =
        nullableString(item, "gallery_id") ?: nullableString(item, "_id")

    fun coverOf(item: JSONObject): String? {
        val gid = galleryIdOf(item)
        val stored = !item.has("cover_stored") || item.optBoolean("cover_stored", false)
        if (stored && gid != null) {
            return "${PicaShelterConfig.IMAGE_BASE}/ehentai/gallery/$gid/cover.webp"
        }
        return nullableString(item, "cover_url")
            ?: gid?.let { "${PicaShelterConfig.IMAGE_BASE}/ehentai/gallery/$it/cover.webp" }
    }

    fun pageCountOf(item: JSONObject): Int =
        item.optInt("page_count", 0).coerceAtLeast(0).let { if (it == 0) 1 else it }

    fun cleanTag(value: String): String =
        value.trim().replace(",", "，").replace("\n", " ").takeIf { it.isNotEmpty() } ?: ""

    /** 合并 tags 对象（去除 language 分组），并保留出现顺序。 */
    fun tagsOf(item: JSONObject): List<String> {
        val result = LinkedHashSet<String>()
        val tags = item.optJSONObject("tags") ?: return emptyList()
        val keys = tags.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key.equals("language", ignoreCase = true)) continue
            val array = tags.optJSONArray(key) ?: continue
            for (i in 0 until array.length()) {
                val value = array.optString(i)
                cleanTag(value).takeIf { it.isNotEmpty() }?.let { result += it }
            }
        }
        return result.toList()
    }

    fun contentLabelsOf(item: JSONObject): List<String> {
        val result = ArrayList<String>()
        val labels = item.optJSONArray("content_labels") ?: item.optJSONArray("content_labels_all")
        if (labels != null) {
            for (i in 0 until labels.length()) {
                val raw = cleanTag(labels.optString(i))
                if (raw.isNotEmpty()) result += CONTENT_LABEL_NAMES[raw] ?: raw
            }
        }
        return result
    }

    fun genresOf(item: JSONObject): List<String> {
        val result = LinkedHashSet<String>()
        nullableString(item, "category")?.let { result += cleanTag(it) }
        result += contentLabelsOf(item)
        result += tagsOf(item)
        return result.filter { it.isNotBlank() }.distinct()
    }

    fun authorOf(item: JSONObject): String? {
        val tags = item.optJSONObject("tags")
        val fromArtist = tags?.optJSONArray("artist")?.let { array ->
            (0 until array.length()).mapNotNull { cleanTag(array.optString(it)).takeIf { s -> s.isNotEmpty() } }
                .joinToString(", ")
        }.orEmpty().ifBlank { null }
        if (fromArtist != null) return fromArtist
        val fromCosplayer = tags?.optJSONArray("cosplayer")?.let { array ->
            (0 until array.length()).mapNotNull { cleanTag(array.optString(it)).takeIf { s -> s.isNotEmpty() } }
                .joinToString(", ")
        }.orEmpty().ifBlank { null }
        if (fromCosplayer != null) return fromCosplayer
        return nullableString(item, "uploader")
    }

    fun descriptionOf(item: JSONObject, title: String, pageCount: Int): String {
        val lines = ArrayList<String>()
        val desc = nullableString(item, "cn_description") ?: nullableString(item, "description")
        if (desc != null) {
            lines += desc.trim()
            lines += ""
        }
        val original = nullableString(item, "title")
        if (original != null && original != title) lines += "原名：$original"
        val jp = nullableString(item, "jp_title")
        if (jp != null && jp != title && jp != original) lines += "日文名：$jp"
        lines += "分类：${nullableString(item, "category_en") ?: nullableString(item, "category") ?: "未知"}"
        lines += "页数：$pageCount"
        nullableString(item, "language")?.let { lines += "语言：${LANGUAGE_NAMES[it] ?: it}" }
        val rating = item.optDouble("rating", Double.NaN)
        if (!rating.isNaN() && rating > 0) lines += "评分：${"%.2f".format(Locale.ROOT, rating)} / 5"
        val favorites = item.optInt("favorited_count", 0)
        if (favorites > 0) lines += "收藏：$favorites"
        nullableString(item, "uploader")?.let { lines += "上传者：$it" }
        nullableString(item, "posted_at")?.let { lines += "发布时间：${it.replace("T", " ")}" }
        val labels = contentLabelsOf(item)
        if (labels.isNotEmpty()) lines += "内容标签：${labels.joinToString("、")}"
        val tags = tagsOf(item)
        if (tags.isNotEmpty()) lines += "标签：${tags.joinToString("、")}"
        nullableString(item, "_id")?.let {
            lines += "站点页面：${PicaShelterConfig.SITE_URL}/gallery/$it"
        }
        lines += "来源：哔咔庇护所（PicaShelter）"
        return lines.joinToString("\n").trim()
    }

    fun toSManga(item: JSONObject): SManga? {
        val mongoId = idOf(item) ?: return null
        val galleryId = galleryIdOf(item) ?: mongoId
        val title = titleOf(item)
        val pageCount = pageCountOf(item)
        val genre = genresOf(item).joinToString(", ")
        val author = authorOf(item)
        return SManga.create().apply {
            url = "/ehentai/galleries/$mongoId"
            this.title = title
            thumbnail_url = coverOf(item)
            this.author = author
            artist = author
            status = SManga.COMPLETED
            description = descriptionOf(item, title, pageCount)
            this.genre = genre
            initialized = true
        }
    }

    /**
     * 将详情 JSON 应用到已有 SManga，并返回 (gallery_id, page_count, date_upload)。
     * 只覆盖可比字段；请求 URL 以调用者传入的 manga.url 为准。
     */
    fun applyDetail(target: SManga, item: JSONObject): DetailInfo {
        val title = titleOf(item)
        val pageCount = pageCountOf(item)
        target.title = title
        target.thumbnail_url = coverOf(item)
        target.author = authorOf(item)
        target.artist = authorOf(item)
        target.status = SManga.COMPLETED
        target.description = descriptionOf(item, title, pageCount)
        target.genre = genresOf(item).joinToString(", ")
        target.initialized = true
        return DetailInfo(
            galleryId = galleryIdOf(item),
            pageCount = pageCount,
            postedAtMillis = parsePostedAt(nullableString(item, "posted_at")),
        )
    }

    data class DetailInfo(
        val galleryId: String?,
        val pageCount: Int,
        val postedAtMillis: Long,
    )

    fun parsePostedAt(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val patterns = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd",
        )
        for (pattern in patterns) {
            try {
                val format = SimpleDateFormat(pattern, Locale.ROOT)
                format.isLenient = false
                format.timeZone = TimeZone.getTimeZone("Asia/Shanghai")
                val parsed = format.parse(raw.trim())
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // 尝试下一个格式
            }
        }
        return 0L
    }

    /** 从我们写入 manga.url / chapter.url 的 "/ehentai/galleries/{id}" 中取回 id。 */
    fun idFromUrl(url: String): String? {
        val clean = url.substringBefore('?').substringBefore('#').trimEnd('/')
        return clean.substringAfterLast('/').takeIf { it.isNotBlank() }
    }

    fun listItems(json: JSONObject): List<SManga>? {
        val array = json.optJSONArray("items") ?: return null
        val result = ArrayList<SManga>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            toSManga(obj)?.let { result += it }
        }
        return result
    }

    fun pageUrlsFor(imageBase: String, galleryId: String, pageCount: Int): List<String> {
        if (pageCount <= 0) return emptyList()
        val result = ArrayList<String>(pageCount)
        for (page in 1..pageCount) {
            result += "$imageBase/ehentai/gallery/$galleryId/res/$page.webp"
        }
        return result
    }
}
