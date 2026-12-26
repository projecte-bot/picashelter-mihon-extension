# 构建说明

## 环境

构建脚本不绑定任何本机路径，所有外部工具位置都通过参数传入。需要：

- JDK 17；
- Android SDK 的 `android.jar`（原始项目使用 API 35）；
- Android build-tools（`aapt2`、`d8`、`zipalign`、`apksigner`；原始项目使用 36.1.0）；
- Kotlin 编译器 2.4.10 及其 `lib` 目录；
- 一个 `RuntimeWork` 目录，结构如下：
  - `classes/`：宿主运行时编译产物，包含 `eu.kanade.tachiyomi.*`、OkHttp、Kotlin 等依赖类；
  - `libs/`：构建需要的依赖 JAR；
  - `libs/kotlinc/kotlinc/lib/`：Kotlin 编译器 JAR。
- Python 3（仅用于合并 APK 中的 `classes.dex`）。

`libs/` 中由脚本直接引用的 JAR：

```text
kotlin-stdlib-2.0.21.jar
kotlinx-coroutines-core-jvm-1.9.0.jar
okhttp-jvm-5.4.0.jar
okio-jvm-3.17.0.jar
rxjava-1.3.8.jar
kotlinx-serialization-json-jvm-1.11.0.jar
kotlinx-serialization-core-jvm-1.11.0.jar
jsoup-1.18.1.jar
injekt-api-1.16.1.jar
injekt-core-1.16.1.jar
```

这些 JAR、Android SDK 与宿主运行时**不在本仓库中**，需要从各自的发行来源获取。

## 一键构建

在仓库根目录执行：

```powershell
pwsh -NoProfile -File ./tools/build.ps1 `
  -Jdk 'C:\path\to\jdk-17' `
  -AndroidJar 'C:\path\to\platforms\android-35\android.jar' `
  -BuildTools 'C:\path\to\build-tools\36.1.0' `
  -RuntimeWork 'C:\path\to\runtime-work' `
  -Python 'C:\path\to\python.exe'
```

可选的 `-VersionName`、`-VersionCode` 默认值分别是 `1.0.0`、`1`。

未传 `-Keystore` 时，脚本生成 `build/aligned.apk`，这是**未签名**的中间产物，不能直接安装。

## 本地测试签名

本仓库**不提供也不应提交**签名密钥库、私钥、证书口令。自行生成仅用于本地测试的密钥库，
再通过环境变量传递口令：

```powershell
$env:PICASHELTER_KEYSTORE_PASSWORD = '<keystore-password>'
$env:PICASHELTER_KEY_PASSWORD = '<key-password>'

pwsh -NoProfile -File ./tools/build.ps1 `
  -Jdk 'C:\path\to\jdk-17' `
  -AndroidJar 'C:\path\to\platforms\android-35\android.jar' `
  -BuildTools 'C:\path\to\build-tools\36.1.0' `
  -RuntimeWork 'C:\path\to\runtime-work' `
  -Keystore 'C:\path\to\local-debug.keystore' `
  -KeyAlias 'picashelter'
```

脚本把口令通过 `apksigner` 的 `env:` 方式传入，避免出现在命令行参数里。请使用专用测试密钥，
不要使用正式发布密钥；正式发布前应重新评估版本号、签名与分发方式。

## 每一步做什么

1. **kotlinc**：同时编译 `api-compat/mihon-0.21.3/*.kt` 与 `src/main/kotlin` 下的源码。
2. **只抽扩展 class**：只保留 `eu.kanade.tachiyomi.extension.all.picashelter` 包，避免把兼容层打进 APK。
3. **d8**：生成 `classes.dex`；Kotlin/OkHttp/coroutines 等由宿主提供。
4. **aapt2 compile/link**：编译 `res/mipmap-*/ic_launcher.png` 与 `manifest/AndroidManifest.xml`。
5. **合并 dex**：`tools/add_dex.py` 把 `classes.dex` 加入资源 APK，并保留 `resources.arsc` 的存储方式。
6. **zipalign + apksigner**：按需签名，启用 v1/v2/v3。
7. **verify**：对已签名 APK 运行 `apksigner verify` 并输出 SHA-256。

## 为什么需要兼容层

扩展按 Mihon v0.21.3 的旧 `Source` API 编译，避免直接生成新 API 独有构造器或字段的引用。
`api-compat/mihon-0.21.3/` 只用于编译，不参与最终 dex；它以 Apache-2.0 分发，许可与来源说明见
该目录的 `README.md`、`LICENSE` 和根目录的 `NOTICE.md`。

不同宿主版本的兼容性会随其上、下游 API 演化；修改源码或依赖版本后，应在目标宿主上重新验证。
