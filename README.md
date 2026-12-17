# AutoBrowserPro

自动浏览器 Pro 源码主仓库，包名 `com.vmb.auto`。

- 纯 Java + Android 原生控件 + WebView，无 Gradle。
- 构建链：`aapt2 → javac → d8 → zipalign → apksigner`，脚本见 `build.sh`。
- 当前版本：4.17.0（vc512）。
- 4.17.0 为窗口池版：新增窗口/标识/Cookie/代理快照，强杀重启后按 wid 恢复 141 窗；新增 31 族群品牌池，UC/百度/Firefox/QQ/微信/夸克优先轮转，141 窗实测六品牌各 8 窗；过滤蜘蛛/爬虫预置 UA；修复 iPadOS 被误判为桌面；新增 HOT/WARM/COLD 活跃窗口池，默认保留 3 个 WARM，超出按 LRU 降冷并保存滚动/表单快照；140 窗一键多开改分片执行，修复批量创建 ANR。
- 141 窗实测：独立 141、重复 0，完整身份包 141/141、设备参数重复 0；刚创建 PSS 106,832 KB/WebViews 2，强杀重启 PSS 81,439 KB/WebViews 1并恢复 141 窗。
- 窗口数量不设 99 或任何硬上限；并发数默认 2，可调，无硬上限。
- 加密脚本 `type_encrypt_script` 与网页源码替换 `type_source_replace` 无真实样本，未做猜测性支持。
- 历史 APK 与源码同时备份在蓝奏云「浏览器APK历史版本」「源码历史版本」。

本仓库只放源码，APK 通过 `A-9420/autobrowserpro-update` 的 `update.json` 分发。

## 构建

```bash
bash build.sh
```

产物在 `build/AutoBrowserPro-4.17.0.apk`。首次构建需自备 Android SDK build-tools 与 `~/.local/opt/apk-toolchain`，详见 `build.sh`。

## 源码同步

`.github/workflows/sync-source.yml` 会在手动触发或自身变更时，从 CDN 拉取 4.17.0 源码包并覆盖 `src/res/assets/docs`，然后提交。APK 与源码包同时上传蓝奏云。

## 下一版

4.18.0 规划见 `docs/4.18.0下一版规划与完整定位.md`：窗口池工程化、身份一致性、真机联网/Cookie/代理验收、300 窗与 10×100 压力、发布脚本与正式签名双轨。
