# 站点接口观察记录（2026-12-23）

站点：`https://ios.fanjugou1222.top`（标题「哔咔庇护所」，PWA 名称 PicaShelter；私有研究记录）。

该站是 Vite/React SPA，页面本身不直接包含作品数据；数据由前端 bundle 中的
RouteManager（`macApiRoutes`）、E-Hentai hooks 与 Gallery 组件调用 REST API。
以下是从公开前端 bundle（`/sw.js` 预缓存清单里的 `assets/*.js`）与公开 HTTP 探测得到的
接口事实，用于扩展实现与复核；不包含账号、Cookie、密钥或绕过付费/登录的内容。

## 1. API 线路

`API_HOSTS`（与站点 `macApiRoutes-CLSlByVV.js` 的 endpoints 一致，按顺序自动重试）：

```
https://macapi1.com
https://macapi2.com
https://macapi3.top
https://hk.macapi1.com   https://hk.macapi1.top
https://hk.macapi2.com   https://hk.macapi2.top
https://hk.macapi3.com   https://hk.macapi3.top
```

- 2026-12-23 探测时 9 条线路均返回 HTTP 200 与同一份数据；`macapi1.com` 响应约 0.8s，
  `hk.*` 约 1.5–1.7s。
- 请求为 HTTPS；接口带 CORS，前端会发送 `Origin`/`Referer`。扩展用移动 Chrome UA、
  `Referer: https://ios.fanjugou1222.top/` 与 `Origin: https://ios.fanjugou1222.top`。

## 2. 列表与搜索

`GET {api}/ehentai/galleries`

| 参数 | 取值/说明 |
|---|---|
| `page` | 从 1 开始 |
| `page_size` | 25（与站点一致；本扩展发送 25） |
| `sort` | `latest` / `rating` / `favorites` / `view_count` / `oldest` |
| `time_range` | `all` / `7d` / `30d` |
| `category` | E-Hentai 英文分类值：`Doujinshi`、`Manga`、`Cosplay`、`Artist CG`、`Non-H`、`Misc`… |
| `label` | 内容标签：`uncensored`、`full_color`、`webtoon`、`short`、`long`、`ntr`、`gl`、`futanari`、`loli`、`milf`、`school`、`bl` 等 |
| `q` | 关键词（标题/标签搜索；站点搜索框 → `q`） |
| `uploader` | 上传者精确匹配 |
| `tag` | 可重复；`namespace:value`，如 `tag=female:巨乳&tag=female:双马尾` |
| `show_bl` | 站点默认 `0`（隐藏部分 BL）；本扩展用 `1` 以显示全部（可在筛选里勾选「仅显示非 BL」改回 0） |

响应 JSON 形状：

```json
{
  "total": 136688,
  "page": 1,
  "page_size": 25,
  "items": [
    {
      "_id": "64e244404ecdf21772b5edd9",
      "gallery_id": "4425634",
      "title": "Kiyo - Sparkle❤ [去水印無修正]",
      "jp_title": "",
      "cn_title": "清音的闪耀❤ [去水印無修正]",
      "category": "Cosplay",
      "category_en": "Cosplay",
      "cover_url": "https://ehgt.org/w/02/899/14444-svywcbdl.webp",
      "cover_stored": true,
      "inventory_state": "complete",
      "stored_ratio": 1.0,
      "rating": 4.61,
      "favorited_count": 2114,
      "page_count": 27,
      "language": "Japanese",
      "posted_at": "2026-12-23T09:37:00",
      "tags": {
        "parody": ["崩坏：星穹铁道"],
        "character": ["花火"],
        "cosplayer": ["kiyo"],
        "female": ["项圈", "…"],
        "other": ["仅裸体", "无修正"]
      },
      "uploader": "sdsa123",
      "view_count": 4,
      "is_bl": false,
      "content_labels": ["uncensored", "cosplay"]
    }
  ]
}
```

实测结果（2026-12-23）：

- 无 `show_bl` 时 `total=136688`，`show_bl=1` 时 `total=149034`。
- `category=Manga` → `total=35169`；`category=Doujinshi` → 65546；
  `category=Cosplay` → 35964；`category=Artist CG` → 4；`Non-H` → 2；`Misc` → 5。
  站点直接传中文分类（如 `同人志`）会得到 0，说明 API 要英文 `category_en`；扩展已用英文值。
- `sort=favorites&time_range=7d` 对应站点首页「本周热门」；`latest` 对应「最新上架」。
- 关键词：`q=清音` → 1 条；`q=Kiyo` → 25 条（第 1 页）；`q=Yuuka` → 包含 `Yuuka 2 [Kiyo]`。
- `uploader=sdsa123` → 19 条；`tag=female:项圈` → 11895 条；`label=uncensored` → 11368 条。
- `page=2&page_size=2` 正常翻页。

## 3. 详情

`GET {api}/ehentai/galleries/{_id}`（用列表的 `_id`；传 `gallery_id` 也能查同一作品）

在列表项字段基础上增加：

| 字段 | 说明 |
|---|---|
| `cn_description` | 中文简介（可为空） |
| `file_size` | 如 `"90.76 MiB"` |
| `total_comments` | 评论数 |
| `tags_flat` | `["parody:…","character:…",…]`（本扩展不使用，避免带前缀重复标签；直接使用 `tags` 对象） |
| `url` | 原始 `e-hentai.org/g/{gallery_id}/{token}/` |
| `created_at` / `updated_at` | ISO 时间 |
| `canonical_root_id` / `gallery_ids` / `version_count` | 作品有多个版本（同一作品不同 `gallery_id`）时出现 |

扩展映射：

- `title` = `cn_title` → `jp_title` → `title`（与站点 `h()` 的优先级一致，空串回退）；
- `author` / `artist` = `tags.artist` → `tags.cosplayer` → `uploader`；
- `genre` = 分类（中文） + `content_labels`（映射为中文） + `tags` 的值（去除 `language` 分组，覆盖所有命名空间）；
- `description` = `cn_description`（若存在）+ 原名/日文名 + 分类/页数/语言/评分/收藏/上传者/发布时间/内容标签/标签/站点页面；
- `status = COMPLETED`（图集为完整作品）；
- 发布时间 = `posted_at`，按 `Asia/Shanghai` 解析为 `date_upload`；
- `thumbnail_url`：`cover_stored=true` 时用 `{IMAGE_BASE}/ehentai/gallery/{gallery_id}/cover.webp`，否则回退 `cover_url`；
- 每个作品固定返回 1 个章节：`第 1 话（共 N 页）`，`chapter_number=1`，`scanlator="哔咔庇护所"`。

`POST {api}/ehentai/galleries/{_id}/view` 会自增浏览数；扩展**不调用**它（避免下载/浏览附带副作用）。

## 4. 页集尺寸

`GET {api}/ehentai/galleries/{_id}/image_sizes`

```json
{
  "gallery_id": "4411318",
  "page_count": 27,
  "stored_count": 27,
  "known": 27,
  "missing_pages": [],
  "default_w": 1280,
  "default_h": 1707,
  "h_overrides": [[3,1706],[11,1706],[24,1706],[26,1706]],
  "w_overrides": []
}
```

关键点：

- 这个 `gallery_id` 是**实际图片集版本**，可能不同于详情里的 `gallery_id`。例：
  详情 `_id=4425634`/`gallery_id=4425634`，但 `image_sizes.gallery_id=4411318`（同一作品
  `gallery_ids=["4408895","4411318","4425634"]`；站点阅读器同样使用 `image_sizes.gallery_id`
  拼图片 URL。两个版本的 `/res/1.webp` 实测都可访问，扩展采用 `image_sizes.gallery_id`，
  与站点阅读器行为一致。
- 页数：本示例 27；扩展以 `image_sizes.page_count` 为准，回退到详情 `page_count`。
- `missing_pages`：当前抽样（latest/oldest/view_count 等）全部 `complete`/`stored_ratio=1`，
  未观察到缺页；如果将来出现，扩展仍保留完整页序。

## 5. 图片

| 用途 | URL |
|---|---|
| 封面 | `https://eh.155p2025.net/ehentai/gallery/{gallery_id}/cover.webp` |
| 正文第 n 页 | `https://eh.155p2025.net/ehentai/gallery/{image_sizes.gallery_id}/res/{n}.webp`（n 从 1 开始） |

实测：

- `cover.webp` 19,102 bytes，`image/webp`；`res/1.webp` 200，`image/webp`，约 117–218 KB。
- 图片域名在**不带 Referer**时也可访问；扩展仍在 `imageRequest` 中带站点 Referer 与移动 UA。
- 页面 1 在归心宿主解码成功：`decoded 942x2048`；官网 Mihon 阅读器实际显示第 1 / 723 页。
- 读取到的图片可能是 `image/webp`、`image/jpeg` 等；阅读器根据响应 Content-Type/内容解码。

## 6. 其他可选接口（当前扩展未使用，供后续研究）

- `GET {api}/ehentai/tags?q=cosplay&limit=5` → `{items:[{_id:"female:Cosplay",namespace:"female",value:"Cosplay",count:681},…]}`；
  不带 `q` 时返回热门标签（约 4 KB 列表）。
- `GET {api}/ehentai/content-labels` → 按「性取向/剧情/角色/行为/风格/分类/篇幅」分组的
  `{groups:[{type:"剧情",labels:[{name:"ntr",cn:"NTR",count:12828},…]}]}`。
  本扩展把常用 label 的中文名固定映射在 `PicaShelterJson.CONTENT_LABEL_NAMES`。
- `POST {api}/ehentai/galleries/{_id}/view`。

## 7. 前端来源线索

2026-12-23 下载的站点 bundle 中相关文件：

- `index-*.js`（站点入口、路由表 `/browse`、`/gallery/:id`、`/gallery/:id/read`、`/anime`、`/maccms` 等）；
- `macApiRoutes-*.js`（API 线路列表、探活、自动切换策略）；
- `hooks-Bv1328fH.js`（`/ehentai/galleries`、`/galleries/{id}`、`/image_sizes`、`/tags`、`/content-labels`；
  图片 URL 构造 `eh.155p2025.net/ehentai/gallery/{id}/res/{n}.webp` 与 `cover.webp`）；
- `GalleryBrowse-*.js`、`GalleryDetail-*.js`、`GalleryReader-*.js`（排序/时间/分类/标签参数、阅读页）；
- `constants-zkAkviC-.js`（排序与时间范围取值）。

> 这些是站点公开前端产物；未修改站点、未绕过登录/付费/DRM。站点可能随时调整接口，
> 发现字段变化时先对照此文档与 `PicaShelterJson.kt`。
