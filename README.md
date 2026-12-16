# AutoBrowserPro

自动浏览器 Pro 源码主仓库，包名 `com.vmb.auto`。

- 纯 Java + Android 原生控件 + WebView，无 Gradle。
- 构建链：`aapt2 → javac → d8 → zipalign → apksigner`，脚本见 `build.sh`。
- 当前版本：4.14.89（vc500）。
- 4.14.89 为全工程审计收口版：去重、修复 OCR 反向加载、Cookie 并发锁、后台窗口冻结、设置重复项，窗口数量不设上限。
- 原版 3.4.1 的 27 项设置、24 类脚本已逐项比对；旧 `type_base`、加密脚本等兼容项排在 4.14.90。
- 历史 APK 与源码同时备份在蓝奏云「浏览器APK历史版本」「源码历史版本」。

本仓库只放源码，APK 通过 `A-9420/autobrowserpro-update` 的 `update.json` 分发。
