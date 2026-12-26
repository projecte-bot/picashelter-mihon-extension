package eu.kanade.tachiyomi.extension.all.picashelter

import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 哔咔庇护所（PicaShelter，https://ios.fanjugou1222.top）的 Mihon / Tachiyomi 扩展。
 *
 * 可安装在：
 *  - 官方 Mihon（以 v0.21.3 的 Source API 为兼容基线）
 *  - 归心 v3.48 的「Mihon 漫画源」（同一套接口，新增字段向后兼容）
 *
 * 站点是 PWA；实际数据来自站点前端的 ehentai REST API 与 eh.155p2025.net 图片服务。
 * 本扩展不抓 HTML，不模拟登录，也不需要任何私有凭据。
 */
class PicaShelter : HttpSource() {

    override val name: String = "哔咔庇护所"
    /**
     * 官方 Mihon 0.21.x 的 Source API 使用 "all" 表示多语言；新版 API 会由
     * Source.language 自动归一化为 "mul"。这里必须写 "all"，否则官方 Mihon
     * 的源列表不认识 "mul" 这个旧式语言代码，会把源过滤掉。
     */
    override val lang: String = "all"
    override val supportsLatest: Boolean = true
    override val baseUrl: String = PicaShelterConfig.API_HOSTS.first()
    override val versionId: Int = 1

    /**
     * 用宿主 client 的副本做 API JSON 请求：保留宿主的网络拦截器/UA/代理配置，
     * 只增加整体超时，避免某条死线路把整个请求拖到一两分钟。
     */
    private val apiClient: OkHttpClient by lazy {
        client.newBuilder()
            .callTimeout(40, TimeUnit.SECONDS)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override fun getHomeUrl(): String = PicaShelterConfig.SITE_URL

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .set("Accept", "application/json, text/plain, */*")
        .set("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
        .set("Referer", "${PicaShelterConfig.SITE_URL}/")
        .set("Origin", PicaShelterConfig.SITE_URL)

    // ------------------------------------------------------------ 列表 / 搜索

    override suspend fun getPopularManga(page: Int): MangasPage = fetchList(
        page = page,
        params = listOf(
            "sort" to "favorites",
            "time_range" to "7d",
            "show_bl" to "1",
        ),
    )

    override suspend fun getLatestUpdates(page: Int): MangasPage = fetchList(
        page = page,
        params = listOf(
            "sort" to "latest",
            "time_range" to "all",
            "show_bl" to "1",
        ),
    )

    override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage {
        val sortIndex = filters.filterIsInstance<SortFilter>().firstOrNull()?.state ?: 0
        val timeIndex = filters.filterIsInstance<TimeRangeFilter>().firstOrNull()?.state ?: 0
        val categoryIndex = filters.filterIsInstance<CategoryFilter>().firstOrNull()?.state ?: 0
        val labelIndex = filters.filterIsInstance<ContentLabelFilter>().firstOrNull()?.state ?: 0
        val hideBl = filters.filterIsInstance<HideBlFilter>().firstOrNull()?.state == true
        val uploader = filters.filterIsInstance<UploaderFilter>().firstOrNull()?.state?.trim().orEmpty()
        val tagText = filters.filterIsInstance<TagsFilter>().firstOrNull()?.state?.trim().orEmpty()

        val params = ArrayList<Pair<String, String>>()
        params += "sort" to PicaShelterFilters.SORTS.getOrElse(sortIndex) { "latest" }
        params += "time_range" to PicaShelterFilters.TIME_RANGES.getOrElse(timeIndex) { "all" }
        params += "show_bl" to if (hideBl) "0" else "1"
        if (categoryIndex > 0) {
            PicaShelterFilters.CATEGORIES.getOrNull(categoryIndex - 1)?.let { params += "category" to it }
        }
        if (labelIndex > 0) {
            PicaShelterFilters.LABELS.getOrNull(labelIndex - 1)?.let { params += "label" to it }
        }
        if (query.isNotBlank()) params += "q" to query.trim()
        if (uploader.isNotEmpty()) params += "uploader" to uploader
        if (tagText.isNotEmpty()) {
            tagText.split(Regex("[\\s,，]+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { params += "tag" to it }
        }
        return fetchList(page = page, params = params)
    }

    private suspend fun fetchList(page: Int, params: List<Pair<String, String>>): MangasPage {
        val safePage = page.coerceAtLeast(1)
        val query = ArrayList<Pair<String, String>>(params.size + 2)
        query += "page" to safePage.toString()
        query += "page_size" to PicaShelterConfig.PAGE_SIZE.toString()
        query += params
        val json = apiGet("/ehentai/galleries", query)
        val items = PicaShelterJson.listItems(json)
            ?: throw IOException("PicaShelter 返回了无法识别的列表数据")
        val total = json.optInt("total", -1)
        val pageSize = json.optInt("page_size", 0).takeIf { it > 0 } ?: PicaShelterConfig.PAGE_SIZE
        val current = json.optInt("page", 0).takeIf { it > 0 } ?: safePage
        val hasNext = items.isNotEmpty() && if (total >= 0) {
            current.toLong() * pageSize.toLong() < total.toLong()
        } else {
            items.size >= pageSize
        }
        return MangasPage(items, hasNext)
    }

    // ------------------------------------------------------------ 详情 / 章节

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val id = PicaShelterJson.idFromUrl(manga.url)
            ?: throw IOException("无法从作品地址解析 ID：${manga.url}")
        val json = apiGet("/ehentai/galleries/${encodeSegment(id)}")

        // 用 create() 逐字段复制旧 API 字段，兼容官方 Mihon 0.21.x 与归心运行时。
        val updated = SManga.create().apply {
            url = manga.url
            title = manga.title
            thumbnail_url = manga.thumbnail_url
            author = manga.author
            artist = manga.artist
            status = manga.status
            description = manga.description
            genre = manga.genre
            initialized = manga.initialized
        }
        val info = PicaShelterJson.applyDetail(updated, json)
        val newChapters = if (fetchChapters) {
            listOf(buildChapter(manga.url, info))
        } else {
            chapters
        }
        return SMangaUpdate(updated, newChapters)
    }

    private fun buildChapter(mangaUrl: String, info: PicaShelterJson.DetailInfo): SChapter {
        val pages = if (info.pageCount > 1) "（共 ${info.pageCount} 页）" else ""
        return SChapter.create().apply {
            url = mangaUrl
            name = "第 1 话$pages"
            chapter_number = 1f
            scanlator = "哔咔庇护所"
            date_upload = info.postedAtMillis
        }
    }

    // ------------------------------------------------------------ 页面 / 图片

    override suspend fun getPageList(chapter: SChapter): List<Page> {
        val id = PicaShelterJson.idFromUrl(chapter.url)
            ?: throw IOException("无法从章节地址解析 ID：${chapter.url}")

        var galleryId: String? = null
        var pageCount = 0
        // image_sizes 返回实际可用的图片集 gallery_id（同一作品的某个版本）与页数。
        val sizes = try {
            apiGet("/ehentai/galleries/${encodeSegment(id)}/image_sizes")
        } catch (e: IOException) {
            null
        }
        if (sizes != null) {
            galleryId = PicaShelterJson.nullableString(sizes, "gallery_id")
            pageCount = sizes.optInt("page_count", 0)
        }
        // 个别作品/接口变动时回退到详情接口。
        if (galleryId.isNullOrBlank() || pageCount <= 0) {
            val detail = apiGet("/ehentai/galleries/${encodeSegment(id)}")
            galleryId = galleryId?.takeIf { it.isNotBlank() }
                ?: PicaShelterJson.galleryIdOf(detail)
                ?: id
            pageCount = pageCount.takeIf { it > 0 } ?: detail.optInt("page_count", 0)
        }
        val gid = galleryId?.takeIf { it.isNotBlank() }
            ?: throw IOException("PicaShelter 未返回图片集 ID")
        if (pageCount <= 0) throw IOException("PicaShelter 返回的页面数为 0")

        // 站点图片集由 /res/{n}.webp 按页序提供；即使 image_sizes 标出缺页，
        // 也保留完整页码顺序，让读者的错误页与站点本身一致。
        val pages = PicaShelterJson.pageUrlsFor(PicaShelterConfig.IMAGE_BASE, gid, pageCount)
        return pages.mapIndexed { index, imageUrl ->
            Page(index, imageUrl, imageUrl)
        }
    }

    override suspend fun getImageUrl(page: Page): String = page.imageUrl ?: page.url

    override fun imageRequest(page: Page): Request {
        val target = page.imageUrl ?: page.url
        return Request.Builder()
            .url(target)
            .header("User-Agent", PicaShelterConfig.USER_AGENT)
            .header("Referer", "${PicaShelterConfig.SITE_URL}/")
            .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            .build()
    }

    // ------------------------------------------------------------ 链接 / 设置

    override fun getMangaUrl(manga: SManga): String {
        val id = PicaShelterJson.idFromUrl(manga.url) ?: return "${PicaShelterConfig.SITE_URL}/"
        return "${PicaShelterConfig.SITE_URL}/gallery/$id"
    }

    override fun getChapterUrl(chapter: SChapter): String {
        val id = PicaShelterJson.idFromUrl(chapter.url) ?: return "${PicaShelterConfig.SITE_URL}/"
        return "${PicaShelterConfig.SITE_URL}/gallery/$id/read"
    }

    override fun getFilterList(): FilterList = PicaShelterFilters.build()

    // ------------------------------------------------------------ HTTP / 线路切换

    private suspend fun apiGet(path: String, params: List<Pair<String, String>> = emptyList()): JSONObject =
        withContext(Dispatchers.IO) { apiGetBlocking(path, params) }

    private fun apiGetBlocking(path: String, params: List<Pair<String, String>>): JSONObject {
        val encoded = encodeParams(params)
        val suffix = if (encoded.isEmpty()) path else "$path?$encoded"
        val errors = ArrayList<String>()
        var fatal = false
        for (host in PicaShelterConfig.API_HOSTS) {
            val url = "${host.trimEnd('/')}$suffix"
            try {
                apiClient.newCall(
                    Request.Builder()
                        .url(url)
                        .headers(headers)
                        .get()
                        .build(),
                ).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        errors += "HTTP ${response.code} @ ${host.substringAfter("://")}"
                        if (response.code == 400 || response.code == 404) fatal = true
                        return@use
                    }
                    val json = try {
                        JSONObject(body)
                    } catch (t: Exception) {
                        errors += "JSON 解析失败 @ ${host.substringAfter("://")}: ${t.message.orEmpty().take(60)}"
                        return@use
                    }
                    return json
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Exception) {
                errors += "${t.javaClass.simpleName} @ ${host.substringAfter("://")}: ${t.message.orEmpty().take(80)}"
            }
            if (fatal) break
        }
        val detail = errors.take(4).joinToString("；").ifBlank { "未知错误" }
        throw IOException("哔咔庇护所接口请求失败：$detail")
    }

    private fun encodeParams(params: List<Pair<String, String>>): String =
        params.joinToString("&") { (key, value) ->
            "${encodeSegment(key)}=${encodeSegment(value)}"
        }

    private fun encodeSegment(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
