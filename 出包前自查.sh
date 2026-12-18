#!/bin/bash
# 出包前强制自查：与上一版备份比对 + 危险模式扫描 + 构建校验
# 用法：bash 出包前自查.sh 4.14.37
# 不通过就不要交付。每一版都必须先跑这个，再 cp 备份、再上传。
set -u
cd "$(dirname "$0")"
V="${1:?用法: bash 出包前自查.sh <版本号>}"
BK=../backups
TC=/home/user/.local/opt/apk-toolchain
FAIL=0
note() { printf '%s\n' "$*"; }

note "================ 出包前自查 $V ================"

# ---------- 1) 版本三处一致 ----------
VC=$(grep -o 'versionCode="[0-9]*"' AndroidManifest.xml | grep -o '[0-9]*')
VN=$(grep -o 'versionName="[^"]*"' AndroidManifest.xml | sed 's/versionName="//;s/"//')
JSV=$(grep -o "__version: '[^']*'" assets/ab.js | sed "s/__version: '//;s/'//")
OUTV=$(grep -o 'AutoBrowserPro-[0-9.]*\.apk' build.sh | head -1 | sed 's/AutoBrowserPro-//;s/\.apk//')
note "[1] 版本: manifest=$VN(vc$VC)  ab.js=$JSV  build.sh=$OUTV"
[ "$VN" = "$V" ] && [ "$JSV" = "$V" ] && [ "$OUTV" = "$V" ] || { note "    ✗ 三处版本不一致"; FAIL=1; }

# ---------- 2) 与上一版备份 diff ----------
PREV=$(ls -1 $BK/AutoBrowserPro-src-*.tar.gz 2>/dev/null | sed 's/.*-src-//;s/\.tar\.gz//' | grep -v "^$V\$" | sort -V | tail -1)
if [ -n "${PREV:-}" ] && [ -f "$BK/AutoBrowserPro-src-$PREV.tar.gz" ]; then
  note "[2] 与上一版 $PREV 的差异："
  rm -rf /tmp/ab_prev && mkdir -p /tmp/ab_prev
  tar -xzf "$BK/AutoBrowserPro-src-$PREV.tar.gz" -C /tmp/ab_prev
  for f in $(cd src && find . -name '*.java'); do
    if ! diff -q "/tmp/ab_prev/src/$f" "src/$f" >/dev/null 2>&1; then
      ADD=$(diff "/tmp/ab_prev/src/$f" "src/$f" | grep -c '^>')
      DEL=$(diff "/tmp/ab_prev/src/$f" "src/$f" | grep -c '^<')
      note "    改动 $f  (+$ADD / -$DEL 行)"
      diff -u "/tmp/ab_prev/src/$f" "src/$f" | grep -E '^[+-]' | grep -vE '^(\+\+\+|---)' | head -60 | sed 's/^/      /'
    fi
  done
  for f in assets/ab.js AndroidManifest.xml build.sh; do
    diff -q "/tmp/ab_prev/$f" "$f" >/dev/null 2>&1 || note "    改动 $f"
  done
  CHANGED_RES=$(diff -rq /tmp/ab_prev/res res 2>/dev/null | head -5)
  [ -n "$CHANGED_RES" ] && note "$CHANGED_RES"
else
  note "[2] 没有找到上一版备份，无法比对"
fi

# ---------- 2.5) 回看不低于 10 个历史版本：逐版列出改动规模，防止旧 bug 回潮 ----------
note "[2.5] 最近 10 个版本改动轨迹（每版相对前一版）："
VERS=$(ls -1 $BK/AutoBrowserPro-src-*.tar.gz 2>/dev/null | sed 's/.*-src-//;s/\.tar\.gz//' | sort -V | tail -11)
PREVV=""
rm -rf /tmp/ab_hist && mkdir -p /tmp/ab_hist
for HV in $VERS; do
  if [ -n "$PREVV" ]; then
    rm -rf /tmp/ab_hist/a /tmp/ab_hist/b && mkdir -p /tmp/ab_hist/a /tmp/ab_hist/b
    tar -xzf "$BK/AutoBrowserPro-src-$PREVV.tar.gz" -C /tmp/ab_hist/a 2>/dev/null
    tar -xzf "$BK/AutoBrowserPro-src-$HV.tar.gz" -C /tmp/ab_hist/b 2>/dev/null
    STAT=$(diff -r /tmp/ab_hist/a/src /tmp/ab_hist/b/src 2>/dev/null | grep -c '^[<>]')
    FILES=$(diff -rq /tmp/ab_hist/a/src /tmp/ab_hist/b/src 2>/dev/null | wc -l)
    note "    $PREVV → $HV ：改动 $FILES 个文件 / $STAT 行"
    # 当前版本里是否又出现历史已修掉的危险写法
    if [ "$HV" = "$V" ]; then
      if grep -q "(LinearLayout.LayoutParams) idx.getLayoutParams()" src/com/vmb/auto/MainActivity.java; then
        note "      ✗ 旧 bug 回潮：序号 LayoutParams 强转又出现了"; FAIL=1
      fi
      if grep -q "new String\[n - 2\]" src/com/vmb/auto/MainActivity.java; then
        note "      ✗ 旧 bug 回潮：标识页手算数组长度"; FAIL=1
      fi
    fi
  fi
  PREVV="$HV"
done

# ---------- 3) 危险模式扫描（历史上真实崩过的写法） ----------
note "[3] 危险写法扫描："
# 3.1 LayoutParams 强转：父容器不是 LinearLayout 时会 ClassCastException
BADLP=$(grep -n "(LinearLayout.LayoutParams) [a-zA-Z0-9_.]*\.getLayoutParams()" src/com/vmb/auto/*.java | grep -v '^\s*//' || true)
[ -n "$BADLP" ] && { note "    ! LayoutParams 强转，逐处确认父容器确为 LinearLayout（当前 4 处均已人工确认）："; note "$BADLP" | sed 's/^/      /'; }
# 3.2 单次 read 读满整个文件（会截断）
BADREAD=$(grep -n "new byte\[(int) *f.length()\]" src/com/vmb/auto/*.java || true)
[ -n "$BADREAD" ] && { note "    ! 存在单次 read 整文件（可能截断）："; note "$BADREAD" | sed 's/^/      /'; }
# 3.3 数组长度手算后追加元素（4.14.33 越界根源）
BADARR=$(grep -nE "new (String|int)\[[a-zA-Z0-9_]+ *- *[0-9]+\]" src/com/vmb/auto/*.java || true)
[ -n "$BADARR" ] && { note "    ! 数组长度带手算偏移，核对是否会越界："; note "$BADARR" | sed 's/^/      /'; }
# 3.4 方法重复定义（补丁重复执行的后果）
DUP=$(grep -oE "private (void|String|int|boolean|JSONObject|JSONArray|File|View|LinearLayout|TextView) [a-zA-Z0-9_]+\([^)]*\)" src/com/vmb/auto/MainActivity.java | sed "s/ //g" | sort | uniq -d || true)
[ -n "$DUP" ] && { note "    ✗ 方法重复定义："; note "$DUP" | sed 's/^/      /'; FAIL=1; }
[ -z "$BADLP$BADREAD$BADARR$DUP" ] && note "    未见危险写法"

# ---------- 3.5) 功能锚点：本版宣称做的功能，代码里必须真的存在 ----------
# 4.14.42 的教训：补丁脚本中途断言失败导致源码没写回，却照样出包。
# 从此每版把“必须存在的代码锚点”写进 功能锚点.txt（每行：文件<TAB>字符串），缺一个就不许出包。
note "[3.5] 功能锚点校验："
if [ -f 功能锚点.txt ]; then
  while IFS=$'\t' read -r AF AK; do
    [ -z "$AF" ] && continue
    case "$AF" in \#*) continue;; esac
    if [ ! -f "$AF" ]; then
      note "    ✗ 锚点文件不存在：$AF"; FAIL=1
    elif ! grep -qF "$AK" "$AF"; then
      note "    ✗ 功能没落盘：$AF 缺少「$AK」"; FAIL=1
    else
      note "    ✓ $AK"
    fi
  done < 功能锚点.txt
else
  note "    ! 没有 功能锚点.txt，无法证明本版功能真的进了源码"; FAIL=1
fi

# ---------- 3.6) 功能入口重复校验（含顶部属性与开发者工具） ----------
note "[3.6] 功能入口重复校验："
if python3 功能重复校验.py > /tmp/ab_dup.log 2>&1; then
  tail -1 /tmp/ab_dup.log | sed 's/^/    /'
else
  cat /tmp/ab_dup.log | sed 's/^/    /'; FAIL=1
fi

# 3.7 系统原生弹窗零残留（4.20.2 起全部走 DreamDialog）
BADAD=$(grep -rn 'AlertDialog' src/com/vmb/auto/*.java | grep -v 'DreamDialog.java' | grep -v '^\s*//' || true)
if [ -n "$BADAD" ]; then
  note "[3.7] ✗ 仍有系统原生 AlertDialog："
  note "$BADAD" | sed 's/^/      /'
  FAIL=1
else
  note "[3.7] 原生 AlertDialog 零残留，统一 DreamDialog"
fi
DDC=$(grep -c 'DreamDialog.Builder' src/com/vmb/auto/MainActivity.java src/com/vmb/auto/FileViewerActivity.java src/com/vmb/auto/StepDialog.java src/com/vmb/auto/UpdateChecker.java | awk -F: '{s+=$2} END{print s+0}')
note "      统一弹窗调用 $DDC 处"

# 3.8 弹层必须限高滚动，防止最后一项被圆角裁掉
for pair in "showDark:MaxHeightScrollView" "showDark3:MaxHeightScrollView" "downloadOps:DreamUi.raised"; do
  FN=${pair%%:*}; MARK=${pair#*:}
  if awk "/private .*${FN}\(/{f=1} f{print} f&&/^    }/{exit}" src/com/vmb/auto/MainActivity.java | grep -q "$MARK"; then
    note "      ✓ $FN 具备限高/统一弹层"
  else
    note "      ✗ $FN 缺少 $MARK"; FAIL=1
  fi
done


# 3.9 定位链路完整性（4.21.0 起「定位」必须是一条完整链路，本项防残缺）
note "[3.9] 定位链路校验："
CHK_CITY=$(grep -c '^            "' src/com/vmb/auto/ui/CityGeo.java || echo 0)
[ "$CHK_CITY" -ge 300 ] && note "    ✓ 离线城市库 $CHK_CITY 条（≥300）" || { note "    ✗ 离线城市库只有 $CHK_CITY 条"; FAIL=1; }
for pair in \
  "src/com/vmb/auto/ui/LocalThemeEngine.java:public static void locate(final Activity a" \
  "src/com/vmb/auto/ui/LocalThemeEngine.java:public static int permissionState(Activity a)" \
  "src/com/vmb/auto/ui/LocalThemeEngine.java:public static boolean serviceEnabled(Context c)" \
  "src/com/vmb/auto/ui/LocalThemeEngine.java:public static void openLocationSettings(Context c)" \
  "src/com/vmb/auto/ui/LocalThemeEngine.java:public static void openAppSettings(Context c)" \
  "src/com/vmb/auto/ui/LocalThemeEngine.java:public static double[] webGeoPoint(Context c)" \
  "src/com/vmb/auto/ui/LocalThemeEngine.java:private static Location bestLastKnown(LocationManager lm)" \
  "src/com/vmb/auto/ui/CityGeo.java:public static City nearest(double lat, double lon)" \
  "src/com/vmb/auto/ui/CityGeo.java:public static String provinceOf(String city)" \
  "src/com/vmb/auto/ui/LocatePage.java:public static View build(Activity a, Host host" \
  "src/com/vmb/auto/MainActivity.java:onGeolocationPermissionsShowPrompt" \
  "src/com/vmb/auto/MainActivity.java:private void applyGeoOverride(WebView v)" \
  "src/com/vmb/auto/MainActivity.java:if (locateLayer != null) { closeLocatePage(); return; }" \
  "src/com/vmb/auto/ui/UiTheme.java:LocalThemeEngine.migrate(c)" ; do
  LF=${pair%%:*}; LK=${pair#*:}
  if grep -qF "$LK" "$LF"; then note "    ✓ $(basename $LF)：$LK"; else note "    ✗ $LF 缺少「$LK」"; FAIL=1; fi
done
FAM=$(grep -c 'public static ThemePack ' src/com/vmb/auto/ui/ThemePack.java)
[ "$FAM" -ge 16 ] && note "    ✓ 纹样族方法 $FAM 个" || { note "    ✗ 纹样族方法只有 $FAM 个"; FAIL=1; }
grep -q 'ACCESS_FINE_LOCATION' AndroidManifest.xml && grep -q 'ACCESS_COARSE_LOCATION' AndroidManifest.xml \
  && note "    ✓ 定位权限已声明" || { note "    ✗ manifest 缺定位权限"; FAIL=1; }
grep -q 'setGeolocationEnabled(true)' src/com/vmb/auto/MainActivity.java \
  && note "    ✓ WebView 网页定位已开启" || { note "    ✗ 没有 setGeolocationEnabled(true)"; FAIL=1; }
# 坐标不许进日志：logMsg 行里出现经纬度拼接即视为泄漏
if grep -n 'logMsg([^;]*\(lat\|lon\)' src/com/vmb/auto/MainActivity.java >/dev/null 2>&1; then
  note "    ! logMsg 里出现 lat/lon 字样，逐处确认没有打印真实坐标"
else
  note "    ✓ 日志里没有坐标输出"
fi

# 3.10 全屏只隐藏系统栏，浏览器栏必须保留；不允许右上角常驻悬浮按钮
note "[3.10] 全屏可用性与无悬浮按钮："
for bad in "@+id/fs_dock" "@+id/fs_exit" "@+id/fs_tools"; do
  if grep -qF "$bad" res/layout/activity_main.xml; then note "    ✗ 布局里仍有被否决的悬浮控件：$bad"; FAIL=1; else note "    ✓ 布局没有悬浮控件：$bad"; fi
done
if grep -qF "setupFullscreenDock" src/com/vmb/auto/MainActivity.java; then
  note "    ✗ 仍存在 setupFullscreenDock"; FAIL=1
else
  note "    ✓ 右上角全屏 dock 已彻底移除"
fi
if awk '/private void applyImmersiveChrome\(boolean on\)/{f=1} f{print} f&&/^    }/{exit}' src/com/vmb/auto/MainActivity.java | grep -q 'top.setVisibility(View.VISIBLE)'; then
  note "    ✓ 全屏保留浏览器顶栏"
else
  note "    ✗ 全屏没有保留浏览器顶栏"; FAIL=1
fi
if awk '/private void applyImmersiveChrome\(boolean on\)/{f=1} f{print} f&&/^    }/{exit}' src/com/vmb/auto/MainActivity.java | grep -q 'bottom.setVisibility(View.VISIBLE)'; then
  note "    ✓ 全屏保留浏览器底栏"
else
  note "    ✗ 全屏没有保留浏览器底栏"; FAIL=1
fi
if grep -qF "if (fullscreenOn) { exitFullscreen(); return; }" src/com/vmb/auto/MainActivity.java; then
  note "    ✓ 返回键退出全屏"
else
  note "    ✗ 返回键没有退出全屏分支"; FAIL=1
fi

# 3.11 应用下载页属于普通网页跳转，必须在当前窗口拦下，不能打断听歌/脚本
note "[3.11] 应用商店与安装包网页拦截："
for pair in \
  "src/com/vmb/auto/MainActivity.java:private boolean isAppDownloadPage(String u)" \
  "src/com/vmb/auto/MainActivity.java:private void guardAppDownload(final String u)" \
  "src/com/vmb/auto/MainActivity.java:a.app.qq.com" \
  "src/com/vmb/auto/MainActivity.java:blockDownloadJump && isAppDownloadPage(u)" \
  "src/com/vmb/auto/MainActivity.java:private static boolean blockDownloadJump = true" \
  "src/com/vmb/auto/MainActivity.java:\"block_dl\", \"sw\"" \
  "src/com/vmb/auto/MainActivity.java:else if (\"block_dl\".equals(key))" \
  "src/com/vmb/auto/MainActivity.java:当前页面不会跳走，音乐和脚本继续运行" ; do
  FF=${pair%%:*}; FK=${pair#*:}
  if grep -qF "$FK" "$FF"; then note "    ✓ $(basename $FF)：$FK"; else note "    ✗ $FF 缺少「$FK」"; FAIL=1; fi
done

# ---------- 4) 编译 ----------
note "[4] 编译："
if bash build.sh > /tmp/ab_build.log 2>&1; then
  note "    0 错误"
else
  note "    ✗ 编译失败"; grep -E "error:" /tmp/ab_build.log | head -10; FAIL=1
fi

# ---------- 5) 包校验 ----------
APK="build/AutoBrowserPro-$V.apk"
if [ -f "$APK" ]; then
  "$TC/build-tools/aapt2" dump badging "$APK" | head -1
  unzip -t "$APK" >/dev/null && note "    zip 完整" || { note "    ✗ zip 损坏"; FAIL=1; }
  "$TC/build-tools/apksigner" verify "$APK" >/dev/null && note "    签名通过" || { note "    ✗ 签名失败"; FAIL=1; }
  "$TC/build-tools/zipalign" -c -p 4 "$APK" >/dev/null && note "    4 字节对齐通过" || note "    ! 对齐检查未过"
  note "    大小 $(stat -c%s "$APK") 字节 / dex $(unzip -p "$APK" classes.dex | wc -c) / md5 $(md5sum "$APK" | cut -c1-10)"
  # 与上一版 APK 的 dex 完全相同 = 代码没真正进去，要警惕
  if [ -f "$BK/AutoBrowserPro-$PREV.apk" ]; then
    OLDMD5=$(md5sum "$BK/AutoBrowserPro-$PREV.apk" | cut -d' ' -f1)
    NEWMD5=$(md5sum "$APK" | cut -d' ' -f1)
    [ "$OLDMD5" = "$NEWMD5" ] && { note "    ✗ 与上一版 APK md5 完全相同，改动没编进去"; FAIL=1; }
  fi
else
  note "    ✗ 没找到 $APK"; FAIL=1
fi

note "================================================"
if [ "$FAIL" = "0" ]; then
  note "结论：自查通过。接下来人工过一遍上面 [2] 的 diff，确认每处改动都是本意、没有副作用，再备份交付。"
else
  note "结论：存在问题，先修复再出包。"
fi
exit $FAIL
