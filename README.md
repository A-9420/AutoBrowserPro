# AutoBrowserPro

自动浏览器 Pro 源码主仓库，包名 `com.vmb.auto`。

- 纯 Java + Android 原生控件 + WebView，无 Gradle。
- 构建链：`aapt2 → javac → d8 → zipalign → apksigner`，脚本见 `build.sh`。
- 当前版本：4.18.0（vc513）。
- 4.18.0 为 3D 梦幻版 UI：新增 5 层静态景深背景、玻璃拟态组件库、全应用统一主题；新增本地主题，只取城市不存坐标，支持重庆/江南/京城/海派/岭南/高原/海岛/大漠八套纹样与通用回退；窗口面板与选城市改用唯一通用列表 `UiList`；设置页改用 `UiToolbar`；统一弹窗改玻璃模板；旧 `roundBox/darkInput/paintAppBg` 全部走主题映射。
- 4.18.0 保留 4.17 的窗口快照、每窗标识、Cookie 容器、代理、活跃窗口池与分片多开。
- 窗口数量不设 99 或任何硬上限；并发数默认 2，可调，无硬上限。
- 4.18.0 本轮只完成源码编译、签名、版本/资源/锚点/重复入口自查；尚未在 Windows 模拟器安装实测。
- 历史 APK 与源码同时备份在蓝奏云「浏览器APK历史版本」「源码历史版本」，4.18 版本文件夹为 `AutoBrowserPro-4.18.0`。

本仓库只放源码，APK 通过 `A-9420/autobrowserpro-update` 的 `update.json` 分发。

## 构建

```bash
bash build.sh
```

产物在 `build/AutoBrowserPro-4.18.0.apk`。首次构建需自备 Android SDK build-tools 与 `~/.local/opt/apk-toolchain`，详见 `build.sh`。

## 源码同步

`.github/workflows/sync-source.yml` 会在手动触发或自身变更时，从 CDN 拉取 4.18.0 源码包并覆盖 `src/res/assets/docs`，然后提交。APK 与源码包同时上传蓝奏云。

## 下一版

4.18.0 UI 说明见 `docs/4.18.0-3D梦幻版UI说明与验收清单.md`；下一版按真机 UI 截图验收、定位主题实测、全页面旧样式清理继续推进。
