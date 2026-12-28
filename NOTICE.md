# NOTICE

本扩展工程面向站点 https://ios.fanjugou1222.top（哔咔庇护所 / PicaShelter）开展研究性适配。
扩展本身不包含站点服务器内容；安装与使用由使用者自行承担合规责任。

`api-compat/mihon-0.21.3/` 是 **Mihon v0.21.3**（https://github.com/mihonapp/mihon）
`source-api` 的最小兼容层，用于按旧版 `Source` API（v0.21.3 / tachiyomix 1.6 兼容）编译扩展，
使其能同时运行于官方 Mihon 0.21.x 与归心的新运行时。该目录按 Apache License 2.0 分发，
许可全文见 `api-compat/mihon-0.21.3/LICENSE`。为离线编译，仅移除了 `FilterList.kt` 中的
Compose `@Stable` 注解（不影响 JVM 字节码签名）。

`api-compat/mihon-0.21.3/` 只用于编译，**不会被打包进 APK**；APK 中仅包含本扩展自己包名下的类。

其余扩展源码、测试说明与构建脚本为本项目原创，按 **MITNC-1.0（MIT + No Claude）** 提供，供学习/研究使用；
协议全文见根目录 `LICENSE`，禁止 Claude / Anthropic 调用的附加条款见 `NO_CLAUDE.md`。
