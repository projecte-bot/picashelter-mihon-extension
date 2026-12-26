package eu.kanade.tachiyomi.extension.all.picashelter

/**
 * PicaShelter（哔咔庇护所）扩展的常量。
 *
 * 该站点是一个 PWA 前端，数据通过若干可轮换的 API 域名提供：
 *   GET  {api}/ehentai/galleries?page=1&page_size=25&...
 *   GET  {api}/ehentai/galleries/{_id}
 *   GET  {api}/ehentai/galleries/{_id}/image_sizes
 * 图片由单独的图片域名提供：
 *   {imageBase}/ehentai/gallery/{gallery_id}/cover.webp
 *   {imageBase}/ehentai/gallery/{gallery_id}/res/{page}.webp
 *
 * 这里不保存任何登录凭据/Cookie；站点公开接口即可完成热门、最新、搜索、
 * 详情与图片阅读。如后续站点更换线路，只需调整 [API_HOSTS]、[IMAGE_BASE] 和 [SITE_URL]。
 */
internal object PicaShelterConfig {
    const val VERSION_NAME = "1.0.0"
    const val VERSION_CODE = 1

    /** 站点前端（用于“在浏览器中打开”、Referer / Origin，以及用户阅读的页面地址）。 */
    const val SITE_URL = "https://ios.fanjugou1222.top"

    /** 图片直链域名（cover.webp / res/{n}.webp）。 */
    const val IMAGE_BASE = "https://eh.155p2025.net"

    /**
     * API 线路。优先使用普通线路，失败后自动切换 HK 线路。
     * 这些域名与站点前端 macApiRoutes 中的线路一致。
     */
    val API_HOSTS: List<String> = listOf(
        "https://macapi1.com",
        "https://macapi2.com",
        "https://macapi3.top",
        "https://hk.macapi1.com",
        "https://hk.macapi1.top",
        "https://hk.macapi2.com",
        "https://hk.macapi2.top",
        "https://hk.macapi3.com",
        "https://hk.macapi3.top",
    )

    /** 每页作品数。API 支持任意 page_size，这里取与站点相同的 25。 */
    const val PAGE_SIZE = 25

    /** 向站点/API 声明自己是移动浏览器，降低被 CDN 拒绝的概率。 */
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/133.0.0.0 Mobile Safari/537.36"
}
