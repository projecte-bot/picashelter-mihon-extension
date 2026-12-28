# 哔咔庇护所（PicaShelter）Mihon 扩展源码

> **内容提示：** 本项目面向含 18+ 内容的站点，仅适合达到所在地区法定年龄的用户。
> 请自行确认当地法律、站点条款与内容合规要求。
>
> Git 源码树只包含可公开分享的源码与构建资料，**不包含**签名密钥库、界面截图、
> 测试日志、设备信息或本机构建路径。预编译 APK 只作为 [GitHub Release][release]
> 的二进制资产单独发布，不提交到 Git。

这是一个独立的第三方 Mihon / Tachiyomi 扩展源码项目。扩展从站点公开接口读取图集列表、
搜索结果与详情，并把章节和图片地址交给宿主应用处理；不包含账号、Cookie、登录或付费接口，
也不绕过登录、付费或 DRM。

## 功能

- 浏览本周热门与最新上架；
- 关键词搜索；
- 按排序、时间范围、分类、内容标签筛选；
- 上传者精确匹配与多标签筛选；
- 从公开接口读取详情、页数与页面列表；
- 图片请求附带移动 UA、`Referer` 与 `Origin`；
- 在 9 条 API 线路间自动重试与切换。

## 目录结构

```text
.
├── src/main/kotlin/.../picashelter/
│   ├── PicaShelter.kt          # HttpSource 实现：列表、搜索、详情、章节、图片、线路重试
│   ├── PicaShelterConfig.kt    # API 域名、图片域名、站点地址、UA、分页大小
│   ├── PicaShelterFilters.kt   # Filter 子类与筛选值映射
│   └── PicaShelterJson.kt      # JSON 到 Mihon 数据模型的转换
├── manifest/AndroidManifest.xml
├── res/mipmap-*/ic_launcher.png
├── api-compat/mihon-0.21.3/    # 编译用旧版 Source API 兼容层（Apache-2.0）
├── tools/
│   ├── build.ps1               # kotlinc + d8 + aapt2 + zipalign + 可选 apksigner
│   └── add_dex.py              # 把 classes.dex 合并到资源 APK
├── docs/
│   ├── API_ENDPOINTS.md        # 公开前端接口的观察记录
│   └── BUILD.md                # 构建环境与步骤
├── LICENSE
└── NOTICE.md
```

## 兼容性说明

扩展以 Mihon v0.21.3 的旧 `Source` API 为编译基线，使用 `api-compat/mihon-0.21.3` 只引用
旧运行时仍保留的字段、构造器和方法。兼容层只参与编译，不会打包进最终 APK。原始项目记录
该源码面向官方 Mihon 0.21.x 及保留了旧 API 的归心运行时；具体宿主版本的兼容性需要自行验证。

## 预编译版本

[v1.0.0 Release][release] 提供签名成品：

- `picashelter-mihon-v1.0.0.apk`：可安装的 Mihon/Tachiyomi 扩展；
- `picashelter-mihon-v1.0.0.apk.idsig`：可选的 Android v4 签名附属文件，普通安装只需 APK。

这些文件是 Release 的二进制资产，不进入 Git 源码树。下载后请核对 Release 页面列出的
SHA-256 和签名证书指纹。

## 构建

源码仓库不附带签名密钥或宿主运行时。构建前请准备 JDK 17、Android SDK、Android build-tools、
Kotlin 编译器、Mihon/OkHttp/Kotlin 等编译依赖，以及一个**仅供本地测试使用**的签名密钥库。

完整参数和步骤见 [`docs/BUILD.md`](docs/BUILD.md)。最短命令示例：

```powershell
pwsh -NoProfile -File ./tools/build.ps1 `
  -Jdk 'C:\path\to\jdk-17' `
  -AndroidJar 'C:\path\to\android.jar' `
  -BuildTools 'C:\path\to\build-tools' `
  -RuntimeWork 'C:\path\to\runtime-work' `
  -Keystore 'C:\path\to\local-debug.keystore' `
  -KeyAlias 'picashelter'
```

签名口令只从环境变量 `PICASHELTER_KEYSTORE_PASSWORD` 和 `PICASHELTER_KEY_PASSWORD` 读取，
不要写进脚本或提交到仓库。未传 `-Keystore` 时，脚本只生成未签名的对齐 APK，不能直接安装。

## 已知限制

1. 站点接口来自公开 PWA 前端观察，可能随站点更新而变化；域名或字段变动后需要更新源码。
2. 第三方扩展可能需要在宿主应用中手动信任；NSFW 内容还可能被宿主的警告过滤隐藏。
3. 原始项目仅在有限的模拟器环境中验证过；真机、其他版本和其他分支需要自行检查。
4. 站点内容受第三方版权与当地法律约束。本项目只提供源码与 Release 中的预编译成品，
   不包含或分发站点图集内容。

## 隐私与发布范围

为降低泄露风险，以下内容没有进入 Git 源码树，并已在 `.gitignore` 中默认忽略：

- 签名密钥库、私钥、`.env`、`local.properties` 等凭据或本机配置；
- `dist/`、`build/`、源码压缩包及校验和文件（预编译 APK 只作为 Release 资产单独发布）；
- 测试日志、`logcat`、设备或模拟器信息、界面截图；
- 含本机绝对路径的原始测试报告和打包脚本。

`docs/API_ENDPOINTS.md` 只记录站点公开前端与公开接口，不含私有凭据。

## 许可与声明

本项目原创代码采用 **MIT + No Capture License (MITNC-1.1)**，见 [`LICENSE`](LICENSE) 与 [`LICENSE-NOTES.md`](LICENSE-NOTES.md)。
该协议属于 source-available（非 OSI 认证开源许可），对非 Excluded Party 提供 MIT 风格的宽松授权；
排除对象按行为定义（不对称 AI 研究限制 / 不对称 VIP 门控），具体以 `LICENSE` 原文为准。
`api-compat/mihon-0.21.3/` 来自 Mihon v0.21.3 的 `source-api`，继续按 Apache License 2.0 分发，
其许可全文位于该目录的 `LICENSE`；第三方组件的许可与归属说明见 [`NOTICE.md`](NOTICE.md)。

[release]: https://github.com/projecte-bot/picashelter-mihon-extension/releases/tag/v1.0.0
