# Mihon v0.21.3 Source API 兼容层（仅编译用）

这些 `.kt` 文件取自 Mihon（原 Tachiyomi）开源的 `source-api` 模块，标签
`v0.21.3`（https://github.com/mihonapp/mihon/tree/v0.21.3/source-api），
Apache License 2.0，许可全文见同目录 `LICENSE`。

- `Source.kt`、`CatalogueSource.kt`、`online/HttpSource.kt`：旧版扩展 API 的抽象；
- `model/*.kt`：旧版 `SManga` / `SChapter` / `Page` / `MangasPage` / `Filter*` / `SMangaUpdate` 等。
- `FilterList.kt`：移除了 `androidx.compose.runtime.Stable` 注解与其 import，纯为
  无 Compose 依赖的离线编译；方法的 JVM 字节码签名不变。

用途：让扩展编译结果只引用 `v0.21.3` 和归心新运行时都拥有的旧字段/构造函数/方法：

- `SManga`：`url`、`title`、`thumbnail_url`、`artist`、`author`、`status`、`description`、
  `genre`、`initialized`、`memo`；
- `SChapter`：`url`、`name`、`chapter_number`、`scanlator`、`date_upload`、`memo`；
- `SMangaUpdate(manga, chapters)`、`MangasPage(mangas, hasNextPage)`；
- `Page(index, url, imageUrl)` 旧构造器（JVM 合成默认构造器）；
- `HttpSource`：`headersBuilder()`、`headers`、`client`、`getImage(page)`（宿主调用）、
  `imageRequest(page)`、`getImageUrl(page)`、`getMangaUrl`、`getChapterUrl`。

网络、协程、OkHttp 等实现类不在这里；编译时从宿主运行时 classpath 提供，运行时不打进 APK。
因此该目录是 **compileOnly** 兼容层，不参与最终 dex。
