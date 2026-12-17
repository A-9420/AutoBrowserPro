# AutoBrowserPro

自动浏览器 Pro 源码主仓库，包名 `com.vmb.auto`。

- 纯 Java + Android 原生控件 + WebView，无 Gradle。
- 构建链：`aapt2 → javac → d8 → zipalign → apksigner`，脚本见 `build.sh`。
- 当前版本：4.14.92（vc503）。
- 4.14.89 为全工程审计收口版：去重、修复 OCR 反向加载、Cookie 并发锁、后台窗口冻结、设置重复项，窗口数量不设上限。
- 4.14.90 为原版脚本兼容收口版：全局变量 `{{名字}}`/`${名字}`、设置全局变量步骤、旧类型归一、`#ABPACK2`+SHA-256 安全打包、逻辑行显示真假分支、表单 requestSubmit。
- 4.14.91 为中文脚本字段修复版：认最外层 `脚本类型`，并把 20 多个中文字段归一。
- 4.14.92 为类型表补齐与中文回环自检版：编辑器补回「设置全局变量」「关闭当前窗口」，补齐「等待文字出现」；原版三个不同名的中文类型直接认；修复导入后点开再保存丢字段；导出回环 12 类缺字段补齐；设置→脚本→脚本兼容自检，30 类 66 项 ALL PASS。
- 加密脚本 `type_encrypt_script` 与网页源码替换 `type_source_replace` 无真实样本，未做猜测性支持。
- 历史 APK 与源码同时备份在蓝奏云「浏览器APK历史版本」「源码历史版本」。

本仓库只放源码，APK 通过 `A-9420/autobrowserpro-update` 的 `update.json` 分发。
