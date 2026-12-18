# AutoBrowserPro

自动浏览器 Pro 源码主仓库，包名 `com.vmb.auto`。

- 纯 Java + Android 原生控件 + WebView，无 Gradle。
- 构建链：`aapt2 → javac → d8 → zipalign → apksigner`，脚本见 `build.sh`。
- 当前版本：4.21.0（vc521）。
- 4.19.0 是「彻底拆碎重建」：代理页、日志页、页面属性三套旧布局整体删除重写，全应用统一 `DreamUi` 3D 梦幻设计系统。页头、3D 浮雕卡片、玻璃面板、统计瓦片、胶囊按钮、3D 列表行、50dp 输入框全部换新。
- 旧 `roundBox/pill/sectionLabel/buildCardRow/darkInput/showDark/showDark3/darkDialog` 全部改走新出口；平台 AlertDialog 也换 26dp 深空玻璃底板；全屏页背景换三段渐变 + 双极光 + 底部厚度。
- 窗口数量不设 99 或任何硬上限；并发数默认 2，可调，无硬上限。
- 4.19.0 保留 4.17/4.18 的窗口快照、每窗标识、Cookie 容器、代理池、活跃窗口池、分片多开、脚本引擎与城市主题。
- 4.19.0 本轮只完成源码编译、签名、版本/资源/锚点/重复入口自查；尚未在 Windows 模拟器安装实测。
- 4.21.0 定位功能一次做完：离线城市库 337 城、权限四态、多源取点 + 超时、缓存三档、Geocoder→离线兜底、八字段落盘、纹样族扩到 15 个、全屏定位页、网页定位三按钮授权与城市中心坐标覆盖。
- 4.20.0 完成四件事：验证码识别并进「输入框提交 · 高级模式」、步骤编辑器换科幻节点皮肤、全屏改为真沉浸式（上下栏自动收起/边缘唤出）、首页与浏览器上下栏压缩重做。
- 历史 APK 与源码同时备份在蓝奏云「浏览器APK历史版本」「源码历史版本」，4.19 版本文件夹为 `AutoBrowserPro-4.19.0`。

本仓库只放源码，APK 通过 `A-9420/autobrowserpro-update` 的 `update.json` 分发。

## 构建

```bash
bash build.sh
```

产物在 `build/AutoBrowserPro-4.21.1.apk`。首次构建需自备 Android SDK build-tools 与 `~/.local/opt/apk-toolchain`，详见 `build.sh`。

## 源码同步

`.github/workflows/sync-source.yml` 会在手动触发或自身变更时，从 CDN 拉取 4.21.1 源码包并覆盖 `src/res/assets/docs`，然后提交。APK 与源码包同时上传蓝奏云。

## 文档

4.21.1 全屏退出见 `docs/4.21.1-全屏退出与工具常驻.md`；4.21.0 定位功能完整版见 `docs/4.21.0-定位功能完整版说明与验收清单.md`；4.20.2 全工程弹窗见 `docs/4.20.2-全工程弹窗统一与下载菜单重做.md`；4.20.1 下载分类见 `docs/4.20.1-下载分类与长按目录说明.md`；4.20.0 说明见 `docs/4.20.0-高级验证码联动与真全屏说明.md`；4.19.0 见 `docs/4.19.0-彻底拆碎重建UI说明与验收清单.md`。
