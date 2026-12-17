# AutoBrowserPro

自动浏览器 Pro 源码主仓库，包名 `com.vmb.auto`。

- 纯 Java + Android 原生控件 + WebView，无 Gradle。
- 构建链：`aapt2 → javac → d8 → zipalign → apksigner`，脚本见 `build.sh`。
- 当前版本：4.16.0（vc511）。
- 4.16.0 为全窗标识收口版：新建窗口前先补齐空标识/重复标识，一键多开时第 1 窗不再停留在“全局”；重复统计改按实际生效 UA 计算；标识中心按 40 窗/页分页，141 窗可逐窗换标识。
- 141 窗实测：独立 141、重复 0，完整身份包 141/141、设备参数重复 0；WebViews 1、Activities 1、PSS 113,677 KB、CPU 快照 0%；kill -9 当前渲染进程后主进程存活、渲染进程自动拉起。
- 窗口数量不设上限；并发数默认 2，可调，无硬上限。
- 加密脚本 `type_encrypt_script` 与网页源码替换 `type_source_replace` 无真实样本，未做猜测性支持。
- 历史 APK 与源码同时备份在蓝奏云「浏览器APK历史版本」「源码历史版本」。

本仓库只放源码，APK 通过 `A-9420/autobrowserpro-update` 的 `update.json` 分发。

## 构建

```bash
bash build.sh
```

产物在 `build/AutoBrowserPro-4.16.0.apk`。首次构建需自备 Android SDK build-tools 与 `~/.local/opt/apk-toolchain`，详见 `build.sh`。

## 源码同步

`.github/workflows/sync-source.yml` 会在手动触发或自身变更时，从 CDN 拉取 4.16.0 源码包并覆盖 `src/res/assets/docs`，然后提交。APK 与源码包同时上传蓝奏云。
