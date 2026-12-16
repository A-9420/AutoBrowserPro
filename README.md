# AutoBrowserPro

自动浏览器 Pro 源码主仓库，包名 `com.vmb.auto`。

- 纯 Java + Android 原生控件 + WebView，无 Gradle。
- 构建链：`aapt2 → javac → d8 → zipalign → apksigner`，脚本见 `build.sh`。
- 当前版本：4.14.78（vc489）。
- 源码由 GitHub Actions 自动同步：每次发版更新 `.github/workflows/sync-source.yml` 里的下载地址，Action 会拉取完整源码包（含 `libs/`）并提交到本仓库。
- 历史 APK 与源码同时备份在蓝奏云。

本仓库只放源码，APK 通过 `A-9420/autobrowserpro-update` 的 `update.json` 分发。
