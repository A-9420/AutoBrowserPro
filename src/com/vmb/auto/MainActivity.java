package com.vmb.auto;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import com.vmb.auto.ui.DepthBackdropView;
import com.vmb.auto.ui.DreamUi;
import com.vmb.auto.ui.LocalThemeEngine;
import com.vmb.auto.ui.ThemePack;
import com.vmb.auto.ui.UiDialog;
import com.vmb.auto.ui.UiKit;
import com.vmb.auto.ui.UiList;
import com.vmb.auto.ui.UiRow;
import com.vmb.auto.ui.UiToolbar;
import com.vmb.auto.ui.UiTheme;

/** 自动浏览器 Pro —— 浏览器 + 步骤式脚本列表 + 网页录制 */
public class MainActivity extends Activity {

    private WebView web;
    private final WindowStore winStore = new WindowStore();
    private FrameLayout webHost;
    private DepthBackdropView backdrop;
    /** 4.14.88 每窗 Cookie 容器：与 winStore.urls 一一对应 */
    /** 该窗口是否需要用系统 CookieManager 回灌一次（首次导航 / 表单 POST 之后） */
    private boolean cookieIsolation = true;
    private View trCover;
    private Runnable trCoverKill;
    private Runnable trEarly;
    private long transStartedLoad = -1L;
    private Runnable logBookRefresh;
    private int trTotalSeg = 0;
    private int trProgCnt = 0;
    private int trLastPct = -1;
    private EditText urlBar;
    private int dragPos = -1;
    private long lastBackMs = 0;
    private long bgAtMs = 0;
    private boolean selMode = false;
    private final java.util.HashSet<Integer> selSet = new java.util.HashSet<Integer>();
    private TextView logView, stepCount, glDelay, glLoop, glPre, glFail, btnRecord, scriptTitle;
    private LinearLayout batchBar;
    private TextView batchInfo, batchPauseBtn;
    private View edgeTab;
    private View recBar;
    private ProgressBar progress;
    private Runnable progressHide;
    private FrameLayout panel;
    private ListView stepList;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean devMode = false;

    /** 崩溃落盘：未捕获异常先写 last_crash.txt，下次启动读到后写进日志，方便定位「点了就闪退」 */
    private void installCrashGuard() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread th, Throwable e) {
                try {
                    java.io.StringWriter sw = new java.io.StringWriter();
                    java.io.PrintWriter pw = new java.io.PrintWriter(sw);
                    e.printStackTrace(pw);
                    pw.flush();
                    java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "last_crash.txt"));
                    out.write((sw.toString()).getBytes("UTF-8"));
                    out.flush();
                    out.close();
                    /* 同时直接写进日志文件：不用重启就能在「日志记录」里看到崩溃堆栈 */
                    try {
                        String[] ls = sw.toString().split("\n");
                        StringBuilder head = new StringBuilder("\n===== 崩溃 ");
                        head.append(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date())).append(" =====\n");
                        int cnt = 0;
                        for (String ln : ls) {
                            String l2 = ln.trim();
                            if (l2.length() == 0) continue;
                            head.append(l2).append("\n");
                            if (++cnt >= 16) break;
                        }
                        head.append("===== 崩溃结束 =====\n");
                        java.io.FileOutputStream lo = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "ablog.txt"), true);
                        lo.write(head.toString().getBytes("UTF-8"));
                        lo.close();
                    } catch (Throwable ignored) { }
                } catch (Throwable ignored) { }
                if (prev != null) prev.uncaughtException(th, e);
            }
        });
    }

    /** 启动时把上一次崩溃摘要读进日志（只读一次，读完删掉） */
    private void reportLastCrash() {
        try {
            java.io.File f = new java.io.File(getFilesDir(), "last_crash.txt");
            if (!f.exists()) return;
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) bos.write(b, 0, n);
            in.close();
            String txt = new String(bos.toByteArray(), "UTF-8").trim();
            String[] lines = txt.split("\n");
            StringBuilder sb = new StringBuilder();
            int cnt = 0;
            for (String ln : lines) {
                String l2 = ln.trim();
                if (l2.length() == 0) continue;
                sb.append(l2).append("\n");
                cnt++;
                if (cnt >= 12) break;
            }
            logMsg("（上次崩溃）" + sb.toString().trim());
            f.delete();
        } catch (Throwable ignored) { }
    }

    private JSONObject data;
    private JSONArray steps;
    private String curTitle = "";
    private StepAdapter adapter;

    private Dialog menuDlg;
    private long menuClosedAt = 0;
    /**
     * 4.14.86 多窗口并发：每个窗口一套 RunCtx。
     * 全局同名字段仍保留，是为了兼容旧代码：真正执行某一步时，
     * enterCtx() 把该窗状态装进全局字段，leaveCtx() 再写回。
     * 这样不需要把 1.7 万行里所有 web/runIdx 引用一次性重写。
     */
    private final java.util.LinkedHashMap<Long, RunCtx> runCtxs =
            new java.util.LinkedHashMap<Long, RunCtx>();
    private RunCtx activeCtx = null;
    private int batchMax = 2;
    /** 4.17.0：一键多开分片进行，避免 140 窗连续占用主线程触发 ANR */
    private boolean multiBusy = false;
    private int batchActive = 0;

    private JSONArray runSteps;
    private boolean failPhaseDone = false;
    private boolean panelOpen = false;
    private boolean recording = false;
    private boolean running = false;
    /** 批量任务：单 WebView 顺序跑完一个窗口再切下一个，窗口数量不设上限 */
    private boolean batchMode = false;
    private int batchPos = 0;
    private int batchWaitTok = 0;
    /** 批量暂停：暂停脚本，也暂停批次推进 */
    private boolean batchPaused = false;
    private int batchOk = 0;
    private int batchFail = 0;
    private int batchSkip = 0;
    /** 批量队列只存稳定 wid，关窗/排序后不需要重排队列 */
    private final java.util.ArrayList<Long> batchQueue = new java.util.ArrayList<Long>();
    private final StringBuilder batchReport = new StringBuilder();
    private int hlIdx = -1;
    private int failIdx = -1;
    /** 本轮已跑完的步骤（行号），用于列表里打勾 */
    private java.util.HashSet<Integer> doneSet = new java.util.HashSet<Integer>();
    /** 最近一次失败的原始原因，供长按查看 */
    private String failReason = "";
    /** 打勾/标红时的步骤条数，用来判断列表有没有被增删 */
    private int markSteps = -1;
    private java.util.ArrayList<String> failLines = new java.util.ArrayList<String>();
    /** 步骤号 -> 剩余重复次数（用于列表角标实时递减） */
    private java.util.HashMap<Integer, Integer> repLeft = new java.util.HashMap<Integer, Integer>();
    private static boolean fastCache = true;
    private static String lastFinishKey = "";
    private static long lastSpent = 0;
    private static boolean blockAppJump = true;
    private static boolean autoUnmask = true;
    private static boolean autoTrans = false;
    /* 原版 3.4.1 设置项补齐后的运行态开关 */
    private boolean nightMode = false;
    private boolean freezeBg = true;   /* 后台空闲窗口暂停渲染/定时器，跑脚本的窗口不冻结 */
    private volatile boolean dlWatchAlive = true;   /* 4.14.95：Activity 销毁后停止下载观察线程 */
    private boolean gestureOn = true;
    private boolean saveHistoryOn = true;
    private boolean loadFailPause = true;
    private boolean noSleep = false;
    private boolean viewCache = false;
    private boolean showIncomplete = false;
    private boolean redirectWait = true;
    private boolean forbidRedirect = false;
    private android.os.PowerManager.WakeLock wakeLock = null;
    private long lastUserAt = System.currentTimeMillis();
    private final Runnable leaveTick = new Runnable() {
        public void run() {
            try {
                boolean on = getSharedPreferences("ab_ui", 0).getBoolean("leave_mode", true);
                if (on && anyRunning() && System.currentTimeMillis() - lastUserAt > 5L * 60L * 1000L) {
                    if (panelOpen) { setPanel(false); logMsg("（离开模式）5 分钟无操作，已收起面板，脚本继续运行"); }
                    try { if (web != null) web.setKeepScreenOn(false); } catch (Throwable ignored) { }
                }
            } catch (Throwable ignored) { }
            ui.postDelayed(this, 60000);
        }
    };

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        lastUserAt = System.currentTimeMillis();
    }

    /** 从各种「跳APP」链接里捞出真正的网页地址，捞不到返回 null */
    private String appVerName() {
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Throwable t) { return ""; }
    }
    private String pickInnerUrl(String u) {
        String[] keys = { "url=", "target=", "redirect=", "jumpUrl=", "jumpto=", "link=" };
        for (String k : keys) {
            int i = u.indexOf(k);
            while (i >= 0) {
                String rest = u.substring(i + k.length());
                int end = rest.length();
                for (char c : new char[] { '&', '#', ';' }) {
                    int e = rest.indexOf(c);
                    if (e > 0 && e < end) end = e;
                }
                String v = rest.substring(0, end);
                try { v = android.net.Uri.decode(v); } catch (Throwable ignored) { }
                if (v.startsWith("http://") || v.startsWith("https://")) return v;
                i = u.indexOf(k, i + 1);
            }
        }
        return null;
    }
    private long loadAt = 0;
    private boolean paused = false;
    private boolean stepPending = false;
    /** 长按菜单「复制」暂存的一步 */
    private JSONObject stepClip = null;
    /** 当前这一步已经执行了几次（配合「设置重复次数」） */
    private int stepRepDone = 0;
    /** 每步累计执行次数（配合「限制执行次数」，按 类型+参数 记） */
    private java.util.HashMap<String, Integer> stepRuns = new java.util.HashMap<String, Integer>();
    private boolean waitingPage = false;
    private int runIdx = 0;
    private int runLoopDone = 0;
    private long roundStartMs = 0;
    private int token = 0;
    private int stepTok = 0;
    private int failCount = 0;
    /** 连续「页面 15 秒未加载完」的次数，超过 3 次直接停，避免在打不开的页面上空转 */
    private int navTimeouts = 0;
    private int okRound = 0;
    private int skippedSteps = 0;   // 本轮因禁用/开关关闭/数据异常被跳过的步数
    private boolean singleMode = false;   // 单步试跑：只跑一步，跑完立刻收尾
    /* 开发者工具数据：控制台与网络请求环形记录，只在本机内存，不写盘 */
    private final java.util.ArrayList<String> devConsole = new java.util.ArrayList<String>();
    private final java.util.ArrayList<String> devNet = new java.util.ArrayList<String>();
    private static void ringAdd(java.util.ArrayList<String> list, String line) {
        synchronized (list) {
            list.add(line);
            if (list.size() > 400) list.remove(0);
        }
    }
    private long runStartMs = 0;
    private int failRound = 0;

    private String HOME = "file:///android_asset/home/home.html";

    /** 可编辑的首页副本（应用私有目录）；存在就用它顶替 assets 里的内置首页 */
    /** 书签注入用的首页按钮块：写在 <body> 之后、其它样式之前，存盘即生效 */
    private String buildBookmarkTile(String title, String url) {
        String t = esc(title);
        String u = esc(url);
        return "\n<!-- ab-bookmark-begin -->" + t + "<!-- ab-bookmark-end -->\n"
                + "<div class=\"ab-bm-tile\" onclick=\"location.href='" + u + "'\" style=\"display:block;margin:10px 14px;padding:14px 16px;"
                + "background:linear-gradient(135deg,#2b3a67,#1d2640);border:1px solid #3d4f86;border-radius:12px;"
                + "color:#e8edff;font-size:15px;line-height:1.4;text-align:center;\">"
                + "<div style=\"font-weight:600\">★ " + t + "</div>"
                + "<div style=\"font-size:11px;color:#a3b3e0;margin-top:4px\">" + u + "</div></div>\n";
    }

    private String esc(String x) {
        if (x == null) return "";
        return x.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    /* 把书签按钮插进首页 <body>；没有 body 就追加到文件末尾 */
    private boolean injectBookmarkToHome(String title, String url) {
        try {
            String src = readHomeSource();
            if (src == null || src.length() == 0) return false;
            String tile = buildBookmarkTile(title, url);
            int i = src.toLowerCase().indexOf("<body");
            if (i >= 0) {
                int j = src.indexOf('>', i);
                if (j > 0) src = src.substring(0, j + 1) + tile + src.substring(j + 1);
                else src += tile;
            } else src += tile;
            writeHomeSource(src);
            return true;
        } catch (Throwable t) {
            logMsg("（首页）注入书签失败：" + t.getMessage());
            return false;
        }
    }

    /* 覆盖整条首页内容：删掉 <body> 内所有元素后重写为“书签墙” */
    private boolean replaceHomeWithBookmarks(java.util.ArrayList<String[]> bms) {
        try {
            StringBuilder html = new StringBuilder();
            html.append("<!DOCTYPE html>\n<html><head><meta charset=\"UTF-8\">")
                    .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">")
                    .append("<title>我的书签</title>")
                    .append("<style>body{margin:0;background:#12161f;font-family:sans-serif;color:#e8edff;padding:12px;}")
                    .append(".tile{display:block;margin:12px 0;padding:14px 16px;border-radius:12px;")
                    .append("background:linear-gradient(135deg,#2b3a67,#1d2640);border:1px solid #3d4f86;text-decoration:none;color:#e8edff;}")
                    .append(".u{font-size:11px;color:#a3b3e0;margin-top:4px;word-break:break-all;}</style></head><body>")
                    .append("<h3 style=\"margin:6px 0 12px\">我的书签（").append(bms.size()).append("）</h3>");
            for (String[] b : bms) {
                html.append("<a class=\"tile\" href=\"").append(esc(b[1])).append("\"><div style=\"font-weight:600;font-size:15px\">★ ")
                        .append(esc(b[0])).append("</div><div class=\"u\">").append(esc(b[1])).append("</div></a>\n");
            }
            html.append("</body></html>\n");
            writeHomeSource(html.toString());
            return true;
        } catch (Throwable t) {
            logMsg("（首页）替换为书签墙失败：" + t.getMessage());
            return false;
        }
    }

    private void writeHomeSource(String src) {
        try {
            java.io.FileOutputStream out = new java.io.FileOutputStream(homeFile());
            out.write(src.getBytes("UTF-8"));
            out.flush();
            out.close();
            refreshHomeUrl();
        } catch (Throwable t) {
            logMsg("（首页）写入失败：" + t.getMessage());
        }
    }

    /* 保存书签时询问是否同步到首页：追加一个按钮 / 整页换成书签墙 / 只存书签列表 */
    private void askSyncToHome(final String title, final String url) {
        final java.util.ArrayList<String[]> bms = readList(bmPref());
        String[] items = { "加到首页（顶部新增一个按钮）", "整页换成书签墙（覆盖首页内容）", "不改动首页" };
        popListBelow(urlBar, "已加入书签，是否同步到首页？", items, -1, new PickCb() {
            public void pick(int w) {
                if (w == 0) {
                    if (injectBookmarkToHome(title, url)) {
                        Toast.makeText(MainActivity.this, "已写入首页，回首页就能看到", Toast.LENGTH_SHORT).show();
                        logMsg("（首页）已加入书签按钮：" + title);
                    } else {
                        Toast.makeText(MainActivity.this, "写入首页失败，书签本身已保存", Toast.LENGTH_SHORT).show();
                    }
                } else if (w == 1) {
                    if (replaceHomeWithBookmarks(bms)) {
                        Toast.makeText(MainActivity.this, "首页已替换为书签墙（" + bms.size() + " 条）", Toast.LENGTH_SHORT).show();
                        logMsg("（首页）已整页替换为书签墙");
                    } else {
                        Toast.makeText(MainActivity.this, "替换首页失败，书签本身已保存", Toast.LENGTH_SHORT).show();
                    }
                }
                try { urlBar.clearFocus(); web.loadUrl(HOME); } catch (Throwable ignored) { }
            }
        });
    }

    private java.io.File homeFile() {
        return new java.io.File(getFilesDir(), "home.html");
    }

    private void refreshHomeUrl() {
        String oldHome = HOME;
        try {
            java.io.File f = homeFile();
            HOME = f.exists() ? ("file://" + f.getAbsolutePath()) : "file:///android_asset/home/home.html";
        } catch (Throwable ignored) {
            HOME = "file:///android_asset/home/home.html";
        }
        // 标签页/当前地址里残留的旧首页地址同步换掉，免得切标签又回到没改过的版本
        try {
            for (int i = 0; i < winStore.urls.size(); i++) {
                String tu = winStore.urls.get(i);
                if (tu != null && (tu.equals(oldHome) || tu.startsWith("file:///android_asset/home/home.html"))) winStore.urls.set(i, HOME);
            }
            if (curUrl != null && (curUrl.equals(oldHome) || curUrl.startsWith("file:///android_asset/home/home.html"))) curUrl = HOME;
        } catch (Throwable ignored) { }
    }

    /** 读当前生效的首页源码：改过的优先，否则用内置 */
    private String readHomeSource() {
        try {
            java.io.File f = homeFile();
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            java.io.InputStream in = f.exists() ? new java.io.FileInputStream(f) : getAssets().open("home/home.html");
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bos.write(b, 0, n);
            in.close();
            return new String(bos.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }
    private int autoSec = 0;
    private String curUrl = "";
    private int tabCur = 0;
    /** 4.15.1：当前窗口也按稳定 wid 记身份，下标只是显示缓存，排序/关窗后不再按 URL 猜 */
    private long tabCurWid = 0L;
    /** 每个窗口的独立标识（UA）：空串=跟随全局；和 winStore.urls 一一下标对应 */
    /** 新窗口自动分配标识时的轮转游标，保证连续新建不重复 */
    private int uaWinSeq = 0;
    /** 4.17.0：品牌轮转游标，和 uaWinSeq 分开，避免预设扫描把品牌节奏打乱 */
    private int uaBrandSeq = 0;
    /** 本窗标识是否锁定：锁定后不参与自动重排，仍占用唯一性判断 */
    /** 新窗标识分配策略：0=轮转，1=随机，2=指定族群（族内仍不重复） */
    private static final int UA_POLICY_ROTATE = 0;
    private static final int UA_POLICY_RANDOM = 1;
    private static final int UA_POLICY_FAMILY = 2;
    private static final String[] UA_FAMILIES = { "自动", "UC", "夸克", "百度", "QQ", "微信",
            "Chrome", "Firefox", "Safari", "Edge", "Opera", "Brave", "Vivaldi", "华为", "小米",
            "三星", "OPPO", "vivo", "荣耀", "一加", "真我", "魅族", "努比亚", "红魔", "索尼",
            "华硕", "摩托罗拉", "中兴", "联想", "搜狗", "360", "2345" };
    /** 每个窗口的加载状态：true=正在加载（列表显示 ⟳），false=已完成（显示 ✓） */
    /** 最近使用过的窗口网址，越靠前越新（用于恢复时按最近使用排序） */
    private final java.util.ArrayList<String> tabRecent = new java.util.ArrayList<String>();
    /** 4.17.0：活跃窗口池。WARM=保留 WebView 但暂停；0=不限制（这不是窗口数上限） */
    private int warmMax = 3;
    /** 4.17.0：Cookie 容器按 wid 先落内存，窗口恢复后再按 wid 绑定，避免启动时被 ensure() 截断 */
    private final java.util.LinkedHashMap<Long, WinCookieJar> pendingJarsByWid =
            new java.util.LinkedHashMap<Long, WinCookieJar>();
    private final java.util.ArrayList<WinCookieJar> pendingJarsLegacy =
            new java.util.ArrayList<WinCookieJar>();
    /** 4.17.0：冷窗 UI 快照（滚动/表单），切回时恢复 */
    private final java.util.HashMap<Long, JSONObject> coldUiStates =
            new java.util.HashMap<Long, JSONObject>();
    /** 4.17.0：窗口最近使用时间，用于 HOT/WARM/COLD 的 LRU 降冷 */
    private final java.util.HashMap<Long, Long> windowLastUsed =
            new java.util.HashMap<Long, Long>();
    private Runnable snapshotSaveRunnable = null;

    private final StringBuilder logBuf = new StringBuilder();

    /** 原版 3.4.1「通用 / 网页 / 脚本 / 性能 / 系统」里的可执行开关，启动时一次性读进内存 */
    /** 4.19.1：旧版把「某步失败就停止」默认成开，升级后仍会停。这里一次性迁到默认关。 */
    private void migrateFailContinue() {
        try {
            android.content.SharedPreferences sp = getSharedPreferences("ab_ui", 0);
            if (!sp.getBoolean("fail_continue_migrated", false)) {
                sp.edit().putBoolean("fail_stop", false)
                        .putBoolean("fail_continue_migrated", true).apply();
            }
        } catch (Throwable ignored) { }
    }

    private void loadRuntimeSettings() {
        android.content.SharedPreferences p = getSharedPreferences("ab_ui", 0);
        nightMode = p.getBoolean("night", false);
        freezeBg = p.getBoolean("freeze_bg", true);
        gestureOn = p.getBoolean("gesture", true);
        saveHistoryOn = p.getBoolean("save_history", true);
        loadFailPause = p.getBoolean("load_fail_pause", true);
        noSleep = p.getBoolean("no_sleep", false);
        viewCache = p.getBoolean("view_cache", false);
        showIncomplete = p.getBoolean("show_incomplete", false);
        redirectWait = p.getBoolean("redirect_wait", true);
        forbidRedirect = p.getBoolean("forbid_redirect", false);
        cookieIsolation = p.getBoolean("cookie_iso", true);
        warmMax = Math.max(0, p.getInt("warm_max", 3));
        /* loadWinCookieJars() 必须等窗口恢复后再调用：先加载会把 N 个容器塞进空窗口数组，
           随后 winStore.ensure() 按 1 个窗口截断，历史登录态全丢。 */
    }

    /** 原版 night.css 的效果：整页反色 + 图片二次反色，不破坏网页逻辑 */
    private void applyNightTo(WebView v) {
        if (v == null) return;
        final String js;
        if (nightMode) {
            js = "(function(){var d=document.getElementById('__ab_night');"
                    + "if(!d){d=document.createElement('style');d.id='__ab_night';"
                    + "(document.head||document.documentElement||document.body).appendChild(d);}"
                    + "d.textContent='html{filter:invert(1) hue-rotate(180deg)!important;background:#0b0f14!important}"
                    + "img,video,picture,canvas,svg{filter:invert(1) hue-rotate(180deg)!important}';})();";
        } else {
            js = "(function(){var d=document.getElementById('__ab_night');if(d&&d.parentNode)d.parentNode.removeChild(d);})();";
        }
        try { v.evaluateJavascript(js, null); } catch (Throwable ignored) { }
    }

    private void applyNightToAll() {
        for (int i = 0; i < winStore.webs.size(); i++) applyNightTo(winStore.webs.get(i));
    }

    /** 禁用系统休眠：只在脚本运行期间持有，退出/停止立即释放，避免长期耗电 */
    private void syncWakeLock() {
        syncKeepAlive();
        try {
            boolean need = noSleep && anyRunning();
            if (need) {
                if (wakeLock == null) {
                    android.os.PowerManager pm = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
                    wakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "ab:script");
                    wakeLock.setReferenceCounted(false);
                }
                if (!wakeLock.isHeld()) wakeLock.acquire();
            } else if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Throwable ignored) { }
    }

    /** 脚本运行期间用前台服务保活；所有窗口都停了就撤掉，不常驻通知 */
    private void syncKeepAlive() {
        try {
            if (anyRunning()) {
                Intent i = new Intent(this, KeepAliveService.class);
                i.putExtra("text", "脚本正在运行（" + Math.max(1, runCtxs.size()) + " 个窗口）");
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
            } else {
                stopService(new Intent(this, KeepAliveService.class));
            }
        } catch (Throwable ignored) { }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        UiTheme.init(this);
        setContentView(R.layout.activity_main);
        try {
            FrameLayout root = (FrameLayout) findViewById(R.id.root);
            if (root != null) {
                root.setBackgroundDrawable(null);
                backdrop = new DepthBackdropView(this);
                backdrop.setPack(UiTheme.pack());
                root.addView(backdrop, 0, new FrameLayout.LayoutParams(-1, -1));
            }
        } catch (Throwable ignored) { }
        loadRuntimeSettings();
        migrateFailContinue();
        try {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{ "android.permission.POST_NOTIFICATIONS" }, 1001);
            }
        } catch (Throwable ignored) { }
        try {
            Toast.makeText(this, "自动浏览器 Pro " + appVerName() + " 已启动", Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) { }


        ui.postDelayed(new Runnable() {
            public void run() { UpdateChecker.check(MainActivity.this, false); }
        }, 2000);
        web = findViewById(R.id.web);
        try { webHost = (FrameLayout) web.getParent(); } catch (Throwable ignored) { }
        try {
            web.setBackgroundColor(0x00000000);
            web.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                public void onScrollChange(View v, int sx, int sy, int ox, int oy) {
                    if (backdrop != null) backdrop.setScrollPx(sy);
                }
            });
        } catch (Throwable ignored) { }
        /* 4.15.0：启动就建立一个完整窗口槽位，WebView 直接绑定，避免数组长度错位 */
        winStore.add(HOME, "新窗口", "", false, false, new WinCookieJar(), false);
        winStore.webs.set(0, web);
        /* 4.17.0：先恢复窗口和 wid，再按 wid 绑定 Cookie 容器；顺序反了会被 ensure() 截断 */
        boolean restored = restoreWindowSnapshot();
        if (winStore.size() == 0) {
            winStore.add(HOME, "新窗口", "", false, false, new WinCookieJar(), false);
            winStore.webs.set(0, web);
        }
        loadWinCookieJars();
        applyPendingJarsToWindows();
        setTabCurrent(restored ? tabCur : 0);
        trCover = findViewById(R.id.tr_cover);
        urlBar = findViewById(R.id.url);
        try {
            View topBar = findViewById(R.id.top_bar);
            View bottomBar = findViewById(R.id.bottom_bar);
            if (topBar != null) topBar.setBackgroundDrawable(UiKit.glass(this, 20, true));
            if (bottomBar != null) bottomBar.setBackgroundDrawable(UiKit.glass(this, 22, true));
            if (urlBar != null) {
                urlBar.setBackgroundDrawable(UiKit.input(this));
                urlBar.setTextColor(UiTheme.pack().text);
                urlBar.setHintTextColor(UiTheme.pack().textFaint);
            }
        } catch (Throwable ignored) { }
        logView = findViewById(R.id.log);
        batchBar = findViewById(R.id.batch_bar);
        batchInfo = findViewById(R.id.batch_info);
        batchPauseBtn = findViewById(R.id.batch_pause);
        try {
            batchPauseBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { toggleBatchPause(); }
            });
            findViewById(R.id.batch_skip).setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { skipBatchWindow(); }
            });
            findViewById(R.id.batch_stop).setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { stopRun("已手动停止批量任务"); }
            });
        } catch (Throwable ignored) { }
        if (logView != null) {
            logView.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    final String[] items = { "复制全部日志", "清空日志" };
                    popListBelow(logView, null, items, -1, new PickCb() {
                        public void pick(int w) {
                            try {
                                if (w == 0) {
                                    String all = logBuf == null ? "" : logBuf.toString();
                                    if (all.length() == 0) {
                                        Toast.makeText(MainActivity.this, "还没有日志", Toast.LENGTH_SHORT).show();
                                        return;
                                    }
                                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                                    cm.setPrimaryClip(ClipData.newPlainText("ablog", all));
                                    Toast.makeText(MainActivity.this, "日志已复制（" + all.length() + " 字）", Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                                        .setTitle("清空日志？")
                                        .setMessage("界面日志和日志文件都会被清掉，出问题时就查不了。"
                                                + "\n先「复制全部日志」存一份更稳妥。")
                                        .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                                            public void onClick(DialogInterface d, int i) {
                                                logBuf.setLength(0);
                                                logView.setText("");
                                                try { new java.io.File("/storage/emulated/0/自动浏览器/ablog.txt").delete(); } catch (Throwable ignored) { }
                                                Toast.makeText(MainActivity.this, "日志已清空", Toast.LENGTH_SHORT).show();
                                            }
                                        })
                                        .setNegativeButton("取消", null)
                                        .show();
                            } catch (Throwable t) {
                                Toast.makeText(MainActivity.this, "操作失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                    return true;
                }
            });
        }
        progress = findViewById(R.id.progress);
        progressHide = new Runnable() {
            public void run() {
                progress.setAlpha(0f);
                progress.setVisibility(View.GONE);
                progress.setProgress(0);
            }
        };
        panel = findViewById(R.id.panel);

        edgeTab = findViewById(R.id.panel_handle);
        if (edgeTab != null) edgeTab.setVisibility(View.GONE);
        stepList = findViewById(R.id.step_list);
        stepCount = findViewById(R.id.step_count);
        scriptTitle = findViewById(R.id.script_title);
        glDelay = findViewById(R.id.gl_delay);
        glLoop = findViewById(R.id.gl_loop);
        glPre = findViewById(R.id.gl_pre);
        glFail = findViewById(R.id.gl_fail);
        glDelay.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { globalDialog(); }
        });
        glLoop.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { globalDialog(); }
        });
        recBar = findViewById(R.id.rec_bar);

        installCrashGuard();
        data = ScriptStore.load(this);
        if (data == null) data = new JSONObject();
        loadUrlHist();
        reportLastCrash();
        steps = data.optJSONArray("steps");
        if (steps == null) {
            steps = new JSONArray();
            try { data.put("steps", steps); } catch (Exception ignored) { }
        }
        normalizeAllSteps(steps);

        refreshHomeUrl();
        setupWeb(web);
        setupPanel();
        setupToolbar();

        android.view.ViewGroup.LayoutParams plp = panel.getLayoutParams();
        plp.width = panelW();
        if (plp instanceof android.widget.FrameLayout.LayoutParams) {
            android.widget.FrameLayout.LayoutParams flp = (android.widget.FrameLayout.LayoutParams) plp;
            flp.topMargin = dp(46);
            flp.bottomMargin = dp(74);
        }
        panel.setLayoutParams(plp);
        panel.setTranslationX(getResources().getDisplayMetrics().widthPixels);
        refreshAll();

        String target = winStore.size() > 0 ? winStore.urls.get(Math.max(0, Math.min(tabCur, winStore.size() - 1))) : HOME;
        if (target == null || target.length() == 0 || "about:blank".equals(target)) target = HOME;
        Intent firstIntent = getIntent();
        if (firstIntent != null && firstIntent.getData() != null) {
            String ds = firstIntent.getDataString();
            if (ds != null && (ds.startsWith("http://") || ds.startsWith("https://"))) target = ds;
        }
        autoSec = getSharedPreferences("ab_ui", 0).getInt("auto_refresh", 0);
        try {
            File mk = new File(getFilesDir(), "run_marker");
            if (mk.exists()) {
                mk.delete();
                logMsg("（提示）上一次执行没有正常结束（可能被系统杀掉或崩溃），这次是全新开始");
            }
        } catch (Throwable ignored) { }
        web.loadUrl(target);
        if (autoSec > 0) scheduleAuto();
        handleIncoming(firstIntent);
        lastUserAt = System.currentTimeMillis();
        ui.postDelayed(leaveTick, 60000);
        ui.postDelayed(new Runnable() {
            public void run() { maybeShowThemeIntro(); }
        }, 1600);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration nc) {
        super.onConfigurationChanged(nc);
        UiTheme.init(this);
        refreshThemeChrome();
    }

    @Override
    public void onBackPressed() {
        /* 返回键只保留这一条路径：以前 onKeyDown 和 onBackPressed 各写一套，
           实体返回键总先被 onKeyDown 吃掉，双击退出和关闭设置页的逻辑永远走不到。 */
        try {
            if (activePop != null && activePop.isShowing()) { activePop.dismiss(); return; }
        } catch (Throwable ignored) { }
        if (menuDlg != null && menuDlg.isShowing()) { menuDlg.dismiss(); return; }
        if (settingsLayer != null) { closeSettings(); return; }
        if (panelOpen) { setPanel(false); return; }
        if (web != null && web.canGoBack()) { web.goBack(); return; }
        long now = System.currentTimeMillis();
        /* 根页面双击返回才退出，第一次只提示，避免误触把正在跑的脚本关掉 */
        if (lastBackMs == 0 || now - lastBackMs > 2000) {
            lastBackMs = now;
            Toast.makeText(this, "再按一次返回退出（脚本与设置已自动保存）", Toast.LENGTH_SHORT).show();
            return;
        }
        lastBackMs = 0;
        try { saveData(); } catch (Throwable ignored) { }
        stopRun("退出程序");
        finish();
    }

    @Override
    protected void onNewIntent(Intent it) {
        super.onNewIntent(it);
        setIntent(it);
        try { dg("NI " + (it == null ? "null" : String.valueOf(it.getDataString()))); } catch (Throwable ignored) { }
        if (it != null && it.getData() != null) {
            String u = it.getDataString();
            if (u != null && u.length() > 0 && (u.startsWith("http://") || u.startsWith("https://"))) {
                final String fu = u;
                web.post(new Runnable() { public void run() { try { web.loadUrl(fu); } catch (Throwable ignored) { } } });
                logMsg("加载完成 " + u);
                return;
            }
        }
        handleIncoming(it);
    }

    /* ---------------- WebView ---------------- */

    private void setupWeb(final WebView vw) {
        WebSettings s = vw.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(false);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        fastCache = getSharedPreferences("ab_ui", 0).getBoolean("fast_cache", true);
        blockAppJump = getSharedPreferences("ab_ui", 0).getBoolean("block_app", true);
        autoUnmask = getSharedPreferences("ab_ui", 0).getBoolean("auto_unmask", true);
        autoTrans = getSharedPreferences("ab_ui", 0).getBoolean("auto_trans", true);
        WebTranslate.init(this);
        if (autoTrans) WebTranslate.warmUp();
        s.setCacheMode(fastCache ? WebSettings.LOAD_CACHE_ELSE_NETWORK : WebSettings.LOAD_DEFAULT);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        /* 新窗口必须继承当前字号和「载入图片」开关，否则每开一个窗就回到 100% 并重新拉图 */
        s.setTextZoom(getSharedPreferences("ab_ui", 0).getInt("text_zoom", 100));
        s.setBlockNetworkImage(!getSharedPreferences("ab_ui", 0).getBoolean("load_image", true));
        applyPageCacheTo(vw);
        vw.setVerticalScrollBarEnabled(false);
        vw.setHorizontalScrollBarEnabled(false);
        vw.setScrollbarFadingEnabled(false);
        vw.setOverScrollMode(View.OVER_SCROLL_NEVER);
        vw.setBackgroundColor(0xFFFFFFFF);
        vw.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);

        try {
            s.setAllowFileAccessFromFileURLs(true);
            s.setAllowUniversalAccessFromFileURLs(true);
        } catch (Throwable ignored) { }
        applyUa(s);

        devMode = getSharedPreferences("ab_ui", 0).getBoolean("dev_mode", false);
        WebView.setWebContentsDebuggingEnabled(devMode);
        vw.addJavascriptInterface(new Bridge(vw), "Android");
        try { vw.setDrawingCacheEnabled(viewCache); } catch (Throwable ignored) { }

        /* 原版手势控制：网页内左滑后退、右滑前进；不拦截正常滚动 */
        vw.setOnTouchListener(new View.OnTouchListener() {
            private float x0, y0;
            private long t0;
            public boolean onTouch(View vv, android.view.MotionEvent e) {
                if (!gestureOn) return false;
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    x0 = e.getX(); y0 = e.getY(); t0 = System.currentTimeMillis();
                    return false;
                }
                if (e.getAction() == android.view.MotionEvent.ACTION_UP) {
                    float dx = e.getX() - x0, dy = e.getY() - y0;
                    long dt = System.currentTimeMillis() - t0;
                    if (dt < 420 && Math.abs(dx) > 90 && Math.abs(dy) < 55) {
                        WebView target = (vv instanceof WebView) ? (WebView) vv : web;
                        try {
                            if (dx > 0) {
                                if (target.canGoBack()) { target.goBack(); return true; }
                            } else {
                                if (target.canGoForward()) { target.goForward(); return true; }
                            }
                        } catch (Throwable ignored) { }
                    }
                }
                return false;
            }
        });


        vw.setWebViewClient(new WebViewClient() {
            /* 4.15.2：渲染进程被系统回收或自身崩溃时，WebView 默认会把整个应用一起带走。
               浏览器的正确行为是只废弃出问题的那一个窗口，其它窗口和脚本继续活着。
               返回 true = 已处理，系统不再杀进程；这里异步重建该窗口的 WebView。 */
            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
                boolean crashed = false;
                try { crashed = detail != null && detail.didCrash(); } catch (Throwable ignored) { }
                String seen = null;
                try { seen = v == null ? null : v.getUrl(); } catch (Throwable ignored) { }
                try { dg("RPG " + (crashed ? "crash" : "kill") + " " + seen); } catch (Throwable ignored) { }
                recoverRendererGone(v, crashed, seen);
                return true;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String u) {
                try { dg("SOU " + u); } catch (Throwable ignored) { }
                /* file:// 首页里的 http 链接，Chromium 不允许文档自己跨到网络页，
                   必须由 App 接管加载，否则点了完全没反应 */
                if (u != null && (u.startsWith("http://") || u.startsWith("https://"))) {
                    String cur = (v == null || v.getUrl() == null) ? "" : v.getUrl();
                    if (cur.startsWith("file:")) {
                        try { v.loadUrl(u); } catch (Throwable ignored) { }
                        return true;
                    }
                }
                return handleScheme(u);
            }

            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, android.webkit.WebResourceRequest req) {
                int wpi = winIndexOf(v);
                String url = req.getUrl() == null ? "" : req.getUrl().toString();
                String method = req.getMethod() == null ? "GET" : req.getMethod().toUpperCase(Locale.US);
                try {
                    if (cookieIsolation && wpi >= 0) {
                        ensureJarSlots();
                        if (!"GET".equals(method)) {
                            /* 表单/XHR POST 拿不到 body，交给 WebView；登录类请求 1.5 秒后回灌 Cookie */
                            String lu = url == null ? "" : url.toLowerCase(Locale.US);
                            if (req.isForMainFrame() || lu.contains("login") || lu.contains("signin")
                                    || lu.contains("passport") || lu.contains("auth") || lu.contains("sso")) {
                                if (wpi < winStore.cookieSeeds.size()) winStore.cookieSeeds.set(wpi, Boolean.TRUE);
                                scheduleSeedJar(wpi, v == null ? url : v.getUrl());
                            }
                        } else if (req.isForMainFrame() && url.startsWith("http")) {
                            String ck = jarOf(wpi).headerFor(url);
                            if (ck.length() > 0) {
                                android.webkit.WebResourceResponse cr = cookieFetch(req, wpi,
                                        v == null ? "" : v.getSettings().getUserAgentString());
                                if (cr != null) return cr;
                            } else {
                                if (wpi < winStore.cookieSeeds.size()) winStore.cookieSeeds.set(wpi, Boolean.TRUE);
                            }
                        }
                    }
                    /* 优先用本窗口绑定的代理（新建窗口时填的 window_proxy），否则用全局代理 */
                    String winProxy = "";
                    try {
                        RunCtx wpc = wpi >= 0 ? ctxOf(wpi) : null;
                        if (wpc != null && wpc.proxy != null) winProxy = wpc.proxy.trim();
                        if (winProxy.length() == 0 && wpi >= 0) winProxy = winStore.proxyAt(wpi);
                    } catch (Throwable ignored) { }
                    if (winProxy.length() > 0 || proxyOn()) {
                        android.webkit.WebResourceResponse pr = proxyFetch(req, winProxy, wpi);
                        if (pr != null) return pr;
                    }
                } catch (Throwable ignored) { }
                try {
                    if (devMode) ringAdd(devNet, req.getMethod() + "  " + url);
                    String host = req.getUrl() == null ? null : req.getUrl().getHost();
                    // 知乎专栏：直接地址栏访问没有 Referer，服务端一律回 403 空页。补上来源头再取一次。
                    if (host != null && host.contains("zhihu.com") && req.isForMainFrame()
                            && url.startsWith("http") && !url.contains("/api/")) {
                        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                        c.setConnectTimeout(15000);
                        c.setReadTimeout(20000);
                        c.setInstanceFollowRedirects(true);
                        c.setRequestProperty("User-Agent", vw.getSettings().getUserAgentString());
                        c.setRequestProperty("Referer", "https://www.zhihu.com/");
                        c.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8");
                        c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8");
                        String ck = android.webkit.CookieManager.getInstance().getCookie(url);
                        if (ck != null && ck.length() > 0) c.setRequestProperty("Cookie", ck);
                        if (c.getResponseCode() == 200) {
                            String ct = c.getContentType();
                            if (ct != null && (ct.contains("text/html") || ct.contains("application/json"))) {
                                return new android.webkit.WebResourceResponse("text/html", "utf-8", c.getInputStream());
                            }
                        }
                    }
                } catch (Throwable ignored) { }
                return null;
            }

            @Override
            public void onPageStarted(WebView v, String u, android.graphics.Bitmap icon) {
                try { dg("PS " + u); } catch (Throwable ignored) { }
                int wiEvt = winIndexOf(v);
                if (wiEvt >= 0 && wiEvt != tabCur) {
                    int wi = winIndexOf(v);
                    if (wi >= 0) {
                        if (u != null && !u.startsWith("about:") && wi < winStore.urls.size()) winStore.urls.set(wi, u);
                        setTabLoading(wi, true);
                        injectWinFp(v, wi);
                        RunCtx rc = ctxOf(wi);
                        if (rc != null) {
                            rc.loadAt = System.currentTimeMillis();
                            if (u != null && !u.equals(rc.retryUrl)) {
                                rc.retryUrl = u;
                                rc.retryLeft = getSharedPreferences("ab_ui", 0).getInt("net_retry", 2);
                            }
                            if (rc.running && rc.waitingPage) scheduleNavTimeout(rc);
                        }
                    }
                    return;
                }
                try { WebTranslate.setHost(android.net.Uri.parse(u).getHost()); } catch (Throwable ignored) { }
                if (u != null && !u.startsWith("about:") && tabCur >= 0 && tabCur < winStore.urls.size()) {
                    winStore.urls.set(tabCur, u);
                }
                smartUa(u);
                injectWinFp(v, tabCur);
                loadAt = System.currentTimeMillis();
                setTabLoading(tabCur, true);
                transStartedLoad = -1L;
                ui.removeCallbacks(loadContinue);
                if (trEarly != null) ui.removeCallbacks(trEarly);
                hideTrCover();
                RunCtx rc = ctxOf(tabCur);
                if (rc != null) {
                    if (u != null && !u.equals(rc.retryUrl)) {
                        rc.retryUrl = u;
                        rc.retryLeft = getSharedPreferences("ab_ui", 0).getInt("net_retry", 2);
                    }
                    scheduleNavTimeout(rc);
                }
                else { ui.removeCallbacks(navTimeout); ui.postDelayed(navTimeout, 16000); }
                /* 不再在 onPageStarted 抢跑：此时 JS 桥尚未注入，提交必然落空 */

            }

            @Override
            public void onPageFinished(WebView v, String u) {
                int wiEvt = winIndexOf(v);
                if (wiEvt >= 0 && wiEvt != tabCur) {
                    int wi = wiEvt;
                    if (wi >= 0) {
                        if (u != null && !u.startsWith("about:") && wi < winStore.urls.size()) winStore.urls.set(wi, u);
                        String tt = v.getTitle();
                        if (wi < winStore.titles.size()) winStore.titles.set(wi, tt == null ? "" : tt);
                        setTabLoading(wi, false);
                        if (cookieIsolation && wi < winStore.cookieSeeds.size() && winStore.cookieSeeds.get(wi).booleanValue()) {
                            seedJarFromGlobal(wi, u);
                            winStore.cookieSeeds.set(wi, Boolean.FALSE);
                        }
                        applyNightTo(v);
                        injectWinFp(v, wi);
                        restoreColdUiState(v, wi);
                        routeCtxPageFinished(wi, u);
                    }
                    return;
                }
                if (running && !waitingPage && !stepPending && u != null && !u.startsWith("about:") && !u.startsWith("file:")) {
                    logMsg("（提示）页面已被跳转，脚本继续在当前页面执行：" + u);
                }
                if (u != null && !u.startsWith("about:")) {
                    curUrl = u;
                    recordTab(u);
                    final String finUrl = u;
                    ui.postDelayed(new Runnable() {
                        public void run() {
                            try {
                                String now2 = vw == null ? null : vw.getUrl();
                                if (now2 != null && now2.equals(finUrl)) recordUrlHist(finUrl);
                            } catch (Throwable ignored) { }
                        }
                    }, 1200);
                    String t = v.getTitle();
                    curTitle = t == null ? "" : t;
                    // 地址栏恒显示真实地址：原来优先显示网页标题，用户看不到自己在哪个网址
                    if (!urlBar.hasFocus()) apiSetUrl(u);
                }
                setTabLoading(tabCur, false);
                if (cookieIsolation) {
                    /* 当前窗的页面完成时，系统 CookieManager 基本就是它的登录态；抓进本窗容器 */
                    seedJarFromGlobal(tabCur, u);
                    if (tabCur < winStore.cookieSeeds.size()) winStore.cookieSeeds.set(tabCur, Boolean.FALSE);
                }
                applyNightTo(v);
                injectBridge();
                injectWinFp(vw);
                restoreColdUiState(vw, tabCur);
                final String fpUrl = u;
                ui.postDelayed(new Runnable() { public void run() {
                    try { if (vw != null && fpUrl != null && fpUrl.equals(vw.getUrl())) injectWinFp(vw); } catch (Throwable ignored) { }
                } }, 350);
                ui.postDelayed(new Runnable() { public void run() {
                    try { if (vw != null && fpUrl != null && fpUrl.equals(vw.getUrl())) injectWinFp(vw); } catch (Throwable ignored) { }
                } }, 1400);
                if (recording) injectRecorder();
                injectUserScripts(u);
                devAutoCss(u);
                /* file:// 首页里的 http 链接：Chromium 不允许跨 scheme 自跳，接管为原生加载（极简脚本，无探针） */
                if (u != null && u.startsWith("file:")) {
                    final String cjs = Js.readAsset(MainActivity.this, "click.js");
                    ui.postDelayed(new Runnable() { public void run() { try { vw.evaluateJavascript(cjs, null); } catch (Throwable ignored) { } } }, 200);
                }
                if (autoUnmask) {
                    final String js = Js.readAsset(MainActivity.this, "unmask.js");
                    final Runnable kill = new Runnable() { public void run() { try { vw.evaluateJavascript(js, null); } catch (Throwable ignored) { } } };
                    ui.postDelayed(kill, 700);
                    ui.postDelayed(kill, 1800);
                    ui.postDelayed(kill, 3500);
                }
                if (autoTrans && u != null && !u.startsWith("about:") && !u.startsWith("file:")) {
                    final boolean early = transStartedLoad == loadAt;
                    ui.postDelayed(new Runnable() {
                        public void run() {
                            /* 用户要求不要遮罩：不再显示白底转圈层 */
                            translatePage(true);
                        }
                    }, early ? 900 : 300);
                }
                final String fu = u;
                final String ft = v.getTitle();
                new Thread(new Runnable() { public void run() { pushHistory(ft, fu); } }).start();
                try { vw.evaluateJavascript("window.__AB_INPUT_POS=0;", null); } catch (Throwable ignored) { }
                /* 最后一道防线：WebView 自带的英文错误页（chrome-error）不允许注入 JS，
                   回调为 null 就是铁证。只有 30 秒内确实发生过主框架失败时才动手，不会误伤正常页面。 */
                ui.postDelayed(new Runnable() {
                    public void run() {
                        try {
                            long dt = System.currentTimeMillis() - lastErrAt;
                            if (lastErrAt <= 0 || dt > 30000) return;
                            String nu = vw.getUrl();
                            String bad = lastErrUrl;
                            if (nu != null && (nu.startsWith("http://") || nu.startsWith("https://"))) {
                                bad = nu;
                            } else if (nu != null && !nu.startsWith("chrome-error") && !"about:blank".equals(nu)) {
                                return; /* 是正常的本地/数据页，不动 */
                            }
                            if (bad == null || bad.length() == 0) return;
                            final String pu = bad;
                            vw.evaluateJavascript("1+1", new android.webkit.ValueCallback<String>() {
                                public void onReceiveValue(String val) {
                                    if (val != null && !"null".equals(val) && val.length() > 0) return; /* JS 正常，是真正的网页 */
                                    try {
                                        logMsg("发现 WebView 原生错误页，替换为中文提示", false);
                                        loadErrorPage(pu, lastErrDesc, lastErrCode);
                                    } catch (Throwable ignored) { }
                                }
                            });
                        } catch (Throwable ignored) { }
                    }
                }, 900);
                long spent = loadAt > 0 ? System.currentTimeMillis() - loadAt : 0;
                if (spent > 0) lastSpent = spent;
                String finKey = String.valueOf(loadAt) + "|" + (u == null ? "" : u);
                boolean dupFinish = finKey.equals(lastFinishKey);
                lastFinishKey = finKey;
                if (!dupFinish) {
                    logMsg("[窗口" + (tabCur + 1) + "] 加载完成 " + (u == null ? "" : u)
                            + (spent > 0 ? "（" + spent + "ms）" : ""), false);
                }
                if (reopenPageCard) {
                    reopenPageCard = false;
                    ui.postDelayed(new Runnable() { public void run() { showPageProps(); } }, 1000);
                }
                if (u != null && (u.contains("zhihu.com") || u.contains("weibo.com")
                        || u.contains("xiaohongshu.com") || u.contains("douyin.com")
                        || u.contains("baijiahao") || u.contains("jianshu.com"))) {
                    final String fgu = u;
                    ui.postDelayed(new Runnable() {
                        public void run() {
                            try {
                                vw.evaluateJavascript("(function(){var b=document.body;var t=b?((b.innerText||'').replace(/\\s+/g,'').length):0;return t+'|'+(document.images?document.images.length:0);})()",
                                    new android.webkit.ValueCallback<String>() {
                                        public void onReceiveValue(String val) {
                                            try {
                                                String sv = val == null ? "" : val.replace("\"", "");
                                                int p = sv.indexOf('|');
                                                if (p <= 0) return;
                                                int tx = Integer.parseInt(sv.substring(0, p));
                                                int im = Integer.parseInt(sv.substring(p + 1));
                                                if (tx < 60 && im == 0) {
                                                    logMsg("站点拦住了页面（空页）：" + fgu, false);
                                                    loadBlockedPage(fgu);
                                                }
                                            } catch (Throwable ignored) { }
                                        }
                                    });
                            } catch (Throwable ignored) { }
                        }
                    }, 1800);
                }
                routeCtxPageFinished(tabCur, u);
            }

            @Override
            public void onReceivedError(WebView v, android.webkit.WebResourceRequest req, android.webkit.WebResourceError err) {
                int wiEvt = winIndexOf(v);
                if (wiEvt >= 0 && wiEvt != tabCur) {
                    int wi = wiEvt;
                    RunCtx rc = ctxOf(wi);
                    if (rc != null && rc.running && req != null) {
                        boolean mf = true;
                        try { mf = req.isForMainFrame(); } catch (Throwable ignored) { }
                        if (mf) {
                            int code = -1; String desc = "";
                            try { if (err != null) { code = err.getErrorCode(); desc = String.valueOf(err.getDescription()); } } catch (Throwable ignored) { }
                            String fu = req.getUrl() == null ? "" : req.getUrl().toString();
                            enterCtx(rc);
                            try { handleMainError(code, desc, fu); } finally { leaveCtx(rc); }
                        }
                    }
                    return;
                }
                /* 只有主文档失败才算真失败；图片/字体/统计脚本挂了不能动整页 */
                if (req == null) return;
                boolean mainFrame = true;
                try { mainFrame = req.isForMainFrame(); } catch (Throwable ignored) { }
                String cur0 = null;
                try { cur0 = v.getUrl(); } catch (Throwable ignored) { }
                /* 子资源失败不动整页；但当前主文档压根没有可用页面时，这就是主框架失败 */
                if (!mainFrame && cur0 != null && cur0.startsWith("http")) return;
                int code = -1;
                String desc = "";
                try {
                    if (err != null) {
                        code = err.getErrorCode();
                        desc = String.valueOf(err.getDescription());
                    }
                } catch (Throwable ignored) { }
                String failingUrl = (req.getUrl() == null) ? "" : req.getUrl().toString();
                MainActivity.this.handleMainError(code, desc, failingUrl);
            }

            @Override
            public void onReceivedSslError(WebView v, android.webkit.SslErrorHandler handler, android.net.http.SslError err) {
                /* 证书链不完整 / 老旧 CA / 运营商劫持导致的握手失败：
                   先按常规取消，但把问题说清楚，并允许用户自己选择继续 */
                String host = "";
                try { host = (err == null || err.getUrl() == null) ? "" : android.net.Uri.parse(err.getUrl()).getHost(); } catch (Throwable ignored) { }
                try { dg("SSLERR " + host); } catch (Throwable ignored) { }
                final android.webkit.SslErrorHandler h = handler;
                final String hostName = (host == null) ? "" : host;
                // 脚本执行中不能弹框：一个证书弹窗会把整个自动流程卡死等人点，直接取消并记日志
                if (running) {
                    try { h.cancel(); } catch (Throwable ignored) { }
                    logMsg("（提示）" + (hostName.length() == 0 ? "该站点" : hostName) + " 证书错误，执行中自动取消加载");
                    return;
                }
                try {
                    new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("这个网站的证书有问题")
                        .setMessage("站点：" + hostName + "\n\n可能是证书过期、证书链不完整，或网络链路被干扰。\n继续访问有被窃听风险，只在信任该站点时才继续。")
                        .setPositiveButton("继续访问", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { try { h.proceed(); } catch (Throwable ignored) { } }
                        })
                        .setNegativeButton("返回", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { try { h.cancel(); } catch (Throwable ignored) { } }
                        })
                        .show();
                } catch (Throwable t) {
                    try { h.cancel(); } catch (Throwable ignored) { }
                }
            }

            @Override
            public void onReceivedError(WebView v, int code, String desc, String failingUrl) {
                if (v == null) return;
                /* 旧版回调没有 isForMainFrame 可判断，系统会把子资源失败也丢进来；
                   这里只认「失败地址 == 当前主文档地址」的情况 */
                if (failingUrl == null) return;
                String cur = null;
                try { cur = v.getUrl(); } catch (Throwable ignored) { }
                if (cur != null && cur.startsWith("http") && !cur.equals(failingUrl)) return;
                int wi = winIndexOf(v);
                if (wi < 0) return;
                RunCtx c = ctxOf(wi);
                if (c != null && wi != tabCur) {
                    // 后台窗口失败也要走它自己的上下文，否则会把前台窗口的状态改坏
                    enterCtx(c);
                    try { handleMainError(code, desc, failingUrl); } finally { leaveCtx(c); }
                    return;
                }
                handleMainError(code, desc, failingUrl);
            }
        });

        vw.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView view, boolean dialog, boolean userGesture, android.os.Message resultMsg) {
                /* 不再创建未挂载的隐藏 WebView：那会让导航渲染到一个看不见的窗口上，
                   表现为「点了链接屏幕不动」。新窗口请求一律在当前视图里打开 */
                return false;
            }
            @Override
            public void onProgressChanged(WebView v, int p) {
                if (v != null && web != null && v != web) return;
                ui.removeCallbacks(progressHide);
                if (p >= 100) {
                    progress.setProgress(100);
                    progress.setVisibility(View.VISIBLE);
                    // 到 100% 先亮 200ms 再收起并复位，避免下次加载停在 100%
                    ui.postDelayed(progressHide, 200);
                } else {
                    progress.setVisibility(View.VISIBLE);
                    progress.setAlpha(1f);
                    progress.setProgress(p);
                }
                refreshNav();
            }

            @Override
            public boolean onConsoleMessage(android.webkit.ConsoleMessage m) {
                // 控制台消息每次都跨 JNI，重页面上会拖慢渲染，只在录制/调试时记
                if (recording) logMsg(m.message());
                if (devMode) {
                    String lv = "日志";
                    try {
                        switch (m.messageLevel()) {
                            case ERROR: lv = "错误"; break;
                            case WARNING: lv = "警告"; break;
                            case DEBUG: lv = "调试"; break;
                            case TIP: lv = "提示"; break;
                            default: lv = "日志";
                        }
                    } catch (Throwable ignored) { }
                    ringAdd(devConsole, "[" + lv + "] " + m.message()
                            + (m.sourceId() == null ? "" : "  (" + m.sourceId() + ":" + m.lineNumber() + ")"));
                }
                return true;
            }
        });

        try {
            android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
            cm.setAcceptCookie(true);
            cm.setAcceptThirdPartyCookies(vw, true);
        } catch (Throwable ignored) { }

        vw.setDownloadListener(new android.webkit.DownloadListener() {
            public void onDownloadStart(String url, String ua, String cd, String mime, long len) {
                download(url, ua, cd, mime);
            }
        });
    }

    /** 页面加载完成：按窗口索引把“加载后续跑”送回对应 RunCtx */
    private void routeCtxPageFinished(int wi, String u) {
        RunCtx c = ctxOf(wi);
        if (c == null) return;
        c.loadAt = System.currentTimeMillis();
        if (u != null && !u.startsWith("about:")) c.url = u;
        if (c.startAfterLoad) {
            c.startAfterLoad = false;
            ui.postDelayed(new Runnable() {
                public void run() {
                    RunCtx now = ctxByWid(c.wid);
                    if (now == c && !c.ended && !c.running) beginCtx(c);
                }
            }, 700);
            return;
        }
        if (c.running && c.waitingPage) {
            ui.postDelayed(new Runnable() {
                public void run() {
                    RunCtx now = ctxByWid(c.wid);
                    if (now == c && c.running && c.waitingPage) {
                        enterCtx(c);
                        try { loadContinue.run(); } finally { leaveCtx(c); }
                    }
                }
            }, redirectWait ? 1200 : 450);
        }
    }

    /** 每窗独立的导航超时：页面 15 秒没完成就强制推进，连续 3 次停这个窗口 */
    private void scheduleNavTimeout(final RunCtx c) {
        final long at = c.loadAt;
        ui.postDelayed(new Runnable() {
            public void run() {
                RunCtx now = ctxByWid(c.wid);
                if (now != c || !c.running || !c.waitingPage || c.loadAt != at) return;
                if (System.currentTimeMillis() - c.loadAt < 15000) return;
                enterCtx(c);
                try {
                    waitingPage = false;
                    stepPending = false;
                    c.waitingPage = false;
                    c.stepPending = false;
                    navTimeouts++;
                    String cu = "";
                    try { cu = web.getUrl(); } catch (Throwable ignored) { }
                    if (cu == null) cu = "";
                    if (navTimeouts >= 3) {
                        logMsg("〔窗口" + (c.win + 1) + "〕连续 3 次页面加载超时，自动停止这个窗口");
                        finishRun("页面连续 3 次加载超时，脚本已停止");
                    } else {
                        logMsg("〔窗口" + (c.win + 1) + "〕页面 15 秒未加载完成，继续下一步（连续第 " + navTimeouts + " 次）");
                        advance();
                    }
                } finally {
                    leaveCtx(c);
                }
            }
        }, 16000);
    }

    private final Runnable navTimeout = new Runnable() {
        public void run() {
            if (!(running && waitingPage)) return;
            if (System.currentTimeMillis() - loadAt < 15000) return;
            waitingPage = false;
            stepPending = false;
            navTimeouts++;
            String cu = "";
            try { cu = web.getUrl(); } catch (Throwable ignored) { }
            if (cu == null) cu = "";
            if (navTimeouts >= 3) {
                logMsg("（提示）已连续 " + navTimeouts + " 次页面加载超时" + (cu.length() > 0 ? "（停在 " + cut(cu, 60) + "）" : "") + "，自动停止脚本");
                finishRun("页面连续 3 次加载超时，脚本已停止");
                return;
            }
            logMsg("（提示）页面 15 秒未加载完成，继续下一步（连续第 " + navTimeouts + " 次）"
                    + (cu.length() > 0 ? "（停在 " + cut(cu, 60) + "）" : ""));
            advance();
        }
    };

    private final Runnable loadContinue = new Runnable() {
        public void run() {
            if (!(running && waitingPage)) return;
            waitingPage = false;
            stepPending = false;
            advance();
        }
    };

    private static String bridgeJs, recorderJs;

    private void injectBridge() {
        if (bridgeJs == null) bridgeJs = Js.bridge(this);
        web.evaluateJavascript(bridgeJs, null);
    }

    private void injectRecorder() {
        if (recorderJs == null) recorderJs = Js.recorder(this);
        web.evaluateJavascript(recorderJs, null);
    }

    private static String sysUa;

    /** 去掉 webview 标记，装成真手机 Chrome：知乎/微博/小红书这类站点专门拦 wv 标记 */
    private String cleanMobileUa() {
        String u = sysUa == null ? "" : sysUa;
        if (u.length() == 0) return "Mozilla/5.0 (Linux; Android 13; " + android.os.Build.MODEL
                + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
        u = u.replace("; wv)", ")");                 // 去掉 wv 标记
        u = u.replace("; wv;", "; wv;".equals("") ? "" : ";");
        u = u.replace(" Version/4.0", "");           // 去掉旧 WebView 的 Version/4.0
        u = u.replace("; K)", "; " + android.os.Build.MODEL + ")");
        return u;
    }

    /** 全局标识解析：返回当前设置对应的 UA 字符串（不直接写进 WebSettings） */
    private String resolvedUa(WebSettings s) {
        if (sysUa == null) {
            try { sysUa = android.webkit.WebSettings.getDefaultUserAgent(this); } catch (Throwable t) { }
            if (sysUa == null && s != null) sysUa = s.getUserAgentString();
            if (sysUa == null) sysUa = "";
        }
        String origin = sysUa;
        int mode = getSharedPreferences("ab_ui", 0).getInt("ua", 0);
        if (mode == 3) {
            String cu = getSharedPreferences("ab_ui", 0).getString("ua_custom", "");
            return cu.length() > 0 ? cu : origin;
        }
        if (mode > 3 && mode < UA_PRESETS.length && UA_PRESETS[mode][1] != null && UA_PRESETS[mode][1].length() > 0) {
            return UA_PRESETS[mode][1];
        }
        if (mode > 3) return cleanMobileUa();   /* 越界残留值退回手机默认 */
        if (mode == 1) return UA_PRESETS[1][1];
        else if (mode == 2) return UA_PRESETS[2][1];
        return cleanMobileUa();
    }

    private void applyUa(WebSettings s) {
        s.setUserAgentString(resolvedUa(s));
    }

    /** 当前标识名称，给「运行环境」和切换按钮用 */
    /* 预置标识库：序号就是 prefs 里的 ua 值，加新项只往末尾追加，不改旧序号 */
    private static final String[][] UA_PRESETS = {
            { "", "" },
            { "Windows · Chrome 124", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36" },
            { "iPhone · Safari 17.4", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Mobile/15E148 Safari/604.1" },
            { "自定义", "" },
            { "Windows · Firefox 125", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:125.0) Gecko/20100101 Firefox/125.0" },
            { "Windows · Edge 124", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36 Edg/124.0.2478.51" },
            { "Mac · Safari 17.4", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4.1 Safari/605.1.15" },
            { "Mac · Chrome 124", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36" },
            { "Linux · Chrome 124", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36" },
            { "iPad · iPadOS 17.4 Safari", "Mozilla/5.0 (iPad; CPU OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Mobile/15E148 Safari/604.1" },
            { "Android 手机 · Chrome 124", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36" },
            { "Android 平板 · Chrome 124", "Mozilla/5.0 (Linux; Android 13; SM-X910) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36" },
            { "三星 Galaxy S23", "Mozilla/5.0 (Linux; Android 14; SM-S911B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36" },
            { "小米 MIUI 浏览器 18", "Mozilla/5.0 (Linux; U; Android 13; zh-cn; Redmi K60 Build/TKQ1.221114.001) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.127 Mobile Safari/537.36 XiaoMi/MiuiBrowser/18.2.240419" },
            { "华为浏览器 14", "Mozilla/5.0 (Linux; Android 13; HarmonyOS; ELS-AN00; HMSCore 6.12.0.302) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.5735.196 HuaweiBrowser/14.0.0.322 Mobile Safari/537.36" },
            { "微信内置浏览器（安卓）", "Mozilla/5.0 (Linux; Android 13; V2241A Build/TP1A.220624.014; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/111.0.5563.116 Mobile Safari/537.36 XWEB/1110089 MMWEBSDK/20230805 MMWEBID/4512 MicroMessenger/8.0.42.2460(0x28002A3B) WeChat/arm64 Weixin NetType/WIFI Language/zh_CN ABI/arm64" },
            { "微信内置浏览器（iPhone）", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 MicroMessenger/8.0.48(0x18003029) NetType/WIFI Language/zh_CN" },
            { "手机 QQ 浏览器", "Mozilla/5.0 (Linux; Android 13; V2241A Build/TP1A.220624.014; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/111.0.5563.116 Mobile Safari/537.36 MQQBrowser/13.0 Mobile V1_AND_SQ_8.9.58_4794_YYB_D QQ/8.9.58.11175 NetType/WIFI WebP/0.3.0 StatusBarHeight/80 SimpleUISwitch/0 QQTheme/1000" },
            { "UC 浏览器 13", "Mozilla/5.0 (Linux; U; Android 13; zh-CN; V2241A Build/TP1A.220624.014) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 UCBrowser/13.9.4.1175 Mobile Safari/537.36" },
            { "百度搜索蜘蛛 Baiduspider", "Mozilla/5.0 (compatible; Baiduspider/2.0; +http://www.baidu.com/search/spider.html)" },
            { "Google 搜索蜘蛛", "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)" },
            { "curl 命令行", "curl/8.7.1" },
            { "Python requests", "python-requests/2.32.3" },
            { "TV 电视盒子", "Mozilla/5.0 (Linux; Android 9; MStarAndroidTV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/69.0.3497.128 Safari/537.36" },
            { "Windows 11 · Chrome 131", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36" },
            { "Mac · Chrome 131 (Apple Silicon)", "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7_1) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36" },
            { "iPhone 16 Pro · Safari 18.1", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1" },
            { "华为 Mate 60 · 鸿蒙 4.2", "Mozilla/5.0 (Linux; Android 12; HarmonyOS; ALN-AL00; HMSCore 6.13.0.352) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.5735.196 HuaweiBrowser/15.0.4.312 Mobile Safari/537.36" },
            { "OPPO ColorOS 14", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; PJH110 Build/UKQ1.230924.001) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.127 Mobile Safari/537.36 HeyTapBrowser/40.8.9.0" },
            { "vivo OriginOS 4", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; V2324A Build/UP1A.231005.007) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.127 Mobile Safari/537.36 VivoBrowser/22.4.0.1" },
            { "荣耀 MagicOS 8", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; BVL-AN16 Build/HONORBVL-AN16) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.127 Mobile Safari/537.36 HonorBrowser/14.0.3.352" },
            { "一加 / 真我 · 氧OS", "Mozilla/5.0 (Linux; Android 14; CPH2573 Build/UKQ1.230924.001) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36" },
            { "Edge 安卓版 131", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36 EdgA/131.0.2903.87" },
            { "Firefox 安卓版 132", "Mozilla/5.0 (Android 14; Mobile; rv:132.0) Gecko/132.0 Firefox/132.0" },
            { "三星 Internet 浏览器 25", "Mozilla/5.0 (Linux; Android 14; SM-S911B) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/25.0 Chrome/121.0.0.0 Mobile Safari/537.36" },
            { "百度 App 内网页", "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A.240205.004; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/111.0.5563.116 Mobile Safari/537.36 SearchCraft/3.9.1 (Baidu; P1 14)" },
            { "抖音内置浏览器", "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A.240205.004; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/111.0.5563.116 Mobile Safari/537.36 BytedanceWebview/d8a21c6 aweme_290400 JsSdk/1.0 NetType/WIFI" },
            { "夸克浏览器 7", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; Pixel 8 Build/UQ1A.240205.004) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 Quark/7.0.0.2120 Mobile Safari/537.36" },
            { "Windows 11 · Chrome 133", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36" },
            { "Android 15 · Chrome 133", "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Mobile Safari/537.36" },
            { "iPhone · Safari 18.3", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_3 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Mobile/15E148 Safari/604.1" },
            { "鸿蒙 NEXT · 华为浏览器", "Mozilla/5.0 (Linux; Android 12; HarmonyOS; ALN-AL00; HMSCore 6.14.0.302) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.5735.196 HuaweiBrowser/15.0.5.301 Mobile Safari/537.36" },
            { "搜狗浏览器 14", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; Pixel 8 Build/UQ1A.240205.004) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 SogouMobileBrowser/14.2.0.208 Mobile Safari/537.36" },
            { "360 手机浏览器", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; Pixel 8 Build/UQ1A.240205.004) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 Mobile Safari/537.36 360 Aphone Browser (10.1.5.950)" },
            { "Bing 搜索蜘蛛", "Mozilla/5.0 (compatible; bingbot/2.0; +http://www.bing.com/bingbot.htm)" }
,
            { "Windows 11 · Chrome 122", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36" },
            { "Windows 11 · Chrome 127", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36" },
            { "Windows 11 · Chrome 132", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Safari/537.36" },
            { "Windows 11 · Chrome 136", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36" },
            { "Windows 11 · Chrome 140", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36" },
            { "Mac · Chrome 126", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36" },
            { "Mac · Chrome 128", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36" },
            { "Mac · Chrome 135", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36" },
            { "Mac · Safari 16.6", "Mozilla/5.0 (Macintosh; Intel Mac OS X 13_5_2) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Safari/605.1.15" },
            { "Mac · Safari 18.0", "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_6_1) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15" },
            { "Windows · Firefox 127", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:127.0) Gecko/20100101 Firefox/127.0" },
            { "Windows · Firefox 130", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:130.0) Gecko/20100101 Firefox/130.0" },
            { "Windows · Firefox 132", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:132.0) Gecko/20100101 Firefox/132.0" },
            { "Windows · Firefox 135", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:135.0) Gecko/20100101 Firefox/135.0" },
            { "Linux · Firefox 134", "Mozilla/5.0 (X11; Linux x86_64; rv:134.0) Gecko/20100101 Firefox/134.0" },
            { "Linux · Firefox 128 ESR", "Mozilla/5.0 (X11; Linux x86_64; rv:128.0) Gecko/20100101 Firefox/128.0" },
            { "Windows · Edge 126", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36 Edg/126.0.0.0" },
            { "Windows · Edge 130", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0" },
            { "Windows · Edge 134", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36 Edg/134.0.0.0" },
            { "Opera 112", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36 OPR/112.0.0.0" },
            { "Brave 浏览器 1.68", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36 Brave/1.68" },
            { "Vivaldi 6.9", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 Vivaldi/6.9" },
            { "iPhone · iOS 17.2 Safari", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.2 Mobile/15E148 Safari/604.1" },
            { "iPhone · iOS 17.6 Safari", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.6 Mobile/15E148 Safari/604.1" },
            { "iPhone · iOS 18.0 Safari", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1" },
            { "iPhone · iOS 18.2 Safari", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.2 Mobile/15E148 Safari/604.1" },
            { "iPhone · iOS 18.4 Safari", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.4 Mobile/15E148 Safari/604.1" },
            { "iPhone · Chrome 133", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/133.0.6938.73 Mobile/15E148 Safari/604.1" },
            { "iPhone · Firefox 133", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/133.0 Mobile/15E148 Safari/605.1.15" },
            { "iPhone · 微信 8.0.50", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 MicroMessenger/8.0.50(0x1800322E) NetType/WIFI Language/zh_CN" },
            { "iPhone · 抖音", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 aweme_310500 JsSdk/1.0 NetType/WIFI" },
            { "iPad · iPadOS 16 Safari", "Mozilla/5.0 (iPad; CPU OS 16_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.4 Mobile/15E148 Safari/604.1" },
            { "iPad · iPadOS 17 Safari", "Mozilla/5.0 (iPad; CPU OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1" },
            { "iPad · iPadOS 18 Safari", "Mozilla/5.0 (iPad; CPU OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.4 Mobile/15E148 Safari/604.1" },
            { "iPad Pro · Chrome 130", "Mozilla/5.0 (iPad; CPU OS 17_5 like Mac OS X) AppleWebKit/537.36 (KHTML, like Gecko) CriOS/130.0.6723.90 Mobile/15E148 Safari/604.1" },
            { "Android 12 · Chrome 120", "Mozilla/5.0 (Linux; Android 12; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36" },
            { "Android 13 · Chrome 128", "Mozilla/5.0 (Linux; Android 13; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36" },
            { "Android 14 · Chrome 130", "Mozilla/5.0 (Linux; Android 14; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36" },
            { "Android 14 · Chrome 133", "Mozilla/5.0 (Linux; Android 14; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Mobile Safari/537.36" },
            { "Android 14 · Chrome 136", "Mozilla/5.0 (Linux; Android 14; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/136.0.0.0 Mobile Safari/537.36" },
            { "Android 15 · Chrome 132", "Mozilla/5.0 (Linux; Android 15; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Mobile Safari/537.36" },
            { "Android 15 · Chrome 135", "Mozilla/5.0 (Linux; Android 15; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Mobile Safari/537.36" },
            { "Android 15 · Chrome 138", "Mozilla/5.0 (Linux; Android 15; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Mobile Safari/537.36" },
            { "Android 16 · Chrome 140", "Mozilla/5.0 (Linux; Android 16; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36" },
            { "Android · Firefox 134", "Mozilla/5.0 (Android 14; Mobile; rv:134.0) Gecko/134.0 Firefox/134.0" },
            { "Android · Firefox 128", "Mozilla/5.0 (Android 13; Mobile; rv:128.0) Gecko/128.0 Firefox/128.0" },
            { "Android · Edge 133", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Mobile Safari/537.36 EdgA/133.0.0.0" },
            { "Android · Opera 82", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36 OPR/82.0.0.0" },
            { "Android · Brave 1.70", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Brave/1.70" },
            { "Android 16 · 三星 S24", "Mozilla/5.0 (Linux; Android 16; SM-S921B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36" },
            { "微信 8.0.50（安卓）", "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A.240205.004; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 XWEB/1220099 MMWEBSDK/20241201 MMWEBID/7788 MicroMessenger/8.0.50.2701(0x28003233) WeChat/arm64 Weixin NetType/WIFI Language/zh_CN ABI/arm64" },
            { "微信 8.0.44（安卓）", "Mozilla/5.0 (Linux; Android 13; V2241A Build/TP1A.220624.014; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/116.0.0.0 Mobile Safari/537.36 XWEB/1160065 MMWEBSDK/20240301 MicroMessenger/8.0.44.2500(0x28002C3D) WeChat/arm64 Weixin NetType/WIFI Language/zh_CN ABI/arm64" },
            { "手机 QQ 9.0", "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A.240205.004; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 V1_AND_SQ_9.0.1_6002_YYB_D QQ/9.0.1.16050 NetType/WIFI WebP/0.3.0 Pixel/1080 StatusBarHeight/72 SimpleUISwitch/0 QQTheme/1000" },
            { "手机 QQ 8.9.9", "Mozilla/5.0 (Linux; Android 13; V2241A Build/TP1A.220624.014; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/116.0.0.0 Mobile Safari/537.36 V1_AND_SQ_8.9.95_4900_YYB_D QQ/8.9.95.13515 NetType/WIFI WebP/0.3.0 StatusBarHeight/80 QQTheme/1000" },
            { "抖音 31.5", "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A.240205.004; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 BytedanceWebview/d8a21c6 aweme_315000 JsSdk/1.0 NetType/WIFI" },
            { "抖音极速版", "Mozilla/5.0 (Linux; Android 13; V2241A Build/TP1A.220624.014; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/116.0.0.0 Mobile Safari/537.36 BytedanceWebview/d8a21c6 aweme_lite_900 JsSdk/1.0 NetType/WIFI" },
            { "快手 12.5", "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A.240205.004; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 Kwai/12.5.10 NetType/WIFI" },
            { "小红书 8.6", "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A.240205.004; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 XHS/8.6.0 NetType/WIFI" },
            { "小红书（iPhone）", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 XHS/8.6.0 NetType/WIFI" },
            { "支付宝内网页", "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A.240205.004; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 AliApp(AP/10.5.66) AlipayDefined NetType/WIFI" },
            { "百度 App 20", "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A.240205.004; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 SearchCraft/20.0.0 (Baidu; P1 14)" },
            { "百度浏览器 12", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 T7/12.6.0.10 Mobile Safari/537.36" },
            { "UC 浏览器 16", "Mozilla/5.0 (Linux; U; Android 14; zh-CN; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 UCBrowser/16.2.0.1309 Mobile Safari/537.36" },
            { "夸克浏览器 8", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 Quark/8.0.2.300 Mobile Safari/537.36" },
            { "搜狗浏览器 15", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 SogouMobileBrowser/15.1.0.210 Mobile Safari/537.36" },
            { "360 浏览器 11", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 Mobile Safari/537.36 360 Aphone Browser (11.0.9.1180)" },
            { "华为浏览器 16", "Mozilla/5.0 (Linux; Android 13; HarmonyOS; ALN-AL00; HMSCore 6.15.0.331) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.5735.196 HuaweiBrowser/16.0.1.300 Mobile Safari/537.36" },
            { "华为 P70 · 鸿蒙 5", "Mozilla/5.0 (Linux; Android 12; HarmonyOS; HBN-AL00; HMSCore 6.15.0.361) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.5735.196 HuaweiBrowser/16.0.2.301 Mobile Safari/537.36" },
            { "小米 15 · 澎湃 OS", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; 24129PN74C Build/AQ3A.240829.003) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 XiaoMi/MiuiBrowser/20.1.0" },
            { "OPPO Find X8", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; PJD110 Build/UKQ1.231003.001) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 HeyTapBrowser/45.9.1.1" },
            { "vivo X200", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; V2405A Build/UP1A.231005.007) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 VivoBrowser/24.5.0.1" },
            { "荣耀 Magic 7", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; PTP-AN00 Build/HONORPTP-AN00) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 HonorBrowser/16.0.1.352" },
            { "三星 S24 · Internet 26", "Mozilla/5.0 (Linux; Android 15; SM-S921B) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/26.0 Chrome/122.0.0.0 Mobile Safari/537.36" },
            { "三星 Z Flip 6", "Mozilla/5.0 (Linux; Android 14; SM-F741B) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/25.0 Chrome/121.0.0.0 Mobile Safari/537.36" },
            { "Googlebot 手机", "Mozilla/5.0 (Linux; Android 6.0.1; Nexus 5X Build/MMB29P) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Mobile Safari/537.36 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)" },
            { "百度蜘蛛（移动）", "Mozilla/5.0 (Linux; Android 8.1.0; Baiduspider-mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/80.0 Safari/537.36 (compatible; Baiduspider/2.0; +http://www.baidu.com/search/spider.html)" },
            { "搜狗蜘蛛", "Sogou web spider/4.0(+http://www.sogou.com/docs/help/webmasters.htm#07)" },
            { "YandexBot", "Mozilla/5.0 (compatible; YandexBot/3.0; +http://yandex.com/bots)" },
            { "DuckDuckBot", "DuckDuckBot/1.1; (+http://duckduckgo.com/duckduckbot.html)" },
            { "Applebot", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_5) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/13.1.1 Safari/605.1.15 (Applebot/0.1; +http://www.apple.com/go/applebot)" },
            { "GPTBot（OpenAI）", "Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko); compatible; GPTBot/1.2; +https://openai.com/gptbot" },
            { "ClaudeBot", "Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko); compatible; ClaudeBot/1.0; +claudebot@anthropic.com" },
            { "PerplexityBot", "Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko); compatible; PerplexityBot/1.0; +https://perplexity.ai/perplexitybot" },
            { "Bytespider（头条）", "Mozilla/5.0 (Linux; Android 5.0) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36 (compatible; Bytespider; spider-feedback@bytedance.com)" },
            { "curl 7.88", "curl/7.88.1" },
            { "Wget 1.21", "Wget/1.21.4" },
            { "Go-http-client", "Go-http-client/2.0" },
            { "Node axios", "axios/1.7.7" },
            { "okhttp 4.12", "okhttp/4.12.0" },
            { "PostmanRuntime", "PostmanRuntime/7.39.0" },
            { "Java HttpClient", "Java/17.0.11 HttpClient" },
            { "电视盒子 · Android TV 12", "Mozilla/5.0 (Linux; Android 12; MStarAndroidTV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36" },
            { "智能电视 · 海信", "Mozilla/5.0 (Linux; Android 9; HISENSE-TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/76.0.3809.111 Safari/537.36" },
            { "车机 · 比亚迪 DiLink", "Mozilla/5.0 (Linux; Android 10; BYD-AUTO) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/88.0.4324.93 Safari/537.36" },
            { "Nintendo Switch", "Mozilla/5.0 (Nintendo Switch; WifiWebAuthApplet) AppleWebKit/609.4 (KHTML, like Gecko) NF/6.0.2.21.3 NintendoBrowser/5.1.0.22433" },
            { "PlayStation 5", "Mozilla/5.0 (PlayStation; PlayStation 5/2.26) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.0 Safari/605.1.15" },
            { "Kindle 浏览器", "Mozilla/5.0 (Linux; U; Android 9; en-us; KFKAWI Build/PS7328.3098N) AppleWebKit/533.1 (KHTML, like Gecko) Silk/120.4.1 like Chrome/120.0.6099.230 Safari/537.36" },
            { "智能音箱 · 小度", "Mozilla/5.0 (Linux; Android 8.1; Xiaodu) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/70.0.3538.110 Safari/537.36" },
            /* ---- 4.14.83 扩充：国产浏览器 / 手机厂商 / 常用 App / 桌面系统 ---- */
            { "UC 浏览器 17（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-CN; PJD110) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 UCBrowser/17.0.1.1310 Mobile Safari/537.36" },
            { "夸克浏览器 9（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; 24129PN74C) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Quark/9.0.1.320 Mobile Safari/537.36" },
            { "百度浏览器 21（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; PJD110) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 T7/21.2.0.10 Mobile Safari/537.36" },
            { "QQ 浏览器 15（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; V2405A) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 MQQBrowser/15.1 Mobile Safari/537.36" },
            { "搜狗浏览器 16（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; PTP-AN00) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 SogouMobileBrowser/16.0.0.210 Mobile Safari/537.36" },
            { "360 浏览器 12（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; SM-S921B) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 360 Aphone Browser (12.0.1.1200)" },
            { "2345 浏览器 10", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 Mobile Safari/537.36 2345Browser/10.2.0" },
            { "猎豹浏览器 6.5", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 Mobile Safari/537.36 LieBaoFast/6.5.1" },
            { "傲游浏览器 7", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 Mobile Safari/537.36 MxBrowser/7.2.1" },
            { "世界之窗 6", "Mozilla/5.0 (Linux; U; Android 14; zh-cn; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.58 Mobile Safari/537.36 TheWorld/6.2.1" },
            { "Alook 浏览器 9", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Alook/9.2" },
            { "Via 浏览器 5", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Via/5.1" },
            { "X 浏览器 5", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 XBrowser/5.0" },
            { "Firefox Focus 133", "Mozilla/5.0 (Android 15; Mobile; rv:133.0) Gecko/133.0 Firefox/133.0 Focus/133.0" },
            { "DuckDuckGo 5.2", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 DuckDuckGo/5.2.1" },
            { "Yandex 浏览器 24", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 YaBrowser/24.10.0" },
            { "Opera GX 安卓", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 OPR/88.0.0.0" },
            { "一加 13 · ColorOS 15", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; PJD110 Build/UKQ1.231003.001) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 HeyTapBrowser/45.10.0.1" },
            { "真我 GT7 · realme UI 6", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; RMX5010 Build/UKQ1.231003.001) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 HeyTapBrowser/45.10.0.1" },
            { "iQOO 13 · OriginOS 5", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; V2405A Build/UP1A.231005.007) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 VivoBrowser/25.0.0.1" },
            { "魅族 22 · Flyme 11", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; M2481 Build/UKQ1.231003.001) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 MZBrowser/11.0" },
            { "努比亚 Z70 · MyOS 15", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; NX733J Build/UKQ1.231003.001) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 NubiaBrowser/15.0" },
            { "红魔 10 · RedMagic OS", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; NX769J Build/UKQ1.231003.001) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 RedMagic/10.0" },
            { "索尼 Xperia 1 VI", "Mozilla/5.0 (Linux; Android 14; XQ-CT72) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36" },
            { "华硕 ROG Phone 8", "Mozilla/5.0 (Linux; Android 14; ASUS_AI2401_A) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36" },
            { "摩托罗拉 Edge 50", "Mozilla/5.0 (Linux; Android 14; moto xt2403-1) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36" },
            { "中兴 Axon 60", "Mozilla/5.0 (Linux; Android 14; ZTE A2024) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36" },
            { "联想拯救者 Y700", "Mozilla/5.0 (Linux; Android 14; TB320FC) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36" },
            { "HarmonyOS NEXT · 原生浏览器", "Mozilla/5.0 (Phone; OpenHarmony 5.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.0.0 Safari/537.36 ArkWeb/4.1.0" },
            { "iPhone · 夸克 9", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 Quark/9.0.1.320" },
            { "iPhone · UC 17", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 UCBrowser/17.0.1.1310" },
            { "iPhone · QQ 浏览器 15", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 MQQBrowser/15.1" },
            { "iPhone · 百度 21", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 baidubrowser/21.2.0" },
            { "iPhone · Chrome 140", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/140.0.0.0 Mobile/15E148 Safari/604.1" },
            { "iPhone · Edge 140", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 EdgiOS/140.0 Mobile/15E148 Safari/604.1" },
            { "iPhone · 抖音 32", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 aweme_320000 JsSdk/1.0 NetType/WIFI" },
            { "iPhone · 小红书 9", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 XHS/9.0.0 NetType/WIFI" },
            { "iPhone · 支付宝 10.6", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 AliApp(AP/10.6.0) AlipayDefined NetType/WIFI" },
            { "Telegram 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Telegram/11.2" },
            { "LINE 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Line/14.20.0" },
            { "Facebook 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 [FB_IAB/FB4A;FBAV/470.0.0.0]" },
            { "Instagram 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Instagram 350.0.0" },
            { "X（Twitter）内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 TwitterAndroid/11.0" },
            { "Snapchat 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Snapchat/13.0" },
            { "Pinterest 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Pinterest/13.0" },
            { "Reddit 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Reddit/2025.10" },
            { "LinkedIn 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 LinkedInApp/4.1" },
            { "YouTube 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 YouTube/19.40" },
            { "Spotify 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Spotify/9.0" },
            { "Netflix 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Netflix/8.0" },
            { "Amazon 内嵌", "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 AmazonApp/30.0" },
            { "macOS · Safari 18", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.4 Safari/605.1.15" },
            { "Windows 11 · Edge 135", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36 Edg/135.0.0.0" },
            { "Windows 10 · Chrome 139", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/139.0.0.0 Safari/537.36" },
            { "Linux · Firefox 135", "Mozilla/5.0 (X11; Linux x86_64; rv:135.0) Gecko/20100101 Firefox/135.0" },
            { "ChromeOS · Chrome 130", "Mozilla/5.0 (X11; CrOS x86_64 14541.0.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36" },
            /* ---- 4.14.84 再扩充：补齐主流系统浏览器 / 厂商浏览器 / 常用 App ---- */
            { "Android · Chrome 140", "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36" },
            { "Android · Edge 141", "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Mobile Safari/537.36 EdgA/141.0.3320.96" },
            { "Android · Firefox 136", "Mozilla/5.0 (Android 15; Mobile; rv:136.0) Gecko/136.0 Firefox/136.0" },
            { "Android · 三星 Internet 27", "Mozilla/5.0 (Linux; Android 15; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/27.0 Chrome/130.0.0.0 Mobile Safari/537.36" },
            { "Android · Brave 1.76", "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Brave/1.76" },
            { "Android · Vivaldi 7.1", "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 Vivaldi/7.1" },
            { "Android · Opera 91", "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36 OPR/91.0.0.0" },
            { "华为浏览器 16（安卓）", "Mozilla/5.0 (Linux; Android 15; ALN-AL00; HMSCore 6.15.0.302) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.5735.196 HuaweiBrowser/16.0.1.300 Mobile Safari/537.36" },
            { "小米浏览器 19", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; 24129PN74C Build/AQ3A.240812.002) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.4896.127 Mobile Safari/537.36 XiaoMi/MiuiBrowser/19.1.240812" },
            { "OPPO 浏览器 46（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; PJH110 Build/UKQ1.231003.001) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 HeyTapBrowser/46.1.0.1" },
            { "vivo 浏览器 26（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; V2405A Build/UP1A.231005.007) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 VivoBrowser/26.0.0.1" },
            { "荣耀浏览器 15（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; BVL-AN20 Build/HONORBVL-AN20) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 HonorBrowser/15.0.1.352" },
            { "百度极速版 21（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; PJD110) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 T7/21.3.0.10 Mobile Safari/537.36" },
            { "UC 浏览器 18（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-CN; PJD110) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 UCBrowser/18.0.1.1310 Mobile Safari/537.36" },
            { "夸克浏览器 10（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; 24129PN74C) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Quark/10.0.1.320 Mobile Safari/537.36" },
            { "QQ 浏览器 16（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; V2405A) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 MQQBrowser/16.1 Mobile Safari/537.36" },
            { "搜狗浏览器 17（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; PTP-AN00) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 SogouMobileBrowser/17.0.0.210 Mobile Safari/537.36" },
            { "360 浏览器 13（安卓）", "Mozilla/5.0 (Linux; U; Android 15; zh-cn; SM-S921B) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 360 Aphone Browser (13.0.1.1200)" },
            { "微信 8.0.55（安卓）", "Mozilla/5.0 (Linux; Android 15; PJD110 Build/UKQ1.231003.001; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 XWEB/1220089 MMWEBSDK/20241205 MMWEBID/4512 MicroMessenger/8.0.55.2680(0x2800373B) WeChat/arm64 Weixin NetType/WIFI Language/zh_CN ABI/arm64" },
            { "QQ 9.1.5（安卓）", "Mozilla/5.0 (Linux; Android 15; PJD110 Build/UKQ1.231003.001; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 V1_AND_SQ_9.1.5_5124_YYB_D QQ/9.1.5.25175 NetType/WIFI WebP/0.3.0" },
            { "抖音 33（安卓）", "Mozilla/5.0 (Linux; Android 15; PJD110 Build/UKQ1.231003.001; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 BytedanceWebview/d8a21c6 aweme_330000 JsSdk/1.0 NetType/WIFI" },
            { "快手 13（安卓）", "Mozilla/5.0 (Linux; Android 15; PJD110 Build/UKQ1.231003.001; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 kwai-android/13.0.0.0" },
            { "小红书 9.1（安卓）", "Mozilla/5.0 (Linux; Android 15; PJD110 Build/UKQ1.231003.001; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 XHS/9.1.0 NetType/WIFI" },
            { "支付宝 10.7（安卓）", "Mozilla/5.0 (Linux; Android 15; PJD110 Build/UKQ1.231003.001; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.120 Mobile Safari/537.36 AliApp(AP/10.7.0) AlipayDefined NetType/WIFI" },
    };

    private String uaModeName() {
        int m = getSharedPreferences("ab_ui", 0).getInt("ua", 0);
        if (m > 3 && m < UA_PRESETS.length) return UA_PRESETS[m][0];
        if (m > 3) return "手机（默认）";
        if (m == 3) {
            String cu = getSharedPreferences("ab_ui", 0).getString("ua_custom", "");
            return cu.length() > 0 ? "自定义" : "自定义（未填）";
        }
        return m == 1 ? "电脑版（Chrome）" : m == 2 ? "iPhone Safari" : "手机（Chrome）";
    }

    /** 切换标识后立即按新身份重载当前页：带上 no-cache 头，避免读到旧 UA 时期的缓存页面 */
    /** m./wap./mobile./h5. 这类子站是给手机做的，切电脑版时要换回 www. 主站，否则桌面 UA 下页面会散架 */
    private String desktopizeUrl(String u) {
        try {
            android.net.Uri uri = android.net.Uri.parse(u);
            String host = uri.getHost();
            if (host == null) return u;
            String h = host.toLowerCase();
            if (h.startsWith("m.") || h.startsWith("wap.") || h.startsWith("mobile.") || h.startsWith("h5.")) {
                String rest = h.substring(h.indexOf('.'));   // ".kuwo.cn"
                String scheme = uri.getScheme() == null ? "https" : uri.getScheme();
                return scheme + "://www" + rest + "/";       // 手机子站的深层路径在电脑版一般不存在，回主站首页
            }
        } catch (Throwable ignored) { }
        return u;
    }

    /** 反过来：手机版要把 www. 主站换成 m. 子站，否则有些站点（酷我就是）就算手机 UA 也只给电脑页面 */
    private String mobileizeUrl(String u) {
        try {
            android.net.Uri uri = android.net.Uri.parse(u);
            String host = uri.getHost();
            if (host == null) return u;
            String h = host.toLowerCase();
            if (h.startsWith("www.")) {
                String scheme = uri.getScheme() == null ? "https" : uri.getScheme();
                return scheme + "://m" + h.substring(3) + "/";
            }
        } catch (Throwable ignored) { }
        return u;
    }

    private void reloadAsUa() {
        String u = web.getUrl();
        if (u == null || u.length() == 0 || u.startsWith("about:")) return;
        int mode = getSharedPreferences("ab_ui", 0).getInt("ua", 0);
        if (mode == 1) {
            u = desktopizeUrl(u);
        } else if (mode != 3) {
            String mu = mobileizeUrl(u);
            u = mu;
        }
        applyUa(web.getSettings());
        try {
            java.util.HashMap<String, String> h = new java.util.HashMap<String, String>();
            h.put("Cache-Control", "no-cache, no-store, must-revalidate");
            h.put("Pragma", "no-cache");
            web.loadUrl(u, h);
        } catch (Throwable t) {
            try { web.reload(); } catch (Throwable ignored) { }
        }
        logMsg("浏览器标识 → " + uaModeName() + "，重载 " + u, true);
    }

    private boolean reopenPageCard;
    private Dialog pageCardDlg;

    private void setUaMode(int m, boolean reopen) {
        reopenPageCard = reopen;
        if (reopen && pageCardDlg != null) { try { pageCardDlg.dismiss(); } catch (Throwable ignored) { } }
        getSharedPreferences("ab_ui", 0).edit().putInt("ua", m).apply();
        reloadAsUa();
        Toast.makeText(this, "已切换为" + uaModeName() + "，正在重载", Toast.LENGTH_SHORT).show();
    }

    private String blockedShownFor = "";

    private void loadBlockedPage(final String bad) {
        if (bad == null || bad.equals(blockedShownFor)) return;
        blockedShownFor = bad;
        /* 统一走同一个本地提示页，不再额外弹对话框打断用户 */
        String q = "file:///android_asset/home/blocked.html?u=" + android.net.Uri.encode(bad);
        try { web.loadUrl(q); } catch (Throwable ignored) { }
    }

    /* ---- 找可用地址：工具方法 ---- */

    private void pushLive(final String q, final String searchUrl, final java.util.List<String[]> items) {
        pushLive(q, searchUrl, items, "");
    }

    private void pushLive(final String q, final String searchUrl, final java.util.List<String[]> items, final String note) {
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("q", q == null ? "" : q);
            o.put("note", note == null ? "" : note);
            o.put("search", searchUrl == null ? "" : searchUrl);
            org.json.JSONArray arr = new org.json.JSONArray();
            for (int i = 0; i < items.size(); i++) {
                org.json.JSONArray it = new org.json.JSONArray();
                it.put(items.get(i)[0]);
                it.put(items.get(i)[1] == null ? "" : items.get(i)[1]);
                arr.put(it);
            }
            o.put("items", arr);
            final String js = o.toString();
            ui.post(new Runnable() {
                public void run() {
                    try { web.evaluateJavascript("window.__AB_LIVE&&window.__AB_LIVE(" + js + ");", null); } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
    }

    /** 搜索词：优先用刚才点的按钮名（精武堂/仙途…），没有就用二级域名当品牌词 */
    private String liveSearchQuery(String host, String failUrl, String kw) {
        String k = kw == null ? "" : kw.trim();
        if (k.length() >= 2 && k.length() <= 20) return k + " 登录 入口";
        String core = liveCore(host, kw);
        if (core.length() < 2) return "打不开的网站 找新地址";
        return core + " 登录 入口";
    }

    /** 品牌核心词：homeapi.i8wan.com → i8wan；jwt.52youxi.net → 52youxi */
    private String liveCore(String host, String kw) {
        String k = kw == null ? "" : kw.trim();
        if (k.length() >= 2 && k.length() <= 20) return k;
        String h = host == null ? "" : host.trim().toLowerCase();
        if (h.startsWith("www.")) h = h.substring(4);
        int d2 = h.lastIndexOf('.');
        if (d2 > 0) {
            int d1 = h.lastIndexOf('.', d2 - 1);
            String mid = (d1 >= 0) ? h.substring(d1 + 1, d2) : h.substring(0, d2);
            String[] generic = {"www", "m", "api", "cdn", "static", "homeapi", "app", "img"};
            boolean bad = mid.length() < 2;
            for (int i = 0; i < generic.length; i++) if (generic[i].equals(mid)) bad = true;
            if (!bad) return mid;
        }
        return h;
    }

    private String stripTags(String x) {
        if (x == null) return "";
        String r = x.replaceAll("<[^>]*>", " ");
        r = r.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<")
             .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'");
        return r.replaceAll("\\s+", " ").trim();
    }

    /** 首页里现成的链接：同一个死掉的域跳过，小说/音乐/社交这类内容站也跳过，只留可能相关的 */



    /** 抓搜索引擎结果页（HTML），抽出外链 + 标题 */

    /** 必应 RSS：返回的是干净 XML，<item><title><link> 直接就是结果标题和真网址 */

    /** 真连一下并顺手读回页面标题：能连上、标题又和关键词对得上，才算"这个站的可用地址" */
    private String[] probeGet(String u) {
        java.net.HttpURLConnection c = null;
        try {
            java.net.URL url = new java.net.URL(u);
            c = (java.net.HttpURLConnection) url.openConnection();
            c.setConnectTimeout(2800);
            c.setReadTimeout(2800);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
            c.setRequestProperty("Accept-Encoding", "identity");
            int rc = c.getResponseCode();
            if (rc < 200 || rc >= 400) return null;
            String fin = c.getURL() == null ? u : c.getURL().toString();
            if (!fin.startsWith("http")) return null;
            String title = "";
            try {
                java.io.InputStream in = c.getInputStream();
                java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0 && bos.size() < 60000) bos.write(buf, 0, n);
                in.close();
                String body = new String(bos.toByteArray(), "UTF-8");
                java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                        "<title[^>]*>(.{0,150}?)</title>",
                        java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL).matcher(body);
                if (m.find()) title = stripTags(m.group(1)).replace('　', ' ').trim();
            } catch (Throwable ignored) { }
            return new String[]{fin, title};
        } catch (Throwable ignored) {
        } finally { try { if (c != null) c.disconnect(); } catch (Throwable ignored) { } }
        return null;
    }

    /** 域名解析查询（阿里公共 DoH），返回原始 JSON；查不到返回 null */
    private org.json.JSONObject dnsRaw(String name, String type) {
        java.io.InputStream in = null;
        try {
            String u = "https://dns.alidns.com/resolve?name=" + android.net.Uri.encode(name) + "&type=" + type;
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
            c.setConnectTimeout(3200);
            c.setReadTimeout(3200);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) Chrome/131.0");
            if (c.getResponseCode() != 200) return null;
            in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0 && bo.size() < 65536) bo.write(buf, 0, n);
            return new org.json.JSONObject(bo.toString("UTF-8"));
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
        }
    }

    /** 取第一条指定类型的解析结果，没有返回空串 */
    private String dnsFirst(org.json.JSONObject o, int type, String host) {
        if (o == null) return "";
        try {
            org.json.JSONArray ans = o.optJSONArray("Answer");
            if (ans == null) return "";
            for (int i = 0; i < ans.length(); i++) {
                org.json.JSONObject a = ans.optJSONObject(i);
                if (a == null) continue;
                if (a.optInt("type", -1) != type) continue;
                String d = a.optString("data", "");
                if (d.length() > 0) return d.replace("\"", "");
            }
        } catch (Throwable ignored) { }
        return "";
    }

    /** 域名体检：先看这个域名到底还活着没有，活着就直接拿它的地址，死了就说清死因 */
    private String dnsVerdict(String host, java.util.List<String[]> items) {
        String h = host == null ? "" : host.trim().toLowerCase();
        if (h.length() == 0) return "";
        org.json.JSONObject a = dnsRaw(h, "A");
        int st = a == null ? -1 : a.optInt("Status", -1);
        String ip = dnsFirst(a, 1, h);
        String cname = dnsFirst(dnsRaw(h, "CNAME"), 5, h);

        if (a == null) return "域名解析没查通（查询接口没响应），可以点「改用 https 打开」再试一次。";

        /* Status 0 但没有 A 记录：域名还在、解析记录却空了（NODATA），浏览器同样会报 ERR_NAME_NOT_RESOLVED */
        if (st == 0 && ip.length() == 0) {
            String ip6 = dnsFirst(dnsRaw(h, "AAAA"), 28, h);
            if (ip6.length() > 0) {
                String[] g6 = probeGet("https://" + h + "/");
                if (g6 == null) g6 = probeGet("http://" + h + "/");
                if (g6 != null) {
                    items.add(new String[]{g6[0], (g6[1] == null || g6[1].length() == 0) ? h + "（站点首页）" : g6[1]});
                    return "这个域名只有 IPv6 解析（" + ip6 + "），上面这条就是它的首页。";
                }
                return "这个域名只有 IPv6 解析（" + ip6 + "），但网页请求没通，可能站点已关停。";
            }
            String ns = "";
            try {
                org.json.JSONArray au = a.optJSONArray("Authority");
                if (au != null && au.length() > 0) {
                    String d = au.optJSONObject(0).optString("data", "");
                    int sp = d.indexOf(' ');
                    ns = sp > 0 ? d.substring(0, sp) : d;
                }
            } catch (Throwable ignored) { }
            String tail = ns.length() > 0
                    ? "解析服务商还在（" + ns + "），说明域名没丢，是记录被清空了：多半是解析被删，或者域名到期进了赎回期。"
                    : "多半是解析记录被删掉了，或者域名到期进了赎回期。";
            return "这个域名还在注册，但一条解析记录都没有（DNS 返回空结果，叫 NODATA，不是报错），浏览器也就拿不到 IP，才报 ERR_NAME_NOT_RESOLVED。" + tail;
        }

        if (st == 0 && ip.length() > 0) {
            String[] g1 = probeGet("http://" + h + "/");
            if (g1 == null) g1 = probeGet("https://" + h + "/");
            if (g1 != null) {
                items.add(new String[]{g1[0], (g1[1] == null || g1[1].length() == 0) ? h + "（站点首页）" : g1[1]});
                return "域名解析正常，指向 " + ip + "，站本身还活着，只是刚才那条链接的路径没了，上面这个就是它的首页。";
            }
            return "域名解析正常，指向 " + ip + "，但服务器不响应网页请求，可能是站点已关停或暂时故障。";
        }

        if (cname.length() > 0) {
            String[] g2 = probeGet("http://" + cname + "/");
            if (g2 == null) g2 = probeGet("https://" + cname + "/");
            if (g2 != null) {
                items.add(new String[]{g2[0], (g2[1] == null || g2[1].length() == 0) ? cname : g2[1]});
                return "这个域名已经改指向 " + cname + "，新地址就是下面这条。";
            }
            return "这个域名改指向 " + cname + "，但那边也打不开。";
        }

        if (st == 3) {
            String parent = h;
            int d1 = h.lastIndexOf('.');
            if (d1 > 0) {
                int d0 = h.lastIndexOf('.', d1 - 1);
                parent = d0 >= 0 ? h.substring(d0 + 1) : h;
            }
            String pip = dnsFirst(dnsRaw(parent, "A"), 1, parent);
            if (pip.length() > 0) {
                String[] gp = probeGet("http://" + parent + "/");
                if (gp == null) gp = probeGet("https://" + parent + "/");
                if (gp != null && gp[0] != null) {
                    items.add(new String[]{gp[0], (gp[1] == null || gp[1].length() == 0) ? parent + "（主站首页）" : gp[1]});
                    return "主站 " + parent + " 还活着（解析到 " + pip + "），是这个子域 " + h + " 被拆掉了，主站的首页就是上面这条。";
                }
                return "主站 " + parent + " 还活着（解析到 " + pip + "），是这个子域 " + h + " 被拆掉了，可以直接把网址换成 http://" + parent + "/ 试试。";
            }
            return "这个域名已经注销了：DNS 查不到任何解析记录（NXDOMAIN），不是网络问题，也没有别的地址能自动顶替它。";
        }
        return "域名解析状态异常（" + st + "），暂时没法判断这个站还在不在。";
    }

    /** 这条结果跟关键词到底沾不沾边：完整词不中就用首词，再退一步用前两个字 */

    /** 并发探活；标题或域名跟关键词对得上的排前面 */

    /** 主文档级别的加载失败：只在确认整页本身打不开时才切换到本地提示页 */
    private long lastErrPageAt = 0;

    private void handleMainError(int code, String desc, String failingUrl) {
        try { dg("MAINERR " + code + " " + desc); } catch (Throwable ignored) { }
        if (failingUrl == null) failingUrl = "";
        lastErrCode = code;
        lastErrDesc = desc;
        lastErrAt = System.currentTimeMillis();
        /* 主框架失败一律立刻给出本地中文提示页，不再做任何“自动换协议/回退”的中间尝试，
           否则错误会被吞掉、屏幕上留下 WebView 那张英文原生错误页。 */
        lastErrUrl = failingUrl;
        // 脚本执行中页面加载失败：绝不能把 WebView 换成「加载失败」本地提示页，
        // 否则脚本后续步骤全跑在提示页上；这里只记一条，交给下一步继续
        if (running) {
            RunCtx c = activeCtx != null ? activeCtx : currentRunCtx();
            // 原版「网页载入失败重试次数」：同地址失败后自动重载，不把错误页塞给脚本
            if (c != null && c.retryLeft > 0 && failingUrl.startsWith("http")) {
                c.retryLeft--;
                c.waitingPage = true;
                waitingPage = true;
                stepPending = false;
                logMsg("（提示）页面加载失败 " + code + "，自动重试（剩 " + c.retryLeft + " 次）：" + failingUrl);
                try { web.reload(); } catch (Throwable ignored) { }
                return;
            }
            // 原版「载入网页失败自动暂停」默认开启：不再空跑后续步骤
            if (loadFailPause && c != null) {
                paused = true;
                c.paused = true;
                waitingPage = false;
                c.waitingPage = false;
                stepPending = false;
                c.stepPending = false;
                logMsg("（提示）页面加载失败 " + code + (desc != null && desc.length() > 0 ? "（" + desc + "）" : "")
                        + "，脚本已暂停。处理后点「继续」接着跑。");
                try { applyRunUI(); } catch (Throwable ignored) { }
                return;
            }
            logMsg("（提示）页面加载失败 " + code + (desc != null && desc.length() > 0 ? "（" + desc + "）" : "") + "，脚本继续下一步");
            if (waitingPage) {
                waitingPage = false;
                stepPending = false;
                ui.postDelayed(new Runnable() {
                    public void run() { if (running) advance(); }
                }, 400);
            }
            return;
        }
        // 原版「展示载入不完全页面」：失败也保留当前半截页面，不跳本地错误页
        if (showIncomplete && failingUrl.startsWith("http")) {
            logMsg("加载失败 " + code + " " + desc + "（已保留当前页面）", false);
            return;
        }
        if (failingUrl.startsWith("http")) {
            String now = null;
            try { now = web.getUrl(); } catch (Throwable ignored) { }
            /* 只认「已经停在提示页本身」，不能再拿「当前停在首页」当借口：
               真机 DNS 失败是毫秒级的，getUrl() 还没来得及从 file:// 首页切过去，
               老判断会把这次失败整个吞掉，屏幕上就留下 WebView 那张英文原生错误页。 */
            if (now != null && (now.indexOf("/home/err.html") >= 0 || now.indexOf("/home/blocked.html") >= 0)) {
                /* 停在提示页时还要看它显示的是不是这次失败的地址：
                   在错误页里点「改用 https 打开」会从 err.html 出发，失败回调时 getUrl 仍是 err.html，
                   以前这里直接 return，屏幕上就留了 WebView 那张原生英文页。 */
                String shown = "";
                try {
                    int q = now.indexOf('?');
                    if (q > 0) {
                        String qs = now.substring(q + 1);
                        if (qs.indexOf('&') >= 0) qs = qs + "&";
                        int i0 = qs.indexOf("u=");
                        if (i0 >= 0) {
                            int i1 = qs.indexOf('&', i0);
                            shown = android.net.Uri.decode(i1 > i0 ? qs.substring(i0 + 2, i1) : qs.substring(i0 + 2));
                        }
                    }
                } catch (Throwable ignored) { }
                /* 刚切到提示页 0.9 秒内的重复失败直接忽略（getUrl 还没来得及更新）；
                   过了这个窗口还报同样的失败，说明是用户退回或重新点了那个坏地址，必须重建错误页。 */
                if (System.currentTimeMillis() - lastErrPageAt < 900) return;
            }
            logMsg("加载失败 " + code + " " + desc, false);
            loadErrorPage(failingUrl, desc, code);
            /* 保险丝：1.2 秒后若还停在那个失败地址（说明没切到提示页），再抢一次 */
            final String fu3 = failingUrl;
            ui.postDelayed(new Runnable() {
                public void run() {
                    try {
                        String n2 = web.getUrl();
                        if (n2 == null) return;
                        if (n2.indexOf("u=") >= 0 && (n2.indexOf("/home/err.html") >= 0 || n2.indexOf("/home/blocked.html") >= 0)) {
                            String shown2 = "";
                            try {
                                int q2 = n2.indexOf('?');
                                String qs2 = q2 > 0 ? n2.substring(q2 + 1) : "";
                                int i0 = qs2.indexOf("u=");
                                if (i0 >= 0) {
                                    int i1 = qs2.indexOf('&', i0);
                                    shown2 = android.net.Uri.decode(i1 > i0 ? qs2.substring(i0 + 2, i1) : qs2.substring(i0 + 2));
                                }
                            } catch (Throwable ignored) { }
                            if (shown2.equalsIgnoreCase(fu3)) return;
                        } else if (n2.indexOf("/home/err.html") >= 0 || n2.indexOf("/home/blocked.html") >= 0) {
                            return;
                        }
                        if (n2.startsWith("http") && !n2.equalsIgnoreCase(fu3) && n2.indexOf("/home/") < 0) {
                            // 这 1.2 秒里用户已经自己导航到别的正常页面，别再把他抢回失败页
                            return;
                        }
                        if (n2.startsWith("http") || n2.startsWith("chrome-error") || "about:blank".equals(n2)) {
                            logMsg("错误页复查：仍在原生错误页，强制替换", false);
                            loadErrorPage(fu3, lastErrDesc, lastErrCode);
                        }
                    } catch (Throwable ignored) { }
                }
            }, 1200);
        }
        if (running && waitingPage) ui.postDelayed(loadContinue, 800);
    }

    private int lastErrCode = -1;
    private String lastErrDesc = "";
    private long lastErrAt = 0;
    private String lastErrUrl = "";
    private String lastClickLabel = "";
    private long lastClickLabelAt = 0;

    private void loadErrorPage(String bad, String desc) { loadErrorPage(bad, desc, -1); }

    private void loadErrorPage(String bad, String desc, int code) {
        lastErrPageAt = System.currentTimeMillis();
        String kw = "";
        try {
            /* 只认最近 30 秒内点过的按钮名，避免很久以前点过的词被带到别的错误页上 */
            if (lastClickLabel != null && lastClickLabel.length() > 0
                    && System.currentTimeMillis() - lastClickLabelAt < 30000) kw = lastClickLabel;
        } catch (Throwable ignored) { }
        String q = "file:///android_asset/home/err.html?u=" + android.net.Uri.encode(bad)
                + "&d=" + android.net.Uri.encode(desc == null ? "" : desc)
                + "&c=" + code
                + "&k=" + android.net.Uri.encode(kw);
        try { web.loadUrl(q); } catch (Throwable ignored) { }
    }

    private long tipAt = 0;
    private void tipOnce(String m) {
        long now = System.currentTimeMillis();
        if (now - tipAt < 1500) return;
        tipAt = now;
        try { Toast.makeText(MainActivity.this, m, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
    }
    private boolean startView(String u) {
        try {
            Intent it = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u));
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(it);
            return true;
        } catch (Throwable t) { return false; }
    }

    /**
     * 链接分派总入口。
     * 铁律：http/https 原样交给 WebView；任何非网页 scheme 都由本方法吃掉并 return true，
     * 绝不 return false 给 WebView —— 否则 WebView 去加载不认识协议，整页立刻变成“网页无法打开”。
     */
    private boolean handleScheme(String u) {
        if (u == null || u.length() == 0) return false;
        String lc = u.toLowerCase();

        /* 1) 普通网页：原样加载，不剥壳、不改写地址
              旧逻辑对带 url=/u=/src= 参数的链接做“抠内层跳转”，会把正常网页跳到别处或反复跳，
              表现就是用户说的“网页全都打不开” */
        if (lc.startsWith("http://") || lc.startsWith("https://")) {
            return false;
        }

        /* 2) WebView 自己就会处理的，不插手 */
        if (lc.startsWith("about:") || lc.startsWith("javascript:") || lc.startsWith("file:")
                || lc.startsWith("data:") || lc.startsWith("blob:") || lc.startsWith("content:")) {
            return false;
        }

        /* 3) 本 App 自有协议 */
        if (lc.startsWith("absys:")) {
            String raw = u.substring(6);
            try { raw = android.net.Uri.decode(raw); } catch (Throwable ignored) { }
            if (!startView(raw)) tipOnce("没有可用的系统浏览器");
            return true;
        }
        if (lc.startsWith("abretry:")) {
            try { web.loadUrl(android.net.Uri.decode(u.substring(8))); } catch (Throwable ignored) { }
            return true;
        }
        if (lc.startsWith("abhome:")) {
            try { web.loadUrl(HOME); } catch (Throwable ignored) { }
            return true;
        }

        /* 4) 电话 / 短信 / 邮件：交给系统。旧逻辑把它放给 WebView，直接导致错误页 */
        if (lc.startsWith("tel:") || lc.startsWith("mailto:")
                || lc.startsWith("sms:") || lc.startsWith("smsto:")) {
            if (!startView(u)) tipOnce("本机没有对应的拨号/短信/邮件应用");
            return true;
        }

        /* 4.5) market:// 应用市场链接：WebView 自己不认，静默丢弃会让用户点了没反应。
              这里给一张贴地址栏的小卡片，让用户自己决定「去应用市场/复制链接」 */
        if (lc.startsWith("market://") || lc.startsWith("appmarket://")) {
            final String mik = u;
            String[] items = { "去应用市场打开", "复制这个链接", "忽略" };
            popListBelow(urlBar, "应用市场链接", items, -1, new PickCb() {
                public void pick(int w) {
                    if (w == 0) {
                        if (!startView(mik)) {
                            Toast.makeText(MainActivity.this, "本机没有能打开应用市场的应用", Toast.LENGTH_SHORT).show();
                        }
                    } else if (w == 1) {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("market", mik));
                        Toast.makeText(MainActivity.this, "已复制应用市场链接", Toast.LENGTH_SHORT).show();
                    }
                }
            });
            logMsg("（提示）这是应用市场链接，已询问是否跳转：" + mik);
            return true;
        }

        /* 5) intent:// 语法：优先唤起目标客户端，唤不起就用站点给的兜底网址 */
        if (lc.startsWith("intent:")) {
            Intent base = null;
            try { base = Intent.parseUri(u, Intent.URI_INTENT_SCHEME); } catch (Exception ignored) { }
            if (base != null) {
                String[] pkgs = { "com.tencent.mobileqq", "com.tencent.mm", "com.eg.android.AlipayGphone" };
                String hint = base.getPackage();
                for (String p : pkgs) {
                    if (hint != null && hint.length() > 0 && !hint.equals(p)) continue;
                    try {
                        Intent it = new Intent(base);
                        it.setPackage(p);
                        it.addCategory(Intent.CATEGORY_BROWSABLE);
                        it.setComponent(null);
                        startActivity(it);
                        logMsg("已唤起客户端: " + p);
                        return true;
                    } catch (Exception ignored) { }
                }
                try {
                    startActivity(base);
                    logMsg("已交给目标应用处理");
                    return true;
                } catch (Exception ignored) { }
            }
            String gap = "S.browser_fallback_url=";
            int i2 = u.indexOf(gap);
            if (i2 > 0) {
                String fb = u.substring(i2 + gap.length());
                int end = fb.indexOf(';');
                if (end > 0) fb = fb.substring(0, end);
                try { fb = Uri.decode(fb); } catch (Exception ignored) { }
                if (fb.startsWith("http")) {
                    web.loadUrl(fb);
                    logMsg("未安装客户端，已在本浏览器打开授权页");
                    return true;
                }
            }
            tipOnce("该页面只支持在 App 内授权，已留在浏览器");
            return true;
        }

        /* 6) 其余自定义 App 协议（微信 / 支付宝 / 淘宝 / 抖音 … 以及一切陌生 scheme） */
        if (blockAppJump) {
            String inner = pickInnerUrl(u);
            if (inner != null) {
                try { web.loadUrl(inner); } catch (Throwable ignored) { }
                tipOnce("已拦下 App 跳转，直接打开网页");
                dg("BLK->web " + inner);
            } else {
                tipOnce("已拦下跳转到其他 App，当前页面不受影响");
                dg("BLK " + u);
            }
            return true;
        }
        String[] pkgs = { "com.tencent.mobileqq", "com.tencent.mm", "com.eg.android.AlipayGphone" };
        for (String p : pkgs) {
            try {
                Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                it.addCategory(Intent.CATEGORY_BROWSABLE);
                it.setPackage(p);
                startActivity(it);
                logMsg("已唤起客户端: " + p);
                return true;
            } catch (Exception ignored) { }
        }
        if (startView(u)) { logMsg("交给系统处理: " + u); return true; }
        tipOnce("未安装对应 App，已忽略此跳转");
        return true;
    }

    /** 后退/前进可用性：不可用时按钮置灰（点击仍会提示「已是第一页」） */
    private void refreshNav() {
        try {
            View b = findViewById(R.id.btn_back);
            if (b != null) b.setAlpha(web.canGoBack() || panelOpen ? 1f : 0.35f);
            View f = findViewById(R.id.btn_fwd);
            if (f != null) f.setAlpha(web.canGoForward() ? 1f : 0.35f);
        } catch (Throwable ignored) { }
    }

    /** 执行中拦截会换掉当前页面的操作：返回 true 表示已拦下 */
    private boolean busyBlock(String what) {
        if (!running) return false;
        Toast.makeText(this, "脚本正在执行，现在" + what + "会把执行页面换掉；先点「暂停」或「停止」", Toast.LENGTH_LONG).show();
        logMsg("已拦下执行中的「" + what + "」，避免打断脚本");
        return true;
    }

    /* ---------------- 工具栏 ---------------- */

    private void setupToolbar() {
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (panelOpen) { setPanel(false); return; }
                if (busyBlock("后退")) return;
                if (web.canGoBack()) web.goBack(); else logMsg("已是第一页");
            }
        });
        findViewById(R.id.btn_fwd).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (busyBlock("前进")) return;
                if (web.canGoForward()) web.goForward(); else logMsg("没有前进页");
            }
        });
        findViewById(R.id.btn_reload).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (web.getProgress() < 100) {
                    web.stopLoading();
                    logMsg("已停止加载");
                    return;
                }
                if (busyBlock("刷新")) return;
                logMsg("刷新：" + curUrl);
                web.reload();
                refreshNav();
            }
        });
        findViewById(R.id.btn_reload).setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                if (busyBlock("强制重载")) return true;
                String u = web.getUrl();
                if (u == null || u.length() == 0) u = curUrl;
                final String fu = u;
                Toast.makeText(MainActivity.this, "强制重载（忽略缓存）", Toast.LENGTH_SHORT).show();
                logMsg("强制重载（忽略缓存）：" + fu);
                java.util.HashMap<String, String> h = new java.util.HashMap<String, String>();
                h.put("Cache-Control", "no-cache, no-store, must-revalidate");
                h.put("Pragma", "no-cache");
                web.loadUrl(fu, h);
                return true;
            }
        });
        findViewById(R.id.btn_go).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { goUrl(); }
        });
        findViewById(R.id.btn_panel_collapse).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { setPanel(false); }
        });
        findViewById(R.id.btn_star).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { addBookmark(); }
        });
        findViewById(R.id.btn_list).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (menuDlg != null && menuDlg.isShowing()) { menuDlg.dismiss(); return; }
                if (System.currentTimeMillis() - menuClosedAt < 500) return;
                showMenu();
            }
        });
        /* 右下角 ZD：单击回首页，双击弹出脚本面板；面板或底部三横开着时先收起来 */
        final View zdBtn = findViewById(R.id.btn_zd);
        final android.view.GestureDetector zdGesture = new android.view.GestureDetector(this,
                new android.view.GestureDetector.SimpleOnGestureListener() {
                    public boolean onSingleTapConfirmed(android.view.MotionEvent e) {
                        if (menuDlg != null && menuDlg.isShowing()) { menuDlg.dismiss(); return true; }
                        backToHome();
                        return true;
                    }
                    public boolean onDoubleTap(android.view.MotionEvent e) {
                        if (menuDlg != null && menuDlg.isShowing()) { menuDlg.dismiss(); return true; }
                        if (panelOpen) { setPanel(false); logMsg("（ZD）收起脚本面板"); return true; }
                        setPanel(true);
                        logMsg("（ZD）双击打开脚本面板");
                        return true;
                    }
                });
        zdBtn.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, android.view.MotionEvent e) {
                zdGesture.onTouchEvent(e);
                return true;
            }
        });
        findViewById(R.id.btn_wins).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showTabs(); }
        });
        findViewById(R.id.btn_menu).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pageMenu(); }
        });
        urlBar.setSelectAllOnFocus(true);
        urlBar.setHorizontallyScrolling(true);   /* 超长地址横向滚动，不换行撑高 */
        /* 地址栏右侧清空按钮（清单 T027）：有内容才显示，点它清空、不清焦点、不重载页面 */
        final android.graphics.drawable.Drawable urlX = getResources().getDrawable(R.drawable.ic_url_clear).mutate();
        final int urlXSz = dp(16);
        urlBar.setCompoundDrawablePadding(dp(6));
        urlBar.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            public void onTextChanged(CharSequence c, int a, int b, int d) { }
            public void afterTextChanged(android.text.Editable e) {
                boolean has = e != null && e.length() > 0;
                urlX.setBounds(0, 0, has ? urlXSz : 0, has ? urlXSz : 0);
                urlBar.setCompoundDrawables(null, null, has ? urlX : null, null);
            }
        });
        urlBar.setOnTouchListener(new android.view.View.OnTouchListener() {
            public boolean onTouch(android.view.View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_UP
                        && urlBar.getCompoundDrawables()[2] != null
                        && e.getX() >= urlBar.getWidth() - urlBar.getTotalPaddingRight() - dp(4)) {
                    urlBar.setText("");
                    try { urlBar.setSelection(0); } catch (Exception ignored) { }
                    Toast.makeText(MainActivity.this, "地址栏已清空", Toast.LENGTH_SHORT).show();
                    return true;
                }
                return false;
            }
        });
        urlBar.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) {
                if (has) {
                    /* 平时显示网页标题；点进来才切成完整网址，方便改地址。只写一次，避免打断输入法连接 */
                    try {
                        String cu = (web == null || web.getUrl() == null) ? curUrl : web.getUrl();
                        if (cu != null && cu.length() > 0 && !cu.equals(urlBar.getText().toString())) {
                            urlBar.setText(cu);
                            urlBar.setSelection(urlBar.getText().length());
                        }
                    } catch (Throwable ignored) { }
                } else {
                    /* 失焦：没改过就恢复成标题 */
                    try {
                        String typed = urlBar.getText() == null ? "" : urlBar.getText().toString();
                        String cu = web == null ? null : web.getUrl();
                        if (cu == null || cu.length() == 0) cu = curUrl;
                        boolean untouched = typed.length() == 0 || typed.equals(cu) || typed.equals(curUrl)
                                || typed.equals(curTitle);
                        if (untouched) apiSetUrl(cu);
                    } catch (Throwable ignored) { }
                }
            }
        });
        urlBar.setOnKeyListener(new View.OnKeyListener() {
            public boolean onKey(View v, int keyCode, KeyEvent e) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                    String t = urlBar.getText() == null ? "" : urlBar.getText().toString().trim();
                    String cu = web.getUrl() == null ? "" : web.getUrl();
                    // 聚焦全选后直接回车、内容没动：只是收起键盘，不要把当前页重载一遍（会丢滚动位置）
                    if (t.length() == 0 || t.equals(cu) || t.equals(curUrl)) {
                        urlBar.clearFocus();
                        hideKb();
                        return true;
                    }
                    go(t);
                    return true;
                }
                return false;
            }
        });
        urlBar.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                hideKb();   /* 先收输入法：键盘正弹着时长按，弹窗会被 IME 顶到屏外或闪一下就没 */
                String[] items = { "粘贴并打开", "复制当前网址", "清空地址栏", "最近网址（" + urlHist.size() + "）", "在本站搜索" };
                popListBelow(urlBar, null, items, -1, new PickCb() {
                    public void pick(int w) {
                        try {
                            if (w == 0) {
                                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                                if (cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) {
                                    Toast.makeText(MainActivity.this, "剪贴板是空的", Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                String t = String.valueOf(cm.getPrimaryClip().getItemAt(0).getText()).trim();
                                if (t.length() == 0) {
                                    Toast.makeText(MainActivity.this, "剪贴板里没有文字", Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                urlBar.setText(t);
                                go(t);
                            } else if (w == 1) {
                                String u = web.getUrl();
                                if (u == null || u.length() == 0) u = urlBar.getText() == null ? "" : urlBar.getText().toString();
                                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                                cm.setPrimaryClip(ClipData.newPlainText("url", u));
                                Toast.makeText(MainActivity.this, "已复制网址", Toast.LENGTH_SHORT).show();
                            } else if (w == 2) {
                                urlBar.setText("");
                                Toast.makeText(MainActivity.this, "地址栏已清空", Toast.LENGTH_SHORT).show();
                            } else if (w == 3) {
                                showUrlHist();
                            } else if (w == 4) {
                                searchInSite();
                            }
                        } catch (Throwable t) {
                            Toast.makeText(MainActivity.this, "操作失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    }
                });
                return true;
            }
        });
    }

    private void go(String input) {
        String u = input == null ? "" : input.trim();
        if (u.length() == 0) return;
        if (!u.contains("://")) {
            if (looksUrl(u)) u = "https://" + u;
            else u = "https://www.baidu.com/s?wd=" + Uri.encode(u);
        }
        urlBar.clearFocus();
        hideKb();
        web.loadUrl(u);
    }

    /** 判断是不是“像网址”的输入：中文、空格、纯数字都不算；localhost 与 IP 也算网址 */
    private boolean looksUrl(String u) {
        if (u == null) return false;
        String t = u.trim();
        if (t.length() == 0) return false;
        if (t.contains(" ")) return false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c > 0x2E80) return false;   /* 中文/全角标点一律按搜索词 */
        }
        if (t.equalsIgnoreCase("localhost") || t.toLowerCase().startsWith("localhost:")) return true;
        if (t.matches("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$")) return true;
        if (!t.contains(".")) return false;
        return t.matches("^[A-Za-z0-9._~%:/?#\\[\\]@!$&'()*+,;=-]+\\.[A-Za-z0-9._~%:/?#\\[\\]@!$&'()*+,;=-]+$")
                || t.matches("^[A-Za-z0-9-]+\\.[A-Za-z0-9.-]+.*$");
    }

    private void hideKb() {
        try {
            android.view.inputmethod.InputMethodManager im =
                    (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            im.hideSoftInputFromWindow(urlBar.getWindowToken(), 0);
        } catch (Exception ignored) { }
    }

    /* ---------------- 脚本面板 ---------------- */

    private void setupPanel() {
        edgeTab.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { setPanel(!panelOpen); }
        });

        adapter = new StepAdapter();
        stepList.setAdapter(adapter);
        stepList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                if (selMode) {
                    Integer key = Integer.valueOf(pos);
                    if (selSet.contains(key)) selSet.remove(key); else selSet.add(key);
                    if (adapter != null) adapter.notifyDataSetChanged();
                    stepCount.setText("已选 " + selSet.size() + " 步 · 点此删除");
                    return;
                }
                if (running) {
                    Toast.makeText(MainActivity.this, "执行中不能修改脚本，先点「暂停」或「停止」", Toast.LENGTH_SHORT).show();
                    return;
                }
                stepDialog(pos, v);
            }
        });
        stepList.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                if (selMode) {
                    Integer key = Integer.valueOf(pos);
                    if (selSet.contains(key)) selSet.remove(key); else selSet.add(key);
                    if (adapter != null) adapter.notifyDataSetChanged();
                    stepCount.setText("已选 " + selSet.size() + " 步 · 点此删除");
                    return true;
                }
                stepMenu(pos, v);
                return true;
            }
        });
        scriptTitle.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { listMenuCard(); return true; }
        });
        findViewById(R.id.panel_global).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { globalDialog(); }
        });
        findViewById(R.id.btn_run).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                RunCtx c0 = ctxOf(tabCur);
                if (c0 == null || !c0.running) startRun();
                else togglePause();
            }
        });
        findViewById(R.id.btn_pause).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { togglePause(); }
        });
        findViewById(R.id.btn_stop).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (batchMode || anyRunning()) stopBatchAll("手动停止");
                else logMsg("当前没有在执行脚本");
            }
        });
        if (btnRecord != null) btnRecord.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { toggleRecord(); }
        });
        findViewById(R.id.btn_add).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (batchMode || anyRunning()) { stopBatchAll("手动停止"); return; }
                stepDialog(-1, v);
            }
        });
        findViewById(R.id.btn_load).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { loadFromFile(); }
        });
        findViewById(R.id.btn_more).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { panelMore(); }
        });
        findViewById(R.id.rec_close).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (recording) toggleRecord(); }
        });
    }

    private int panelW() {
        // 原版 fragment_scriptlist：Script.Context = 180dp，右侧 32dp 露出按钮
        return dp(180);
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        return super.dispatchTouchEvent(e);
    }

    /* ZD 单击：回首页。执行中先拦住，跟其它换页入口保持一致的提示口径 */
    private void backToHome() {
        if (panelOpen) { setPanel(false); return; }
        if (running) {
            Toast.makeText(this, "脚本正在执行，回首页会把执行页面换掉；先点「暂停」或「停止」", Toast.LENGTH_LONG).show();
            logMsg("已拦下执行中的「回首页」，避免打断脚本");
            return;
        }
        try { urlBar.clearFocus(); hideKb(); web.loadUrl(HOME); } catch (Throwable ignored) { }
        logMsg("（ZD）回到首页");
    }

    private void setPanel(boolean open) {
        panelOpen = open;
        int w = getResources().getDisplayMetrics().widthPixels;
        panel.animate().translationX(open ? 0 : w).setDuration(200).start();
        if (edgeTab != null) edgeTab.setVisibility(View.GONE);
    }

    /** 原版「执行每个脚本前执行 / 所有失败后执行」：点框直接弹「添加脚本」 */
    private View scriptPickRow(final String label, final JSONArray box) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView lv = new TextView(this);
        lv.setText(label);
        lv.setTextSize(12.5f);
        lv.setTextColor(0xFFFFFFFF);
        lv.setGravity(Gravity.CENTER_VERTICAL);
        lv.setSingleLine(true);
        head.addView(lv, new LinearLayout.LayoutParams(0, dp(20), 1f));
        TextView q = qMark();
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(dp(20), dp(20));
        qp.leftMargin = dp(5);
        head.addView(q, qp);
        row.addView(head, new LinearLayout.LayoutParams(-1, dp(20)));

        final LinearLayout val = new LinearLayout(this);
        val.setOrientation(LinearLayout.VERTICAL);
        val.setGravity(Gravity.CENTER_VERTICAL);
        val.setPadding(dp(10), dp(3), dp(10), dp(3));
        val.setBackgroundDrawable(roundBox(0xFF555962, 0xFF8A8E96, 4));
        paintPick(val, box);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-1, -2);
        vlp.topMargin = dp(3);
        vlp.leftMargin = dp(68);
        row.addView(val, vlp);
        q.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                tip(label, "点开框里就是「添加脚本」：选的脚本会在每一步执行前（或全部失败后）自动跑一遍。长按可清空。");
            }
        });
        val.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                // 已有脚本时打开「修改脚本」，编辑最后一个；空则新增
                int pos = box.length() > 0 ? box.length() - 1 : -1;
                StepDialog.show(MainActivity.this, box, pos, new StepDialog.Callback() {
                    public void onSaved() {
                        saveData();
                        paintPick(val, box);
                    }
                });
            }
        });
        val.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog).setTitle(label)
                        .setMessage("已设置 " + box.length() + " 个脚本，长按可清空。")
                        .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dd, int w) {
                                while (box.length() > 0) box.remove(0);
                                saveData();
                                paintPick(val, box);
                            }
                        })
                        .setNegativeButton("关闭", null).show();
                return true;
            }
        });
        return row;
    }

    /** 已设脚本时按原版样式显示两行：脚本类型 / 本地脚本，空则显示「点击设置脚本(选填)」 */
    private void paintPick(LinearLayout val, JSONArray box) {
        val.removeAllViews();
        if (box.length() == 0) {
            TextView t = pickLine("点击设置脚本(选填)", 0xFF9AA0A6);
            t.setGravity(Gravity.CENTER);
            val.addView(t, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        JSONObject o = box.optJSONObject(box.length() - 1);
        String ty = o == null ? "" : ScriptStore.labelOf(o.optString("type"));
        String nm = o == null ? "" : o.optString("param", o.optString("script_name", ""));
        if (nm.length() == 0 && o != null) nm = o.optString("text_clicked", "");
        val.addView(pickDetailRow("脚本类型", ty.length() == 0 ? "—" : ty));
        val.addView(pickDetailRow("本地脚本", nm.length() == 0 ? "—" : cut(nm, 22)));
        if (box.length() > 1) {
            TextView more = pickLine("共 " + box.length() + " 个，点开查看", 0xFF9AA0A6);
            more.setTextSize(10.5f);
            val.addView(more);
        }
    }

    private LinearLayout pickDetailRow(String k, String v) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView a = pickLine(k, 0xFF9AA0A6);
        a.setWidth(dp(48));
        TextView b = pickLine(v, 0xFFFFFFFF);
        r.addView(a, new LinearLayout.LayoutParams(dp(48), -2));
        r.addView(b, new LinearLayout.LayoutParams(0, -2, 1f));
        return r;
    }

    private TextView pickLine(String t, int color) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(11.5f);
        tv.setTextColor(color);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setGravity(Gravity.CENTER_VERTICAL);
        return tv;
    }

    private void globalDialog() {
        final int[] unit = { data.optInt("delayUnit", 0) };
        final boolean[] notice = { data.optBoolean("finishNotice", false) };
        final boolean[] close = { data.optBoolean("finishClose", false) };
        final int[] logic = { data.optInt("logic", 0) };
        String[] units = { "毫秒", "秒", "分钟" };

        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xF5303030, 0, 0));

        TextView title = new TextView(this);
        title.setText("全局");
        title.setTextSize(14.5f);
        title.setTextColor(0xFFFFFFFF);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(8), dp(8), dp(8), dp(8));
        card.addView(title);

        View div0 = new View(this);
        div0.setBackgroundColor(0xFF8D909D);
        LinearLayout.LayoutParams d0lp = new LinearLayout.LayoutParams(-1, 1);
        d0lp.leftMargin = dp(8);
        d0lp.rightMargin = dp(8);
        card.addView(div0, d0lp);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(6), dp(12), dp(8));

        final EditText de = new EditText(this);
        de.setText(String.valueOf(data.optInt("delay", 1500)));
        final EditText le = new EditText(this);
        le.setText(String.valueOf(data.optInt("loop", 1)));

        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        r1.setGravity(Gravity.CENTER_VERTICAL);
        r1.addView(glName("执行延迟"));
        styleDarkInput(de);
        LinearLayout.LayoutParams dlp0 = new LinearLayout.LayoutParams(0, dp(20), 1f);
        dlp0.leftMargin = dp(2);
        r1.addView(de, dlp0);
        final TextView uBtn = new TextView(this);
        uBtn.setText(units[unit[0]]);
        uBtn.setTextSize(12.5f);
        uBtn.setTextColor(0xFFFFFFFF);
        uBtn.setGravity(Gravity.CENTER);
        uBtn.setBackgroundDrawable(roundBox(0xFF555962, 0xFF8A8E96, 4));
        uBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String[] items = { "毫秒", "秒", "分钟" };
                popListBelow(uBtn, "时间单位", items, unit[0], new PickCb() {
                    public void pick(int w) {
                        unit[0] = w;
                        uBtn.setText(new String[] { "毫秒", "秒", "分钟" }[w]);
                    }
                });
            }
        });
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(dp(62), dp(20));
        ulp.leftMargin = dp(5);
        r1.addView(uBtn, ulp);
        TextView q1 = qMark();
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(dp(20), dp(20));
        qlp.leftMargin = dp(5);
        r1.addView(q1, qlp);
        q1.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { tip("执行延迟", "每个脚本执行之间等待的时间。" + "\n单位可选毫秒/秒/分钟，例如 1500 毫秒 = 1.5 秒。"); }
        });
        box.addView(r1, glRow());

        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        r2.setGravity(Gravity.CENTER_VERTICAL);
        r2.addView(glName("循环次数"));
        styleDarkInput(le);
        LinearLayout.LayoutParams llp0 = new LinearLayout.LayoutParams(0, dp(20), 1f);
        llp0.leftMargin = dp(2);
        r2.addView(le, llp0);
        r2.addView(glHole());
        TextView q2 = qMark();
        LinearLayout.LayoutParams q2p = new LinearLayout.LayoutParams(dp(20), dp(20));
        q2p.leftMargin = dp(5);
        r2.addView(q2, q2p);
        q2.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { tip("循环次数", "整个脚本列表重复执行的次数，0 表示无限循环。"); }
        });
        box.addView(r2, glRow());

        final View chk1 = checkBox("执行完成提醒", notice[0]);
        chk1.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { notice[0] = !notice[0]; setCheck(chk1, notice[0]); }
        });
        box.addView(chk1, rowLp());

        final View chk2 = checkBox("执行完成后关闭窗口", close[0]);
        chk2.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { close[0] = !close[0]; setCheck(chk2, close[0]); }
        });
        box.addView(chk2, rowLp());

        LinearLayout r4 = new LinearLayout(this);
        r4.setOrientation(LinearLayout.HORIZONTAL);
        r4.setGravity(Gravity.CENTER_VERTICAL);
        r4.addView(glName("执行逻辑"));
        final String[] logicNames = { "默认(顺序模式)", "成功后,从头开始执行" };
        final TextView lBtn = new TextView(this);
        lBtn.setText(logicNames[logic[0]]);
        lBtn.setTextSize(12.5f);
        lBtn.setTextColor(0xFFFFFFFF);
        lBtn.setGravity(Gravity.CENTER_VERTICAL);
        lBtn.setPadding(dp(4), 0, 0, 0);
        lBtn.setBackgroundDrawable(roundBox(0xFF555962, 0xFF8A8E96, 4));
        LinearLayout.LayoutParams lplp = new LinearLayout.LayoutParams(0, dp(20), 1f);
        lplp.leftMargin = dp(2);
        r4.addView(lBtn, lplp);
        r4.addView(glHole());
        TextView q4 = qMark();
        LinearLayout.LayoutParams q4p = new LinearLayout.LayoutParams(dp(20), dp(20));
        q4p.leftMargin = dp(5);
        r4.addView(q4, q4p);
        lBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String[] items = { "默认(顺序模式)", "脚本执行成功后,从头开始执行" };
                popListBelow(lBtn, "执行逻辑", items, logic[0], new PickCb() {
                    public void pick(int w) {
                        logic[0] = w;
                        lBtn.setText(w == 0 ? "默认(顺序模式)" : "成功后,从头开始执行");
                        // 换执行逻辑后，上一轮留下的「重复次数」角标必须清掉，否则新一轮一启动就显示旧角标
                        repLeft.clear();
                        stepRepDone = 0;
                        try { refreshAll(); } catch (Throwable ignored) { }
                    }
                });
            }
        });
        q4.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { tip("执行逻辑", "默认顺序模式：按列表从上到下执行完一遍。\n成功后从头开始执行：只要脚本执行成功，就回到第一个脚本继续。"); }
        });
        box.addView(r4, glRow());

        // 原版还有两行：执行每个脚本前执行 / 所有脚本均执行失败后执行
        if (data.optJSONArray("preSteps") == null) { try { data.put("preSteps", new JSONArray()); } catch (Exception ignored) { } }
        if (data.optJSONArray("failSteps") == null) { try { data.put("failSteps", new JSONArray()); } catch (Exception ignored) { } }
        box.addView(scriptPickRow("执行每个脚本前执行", data.optJSONArray("preSteps")), glRow());
        box.addView(scriptPickRow("所有脚本均执行失败后执行", data.optJSONArray("failSteps")), glRow());

        card.addView(box);

        View div1 = new View(this);
        div1.setBackgroundColor(0xFF555555);
        card.addView(div1, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(15);
        cancel.setTextColor(0xFFFFFFFF);
        cancel.setGravity(Gravity.CENTER);
        TextView ok = new TextView(this);
        ok.setText("确定");
        ok.setTextSize(15);
        ok.setTextColor(0xFFFFFFFF);
        ok.setGravity(Gravity.CENTER);
        foot.addView(cancel, new LinearLayout.LayoutParams(0, dp(44), 1f));
        View vdiv = new View(this);
        vdiv.setBackgroundColor(0xFF555555);
        foot.addView(vdiv, new LinearLayout.LayoutParams(1, dp(44)));
        foot.addView(ok, new LinearLayout.LayoutParams(0, dp(44), 1f));
        card.addView(foot);

        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ds = de.getText() == null ? "" : de.getText().toString().trim();
                String ls = le.getText() == null ? "" : le.getText().toString().trim();
                int dv = 1500, lv = 1;
                try { if (ds.length() > 0) dv = Integer.parseInt(ds); } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "执行延迟只能填数字，不要带单位（单位用右边的时间单位选）", Toast.LENGTH_SHORT).show();
                    return;
                }
                try { if (ls.length() > 0) lv = Integer.parseInt(ls); } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "循环次数只能填数字，0 表示按 1 次算", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (dv < 0) {
                    Toast.makeText(MainActivity.this, "执行延迟不能是负数", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (lv < 0) {
                    Toast.makeText(MainActivity.this, "循环次数不能是负数", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (lv > 9999) {
                    Toast.makeText(MainActivity.this, "循环次数最多 9999，再大没意义", Toast.LENGTH_SHORT).show();
                    return;
                }
                // 延迟按「毫秒」存，所以按所选单位换算后再校验上限（单步最长 1 小时）
                long dvMs = dv;
                if (unit[0] == 1) dvMs = (long) dv * 1000L;
                else if (unit[0] == 2) dvMs = (long) dv * 60000L;
                if (dvMs > 3600000L) {
                    Toast.makeText(MainActivity.this, "单步延迟最多 1 小时，当前填的是 " + dv + " " + units[unit[0]], Toast.LENGTH_SHORT).show();
                    return;
                }
                try {
                    data.put("delay", dv);
                    data.put("delayUnit", unit[0]);
                    data.put("loop", lv);
                    data.put("finishNotice", notice[0]);
                    data.put("finishClose", close[0]);
                    data.put("logic", logic[0]);

                } catch (Exception ignored) { }
                saveData();
                refreshAll();
                dlg.dismiss();
            }
        });

        dlg.setContentView(card, new LinearLayout.LayoutParams(dialogW(), -2));
        dlg.show();
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setLayout(dialogW(), WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    /** 66dp 字段名列，与「添加/修改脚本」弹窗完全一致 */
    private TextView glName(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(12.5f);
        v.setTextColor(0xFFFFFFFF);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setWidth(dp(66));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(66), dp(20)));
        return v;
    }

    /** 62dp 单位列占位 */
    private View glHole() {
        View v = new View(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(62), 1);
        lp.leftMargin = dp(5);
        v.setLayoutParams(lp);
        return v;
    }

    private LinearLayout.LayoutParams glRow() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(3);
        return lp;
    }

    private TextView gLabel(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(12.5f);
        v.setTextColor(0xFFEDEDED);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    private void styleDarkInput(EditText e) {
        e.setTextSize(12.5f);
        e.setTextColor(0xFF1A1A1A);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setBackgroundDrawable(roundBox(0xFFFFFFFF, 0xFFB4BAC4, 4));
        e.setPadding(dp(4), dp(1), dp(4), dp(1));
        e.setIncludeFontPadding(false);
        e.setGravity(Gravity.CENTER_VERTICAL);
    }

    private TextView qMark() {
        TextView v = new TextView(this);
        v.setText("?");
        v.setTextSize(13);
        v.setTextColor(0xFFEDEDED);
        v.setGravity(Gravity.CENTER);
        v.setBackgroundDrawable(roundBox(0xFF4A4C52, 0xFF7A7E86, 2));
        return v;
    }

    private void tip(String title, String msg) {
        new AlertDialog.Builder(this, R.style.ABDialog).setTitle(title).setMessage(msg)
                .setPositiveButton("知道了", null).show();
    }

    private View checkBox(String label, boolean on) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setTag(Boolean.valueOf(on));
        TextView box = new TextView(this);
        box.setText(on ? "☑" : "☐");
        box.setTextSize(14);
        box.setTextColor(0xFFF2F2F2);
        box.setGravity(Gravity.CENTER);
        box.setTag("box");
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(19), dp(19));
        row.addView(box, blp);
        TextView t = new TextView(this);
        t.setText(" " + label);
        t.setTextSize(12.5f);
        t.setTextColor(0xFFEDEDED);
        t.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(22), 1f);
        tlp.leftMargin = dp(4);
        row.addView(t, tlp);
        row.addView(glHole());
        TextView q = qMark();
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(dp(20), dp(20));
        qp.leftMargin = dp(5);
        row.addView(q, qp);
        q.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { tip("说明", "勾选后生效。"); }
        });
        return row;
    }

    private void setCheck(View row, boolean on) {
        row.setTag(Boolean.valueOf(on));
        View box = row.findViewWithTag("box");
        if (box != null) ((TextView) box).setText(on ? "☑" : "☐");
    }

    private LinearLayout.LayoutParams rowLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(4);
        return lp;
    }

    private int dialogW() {
        int w = getResources().getDisplayMetrics().widthPixels;
        return (int) (w * 0.81f);
    }

    /* ---------------- 步骤增删改 ---------------- */

    private void stepDialog(final int pos) {
        stepDialog(pos, null);
    }

    private void stepDialog(final int pos, View anchor) {
        StepDialog.show(this, steps, pos, new StepDialog.Callback() {
            public void onSaved() {
                saveData();
                refreshAll();
            }
        }, anchor);
    }

    private ArrayAdapter<String> spinAdapter(String[] items) {
        return spinAdapter(items, R.layout.spinner_item);
    }

    private ArrayAdapter<String> spinAdapter(String[] items, int layout) {
        ArrayAdapter<String> a = new ArrayAdapter<String>(this, layout, items);
        a.setDropDownViewResource(R.layout.spinner_dropdown_item);
        return a;
    }


    /** 执行中长按：只出只读卡（看参数 / 看失败原因），任何改动项都不出 */
    private void stepViewOnly(final int pos, final View rowView) {
        final JSONObject s = steps.optJSONObject(pos);
        if (s == null) return;
        final boolean hasFail = isFailStep(pos) && failReason != null && failReason.trim().length() > 0;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_pop_card);
        box.setPadding(dp(2), dp(4), dp(2), dp(4));
        TextView head = new TextView(this);
        head.setText("第 " + (pos + 1) + " 个" + (s.optBoolean("disabled", false) ? "（已禁用）" : "")
                + "：" + ScriptStore.labelOf(s.optString("type")) + " · 执行中只读");
        head.setTextSize(10f);
        head.setTextColor(0xFF7C8695);
        head.setPadding(dp(10), dp(2), dp(10), dp(3));
        box.addView(head);
        final Dialog[] holder = new Dialog[1];
        String[] items = hasFail ? new String[]{"看参数", "看失败原因"} : new String[]{"看参数"};
        for (int i = 0; i < items.length; i++) {
            TextView it = new TextView(this);
            it.setText(items[i]);
            it.setTextSize(11.5f);
            it.setTextColor(0xFFF0F0F0);
            it.setPadding(dp(10), 0, dp(10), 0);
            it.setGravity(android.view.Gravity.CENTER_VERTICAL);
            it.setBackgroundResource(R.drawable.sel_pop_item);
            final int which = i;
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { if (holder[0] != null) holder[0].dismiss(); } catch (Throwable ignored) { }
                    if (which == 1) {
                        new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                                .setTitle("第 " + (pos + 1) + " 步为什么失败")
                                .setMessage(cut(failReason, 300))
                                .setPositiveButton("知道了", null).show();
                        return;
                    }
                    String body;
                    try { body = s.toString(2); } catch (Throwable t) { body = s.toString(); }
                    new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                            .setTitle("第 " + (pos + 1) + " 步参数（只读）")
                            .setMessage(body)
                            .setPositiveButton("知道了", null).show();
                }
            });
            box.addView(it, new LinearLayout.LayoutParams(-1, dp(33)));
        }
        TextView cancel = new TextView(this);
        cancel.setText("关闭");
        cancel.setTextSize(11f);
        cancel.setTextColor(0xFF9AA1AC);
        cancel.setBackgroundResource(R.drawable.sel_pop_item);
        cancel.setGravity(android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
        cancel.setPadding(dp(10), 0, dp(10), 0);
        box.addView(cancel, new LinearLayout.LayoutParams(-1, dp(30)));
        final Dialog dlg = popBelow(box, rowView, dp(120));
        holder[0] = dlg;
        setHl(pos);
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface d) { }
        });
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        dlg.show();
    }

    /** 长按「脚本列表」标题弹出列表操作卡：全部启用 / 全部禁用 / 清空列表（清空要二次确认） */
    private void listMenuCard() {
        if (running) {
            Toast.makeText(this, "执行中不能改脚本，先点「暂停」或「停止」", Toast.LENGTH_SHORT).show();
            return;
        }
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_pop_card);
        box.setPadding(dp(2), dp(4), dp(2), dp(4));
        TextView head = new TextView(this);
        head.setText("列表操作 · 共 " + steps.length() + " 步");
        head.setTextSize(10f);
        head.setTextColor(0xFF7C8695);
        head.setPadding(dp(10), dp(2), dp(10), dp(3));
        box.addView(head);
        if (selMode) {
            TextView back = new TextView(this);
            back.setText("退出多选（已选 " + selSet.size() + " 步）");
            back.setTextSize(11.5f);
            back.setTextColor(0xFFF0F0F0);
            back.setPadding(dp(10), 0, dp(10), 0);
            back.setGravity(android.view.Gravity.CENTER_VERTICAL);
            back.setBackgroundResource(R.drawable.sel_pop_item);
            final Dialog[] hd = new Dialog[1];
            back.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { if (hd[0] != null) hd[0].dismiss(); } catch (Throwable ignored) { }
                    exitSelMode();
                }
            });
            box.addView(back, new LinearLayout.LayoutParams(-1, dp(33)));
            Dialog d1 = popBelow(box, scriptTitle, dp(300));
            hd[0] = d1;
            d1.show();
            return;
        }
        String[] items = { "全部启用", "全部禁用", "多选删除", "清空列表" };
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < items.length; i++) {
            TextView it = new TextView(this);
            it.setText(items[i]);
            it.setTextSize(11.5f);
            it.setTextColor(i == items.length - 1 ? 0xFFFF7B7B : 0xFFF0F0F0);
            it.setPadding(dp(10), 0, dp(10), 0);
            it.setGravity(android.view.Gravity.CENTER_VERTICAL);
            it.setBackgroundResource(R.drawable.sel_pop_item);
            final int which = i;
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { if (holder[0] != null) holder[0].dismiss(); } catch (Throwable ignored) { }
                    if (which == 0) setAllDisabled(false);
                    else if (which == 1) setAllDisabled(true);
                    else if (which == 2) enterSelMode();
                    else confirmClearSteps((View) scriptTitle);
                }
            });
            box.addView(it, new LinearLayout.LayoutParams(-1, dp(33)));
        }
        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(11f);
        cancel.setTextColor(0xFF9AA1AC);
        cancel.setBackgroundResource(R.drawable.sel_pop_item);
        cancel.setGravity(android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
        cancel.setPadding(dp(10), 0, dp(10), 0);
        box.addView(cancel, new LinearLayout.LayoutParams(-1, dp(30)));
        Dialog dlg = popBelow(box, scriptTitle, dp(300));
        holder[0] = dlg;
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        dlg.show();
    }

    /** 一键把整张列表的步骤全部启用/全部禁用，禁用后照样保留内容，随时能再启用 */
    private void setAllDisabled(boolean dis) {
        if (steps.length() == 0) {
            Toast.makeText(this, "列表里还没有步骤", Toast.LENGTH_SHORT).show();
            return;
        }
        int n = 0;
        for (int i = 0; i < steps.length(); i++) {
            JSONObject o = steps.optJSONObject(i);
            if (o == null) continue;
            if (o.optBoolean("disabled", false) != dis) n++;
            try { o.put("disabled", dis); } catch (Throwable ignored) { }
        }
        saveData();
        refreshAll();
        logMsg("（列表）" + (dis ? "已全部禁用" : "已全部启用") + " " + steps.length() + " 步");
        Toast.makeText(this, (dis ? "已全部禁用 " : "已全部启用 ") + n + " 步（共 " + steps.length() + " 步）", Toast.LENGTH_SHORT).show();
    }

    /** 清空整个列表前的二次确认：贴在标题下方的小卡，不用居中大弹窗 */
    private void confirmClearSteps(View anchor) {
        if (steps.length() == 0) {
            Toast.makeText(this, "列表已经是空的", Toast.LENGTH_SHORT).show();
            return;
        }
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_pop_card);
        box.setPadding(dp(2), dp(4), dp(2), dp(4));
        TextView head = new TextView(this);
        head.setText("确认清空这 " + steps.length() + " 步？清空后只能从备份或已存脚本重新载入");
        head.setTextSize(10f);
        head.setTextColor(0xFF7C8695);
        head.setPadding(dp(10), dp(2), dp(10), dp(3));
        box.addView(head);
        String[] items = { "确认清空", "算了，保留" };
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < items.length; i++) {
            TextView it = new TextView(this);
            it.setText(items[i]);
            it.setTextSize(11.5f);
            it.setTextColor(i == 0 ? 0xFFFF7B7B : 0xFFF0F0F0);
            it.setPadding(dp(10), 0, dp(10), 0);
            it.setGravity(android.view.Gravity.CENTER_VERTICAL);
            it.setBackgroundResource(R.drawable.sel_pop_item);
            final int which = i;
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { if (holder[0] != null) holder[0].dismiss(); } catch (Throwable ignored) { }
                    if (which == 0) clearAllSteps();
                }
            });
            box.addView(it, new LinearLayout.LayoutParams(-1, dp(33)));
        }
        Dialog dlg = popBelow(box, anchor, dp(300));
        holder[0] = dlg;
        dlg.show();
    }

    /** 真清空：步骤、打标、失败原因、单步计数一起归零，并落盘，避免下次启动又冒出来 */
    private void clearAllSteps() {
        int n = steps.length();
        steps = new JSONArray();
        doneSet.clear();
        failIdx = -1;
        failReason = "";
        hlIdx = -1;
        markSteps = 0;
        stepRuns.clear();
        repLeft.clear();
        saveData();
        refreshAll();
        logMsg("（列表）已清空全部 " + n + " 步");
        Toast.makeText(this, "已清空 " + n + " 步", Toast.LENGTH_SHORT).show();
    }

    private int currentDragEnd = -1;

    /** 拖动排序：把 from 位置的步骤搬到 to 位置，边拖边实时换位（不弹任何确认） */
    private void moveStepTo(int from, int to) {
        if (from == to || from < 0 || to < 0) return;
        if (from >= steps.length() || to >= steps.length()) return;
        JSONObject o = steps.optJSONObject(from);
        if (o == null) return;
        steps.remove(from);
        try { steps.put(to, o); } catch (Throwable ignored) { return; }
        dragPos = to;
        currentDragEnd = to;
        doneSet.clear();
        failIdx = -1;
        failReason = "";
        hlIdx = -1;
        markSteps = 0;
        if (adapter != null) adapter.notifyDataSetChanged();
        try { stepList.setSelection(to); } catch (Throwable ignored) { }
    }

    /** 进入多选删除模式：点行选中，点顶部「已选 N 步」出确认卡 */
    private void enterSelMode() {
        if (steps.length() == 0) {
            Toast.makeText(this, "列表里还没有步骤", Toast.LENGTH_SHORT).show();
            return;
        }
        selMode = true;
        selSet.clear();
        refreshAll();
        Toast.makeText(this, "多选模式：点步骤行选中，点右上角「已选 N 步」删除", Toast.LENGTH_LONG).show();
    }

    private void exitSelMode() {
        if (!selMode) return;
        selMode = false;
        selSet.clear();
        refreshAll();
    }

    /** 删除确认：贴标题的小卡，列出要删的序号，防止手滑 */
    private void confirmDelSel() {
        if (selSet.size() == 0) {
            Toast.makeText(this, "还没选中任何步骤：先点要删的行", Toast.LENGTH_SHORT).show();
            return;
        }
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_pop_card);
        box.setPadding(dp(2), dp(4), dp(2), dp(4));
        java.util.TreeSet<Integer> ord = new java.util.TreeSet<Integer>(selSet);
        StringBuilder sb = new StringBuilder();
        int k = 0;
        for (Integer p : ord) {
            if (k > 0) sb.append("、");
            if (k >= 12) { sb.append("…"); break; }
            sb.append(p.intValue() + 1);
            k++;
        }
        TextView head = new TextView(this);
        head.setText("删除第 " + sb.toString() + " 个，共 " + selSet.size() + " 步？");
        head.setTextSize(10f);
        head.setTextColor(0xFF7C8695);
        head.setPadding(dp(10), dp(2), dp(10), dp(3));
        box.addView(head);
        String[] items = { "确认删除", "算了" };
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < items.length; i++) {
            TextView it = new TextView(this);
            it.setText(items[i]);
            it.setTextSize(11.5f);
            it.setTextColor(i == 0 ? 0xFFFF7B7B : 0xFFF0F0F0);
            it.setPadding(dp(10), 0, dp(10), 0);
            it.setGravity(android.view.Gravity.CENTER_VERTICAL);
            it.setBackgroundResource(R.drawable.sel_pop_item);
            final int which = i;
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { if (holder[0] != null) holder[0].dismiss(); } catch (Throwable ignored) { }
                    if (which == 0) delSelected();
                }
            });
            box.addView(it, new LinearLayout.LayoutParams(-1, dp(33)));
        }
        Dialog dlg = popBelow(box, stepCount, dp(300));
        holder[0] = dlg;
        dlg.show();
    }

    /** 批量删除：从后往前删，避免下标在删除过程中错位 */
    private void delSelected() {
        int n = selSet.size();
        java.util.TreeSet<Integer> ord = new java.util.TreeSet<Integer>(java.util.Collections.reverseOrder());
        ord.addAll(selSet);
        for (Integer p : ord) {
            int i = p.intValue();
            if (i < 0 || i >= steps.length()) continue;
            steps.remove(i);
        }
        selMode = false;
        selSet.clear();
        doneSet.clear();
        failIdx = -1;
        failReason = "";
        hlIdx = -1;
        markSteps = 0;
        stepRuns.clear();
        repLeft.clear();
        saveData();
        refreshAll();
        logMsg("（列表）批量删除 " + n + " 步，剩 " + steps.length() + " 步");
        Toast.makeText(this, "已删除 " + n + " 步，剩 " + steps.length() + " 步", Toast.LENGTH_SHORT).show();
    }

    private void stepMenu(final int pos, final View rowView) {
        if (running) {
            stepViewOnly(pos, rowView);
            return;
        }
        final JSONObject s = steps.optJSONObject(pos);
        if (s == null) return;
        final boolean off = s.optBoolean("disabled", false);
        final boolean canReason = isFailStep(pos) && failReason != null && failReason.trim().length() > 0;
        final java.util.List<String> listItems = new java.util.ArrayList<String>();
        listItems.add(off ? "启用" : "禁用");
        listItems.add("复制");
        listItems.add("前面粘贴");
        listItems.add("删除");
        final String[] items = listItems.toArray(new String[0]);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_pop_card);
        box.setPadding(dp(2), dp(4), dp(2), dp(4));

        TextView head = new TextView(this);
        String hv = s.optString("param", "");
        if (hv.trim().length() == 0) hv = s.optString("text_clicked", s.optString("content", ""));
        hv = hv == null ? "" : hv.trim();
        head.setText("第 " + (pos + 1) + " 个" + (off ? "（已禁用）" : "") + "：" + ScriptStore.labelOf(s.optString("type"))
                + (hv.length() > 0 ? " · " + cut(hv, 22) : ""));
        head.setTextSize(10f);
        head.setTextColor(0xFF7C8695);
        head.setPadding(dp(10), dp(2), dp(10), dp(3));
        box.addView(head);

        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < items.length; i++) {
            TextView it = new TextView(this);
            it.setText(items[i]);
            it.setTextSize(11.5f);
            it.setTextColor(0xFFF0F0F0);
            it.setPadding(dp(10), 0, dp(10), 0);
            it.setGravity(android.view.Gravity.CENTER_VERTICAL);
            it.setBackgroundResource(R.drawable.sel_pop_item);
            final int which = i;
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { if (holder[0] != null) holder[0].dismiss(); } catch (Throwable ignored) { }
                    stepMenuItem(pos, s, off, which, rowView);
                }
            });
            box.addView(it, new LinearLayout.LayoutParams(-1, dp(33)));
        }

        TextView more = new TextView(this);
        more.setText("更多操作（插入 · 次数 · 试跑）›");
        more.setTextSize(11f);
        more.setTextColor(0xFF8FB4FF);
        more.setPadding(dp(10), 0, dp(10), 0);
        more.setGravity(android.view.Gravity.CENTER_VERTICAL);
        more.setBackgroundResource(R.drawable.sel_pop_item);
        box.addView(more, new LinearLayout.LayoutParams(-1, dp(33)));
        more.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try { if (holder[0] != null) holder[0].dismiss(); } catch (Throwable ignored) { }
                stepMenuMore(pos, rowView);
            }
        });

        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(11f);
        cancel.setTextColor(0xFF9AA1AC);
        cancel.setBackgroundResource(R.drawable.sel_pop_item);
        cancel.setGravity(android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
        cancel.setPadding(dp(10), 0, dp(10), 0);
        box.addView(cancel, new LinearLayout.LayoutParams(-1, dp(30)));

        final Dialog dlg = popBelow(box, rowView, dp(300));
        holder[0] = dlg;
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface d) { clearHl(); }
        });
        setHl(pos);
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        dlg.show();
    }

    /** 二级菜单：较少用的插入 / 次数 / 试跑，避免一级卡片太长挡脚本 */
    private void stepMenuMore(final int pos, final View rowView) {
        final JSONObject s = steps.optJSONObject(pos);
        if (s == null) return;
        final boolean off = s.optBoolean("disabled", false);
        final boolean canReason = isFailStep(pos) && failReason != null && failReason.trim().length() > 0;
        final java.util.List<String> listItems = new java.util.ArrayList<String>();
        listItems.add("前面插入");
        listItems.add("设置重复次数");
        listItems.add("限制执行次数");
        listItems.add("试跑这一步");
        if (canReason) listItems.add("看失败原因");
        final String[] items = listItems.toArray(new String[0]);
        final int[] keys = canReason ? new int[]{ 4, 5, 6, 7, 8 } : new int[]{ 4, 5, 6, 7 };

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_pop_card);
        box.setPadding(dp(2), dp(4), dp(2), dp(4));
        TextView head = new TextView(this);
        head.setText("更多操作 · 第 " + (pos + 1) + " 个");
        head.setTextSize(10f);
        head.setTextColor(0xFF7C8695);
        head.setPadding(dp(10), dp(2), dp(10), dp(3));
        box.addView(head);

        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < items.length; i++) {
            TextView it = new TextView(this);
            it.setText(items[i]);
            it.setTextSize(11.5f);
            it.setTextColor(0xFFF0F0F0);
            it.setPadding(dp(10), 0, dp(10), 0);
            it.setGravity(android.view.Gravity.CENTER_VERTICAL);
            it.setBackgroundResource(R.drawable.sel_pop_item);
            final int which = keys[i];
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { if (holder[0] != null) holder[0].dismiss(); } catch (Throwable ignored) { }
                    stepMenuItem(pos, s, off, which, rowView);
                }
            });
            box.addView(it, new LinearLayout.LayoutParams(-1, dp(33)));
        }
        TextView back = new TextView(this);
        back.setText("‹ 返回");
        back.setTextSize(11f);
        back.setTextColor(0xFF8FB4FF);
        back.setBackgroundResource(R.drawable.sel_pop_item);
        back.setGravity(android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
        back.setPadding(dp(10), 0, dp(10), 0);
        box.addView(back, new LinearLayout.LayoutParams(-1, dp(30)));
        final Dialog dlg = popBelow(box, rowView, dp(300));
        holder[0] = dlg;
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); stepMenu(pos, rowView); }
        });
        dlg.show();
    }

    /** 长按菜单里点了某一项 */
    private void stepMenuItem(final int pos, final JSONObject s, final boolean off, int which, final View rowView) {
        if (which == 8) {
            new AlertDialog.Builder(this, R.style.ABDialog)
                    .setTitle("第 " + (pos + 1) + " 步为什么失败")
                    .setMessage(cut(failReason, 300))
                    .setPositiveButton("知道了", null)
                    .show();
            return;
        }
        try {
            if (which == 0) {
                s.put("disabled", !off);
                saveData(); refreshAll();
                Toast.makeText(this, !off ? "已禁用这一步，执行时会跳过" : "已启用这一步", Toast.LENGTH_SHORT).show();
            } else if (which == 1) {
                stepClip = new JSONObject(s.toString());
                Toast.makeText(this, "已复制这一步，长按任一步选「前面粘贴」即可贴入", Toast.LENGTH_SHORT).show();
            } else if (which == 2) {
                if (stepClip == null) {
                    Toast.makeText(this, "还没有复制过脚本，先长按某一步选「复制」", Toast.LENGTH_SHORT).show();
                    return;
                }
                insertStepAt(pos, stepClip);
                Toast.makeText(this, "已粘贴到第 " + (pos + 1) + " 个前面", Toast.LENGTH_SHORT).show();
            } else if (which == 3) {
                removeStepAt(pos);
                Toast.makeText(this, "已删除第 " + (pos + 1) + " 个，剩余 " + steps.length() + " 步", Toast.LENGTH_SHORT).show();
            } else if (which == 4) {
                insertStepAt(pos, ScriptStore.newStep(ScriptStore.T_CLICK_TEXT));
                stepDialog(pos, rowView);
            } else if (which == 5) {
                askStepNum(pos, "repeat", "设置重复次数", "连续执行几次，留空或1=一次",
                        s.optInt("repeat", 1) > 1 ? s.optInt("repeat", 1) : 1, rowView);
            } else if (which == 6) {
                askStepNum(pos, "limit", "限制执行次数", "最多执行几次，0=不限制",
                        s.optInt("limit", 0), rowView);
            } else if (which == 7) {
                testStep(pos);
            }
        } catch (Exception ignored) { }
    }

    /** 试跑某一步：只执行这一步、只跑一遍，用来验证条件/文字写得对不对 */
    private void testStep(final int pos) {
        if (running) {
            Toast.makeText(this, "执行中不能试跑，先点「停止」", Toast.LENGTH_SHORT).show();
            return;
        }
        final JSONObject one = steps.optJSONObject(pos);
        if (one == null) {
            Toast.makeText(this, "这一步没有内容", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            JSONArray only = new JSONArray();
            only.put(new JSONObject(one.toString()));
            singleMode = true;
            failPhaseDone = true;   // 试跑不触发失败后脚本
            running = true;
            paused = false;
            stepTok++;
            failIdx = -1;
            failCount = 0;
            okRound = 0;
            failRound = 0;
            navTimeouts = 0;
            skippedSteps = 0;
            runIdx = 0;
            runLoopDone = 0;
            repLeft.clear();
            stepRuns.clear();
            stepRepDone = 0;
            runSteps = only;
            runStartMs = System.currentTimeMillis();
            roundStartMs = runStartMs;
            applyRunUI();
            updateStepEmpty();
            injectBridge();
            web.evaluateJavascript("window.__AB_STOP=false;window.__AB_PAUSE=false;", null);
            logMsg("▶ 试跑第 " + (pos + 1) + " 步：" + ScriptStore.labelOf(one.optString("type")));
            Toast.makeText(this, "开始试跑第 " + (pos + 1) + " 步，只跑这一下", Toast.LENGTH_SHORT).show();
            schedStep(300);
        } catch (Exception e) {
            singleMode = false;
            Toast.makeText(this, "试跑没起来：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /** 在 at 位置前插入一步 */
    private void insertStepAt(int at, JSONObject obj) {
        if (running) { Toast.makeText(this, "执行中不能插入脚本，先点「停止」", Toast.LENGTH_SHORT).show(); return; }
        try {
            JSONArray out = new JSONArray();
            for (int i = 0; i < steps.length(); i++) {
                if (i == at) out.put(new JSONObject(obj.toString()));
                out.put(steps.get(i));
            }
            if (at >= steps.length()) out.put(new JSONObject(obj.toString()));
            for (int k = steps.length() - 1; k >= 0; k--) steps.remove(k);
            for (int i = 0; i < out.length(); i++) steps.put(out.get(i));
            repLeft.clear();
            stepRuns.clear();   // 步骤下标变了，限次计数键跟着失效，清空重算
            saveData(); refreshAll();
            try {
                final int showAt = Math.min(steps.length() - 1, at);
                stepList.post(new Runnable() {
                    public void run() {
                        try { stepList.smoothScrollToPosition(showAt); } catch (Throwable ignored) { }
                    }
                });
            } catch (Throwable ignored) { }
        } catch (Exception ignored) { }
    }

    /** 删掉某一步 */
    private void removeStepAt(int pos) {
        if (running) { Toast.makeText(this, "执行中不能删除脚本，先点「停止」", Toast.LENGTH_SHORT).show(); return; }
        try {
            JSONArray out = new JSONArray();
            for (int i = 0; i < steps.length(); i++) if (i != pos) out.put(steps.get(i));
            for (int k = steps.length() - 1; k >= 0; k--) steps.remove(k);
            for (int i = 0; i < out.length(); i++) steps.put(out.get(i));
            repLeft.clear();
            stepRuns.clear();   // 步骤下标变了，限次计数键跟着失效，清空重算
            saveData(); refreshAll();
        } catch (Exception ignored) { }
    }

    private interface PickCb { void pick(int idx); }

    /** 在控件正下方弹一个竖排选项小卡片（替代居中大弹窗） */
    private void popListBelow(View anchor, String title, String[] items, int checked, final PickCb cb) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_pop_card);
        box.setPadding(dp(2), dp(4), dp(2), dp(4));
        if (title != null && title.length() > 0) {
            TextView head = new TextView(this);
            head.setText(title);
            head.setTextSize(10f);
            head.setTextColor(0xFF7C8695);
            head.setPadding(dp(10), dp(2), dp(10), dp(3));
            box.addView(head);
        }
        LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFillViewport(false);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(listBox, new LinearLayout.LayoutParams(-1, -2));
        final int maxH = dp(320);
        final int wantH = dp(33) * items.length;
        box.addView(sv, new LinearLayout.LayoutParams(-1, Math.min(wantH, maxH)));

        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < items.length; i++) {
            TextView it = new TextView(this);
            it.setText((i == checked ? "✓ " : "") + items[i]);
            it.setTextSize(11.5f);
            it.setTextColor(i == checked ? 0xFF4C8DFF : 0xFFF0F0F0);
            it.setGravity(android.view.Gravity.CENTER_VERTICAL);
            it.setPadding(dp(10), 0, dp(10), 0);
            it.setBackgroundResource(R.drawable.sel_pop_item);
            final int which = i;
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { if (holder[0] != null) holder[0].dismiss(); } catch (Throwable ignored) { }
                    if (cb != null) cb.pick(which);
                }
            });
            listBox.addView(it, new LinearLayout.LayoutParams(-1, dp(33)));
        }
        Dialog dlg = popBelow(box, anchor, Math.min(wantH, maxH) + dp(50));
        holder[0] = dlg;
        try {
            if (!isFinishing() && !isDestroyed()) dlg.show();
            /* show 之后再设一次宽高：部分 ROM 上 show 前的 setLayout 会被窗口管理器覆盖 */
            Window w2 = dlg.getWindow();
            if (w2 != null) {
                int wpx = (anchor != null && anchor.getWidth() > 0) ? anchor.getWidth() : dp(220);
                w2.setLayout(wpx, WindowManager.LayoutParams.WRAP_CONTENT);
            }
        } catch (Throwable t) {
            logMsg("（弹窗）显示失败：" + t);
        }
    }

    /** 把卡片弹到 anchor 这一行的正下方（下面放不下就往上弹），返回已配好位置窗口的 Dialog */
    private Dialog activePop;

    private Dialog popBelow(View content, View anchor, int needH) {
        /* 同一个时刻只留一个锚点弹窗：上一个没关掉就再弹，会叠在后面、看着像“没弹出来” */
        try { if (activePop != null && activePop.isShowing()) activePop.dismiss(); } catch (Throwable ignored) { }
        Dialog dlg = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        activePop = dlg;
        dlg.setCancelable(true);
        dlg.setCanceledOnTouchOutside(true);   /* 点卡片以外任意处直接收起 */
        dlg.setContentView(content);
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            int wpx = (anchor != null && anchor.getWidth() > 0) ? anchor.getWidth() : dp(200);
            int[] loc = new int[2];
            int yTop = 0;
            if (anchor != null) {
                anchor.getLocationOnScreen(loc);
                yTop = loc[1] + anchor.getHeight() + dp(2);
            }
            int sh = getResources().getDisplayMetrics().heightPixels;
            if (needH > sh * 0.72f) needH = (int) (sh * 0.72f);
            if (yTop > sh - needH && anchor != null) yTop = Math.max(0, loc[1] - needH - dp(10));
            /* 夹在屏幕里：输入法弹出、横竖屏切换时 anchor 坐标可能算出屏外，弹窗就“看着没出来” */
            if (yTop < dp(4)) yTop = dp(4);
            if (yTop > sh - dp(60)) yTop = Math.max(dp(4), sh - needH - dp(8));
            win.setGravity(android.view.Gravity.TOP | android.view.Gravity.END);
            win.setLayout(wpx, WindowManager.LayoutParams.WRAP_CONTENT);
            WindowManager.LayoutParams wl = win.getAttributes();
            wl.dimAmount = 0.28f;
            wl.y = yTop;
            wl.x = dp(2);
            win.setAttributes(wl);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
        }
        return dlg;
    }

    /** 让用户填一个数字，写到该步的 key 上；弹在被设置这一步的正下方（竖排小卡片） */
    private void askStepNum(final int pos, final String key, String title, String tip, int def, View anchor) {
        final JSONObject s = steps.optJSONObject(pos);
        if (s == null) return;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_pop_card);
        box.setPadding(dp(12), dp(9), dp(12), dp(5));

        TextView tt = new TextView(this);
        tt.setText(title);
        tt.setTextSize(12.5f);
        tt.setTextColor(0xFFFFFFFF);
        tt.setTypeface(tt.getTypeface(), android.graphics.Typeface.BOLD);
        box.addView(tt);

        TextView t = new TextView(this);
        t.setText(tip);
        t.setTextSize(10.5f);
        t.setTextColor(0xFF9AA1AC);
        t.setPadding(0, dp(2), 0, 0);
        box.addView(t);

        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(String.valueOf(s.optInt(key, def)));
        et.setTextSize(14f);
        et.setSingleLine(true);
        et.setTextColor(0xFFFFFFFF);
        et.setHintTextColor(0xFF6E7480);
        et.setHint("请输入次数");
        et.setBackgroundResource(R.drawable.bg_pop_input);
        et.setPadding(dp(8), 0, dp(8), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(36));
        lp.topMargin = dp(6);
        box.addView(et, lp);
        try { et.setSelection(et.getText().length()); } catch (Exception ignored) { }

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(android.view.Gravity.END);
        bar.setPadding(0, dp(3), 0, 0);
        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(12f);
        cancel.setTextColor(0xFF9AA1AC);
        cancel.setPadding(dp(10), dp(5), dp(10), dp(5));
        TextView ok = new TextView(this);
        ok.setText("确定");
        ok.setTextSize(12f);
        ok.setTextColor(0xFF4C8DFF);
        ok.setTypeface(ok.getTypeface(), android.graphics.Typeface.BOLD);
        ok.setPadding(dp(10), dp(5), dp(10), dp(5));
        bar.addView(cancel);
        bar.addView(ok);
        box.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        final Dialog dlg = popBelow(box, anchor, dp(130));
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String raw = et.getText().toString().trim();
                int val = 0;
                boolean badNum = false;
                if (raw.length() > 0) {
                    try { val = Integer.parseInt(raw); } catch (Exception e) { badNum = true; }
                }
                if (raw.length() == 0 && key.equals("repeat")) val = 1;   // 重复次数留空按 1 次，别存成 0
                if (badNum) {
                    Toast.makeText(MainActivity.this, "只能填数字，别带单位或空格", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (val < 0) {
                    Toast.makeText(MainActivity.this, "请输入 0 以上的整数", Toast.LENGTH_SHORT).show();
                    return;
                }
                int cap = key.equals("repeat") ? 999 : 99999;
                if (val > cap) {
                    Toast.makeText(MainActivity.this, "最多填 " + cap + "，再大就没意义了", Toast.LENGTH_SHORT).show();
                    return;
                }
                try { s.put(key, val); } catch (Exception ignored) { }
                saveData(); refreshAll();
                dlg.dismiss();
                String tip2 = key.equals("repeat")
                        ? (val > 1 ? "重复 " + val + " 次" : "不重复（1 次）")
                        : (val > 0 ? "最多执行 " + val + " 次" : "不限制次数");
                Toast.makeText(MainActivity.this, "第 " + (pos + 1) + " 个：" + tip2, Toast.LENGTH_SHORT).show();
            }
        });
        dlg.show();
        et.requestFocus();
        try { et.selectAll(); } catch (Throwable ignored) { }
    }


    /* 地址栏显示态高亮（清单 T040）：主机名用主色加粗、路径与参数压暗，快速看出当前站点 */

    /* 非编辑态写地址栏走高亮样式；有焦点时保持纯文本，免得 Span 勾住光标 */
    private void apiSetUrl(String u) {
        try {
            if (urlBar.hasFocus()) return;   /* 正在输入时绝不重写地址栏，重写会掐断输入法连接 */
            /* 只展示网页标题；没标题才退回域名。要改网址时点一下输入框，会自动切成完整网址 */
            String title = curTitle == null ? "" : curTitle.trim();
            if (title.length() == 0) title = tabHost(u);
            urlBar.setText(title);
        } catch (Throwable tr) {
            try { if (!urlBar.hasFocus()) urlBar.setText(tabHost(u)); } catch (Throwable ignored) { }
        }
    }

    /* 地址栏历史（清单 T033）：最近 20 条打开过的网址，持久化到 prefs，重启也在 */
    private final java.util.ArrayList<String> urlHist = new java.util.ArrayList<String>();

    private void loadUrlHist() {
        urlHist.clear();
        try {
            if (!saveHistoryOn) return;
            String all = getSharedPreferences("ab", MODE_PRIVATE).getString("url_hist", "");
            if (all != null && all.length() > 0) {
                long days = getSharedPreferences("ab_ui", 0).getInt("history_days", 4);
                long cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L;
                for (String one : all.split("\n")) {
                    String t = one.trim();
                    if (t.length() == 0) continue;
                    String url = t;
                    int tab = t.indexOf('\t');
                    if (tab > 0) {
                        long at = 0;
                        try { at = Long.parseLong(t.substring(0, tab)); } catch (Throwable ignored) { }
                        url = t.substring(tab + 1);
                        if (at > 0 && at < cutoff) continue;
                    }
                    if (url.length() > 0) urlHist.add(url);
                }
            }
        } catch (Throwable ignored) { }
    }

    /** 按「历史保存天数」清掉过期记录，并重写存储 */
    private void pruneUrlHist() {
        try {
            long days = getSharedPreferences("ab_ui", 0).getInt("history_days", 4);
            long cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L;
            String all = getSharedPreferences("ab", MODE_PRIVATE).getString("url_hist", "");
            if (all == null || all.length() == 0) return;
            StringBuilder keep = new StringBuilder();
            for (String one : all.split("\n")) {
                String t = one.trim();
                if (t.length() == 0) continue;
                int tab = t.indexOf('\t');
                if (tab > 0) {
                    long at = 0;
                    try { at = Long.parseLong(t.substring(0, tab)); } catch (Throwable ignored) { }
                    if (at > 0 && at < cutoff) continue;
                }
                if (keep.length() > 0) keep.append('\n');
                keep.append(t);
            }
            getSharedPreferences("ab", MODE_PRIVATE).edit().putString("url_hist", keep.toString()).apply();
        } catch (Throwable ignored) { }
    }

    private void recordUrlHist(String u) {
        if (!saveHistoryOn) return;
        if (u == null) return;
        String t = u.trim();
        if (t.length() == 0 || t.startsWith("about:") || t.startsWith("file:") || t.startsWith("data:")) return;
        urlHist.remove(t);
        urlHist.add(0, t);
        while (urlHist.size() > 20) urlHist.remove(urlHist.size() - 1);
        long now = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < urlHist.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(now).append('\t').append(urlHist.get(i));
        }
        try { getSharedPreferences("ab", MODE_PRIVATE).edit().putString("url_hist", sb.toString()).apply(); } catch (Throwable ignored) { }
    }

    private void showUrlHist() {
        if (urlHist.size() == 0) {
            Toast.makeText(this, "还没有打开过网址：历史只记 http/https 页面", Toast.LENGTH_SHORT).show();
            return;
        }
        final int n = urlHist.size();
        String[] items = new String[n + 1];
        for (int i = 0; i < n; i++) items[i] = urlHist.get(i);
        items[n] = "清空历史记录（" + n + "）";
        for (int i = 0; i < n; i++) items[i] = shortUrl(urlHist.get(i));
        popListBelow(urlBar, "最近打开的网址", items, -1, new PickCb() {
            public void pick(int w) {
                if (w < 0) return;
                if (w == n) { confirmClearUrlHist(); return; }
                if (w >= n) return;
                String u = urlHist.get(w);
                apiSetUrl(u);
                go(u);
            }
        });
    }

    /* 历史卡片行高固定 33dp，超长网址会折行被裁掉：显示时中段省略，跳转仍用完整地址 */
    private String shortUrl(String u) {
        if (u == null) return "";
        if (u.length() <= 56) return u;
        return u.substring(0, 30) + "…" + u.substring(u.length() - 22);
    }

    /* 清空地址栏历史：二次确认，避免误触把常用站点全抹掉 */
    private void confirmClearUrlHist() {
        String[] items = { "确定清空 " + urlHist.size() + " 条历史", "取消" };
        popListBelow(urlBar, "清空后不可恢复", items, -1, new PickCb() {
            public void pick(int w) {
                if (w != 0) return;
                urlHist.clear();
                try { getSharedPreferences("ab", MODE_PRIVATE).edit().remove("url_hist").apply(); } catch (Throwable ignored) { }
                Toast.makeText(MainActivity.this, "地址栏历史已清空", Toast.LENGTH_SHORT).show();
                logMsg("（地址栏）历史记录已清空");
            }
        });
    }

    /* 站内搜索（清单 T038）：把关键词限定在当前站点里搜，省得从首页一层层点进去 */
    private void searchInSite() {
        String host = "";
        try {
            String cu = web.getUrl();
            if (cu == null || cu.length() == 0) cu = curUrl;
            if (cu != null && cu.length() > 0) {
                String t = cu;
                int i = t.indexOf("://");
                if (i > 0) t = t.substring(i + 3);
                int e = t.length();
                for (int k = 0; k < t.length(); k++) {
                    char c = t.charAt(k);
                    if (c == '/' || c == '?' || c == '#') { e = k; break; }
                }
                host = t.substring(0, e);
            }
        } catch (Throwable ignored) { }
        if (host.length() == 0) {
            Toast.makeText(this, "当前还没有打开站点，先打开一个网址再用站内搜索", Toast.LENGTH_SHORT).show();
            return;
        }
        String kw = urlBar.getText() == null ? "" : urlBar.getText().toString().trim();
        /* 地址栏里还是网址本身时，退回剪贴板里的文字当关键词 */
        if (kw.length() == 0 || kw.contains("://") || looksUrl(kw)) {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                String cb = cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0
                        ? "" : String.valueOf(cm.getPrimaryClip().getItemAt(0).getText()).trim();
                if (cb.length() > 0 && !cb.contains("://")) kw = cb;
            } catch (Throwable ignored) { }
        }
        if (kw.length() == 0 || kw.contains("://") || looksUrl(kw)) {
            Toast.makeText(this, "先在地址栏输入要说搜索的关键词，再来点「在本站搜索」", Toast.LENGTH_LONG).show();
            return;
        }
        String q = "site:" + host + " " + kw;
        logMsg("（站内搜索）" + q);
        urlBar.clearFocus();
        hideKb();
        web.loadUrl("https://www.baidu.com/s?wd=" + Uri.encode(q));
    }

    private void saveData() {
        if (data == null) data = ScriptStore.load(this);
        try { data.put("steps", steps); } catch (Exception ignored) { }
        ScriptStore.save(this, data);
    }

    /** 当前列表若与某个已保存脚本文件内容完全一致，返回该脚本包名，否则返回空串 */
    private String currentSavedName() {
        try {
            if (steps == null || steps.length() == 0) return "";
            String nm = getSharedPreferences("ab_ui", 0).getString("script_name", "");
            if (nm.length() == 0) return "";
            File f = new File(scriptDir(), nm);
            if (!f.exists()) return "";
            String disk = ScriptStore.unwrapPack(readFileText(f));
            if (disk == null) return "";
            disk = disk.trim();
            String now = ScriptStore.toOriginalText(data).trim();
            return disk.equals(now) ? nm : "";
        } catch (Throwable t) {
            return "";
        }
    }

    /** 面板顶部把「执行前 / 失败后」设置的脚本集显示出来，没设置就隐藏 */
    private void bindGlobalScripts() {
        showGlobalSet(glPre, "执行前：", data.optJSONArray("preSteps"));
        showGlobalSet(glFail, "失败后：", data.optJSONArray("failSteps"));
    }

    private void showGlobalSet(TextView tv, String prefix, JSONArray arr) {
        if (tv == null) return;
        StringBuilder sb = new StringBuilder();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String nm = o.optString("script_name", o.optString("param", "")).trim();
                if (nm.length() == 0) continue;
                if (sb.length() > 0) sb.append("、");
                sb.append(nm.replace("自写 · ", ""));
            }
        }
        if (sb.length() == 0) {
            tv.setVisibility(View.GONE);
        } else {
            tv.setText(prefix + sb.toString());
            tv.setVisibility(View.VISIBLE);
        }
    }

    private TextView stepEmptyView;

    /** 列表为空时给一句明确的操作指引，不让面板中间空一块 */
    private void updateStepEmpty() {
        if (stepList == null) return;
        ViewGroup par = (ViewGroup) stepList.getParent();
        if (par == null) return;
        if (stepEmptyView == null) {
            TextView t = new TextView(this);
            t.setText("还没有脚本\n点下方「添加」选类型，或点「录制」在网页上点一遍");
            t.setTextSize(11.5f);
            t.setTextColor(0xFF7C8695);
            t.setGravity(Gravity.CENTER);
            t.setLineSpacing(dp(3), 1f);
            int at = par.indexOfChild(stepList);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
            par.addView(t, at + 1, lp);
            stepEmptyView = t;
        }
        int vis = steps.length() == 0 && !running ? View.VISIBLE : View.GONE;
        stepEmptyView.setVisibility(vis);
        stepList.setVisibility(steps.length() == 0 && !running ? View.GONE : View.VISIBLE);
    }

    private void refreshAll() {
      try {
        // failIdx / doneSet / failReason 不在这里清：它们要一直留到下一次执行或下次改动脚本，
        // 否则一轮刚失败，收尾一刷新红色标记和 ✓ 就全没了
        if (markSteps != steps.length()) {
            // 列表增删了步骤，旧的勾/红对不上号了，这时候才清
            failIdx = -1;
            failReason = "";
            doneSet.clear();
            markSteps = steps.length();
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        if (selMode) {
            stepCount.setText("已选 " + selSet.size() + " 步 · 点此删除");
            stepCount.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (selMode) confirmDelSel();
                }
            });
        } else {
            stepCount.setOnClickListener(null);
        }
        int loopN = data.optInt("loop", 1);
        boolean lgN = data.optInt("logic", 0) == 1;
        if (!selMode)
            stepCount.setText("共 " + steps.length() + " 步 · 循环 "
                    + (lgN && loopN <= 1 ? "不限" : String.valueOf(Math.max(1, loopN))) + " 轮");
        if (scriptTitle != null) {
            String saved = currentSavedName();
            scriptTitle.setText(saved.length() > 0 ? displayScriptName(saved) : "脚本列表");
            try { if (!running) stepList.setSelection(0); } catch (Throwable ignored) { }
        }
        try { updateStepEmpty(); } catch (Throwable ignored) { }
        String[] units = { "毫秒", "秒", "分钟" };
        glDelay.setText(data.optInt("delay", 1500) + units[Math.max(0, Math.min(2, data.optInt("delayUnit", 0)))]);
        glLoop.setText(data.optInt("loop", 1) == 0 ? "无限" : String.valueOf(data.optInt("loop", 1)));
        bindGlobalScripts();
      } catch (Throwable t) {
        logMsg("（列表）刷新异常：" + t);
      }
    }

    /** 面板标题里不再显示 .zds 后缀，长名字交给两行小字显示 */
    private String displayScriptName(String nm) {
        if (nm == null) return "";
        return nm.replaceAll("(?i)\\.zds$", "").trim();
    }

    /* ---------------- 执行引擎（4.14.86 多窗口并发） ---------------- */

    private RunCtx ctxOf(int win) {
        winStore.ensure();
        if (win < 0 || win >= winStore.size()) return null;
        long wid = winStore.widAt(win);
        if (wid <= 0L) return null;
        return runCtxs.get(Long.valueOf(wid));
    }

    private RunCtx ctxByWid(long wid) {
        if (wid <= 0L) return null;
        return runCtxs.get(Long.valueOf(wid));
    }

    private RunCtx ctxOf(WebView v) {
        if (v == null) return null;
        for (RunCtx c : runCtxs.values()) {
            if (c != null && c.wv == v) return c;
        }
        return null;
    }

    private boolean anyRunning() {
        for (RunCtx c : runCtxs.values()) {
            if (c != null && c.running) return true;
        }
        return false;
    }

    private RunCtx displayCtx() {
        RunCtx c = ctxOf(tabCur);
        if (c != null) return c;
        for (RunCtx x : runCtxs.values()) if (x != null && x.running) return x;
        return null;
    }


    /** 把某窗运行状态装进旧的全局字段，让既有 1.7 万行执行代码原样工作 */
    private void enterCtx(RunCtx c) {
        if (c == null) return;
        activeCtx = c;
        web = c.wv;
        runSteps = c.runSteps;
        runIdx = c.idx;
        runLoopDone = c.loopDone;
        paused = c.paused;
        stepPending = c.stepPending;
        waitingPage = c.waitingPage;
        stepRepDone = c.stepRepDone;
        stepRuns = c.stepRuns;
        repLeft = c.repLeft;
        doneSet = c.doneSet;
        hlIdx = c.hlIdx;
        failIdx = c.failIdx;
        failReason = c.failReason;
        failLines = c.failLines;
        failCount = c.failCount;
        navTimeouts = c.navTimeouts;
        okRound = c.okRound;
        failRound = c.failRound;
        skippedSteps = c.skippedSteps;
        singleMode = c.singleMode;
        failPhaseDone = c.failPhaseDone;
        markSteps = c.markSteps;
        runStartMs = c.runStartMs;
        roundStartMs = c.roundStartMs;
        loadAt = c.loadAt;
        token = c.scriptToken;
        stepTok = c.stepTok;
        curUrl = c.url;
        running = c.running;
    }

    /** 把全局字段写回某窗上下文 */
    private void saveCtx(RunCtx c) {
        if (c == null) return;
        c.wv = web;
        c.runSteps = runSteps;
        c.idx = runIdx;
        c.loopDone = runLoopDone;
        c.paused = paused;
        c.stepPending = stepPending;
        c.waitingPage = waitingPage;
        c.stepRepDone = stepRepDone;
        c.stepRuns = stepRuns;
        c.repLeft = repLeft;
        c.doneSet = doneSet;
        c.hlIdx = hlIdx;
        c.failIdx = failIdx;
        c.failReason = failReason;
        c.failLines = failLines;
        c.failCount = failCount;
        c.navTimeouts = navTimeouts;
        c.okRound = okRound;
        c.failRound = failRound;
        c.skippedSteps = skippedSteps;
        c.singleMode = singleMode;
        c.failPhaseDone = failPhaseDone;
        c.markSteps = markSteps;
        c.runStartMs = runStartMs;
        c.roundStartMs = roundStartMs;
        c.loadAt = loadAt;
        c.scriptToken = token;
        c.stepTok = stepTok;
        c.url = curUrl;
        c.running = running;
    }

    /** 退出某窗执行：写回状态，恢复界面当前窗口，避免后台动作把前台 UI 带走 */
    private void leaveCtx(RunCtx c) {
        if (c != null && !c.ended) saveCtx(c);
        if (activeCtx == c) activeCtx = null;
        if (c.running) {
            running = true;
        } else {
            running = anyRunning();
        }
        RunCtx cur = ctxOf(tabCur);
        paused = cur != null && cur.paused;
        if (tabCur >= 0 && tabCur < winStore.webs.size() && winStore.webs.get(tabCur) != null) {
            web = winStore.webs.get(tabCur);
            if (tabCur < winStore.urls.size()) curUrl = winStore.urls.get(tabCur);
        }
        try { applyRunUI(); } catch (Throwable ignored) { }
    }

    /** 异步回调里重新进入某窗上下文：所有旧的 web/runIdx 代码就能作用到正确的 WebView */
    private void advance(RunCtx c) {
        if (c == null) { advance(); return; }
        enterCtx(c);
        try { advance(); } finally { leaveCtx(c); }
    }

    private void finishRun(RunCtx c, String msg) {
        if (c == null) { finishRun(msg); return; }
        enterCtx(c);
        try { finishRun(msg); } finally { leaveCtx(c); }
    }

    private void stopRun(RunCtx c, String why) {
        if (c == null) { stopRun(why); return; }
        enterCtx(c);
        try { stopRun(why); } finally { leaveCtx(c); }
    }

    /** 当前窗口真正在跑的那份脚本配置；绑定脚本的循环/延迟/变量不能被主脚本串掉 */
    private JSONObject cfg() {
        RunCtx c = activeCtx;
        return c != null && c.scriptData != null ? c.scriptData : data;
    }

    /** 「执行每个脚本前执行」= 每一步前面垫一层前置脚本，展平成一个执行计划 */
    private void buildRunPlan(RunCtx c) {
        JSONArray src = c != null && c.scriptSteps != null ? c.scriptSteps : steps;
        JSONObject cfg = c != null && c.scriptData != null ? c.scriptData : data;
        runSteps = new JSONArray();
        JSONArray pre = cfg == null ? null : cfg.optJSONArray("preSteps");
        for (int i = 0; i < src.length(); i++) {
            if (pre != null) {
                for (int k = 0; k < pre.length(); k++) {
                    JSONObject o = pre.optJSONObject(k);
                    if (o != null) runSteps.put(o);
                }
            }
            JSONObject o = src.optJSONObject(i);
            if (o != null) runSteps.put(o);
        }
        if (runSteps.length() == 0) runSteps = src;
        if (c != null) c.runSteps = runSteps;
    }

    private void schedRun(long d, final Runnable r) {
        final RunCtx c = activeCtx;
        if (c == null) return;
        c.stepTok++;
        if (activeCtx == c) stepTok = c.stepTok;
        final int my = c.stepTok;
        final long wid = c.wid;
        final int d0 = (int) Math.max(0, d);
        ui.postDelayed(new Runnable() {
            public void run() {
                /* 用稳定 wid 找上下文：排序/关窗只改下标，不会把这一步派到别的窗口 */
                RunCtx cur = ctxByWid(wid);
                if (cur == null || !cur.running || cur.stepTok != my) return;
                enterCtx(cur);
                try { r.run(); } finally { leaveCtx(cur); }
            }
        }, d0);
    }

    private void schedStep(long d) {
        final RunCtx c = activeCtx;
        schedRun(d, new Runnable() { public void run() { doStep(); } });
    }

    private void applyRunUI() {
        TextView run = (TextView) findViewById(R.id.btn_run);
        TextView add = (TextView) findViewById(R.id.btn_add);
        View load = findViewById(R.id.btn_load);
        boolean any = anyRunning();
        RunCtx cur = ctxOf(tabCur);
        boolean curRunning = cur != null && cur.running;
        boolean curPaused = cur != null && cur.paused;
        if (run != null) run.setText(!curRunning ? (any ? "其他窗口运行中" : "执行") : (curPaused ? "继续" : "暂停"));
        if (add != null) add.setText(any ? "停止" : "添加");
        if (load != null) load.setVisibility(any ? View.GONE : View.VISIBLE);
    }

    private void setHl(int i) {
        if (hlIdx == i) return;
        if (running && hlIdx >= 0 && i != hlIdx && hlIdx < steps.length()) doneSet.add(hlIdx);
        hlIdx = i;
        try { if (adapter != null) adapter.notifyDataSetChanged(); } catch (Throwable ignored) { }
        try {
            if (running && stepList != null && i >= 0) {
                int first = stepList.getFirstVisiblePosition(), last = stepList.getLastVisiblePosition();
                boolean need = i < first || i > last;
                View ch = i >= first ? stepList.getChildAt(i - first) : null;
                // 行只露一半也算看不见：用真实 top/bottom 判断，避免高亮行卡在屏幕边缘不动
                if (!need && ch != null) {
                    need = ch.getTop() < stepList.getPaddingTop()
                            || ch.getBottom() > stepList.getHeight() - stepList.getPaddingBottom();
                }
                if (need) {
                    int to = i - 2;
                    if (to < 0) to = 0;
                    if (to >= steps.length()) to = steps.length() - 1;
                    stepList.smoothScrollToPositionFromTop(to, 0, 260);
                }
            }
        } catch (Throwable ignored) { }
    }

    private int matchHlIdx(JSONObject s) {
        if (s == null) return -1;
        for (int i = 0; i < steps.length(); i++) {
            if (steps.optJSONObject(i) == s) return i;
        }
        return -1;
    }

    /** 失败过的步骤都标红：不是只记最后一次，前面失败的也不能“变回正常”。 */
    private boolean isFailStep(int pos) {
        if (pos < 0) return false;
        if (pos == failIdx) return true;
        return failLines != null && failLines.contains(String.valueOf(pos + 1));
    }

    private void clearHl() {
        if (hlIdx == -1) return;
        hlIdx = -1;
        try { if (adapter != null) adapter.notifyDataSetChanged(); } catch (Throwable ignored) { }
    }

    private void startRun() {
        if (batchMode) {
            Toast.makeText(this, "批量任务正在跑：先在多窗口菜单里停止批量，再单独执行", Toast.LENGTH_SHORT).show();
            return;
        }
        if (steps.length() == 0) {
            Toast.makeText(this, "脚本列表是空的：点「＋添加」或开启「录制」生成脚本", Toast.LENGTH_SHORT).show();
            return;
        }
        String curU = null;
        try { curU = web == null ? null : web.getUrl(); } catch (Throwable ignored) { }
        if (curU == null || curU.length() == 0 || curU.startsWith("about:")) {
            Toast.makeText(this, "当前还是空白页：先在上方地址栏输入网址并打开，再点「执行」", Toast.LENGTH_LONG).show();
            logMsg("（提示）当前是空白页，未开始执行");
            return;
        }
        int disCnt = 0;
        for (int i = 0; i < steps.length(); i++) {
            JSONObject o = steps.optJSONObject(i);
            if (o == null || o.optBoolean("disabled", false) || o.optBoolean("off", false)) disCnt++;
        }
        if (disCnt >= steps.length()) {
            Toast.makeText(this, "当前 " + steps.length() + " 步全被禁用或「控制脚本开关」关闭，执行会全部跳过；先长按某一步选「启用」", Toast.LENGTH_LONG).show();
        }
        if (steps.length() > 200) {
            logMsg("（提示）本脚本共 " + steps.length() + " 步，数量偏多，执行会比较慢，已照常开始");
        }
        RunCtx old = ctxOf(tabCur);
        if (old != null && old.running) {
            Toast.makeText(this, "窗口" + (tabCur + 1) + " 正在执行，先暂停/停止这个窗口再重新开始", Toast.LENGTH_SHORT).show();
            logMsg("窗口" + (tabCur + 1) + " 正在执行，先暂停/停止这个窗口再重新开始");
            return;
        }
        startWindowRun(tabCur, steps, data, false, 0);
    }

    /** 为一个窗口建立 RunCtx；页面没到目标地址就先加载，onPageFinished 后自动起跑 */
    private boolean startWindowRun(int win, JSONArray src, JSONObject cfg, boolean batch, int order) {
        if (win < 0 || win >= winStore.urls.size()) return false;
        RunCtx existed = ctxOf(win);
        if (existed != null && existed.running) return false;
        WebView wv = ensureWin(win);
        if (wv == null) return false;
        RunCtx c = new RunCtx();
        c.win = win;
        c.wid = winStore.widAt(win);
        c.wv = wv;
        c.batch = batch;
        c.batchOrder = order;
        c.scriptSteps = src == null ? steps : src;
        c.scriptData = cfg == null ? data : cfg;
        c.url = winStore.urls.get(win);
        if (win < winStore.titles.size()) c.name = winStore.titles.get(win);
        c.runSteps = null;
        runCtxs.put(Long.valueOf(c.wid), c);
        String target = c.url;
        String now = null;
        try { now = wv.getUrl(); } catch (Throwable ignored) { }
        int prog = 100;
        try { prog = wv.getProgress(); } catch (Throwable ignored) { }
        boolean needLoad = target != null && target.length() > 0 && !target.equals(now);
        if (needLoad) {
            c.startAfterLoad = true;
            try { wv.loadUrl(target); } catch (Throwable ignored) { }
            logMsg("〔窗口" + (win + 1) + "〕等待页面加载后启动脚本");
        } else if (prog < 100 && now != null && !now.startsWith("about:")) {
            c.startAfterLoad = true;
            logMsg("〔窗口" + (win + 1) + "〕页面仍在加载，完成后启动脚本");
        } else {
            beginCtx(c);
        }
        if (c.startAfterLoad) {
            final long wid = c.wid;
            ui.postDelayed(new Runnable() {
                public void run() {
                    RunCtx nowC = ctxByWid(wid);
                    if (nowC == c && c.startAfterLoad && !c.running && !c.ended) {
                        logMsg("〔窗口" + (win + 1) + "〕页面 20 秒未回调完成，强制启动脚本");
                        beginCtx(c);
                    }
                }
            }, 20000);
        }
        return true;
    }

    /** 真正开始一个 RunCtx：把该窗状态装进全局字段，初始化后按自己的令牌调度 */
    private void beginCtx(RunCtx c) {
        if (c == null || c.ended) return;
        c.startAfterLoad = false;
        enterCtx(c);
        try {
            c.running = true;
            running = true;
            failIdx = -1;
            failReason = "";
            doneSet.clear();
            markSteps = c.scriptSteps == null ? 0 : c.scriptSteps.length();
            failLines.clear();
            runStartMs = System.currentTimeMillis();
            paused = false;
            runIdx = 0;
            runLoopDone = 0;
            roundStartMs = runStartMs;
            failCount = 0;
            navTimeouts = 0;
            failPhaseDone = false;
            singleMode = false;
            stepRepDone = 0;
            repLeft.clear();
            stepRuns.clear();
            stepPending = false;
            waitingPage = false;
            skippedSteps = 0;
            try { web.getSettings().setCacheMode(WebSettings.LOAD_DEFAULT); } catch (Throwable ignored) { }
            buildRunPlan(c);
            injectBridge();
            try { web.evaluateJavascript("window.__AB_STOP=false;window.__AB_PAUSE=false;", null); } catch (Throwable ignored) { }
            try { new File(getFilesDir(), "run_marker").createNewFile(); } catch (Throwable ignored) { }
            try {
                int lp = c.scriptData == null ? 1 : c.scriptData.optInt("loop", 1);
                boolean lg = c.scriptData != null && c.scriptData.optInt("logic", 0) == 1;
                logMsg("▶ 窗口" + (c.win + 1) + " 开始执行：共 " + (c.scriptSteps == null ? 0 : c.scriptSteps.length()) + " 步"
                        + (lg ? ("，成功后从头开始，循环 " + (lp > 1 ? lp + " 轮" : "无限")) : ("，循环 " + Math.max(1, lp) + " 轮")));
            } catch (Throwable ignored) { }
            if (c.win == tabCur) {
                try {
                    android.view.inputmethod.InputMethodManager im =
                            (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                    im.hideSoftInputFromWindow(web.getWindowToken(), 0);
                    im.hideSoftInputFromWindow(urlBar.getWindowToken(), 0);
                    urlBar.clearFocus();
                    web.requestFocus();
                } catch (Throwable ignored) { }
            }
            applyRunUI();
            syncWakeLock();
            schedStep(350);
        } finally {
            leaveCtx(c);
        }
    }

    private void doStep() {
        if (!running) return;
        if (paused) {
            schedStep(400);
            return;
        }
        if (runSteps == null) buildRunPlan(activeCtx);
        if (runIdx >= runSteps.length()) {
            if (singleMode) {
                finishRun(failIdx >= 0 ? "试跑完成，这一步失败" : "试跑完成，这一步成功");
                return;
            }
            JSONArray failBox = cfg().optJSONArray("failSteps");
            if (!failPhaseDone && failBox != null && failBox.length() > 0
                    && steps.length() > 0 && failRound > 0 && okRound == 0) {
                failPhaseDone = true;
                runIdx = 0;
                runSteps = failBox;
                repLeft.clear();
                stepRepDone = 0;
                hlIdx = -1;
                logMsg("—— 所有脚本均执行失败，开始执行失败后脚本 ——");
                schedStep(200);
                return;
            }
            // 失败后脚本跑完就收尾，别再当成「新的一轮」去计轮数（原来会多算一轮，循环次数还可能提前满）
            if (failPhaseDone && failBox != null && runSteps == failBox) {
                finishRun("脚本执行结束（全部脚本均失败，失败后脚本已执行完）");
                return;
            }
            try {
                long rs = roundStartMs > 0 ? roundStartMs : runStartMs;
                long sec = rs > 0 ? Math.max(1, (System.currentTimeMillis() - rs) / 1000) : 0;
                if (sec > 0) logMsg("—— 第 " + Math.max(1, runLoopDone) + " 轮完成，用时 " + sec + " 秒 ——");
            } catch (Throwable ignored) { }
            roundStartMs = System.currentTimeMillis();
            runLoopDone++;
            failRound = 0;
            okRound = 0;
            int loop = cfg().optInt("loop", 1);
            boolean logicLoop = cfg().optInt("logic", 0) == 1;
            // 顺序模式：跑满「循环次数」就结束；「成功后从头开始」：循环次数 >1 时按它跑满轮数，≤1 视为一直循环
            int rounds = logicLoop ? (loop > 1 ? loop : 0) : Math.max(1, loop);
            if (rounds > 0 && runLoopDone >= rounds) {
                finishRun("脚本执行结束" + (failCount > 0 ? "（累计失败 " + failCount + " 次）" : "")
                        + (logicLoop ? "（成功后从头开始，已跑满 " + rounds + " 轮）" : ""));
                return;
            }
            if (logicLoop) {
                logMsg("—— 成功后从头开始（" + (rounds > 0 ? "按「循环次数」跑满 " + rounds + " 轮" : "循环次数≤1，会一直循环，点「停止」结束") + "） ——");
            }
            runIdx = 0;
            hlIdx = -1;        // 新一轮从第 1 步开始，高亮要重新点亮并滚回顶部
            repLeft.clear();   // 新一轮开始，角标恢复成设定的次数
            int lpNow = cfg().optInt("loop", 1);
            boolean lgNow = cfg().optInt("logic", 0) == 1;
            int rdNow = lgNow ? (lpNow > 1 ? lpNow : 0) : Math.max(1, lpNow);
            logMsg("—— 开始第 " + (runLoopDone + 1) + " 轮"
                    + (rdNow > 0 ? "（共 " + rdNow + " 轮）" : "（成功后从头开始，不限轮数）") + " ——");
            schedStep(0);
            return;
        }
        final JSONObject s = runSteps.optJSONObject(runIdx);
        if (s == null) {
            skippedSteps++;
            logMsg("（第 " + (runIdx + 1) + " 步数据异常，已跳过）");
            runIdx++;
            noteProgress();
            schedStep(0);
            return;
        }
        if (s.optBoolean("off", false) || s.optBoolean("disabled", false)) {
            boolean dis = s.optBoolean("disabled", false), sw = s.optBoolean("off", false);
            String why = dis && sw ? "被手动禁用且被「控制脚本开关」关闭"
                    : dis ? "被手动禁用" : "被「控制脚本开关」关闭";
            skippedSteps++;
            logMsg("（脚本 " + (runIdx + 1) + " 已" + why + "，跳过）");
            stepRepDone = 0;
            runIdx++;
            noteProgress();
            doStep();
            return;
        }
        int d = toMs(s.optInt("delay", 0));
        if (d <= 0) d = toMs(cfg().optInt("delay", 1500));
        schedRun(d, new Runnable() { public void run() { execStep(s); } });
    }

    private void execStep(final JSONObject rawStep) {
        final RunCtx self = activeCtx;
        /* 4.14.90：执行前展开全局变量，副本替换，不回写原始步骤 */
        final JSONObject s = ScriptStore.applyVars(rawStep, cfg() == null ? null : cfg().optJSONObject("vars"));
        int hlPos = matchHlIdx(s);
        setHl(hlPos);
        String stepNo = String.valueOf(hlPos >= 0 ? hlPos + 1 : runIdx + 1);
        String type = s.optString("type");
        int lim = s.optInt("limit", 0);
        if (lim > 0) {
            String k = (hlPos >= 0 ? hlPos : runIdx) + "|" + type + "|" + s.optString("param", "") + "|" + s.optString("btn", "");
            int cnt = stepRuns.containsKey(k) ? stepRuns.get(k).intValue() : 0;
            if (cnt >= lim) {
                logMsg("（第 " + stepNo + " 步已执行满 " + lim + " 次「限制执行次数」，本次跳过，不计入失败）");
                stepRepDone = 0;
                advance();
                return;
            }
            stepRuns.put(k, cnt + 1);
            try { if (adapter != null) adapter.notifyDataSetChanged(); } catch (Throwable ignored) { }
        }
        logMsg("→ 第 " + stepNo + " 步：" + ScriptStore.labelOf(type) +
                (s.optString("param", "").length() > 0 ? "「" + cut(s.optString("param"), 20) + "」" : ""));
        if (devMode) {
            /* 开发者模式：把这一步真正参与执行的字段全打出来，排查“为什么点不到/为什么过了” */
            logMsg("　　[dev] type=" + type + " param=" + cut(s.optString("param", ""), 60)
                    + " text_clicked=" + cut(s.optString("text_clicked", ""), 40)
                    + " exact=" + s.optBoolean("exact", false) + " index=" + s.optInt("index", 0)
                    + " before=" + cut(s.optString("before", ""), 20) + " after=" + cut(s.optString("after", ""), 20), false);
        }

        if (ScriptStore.T_RELOAD.equals(type)) {
            waitingPage = true;
            stepPending = true;
            web.reload();
            return;
        }
        if (ScriptStore.T_GOTO.equals(type)) {
            String u = s.optString("param", "").trim();
            waitingPage = true;
            stepPending = true;
            if (u.length() == 0) { web.loadUrl(HOME); return; }
            boolean autoScheme = false;
            if (!u.contains("://")) {
                // 本机/内网地址一律 http（自建站点多半没有 https），公网域名才补 https
                boolean lan = u.startsWith("localhost") || u.startsWith("127.")
                        || u.startsWith("192.168.") || u.startsWith("10.") || u.startsWith("172.")
                        || u.matches("[0-9]{1,3}(\\.([0-9]{1,3})){3}(:\\d+)?(/.*)?");
                u = (lan ? "http://" : "https://") + u;
                autoScheme = true;
            }
            logMsg("（进入网址）" + cut(u, 70) + (autoScheme ? "（自动补协议）" : ""));
            web.loadUrl(u);
            return;
        }
        if (ScriptStore.T_BACK.equals(type)) {
            waitingPage = true;
            stepPending = true;
            if (web.canGoBack()) web.goBack();
            else { waitingPage = false; stepPending = false; advance(); }
            return;
        }

        if (ScriptStore.T_FORWARD.equals(type)) {
            waitingPage = true;
            stepPending = true;
            if (web.canGoForward()) web.goForward();
            else { waitingPage = false; stepPending = false; logMsg("没有前进页，跳过"); advance(); }
            return;
        }
        if (ScriptStore.T_BASE.equals(type)) {
            stepPending = false;
            JSONObject vars = cfg().optJSONObject("vars");
            if (vars == null) { vars = new JSONObject(); }
            String body = s.optString("param", "");
            String[] lines = body.split("\r?\n");
            int set = 0;
            for (int i = 0; i < lines.length; i++) {
                String ln = lines[i].trim();
                if (ln.length() == 0 || ln.startsWith("#")) continue;
                int p = ln.indexOf('=');
                if (p <= 0) continue;
                try {
                    vars.put(ln.substring(0, p).trim(), ln.substring(p + 1).trim());
                    set++;
                } catch (Exception ignored) { }
            }
            try {
                if (vars.length() == 0) data.remove("vars");
                else data.put("vars", vars);
            } catch (Exception ignored) { }
            saveData();
            logMsg("（设置全局变量）写入 " + set + " 项，当前共 " + vars.length() + " 项");
            advance();
            return;
        }
        if (ScriptStore.T_NOTICE.equals(type)) {
            stepPending = false;
            notifyBar(s.optString("content", "脚本提醒"));
            advance();
            return;
        }
        if (ScriptStore.T_PAUSE.equals(type)) {
            stepPending = false;
            paused = true;
            logMsg("⏸ 脚本执行到「脚本暂停」，已暂停");
            if (s.optBoolean("finish_notice", false)) notifyBar("脚本已暂停");
            advance();
            return;
        }
        if (ScriptStore.T_STOP.equals(type)) {
            stepPending = false;
            if (s.optBoolean("finish_notice", false)) notifyBar("脚本已停止");
            stopRun("脚本执行到「脚本停止」");
            return;
        }
        if (ScriptStore.T_SCRIPT_INFO.equals(type)) {
            stepPending = false;
            logMsg("（脚本说明）" + s.optString("info", s.optString("param", "")));
            advance();
            return;
        }
        if (ScriptStore.T_CONTROL.equals(type)) {
            stepPending = false;
            String rawSn = s.optString("script_sn", s.optString("param", "")).trim();
            String fix = s.optString("fix_to", "").trim();
            boolean off = !("开".equals(fix) || "打开".equals(fix) || "启用".equals(fix)
                    || "1".equals(fix) || "true".equalsIgnoreCase(fix) || "是".equals(fix));
            JSONArray target = activeCtx != null && activeCtx.scriptSteps != null ? activeCtx.scriptSteps : steps;
            java.util.ArrayList<Integer> nums = new java.util.ArrayList<Integer>();
            for (String one : rawSn.split("[\\s,，、;；]+")) {
                if (one.length() == 0) continue;
                try { nums.add(Integer.valueOf(Integer.parseInt(one))); } catch (Exception ignored) { }
            }
            int changed = 0;
            if (nums.isEmpty()) {
                logMsg("（控制脚本开关）没填脚本序号，未做任何改动");
            } else {
                for (int k = 0; k < nums.size(); k++) {
                    int sn = nums.get(k).intValue();
                    if (sn <= 0 || sn > target.length()) continue;
                    JSONObject t2 = target.optJSONObject(sn - 1);
                    if (t2 != null) {
                        try { t2.put("off", off); changed++; } catch (Exception ignored) { }
                    }
                }
                if (target == steps) saveData();
                StringBuilder names = new StringBuilder();
                for (int k = 0; k < nums.size(); k++) {
                    if (k > 0) names.append('、');
                    names.append(nums.get(k));
                }
                logMsg("（控制脚本开关）脚本 " + names + (changed > 0 ? " 已" + (off ? "关闭" : "打开") : " 没有可改的项"));
            }
            advance();
            return;
        }
        if (ScriptStore.T_RESET_LIMIT.equals(type)) {
            stepPending = false;
            /* 真正管限次的是 stepRuns（键=步骤+参数），原来只写 data.limitCount，
               那个 key 全工程没有任何读取方，等于「重置」按钮什么也没做。 */
            int n = stepRuns == null ? 0 : stepRuns.size();
            if (stepRuns != null) stepRuns.clear();
            try { cfg().remove("limitCount"); } catch (Exception ignored) { }
            logMsg("（重置限制次数）已清零 " + n + " 条步骤限次计数");
            advance();
            return;
        }
        if (ScriptStore.T_JS.equals(type)) {
            String code = s.optString("code", s.optString("param", ""));
            stepPending = false;
            logMsg("（执行JavaScript）" + cut(code, 30));
            /* 用户代码当字符串参数传入再 eval：代码里含未闭合引号、模板串或 </script> 都不会把外层 JS 拼成语法错 */
            web.evaluateJavascript("(function(c){try{(0,eval)(c);}catch(e){}})(" + JSONObject.quote(code) + ");", null);
            advance();
            return;
        }
        if (ScriptStore.T_RAND_SLEEP.equals(type)) {
            int lo = 500, hi = 3000;
            try { lo = Integer.parseInt(s.optString("min_ms", "500").trim()); } catch (Exception ignored) { }
            try { hi = Integer.parseInt(s.optString("max_ms", "3000").trim()); } catch (Exception ignored) { }
            if (hi < lo) { int t = lo; lo = hi; hi = t; }
            final int ms = lo + (hi <= lo ? 0 : (int) (Math.random() * (hi - lo)));
            stepPending = true;
            logMsg("（随机延时）" + ms + " 毫秒");
            final int sleepTok = stepTok;
            ui.postDelayed(new Runnable() {
                public void run() {
                    /* 停止或令牌已变（暂停/继续/换步）时丢弃本次回调，否则“已停止还往下走一步” */
                    if (self == null || !self.running || sleepTok != self.stepTok) return;
                    stepPending = false;
                    advance(self);
                }
            }, ms);
            return;
        }
        if (ScriptStore.T_CLOSE_WIN.equals(type)) {
            stepPending = false;
            RunCtx closer = activeCtx;
            int closeWin = closer != null ? closer.win : tabCur;
            if (winStore.urls.size() > 1) {
                String cnm = closer != null ? closer.name : tabHost(curUrl);
                /* 先把运行上下文正常收尾，再删窗口：反过来的话 activeCtx 还指向已销毁的 WebView */
                if (closer != null) finishRun("已关闭脚本窗口");
                removeWindowAt(closeWin);
                logMsg("（关闭窗口）窗口" + (closeWin + 1) + " · " + cnm + "，剩 " + winStore.urls.size() + " 个");
                if (closer != null) return;
            } else {
                logMsg("（关闭当前窗口）只剩一个窗口，跳过");
            }
            advance();
            return;
        }
        if (ScriptStore.T_CLIP.equals(type)) {
            stepPending = false;
            String tx = s.optString("content", s.optString("param", ""));
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("ab", tx));
            logMsg("（复制到剪贴板）" + cut(tx, 20));
            advance();
            return;
        }
        if (ScriptStore.T_NEW_WINDOW.equals(type)) {
            if (activeCtx != null && activeCtx.noSpawn) {
                stepPending = false;
                logMsg("（新建窗口）子窗口不再继续开新窗口，跳过");
                advance();
                return;
            }
            String u = s.optString("enter_site", s.optString("param", "")).trim();
            if (u.length() == 0) { stepPending = false; logMsg("（新建窗口）未填网址，跳过"); advance(); return; }
            if (!u.contains("://")) u = "https://" + u;
            int parentWin = activeCtx != null ? activeCtx.win : tabCur;
            String parentUrl = curUrl;
            String wn = s.optString("window_name", "").trim();
            int nw = winStore.add(u, wn.length() > 0 ? wn : "新窗口", "", false, true,
                    new WinCookieJar(), false);
            String ua = s.optString("window_ua", "").trim();
            java.util.HashSet<String> used = new java.util.HashSet<String>();
            for (int i = 0; i < winStore.uas.size(); i++) {
                String x = winStore.uas.get(i);
                if (x != null && x.length() > 0) used.add(x.toLowerCase());
            }
            if (ua.length() == 0 || used.contains(ua.toLowerCase())) ua = nextUniqueUa();
            winStore.uas.set(nw, ua);
            ensureWinSlots();
            WebView nv = ensureWin(nw);
            if (nv == null) {
                logMsg("〔窗口" + (nw + 1) + "〕新建 WebView 失败，这一步跳过");
                stepPending = false;
                advance();
                return;
            }
            applyWinUa(nw, nv);
            updateWinBadge();
            RunCtx child = new RunCtx();
            child.win = nw;
            child.wid = winStore.widAt(nw);
            child.wv = nv;
            child.name = wn.length() > 0 ? wn : ("窗口" + (nw + 1));
            child.url = u;
            child.proxy = s.optString("window_proxy", "").trim();
            winStore.setProxy(nw, child.proxy);
            String bind = s.optString("bund_script", "").trim();
            JSONObject bindCfg = null;
            JSONArray cs = null;
            if (bind.length() > 0) {
                bindCfg = readScriptConfig(bind);
                cs = bindCfg == null ? null : bindCfg.optJSONArray("steps");
                if (cs == null) logMsg("〔窗口" + (nw + 1) + "〕找不到绑定脚本「" + bind + "」，改用当前脚本");
            }
            if (cs == null && activeCtx != null && activeCtx.scriptSteps != null) {
                try { cs = new JSONArray(activeCtx.scriptSteps.toString()); } catch (Throwable ignored) { cs = activeCtx.scriptSteps; }
            }
            child.scriptSteps = cs;
            child.noSpawn = bind.length() == 0;
            if (bindCfg != null) {
                child.scriptData = bindCfg;
            } else {
                try { child.scriptData = activeCtx == null || activeCtx.scriptData == null ? data : new JSONObject(activeCtx.scriptData.toString()); }
                catch (Throwable ignored) { child.scriptData = data; }
            }
            boolean runNow = s.optBoolean("run_now", true);
            child.startAfterLoad = runNow;
            child.running = false;
            /* 先把 RunCtx 注册好再 loadUrl：否则首屏请求拿不到本窗代理，
               页面极快完成时 onPageFinished 也找不到上下文，绑定脚本永远不会自动开跑。 */
            runCtxs.put(Long.valueOf(child.wid), child);
            try { nv.loadUrl(u); } catch (Throwable ignored) { }
            if (parentUrl != null && parentUrl.length() > 0) recordTab(parentUrl);
            logMsg("（新建窗口）第 " + (nw + 1) + " 个窗口 → " + u
                    + (child.proxy.length() > 0 ? " · 代理 " + child.proxy : "")
                    + (bind.length() > 0 ? " · 绑定「" + bind + "」" : "")
                    + (runNow ? " · 加载完成后自动执行" : " · 仅建窗不执行"));
            stepPending = false;
            advance();
            return;
        }
        if (ScriptStore.T_RUN_LOCAL.equals(type)) {
            stepPending = false;
            JSONArray sub = readScriptSteps(s.optString("script_name", s.optString("param", "")).trim());
            if (sub == null) { logMsg("⚠ 找不到本地脚本集「" + s.optString("param", "") + "」"); advance(); return; }
            insertAfterCurrent(sub);
            logMsg("↳ 插入执行本地脚本集（" + sub.length() + " 步）");
            advance();
            return;
        }
        if (ScriptStore.T_CHANGE_SCRIPT.equals(type)) {
            stepPending = false;
            JSONArray sub = readScriptSteps(s.optString("script_name", s.optString("param", "")).trim());
            if (sub == null) { logMsg("⚠ 找不到要替换的脚本集「" + s.optString("param", "") + "」"); advance(); return; }
            runSteps = sub;
            runIdx = -1;
            failPhaseDone = false;
            logMsg("⇄ 脚本替换，改为执行「" + s.optString("param", "") + "」共 " + sub.length() + " 步");
            advance();
            return;
        }
        if (ScriptStore.T_RUN_PLUGIN.equals(type)) {
            stepPending = false;
            runPlugin(s.optString("plugin", s.optString("param", "")));
            return;
        }
        if (ScriptStore.T_CAPTCHA.equals(type)) {
            stepPending = false;
            paused = true;
            capAttempt = 0;
            final JSONObject fs = s;
            final boolean autoIdx = !s.has("appear_num_input") && !s.has("appear_num");
            final String inB = s.optString("in_behind", "").trim();
            final String inA = s.optString("in_before", "").trim();
            int idx0 = 1;
            try { idx0 = Integer.parseInt(s.optString("appear_num_input", s.optString("appear_num", "1")).trim()); } catch (Exception ignored) { }
            if (!autoIdx) {
                if (inB.length() == 0 && inA.length() == 0) {
                    solveCaptcha(fs, idx0);
                    return;
                }
                final int req = idx0;
                final int myR = ++token;
                web.evaluateJavascript("(window.__AB_capRange?window.__AB_capRange("
                        + JSONObject.quote(inB) + "," + JSONObject.quote(inA) + "," + req + "):0)",
                        new android.webkit.ValueCallback<String>() {
                            public void onReceiveValue(String val) {
                                if (self == null || !self.running || token != myR) return;
                                enterCtx(self);
                                try {
                                    int n = 0;
                                    try { n = Integer.parseInt(String.valueOf(val).replace("\"", "").trim()); } catch (Exception ignored) { }
                                    int use = n > 0 ? n : req;
                                    logMsg("（验证码）按输入框范围定位 → 第 " + use + " 个" + (n > 0 ? "" : "（范围内没找到，退回默认）"));
                                    solveCaptcha(fs, use);
                                } finally {
                                    leaveCtx(self);
                                }
                            }
                        });
                return;
            }
            final int f0 = idx0;
            final int myT2 = ++token;
            web.evaluateJavascript("(window.__AB_capIndex?window.__AB_capIndex("
                    + JSONObject.quote(inB) + "," + JSONObject.quote(inA) + "):0)",
                    new android.webkit.ValueCallback<String>() {
                public void onReceiveValue(String val) {
                    if (self == null || !self.running || token != myT2) return;
                    enterCtx(self);
                    try {
                        int n = 0;
                        try { n = Integer.parseInt(String.valueOf(val).replace("\"", "").trim()); } catch (Exception ignored) { }
                        int use = n > 0 ? n : f0;
                        logMsg("（验证码）自动定位输入框 → 第 " + use + " 个" + (n > 0 ? "" : "（没找到，退回默认）"));
                        solveCaptcha(fs, use);
                    } finally {
                        leaveCtx(self);
                    }
                }
            });
            return;
        }
        if (ScriptStore.T_LOGIC_TEXT.equals(type)) {
            stepPending = true;
            final int myT = ++token;
            String look = s.optString("text_appear", s.optString("param", ""));
            final String lb = s.optString("before", s.optString("text_behind", ""));
            final String la = s.optString("after", s.optString("text_before", ""));
            web.evaluateJavascript("(function(){try{"
                    + "if(window.AB&&AB.hasText)return AB.hasText(" + JSONObject.quote(look) + ","
                    + JSONObject.quote(lb) + "," + JSONObject.quote(la) + ")?'1':'0';"
                    + "var body=(document.body&&(document.body.innerText||document.body.textContent))||'';"
                    + "var t=(body||'').replace(/\\s+/g,' ');var k=" + JSONObject.quote(look) + ";"
                    + "return t.indexOf(k)>=0?'1':'0';}catch(e){return '0';}})()",
                    new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String val) {
                            if (self == null || !self.running || token != myT) return;
                            enterCtx(self);
                            try {
                                stepPending = false;
                                boolean ok = val != null && val.contains("1");
                                logMsg("（逻辑脚本-出现文字）「" + look + "」→ " + (ok ? "已出现，继续" : "未出现"));
                                runBranch(ok, s.optString("run_true", "").trim(), s.optString("run_false", "").trim(), "逻辑脚本-出现文字");
                            } finally {
                                leaveCtx(self);
                            }
                        }
                    });
            return;
        }
        if (ScriptStore.T_LOGIC_TIME.equals(type)) {
            stepPending = false;
            String set = s.optString("set_time", s.optString("param", "")).trim();
            boolean pass = timePassed(set);
            logMsg("（逻辑脚本-时间对比）设定 " + set + " → " + (pass ? "已到时间，继续" : "未到时间"));
            runBranch(pass, s.optString("run_true", "").trim(), s.optString("run_false", "").trim(), "逻辑脚本-时间对比");
            return;
        }
        if (ScriptStore.T_LOGIC_NUM.equals(type)) {
            final int my2 = ++token;
            stepPending = true;
            final String judge = s.optString("compare_num_judge", "0");
            final int pos2 = s.optInt("compare_num_judge_pos", 0);
            final String marker = s.optString("text_behind", s.optString("before", ""));
            final String beforeTxt = s.optString("text_before", s.optString("after", ""));
            final int numIdx = s.optInt("appear_num", s.optInt("多个筛选", 0));
            /* 原来把「数值判断」的目标值当成了检索定位文字，页面里基本不可能出现“5”，
               AB.readNum 永远返回空；空又被解析成 0，于是 0<5 永远成立。必须用「在...之后」定位。 */
            web.evaluateJavascript("(function(){try{return String(AB.readNum("
                    + JSONObject.quote(marker) + "," + numIdx + "," + JSONObject.quote(beforeTxt)
                    + "));}catch(e){return 'x';}})()", new android.webkit.ValueCallback<String>() {
                public void onReceiveValue(String val) {
                    if (self == null || !self.running || token != my2) return;
                    enterCtx(self);
                    try {
                        stepPending = false;
                        String v = val == null ? "" : val.replace("\"", "").trim();
                        boolean hasNum = v.length() > 0 && !"x".equals(v) && !"null".equalsIgnoreCase(v);
                        double got = 0, want = 0;
                        try { got = Double.parseDouble(v); } catch (Exception ignored) { hasNum = false; }
                        try { want = Double.parseDouble(judge.replaceAll("[^0-9.\\-]", "")); } catch (Exception ignored) { }
                        boolean pass = false;
                        if (hasNum) pass = pos2 == 0 ? got < want : (pos2 == 1 ? Math.abs(got - want) < 1e-9 : got > want);
                        logMsg("（逻辑脚本-数值对比）" + (marker.length() > 0 ? "「" + marker + "」之后 " : "")
                                + (hasNum ? "页面 " + v : "没找到数值") + " "
                                + (pos2 == 0 ? "<" : pos2 == 1 ? "=" : ">") + " " + want + " → " + pass);
                        runBranch(pass, s.optString("run_true", "").trim(), s.optString("run_false", "").trim(), "逻辑脚本-数值对比");
                    } finally {
                        leaveCtx(self);
                    }
                }
            });
            return;
        }

        final int my = ++token;
        stepPending = true;
        web.evaluateJavascript(Js.stepCode(s, uiFlag("form_submit", true)), null);
        ui.postDelayed(new Runnable() {
            public void run() {
                if (self != null && self.running && stepPending && token == my) {
                    stepPending = false;
                    logMsg("〔窗口" + (self.win + 1) + "〕⏱ 这一步超时，已跳过");
                    advance(self);
                }
            }
        }, 30000);
    }

    /** 验证码：按「识别条件」自动识别并写入输入框，识别不出来才退回到手动浮条 */
    private String capSrcBefore = "";

    /** 点「换一张」后等图片 src 真的变了再重认，最多等 8×300ms，避免认到旧图 */
    private void solveCaptcha(final JSONObject s, final int fillIdx) {
        final RunCtx self = activeCtx;
        final String mode = s.optString("cap_mode", "0");
        final String rule = s.optString("cap_rule", "").trim();
        final String api = s.optString("cap_api", "").trim();
        final String key = s.optString("cap_key", "").trim();
        final String anchorTxt = s.optString("text_behind", "").trim();
        final String uaSnap = web.getSettings().getUserAgentString();
        final String refSnap = curUrl == null ? "" : curUrl;
        String js = "(function(){try{var res={img:'',txt:'',src:'',w:0,h:0};"
                + "res.txt=(document.body.innerText||'').substring(0,4000);"
                + "var want=" + JSONObject.quote(anchorTxt) + ";"
                + "var nodes=document.getElementsByTagName('*');"
                + "var ai=-1;"
                + "if(want){for(var i=0;i<nodes.length;i++){var tt=(nodes[i].textContent||'');if(tt&&tt.indexOf(want)>=0&&tt.length<=want.length+10){ai=i;break;}}}"
                + "var best=-99,el=null,bw=0,bh=0;"
                + "for(var i=0;i<nodes.length;i++){var im=nodes[i];if(!im.tagName||im.tagName!=='IMG')continue;"
                + "var w=im.clientWidth||im.naturalWidth||0,h=im.clientHeight||im.naturalHeight||0;"
                + "if(w<15||w>520||h<8)continue;"
                + "var meta=((im.src||'')+' '+(im.id||'')+' '+(im.name||'')+' '+(im.alt||'')+' '+(im.title||'')).toLowerCase();"
                + "var sc=0;"
                + "if(/code|captcha|verify|vcode|rand|yzm|check/.test(meta))sc+=10;"
                + "if(h<=90)sc+=4;if(w<=280)sc+=3;if(w<=140)sc+=2;"
                + "if(ai>=0){var d=i-ai;if(d>0&&d<60)sc+=9;else if(d>0&&d<400)sc+=4;else if(d>-400)sc+=1;}"
                + "if(sc>best){best=sc;el=im;bw=w;bh=h;}}"
                + "if(el){res.src=el.src||'';res.w=bw;res.h=bh;"
                + "try{var c=document.createElement('canvas');c.width=el.naturalWidth||bw;c.height=el.naturalHeight||bh;c.getContext('2d').drawImage(el,0,0);res.img=c.toDataURL('image/png');}catch(e){}}"
                + "return JSON.stringify(res);}catch(e){return JSON.stringify({img:'',txt:'',src:'',w:0,h:0});}})()";
        web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
            public void onReceiveValue(String val) {
                String imgV = "", txtV = "", srcV = "";
                try {
                    String raw = val;
                    if (raw != null && raw.length() > 1 && raw.charAt(0) == '"') {
                        raw = new org.json.JSONTokener(raw).nextValue().toString();
                    }
                    JSONObject o = new JSONObject(raw == null ? "{}" : raw);
                    imgV = o.optString("img", "");
                    txtV = o.optString("txt", "");
                    srcV = o.optString("src", "");
                } catch (Exception ignored) { }
                final String srcUrl = srcV;
                final String img0 = imgV, txt = txtV;
                logMsg("（验证码）选用图片：" + cut(srcV.length() == 0 ? "（页面内 canvas 截取）" : srcV, 46));
                logMsg("（验证码）识别方式=" + ("1".equals(mode) ? "打码接口" : "自动识别") + " 条件=" + (rule.length() == 0 ? "默认4位" : rule));
                new Thread(new Runnable() {
                    public void run() {
                        String img = img0;
                        // 图片地址每次请求都会生成新的验证码，绝不能按地址重新取，只能用页面上这张
                        if (img.length() == 0 && srcUrl != null && srcUrl.length() > 6) {
                            String byNet = fetchImgDataUrl(srcUrl, uaSnap, refSnap);
                            if (byNet.length() > 0) img = byNet;
                        }
                        if (img.length() == 0) {
                            // 页面上根本没有验证码图：换图重试抓两次还是空，白等 2.4 秒×N，直接转手动输入
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    logMsg("（验证码）页面上没找到验证码图片，转手动输入");
                                    showCaptchaBar(fillIdx);
                                }
                            });
                            return;
                        }
                        final int[] expLenBox = {0};
                        boolean arith = isArithRule(rule);
                        String ans = arith ? calcFromText(txt, rule) : "";
                        if (ans.length() == 0 && img.length() > 0) {
                            if (api.length() > 0) {
                                String rt = ocrViaApi(api, key, rule, img);
                                if (rt != null && rt.length() > 0) {
                                    logMsg("（验证码）识别文本：" + cut(rt.replace("\n", " ").replace("\r", " "), 40));
                                    ans = extractAnswer(rt, rule);
                                    if (!validAnswer(ans, rule, arith)) ans = "";
                                    if (ans.length() == 0 && arith) ans = calcFromText(rt, rule);
                                }
                            } else {
                                logMsg("（验证码）已抓取验证码图片，走内置识别");
                                // 先用包里自带的 ddddocr 模型（离线、最准），认不出再退回字体模板比对
                                String d4 = "";
                                try {
                                    String b64x = img;
                                    int cm = b64x.indexOf(',');
                                    if (cm > 0) b64x = b64x.substring(cm + 1);
                                    byte[] rb = android.util.Base64.decode(b64x, android.util.Base64.DEFAULT);
                                    android.graphics.Bitmap capBm = android.graphics.BitmapFactory
                                            .decodeByteArray(rb, 0, rb.length);
                                    OcrDddd ocr = OcrDddd.get(MainActivity.this);
                                    if (!ocr.isReady()) logMsg("⚠ 离线模型没装好：" + ocr.getLastError());
                                    if (capBm != null) {
                                        expLenBox[0] = expectLen(rule, capBm.getWidth(), capBm.getHeight());
                                        String r1 = ocr.recognize(capBm, true);
                                        int want = expLenBox[0];
                                        if (want > 0 && r1.length() > want) {
                                            int cw = Math.max(1, capBm.getWidth() / 16);
                                            String r1c = ocr.recognize(cropLeft(capBm, cw), true);
                                            if (r1c.length() == want) {
                                                logMsg("（验证码）多认了「" + r1 + "」，裁左缘重认「" + r1c + "」");
                                                r1 = r1c;
                                            } else {
                                                String r1r = ocr.recognize(cropRight(capBm, cw), true);
                                                if (r1r.length() == want) {
                                                    logMsg("（验证码）多认了「" + r1 + "」，裁右缘重认「" + r1r + "」");
                                                    r1 = r1r;
                                                } else {
                                                    logMsg("（验证码）多认了「" + r1 + "」，裁左「" + r1c + "」裁右「" + r1r + "」都不对口");
                                                }
                                            }
                                        }
                                        if (r1.length() == 0) logMsg("（验证码）模型返回空：" + ocr.getLastError());
                                        if (r1.length() > 0) {
                                            d4 = r1;
                                            logMsg("（验证码）模型识别：「" + r1 + "」");
                                        } else {
                                            android.graphics.Bitmap flat = flattenCaptcha(capBm);
                                            String rf = flat == null ? "" : ocr.recognize(flat, true);
                                            logMsg("（验证码）原图没认出，去蒙版（保边）「" + rf + "」");
                                            if (rf.length() > 0) {
                                                d4 = rf;
                                            } else {
                                                android.graphics.Bitmap clean = cleanCaptcha(capBm);
                                                String r2 = clean == null ? "" : ocr.recognize(clean, true);
                                                logMsg("（验证码）去蒙版（二值）「" + r2 + "」");
                                                if (r2.length() > 0) d4 = r2;
                                            }
                                        }
                                    }
                                    StringBuilder only = new StringBuilder();
                                    for (int i2 = 0; i2 < d4.length(); i2++)
                                        if (Character.isLetterOrDigit(d4.charAt(i2))) only.append(d4.charAt(i2));
                                    d4 = only.toString();
                                    String d4f = fixConfusable(d4, rule);
                                    if (d4f.length() > 0 && !d4f.equals(d4)) {
                                        logMsg("（验证码）形近字符纠正「" + d4 + "」→「" + d4f + "」");
                                        d4 = d4f;
                                    }
                                    if (d4.length() > 0 && !d4.matches("\\d+") && rule.indexOf("数字") >= 0
                                            && rule.indexOf("字母") < 0) {
                                        StringBuilder up = new StringBuilder();
                                        for (int i3 = 0; i3 < d4.length(); i3++) {
                                            char c3 = d4.charAt(i3);
                                            if (!Character.isDigit(c3)) up.append(c3);
                                        }
                                        logMsg("（验证码）纠正后仍含字母「" + up + "」，这一版结果作废换图");
                                    }
                                } catch (Throwable e) {
                                    logMsg("⚠ 离线模型调用失败：" + e);
                                }
                                ans = d4;
                                if (ans.length() == 0) ans = localCaptchaOcr(img, rule);
                                if (ans.length() > 0 && !validAnswer(ans, rule, arith)) {
                                    logMsg("（验证码）离线结果「" + ans + "」不符合识别条件，丢弃");
                                    ans = "";
                                }
                                if (ans.length() > 0) {
                                    logMsg("（验证码）离线识别采纳「" + ans + "」");
                                }
                                String pre = prepImage(img);
                                if (pre.length() > img.length()) logMsg("（验证码）已做去干扰/放大预处理");
                                /* 多引擎逐个试，只收「合格的短验证码」，糊掉的结果一律不要 */
                                String[] cand = { pre.length() > 0 ? pre : img, img };
                                int[] engines = { 2, 1, 3 };
                                if (ans.length() == 0) logMsg("（验证码）离线没认准，尝试联网兜底");
                                for (int ei = 0; ei < engines.length && ans.length() == 0; ei++) {
                                    for (int ci = 0; ci < cand.length && ans.length() == 0; ci++) {
                                        String rt = ocrSpace(cand[ci], engines[ei]);
                                        if (rt == null || rt.length() == 0) continue;
                                        logMsg("（验证码）引擎" + engines[ei] + "识别文本：" + cut(rt.replace("\n", " ").replace("\r", " "), 40));
                                        String a2 = extractAnswer(rt, rule);
                                        if (validAnswer(a2, rule, arith) || (arith && calcFromText(rt, rule).length() > 0)) {
                                            ans = a2.length() > 0 ? a2 : calcFromText(rt, rule);
                                            logMsg("（验证码）采纳「" + ans + "」");
                                        } else {
                                            logMsg("（验证码）结果不合格，丢弃换引擎");
                                        }
                                    }
                                }
                            }
                        }
                        String code0 = ans;
                        try {
                            if (code0.length() > 0 && !arith) {
                                int strictLen = ruleLen(rule);
                                if (strictLen > 0 && code0.length() != strictLen) {
                                    logMsg("（验证码）「" + code0 + "」不是 " + strictLen + " 位，按错码处理");
                                    code0 = "";
                                }
                                int exp = expLenBox[0];
                                if (exp > 0 && code0.length() > exp) {
                                    String tail = code0.substring(code0.length() - exp);
                                    logMsg("（验证码）多认出了「" + code0 + "」，按 " + exp + " 位取末尾「" + tail + "」");
                                    code0 = tail;
                                }
                            }
                        } catch (Throwable ignored) { }
                        final String code = code0;
                        runOnUiThread(new Runnable() {
                            public void run() {
                                /* OCR 是耗时子线程，回来时可能已停止/切步：不填值、不弹条、不推进 */
                                if (self == null || !self.running) return;
                                enterCtx(self);
                                try {
                                    final int capTok = stepTok;
                                    if (code.length() == 0) {
                                        if (capAttempt < 2) {
                                            capAttempt++;
                                            logMsg("（验证码）没识别出来，自动换一张重试（第 " + capAttempt + " 次）");
                                            capRefreshAndRetry(s, fillIdx, 0);
                                            return;
                                        }
                                        logMsg("（验证码）多次识别失败，转手动输入");
                                        showCaptchaBar(fillIdx);
                                        return;
                                    }
                                    paused = false;
                                    web.evaluateJavascript("window.__AB_fill(" + fillIdx + "," + JSONObject.quote(code) + ");", null);
                                    logMsg("（验证码）识别结果「" + code + "」已写入第 " + fillIdx + " 个输入框");
                                    ui.postDelayed(new Runnable() {
                                        public void run() {
                                            if (self.running && capTok == self.stepTok) {
                                                enterCtx(self);
                                                try { hideCaptchaBar(); } finally { leaveCtx(self); }
                                            }
                                        }
                                    }, 1200);
                                    advance();
                                } finally {
                                    leaveCtx(self);
                                }
                            }
                        });
                    }
                }).start();
            }
        });
    }

    private void capRefreshAndRetry(final JSONObject step, final int idx, final int tick) {
        final RunCtx self = activeCtx;
        if (self == null || !self.running) return;
        /* 这一串回调是 300ms 一跳的递归：停止或暂停后 stepTok 会变，旧链一律丢弃 */
        final int tk = stepTok;
        if (tick == 0) {
            web.evaluateJavascript("(function(){try{var im=document.getElementById('img_captcha');"
                    + "if(!im){for(var k=0;k<document.images.length;k++){var s=(document.images[k].src||'');"
                    + "if(/code|captcha|verify|vcode/i.test(s)){im=document.images[k];break;}}}"
                    + "if(!im)return '';var s0=im.src||'';im.click();return s0;}catch(e){return '';}})()",
                    new ValueCallback<String>() {
                        public void onReceiveValue(String v) {
                            capSrcBefore = v == null ? "" : v.replace("\"", "");
                            ui.postDelayed(new Runnable() {
                                public void run() {
                                    if (!self.running || tk != self.stepTok) return;
                                    enterCtx(self);
                                    try { capRefreshAndRetry(step, idx, 1); } finally { leaveCtx(self); }
                                }
                            }, 300);
                        }
                    });
            return;
        }
        if (tick > 8) { solveCaptcha(step, idx); return; }
        web.evaluateJavascript("(function(){try{var im=document.getElementById('img_captcha');"
                + "if(!im)return '';return im.src||'';}catch(e){return '';}})()",
                new ValueCallback<String>() {
                    public void onReceiveValue(String v) {
                        if (!self.running || tk != self.stepTok) return;
                        String cur = v == null ? "" : v.replace("\"", "");
                        enterCtx(self);
                        try {
                            if (!cur.equals(capSrcBefore)) {
                                logMsg("（验证码）验证码图已刷新，重新识别");
                                solveCaptcha(step, idx);
                            } else if (tick >= 8) {
                                logMsg("（验证码）验证码图 2.4 秒未变化，直接重试识别");
                                solveCaptcha(step, idx);
                            } else {
                                ui.postDelayed(new Runnable() {
                                    public void run() {
                                        if (!self.running || tk != self.stepTok) return;
                                        enterCtx(self);
                                        try { capRefreshAndRetry(step, idx, tick + 1); } finally { leaveCtx(self); }
                                    }
                                }, 300);
                            }
                        } finally {
                            leaveCtx(self);
                        }
                    }
                });
    }

    /** 「识别条件」里是否明确要求按算式处理（不写就按普通字符识别，避免字母被当成运算符） */
    private boolean isArithRule(String rule) {
        if (rule == null) return false;
        return rule.contains("算式") || rule.contains("算术") || rule.contains("计算");
    }

    /** 算式模式：从文字里找出 a+b= 这种式子算结果（只认 * × ÷ + - ，且必须带 = 或 ?） */
    private String calcFromText(String txt, String rule) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(\\d+)\\s*([+\\-*×÷])\\s*(\\d+)\\s*[=＝?？]")
                    .matcher(txt.replace("\u00a0", " "));
            while (m.find()) {
                int a = Integer.parseInt(m.group(1));
                int b = Integer.parseInt(m.group(3));
                String op = m.group(2);
                int r;
                if (op.equals("+")) r = a + b;
                else if (op.equals("-")) r = a - b;
                else if (op.equals("/") || op.equals("÷")) { if (b == 0) continue; r = a / b; }
                else r = a * b;
                logMsg("（验证码）发现算式 " + a + op + b + " = " + r);
                return String.valueOf(r);
            }
        } catch (Exception ignored) { }
        return "";
    }


    /** 去掉验证码的灰色背景蒙版：字是彩色的（饱和度高），蒙版是灰的（饱和度极低） */
    private android.graphics.Bitmap cleanCaptcha(android.graphics.Bitmap src) {
        try {
            int w = src.getWidth(), h = src.getHeight();
            int[] px = new int[w * h];
            src.getPixels(px, 0, w, 0, 0, w, h);
            double[] border = new double[Math.max(1, 2 * (w + h))];
            int bn = 0;
            for (int x = 0; x < w; x++) {
                border[bn++] = satRatio(px[x]);
                border[bn++] = satRatio(px[(h - 1) * w + x]);
            }
            for (int y = 0; y < h; y++) {
                border[bn++] = satRatio(px[y * w]);
                border[bn++] = satRatio(px[y * w + w - 1]);
            }
            java.util.Arrays.sort(border, 0, bn);
            double med = border[bn / 2];
            double th = Math.max(0.22, med * 2.0);
            int[] out = new int[w * h];
            for (int i = 0; i < px.length; i++) {
                int p = px[i];
                int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
                int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
                double ratio = mx == 0 ? 0 : (mx - mn) * 1.0 / mx;
                int lum = (r * 30 + g * 59 + b * 11) / 100;
                out[i] = (ratio > th && lum < 175) ? 0xFF000000 : 0xFFFFFFFF;
            }
            android.graphics.Bitmap o = android.graphics.Bitmap.createBitmap(w, h,
                    android.graphics.Bitmap.Config.ARGB_8888);
            o.setPixels(out, 0, w, 0, 0, w, h);
            return o;
        } catch (Throwable e) {
            return null;
        }
    }

    /** 识别条件里明确写的位数（没写返回 0） */
    private int ruleLen(String rule) {
        try {
            if (rule != null) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("([0-9]+)\\s*位").matcher(rule);
                if (m.find()) {
                    int n = Integer.parseInt(m.group(1));
                    if (n >= 1 && n <= 8) return n;
                }
            }
        } catch (Throwable ignored) { }
        return 0;
    }

    /** 这张图大概几位：优先规则里的「N位」，否则按 字宽≈0.78×高 推算 */
    private int expectLen(String rule, int w, int h) {
        int n = ruleLen(rule);
        if (n > 0) return n;
        try {
            if (h > 0 && w > 0) {
                int k = (int) Math.round(w / (0.78 * h));
                if (k >= 2 && k <= 8) return k;
            }
        } catch (Throwable ignored) { }
        return 0;
    }

    /** 裁掉左边 px 像素（干扰线多在左缘） */
    private android.graphics.Bitmap cropLeft(android.graphics.Bitmap src, int px) {
        try {
            int w = src.getWidth(), h = src.getHeight();
            if (px <= 0 || w <= px + 12) return src;
            return android.graphics.Bitmap.createBitmap(src, px, 0, w - px, h);
        } catch (Throwable t) {
            return src;
        }
    }

    /** 裁掉右边 px 像素（干扰线也可能贴在右缘） */
    private android.graphics.Bitmap cropRight(android.graphics.Bitmap src, int px) {
        try {
            int w = src.getWidth(), h = src.getHeight();
            if (px <= 0 || w <= px + 12) return src;
            return android.graphics.Bitmap.createBitmap(src, 0, 0, w - px, h);
        } catch (Throwable t) {
            return src;
        }
    }

    /* 去蒙版但保留笔画抗锯齿：以边框底色为参考，按“与底色的距离”转成白底黑字灰度图 */
    private android.graphics.Bitmap flattenCaptcha(android.graphics.Bitmap src) {
        try {
            int w = src.getWidth(), h = src.getHeight();
            int[] px = new int[w * h];
            src.getPixels(px, 0, w, 0, 0, w, h);
            int n = Math.max(1, 2 * (w + h));
            int[] br = new int[n], bg = new int[n], bb = new int[n];
            int k = 0;
            for (int x = 0; x < w && k < n; x++) {
                int p1 = px[x], p2 = px[(h - 1) * w + x];
                br[k] = (p1 >> 16) & 255; bg[k] = (p1 >> 8) & 255; bb[k] = p1 & 255; k++;
                br[k] = (p2 >> 16) & 255; bg[k] = (p2 >> 8) & 255; bb[k] = p2 & 255; k++;
            }
            for (int y = 0; y < h && k < n; y++) {
                int p1 = px[y * w], p2 = px[y * w + w - 1];
                br[k] = (p1 >> 16) & 255; bg[k] = (p1 >> 8) & 255; bb[k] = p1 & 255; k++;
                br[k] = (p2 >> 16) & 255; bg[k] = (p2 >> 8) & 255; bb[k] = p2 & 255; k++;
            }
            java.util.Arrays.sort(br, 0, k); java.util.Arrays.sort(bg, 0, k); java.util.Arrays.sort(bb, 0, k);
            int mr = br[k / 2], mg = bg[k / 2], mb = bb[k / 2];
            int[] out = new int[w * h];
            for (int i = 0; i < px.length; i++) {
                int p = px[i];
                int dr = ((p >> 16) & 255) - mr, dg = ((p >> 8) & 255) - mg, db = (p & 255) - mb;
                double d = Math.sqrt(dr * dr + dg * dg + db * db);
                int gv = (int) (255 - d * 3.2);
                if (gv < 0) gv = 0;
                if (gv > 255) gv = 255;
                out[i] = 0xFF000000 | (gv << 16) | (gv << 8) | gv;
            }
            android.graphics.Bitmap o = android.graphics.Bitmap.createBitmap(w, h,
                    android.graphics.Bitmap.Config.ARGB_8888);
            o.setPixels(out, 0, w, 0, 0, w, h);
            return o;
        } catch (Throwable e) {
            return null;
        }
    }

    private double satRatio(int p) {
        int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
        int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
        return mx == 0 ? 0 : (mx - mn) * 1.0 / mx;
    }

    /* ---------------- 内置离线识别：不联网、不靠外部 key ----------------
     * 把验证码图放大二值化后按列投影切成单字，再用系统字体渲染 0-9a-zA-Z 模板逐字比对；
     * 只有置信度够高才返回答案，不够就返回空（交给上层提示失败，绝不瞎写）。 */
    private static final int LM = 24;
    private static java.util.HashMap<Character, boolean[]> tmplCache;

    private String localCaptchaOcr(String dataUrl, String rule) {
        try {
            int want = 0;
            java.util.regex.Matcher mm = java.util.regex.Pattern.compile("(\\d+)\\s*位")
                    .matcher(rule == null ? "" : rule);
            if (mm.find()) want = Integer.parseInt(mm.group(1));
            String b64 = dataUrl;
            int comma = b64.indexOf(',');
            if (comma > 0) b64 = b64.substring(comma + 1);
            byte[] raw = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
            android.graphics.Bitmap src = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (src == null) return "";
            int h0 = src.getHeight();
            if (h0 < 8) return "";
            int H = 44;
            int W = Math.max(1, (int) Math.round(src.getWidth() * (H * 1.0 / h0)));
            android.graphics.Bitmap bm = android.graphics.Bitmap.createScaledBitmap(src, W, H, true);
            int[] px = new int[W * H];
            bm.getPixels(px, 0, W, 0, 0, W, H);
            int[] g = new int[W * H];
            int maxv = 1;
            for (int i = 0; i < px.length; i++) {
                int q = px[i];
                int v = (((q >> 16) & 255) * 30 + ((q >> 8) & 255) * 59 + (q & 255) * 11) / 100;
                g[i] = v;
                if (v > maxv) maxv = v;
            }
            int th = (int) (maxv * 0.62);
            if (th < 40) th = 40;
            boolean[] ink = new boolean[W * H];
            for (int i = 0; i < g.length; i++) ink[i] = g[i] < th;
            boolean[] ink2 = new boolean[W * H];
            for (int y = 1; y < H - 1; y++) for (int x = 1; x < W - 1; x++) {
                int i = y * W + x;
                if (!ink[i]) continue;
                int n = 0;
                if (ink[i - 1]) n++;
                if (ink[i + 1]) n++;
                if (ink[i - W]) n++;
                if (ink[i + W]) n++;
                if (n >= 2) ink2[i] = true;
            }
            ink = ink2;
            int[] colCnt = new int[W];
            for (int x = 0; x < W; x++) {
                int c = 0;
                for (int y = 0; y < H; y++) if (ink[y * W + x]) c++;
                colCnt[x] = c;
            }
            java.util.ArrayList<int[]> segs = new java.util.ArrayList<int[]>();
            int st = -1;
            for (int x = 0; x < W; x++) {
                if (colCnt[x] > 0) { if (st < 0) st = x; }
                else if (st >= 0) { if (x - st >= 2) segs.add(new int[]{st, x - 1}); st = -1; }
            }
            if (st >= 0 && W - st >= 2) segs.add(new int[]{st, W - 1});
            if (segs.size() == 0) return "";
            if (want <= 0) want = segs.size();
            if (want < 2 || want > 8) return "";
            while (segs.size() > want) {
                int bi = 0, bw = Integer.MAX_VALUE;
                for (int i = 0; i < segs.size() - 1; i++) {
                    int w = segs.get(i + 1)[1] - segs.get(i)[0];
                    if (w < bw) { bw = w; bi = i; }
                }
                segs.set(bi, new int[]{segs.get(bi)[0], segs.get(bi + 1)[1]});
                segs.remove(bi + 1);
            }
            while (segs.size() < want) {
                int bi = 0, bw = -1;
                for (int i = 0; i < segs.size(); i++) {
                    int w = segs.get(i)[1] - segs.get(i)[0];
                    if (w > bw) { bw = w; bi = i; }
                }
                if (bw < 6) return "";
                int mid = (segs.get(bi)[0] + segs.get(bi)[1]) / 2;
                segs.set(bi, new int[]{segs.get(bi)[0], mid});
                segs.add(bi + 1, new int[]{mid + 1, segs.get(bi + 1)[1]});
            }
            StringBuilder out = new StringBuilder();
            for (int si = 0; si < segs.size(); si++) {
                boolean[] m = maskOf(ink, W, H, segs.get(si)[0], segs.get(si)[1]);
                char c = bestChar(m, out.length() + 1);
                if (c == 0) {
                    logMsg("（验证码）离线识别：已认到「" + out + "」，后面这位不敢猜，放弃");
                    return "";
                }
                out.append(c);
            }
            return out.length() == 0 ? "" : out.toString();
        } catch (Throwable e) {
            logMsg("⚠ 离线识别异常：" + e);
            return "";
        }
    }

    /** 单字区域 → 统一 24×24（等比缩放居中）的墨点掩码 */
    private boolean[] maskOf(boolean[] ink, int W, int H, int x0, int x1) {
        int ry0 = H, ry1 = -1, rx0 = W, rx1 = -1;
        for (int y = 0; y < H; y++) for (int x = x0; x <= x1; x++)
            if (ink[y * W + x]) {
                if (y < ry0) ry0 = y;
                if (y > ry1) ry1 = y;
                if (x < rx0) rx0 = x;
                if (x > rx1) rx1 = x;
            }
        if (ry1 < 0) return null;
        int cw = rx1 - rx0 + 1, ch = ry1 - ry0 + 1;
        boolean[] out = new boolean[LM * LM];
        double sc = Math.min((LM - 4) * 1.0 / cw, (LM - 4) * 1.0 / ch);
        if (sc <= 0) return null;
        int dw = Math.max(1, (int) Math.round(cw * sc)), dh = Math.max(1, (int) Math.round(ch * sc));
        if (dw > LM - 2) dw = LM - 2;
        if (dh > LM - 2) dh = LM - 2;
        int ox = (LM - dw) / 2, oy = (LM - dh) / 2;
        for (int y = 0; y < dh; y++) for (int x = 0; x < dw; x++) {
            int sx = rx0 + (int) Math.floor(x / sc), sy = ry0 + (int) Math.floor(y / sc);
            if (sx > rx1) sx = rx1;
            if (sy > ry1) sy = ry1;
            out[(oy + y) * LM + ox + x] = ink[sy * W + sx];
        }
        return out;
    }

    /** 用系统字体把这一个字渲染成 24×24 模板（带缓存） */
    private boolean[] templateOf(char ch) {
        if (tmplCache == null) tmplCache = new java.util.HashMap<Character, boolean[]>();
        boolean[] c = tmplCache.get(ch);
        if (c != null) return c;
        try {
            int S = 44;
            android.graphics.Bitmap tb = android.graphics.Bitmap.createBitmap(S, S,
                    android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(tb);
            cv.drawColor(0xFFFFFFFF);
            android.graphics.Paint p = new android.graphics.Paint();
            p.setAntiAlias(true);
            p.setColor(0xFF000000);
            p.setTextSize(34);
            p.setTypeface(android.graphics.Typeface.create("sans-serif",
                    android.graphics.Typeface.BOLD));
            p.setTextAlign(android.graphics.Paint.Align.CENTER);
            android.graphics.Paint.FontMetrics fm = p.getFontMetrics();
            float baseY = S / 2f - (fm.ascent + fm.descent) / 2f;
            cv.drawText(String.valueOf(ch), S / 2f, baseY, p);
            int[] px = new int[S * S];
            tb.getPixels(px, 0, S, 0, 0, S, S);
            boolean[] ink = new boolean[S * S];
            for (int i = 0; i < px.length; i++) ink[i] = ((px[i] >> 16) & 255) < 128;
            c = maskOf(ink, S, S, 0, S - 1);
            tmplCache.put(ch, c);
        } catch (Throwable t) {
            return null;
        }
        return c;
    }

    /** 两个 24×24 掩码在 ±2 像素错位下的最大一致率 */
    private double matchScore(boolean[] a, boolean[] b) {
        if (a == null || b == null) return 0;
        double best = 0;
        for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) {
            int same = 0, tot = 0;
            for (int y = 0; y < LM; y++) for (int x = 0; x < LM; x++) {
                int y2 = y + dy, x2 = x + dx;
                if (y2 < 0 || y2 >= LM || x2 < 0 || x2 >= LM) continue;
                tot++;
                if (a[y * LM + x] == b[y2 * LM + x2]) same++;
            }
            if (tot <= 0) continue;
            double sc = same * 1.0 / tot;
            if (sc > best) best = sc;
        }
        return best;
    }

    /** 逐字比对，返回最有把握的字符；置信度不够返回 0 */
    private char bestChar(boolean[] m, int order) {
        if (m == null) return 0;
        String set = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
        char c1 = 0, c2 = 0;
        double s1 = -1, s2 = -1;
        for (int i = 0; i < set.length(); i++) {
            boolean[] t = templateOf(set.charAt(i));
            if (t == null) continue;
            double sc = matchScore(m, t);
            if (sc > s1) { s2 = s1; c2 = c1; s1 = sc; c1 = set.charAt(i); }
            else if (sc > s2) { s2 = sc; c2 = set.charAt(i); }
        }
        logMsg("（验证码）离线第" + order + "位 →「" + c1 + "」" + String.format("%.2f", s1)
                + "，次选「" + c2 + "」" + String.format("%.2f", s2));
        if (s1 < 0.80 || (s1 - s2) < 0.04) return 0;
        return c1;
    }

    /** 内置识别：不用用户配接口，直接调免费 OCR（ocr.space），返回识别出的原始文字 */
    /** 按图片绝对地址 + 当前 WebView 会话 Cookie 直连取图，返回 PNG dataURL（失败返回空，回退 canvas） */
    private String fetchImgDataUrl(String url, String ua, String ref) {
        try {
            String ck = android.webkit.CookieManager.getInstance().getCookie(url);
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setConnectTimeout(12000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent", ua == null ? "Mozilla/5.0" : ua);
            c.setRequestProperty("Referer", ref == null ? "" : ref);
            if (ck != null && ck.length() > 0) c.setRequestProperty("Cookie", ck);
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int r;
            while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
            in.close();
            byte[] data = bo.toByteArray();
            if (data.length < 20) return "";
            android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length);
            if (bm == null) return "";
            java.io.ByteArrayOutputStream po = new java.io.ByteArrayOutputStream();
            bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, po);
            return "data:image/png;base64," + android.util.Base64.encodeToString(po.toByteArray(), android.util.Base64.NO_WRAP);
        } catch (Exception e) {
            logMsg("⚠ 按地址取验证码图失败，回退页面取图：" + e);
            return "";
        }
    }

    /** 验证码图片预处理：低亮度二值化 → 2x2 腐蚀去细干扰线 → 3x3 膨胀补笔画 → 放大，返回 PNG dataURL */
    private String prepImage(String dataUrl) {
        try {
            String b64 = dataUrl;
            int comma = b64.indexOf(',');
            if (comma > 0) b64 = b64.substring(comma + 1);
            byte[] raw = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
            android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (bm == null) return "";
            int w = bm.getWidth(), h = bm.getHeight();
            if (w < 8 || h < 6) return "";
            int[] px = new int[w * h];
            bm.getPixels(px, 0, w, 0, 0, w, h);
            boolean[] ink = new boolean[w * h];
            for (int i = 0; i < px.length; i++) {
                int r = (px[i] >> 16) & 255, g = (px[i] >> 8) & 255, b = px[i] & 255;
                ink[i] = (r * 299 + g * 587 + b * 114) / 1000 < 165;
            }
            boolean[] e = new boolean[w * h];
            for (int y = 0; y + 1 < h; y++) {
                for (int x = 0; x + 1 < w; x++) {
                    int i = y * w + x;
                    e[i] = ink[i] && ink[i + 1] && ink[i + w] && ink[i + w + 1];
                }
            }
            boolean[] d = new boolean[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    boolean v = false;
                    for (int dy = -1; dy <= 1 && !v; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            int yy = y + dy, xx = x + dx;
                            if (yy >= 0 && yy < h && xx >= 0 && xx < w && e[yy * w + xx]) { v = true; break; }
                        }
                    }
                    d[y * w + x] = v;
                }
            }
            final int scale = w < 220 ? 6 : 2;
            final int nw = w * scale, nh = h * scale;
            int[] op = new int[nw * nh];
            for (int y = 0; y < nh; y++) {
                int sy = y / scale;
                for (int x = 0; x < nw; x++) {
                    op[y * nw + x] = d[sy * w + (x / scale)] ? 0xFF000000 : 0xFFFFFFFF;
                }
            }
            android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(nw, nh, android.graphics.Bitmap.Config.ARGB_8888);
            out.setPixels(op, 0, nw, 0, 0, nw, nh);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bo);
            return "data:image/png;base64," + android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP);
        } catch (Exception ex) {
            logMsg("⚠ 验证码预处理失败：" + ex);
            return "";
        }
    }

    /** 公共打码接口被限流后不必再试，省掉每次十几秒空等 */
    private static boolean ocrSpaceDead = false;

    private String ocrSpace(String dataUrl, int engine) {
        if (ocrSpaceDead) return "";
        try {
            java.net.URL u = new java.net.URL("https://api.ocr.space/parse/image");
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) u.openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            c.setRequestProperty("apikey", "helloworld");
            String body = "language=eng&isOverlayRequired=false&scale=true&OCREngine=" + engine
                    + "&base64Image=" + java.net.URLEncoder.encode(dataUrl, "UTF-8");
            java.io.OutputStream os = c.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.flush();
            os.close();
            int code = c.getResponseCode();
            java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int r;
            while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
            in.close();
            String resp = new String(bo.toByteArray(), "UTF-8");
            logMsg("（验证码）引擎" + engine + " HTTP" + code + " 回包：" + cut(resp.replace("\n", " "), 70));
            org.json.JSONObject o = new org.json.JSONObject(resp);
            if (o.optBoolean("IsErroredOnProcessing", false)) {
                logMsg("⚠ 内置识别失败：" + cut(o.optString("ErrorMessage", ""), 40));
                ocrSpaceDead = true;
                return "";
            }
            org.json.JSONArray ar = o.optJSONArray("ParsedResults");
            if (ar == null || ar.length() == 0) return "";
            return ar.optJSONObject(0).optString("ParsedText", "").trim();
        } catch (Exception e) {
            logMsg("⚠ 内置识别请求失败：" + e);
            ocrSpaceDead = true;
            return "";
        }
    }

    /** 打码接口：POST img(base64)+key+rule，回包里按「识别条件」抠答案 */
    private String ocrViaApi(String api, String key, String rule, String dataUrl) {
        String base64 = dataUrl;
        int comma = base64.indexOf(',');
        if (comma > 0) base64 = base64.substring(comma + 1);
        try {
            java.net.URL u = new java.net.URL(api);
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) u.openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            String body = "key=" + java.net.URLEncoder.encode(key, "UTF-8")
                    + "&rule=" + java.net.URLEncoder.encode(rule, "UTF-8")
                    + "&img=" + java.net.URLEncoder.encode(base64, "UTF-8");
            java.io.OutputStream os = c.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.flush();
            os.close();
            int code = c.getResponseCode();
            java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int r;
            while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
            in.close();
            String resp = new String(bo.toByteArray(), "UTF-8");
            logMsg("（验证码）接口返回 " + code + "：" + cut(resp, 40));
            return resp;
        } catch (Exception e) {
            logMsg("⚠ 打码接口请求失败：" + e);
            return "";
        }
    }

    /** 从接口回包里按识别条件抠出答案：几位数字 / 几位字母 / 纯字母数字 */
    /** 条件是「N位数字」时，把 OCR 常见的形近字母纠正成数字：O→0、I/l→1、S→5、Z→2、B→8、G→6 */
    private String fixConfusable(String v, String rule) {
        if (v == null || v.length() == 0) return v == null ? "" : v;
        String r = rule == null ? "" : rule;
        if (r.contains("字母") || !r.contains("数字")) return v;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            switch (c) {
                case 'O': case 'o': case 'Q': case 'q': c = '0'; break;
                case 'I': case 'l': case 'i': c = '1'; break;
                case 'S': case 's': c = '5'; break;
                case 'Z': case 'z': c = '2'; break;
                case 'B': case 'b': c = '8'; break;
                case 'G': case 'g': c = '6'; break;
                case 'T': case 't': c = '7'; break;
                case 'A': case 'a': c = '4'; break;
                default: break;
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /** 只认像验证码的答案：3~8 位字母数字，且排除 OCR demo 回包和明显乱码 */
    private boolean validAnswer(String a, String rule, boolean arith) {
        if (a == null) return false;
        String v = a.trim();
        if (v.length() == 0) return false;
        if (arith) return v.matches("\\d{1,6}");
        String low = v.toLowerCase();
        if (low.equals("helloworld") || low.equals("hello") || low.equals("world")) return false;
        if (!v.matches("[A-Za-z0-9]{3,8}")) return false;
        int want = 0;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\s*位").matcher(rule == null ? "" : rule);
        if (m.find()) { try { want = Integer.parseInt(m.group(1)); } catch (Exception ignored) { } }
        if (want > 0 && v.length() != want) return false;
        if (want == 0 && v.length() > 6) return false;
        return true;
    }

    private String extractAnswer(String resp, String rule) {
        String r = resp == null ? "" : resp;
        String plain = r.replaceAll("[{}\"]", " ").replaceAll("\\\\/", "/");
        String tight = plain.replaceAll("[ \\t\\r\\n]", "");
        int digits = 0, letters = 0;
        java.util.regex.Matcher c = java.util.regex.Pattern.compile("(\\d+)\\s*位").matcher(rule);
        if (c.find()) digits = Integer.parseInt(c.group(1));
        if (rule.contains("字母") && digits == 0) letters = 4;
        java.util.regex.Matcher ca = java.util.regex.Pattern.compile("(\\d+)\\s*位\\s*字母").matcher(rule);
        if (ca.find()) { digits = 0; letters = Integer.parseInt(ca.group(1)); }
        try {
            if (letters > 0) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("[A-Za-z]{" + letters + "}").matcher(plain);
                if (m.find()) return m.group(0);
            }
            if (digits > 0) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d{" + digits + "}").matcher(tight);
                if (m.find()) return m.group(0);
            }
            java.util.regex.Matcher m2 = java.util.regex.Pattern.compile("([A-Za-z0-9]{3,10})").matcher(tight);
            String best = "";
            while (m2.find()) { String g = m2.group(1); if (g.length() > best.length()) best = g; }
            if (best.length() > 0) return best;
        } catch (Exception ignored) { }
        return "";
    }

    private long lastMulti;
    private int capAttempt;   // 内置识别失败后自动换图重试计数

    private View captchaBar;

    private void hideCaptchaBar() {
        if (captchaBar == null) return;
        try { ((android.view.ViewGroup) captchaBar.getParent()).removeView(captchaBar); } catch (Exception ignored) { }
        captchaBar = null;
    }

    /** 验证码：页面顶部浮条，边输入边写入页面第 idx 个输入框，不弹窗不开遮罩 */
    private void showCaptchaBar(final int idx) {
        hideCaptchaBar();
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(6), dp(8), dp(6));
        bar.setBackgroundDrawable(roundBox(0xF22E2E2E, 0xFF6FA8F5, 2));

        TextView tip = new TextView(this);
        tip.setText("验证码");
        tip.setTextSize(12);
        tip.setTextColor(0xFFEDEDED);
        bar.addView(tip, new LinearLayout.LayoutParams(-2, -2));

        final EditText et = new EditText(this);
        et.setHint("看页面输码，自动写入");
        et.setTextColor(0xFF17212F);
        et.setHintTextColor(0xFF9AA0A8);
        et.setTextSize(13);
        et.setSingleLine(true);
        et.setPadding(dp(8), 0, dp(8), 0);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setBackgroundDrawable(roundBox(0xFFFFFFFF, 0xFFB4BAC4, 1));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        elp.leftMargin = dp(6);
        bar.addView(et, elp);
        et.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) { }
            public void onTextChanged(CharSequence cs, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable e) {
                String v = e == null ? "" : e.toString().trim();
                if (v.length() == 0) return;
                try { web.evaluateJavascript("window.__AB_fill(" + idx + "," + JSONObject.quote(v) + ");", null); } catch (Exception ignored) { }
            }
        });

        TextView ok = new TextView(this);
        ok.setText("确定");
        ok.setTextSize(13);
        ok.setTextColor(0xFFFFFFFF);
        ok.setGravity(Gravity.CENTER);
        ok.setBackgroundDrawable(roundBox(0xFF3D7BFF, 0, 2));
        LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(dp(52), dp(34));
        okp.leftMargin = dp(6);
        bar.addView(ok, okp);

        TextView skip = new TextView(this);
        skip.setText("跳过");
        skip.setTextSize(12);
        skip.setTextColor(0xFFD8D8D8);
        skip.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(44), dp(34));
        sp.leftMargin = dp(4);
        bar.addView(skip, sp);

        FrameLayout root = (FrameLayout) ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(50);
        rlp.leftMargin = dp(4);
        rlp.rightMargin = dp(4);
        root.addView(bar, rlp);
        captchaBar = bar;
        bar.post(new Runnable() { public void run() { et.requestFocus(); } });

        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String code = et.getText().toString().trim();
                paused = false;
                hideCaptchaBar();
                if (code.length() == 0) { logMsg("（验证码留空，跳过）"); advance(); return; }
                web.evaluateJavascript("window.__AB_fill(" + idx + "," + JSONObject.quote(code) + ");", null);
                logMsg("（验证码「" + code + "」已自动写入第 " + idx + " 个输入框）");
                advance();
            }
        });
        skip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                RunCtx c = currentRunCtx();
                if (c != null && c.running) {
                    enterCtx(c);
                    try {
                        paused = false;
                        c.paused = false;
                        hideCaptchaBar();
                        logMsg("（验证码跳过）");
                        advance();
                    } finally { leaveCtx(c); }
                } else {
                    hideCaptchaBar();
                    logMsg("（验证码跳过）");
                }
            }
        });
        logMsg("（验证码）等待你输入，边输边自动填框");
    }

    public static final String[] PLUGINS = {
            "刷新当前页", "等待 1 秒", "等待 3 秒", "网页后退", "滚动到页顶", "滚动到页底", "保存截图", "关闭当前窗口"
    };

    private JSONObject readScriptConfig(String nm) {
        String n2 = nm == null ? "" : nm.trim();
        if (n2.length() == 0) return null;
        if (!n2.endsWith(".zds")) n2 = n2 + ".zds";
        File f = new File(scriptDir(), n2);
        if (!f.exists()) return null;
        try {
            return new JSONObject(readFileText(f));
        } catch (Exception e) {
            return null;
        }
    }

    private JSONArray readScriptSteps(String nm) {
        String n2 = nm == null ? "" : nm.trim();
        if (n2.length() == 0) return null;
        if (!n2.endsWith(".zds")) n2 = n2 + ".zds";
        File f = new File(scriptDir(), n2);
        if (!f.exists()) return null;
        try {
            JSONObject o = new JSONObject(readFileText(f));
            JSONArray a = o.optJSONArray("steps");
            return a == null ? new JSONArray() : a;
        } catch (Exception e) {
            return null;
        }
    }

    /** 逻辑脚本分支：成立/不成立分别插入对应脚本集，都没配就按原逻辑（成立继续、不成立结束） */
    private void runBranch(boolean ok, String onTrue, String onFalse, String tag) {
        String nm = ok ? onTrue : onFalse;
        if (nm != null && nm.length() > 0) {
            JSONArray sub = readScriptSteps(nm);
            if (sub != null && sub.length() > 0) {
                insertAfterCurrent(sub);
                logMsg("↳ " + tag + "：" + (ok ? "成立" : "不成立") + " → 执行「" + nm + "」（" + sub.length() + " 步）");
                advance();
                return;
            }
            logMsg("⚠ " + tag + " 的分支脚本「" + nm + "」不存在，按默认继续");
        }
        if (ok) advance();
        else finishRun(tag + "未通过，本轮结束");
    }

    private void insertAfterCurrent(JSONArray sub) {
        try {
            int at = runIdx + 1;
            JSONArray out = new JSONArray();
            for (int i = 0; i < runSteps.length(); i++) {
                if (i == at) for (int k = 0; k < sub.length(); k++) out.put(sub.get(k));
                out.put(runSteps.get(i));
            }
            if (at >= runSteps.length()) for (int k = 0; k < sub.length(); k++) out.put(sub.get(k));
            runSteps = out;
        } catch (Exception ignored) { }
    }

    private boolean timePassed(String set) {
        try {
            String[] parts = set.split("-");
            java.text.SimpleDateFormat hm = new java.text.SimpleDateFormat("HH:mm", Locale.CHINA);
            String now = hm.format(new Date());
            String target = parts[0].trim();
            if (target.length() == 1) target = "0" + target;
            if (now.compareTo(target) >= 0) return true;
            return false;
        } catch (Exception e) {
            return true;
        }
    }

    /** 读取自写插件（ab_ui/plugins，每行 名称|代码） */
    public static String customPluginCode(android.content.Context c, String name) {
        String raw = c.getSharedPreferences("ab_ui", 0).getString("plugins", "");
        for (String line : raw.split("\n")) {
            int i = line.indexOf('|');
            if (i <= 0) continue;
            if (line.substring(0, i).trim().equals(name)) return line.substring(i + 1);
        }
        return null;
    }

    public static java.util.List<String> customPluginNames(android.content.Context c) {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        String raw = c.getSharedPreferences("ab_ui", 0).getString("plugins", "");
        for (String line : raw.split("\n")) {
            int i = line.indexOf('|');
            if (i > 0) out.add(line.substring(0, i).trim());
        }
        return out;
    }

    private void runPlugin(String name) {
        final RunCtx self = activeCtx;
        String p = name == null ? "" : name.trim();
        logMsg("（执行插件）" + p);
        String custom = customPluginCode(this, p);
        if (custom != null) {
            stepPending = false;
            web.evaluateJavascript("(function(){try{" + custom + "}catch(e){console.log(e);}})()", null);
            ui.postDelayed(new Runnable() {
                public void run() {
                    if (self != null && self.running) advance(self);
                }
            }, 300);
            return;
        }
        if (p.length() == 0 || p.equals("刷新当前页")) { waitingPage = true; stepPending = true; web.reload(); return; }
        if (p.startsWith("等待")) {
            int ms = 1000;
            try { ms = (int) (Double.parseDouble(p.replaceAll("[^0-9.]", "")) * 1000); } catch (Exception ignored) { }
            ui.postDelayed(new Runnable() {
                public void run() {
                    if (self != null && self.running) advance(self);
                }
            }, Math.max(200, ms));
            return;
        }
        if (p.equals("网页后退")) {
            if (web.canGoBack()) { waitingPage = true; stepPending = true; web.goBack(); }
            else advance();
            return;
        }
        if (p.equals("滚动到页顶")) { web.evaluateJavascript("window.scrollTo(0,0);", null); advance(); return; }
        if (p.equals("滚动到页底")) { web.evaluateJavascript("window.scrollTo(0,document.body.scrollHeight);", null); advance(); return; }
        if (p.equals("保存截图")) { doScreenshot(); advance(); return; }
        if (p.equals("关闭当前窗口")) {
            RunCtx closer = activeCtx;
            int win = closer != null ? closer.win : tabCur;
            if (winStore.urls.size() > 1) {
                if (closer != null) finishRun("已关闭脚本窗口");
                removeWindowAt(win);
                if (closer != null) return;
            } else {
                finishRun("已关闭最后一个窗口，脚本结束");
                return;
            }
            advance();
            return;
        }
        advance();
    }

    /** 找到某个步骤对象在「脚本列表」里的位置（-1 表示是前置脚本，不在列表里） */
    private int stepPosOf(JSONObject o) {
        if (o == null || steps == null) return -1;
        for (int i = 0; i < steps.length(); i++) {
            if (steps.optJSONObject(i) == o) return i;
        }
        return -1;
    }

    private void advance() {
        if (!running) return;
        JSONObject curStep = runSteps == null ? null : runSteps.optJSONObject(runIdx);
        int rep = curStep == null ? 0 : curStep.optInt("repeat", 0);
        stepRepDone++;
        if (curStep != null && rep > 1) {
            final int leftNow = Math.max(0, rep - stepRepDone);
            int posNow = stepPosOf(curStep);
            if (posNow >= 0) repLeft.put(posNow, leftNow);
            if (adapter != null) ui.post(new Runnable() {
                public void run() { try { adapter.notifyDataSetChanged(); } catch (Throwable ignored) { } }
            });
        }
        if (curStep != null && rep > 1 && stepRepDone < rep) {
            logMsg("（第 " + (matchHlIdx(curStep) >= 0 ? matchHlIdx(curStep) + 1 : runIdx + 1) + " 步重复执行 " + stepRepDone + "/" + rep + "，还剩 " + Math.max(0, rep - stepRepDone) + " 次）");
            final JSONObject again = curStep;
            int repDelay = toMs(curStep.optInt("delay", 0));
            if (repDelay <= 0) repDelay = toMs(cfg().optInt("delay", 1500));
            schedRun(repDelay, new Runnable() {
                public void run() { execStep(again); }
            });
            return;
        }
        stepRepDone = 0;
        runIdx++;
        noteProgress();
        doStep();
    }

    /** 长脚本每 20 步打一条进度，避免刷屏又能看出没卡住 */
    /** 把界面里的延迟数值按「时间单位」换算成毫秒：0=毫秒 1=秒 2=分钟 */
    private int toMs(int v) {
        if (v <= 0) return 0;
        int u = Math.max(0, Math.min(2, data.optInt("delayUnit", 0)));
        long ms = v;
        if (u == 1) ms = (long) v * 1000L;
        else if (u == 2) ms = (long) v * 60000L;
        if (ms > 3600000L) ms = 3600000L;   // 单步最多等 1 小时，防止把「分钟」当毫秒填卡死
        return (int) ms;
    }


    private void noteProgress() {
        try {
            if (runSteps == null || runSteps.length() <= 0) return;
            if (runIdx <= 0 || runIdx % 20 != 0) return;
            if (runIdx >= runSteps.length()) return;
            int total = runSteps.length();
            logMsg("—— 进度 " + runIdx + "/" + total + "（" + (runIdx * 100 / total) + "%）——");
        } catch (Throwable ignored) { }
    }

    private RunCtx currentRunCtx() {
        if (activeCtx != null && activeCtx.running) return activeCtx;
        RunCtx c = ctxOf(tabCur);
        if (c != null && c.running) return c;
        for (RunCtx x : runCtxs.values()) if (x != null && x.running) return x;
        return c != null ? c : displayCtx();
    }

    private void togglePause() {
        RunCtx c = currentRunCtx();
        if (c == null || !c.running) { logMsg("当前没有在执行脚本"); return; }
        enterCtx(c);
        try {
            paused = !paused;
            c.paused = paused;
            try { web.evaluateJavascript("window.__AB_PAUSE=" + paused + ";", null); } catch (Throwable ignored) { }
            int cur = runSteps != null && runIdx < runSteps.length() ? runIdx + 1 : runIdx;
            logMsg((batchMode ? ("[窗口" + (c.win + 1) + "] ") : "")
                    + (paused ? ("⏸ 已暂停（停在第 " + cur + " 步，点「继续」接着跑）")
                    : ("▶ 继续执行（从第 " + cur + " 步开始）")));
            if (!paused) { stepTok++; schedStep(0); }
        } finally {
            leaveCtx(c);
        }
        applyRunUI();
    }

    /** 只结束当前 activeCtx；批量里其它窗口不受影响 */
    private void endRunState() {
        RunCtx c = activeCtx;
        singleMode = false;
        try { new File(getFilesDir(), "run_marker").delete(); } catch (Throwable ignored) { }
        running = false;
        paused = false;
        stepPending = false;
        waitingPage = false;
        stepTok++;
        try { if (web != null) web.evaluateJavascript("window.__AB_STOP=true;window.__AB_PAUSE=false;", null); } catch (Throwable ignored) { }
        try { if (web != null) web.getSettings().setCacheMode(fastCache ? WebSettings.LOAD_CACHE_ELSE_NETWORK : WebSettings.LOAD_DEFAULT); } catch (Throwable ignored) { }
        if (c != null) {
            c.running = false;
            c.ended = true;
            c.stepPending = false;
            c.waitingPage = false;
            c.paused = false;
            if (runCtxs.get(Long.valueOf(c.wid)) == c) runCtxs.remove(Long.valueOf(c.wid));
        }
        clearHl();
        try { hideCaptchaBar(); } catch (Throwable ignored) { }
        running = anyRunning();
        applyRunUI();
        try { updateStepEmpty(); } catch (Throwable ignored) { }
        try { ui.postDelayed(new Runnable() { public void run() { freezeIdleWindows(); } }, 500); } catch (Throwable ignored) { }
    }

    private void stopRun(String why) {
        RunCtx c = currentRunCtx();
        if (c == null || !c.running) {
            if (batchMode || anyRunning()) {
                stopBatchAll("批量任务已停止");
            } else {
                logMsg("当前没有在执行脚本");
            }
            return;
        }
        enterCtx(c);
        try {
            if (batchMode && c.batch) {
                batchActive = Math.max(0, batchActive - 1);
                if (failIdx >= 0) {
                    batchFail++;
                    batchReport.append("✗ 第 ").append(c.batchOrder + 1).append(" 个窗口 ").append(c.name)
                            .append("：第 ").append(failIdx + 1).append(" 步失败，手动停止\n");
                } else {
                    batchSkip++;
                    batchReport.append("↷ 第 ").append(c.batchOrder + 1).append(" 个窗口 ").append(c.name)
                            .append("：手动停止\n");
                }
            }
            endRunState();
            long sec = 0;
            try { if (runStartMs > 0) sec = Math.max(1, (System.currentTimeMillis() - runStartMs) / 1000); } catch (Throwable ignored) { }
            logMsg((batchMode ? ("[窗口" + (c.win + 1) + "] ") : "") + "■ " + why + "，脚本已停止"
                    + (sec > 0 ? "（已跑 " + sec + " 秒" + (runLoopDone > 0 ? "、" + runLoopDone + " 轮" : "") + "）" : ""));
        } finally {
            leaveCtx(c);
        }
        if (batchMode) {
            ui.postDelayed(new Runnable() { public void run() { pumpBatch(); } }, 300);
        }
    }

    /** 批量停止：所有窗口一起停 */
    private void stopBatchAll(String why) {
        if (batchBar != null) batchBar.setVisibility(View.GONE);
        java.util.ArrayList<RunCtx> all = new java.util.ArrayList<RunCtx>(runCtxs.values());
        for (RunCtx c : all) {
            if (c == null || !c.running) continue;
            enterCtx(c);
            try { endRunState(); } finally { leaveCtx(c); }
        }
        batchMode = false;
        batchPaused = false;
        batchWaitTok++;
        batchActive = 0;
        syncWakeLock();
        logMsg("■ " + why + "：成功 " + batchOk + " 个，失败 " + batchFail + " 个，跳过 " + batchSkip + " 个");
        Toast.makeText(this, why, Toast.LENGTH_SHORT).show();
    }

    private void notifyBar(String msg) {
        long now = System.currentTimeMillis();
        if (msg != null && msg.equals(lastNotice) && now - lastNoticeMs < 6000) {
            dg("通知去重，跳过：" + msg);
            return;
        }
        lastNotice = msg;
        lastNoticeMs = now;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel("ab", "脚本提醒", NotificationManager.IMPORTANCE_DEFAULT);
                nm.createNotificationChannel(ch);
            }
            Intent open = new Intent(this, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            android.app.PendingIntent pi = android.app.PendingIntent.getActivity(
                    this, 1001, open,
                    Build.VERSION.SDK_INT >= 23 ? android.app.PendingIntent.FLAG_IMMUTABLE : 0);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, "ab") : new Notification.Builder(this);
            b.setContentTitle("自动浏览器").setContentText(msg)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentIntent(pi)
                    .setAutoCancel(true);
            nm.notify(1001, b.build());
        } catch (Throwable t) {
            logMsg("通知栏提醒失败：" + t.getMessage());
        }
    }

    private void finishRun(String msg) {
        RunCtx c = activeCtx;
        if (c == null) return;
        String winTag = "[窗口" + (c.win + 1) + "] ";
        if (c.batch) {
            if (c.failIdx >= 0) {
                batchFail++;
                batchReport.append("✗ 第 ").append(c.batchOrder + 1).append(" 个窗口 ").append(c.name)
                        .append("：第 ").append(c.failIdx + 1).append(" 步失败\n");
            } else {
                batchOk++;
                batchReport.append("✓ 第 ").append(c.batchOrder + 1).append(" 个窗口 ").append(c.name).append("：完成\n");
            }
            batchActive = Math.max(0, batchActive - 1);
            updateBatchBar(null);
        }
        if (failIdx >= 0 && msg != null && !msg.contains("个失败")) {
            msg = msg + " · 第 " + (failIdx + 1) + " 个失败";
        }
        try {
            if (runStartMs > 0 && msg != null) {
                long sec = Math.max(1, (System.currentTimeMillis() - runStartMs) / 1000);
                msg = msg + " · 用时 " + sec + " 秒";
            }
        } catch (Throwable ignored) { }
        boolean wasBatch = c.batch;
        String finishName = c.name;
        endRunState();
        syncWakeLock();
        try {
            if (failLines.size() > 0) {
                StringBuilder sb = new StringBuilder();
                for (String x : failLines) {
                    if (sb.length() > 0) sb.append('、');
                    sb.append(x);
                }
                logMsg("（失败步骤：第 " + sb + " 个）");
            }
        } catch (Throwable ignored) { }
        logMsg((batchMode ? winTag : "") + "✔ " + msg + (runLoopDone > 1 ? " · 共 " + runLoopDone + " 轮" : "")
                + (skippedSteps > 0 ? " · 跳过 " + skippedSteps + " 步" : ""));
        if (!wasBatch && c.scriptData != null && c.scriptData.optBoolean("finishNotice", false)) notifyBar(msg);
        if (wasBatch) {
            ui.postDelayed(new Runnable() { public void run() { pumpBatch(); } }, 500);
        } else if (c.scriptData != null && c.scriptData.optBoolean("finishClose", false) && !anyRunning()) {
            finish();
        }
    }

    /* ---------------- 录制 ---------------- */

    private void toggleRecord() {
        recording = !recording;
        recBar.setVisibility(recording ? View.VISIBLE : View.GONE);
        if (btnRecord != null) btnRecord.setText(recording ? "录制中" : "录制");
        if (btnRecord != null) btnRecord.setBackgroundColor(recording ? 0xFFB63030 : 0xFF3A4049);
        if (recording) {
            injectRecorder();
            logMsg("● 已进入脚本录制，接下来在网页上的点击和输入都会记进脚本列表");
            Toast.makeText(this, "已进入脚本录制：网页上的点击和输入会自动记成脚本", Toast.LENGTH_LONG).show();
            if (!panelOpen) setPanel(true);
        } else {
            logMsg("○ 已退出脚本录制");
            Toast.makeText(this, "已退出脚本录制，当前共 " + steps.length() + " 步，可点「执行」", Toast.LENGTH_SHORT).show();
        }
    }

    private void addRecordedStep(String type, String param, int idx, boolean exact) {
        JSONObject s = ScriptStore.newStep(type);
        try {
            s.put("param", param);
            s.put("index", idx);
            s.put("exact", exact);
            steps.put(s);
        } catch (Exception ignored) { }
        saveData();
        refreshAll();
        stepList.setSelection(steps.length() - 1);
        logMsg("● 录制到：" + ScriptStore.labelOf(type) + "「" + cut(param, 24) + "」");
    }

    /** 把当前脚本集里的每一步都按 App 结构规整一遍（旧格式、别人发的格式都能认） */
    private void normalizeAllSteps(JSONArray arr) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) ScriptStore.normalizeStep(o);
        }
    }

    /* ---------------- 脚本文件 ---------------- */

    /** APP 专用目录：/storage/emulated/0/自动浏览器/，脚本直接放里面 */
    static final String EXT_APP_DIR = "自动浏览器";

    private File extScriptDir() {
        return new File(Environment.getExternalStorageDirectory(), EXT_APP_DIR);
    }

    private boolean hasAllFiles() {
        return Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
    }

    /** 供脚本弹窗「选择」用：列出所有可用的 .zds 脚本集（外部目录 + 私有目录），按修改时间倒序 */
    public static java.util.List<String> listScriptFiles(android.content.Context c) {
        final java.util.List<File> all = new java.util.ArrayList<File>();
        File[] dirs = { new File(Environment.getExternalStorageDirectory(), EXT_APP_DIR), new File(c.getFilesDir(), "scripts") };
        for (File d : dirs) {
            File[] fs = d.listFiles();
            if (fs == null) continue;
            for (File f : fs) if (f.getName().endsWith(".zds") && !f.isDirectory()) all.add(f);
        }
        final java.util.List<String> out = new java.util.ArrayList<String>();
        java.util.Collections.sort(all, new java.util.Comparator<File>() {
            public int compare(File a, File b) { return Long.valueOf(b.lastModified()).compareTo(Long.valueOf(a.lastModified())); }
        });
        for (File f : all) if (!out.contains(f.getName())) out.add(f.getName());
        if (out.isEmpty()) out.add("（还没有脚本集，回面板点「保存」新建）");
        return out;
    }

    private File scriptDir() {
        File ext = extScriptDir();
        if (!ext.exists()) ext.mkdirs();
        if (ext.exists() && ext.canWrite()) {
            migrateToExt(ext);
            return ext;
        }
        File d = new File(getFilesDir(), "scripts");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** 老版本存在 App 私有目录里的脚本，第一次进外部目录时搬过去 */
    private void migrateToExt(File ext) {
        File old = new File(getFilesDir(), "scripts");
        File[] fs = old.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (!f.getName().endsWith(".zds")) continue;
            File t = new File(ext, f.getName());
            if (t.exists()) continue;
            java.io.FileInputStream in = null;
            java.io.FileOutputStream out = null;
            try {
                in = new java.io.FileInputStream(f);
                out = new java.io.FileOutputStream(t);
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            } catch (Exception ignored) {
            } finally {
                try { if (in != null) in.close(); } catch (Exception ignored) { }
                try { if (out != null) out.close(); } catch (Exception ignored) { }
            }
        }
    }

    /** 没有「所有文件访问」时引导一次 */
    private void askAllFiles() {
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("脚本目录需要存储权限")
                .setMessage("脚本要存到 /storage/emulated/0/自动浏览器/ ，才能在文件管理器里直接看到、也能拿出去分享。\n\n没开权限时会先暂存在 App 私有目录里，功能不受影响。")
                .setPositiveButton("去开启", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            try {
                                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                            } catch (Exception e2) {
                                Toast.makeText(MainActivity.this, "系统没有这个设置页，请到「设置-应用-特殊权限」里开启", Toast.LENGTH_LONG).show();
                            }
                        }
                    }
                })
                .setNegativeButton("先不用", null).show();
    }

    private void saveScript() {
        String def = getSharedPreferences("ab_ui", 0).getString("script_name", "");
        if (def.length() == 0) def = "脚本_" + new SimpleDateFormat("MMdd_HHmm", Locale.CHINA).format(new Date());
        final EditText name = darkInput("保存脚本", "给这份脚本起个名字，例如 每日签到", def);
        showDark("保存脚本", wrap(name), "保存", new Runnable() {
            public void run() {
                String nm = name.getText().toString().trim();
                if (nm.length() == 0) {
                    Toast.makeText(MainActivity.this, "名字不能为空", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (!nm.endsWith(".zds")) nm = nm + ".zds";
                File f = new File(scriptDir(), nm);
                if (f.exists()) {
                    confirmOverwrite(f);
                } else {
                    writeScript(f);
                }
            }
        });
    }

    private void confirmOverwrite(final File f) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(6), dp(16), dp(14));
        TextView msg = new TextView(this);
        msg.setText("「" + f.getName() + "」已经存在，\n要覆盖它吗？还是换个名字保存？");
        msg.setTextSize(15);
        msg.setTextColor(0xFFD8DCE3);
        msg.setLineSpacing(dp(4), 1f);
        box.addView(msg, new LinearLayout.LayoutParams(-1, -2));
        showDark3("已有同名脚本", box, "取消", "改名重存", "覆盖保存", null,
                new Runnable() { public void run() { saveScript(); } },
                new Runnable() { public void run() { writeScript(f); } });
    }

    private void showDark3(String title, View content, String b1, String b2, String b3,
                           final Runnable a1, final Runnable a2, final Runnable a3) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(DreamUi.raised(this, 24, true));
        card.setPadding(dp(12), dp(8), dp(12), dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(4), dp(2), dp(2), dp(4));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView kicker = UiKit.text(this, "DREAM UI  ·  CONFIRM", 9.5f, UiTheme.pack().accent);
        try { kicker.setLetterSpacing(0.18f); } catch (Throwable ignored) { }
        kicker.setTypeface(kicker.getTypeface(), android.graphics.Typeface.BOLD);
        titles.addView(kicker, new LinearLayout.LayoutParams(-1, -2));
        TextView t = UiKit.text(this, title, 21f, UiTheme.pack().text);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setPadding(0, dp(2), 0, 0);
        titles.addView(t, new LinearLayout.LayoutParams(-1, -2));
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(DreamUi.close(this, new Runnable() { public void run() { d.dismiss(); } }),
                new LinearLayout.LayoutParams(dp(38), dp(38)));
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout contentBox = new LinearLayout(this);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        contentBox.setPadding(dp(4), dp(6), dp(4), dp(6));
        contentBox.addView(content, new LinearLayout.LayoutParams(-1, -2));
        card.addView(contentBox, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, dp(8), 0, 0);
        String[] labels = new String[]{b1, b2, b3};
        final Runnable[] acts = new Runnable[]{a1, a2, a3};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView b = DreamUi.button(this, labels[i], i == 2 ? 0 : (i == 0 ? 2 : 1), new Runnable() {
                public void run() { d.dismiss(); if (acts[idx] != null) acts[idx].run(); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
            if (i > 0) lp.leftMargin = dp(8);
            footer.addView(b, lp);
        }
        card.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        int swd = getResources().getDisplayMetrics().widthPixels;
        d.setContentView(card, new LinearLayout.LayoutParams((int) (swd * 0.90f), -2));
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.dimAmount = 0.48f;
            w.setAttributes(wlp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        Window w2 = d.getWindow();
        if (w2 != null) w2.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.90f), WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private void writeScript(File f) {
        try {
            java.io.FileOutputStream out = new java.io.FileOutputStream(f);
            String body = ScriptStore.toOriginalText(data);
            if (uiFlag("safe_pack", true)) body = ScriptStore.wrapPack(body);
            out.write(body.getBytes("UTF-8"));
            out.close();
            getSharedPreferences("ab_ui", 0).edit().putString("script_name", f.getName()).apply();
            logMsg("已保存脚本：" + f.getName());
            Toast.makeText(this, "已保存 " + f.getName(), Toast.LENGTH_SHORT).show();
            if (!hasAllFiles() && !f.getParentFile().equals(extScriptDir())) {
                Toast.makeText(this, "已存到 App 私有目录（未开存储权限）", Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "保存失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void loadFromFile() {
        // 先看当前网页里有没有脚本（原版就是从页面里「读取」脚本），没有脚本再挑本地文件
        if (web == null) { pickSavedToLoad(); return; }
        try {
            web.evaluateJavascript("(function(){try{var b=document.body;return b?(b.innerText||''):''}catch(e){return ''}})()",
                    new android.webkit.ValueCallback<String>() {
                public void onReceiveValue(String v) {
                  try {
                    String txt = "";
                    try {
                        if (v != null && v.length() > 0) {
                            if (v.startsWith("\"")) txt = new JSONArray("[" + v + "]").getString(0);
                            else txt = v;
                        }
                    } catch (Exception ignored) { txt = v == null ? "" : v; }
                    txt = txt.replace("\\n", "\n").replace("\\\"", "\"");
                    StringBuilder sb = new StringBuilder();
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\{[^{}]*\\}").matcher(txt);
                    while (m.find()) sb.append(m.group()).append("\n");
                    JSONObject o = sb.length() > 0 ? parseLineZds(sb.toString()) : null;
                    if (o != null && o.optJSONArray("steps") != null && o.optJSONArray("steps").length() > 0) {
                        applyLoad(o, "网页里的脚本");
                    } else {
                        pickSavedToLoad();
                    }
                  } catch (Throwable cbErr) {
                    logMsg("（读取脚本）网页解析异常：" + cbErr);
                    pickSavedToLoad();
                  }
                }
            });
        } catch (Throwable t) {
            pickSavedToLoad();
        }
    }

    private void pickSavedToLoad() {
        /* 外部目录 + 私有目录都列：只列外部会漏掉没开存储权限时保存的脚本 */
        final java.util.ArrayList<File> all = new java.util.ArrayList<File>();
        File[] dirs = { extScriptDir(), new File(getFilesDir(), "scripts") };
        for (File d : dirs) {
            File[] fs = null;
            try { fs = d.listFiles(); } catch (Throwable t) { logMsg("（读取脚本）列目录失败：" + d + " " + t); }
            if (fs == null) continue;
            for (File f : fs) if (f.isFile() && f.getName().toLowerCase().endsWith(".zds")) all.add(f);
        }
        if (all.isEmpty()) {
            Toast.makeText(this, "还没有保存过脚本：先点顶部「保存」", Toast.LENGTH_SHORT).show();
            return;
        }
        java.util.Collections.sort(all, new java.util.Comparator<File>() {
            public int compare(File a, File b) {
                long d = b.lastModified() - a.lastModified();
                return d == 0 ? a.getName().compareTo(b.getName()) : (d > 0 ? 1 : -1);
            }
        });

        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int cw = Math.min(dm.widthPixels - dp(24), dp(440));
        int maxH = (int) (dm.heightPixels * 0.58f);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF191E24, 0xFF323A45, 14));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(16), dp(12), dp(16), dp(8));
        TextView title = new TextView(this);
        title.setText("读取脚本");
        title.setTextSize(15);
        title.setTextColor(0xFFFFFFFF);
        try { title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD); } catch (Throwable ignored) { }
        head.addView(title);
        TextView sub = new TextView(this);
        sub.setText("共 " + all.size() + " 个 · 点一下读取，长按删除");
        sub.setTextSize(11f);
        sub.setTextColor(0xFF8FA3BF);
        sub.setPadding(0, dp(3), 0, 0);
        head.addView(sub);
        card.addView(head);

        View div0 = new View(this);
        div0.setBackgroundColor(0xFF2A313B);
        card.addView(div0, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < all.size(); i++) {
            final File f = all.get(i);
            final String curName = getSharedPreferences("ab_ui", 0).getString("script_name", "");
            final boolean cur = f.getName().equals(curName);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(16), dp(9), dp(16), dp(9));
            row.setBackgroundColor(cur ? 0x1F5C8DFF : 0x00000000);

            TextView nm = new TextView(this);
            nm.setText((cur ? "✓ " : "") + f.getName().replaceAll("\\.zds$", ""));
            nm.setTextSize(13.5f);
            nm.setTextColor(cur ? 0xFF9CC0FF : 0xFFE6EBF2);
            if (cur) try { nm.setTypeface(nm.getTypeface(), android.graphics.Typeface.BOLD); } catch (Throwable ignored) { }
            row.addView(nm);

            TextView meta = new TextView(this);
            String ts = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(f.lastModified()));
            meta.setText(ts + " · " + (f.length() / 1024 + 1) + " KB"
                    + (f.getParentFile().equals(extScriptDir()) ? "" : " · 私有目录"));
            meta.setTextSize(10.5f);
            meta.setTextColor(0xFF7C8794);
            meta.setPadding(0, dp(2), 0, 0);
            row.addView(meta);

            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { dlg.dismiss(); } catch (Throwable ignored) { }
                    loadScriptFileAsk(f.getName());
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                            .setTitle("删除脚本")
                            .setMessage("确定删除「" + f.getName() + "」？文件会被删掉，不可恢复。")
                            .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    try { f.delete(); } catch (Throwable ignored) { }
                                    Toast.makeText(MainActivity.this, "已删除", Toast.LENGTH_SHORT).show();
                                    try { dlg.dismiss(); } catch (Throwable ignored) { }
                                    pickSavedToLoad();
                                }
                            })
                            .setNegativeButton("取消", null).show();
                    return true;
                }
            });
            list.addView(row);
            View dv = new View(this);
            dv.setBackgroundColor(0xFF232932);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, 1);
            dlp.leftMargin = dp(16);
            list.addView(dv, dlp);
        }
        ScrollView sv = new ScrollView(this);
        sv.setFadingEdgeLength(0);
        sv.addView(list);
        card.addView(sv, new LinearLayout.LayoutParams(-1, maxH));

        View div1 = new View(this);
        div1.setBackgroundColor(0xFF2A313B);
        card.addView(div1, new LinearLayout.LayoutParams(-1, 1));
        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextSize(14f);
        close.setTextColor(0xFFEDEDED);
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        card.addView(close, new LinearLayout.LayoutParams(-1, dp(44)));

        dlg.setContentView(card, new LinearLayout.LayoutParams(cw, -2));
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            android.view.WindowManager.LayoutParams lp = win.getAttributes();
            lp.dimAmount = 0.45f;
            win.setAttributes(lp);
            win.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        dlg.setCanceledOnTouchOutside(true);
        try { if (!isFinishing() && !isDestroyed()) dlg.show(); }
        catch (Throwable t) { logMsg("（读取脚本）弹窗失败：" + t); }
    }

    /** 循环读满整个文件；旧写法单次 read 可能只读到一部分，截出半截 JSON */
    private static String readFileText(File f) throws java.io.IOException {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        java.io.FileInputStream in = new java.io.FileInputStream(f);
        try {
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bos.write(b, 0, n);
        } finally {
            try { in.close(); } catch (Throwable ignored) { }
        }
        return new String(bos.toByteArray(), "UTF-8");
    }

    private void loadScriptFileAsk(String nm) {
        try {
            File f = new File(scriptDir(), nm);
            if (!f.exists() || f.length() == 0) throw new Exception("文件不存在或为空：" + nm);
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bos.write(b, 0, n);   /* 旧写法单次 read 可能读不满，会截出半截 JSON */
            in.close();
            String raw = new String(bos.toByteArray(), "UTF-8");
            JSONObject o = parseLineZds(raw);
            if (o == null) { try { o = new JSONObject(raw); } catch (Exception e2) { o = null; } }
            if (o == null) throw new Exception("文件里没有脚本内容（既不是逐行 .zds，也不是完整 JSON）");
            getSharedPreferences("ab_ui", 0).edit().putString("script_name", nm).apply();
            applyLoad(o, nm);
        } catch (Throwable e) {
            /* 老版本这里只 catch Exception，NullPointer/栈溢出等 Error 会直接闪退 */
            String msg = e.getClass().getSimpleName() + "：" + (e.getMessage() == null ? "无详细信息" : e.getMessage());
            logMsg("（读取脚本）失败 " + msg);
            Toast.makeText(this, "读取失败：" + msg, Toast.LENGTH_LONG).show();
        }
    }

    /** 原版「检测到列表中有脚本,请选择」：加到末尾 / 替换列表 */
    private void applyLoad(JSONObject o, String src) {
        if (data == null) data = ScriptStore.load(this);
        if (data == null) data = new JSONObject();
        JSONArray st = o.optJSONArray("steps");
        if (st == null) st = new JSONArray();
        normalizeAllSteps(st);
        if (st.length() == 0) {
            Toast.makeText(this, "这个脚本集是空的，列表保持不变", Toast.LENGTH_SHORT).show();
            refreshAll();
            return;
        }
        final int gDelay = o.optInt("delay", data.optInt("delay", 1500));
        final int gLoop = o.optInt("loop", data.optInt("loop", 1));
        final JSONObject fo = o;
        final JSONArray fs2 = st;
        if (steps != null && steps.length() > 0 && fs2.length() > 0) {
            showAskLoad(src, new Runnable() { public void run() {
                try {
                for (int i = 0; i < fs2.length(); i++) {
                    JSONObject one = fs2.optJSONObject(i);
                    if (one != null) steps.put(one);
                }
                } catch (Throwable t) { logMsg("（读取脚本）追加异常：" + t); }
                saveData();
                refreshAll();
                setPanel(true);
                logMsg("已读取 " + src + " 并加到末尾，共 " + steps.length() + " 个脚本");
                Toast.makeText(MainActivity.this, "已加到末尾，共 " + steps.length() + " 个脚本", Toast.LENGTH_SHORT).show();
            } }, new Runnable() { public void run() { doReplaceLoad(fo, fs2, gDelay, gLoop, src); } });
            return;
        }
        doReplaceLoad(fo, fs2, gDelay, gLoop, src);
    }

    /** 原版风格提示框：标题「提示」+ 说明 + 左下「加到末尾」/ 右下「替换列表」 */
    private void showAskLoad(String src, final Runnable append, final Runnable replace) {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        float den = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout card = new android.widget.LinearLayout(this);
        card.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xFF2B2B2D);
        bg.setCornerRadius(6 * den);
        card.setBackgroundDrawable(bg);
        int pad = (int) (10 * den);

        android.widget.TextView t = new android.widget.TextView(this);
        t.setText("提示");
        t.setTextSize(15f);
        t.setTextColor(0xFFFFFFFF);
        t.setPadding(pad, pad, pad, pad);
        card.addView(t);

        android.view.View div = new android.view.View(this);
        div.setBackgroundColor(0xFF8D909D);
        android.widget.LinearLayout.LayoutParams dlp = new android.widget.LinearLayout.LayoutParams(-1, 1);
        dlp.leftMargin = pad; dlp.rightMargin = pad;
        card.addView(div, dlp);

        android.widget.TextView m = new android.widget.TextView(this);
        m.setText("检测到列表中有脚本,请选择");
        m.setTextSize(13f);
        m.setTextColor(0xFFEAEAEA);
        m.setPadding(pad, pad, pad, (int) (16 * den));
        card.addView(m);

        android.widget.LinearLayout f = new android.widget.LinearLayout(this);
        f.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        int h = (int) (44 * den);
        android.widget.TextView bA = new android.widget.TextView(this);
        bA.setText("加到末尾");
        bA.setTextSize(14f);
        bA.setTextColor(0xFF3D7BFF);
        bA.setGravity(android.view.Gravity.CENTER);
        f.addView(bA, new android.widget.LinearLayout.LayoutParams(0, h, 1f));
        android.widget.TextView bB = new android.widget.TextView(this);
        bB.setText("替换列表");
        bB.setTextSize(14f);
        bB.setTextColor(0xFF3D7BFF);
        bB.setGravity(android.view.Gravity.CENTER);
        f.addView(bB, new android.widget.LinearLayout.LayoutParams(0, h, 1f));
        card.addView(f);

        int w = (int) (getResources().getDisplayMetrics().widthPixels * 0.81f);
        d.setContentView(card, new android.widget.LinearLayout.LayoutParams(w, -2));
        android.view.Window win = d.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            android.view.WindowManager.LayoutParams lp = win.getAttributes();
            lp.dimAmount = 0.32f;
            win.setAttributes(lp);
            win.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        bA.setOnClickListener(new android.view.View.OnClickListener() {
            public void onClick(android.view.View v) { d.dismiss(); append.run(); }
        });
        bB.setOnClickListener(new android.view.View.OnClickListener() {
            public void onClick(android.view.View v) { d.dismiss(); replace.run(); }
        });
        try { if (!isFinishing() && !isDestroyed()) d.show(); }
        catch (Throwable showErr) { logMsg("（读取脚本）选择框弹出失败：" + showErr); }
    }

    private void doReplaceLoad(JSONObject o, JSONArray st, int gDelay, int gLoop, String src) {
      try {
        try {
            o.put("steps", st);
            o.put("delay", gDelay);
            o.put("loop", gLoop);
        } catch (Exception ignored) { }
        data = o;
        steps = st;
        saveData();
        refreshAll();
        setPanel(true);
        logMsg("已读取 " + src + "，共 " + steps.length() + " 个脚本");
        Toast.makeText(this, "已读取 " + src + "，共 " + steps.length() + " 个脚本", Toast.LENGTH_SHORT).show();
      } catch (Throwable t) {
        logMsg("（读取脚本）替换列表异常：" + t);
        Toast.makeText(this, "读取失败：" + t, Toast.LENGTH_LONG).show();
      }
    }

    /* ---------------- 菜单 ---------------- */





    private void loadScriptFile(final String nm) {
        if (running) {
            Toast.makeText(this, "执行中不能读取脚本，先点「停止」", Toast.LENGTH_SHORT).show();
            return;
        }
        if (steps != null && steps.length() > 0) {
            new AlertDialog.Builder(this, R.style.ABDialog)
                    .setTitle("替换当前脚本？")
                    .setMessage("列表里现在有 " + steps.length() + " 步，读取「" + nm + "」会连同全局设置整份替换掉。\n想保留当前内容，取消后先点「保存」或「复制」。")
                    .setPositiveButton("替换", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int i) { loadScriptFileNow(nm); }
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        loadScriptFileNow(nm);
    }

    private void loadScriptFileNow(String nm) {
        try {
            File f = new File(scriptDir(), nm);
            String raw = readFileText(f);
            raw = ScriptStore.unwrapPack(raw);
            if (raw == null) throw new Exception("安全打包校验失败，文件可能被改动或损坏");
            JSONObject o = parseLineZds(raw);
            if (o == null) {
                try { o = new JSONObject(raw); } catch (Exception e2) { o = null; }
            }
            if (o == null) throw new Exception("文件里没有脚本");
            data = o;
            steps = o.optJSONArray("steps");
            if (steps == null) { steps = new JSONArray(); o.put("steps", steps); }
            normalizeAllSteps(steps);
            getSharedPreferences("ab_ui", 0).edit().putString("script_name", nm).apply();
            saveData();
            refreshAll();
            logMsg("已读取 " + nm + "，共 " + steps.length() + " 个脚本");
            Toast.makeText(this, "已读取 " + nm + "（共 " + steps.length() + " 步）", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "读取失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }


    private void pasteScript() {
        if (running) {
            Toast.makeText(this, "执行中不能导入脚本，先点「停止」", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) {
            Toast.makeText(this, "剪贴板是空的：先把脚本文本复制到剪贴板再导入", Toast.LENGTH_SHORT).show();
            return;
        }
        final String txt = String.valueOf(cm.getPrimaryClip().getItemAt(0).getText());
        if (steps != null && steps.length() > 0) {
            new AlertDialog.Builder(this, R.style.ABDialog)
                    .setTitle("导入会替换当前脚本？")
                    .setMessage("列表里现在有 " + steps.length() + " 步，从剪贴板导入会整份替换（含全局设置）。想保留就先「复制」备份一下。")
                    .setPositiveButton("替换", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int i) { pasteScriptNow(txt); }
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        pasteScriptNow(txt);
    }

    private void pasteScriptNow(String txt) {
        try {
            String clean = ScriptStore.unwrapPack(txt);
            if (clean == null) throw new Exception("安全打包校验失败，内容可能被改动或损坏");
            JSONObject o = new JSONObject(clean);
            data = o;
            steps = o.optJSONArray("steps");
            if (steps == null) { steps = new JSONArray(); o.put("steps", steps); }
            normalizeAllSteps(steps);
            saveData();
            refreshAll();
            Toast.makeText(this, "已导入 " + steps.length() + " 个脚本", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "剪贴板内容不是有效的脚本：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }


    private String appVer() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 应用内重启：只重开界面与网页，脚本、设置都写盘保留，不用去系统里强停 */
    private void confirmRestart() {
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("重启应用？")
                .setMessage("会重开界面并回到上次的网址，脚本列表与全局设置都保留。\n\n执行中的脚本会被停止。")
                .setNegativeButton("取消", null)
                .setPositiveButton("立即重启", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        try { saveData(); } catch (Throwable ignored) { }
                        try {
                            android.content.Intent it = getPackageManager().getLaunchIntentForPackage(getPackageName());
                            if (it != null) {
                                it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(it);
                            }
                        } catch (Throwable ignored) { }
                        android.os.Process.killProcess(android.os.Process.myPid());
                    }
                })
                .show();
    }

    private void showAbout() {
        String ver = appVer();
        long apk = 0;
        try { apk = new java.io.File(getApplicationInfo().sourceDir).length(); } catch (Throwable ignored) { }
        long dataSize = sizeOf(getFilesDir());
        long cacheSize = sizeOf(getCacheDir());
        long trSize = sizeOf(new java.io.File(getFilesDir(), "trpack"));
        String txt = "浏览器 + 步骤式自动化脚本 + 网页录制。\n全部免费，没有会员、卡密、次数限制。\n\n"
                + "· 安装包：" + mb(apk) + "\n"
                + "· 数据（脚本/设置/日志）：" + mb(dataSize) + "\n"
                + "　　其中网页翻译包：" + mb(trSize) + "\n"
                + "· 临时缓存：" + mb(cacheSize) + "\n\n"
                + "占地方的大头是验证码识别引擎（模型 13 兆 + 运行库 16 兆），"
                + "为了不用装别家插件就能端上认验证码才带的。";
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("自动浏览器 Pro" + (ver == null || ver.length() == 0 ? "" : " " + ver))
                .setMessage(txt)
                .setPositiveButton("知道了", null)
                .setNeutralButton("清理翻译包", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            java.io.File dir = new java.io.File(getFilesDir(), "trpack");
                            java.io.File[] fs = dir.listFiles();
                            if (fs != null) for (java.io.File f : fs) f.delete();
                            Toast.makeText(MainActivity.this, "网页翻译包已清空（再翻会重新生成）", Toast.LENGTH_SHORT).show();
                        } catch (Throwable ignored) { }
                    }
                })
                .setNegativeButton("清临时缓存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            long before = sizeOf(getCacheDir());
                            web.clearCache(true);
                            java.io.File[] fs = getCacheDir().listFiles();
                            if (fs != null) for (java.io.File f : fs) sizeOfDel(f);
                            Toast.makeText(MainActivity.this, "已清 " + mb(before), Toast.LENGTH_SHORT).show();
                        } catch (Throwable ignored) { }
                    }
                })
                .show();
    }

    /** 4.14.92：脚本兼容自检，全部离线跑，不执行任何网页动作 */
    private void showSelfTest() {
        final String report = SelfTest.runReport();
        TextView tv = new TextView(this);
        tv.setText(report);
        tv.setTextSize(10.5f);
        tv.setTextColor(0xFFE8EDF4);
        tv.setTextIsSelectable(true);
        try { tv.setTypeface(android.graphics.Typeface.MONOSPACE); } catch (Throwable ignored) { }
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF202020);
        sv.addView(tv, new ScrollView.LayoutParams(-1, -2));
        int h = getResources().getDisplayMetrics().heightPixels;
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, (int) (h * 0.62f)));
        darkDialog("脚本兼容自检", sv, new String[] { "复制结果", "关闭" }, new Runnable[] {
                new Runnable() {
                    public void run() {
                        try {
                            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("脚本兼容自检", report));
                            Toast.makeText(MainActivity.this, "自检结果已复制", Toast.LENGTH_SHORT).show();
                        } catch (Throwable ignored) { }
                    }
                }, null
        });
        logMsg("（脚本兼容自检）" + (SelfTest.failCount() == 0 ? "ALL PASS" : SelfTest.failCount() + " 项失败"));
    }

    private void sizeOfDel(java.io.File f) {
        if (f == null) return;
        if (f.isDirectory()) {
            java.io.File[] fs = f.listFiles();
            if (fs != null) for (java.io.File c : fs) sizeOfDel(c);
        }
        f.delete();
    }


    /** 顶部“前往”：把地址栏内容当网址/搜索词打开 */
    /** 顶部 ▶：打开地址栏里输入的网址（原版右上角就是"打开网页"） */
    private void goUrl() {
        String u = urlBar.getText() == null ? "" : urlBar.getText().toString().trim();
        if (u.length() == 0) {
            urlBar.requestFocus();
            try {
                android.view.inputmethod.InputMethodManager im =
                        (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                im.showSoftInput(urlBar, 0);
            } catch (Throwable ignored) { }
            return;
        }
        if (!u.contains("://") && !u.startsWith("file:")) {
            if (u.contains(" ") || u.indexOf('.') < 0) u = "https://www.baidu.com/s?wd=" + android.net.Uri.encode(u);
            else u = "https://" + u;
        }
        logMsg("打开：" + u);
        if (u.contains("://") && !u.startsWith("http") && !u.startsWith("file")) {
            handleScheme(u);
            return;
        }
        if (running) {
            // 执行中手滑回车：直接把执行页面顶掉，后面步骤全对着另一个页面点
            final String nu = u;
            new AlertDialog.Builder(this, R.style.ABDialog)
                    .setTitle("脚本正在执行")
                    .setMessage("现在跳到\n" + nu + "\n会把执行中的页面换掉，剩下的步骤就全落空了。")
                    .setPositiveButton("继续执行（不跳转）", null)
                    .setNegativeButton("停止并跳转", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            stopRun("地址栏跳转");
                            web.loadUrl(nu);
                        }
                    })
                    .show();
            return;
        }
        web.loadUrl(u);
        try {
            android.view.inputmethod.InputMethodManager im =
                    (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            im.hideSoftInputFromWindow(urlBar.getWindowToken(), 0);
            urlBar.clearFocus();
        } catch (Throwable ignored) { }
    }


    /* ---------------- 系统设置 ---------------- */

    /* ---------- 设置：原版两 tab 全屏页（设置 / 窗口设置） ---------- */

    private FrameLayout settingsLayer;
    private LinearLayout settingsBody;

    private static final String[][] SET_TAB = {
            { "屏幕常亮", "执行脚本时保持亮屏，不会中途锁屏", "keep_on", "sw", "常用" },
            { "载入图片", "关闭可省流量，个别网页会显示不全", "load_image", "swT", "常用" },
            { "全屏显示", "隐藏状态栏，网页显示区域更大", "full_screen", "sw", "常用" },
            { "夜间模式", "网页整页反色护眼，图片自动二次反色", "night", "sw", "常用" },
            { "手势控制", "网页内左滑后退、右滑前进", "gesture", "swT", "常用" },
            { "某步失败就停止", "默认关闭：哪一步失败就在原地标红，脚本继续走下一步；打开才立刻停", "fail_stop", "sw", "常用" },
            { "保存浏览历史", "记录打开过的 http/https 网址，关闭后不留痕", "save_history", "swT", "常用" },
            { "本地主题", "按所在城市换 3D 主题；只取城市不存坐标，也可手动选", "local_theme", "act", "常用" },
            { "网页字体大小", "只改网页里的字，界面大小不变", "fontsize", "val", "网页" },
            { "清除缓存", "清空网页缓存与历史记录", "clear", "act", "网页" },
            { "秒开缓存", "回访站点直接读本地缓存，打开更快", "fast_cache", "sw", "网页" },
            { "拦截 APP 跳转", "网页拉你去装 APP 时直接拦下", "block_app", "sw", "网页" },
            { "自动清弹层", "每次加载完自动清掉弹窗与吸顶条", "auto_unmask", "sw", "网页" },
            { "翻译本页", "把当前网页翻成中文", "trans_page", "act", "网页" },
            { "自动翻译", "外文网页打开后自动译成中文", "auto_trans", "sw", "网页" },
            { "网页载入失败重试", "执行脚本时页面打不开，自动重新载入几次", "net_retry", "val", "网页" },
            { "禁止页面跳转", "拦下网页未经点击的自动跳转", "forbid_redirect", "sw", "网页" },
            { "表单提交优化", "手动点提交按钮时使用更兼容的实现", "form_submit", "swT", "网页" },
            { "跳转结束再继续", "页面连续跳转时，等地址稳定后再走下一步", "redirect_wait", "swT", "脚本" },
            { "载入失败自动暂停", "执行中页面打不开就暂停并提示，不空跑后续步骤", "load_fail_pause", "swT", "脚本" },
            { "完整显示子脚本", "脚本列表展开逻辑脚本的分支内容", "show_sub", "swT", "脚本" },
            { "更安全脚本打包", "打包使用新格式，旧版 3.2 及以前可能打不开", "safe_pack", "swT", "脚本" },
            { "脚本兼容自检", "导入→归一→导出回环，30 类逐项跑一遍，直接看哪类丢字段", "selftest", "act", "脚本" },
            { "窗口最大页面缓存", "每个窗口保留多少页可后退，低内存机调低", "page_cache", "val", "性能" },
            { "后台窗口冻结", "切走的空闲窗口暂停渲染与定时器，跑脚本的窗口不冻结，切回自动恢复", "freeze_bg", "swT", "性能" },
            { "活跃窗口池", "保留几个后台 WebView 做热切换；0=不限制（窗口总数始终不设上限）", "warm_max", "val", "性能" },
            { "历史保存天数", "超过天数的浏览历史自动清掉", "history_days", "val", "性能" },
            { "页面图像缓存", "前进后退时显示页面缩略图，低配机可关", "view_cache", "swT", "性能" },
            { "找可用地址", "按域名解析找出还能打开的地址", "findlive", "act", "工具" },
            { "修改首页文件", "改首页的按钮与链接，存盘立即生效", "homeeditor", "act", "工具" },
            { "规则设置", "脚本生效范围与替换规则", "rules", "act", "工具" },
            { "多窗口标识", "自动分配策略、标识库与不重复检查", "uacenter", "act", "工具" },
            { "浏览器标识(UA)", "按系统族群选 UA，每窗独立身份包", "ua", "act", "工具" },
            { "代理服务器", "HTTP 代理、节点池与自动切换", "proxy", "act", "工具" },
            { "窗口 Cookie 容器", "查看每个窗口的 Cookie 数量，可单独清空", "cookie_pool", "act", "工具" },
            { "禁用系统休眠", "脚本运行期间保持网络唤醒，锁屏也不断", "no_sleep", "sw", "系统" },
            { "离开模式", "主界面 5 分钟无操作自动收起，脚本照跑", "leave_mode", "swT", "系统" },
            { "展示加载不全页面", "网络差时保留半截页面，不跳本地错误页", "show_incomplete", "swT", "系统" },
            { "每窗 Cookie 隔离", "同一网站多窗口各自保存登录态，切窗自动切换", "cookie_iso", "swT", "系统" },
            { "检查更新", "启动时自动提示，也可手动点这里", "update", "act", "关于" },
            { "重启应用", "清掉运行态重开，脚本与设置都保留", "restart", "act", "关于" },
            { "关于自动浏览器", "版本 %v · 自研版", "about", "act", "关于" }
    };

    /* ---------------- 4.18 本地主题 / 城市元素 ---------------- */

    private boolean themeDialogOpen = false;

    private void refreshThemeChrome() {
        try {
            View topBar = findViewById(R.id.top_bar);
            View bottomBar = findViewById(R.id.bottom_bar);
            if (topBar != null) topBar.setBackgroundDrawable(UiKit.glass(this, 20, true));
            if (bottomBar != null) bottomBar.setBackgroundDrawable(UiKit.glass(this, 22, true));
            if (urlBar != null) {
                urlBar.setBackgroundDrawable(UiKit.input(this));
                urlBar.setTextColor(UiTheme.pack().text);
                urlBar.setHintTextColor(UiTheme.pack().textFaint);
            }
            if (backdrop != null) backdrop.setPack(UiTheme.pack());
            if (settingsLayer != null) {
                paintAppBg(settingsLayer);
                if (settingsBody != null) renderSettings();
            }
        } catch (Throwable ignored) { }
    }

    private void applyLocalTheme(ThemePack p, boolean located, String msg) {
        UiTheme.apply(p);
        try {
            Window win = getWindow();
            if (win != null) {
                win.setStatusBarColor(UiTheme.darken(p.bgTop, 0.10f));
                win.setNavigationBarColor(UiTheme.darken(p.bgBottom, 0.18f));
            }
        } catch (Throwable ignored) { }
        refreshThemeChrome();
        if (msg != null && msg.length() > 0) {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        }
    }

    private void maybeShowThemeIntro() {
        try {
            android.content.SharedPreferences sp = getSharedPreferences("ab_ui", 0);
            if (sp.getBoolean("theme_intro", false)) return;
            if (themeDialogOpen) return;
            themeDialogOpen = true;
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(16), dp(12), dp(16), dp(8));
            TextView txt = new TextView(this);
            txt.setText("4.18 起界面是「3D 梦幻版」。开启定位后只读取你所在的城市，用来换当地纹样与配色；坐标用完即丢，不写盘、不上传。不开启也能用通用「山河云纹」，并可随时手动选城市。");
            txt.setTextSize(12.5f);
            txt.setTextColor(UiTheme.pack().textDim);
            txt.setLineSpacing(dp(3), 1f);
            box.addView(txt, new LinearLayout.LayoutParams(-1, -2));
            final Dialog d = UiDialog.show(this, "本地主题（只取城市）", box, "先不用", "去获取", new UiDialog.Action() {
                public void run(Dialog dd) {
                    themeDialogOpen = false;
                    getSharedPreferences("ab_ui", 0).edit().putBoolean("theme_intro", true).apply();
                }
            }, new UiDialog.Action() {
                public void run(Dialog dd) {
                    themeDialogOpen = false;
                    getSharedPreferences("ab_ui", 0).edit().putBoolean("theme_intro", true).apply();
                    startLocationTheme();
                }
            }, false, false);
            d.setOnDismissListener(new DialogInterface.OnDismissListener() {
                public void onDismiss(DialogInterface dd) { themeDialogOpen = false; }
            });
        } catch (Throwable ignored) { themeDialogOpen = false; }
    }

    private void showLocalThemeDialog() {
        if (themeDialogOpen) return;
        themeDialogOpen = true;
        final Dialog[] holder = new Dialog[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(6));

        UiList cur = new UiList(this);
        cur.header("当前主题", UiTheme.pack().title());
        cur.row("城市 / 省份", UiTheme.pack().located()
                ? (UiTheme.pack().city + (UiTheme.pack().province.length() > 0 ? " · " + UiTheme.pack().province : ""))
                : "未设置，使用通用山河云纹");
        cur.row("隐私边界", "只保存城市名；坐标不落盘、不上传、不共享", null, 0, null);
        box.addView(cur, new LinearLayout.LayoutParams(-1, -2));

        TextView use = UiKit.button(this, "使用当前位置（只取城市）", true);
        use.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { themeDialogOpen = false; startLocationTheme(); }
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(-1, dp(46));
        lp1.topMargin = dp(10);
        box.addView(use, lp1);

        TextView manual = UiKit.button(this, "手动选择城市", false);
        manual.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try { if (holder[0] != null) holder[0].dismiss(); } catch (Throwable ignored) { }
                themeDialogOpen = false;
                showCityPicker();
            }
        });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, dp(46));
        lp2.topMargin = dp(8);
        box.addView(manual, lp2);

        TextView reset = UiKit.button(this, "恢复通用主题", false);
        reset.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try { if (holder[0] != null) holder[0].dismiss(); } catch (Throwable ignored) { }
                themeDialogOpen = false;
                LocalThemeEngine.clearSaved(MainActivity.this);
                applyLocalTheme(ThemePack.generic(), false, "已恢复通用主题");
            }
        });
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(-1, dp(46));
        lp3.topMargin = dp(8);
        box.addView(reset, lp3);

        final Dialog d = UiDialog.show(this, "本地主题", box, "关闭", null, new UiDialog.Action() {
            public void run(Dialog dd) { themeDialogOpen = false; }
        }, null, false, false);
        holder[0] = d;
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface dd) { themeDialogOpen = false; }
        });
    }

    private void startLocationTheme() {
        if (!LocalThemeEngine.hasPermission(this)) {
            Toast.makeText(this, "请允许定位权限；拒绝也不影响使用，可手动选城市", Toast.LENGTH_LONG).show();
            LocalThemeEngine.requestPermission(this);
            return;
        }
        final Dialog wait = UiDialog.show(this, "正在定位", simpleThemeText("只读取城市，8 秒内没结果就自动回退。"), "取消", null,
                new UiDialog.Action() { public void run(Dialog d) { } }, null, false, false);
        LocalThemeEngine.locate(this, new LocalThemeEngine.Callback() {
            public void onResult(ThemePack p, boolean located, String message) {
                try { if (wait != null && wait.isShowing()) wait.dismiss(); } catch (Throwable ignored) { }
                applyLocalTheme(p, located, message);
            }
        });
    }

    private View simpleThemeText(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(12.5f);
        t.setTextColor(UiTheme.pack().textDim);
        t.setPadding(dp(16), dp(14), dp(16), dp(16));
        return t;
    }

    private void showCityPicker() {
        final UiList list = new UiList(this);
        list.header("选择城市", "只换纹样与配色；不会记录坐标");
        final Dialog[] ref = new Dialog[1];
        final String[] q = { "" };
        list.search("搜索城市，例如：重庆、杭州、三亚", new UiList.Query() {
            public void onQuery(String text) { q[0] = text; fillCityRows(list, q[0], ref[0]); }
        });
        fillCityRows(list, "", null);
        final Dialog d = UiDialog.show(this, "手动选择城市", list, "取消", null, new UiDialog.Action() {
            public void run(Dialog dd) { }
        }, null, true, true);
        ref[0] = d;
    }

    private void fillCityRows(UiList list, String query, final Dialog dlg) {
        if (list == null) return;
        String q = query == null ? "" : query.trim();
        list.clearRows();
        list.section("全部城市");
        int n = 0;
        for (int i = 0; i < LocalThemeEngine.CITY_OPTIONS.length; i++) {
            final String city = LocalThemeEngine.CITY_OPTIONS[i][0];
            final String province = LocalThemeEngine.CITY_OPTIONS[i][1];
            if (q.length() > 0 && !city.contains(q) && !province.contains(q)) continue;
            boolean sel = city.equals(UiTheme.pack().city);
            final UiRow row = new UiRow(this);
            row.set(city, province, 0, sel ? "当前" : null, UiTheme.pack().accent, !sel, new View.OnClickListener() {
                public void onClick(View v) {
                    ThemePack p = LocalThemeEngine.applyManual(MainActivity.this, city, province);
                    applyLocalTheme(p, true, "已切换为 " + p.title());
                    try { if (dlg != null && dlg.isShowing()) dlg.dismiss(); } catch (Throwable ignored) { }
                    themeDialogOpen = false;
                }
            });
            if (list.rowCount() > 0) {
                list.addRow(row);
            } else {
                list.addRow(row);
            }
            n++;
        }
        list.showEmpty("没有匹配的城市，试试省名或城市名");
        list.footer("未收录城市回退「山河云纹」，并保留城市名铭牌。");
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == LocalThemeEngine.REQ_LOCATION) {
            boolean ok = false;
            if (res != null) for (int r : res) if (r == android.content.pm.PackageManager.PERMISSION_GRANTED) { ok = true; break; }
            if (ok) startLocationTheme();
            else {
                themeDialogOpen = false;
                Toast.makeText(this, "未授权定位，继续使用通用主题；可手动选城市", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showSettings() {
        if (settingsLayer != null) return;
        final FrameLayout layer = new FrameLayout(this);
        settingsLayer = layer;
        paintAppBg(layer);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        layer.addView(col, new FrameLayout.LayoutParams(-1, -1));

        UiToolbar top = new UiToolbar(this, "设置", new View.OnClickListener() {
            public void onClick(View v) { closeSettings(); }
        });
        top.subtitle("4.19.1 · " + UiTheme.pack().title());
        LinearLayout.LayoutParams topLp = new LinearLayout.LayoutParams(-1, dp(52));
        topLp.setMargins(dp(10), dp(8), dp(10), 0);
        col.addView(top, topLp);

        View line = new View(this);
        line.setBackgroundColor(0x1FFFFFFF);
        line.setVisibility(View.GONE);

        ScrollView sv = new ScrollView(this);
        settingsBody = new LinearLayout(this);
        settingsBody.setOrientation(LinearLayout.VERTICAL);
        settingsBody.setPadding(dp(14), dp(12), dp(14), dp(28));
        sv.addView(settingsBody, new LinearLayout.LayoutParams(-1, -2));
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        renderSettings();
        ((ViewGroup) findViewById(android.R.id.content)).addView(layer, new FrameLayout.LayoutParams(-1, -1));
    }



    private void closeSettings() {
        if (settingsLayer != null) {
            ((ViewGroup) findViewById(android.R.id.content)).removeView(settingsLayer);
            settingsLayer = null;
        }
    }

    private void renderSettings() {
        if (settingsBody == null) return;
        settingsBody.removeAllViews();
        /* 分组卡片默认全部收起，点组名才展开，避免一屏拉不到头 */
        String lastGroup = null;
        LinearLayout card = null;
        for (int i = 0; i < SET_TAB.length; i++) {
            final String g = SET_TAB[i].length > 4 ? SET_TAB[i][4] : "通用";
            if (lastGroup == null || !g.equals(lastGroup)) {
                lastGroup = g;
                int count = 0;
                for (int j = 0; j < SET_TAB.length; j++) {
                    String gg = SET_TAB[j].length > 4 ? SET_TAB[j][4] : "通用";
                    if (gg.equals(g)) count++;
                }
                card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackgroundDrawable(DreamUi.raised(this, 20, false));
                card.setVisibility(View.GONE);
                final LinearLayout cardRef = card;
                final int groupCount = count;
                TextView head = new TextView(this);
                head.setText("▸  " + g + "　" + groupCount);
                head.setTextSize(14f);
                head.setTextColor(UiTheme.pack().text);
                head.setTypeface(head.getTypeface(), android.graphics.Typeface.BOLD);
                head.setBackgroundDrawable(UiKit.ghost(this, 18));
                head.setPadding(dp(16), dp(14), dp(16), dp(14));
                head.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        TextView tv = (TextView) v;
                        boolean show = cardRef.getVisibility() != View.VISIBLE;
                        cardRef.setVisibility(show ? View.VISIBLE : View.GONE);
                        tv.setText((show ? "▾  " : "▸  ") + g + "　" + groupCount);
                    }
                });
                settingsBody.addView(head);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
                clp.bottomMargin = dp(10);
                settingsBody.addView(card, clp);
            }
            String nextGroup = (i + 1 < SET_TAB.length && SET_TAB[i + 1].length > 4)
                    ? SET_TAB[i + 1][4] : lastGroup;
            boolean last = (i + 1 >= SET_TAB.length) || !nextGroup.equals(lastGroup);
            card.addView(settingRow(SET_TAB[i][0], SET_TAB[i][1], SET_TAB[i][2],
                    SET_TAB[i][3], last), new LinearLayout.LayoutParams(-1, -2));
        }
        TextView foot = new TextView(this);
        foot.setText("分组默认收起，点组名展开。");
        foot.setTextSize(10f);
        foot.setTextColor(UiTheme.pack().textFaint);
        foot.setPadding(dp(6), dp(2), dp(6), 0);
        settingsBody.addView(foot, new LinearLayout.LayoutParams(-1, -2));
    }

    private View groupRow(String name) {
        TextView t = new TextView(this);
        t.setText(name);
        t.setTextSize(10.5f);
        t.setTextColor(0xFF8792A1);
        t.setPadding(dp(6), dp(8), dp(4), dp(8));
        try { t.setLetterSpacing(0.08f); } catch (Throwable ignored) { }
        return t;
    }

    private void paintSwitch(TextView v, boolean on) {
        v.setText(on ? "●  已开启" : "○  已关闭");
        v.setTextSize(10.5f);
        v.setTextColor(on ? UiTheme.pack().onAccent : UiTheme.pack().textDim);
        v.setGravity(Gravity.CENTER);
        v.setMinWidth(dp(66));
        v.setPadding(dp(8), 0, dp(8), 0);
        v.setBackgroundDrawable(on ? UiKit.primary(this) : UiKit.ghost(this, 14));
        try {
            v.setTypeface(v.getTypeface(), on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        } catch (Throwable ignored) { }
    }

    private View settingRow(String name, String summary, final String key, String kind, boolean last) {
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(12), dp(12));
        android.graphics.drawable.RippleDrawable rd = null;
        try {
            rd = new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x1FFFFFFF), null, roundBox(0x00000000, 0, 0));
        } catch (Throwable ignored) { }
        if (rd != null) row.setBackgroundDrawable(rd);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(name);
        t.setTextSize(13.5f);
        t.setTextColor(UiTheme.pack().text);
        col.addView(t, new LinearLayout.LayoutParams(-1, -2));
        if (summary != null && summary.indexOf("%v") >= 0) summary = summary.replace("%v", appVerName());
        if (summary != null && summary.length() > 0) {
            TextView sm = new TextView(this);
            sm.setText(summary);
            sm.setTextSize(10.5f);
            sm.setTextColor(UiTheme.pack().textDim);
            sm.setPadding(0, dp(3), 0, 0);
            col.addView(sm, new LinearLayout.LayoutParams(-1, -2));
        }
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

        final TextView ctl = new TextView(this);
        ctl.setGravity(Gravity.CENTER);

        if ("sw".equals(kind) || "swT".equals(kind)) {
            final boolean def = "swT".equals(kind);
            final boolean[] on = { uiFlag(key, def) };
            paintSwitch(ctl, on[0]);
            ctl.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    on[0] = !on[0];
                    paintSwitch(ctl, on[0]);
                    setUiFlag(key, on[0]);
                    applySetting(key, on[0]);
                }
            });
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { ctl.performClick(); }
            });
            row.addView(ctl, new LinearLayout.LayoutParams(dp(64), dp(30)));
        } else if ("val".equals(kind)) {
            ctl.setText(settingValue(key) + "  ›");
            ctl.setTextSize(12.5f);
            ctl.setTextColor(UiTheme.pack().accent2);
            ctl.setBackgroundDrawable(roundBox(0xFF232A33, 0xFF313946, 9));
            ctl.setPadding(dp(10), dp(6), dp(10), dp(6));
            ctl.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    cycleValue(key);
                    ctl.setText(settingValue(key) + "  ›");
                }
            });
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { ctl.performClick(); }
            });
            row.addView(ctl, new LinearLayout.LayoutParams(-2, -2));
        } else {
            ctl.setText("›");
            ctl.setTextSize(16);
            ctl.setTextColor(UiTheme.pack().textFaint);
            row.addView(ctl, new LinearLayout.LayoutParams(dp(22), -2));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { settingAction(key); }
            });
        }

        holder.addView(row, new LinearLayout.LayoutParams(-1, -2));
        if (!last) {
            View dv = new View(this);
            dv.setBackgroundColor(0x1FFFFFFF);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(1));
            dlp.leftMargin = dp(14);
            holder.addView(dv, dlp);
        }
        return holder;
    }

    /**
     * 原版「窗口最大页面缓存」对应的 WebSettings.setPageCacheCapacity 是隐藏接口。
     * 这里先走反射，系统 WebView 不提供时返回 false，由调用方明确提示，不静默假装生效。
     */
    private static java.lang.reflect.Method pageCacheMethod;
    private static boolean pageCacheMethodLooked;

    private boolean applyPageCacheTo(WebView vw) {
        if (vw == null) return false;
        int pages = getSharedPreferences("ab_ui", 0).getInt("page_cache", 7);
        try {
            if (!pageCacheMethodLooked) {
                pageCacheMethodLooked = true;
                try { pageCacheMethod = WebSettings.class.getMethod("setPageCacheCapacity", int.class); }
                catch (Throwable ignored) { pageCacheMethod = null; }
            }
            if (pageCacheMethod == null) return false;
            pageCacheMethod.invoke(vw.getSettings(), Integer.valueOf(pages));
            return true;
        } catch (Throwable ignored) { return false; }
    }

    private int applyPageCacheToAll() {
        int ok = 0;
        for (int i = 0; i < winStore.webs.size(); i++) {
            WebView vw = winStore.webs.get(i);
            if (vw != null && applyPageCacheTo(vw)) ok++;
        }
        if (web != null && winIndexOf(web) < 0 && applyPageCacheTo(web)) ok++;
        return ok;
    }

    private String settingValue(String key) {
        if ("fontsize".equals(key)) {
            int z = getSharedPreferences("ab_ui", 0).getInt("text_zoom", 100);
            return z + "%";
        }
        if ("net_retry".equals(key)) return getSharedPreferences("ab_ui", 0).getInt("net_retry", 2) + " 次";
        if ("page_cache".equals(key)) return getSharedPreferences("ab_ui", 0).getInt("page_cache", 7) + " 页";
        if ("warm_max".equals(key)) {
            int w = getSharedPreferences("ab_ui", 0).getInt("warm_max", 3);
            return w <= 0 ? "不限制" : w + " 窗";
        }
        if ("history_days".equals(key)) return getSharedPreferences("ab_ui", 0).getInt("history_days", 4) + " 天";
        return "";
    }

    private void cycleValue(String key) {
        android.content.SharedPreferences.Editor e = getSharedPreferences("ab_ui", 0).edit();
        if ("fontsize".equals(key)) {
            int z = getSharedPreferences("ab_ui", 0).getInt("text_zoom", 100);
            z = z >= 130 ? 80 : z + 15;
            e.putInt("text_zoom", z).apply();
            for (int i = 0; i < winStore.webs.size(); i++) {
                WebView vw = winStore.webs.get(i);
                if (vw != null) vw.getSettings().setTextZoom(z);
            }
            if (web != null) web.getSettings().setTextZoom(z);
            Toast.makeText(this, "网页字体 " + z + "%", Toast.LENGTH_SHORT).show();
        } else if ("net_retry".equals(key)) {
            int[] vs = { 1, 2, 3, 5, 7, 15, 30 };
            int cur = getSharedPreferences("ab_ui", 0).getInt("net_retry", 2);
            int next = vs[0];
            for (int i = 0; i < vs.length; i++) if (vs[i] == cur) next = vs[(i + 1) % vs.length];
            e.putInt("net_retry", next).apply();
            Toast.makeText(this, "载入失败重试 " + next + " 次", Toast.LENGTH_SHORT).show();
        } else if ("page_cache".equals(key)) {
            int[] vs = { 1, 3, 5, 7, 10, 20 };
            int cur = getSharedPreferences("ab_ui", 0).getInt("page_cache", 7);
            int next = vs[0];
            for (int i = 0; i < vs.length; i++) if (vs[i] == cur) next = vs[(i + 1) % vs.length];
            e.putInt("page_cache", next).apply();
            int ok = applyPageCacheToAll();
            if (ok > 0) Toast.makeText(this, "每个窗口保留 " + next + " 页可后退", Toast.LENGTH_SHORT).show();
            else Toast.makeText(this, "已记为 " + next + " 页；当前系统 WebView 不提供单独设置页缓存，保留系统默认", Toast.LENGTH_LONG).show();
        } else if ("warm_max".equals(key)) {
            int[] vs = { 0, 1, 2, 3, 5, 8 };
            int cur = getSharedPreferences("ab_ui", 0).getInt("warm_max", 3);
            int next = vs[0];
            for (int i = 0; i < vs.length; i++) if (vs[i] == cur) next = vs[(i + 1) % vs.length];
            e.putInt("warm_max", next).apply();
            warmMax = next;
            enforceWarmPool();
            Toast.makeText(this, next <= 0 ? "活跃窗口池：不限制后台 WebView（窗口总数仍无上限）"
                    : "活跃窗口池：保留 " + next + " 个后台窗口，其余按 LRU 降冷", Toast.LENGTH_SHORT).show();
        } else if ("history_days".equals(key)) {
            int[] vs = { 1, 4, 7, 15, 30 };
            int cur = getSharedPreferences("ab_ui", 0).getInt("history_days", 4);
            int next = vs[0];
            for (int i = 0; i < vs.length; i++) if (vs[i] == cur) next = vs[(i + 1) % vs.length];
            e.putInt("history_days", next).apply();
            pruneUrlHist();
            Toast.makeText(this, "浏览历史保留 " + next + " 天", Toast.LENGTH_SHORT).show();
        }
    }

    private void settingAction(String key) {
        if ("findlive".equals(key)) { closeSettings(); showFindLivePanel(null); return; }
        if ("local_theme".equals(key)) { showLocalThemeDialog(); return; }
        if ("homeeditor".equals(key)) { closeSettings(); showHomeEditor(); return; }
        if ("rules".equals(key)) { closeSettings(); showUserScripts(); return; }
        if ("trans_page".equals(key)) { closeSettings(); translatePage(false); return; }
        if ("ua".equals(key)) uaDialog();
        else if ("uacenter".equals(key)) { closeSettings(); uaCenterDialog(); }
        else if ("cookie_pool".equals(key)) { showCookiePool(); }
        else if ("proxy".equals(key)) { closeSettings(); showProxy(); }
        else if ("selftest".equals(key)) { showSelfTest(); }
        else if ("clear".equals(key)) {
            try {
                for (int i = 0; i < winStore.webs.size(); i++) {
                    WebView vw = winStore.webs.get(i);
                    if (vw != null) { vw.clearHistory(); vw.clearCache(true); }
                }
                if (web != null) { web.clearCache(true); web.clearHistory(); }
                Toast.makeText(this, "缓存与全部窗口的历史导航已清除", Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) { }
        }
        else if ("restart".equals(key)) confirmRestart();
        else if ("update".equals(key)) {
            final String[] items = { "立即检查更新", "修改更新地址", "恢复启动自动提示" };
            new AlertDialog.Builder(this, R.style.ABDialog)
                    .setTitle("版本更新")
                    .setItems(items, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int which) {
                            if (which == 0) { closeSettings(); UpdateChecker.check(MainActivity.this, true); }
                            else if (which == 1) {
                                final EditText in = darkInput("更新地址", "指向更新描述 JSON 的直链",
                                        getSharedPreferences("ab_ui", 0).getString("update_url", UpdateChecker.DEFAULT_URL));
                                LinearLayout box = new LinearLayout(MainActivity.this);
                                box.setOrientation(LinearLayout.VERTICAL);
                                box.setPadding(dp(14), dp(4), dp(14), dp(4));
                                box.addView(in);
                                showDark("更新地址", box, "保存", new Runnable() {
                                    public void run() {
                                        getSharedPreferences("ab_ui", 0).edit().putString("update_url", in.getText().toString().trim()).apply();
                                        Toast.makeText(MainActivity.this, "已保存", Toast.LENGTH_SHORT).show();
                                    }
                                });
                            } else {
                                getSharedPreferences("ab_ui", 0).edit().putInt("update_ignore", 0).apply();
                                Toast.makeText(MainActivity.this, "已恢复，发现新版本会再次提示", Toast.LENGTH_SHORT).show();
                            }
                        }
                    }).show();
        }
        else if ("about".equals(key)) showAbout();
    }

    private void applySetting(String key, boolean on) {
        try {
            if ("keep_on".equals(key)) {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            } else if ("load_image".equals(key)) {
                for (int i = 0; i < winStore.webs.size(); i++) {
                    WebView vw = winStore.webs.get(i);
                    if (vw != null) vw.getSettings().setBlockNetworkImage(!on);
                }
                if (web != null) {
                    web.getSettings().setBlockNetworkImage(!on);
                    web.reload();
                }
            } else if ("night".equals(key)) {
                nightMode = on;
                applyNightToAll();
                Toast.makeText(this, on ? "夜间模式已开启（所有窗口即时生效）" : "夜间模式已关闭", Toast.LENGTH_SHORT).show();
            } else if ("cookie_iso".equals(key)) {
                cookieIsolation = on;
                saveWinCookieJars();
                Toast.makeText(this, on ? "每窗 Cookie 隔离已开启：切窗会按本窗容器切换登录态"
                        : "已关闭 Cookie 隔离：所有窗口共用系统 Cookie", Toast.LENGTH_LONG).show();
                if (on && web != null) { try { web.reload(); } catch (Throwable ignored) { } }
            } else if ("gesture".equals(key)) {
                gestureOn = on;
                Toast.makeText(this, on ? "手势已开启：网页内左滑后退、右滑前进" : "手势已关闭", Toast.LENGTH_SHORT).show();
            } else if ("save_history".equals(key)) {
                saveHistoryOn = on;
                if (!on) { urlHist.clear(); try { getSharedPreferences("ab", MODE_PRIVATE).edit().remove("url_hist").apply(); } catch (Throwable ignored) { } }
                Toast.makeText(this, on ? "已开启浏览历史记录" : "已关闭：历史已清空，之后不再记录", Toast.LENGTH_SHORT).show();
            } else if ("load_fail_pause".equals(key)) {
                loadFailPause = on;
                Toast.makeText(this, on ? "已开启：页面打不开时自动暂停脚本" : "已关闭：页面打不开也继续下一步", Toast.LENGTH_SHORT).show();
            } else if ("no_sleep".equals(key)) {
                noSleep = on;
                syncWakeLock();
                Toast.makeText(this, on ? "已开启：脚本运行期间保持唤醒" : "已关闭系统休眠抑制", Toast.LENGTH_SHORT).show();
            } else if ("freeze_bg".equals(key)) {
                freezeBg = on;
                if (on) freezeIdleWindows();
                else resumeAllWindows();
                Toast.makeText(this, on ? "已开启后台冻结：空闲窗口不再空转，切回自动恢复" : "已关闭后台冻结：所有窗口保持活跃", Toast.LENGTH_SHORT).show();
            } else if ("view_cache".equals(key)) {
                viewCache = on;
                for (int i = 0; i < winStore.webs.size(); i++) {
                    try { winStore.webs.get(i).setDrawingCacheEnabled(on); } catch (Throwable ignored) { }
                }
                Toast.makeText(this, on ? "已开启页面图像缓存" : "已关闭页面图像缓存", Toast.LENGTH_SHORT).show();
            } else if ("show_incomplete".equals(key)) {
                showIncomplete = on;
                Toast.makeText(this, on ? "已开启：加载不全也保留页面" : "已关闭：加载失败显示本地错误页", Toast.LENGTH_SHORT).show();
            } else if ("redirect_wait".equals(key)) {
                redirectWait = on;
                Toast.makeText(this, on ? "已开启：等网页跳转结束再继续" : "已关闭：页面完成就继续", Toast.LENGTH_SHORT).show();
            } else if ("forbid_redirect".equals(key)) {
                forbidRedirect = on;
                Toast.makeText(this, on ? "已开启：拦下未经点击的页面自动跳转" : "已关闭页面跳转拦截", Toast.LENGTH_SHORT).show();
            } else if ("form_submit".equals(key)) {
                Toast.makeText(this, on ? "已开启表单提交优化（录制与多窗口防串号时自动让步）" : "已关闭表单提交优化", Toast.LENGTH_SHORT).show();
            } else if ("safe_pack".equals(key)) {
                Toast.makeText(this, on ? "打包将使用新格式（旧版 3.2 及以前可能打不开）" : "打包使用兼容格式", Toast.LENGTH_SHORT).show();
            } else if ("show_sub".equals(key)) {
                Toast.makeText(this, on ? "脚本列表将完整显示逻辑子脚本" : "脚本列表只显示一层", Toast.LENGTH_SHORT).show();
            } else if ("leave_mode".equals(key)) {
                Toast.makeText(this, on ? "离开模式已开启：主界面 5 分钟无操作自动收起" : "离开模式已关闭", Toast.LENGTH_SHORT).show();
            } else if ("full_screen".equals(key)) {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            } else if ("fast_cache".equals(key)) {
                fastCache = on;
                if (running) {
                    Toast.makeText(this, (on ? "已开启秒开缓存" : "已关闭秒开缓存") + "，脚本执行结束后生效", Toast.LENGTH_SHORT).show();
                } else {
                    web.getSettings().setCacheMode(on ? WebSettings.LOAD_CACHE_ELSE_NETWORK : WebSettings.LOAD_DEFAULT);
                    Toast.makeText(this, on ? "已开启秒开缓存（回访更快）" : "已关闭秒开缓存（每次取最新）", Toast.LENGTH_SHORT).show();
                }
            } else if ("block_app".equals(key)) {
                blockAppJump = on;
                Toast.makeText(this, on ? "已开启：不再被网页拉去 APP" : "已关闭：允许网页唤起 APP", Toast.LENGTH_SHORT).show();
            } else if ("auto_unmask".equals(key)) {
                autoUnmask = on;
                Toast.makeText(this, on ? "已开启：每次加载完自动清弹层/吸顶条" : "已关闭自动清理", Toast.LENGTH_SHORT).show();
            } else if ("dev_mode".equals(key)) {
                devMode = on;
                WebView.setWebContentsDebuggingEnabled(on);
                Toast.makeText(this, on ? "开发者模式已开启：日志会显示每步参数与 JS 返回" : "开发者模式已关闭", Toast.LENGTH_SHORT).show();
            } else if ("fail_stop".equals(key)) {
                Toast.makeText(this, on ? "已开启：某步失败立刻停止" : "已关闭：失败后继续往下走（日志里会标红）", Toast.LENGTH_SHORT).show();
            } else if ("auto_trans".equals(key)) {
                autoTrans = on;
                if (on) translatePage(true);
                Toast.makeText(this, on ? "已开启：打开外文网页自动译成中文" : "已关闭自动翻译", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) { }
    }

    private boolean uiFlag(String key, boolean def) {
        return getSharedPreferences("ab_ui", 0).getBoolean(key, def);
    }

    private void setUiFlag(String key, boolean v) {
        getSharedPreferences("ab_ui", 0).edit().putBoolean(key, v).apply();
    }






    /** 把第 i 个窗口的加载状态写准；窗口结构由 WindowStore 统一保证，不再单独补数组 */
    private void setTabLoading(int i, boolean loading) {
        winStore.ensure();
        if (i < 0 || i >= winStore.size()) return;
        winStore.loading.set(i, Boolean.valueOf(loading));
    }

    private boolean isTabLoading(int i) {
        return i >= 0 && i < winStore.loading.size() && winStore.loading.get(i).booleanValue();
    }

    /** 记一笔「这个窗口最近被用过」，最新的排最前 */
    private void touchTab(String u, String title) {
        if (u == null || u.length() == 0) return;
        tabRecent.remove(u);
        tabRecent.add(0, u);
        while (tabRecent.size() > 20) tabRecent.remove(tabRecent.size() - 1);
    }

    /** 按最近使用时间重排窗口；wid 跟着窗口走，RunCtx 与批量队列不靠下标 */
    private void sortTabsByRecent() {
        int n = winStore.size();
        if (n < 2 || batchMode) return;
        ensureWinSlots();
        final long curWid = tabCurWid;
        java.util.ArrayList<Integer> ord = new java.util.ArrayList<Integer>();
        for (int i = 0; i < n; i++) ord.add(Integer.valueOf(i));
        java.util.Collections.sort(ord, new java.util.Comparator<Integer>() {
            public int compare(Integer a, Integer b) {
                int ia = tabRecent.indexOf(winStore.urls.get(a.intValue()));
                int ib = tabRecent.indexOf(winStore.urls.get(b.intValue()));
                if (ia < 0) ia = 999;
                if (ib < 0) ib = 999;
                if (ia != ib) return ia - ib;
                return a.intValue() - b.intValue();
            }
        });
        winStore.sortByOrder(ord);
        saveWinCookieJars();
        tabCurWid = curWid;
        syncTabCurrent();
        refreshCtxIndexes();
        updateWinBadge();
    }

    private LinearLayout buildTabRow(final Dialog dlg, final int i, final String u) {
        final int idx = i;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(8), dp(6), dp(8));
        boolean cur = i == tabCur;
        row.setBackgroundDrawable(roundBox(cur ? 0xFF324A6B : 0xFF333333, cur ? 0xFF6FA8F5 : 0xFF4A4C52, dp(8)));

        TextView no = new TextView(this);
        no.setText(String.valueOf(i + 1));
        no.setTextSize(i > 999 ? 8.5f : 11f);
        no.setTextColor(0xFFFFFFFF);
        no.setGravity(Gravity.CENTER);
        no.setBackgroundDrawable(roundBox(cur ? 0xFF3D7BFF : 0xFF555861, 0, dp(12)));
        int noDigits = String.valueOf(i + 1).length();
        row.addView(no, new LinearLayout.LayoutParams(dp(Math.max(24, 8 + noDigits * 7)), dp(24)));

        TextView tv = new TextView(this);
        String ti = i < winStore.titles.size() ? winStore.titles.get(i) : "";
        String fb = tabHost(u);
        tv.setText(ti.length() > 0 ? ti : fb);
        tv.setTextSize(12f);
        tv.setTextColor(cur ? 0xFFFFFFFF : 0xFFE2E2E2);
        tv.setMaxLines(1);
        tv.setSingleLine(true);
        tv.setPadding(dp(8), 0, dp(4), 0);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView tag = new TextView(this);
        tag.setText(uaShortLabel(i));
        tag.setTextSize(8.5f);
        tag.setTextColor(hasOwnUa(i) ? 0xFF9CC0FF : 0xFF8A94A2);
        tag.setGravity(Gravity.CENTER);
        tag.setSingleLine(true);
        tag.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tag.setPadding(dp(4), 0, dp(4), 0);
        tag.setBackgroundDrawable(roundBox(hasOwnUa(i) ? 0x332F6BFF : 0x1FFFFFFF,
                hasOwnUa(i) ? 0x665E8DFF : 0x22FFFFFF, dp(8)));
        row.addView(tag, new LinearLayout.LayoutParams(-2, dp(18)));

        TextView st = new TextView(this);
        final boolean ld = isTabLoading(i);
        st.setText(ld ? "⟳" : "✓");
        st.setTextSize(12);
        st.setTextColor(ld ? 0xFF6FA8F5 : 0xFF7FBF7F);
        st.setGravity(Gravity.CENTER);
        row.addView(st, new LinearLayout.LayoutParams(dp(20), dp(24)));

        TextView x = new TextView(this);
        x.setText("✕");
        x.setTextSize(13);
        x.setTextColor(0xFFB8B8B8);
        x.setGravity(Gravity.CENTER);
        row.addView(x, new LinearLayout.LayoutParams(dp(28), dp(28)));
        x.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (winStore.urls.size() <= 1) { Toast.makeText(MainActivity.this, "至少要留一个窗口", Toast.LENGTH_SHORT).show(); return; }
                boolean closedCur = idx == tabCur;
                /* 4.14.96：手动 ✕ 和脚本关窗统一走 removeWindowAt：
                   关掉正在跑的那个窗口会先停它的 RunCtx，再销毁 WebView；
                   关后台窗口只打断它自己的调度令牌，不误伤当前窗口。 */
                removeWindowAt(idx);
                dlg.dismiss();
                if (closedCur) {
                    Toast.makeText(MainActivity.this, "已关闭第 " + (idx + 1) + " 个，切到第 " + (tabCur + 1) + " 个", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(MainActivity.this, "已关闭第 " + (idx + 1) + " 个，当前仍是第 " + (tabCur + 1) + " 个", Toast.LENGTH_SHORT).show();
                }
            }
        });
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (running) {
                    // 脚本正在跑，切窗口等于把执行所在的那一页换掉：后面所有步骤都会对着另一个页面点
                    dlg.dismiss();
                    Toast.makeText(MainActivity.this,
                            "脚本正在执行（第 " + (hlIdx >= 0 ? hlIdx + 1 : 1) + " 步），现在切窗口会把执行页面换掉，先暂停或停止再切",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                touchTab(u, ti);
                dlg.dismiss();
                activateTab(idx, u);
            }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                showRenameTab(dlg, idx, u, ti, v);
                return true;
            }
        });
        return row;
    }

    /** 长按窗口项：弹出贴行小卡片给窗口改名（T049），清空即回到自动取域名 */
    private void showRenameTab(final Dialog tabsDlg, final int idx, final String u, final String curTitle, final View anchor) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_pop_card);
        box.setPadding(dp(10), dp(8), dp(10), dp(8));

        TextView head = new TextView(this);
        head.setText("给第 " + (idx + 1) + " 个窗口改名");
        head.setTextSize(12.5f);
        head.setTextColor(0xFFF5F7FA);
        head.setPadding(0, 0, 0, dp(2));
        box.addView(head);

        TextView sub = new TextView(this);
        sub.setText("留空则自动用网址域名：" + tabHost(u));
        sub.setTextSize(10.5f);
        sub.setTextColor(0xFF7C8695);
        sub.setPadding(0, 0, 0, dp(6));
        box.addView(sub);

        final EditText et = new EditText(this);
        et.setText(curTitle == null ? "" : curTitle);
        et.setTextSize(12.5f);
        et.setTextColor(0xFFF0F0F0);
        et.setSingleLine(true);
        et.setBackgroundResource(R.drawable.bg_pop_input);
        et.setPadding(dp(8), dp(6), dp(8), dp(6));
        box.addView(et, new LinearLayout.LayoutParams(-1, dp(38)));

        TextView uaHead = new TextView(this);
        uaHead.setText("本窗标识（UA）· 不影响其它窗口");
        uaHead.setTextSize(10.5f);
        uaHead.setTextColor(0xFF7C8695);
        uaHead.setPadding(0, dp(7), 0, dp(3));
        box.addView(uaHead);

        final EditText uaEt = new EditText(this);
        uaEt.setText(hasOwnUa(idx) ? winStore.uas.get(idx) : "");
        uaEt.setHint("留空跟随全局：" + cut(winUa(idx), 64));
        uaEt.setTextSize(10.5f);
        uaEt.setTextColor(0xFFF0F0F0);
        uaEt.setHintTextColor(0xFF6B7480);
        uaEt.setMaxLines(2);
        uaEt.setBackgroundResource(R.drawable.bg_pop_input);
        uaEt.setPadding(dp(8), dp(6), dp(8), dp(6));
        box.addView(uaEt, new LinearLayout.LayoutParams(-1, dp(48)));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.END);
        box.addView(bar, new LinearLayout.LayoutParams(-1, dp(34)));

        TextView lock = new TextView(this);
        lock.setText(uaLocked(idx) ? "已锁定" : "锁定标识");
        lock.setTextSize(11.5f);
        lock.setTextColor(uaLocked(idx) ? 0xFF9FD8A4 : 0xFF9CC0FF);
        lock.setGravity(Gravity.CENTER);
        lock.setPadding(dp(10), 0, dp(10), 0);
        bar.addView(lock, new LinearLayout.LayoutParams(-2, -1));
        lock.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ensureUaSlots();
                boolean now = idx >= 0 && idx < winStore.uaLocks.size() && winStore.uaLocks.get(idx).booleanValue();
                if (idx >= 0 && idx < winStore.uaLocks.size()) winStore.uaLocks.set(idx, Boolean.valueOf(!now));
                lock.setText(!now ? "已锁定" : "锁定标识");
                lock.setTextColor(!now ? 0xFF9FD8A4 : 0xFF9CC0FF);
                Toast.makeText(MainActivity.this, !now ? "第 " + (idx + 1) + " 窗标识已锁定，不再自动换"
                        : "第 " + (idx + 1) + " 窗标识已解锁", Toast.LENGTH_SHORT).show();
            }
        });

        TextView clear = new TextView(this);
        clear.setText("清除");
        clear.setTextSize(11.5f);
        clear.setTextColor(0xFFB63030);
        clear.setGravity(Gravity.CENTER);
        clear.setPadding(dp(10), 0, dp(10), 0);
        bar.addView(clear, new LinearLayout.LayoutParams(-2, -1));

        TextView save = new TextView(this);
        save.setText("保存");
        save.setTextSize(11.5f);
        save.setTextColor(0xFF6FA8F5);
        save.setGravity(Gravity.CENTER);
        save.setPadding(dp(10), 0, dp(10), 0);
        bar.addView(save, new LinearLayout.LayoutParams(-2, -1));

        final Dialog d = popBelow(box, anchor, dp(266));
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (idx < winStore.titles.size()) winStore.titles.set(idx, "");
                saveData();
                touchTab(u, "");
                d.dismiss();
                try { tabsDlg.dismiss(); } catch (Throwable ignored) { }
                showTabs();
                Toast.makeText(MainActivity.this, "已清除第 " + (idx + 1) + " 个窗口的名字", Toast.LENGTH_SHORT).show();
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String n = et.getText() == null ? "" : et.getText().toString().trim();
                if (idx < winStore.titles.size()) winStore.titles.set(idx, n);
                String nu = uaEt.getText() == null ? "" : uaEt.getText().toString().trim();
                ensureUaSlots();
                boolean uaChanged = false;
                if (idx >= 0 && idx < winStore.uas.size()) {
                    String oldU = winStore.uas.get(idx);
                    uaChanged = !nu.equals(oldU);
                    winStore.uas.set(idx, nu);
                }
                saveData();
                if (uaChanged) {
                    WebView vw = idx < winStore.webs.size() ? winStore.webs.get(idx) : null;
                    if (vw != null) {
                        applyWinUa(idx, vw);
                        if (vw == web) { try { vw.reload(); } catch (Throwable ignored) { } }
                    }
                    String dup = "";
                    if (nu.length() > 0) {
                        for (int j = 0; j < winStore.uas.size(); j++) {
                            if (j != idx && nu.equalsIgnoreCase(winStore.uas.get(j))) { dup = "（注意：与第 " + (j + 1) + " 窗相同）"; break; }
                        }
                    }
                    Toast.makeText(MainActivity.this, (nu.length() > 0 ? "本窗标识已生效，正在重新加载" : "已恢复跟随全局标识，正在重新加载") + dup, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(MainActivity.this, n.length() > 0 ? ("已改名为「" + cut(n, 16) + "」") : "已清空名字，改回自动取域名", Toast.LENGTH_SHORT).show();
                }
                touchTab(u, n);
                d.dismiss();
                try { tabsDlg.dismiss(); } catch (Throwable ignored) { }
                showTabs();
            }
        });
        d.show();
        return;
    }

    /** 窗口没有标题时的兜底名：取域名主体（file/about 之类给固定名） */
    private String tabHost(String u) {
        if (u == null || u.length() == 0) return "新窗口";
        if (u.startsWith("file:")) return "本地首页";
        if (u.startsWith("about:")) return "空白页";
        try {
            String h = android.net.Uri.parse(u).getHost();
            if (h != null && h.length() > 0) return h;
        } catch (Throwable ignored) { }
        int i = u.indexOf("://");
        String t = i > 0 ? u.substring(i + 3) : u;
        int j = t.indexOf('/');
        if (j > 0) t = t.substring(0, j);
        return t.length() > 0 ? t : "新窗口";
    }

    private void recordTab(String u) {
        ensureWinSlots();
        if (winStore.urls.isEmpty()) {
            winStore.add(u, "新窗口", "", false, false, new WinCookieJar(), false);
            winStore.webs.set(0, web);
            ensureWinSlots();
            setTabCurrent(0);
        }
        int i = Math.max(0, Math.min(winStore.urls.size() - 1, tabCur));
        winStore.urls.set(i, u);
        String t = web == null ? "" : web.getTitle();
        if (i < winStore.titles.size()) winStore.titles.set(i, t == null ? "" : t);
        updateWinBadge();
    }

    /** 把“当前窗口”同时记下标和 wid；任何切窗/新窗都必须走这里 */
    private void setTabCurrent(int idx) {
        winStore.ensure();
        if (winStore.size() == 0) {
            tabCur = 0;
            tabCurWid = 0L;
            return;
        }
        if (idx < 0) idx = 0;
        if (idx >= winStore.size()) idx = winStore.size() - 1;
        tabCur = idx;
        tabCurWid = winStore.widAt(idx);
    }

    /** 结构变化后按 wid 找回原来的当前窗口；原窗没了才退回边界窗 */
    private void syncTabCurrent() {
        winStore.ensure();
        if (winStore.size() == 0) {
            tabCur = 0;
            tabCurWid = 0L;
            return;
        }
        int idx = winStore.indexOfWid(tabCurWid);
        if (idx < 0) idx = Math.max(0, Math.min(tabCur, winStore.size() - 1));
        tabCur = idx;
        tabCurWid = winStore.widAt(idx);
    }

    private void updateWinBadge() {
        TextView w = (TextView) findViewById(R.id.win_badge);
        if (w == null) return;
        int n = Math.max(1, winStore.urls.size());
        w.setText(String.valueOf(n));
        w.setTextColor(n > 1 ? 0xFF6FA8F5 : 0xFFE8E8E8);
        /* 窗口数不设上限：角标按数字位数自动加宽，不预设 99 / 999 上限 */
        try {
            android.view.ViewGroup.LayoutParams lp = w.getLayoutParams();
            if (lp != null) {
                int digits = String.valueOf(n).length();
                lp.width = dp(Math.max(15, 5 + digits * 6));
                lp.height = dp(15);
                w.setLayoutParams(lp);
                w.setTextSize(8f);
            }
        } catch (Throwable ignored) { }
        w.setVisibility(n > 1 ? View.VISIBLE : View.GONE);   /* 只有一个窗口不显示角标 */
    }


    /** 并发数：不设上限，用户填多少就是多少；只做下限 1 的保护 */
    private void showBatchConcurrencyDialog() {
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(String.valueOf(batchMax));
        et.setSelection(et.getText().length());
        et.setTextColor(0xFFF5F7FA);
        et.setHint("同时执行几个窗口（不设上限）");
        et.setHintTextColor(0xFF8A93A3);
        int pad = dp(16);
        et.setPadding(pad, pad, pad, pad);
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("并发数")
                .setMessage("同时执行几个窗口。窗口总数不设上限，排队窗口会自动补位。")
                .setView(et)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int v = 2;
                        try { v = Integer.parseInt(et.getText().toString().trim()); } catch (Exception ignored) { }
                        if (v < 1) v = 1;
                        batchMax = v;
                        getSharedPreferences("ab_ui", 0).edit().putInt("batch_concurrency", v).apply();
                        logMsg("并发数已设为 " + v + "（窗口数不设上限）");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 4.14.88 窗口 Cookie 容器池：每窗独立，可单独清空，也可全部清空 */
    private void showCookiePool() {
        ensureJarSlots();
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        int sw = getResources().getDisplayMetrics().widthPixels;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(UiKit.glass(this, 22, true));
        card.setPadding(dp(4), dp(4), dp(4), dp(6));

        TextView title = new TextView(this);
        title.setText("窗口 Cookie 容器池");
        title.setTextSize(16f);
        title.setTextColor(UiTheme.pack().text);
        title.setPadding(dp(14), dp(12), dp(14), dp(4));
        card.addView(title);

        TextView sub = new TextView(this);
        sub.setText(cookieIsolation ? "隔离已开启：每个窗口各自保存登录态" : "隔离已关闭：所有窗口共用系统 Cookie");
        sub.setTextSize(11f);
        sub.setTextColor(cookieIsolation ? 0xFF9FD8A4 : 0xFFFFC46B);
        sub.setPadding(dp(14), 0, dp(14), dp(8));
        card.addView(sub);

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < Math.max(1, winStore.urls.size()); i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(9), dp(8), dp(9));
            row.setBackgroundDrawable(roundBox(i == tabCur ? 0xFF324A6B : 0xFF2F3542, 0, dp(8)));

            TextView no = new TextView(this);
            no.setText(String.valueOf(i + 1));
            no.setTextSize(11);
            no.setTextColor(0xFFFFFFFF);
            no.setGravity(Gravity.CENTER);
            no.setBackgroundDrawable(roundBox(i == tabCur ? 0xFF3D7BFF : 0xFF555861, 0, dp(12)));
            row.addView(no, new LinearLayout.LayoutParams(dp(24), dp(24)));

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(this);
            String ti = i < winStore.titles.size() ? winStore.titles.get(i) : "";
            String host = i < winStore.urls.size() ? tabHost(winStore.urls.get(i)) : "新窗口";
            name.setText((ti.length() > 0 ? ti : host) + " · " + uaShortLabel(i));
            name.setTextSize(12f);
            name.setTextColor(0xFFEDF1F7);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(name);
            TextView meta = new TextView(this);
            meta.setText("Cookie " + jarSummary(i) + " · " + fpShort(i));
            meta.setTextSize(9.5f);
            meta.setTextColor(0xFF8E9AA9);
            meta.setSingleLine(true);
            col.addView(meta);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
            clp.leftMargin = dp(8);
            row.addView(col, clp);

            TextView clr = new TextView(this);
            clr.setText("清空");
            clr.setTextSize(11.5f);
            clr.setTextColor(0xFFFF8B8B);
            clr.setGravity(Gravity.CENTER);
            clr.setPadding(dp(10), 0, dp(10), 0);
            clr.setBackgroundDrawable(roundBox(0x332F6BFF, 0, dp(12)));
            row.addView(clr, new LinearLayout.LayoutParams(-2, dp(30)));
            clr.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    clearWindowCookies(idx);
                    dlg.dismiss();
                    showCookiePool();
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(4);
            list.addView(row, rlp);
        }
        card.addView(sv, new LinearLayout.LayoutParams(-1, Math.min(dp(330), (int) (getResources().getDisplayMetrics().heightPixels * 0.45f))));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(10), dp(6), dp(10), dp(4));
        TextView all = new TextView(this);
        all.setText("全部清空");
        all.setTextSize(12f);
        all.setTextColor(0xFFFF8B8B);
        all.setGravity(Gravity.CENTER);
        all.setPadding(dp(14), 0, dp(14), 0);
        all.setBackgroundDrawable(roundBox(0xFF34373F, 0, dp(15)));
        foot.addView(all, new LinearLayout.LayoutParams(-2, dp(32)));
        foot.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextSize(12f);
        close.setTextColor(0xFFB7BEC9);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(18), 0, dp(18), 0);
        close.setBackgroundDrawable(roundBox(0xFF34373F, 0, dp(15)));
        foot.addView(close, new LinearLayout.LayoutParams(-2, dp(32)));
        card.addView(foot);

        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); } });
        all.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                        .setTitle("清空全部窗口 Cookie？")
                        .setMessage("所有窗口的登录态都会被清掉，需要重新登录。")
                        .setPositiveButton("全部清空", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                for (int i = 0; i < winStore.urls.size(); i++) clearWindowCookies(i);
                                saveWinCookieJars();
                                dlg.dismiss();
                                Toast.makeText(MainActivity.this, "全部窗口 Cookie 已清空", Toast.LENGTH_SHORT).show();
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
            }
        });

        dlg.setContentView(card, new LinearLayout.LayoutParams((int) (sw * 0.9f), -2));
        dlg.show();
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.gravity = Gravity.CENTER;
            lp.dimAmount = 0.35f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
    }

    /** 多窗口 ⋮ 菜单：深色卡片，顶部「一键多开」，下面 7 个原版功能 */
    private void showWinsMenu() {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        int sw = getResources().getDisplayMetrics().widthPixels;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF262A31, 0, dp(13)));

        TextView title = new TextView(this);
        title.setText("多窗口任务");
        title.setTextSize(16.5f);
        title.setTextColor(0xFFF5F7FA);
        title.setPadding(dp(18), dp(14), dp(18), dp(12));
        card.addView(title);

        View dv = UiKit.divider(this);
        card.addView(dv, new LinearLayout.LayoutParams(-1, 1));

        // 一键多开：单排 —— 标签 + 步进器 + 新建
        LinearLayout multiWrap = new LinearLayout(this);
        multiWrap.setOrientation(LinearLayout.VERTICAL);
        multiWrap.setPadding(dp(10), dp(10), dp(10), dp(10));
        LinearLayout multi = new LinearLayout(this);
        multi.setOrientation(LinearLayout.HORIZONTAL);
        multi.setGravity(Gravity.CENTER_VERTICAL);
        multi.setBackgroundDrawable(roundBox(0xFF2F3542, 0, dp(10)));
        multi.setPadding(dp(12), dp(9), dp(9), dp(9));
        multiWrap.addView(multi, new LinearLayout.LayoutParams(-1, -2));

        TextView ml = new TextView(this);
        ml.setText("一键多开");
        ml.setTextSize(13f);
        ml.setTextColor(0xFF8FA6FF);
        ml.setSingleLine(true);
        multi.addView(ml, new LinearLayout.LayoutParams(dp(60), dp(30)));

        TextView minus = new TextView(this);
        minus.setText("−");
        minus.setTextSize(14.5f);
        minus.setTextColor(0xFFE6E9EF);
        minus.setGravity(Gravity.CENTER);
        minus.setBackgroundDrawable(roundBox(0xFF3A404C, 0, dp(7)));
        multi.addView(minus, new LinearLayout.LayoutParams(dp(28), dp(30)));

        final EditText num = new EditText(this);
        num.setText("5");
        num.setTextSize(13f);
        num.setGravity(Gravity.CENTER);
        num.setSingleLine(true);
        num.setIncludeFontPadding(false);
        num.setPadding(0, 0, 0, 0);
        num.setInputType(InputType.TYPE_CLASS_NUMBER);
        num.setTextColor(0xFFF5F7FA);
        num.setBackgroundDrawable(roundBox(0xFF1B1F26, 0, dp(7)));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(dp(40), dp(30));
        nlp.leftMargin = dp(5);
        multi.addView(num, nlp);

        TextView plus = new TextView(this);
        plus.setText("＋");
        plus.setTextSize(14.5f);
        plus.setTextColor(0xFFE6E9EF);
        plus.setGravity(Gravity.CENTER);
        plus.setBackgroundDrawable(roundBox(0xFF3A404C, 0, dp(7)));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(28), dp(30));
        plp.leftMargin = dp(5);
        multi.addView(plus, plp);

        TextView unit = new TextView(this);
        unit.setText("个");
        unit.setTextSize(12f);
        unit.setTextColor(0xFFD8DCE2);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(-2, -2);
        ulp.leftMargin = dp(5);
        multi.addView(unit, ulp);

        multi.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView go = new TextView(this);
        go.setText("新建");
        go.setTextSize(12.5f);
        go.setTextColor(0xFFFFFFFF);
        go.setGravity(Gravity.CENTER);
        go.setSingleLine(true);
        go.setPadding(dp(12), 0, dp(12), 0);
        go.setBackgroundDrawable(roundBox(0xFF3D7BFF, 0, dp(15)));
        multi.addView(go, new LinearLayout.LayoutParams(-2, dp(30)));
        card.addView(multiWrap);

        final String[] items = { "停止执行多个窗口", "暂停执行多个窗口", "开始执行多个窗口",
                "刷新多个窗口", "关闭多个窗口", "读取脚本到多个窗口", "从书签打开多个窗口",
                "关闭全部窗口", "并发数（同时执行几个窗口）", "窗口 Cookie 容器（每窗登录态）" };
        UiList list = new UiList(this);
        list.setBackgroundDrawable(null);
        list.section("批量操作");
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            UiRow row = new UiRow(this);
            row.set(items[i], null, 0, null, 0, true, new View.OnClickListener() {
                public void onClick(View v) {
                    dlg.dismiss();
                    winsMenuAction(which);
                }
            });
            list.addRow(row);
        }
        ScrollView listScroll = new ScrollView(this);
        listScroll.setFadingEdgeLength(0);
        listScroll.setVerticalScrollBarEnabled(false);
        listScroll.addView(list, new LinearLayout.LayoutParams(-1, -2));
        card.addView(listScroll, new LinearLayout.LayoutParams(-1, dp(360)));

        // 底部：取消 靠右下角
        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(10), dp(8), dp(10), dp(9));
        foot.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView cancelRow = new TextView(this);
        cancelRow.setText("取消");
        cancelRow.setTextSize(13);
        cancelRow.setTextColor(UiTheme.pack().textDim);
        cancelRow.setGravity(Gravity.CENTER);
        cancelRow.setPadding(dp(20), 0, dp(20), 0);
        cancelRow.setBackgroundDrawable(roundBox(0xFF34373F, 0, dp(15)));
        cancelRow.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); } });
        foot.addView(cancelRow, new LinearLayout.LayoutParams(-2, dp(32)));

        View dv3 = UiKit.divider(this);
        card.addView(dv3, new LinearLayout.LayoutParams(-1, 1));
        card.addView(foot);

        minus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            int n = 1;
            try { n = Integer.parseInt(num.getText().toString().trim()); } catch (Exception ignored) { }
            if (n > 1) num.setText(String.valueOf(n - 1));
        } });
        plus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            int n = 0;
            try { n = Integer.parseInt(num.getText().toString().trim()); } catch (Exception ignored) { }
            if (n < Integer.MAX_VALUE) num.setText(String.valueOf(n + 1));
        } });

        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int n = 5;
                try { n = Integer.parseInt(num.getText().toString().trim()); } catch (Exception ignored) { }
                if (n < 1) n = 1;
                dlg.dismiss();
                multiOpen(n);
            }
        });

        dlg.setContentView(card, new LinearLayout.LayoutParams((int) (sw * 0.88f), -2));
        dlg.show();
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.gravity = Gravity.CENTER;
            lp.dimAmount = 0.35f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
    }

    /** 通知去重（T054）：同一条文案 6 秒内只弹一次，切窗口、刷页面都不会连着弹 */
    private String lastNotice = "";
    private long lastNoticeMs = 0;

    /** 新建一个窗口，失败时说清原因（T056）：控件未就绪、内存偏低、系统拒绝，不设窗口数量上限 */
    /* ================= 每窗口独立 WebView：各自页面状态、历史、滚动位置，互不串页 ================= */
    /* ================= 4.14.88 每窗 Cookie 容器 ================= */

    private void ensureJarSlots() {
        synchronized (winStore.jars) {
            winStore.ensure();
        }
    }

    private WinCookieJar jarOf(int idx) {
        ensureJarSlots();
        synchronized (winStore.jars) {
            if (idx < 0 || idx >= winStore.jars.size()) return new WinCookieJar();
            WinCookieJar j = winStore.jars.get(idx);
            if (j == null) { j = new WinCookieJar(); winStore.jars.set(idx, j); }
            return j;
        }
    }


    private String jarSummary(int idx) {
        try {
            WinCookieJar j = jarOf(idx);
            return j.cookieCount() + " 条 / " + j.hostCount() + " 站点";
        } catch (Throwable t) { return "0 条"; }
    }

    private void loadWinCookieJars() {
        try {
            pendingJarsByWid.clear();
            pendingJarsLegacy.clear();
            String raw = getSharedPreferences("ab_ui", 0).getString("win_cookie_jars", "");
            if (raw == null || raw.length() == 0) return;
            JSONObject o = new JSONObject(raw);
            JSONArray a = o.optJSONArray("wins");
            if (a == null) return;
            for (int i = 0; i < a.length(); i++) {
                JSONObject one = a.optJSONObject(i);
                WinCookieJar jar = WinCookieJar.fromJson(one);
                long wid = one == null ? 0L : one.optLong("wid", 0L);
                if (wid > 0L) pendingJarsByWid.put(Long.valueOf(wid), jar);
                else pendingJarsLegacy.add(jar);
            }
        } catch (Throwable ignored) { }
    }

    /** 窗口数组就绪后，按 wid 把 Cookie 容器放回对应窗口；旧格式按顺序兜底 */
    private void applyPendingJarsToWindows() {
        try {
            winStore.ensure();
            int n = winStore.urls.size();
            for (int i = 0; i < n; i++) {
                long wid = winStore.widAt(i);
                WinCookieJar jar = pendingJarsByWid.get(Long.valueOf(wid));
                if (jar == null && i < pendingJarsLegacy.size()) jar = pendingJarsLegacy.get(i);
                if (jar != null) winStore.jars.set(i, jar);
            }
        } catch (Throwable ignored) { }
    }

    private void saveWinCookieJars() {
        try {
            JSONObject o = new JSONObject();
            JSONArray a = new JSONArray();
            synchronized (winStore.jars) {
                for (int i = 0; i < winStore.jars.size(); i++) {
                    JSONObject one = jarOf(i).toJson();
                    if (one == null) one = new JSONObject();
                    one.put("wid", winStore.widAt(i));
                    a.put(one);
                }
                o.put("v", 2);
                o.put("wins", a);
                getSharedPreferences("ab_ui", 0).edit().putString("win_cookie_jars", o.toString()).apply();
            }
        } catch (Throwable ignored) { }
    }

    /** 结构变化防抖：批量建窗/批量降冷时不要每个窗口都全量写一遍 SharedPreferences */
    private void scheduleWindowSnapshot() {
        try {
            if (snapshotSaveRunnable != null) ui.removeCallbacks(snapshotSaveRunnable);
            snapshotSaveRunnable = new Runnable() {
                public void run() {
                    snapshotSaveRunnable = null;
                    saveWindowSnapshot();
                }
            };
            ui.postDelayed(snapshotSaveRunnable, 600);
        } catch (Throwable ignored) { }
    }

    /** 4.17.0：窗口/标识/代理/顺序/当前窗持久化；文件很小，退出、切后台、结构变化时都写一次 */
    private void saveWindowSnapshot() {
        try {
            winStore.ensure();
            JSONObject o = new JSONObject();
            o.put("v", 1);
            o.put("activeWid", tabCurWid);
            JSONArray a = new JSONArray();
            for (int i = 0; i < winStore.size(); i++) {
                JSONObject w = new JSONObject();
                long wid = winStore.widAt(i);
                w.put("wid", wid);
                String u = winStore.urls.get(i);
                if (i == tabCur && web != null) {
                    String now = web.getUrl();
                    if (now != null && now.length() > 0) u = now;
                }
                w.put("url", u == null ? "" : u);
                String t = winStore.titles.get(i);
                if (i == tabCur && web != null) {
                    String now = web.getTitle();
                    if (now != null && now.length() > 0) t = now;
                }
                w.put("title", t == null ? "" : t);
                w.put("ua", winStore.uas.get(i) == null ? "" : winStore.uas.get(i));
                w.put("uaLock", i < winStore.uaLocks.size() && winStore.uaLocks.get(i).booleanValue());
                w.put("proxy", winStore.proxyAt(i));
                w.put("order", i);
                JSONObject ui = coldUiStates.get(Long.valueOf(wid));
                if (ui != null) w.put("ui", ui);
                a.put(w);
            }
            o.put("wins", a);
            getSharedPreferences("ab_ui", 0).edit().putString("win_snapshot", o.toString()).apply();
        } catch (Throwable ignored) { }
    }

    /** 4.17.0：启动恢复全部窗口。返回 true 表示至少恢复出一个窗口 */
    private boolean restoreWindowSnapshot() {
        try {
            String raw = getSharedPreferences("ab_ui", 0).getString("win_snapshot", "");
            if (raw == null || raw.length() == 0) return false;
            JSONObject o = new JSONObject(raw);
            JSONArray a = o.optJSONArray("wins");
            if (a == null || a.length() == 0) return false;
            long activeWid = o.optLong("activeWid", 0L);
            winStore.clear();
            for (int i = 0; i < a.length(); i++) {
                JSONObject w = a.optJSONObject(i);
                if (w == null) continue;
                long wid = w.optLong("wid", 0L);
                String url = w.optString("url", HOME);
                String title = w.optString("title", "新窗口");
                String ua = w.optString("ua", "");
                boolean lock = w.optBoolean("uaLock", false);
                String proxy = w.optString("proxy", "");
                winStore.addWithWid(wid, url, title, ua, lock, false, new WinCookieJar(), false, proxy, null);
                JSONObject ui = w.optJSONObject("ui");
                if (ui != null) coldUiStates.put(Long.valueOf(wid), ui);
            }
            if (winStore.size() == 0) return false;
            int active = winStore.indexOfWid(activeWid);
            if (active < 0) active = 0;
            /* 布局里只有一个真实 WebView：把它挂到恢复后的当前窗，其余窗口按需懒加载 */
            winStore.webs.set(active, web);
            setTabCurrent(active);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }


    private void seedJarFromGlobal(int idx, String url) {
        if (!cookieIsolation || idx < 0 || url == null || !url.startsWith("http")) return;
        try {
            String host = WinCookieJar.hostOf(url);
            if (host.length() == 0) return;
            android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
            String ck = cm.getCookie(url);
            if (ck != null && ck.length() > 0) {
                jarOf(idx).putHost(host, ck);
                saveWinCookieJars();
            }
        } catch (Throwable ignored) { }
    }

    /** 表单/XHR POST 后系统 Cookie 才更新；延迟抓一次，不阻塞请求 */
    private void scheduleSeedJar(final int idx, final String url) {
        if (!cookieIsolation || idx < 0) return;
        ui.postDelayed(new Runnable() {
            public void run() {
                try {
                    WebView vw = idx < winStore.webs.size() ? winStore.webs.get(idx) : null;
                    String now = vw == null ? url : vw.getUrl();
                    seedJarFromGlobal(idx, now != null && now.length() > 0 ? now : url);
                    if (idx < winStore.cookieSeeds.size()) winStore.cookieSeeds.set(idx, Boolean.FALSE);
                } catch (Throwable ignored) { }
            }
        }, 1500);
    }

    /** 切换窗口时先清掉系统里该站点 Cookie，再写目标容器，避免串到上一窗的登录态 */
    private void activateJar(int idx, String url) {
        if (!cookieIsolation) return;
        try {
            WinCookieJar j = jarOf(idx);
            String host = WinCookieJar.hostOf(url);
            if (host.length() == 0) return;
            android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
            /* 先清掉系统里这个站点的 Cookie，避免把上一个窗口的登录态带进来 */
            String old = cm.getCookie(url);
            if (old != null && old.length() > 0) {
                for (String one : old.split(";")) {
                    String t = one.trim();
                    int eq = t.indexOf('=');
                    if (eq <= 0) continue;
                    cm.setCookie("https://" + host, t.substring(0, eq) + "=; Max-Age=0; path=/");
                }
            }
            String header = j.headerFor(url);
            if (header.length() == 0) { cm.flush(); return; }
            for (String one : header.split(";")) {
                String t = one.trim();
                if (t.length() == 0) continue;
                cm.setCookie("https://" + host, t + "; path=/");
            }
            cm.flush();
        } catch (Throwable ignored) { }
    }

    /** 清空某个窗口的 Cookie 容器，同时把系统里同站点的 Cookie 也删掉（只影响这窗） */
    private void clearWindowCookies(int idx) {
        try {
            if (idx < 0 || idx >= winStore.urls.size()) return;
            WinCookieJar j = jarOf(idx);
            java.util.ArrayList<String> hs = j.hostKeys();
            j.clear();
            saveWinCookieJars();
            android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
            for (String h : hs) {
                try {
                    String ck = cm.getCookie("https://" + h);
                    if (ck != null && ck.length() > 0) {
                        for (String one : ck.split(";")) {
                            String n = one.trim();
                            int eq = n.indexOf('=');
                            if (eq > 0) cm.setCookie("https://" + h, n.substring(0, eq) + "=; Max-Age=0; path=/");
                        }
                    }
                } catch (Throwable ignored) { }
            }
            cm.flush();
            if (idx == tabCur) {
                WebView vw = idx < winStore.webs.size() ? winStore.webs.get(idx) : null;
                if (vw == null) vw = web;
                if (vw != null) { try { vw.reload(); } catch (Throwable ignored) { } }
            }
            Toast.makeText(this, "第 " + (idx + 1) + " 窗 Cookie 已清空" + (idx == tabCur ? "，正在重新加载" : ""), Toast.LENGTH_SHORT).show();
            logMsg("（Cookie）清空第 " + (idx + 1) + " 窗：" + hs.size() + " 个站点");
        } catch (Throwable t) {
            Toast.makeText(this, "清空失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /** 主框架 GET 用本窗 Cookie 容器直连；遇到 3xx 交给 WebView 自己跳，保证地址栏正确 */
    private android.webkit.WebResourceResponse cookieFetch(android.webkit.WebResourceRequest req,
                                                           int idx, String ua) {
        String url = req.getUrl() == null ? "" : req.getUrl().toString();
        if (!cookieIsolation || !url.startsWith("http")) return null;
        try {
            WinCookieJar jar = jarOf(idx);
            String header = jar.headerFor(url);
            if (header.length() == 0) return null;
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setConnectTimeout(20000);
            c.setReadTimeout(25000);
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod(req.getMethod() == null ? "GET" : req.getMethod().toUpperCase());
            try {
                java.util.Map<String, String> hs = req.getRequestHeaders();
                if (hs != null) {
                    for (java.util.Map.Entry<String, String> e : hs.entrySet()) {
                        String k = e.getKey();
                        if (k == null) continue;
                        String lk = k.toLowerCase(Locale.US);
                        if (lk.equals("host") || lk.equals("connection") || lk.equals("cookie")
                                || lk.equals("accept-encoding") || lk.equals("content-length")) continue;
                        c.setRequestProperty(k, e.getValue());
                    }
                }
            } catch (Throwable ignored) { }
            if (ua != null && ua.length() > 0) c.setRequestProperty("User-Agent", ua);
            c.setRequestProperty("Accept-Encoding", "identity");
            c.setRequestProperty("Cookie", header);
            int code = c.getResponseCode();
            try {
                java.util.List<String> sc = c.getHeaderFields().get("Set-Cookie");
                if (sc == null) sc = c.getHeaderFields().get("set-cookie");
                if (sc != null) for (String one : sc) jar.addSetCookie(url, one);
                if (sc != null) saveWinCookieJars();
            } catch (Throwable ignored) { }
            String mime = c.getContentType();
            String enc = "UTF-8";
            if (mime != null) {
                int ci = mime.toLowerCase(Locale.US).indexOf("charset=");
                if (ci >= 0) {
                    enc = mime.substring(ci + 8).split("[; ]")[0].trim();
                    mime = mime.substring(0, ci).replace(";", "").trim();
                }
                int si = mime.indexOf(';');
                if (si > 0) mime = mime.substring(0, si).trim();
            }
            if (mime == null || mime.length() == 0) mime = "text/html";
            java.util.Map<String, String> rh = new java.util.HashMap<String, String>();
            for (java.util.Map.Entry<String, java.util.List<String>> e : c.getHeaderFields().entrySet()) {
                String k = e.getKey();
                if (k == null) continue;
                String lk = k.toLowerCase(Locale.US);
                if (lk.equals("transfer-encoding") || lk.equals("connection") || lk.equals("content-encoding")
                        || lk.equals("content-length") || lk.equals("keep-alive") || lk.equals("set-cookie")) continue;
                java.util.List<String> vs = e.getValue();
                if (vs != null && vs.size() > 0) rh.put(k, vs.get(0));
            }
            java.io.InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (is == null) is = new java.io.ByteArrayInputStream(new byte[0]);
            String reason = c.getResponseMessage();
            if (reason == null || reason.length() == 0) reason = "OK";
            return new android.webkit.WebResourceResponse(mime, enc, code, reason, rh, is);
        } catch (Throwable t) {
            logMsg("（Cookie）主框架请求回退 WebView：" + ProxyPool.friendlyError(t.getMessage()));
            return null;
        }
    }

    private void ensureWinSlots() {
        winStore.ensure();
        ensureJarSlots();
    }

    /** 每个窗口的 UA 列表跟着窗口数量对齐；空串表示跟随全局 */
    private void ensureUaSlots() {
        winStore.ensure();
    }

    private boolean uaLocked(int idx) {
        ensureUaSlots();
        return idx >= 0 && idx < winStore.uaLocks.size() && winStore.uaLocks.get(idx).booleanValue();
    }

    private int uaPolicy() {
        int p = getSharedPreferences("ab_ui", 0).getInt("ua_policy", UA_POLICY_ROTATE);
        return p < 0 || p > 2 ? UA_POLICY_ROTATE : p;
    }

    private String uaFamily() {
        String f = getSharedPreferences("ab_ui", 0).getString("ua_family", "自动");
        return f == null || f.length() == 0 ? "自动" : f;
    }

    private void setUaPolicy(int p) {
        getSharedPreferences("ab_ui", 0).edit().putInt("ua_policy", p).apply();
    }

    /** 标识池里真正能自动分配出去的条数（手机/平板/国内浏览器/常用 App） */
    private int uaPoolCount() {
        int n = 0;
        for (int i = 0; i < UA_PRESETS.length; i++) {
            if (UA_PRESETS[i][0] != null && UA_PRESETS[i][0].length() > 0
                    && UA_PRESETS[i][1] != null && UA_PRESETS[i][1].length() > 0
                    && isWindowUaPreset(UA_PRESETS[i][0])) n++;
        }
        return n;
    }

    /** 列表里给窗口显示一个短标识：优先匹配内置库名字，匹配不到按 UA 里的特征词判断 */
    private String uaShortLabel(int idx) {
        ensureUaSlots();
        if (!hasOwnUa(idx)) return "全局";
        String ua = winStore.uas.get(idx);
        for (int i = 0; i < UA_PRESETS.length; i++) {
            if (ua.equalsIgnoreCase(UA_PRESETS[i][1])) {
                String n = UA_PRESETS[i][0].replace("（安卓）", "").replace("浏览器", "").replace("·", " ").trim();
                return cut(n, 9);
            }
        }
        String l = ua;
        if (l.contains("UCBrowser")) return "UC";
        if (l.contains("Quark")) return "夸克";
        if (l.contains("MQQBrowser") || l.contains(" QQ/")) return "QQ";
        if (l.contains("MicroMessenger") || l.contains("WeChat")) return "微信";
        if (l.contains("baidubrowser") || l.contains("T7/") || l.contains("SearchCraft")) return "百度";
        if (l.contains("SogouMobileBrowser")) return "搜狗";
        if (l.contains("2345Browser")) return "2345";
        if (l.contains("LieBaoFast")) return "猎豹";
        if (l.contains("OPR/")) return "Opera";
        if (l.contains("Brave/")) return "Brave";
        if (l.contains("Vivaldi/")) return "Vivaldi";
        if (l.contains("MZBrowser")) return "魅族";
        if (l.contains("NubiaBrowser")) return "努比亚";
        if (l.contains("RedMagic")) return "红魔";
        if (l.contains("SamsungBrowser")) return "三星";
        if (l.contains("HuaweiBrowser") || l.contains("HarmonyOS")) return "华为";
        if (l.contains("MiuiBrowser")) return "小米";
        if (l.contains("HeyTapBrowser")) return "OPPO";
        if (l.contains("VivoBrowser")) return "vivo";
        if (l.contains("HonorBrowser")) return "荣耀";
        if (l.contains("aweme_")) return "抖音";
        if (l.contains("XHS/")) return "小红书";
        if (l.contains("Alipay")) return "支付宝";
        if (l.contains("Firefox")) return "Firefox";
        if (l.contains("Edg")) return "Edge";
        if (l.contains("CriOS")) return "Chrome";
        if (l.contains("iPhone") || l.contains("iPad")) return "Safari";
        if (l.contains("Chrome/")) return "Chrome";
        return "UA";
    }

    /** 第 idx 个窗口实际使用的 UA：本窗有值就用本窗，否则跟随全局 */
    private String winUa(int idx) {
        ensureUaSlots();
        String u = idx >= 0 && idx < winStore.uas.size() ? winStore.uas.get(idx) : "";
        if (u == null || u.length() == 0) return resolvedUa(null);
        return u;
    }

    private boolean hasOwnUa(int idx) {
        ensureUaSlots();
        return idx >= 0 && idx < winStore.uas.size() && winStore.uas.get(idx).length() > 0;
    }

    /** 把本窗 UA 真正写进 WebSettings；空串则恢复全局 */
    private void applyWinUa(int idx, WebView vw) {
        if (vw == null) return;
        try { vw.getSettings().setUserAgentString(winUa(idx)); } catch (Throwable ignored) { }
    }

    /* ================= 4.14.85 每窗完整身份包：UA + 屏幕 + 像素比 + 语言 + CPU/内存 + GPU ================= */
    /** 身份包由“本窗 UA”稳定推导：同一个 UA 永远同一套设备参数，换 UA 就换一整套身份 */
    private JSONObject fpOf(int idx) {
        String ua = winUa(idx);
        if (ua == null) ua = "";
        /* 4.15.2：身份包按稳定 wid 递增排布，而不是只靠 UA 哈希。
           UA 再唯一，屏幕/DPR/核心/内存/GPU 的有限组合也会撞车（44 窗实测撞 6 个）。
           这里把 wid 当作唯一序号做进制分解，同一窗口换位置/关别的窗口都不漂移。 */
        long fpId = 0L;
        try { fpId = winStore.widAt(idx); } catch (Throwable ignored) { }
        if (fpId <= 0L) fpId = idx + 1L;
        int h = (int) (fpId & 0x7fffffffL);
        boolean ios = ua.contains("iPhone") || ua.contains("iPad")
                || (ua.contains("Macintosh") && ua.contains("Mobile"));
        boolean desk = !ios && (ua.contains("Windows") || ua.contains("Macintosh")
                || ua.contains("X11") || ua.contains("CrOS"));
        boolean deskMac = desk && ua.contains("Macintosh");
        JSONObject o = new JSONObject();
        try {
            int sw, sh, ah, cores, mem, touch;
            double dpr;
            String platform, lang, gv, gr;
            if (desk) {
                int[][] ds = { {1366,768,728}, {1440,900,860}, {1536,864,824}, {1600,900,860},
                        {1920,1080,1040}, {2560,1440,1400} };
                int si = (int) (fpId % ds.length);
                long q = fpId / ds.length;
                int di = (int) (q % 4); q /= 4;
                int ci = (int) (q % 3); q /= 3;
                int mi = (int) (q % 3);
                int[] d = ds[si];
                sw = d[0]; sh = d[1]; ah = d[2];
                dpr = new double[]{1.0, 1.25, 1.5, 2.0}[di];
                cores = new int[]{8, 12, 16}[ci];
                mem = new int[]{8, 16, 32}[mi];
                touch = 0;
                boolean crOS = ua.contains("CrOS");
                boolean linuxDesk = crOS || (ua.contains("X11") && ua.contains("Linux") && !ua.contains("Android"));
                platform = deskMac ? "MacIntel" : (linuxDesk ? "Linux x86_64" : "Win32");
                lang = "zh-CN";
                if (deskMac) { gv = "Apple"; gr = "Apple M2"; }
                else if (crOS) { gv = "Google Inc. (Intel)"; gr = "ANGLE (Intel, Mesa Intel(R) UHD Graphics 620, OpenGL 4.6)"; }
                else if (linuxDesk) { gv = "Google Inc. (Intel)"; gr = "ANGLE (Intel, Mesa Intel(R) UHD Graphics 630, OpenGL 4.6)"; }
                else if (h % 2 == 0) { gv = "Google Inc. (NVIDIA)"; gr = "ANGLE (NVIDIA, NVIDIA GeForce RTX 3060 Direct3D11 vs_5_0 ps_5_0, D3D11)"; }
                else { gv = "Google Inc. (Intel)"; gr = "ANGLE (Intel, Intel(R) UHD Graphics 630 Direct3D11 vs_5_0 ps_5_0, D3D11)"; }
            } else {
                int[][] ms = { {360,780,720}, {360,800,740}, {393,873,813}, {402,874,814},
                        {411,891,831}, {412,915,855}, {384,854,794}, {428,926,866}, {430,932,872} };
                int si = (int) (fpId % ms.length);
                long q = fpId / ms.length;
                int di = (int) (q % 5); q /= 5;
                int ci = (int) (q % 2); q /= 2;
                int mi = (int) (q % 4);
                int[] d = ms[si];
                sw = d[0]; sh = d[1]; ah = d[2];
                dpr = new double[]{2.0, 2.625, 2.75, 3.0, 3.5}[di];
                cores = new int[]{6, 8}[ci];
                mem = new int[]{4, 6, 8, 12}[mi];
                touch = 5;
                if (ios) {
                    boolean ipad = ua.contains("iPad") || (ua.contains("Macintosh") && ua.contains("Mobile"));
                    if (ipad) {
                        int[][] ips = {{768, 1024, 1004}, {810, 1080, 1060}, {820, 1180, 1160},
                                {834, 1194, 1174}, {1024, 1366, 1346}};
                        int[] ip = ips[(int) (fpId % ips.length)];
                        sw = ip[0]; sh = ip[1]; ah = ip[2];
                        dpr = 2.0; cores = 6; mem = 4; touch = 5;
                    }
                    platform = ipad ? "iPad" : "iPhone";
                    lang = ua.contains("en-US") ? "en-US" : "zh-CN";
                    gv = "Apple Inc."; gr = "Apple GPU";
                } else if (ua.contains("OpenHarmony") || ua.contains("ArkWeb")) {
                    platform = "Linux armv8l"; lang = "zh-CN";
                    gv = "Huawei"; gr = "Maleoon 910";
                } else {
                    platform = "Linux armv8l";
                    lang = ua.contains("en-US") ? "en-US" : "zh-CN";
                    String[][] g = { {"Qualcomm", "Adreno (TM) 740"}, {"ARM", "Mali-G715"},
                            {"Qualcomm", "Adreno 750"}, {"ARM", "Mali-G78 MP14"},
                            {"Qualcomm", "Adreno 730"}, {"Imagination Technologies", "PowerVR GM 9446"} };
                    String[] gg = g[h % g.length];
                    gv = gg[0]; gr = gg[1];
                }
            }
            o.put("ua", ua);
            o.put("w", sw); o.put("h", sh); o.put("ah", ah);
            o.put("dpr", dpr); o.put("cores", cores); o.put("mem", mem); o.put("touch", touch);
            o.put("platform", platform); o.put("lang", lang); o.put("gv", gv); o.put("gr", gr);
        } catch (Throwable ignored) { }
        return o;
    }

    private String fpSig(int idx) {
        JSONObject o = fpOf(idx);
        return o.optInt("w") + "x" + o.optInt("h") + "@" + o.optDouble("dpr", 1)
                + "|" + o.optInt("cores") + "|" + o.optInt("mem") + "|"
                + o.optString("platform") + "|" + o.optString("gv") + "|" + o.optString("gr");
    }

    private String fpShort(int idx) {
        JSONObject o = fpOf(idx);
        return o.optInt("w") + "×" + o.optInt("h") + " · "
                + String.format(java.util.Locale.US, "%.1fx", o.optDouble("dpr", 1));
    }

    private String fpDetail(int idx) {
        JSONObject o = fpOf(idx);
        return fpShort(idx) + " · " + o.optInt("cores") + "核/" + o.optInt("mem") + "GB · "
                + o.optString("gv") + " " + o.optString("gr") + " · " + o.optString("lang");
    }

    /** 注入身份包。screen/DPR/CPU/内存/GPU 只在本窗口的 WebView 里生效，互不影响 */
    private void injectWinFp(WebView vw, int idx) {
        if (vw == null) return;
        try { vw.evaluateJavascript(fpJs(fpOf(idx)), null); } catch (Throwable ignored) { }
    }

    /** 按 WebView 反查当前窗口再注入：排序/关窗后不会把身份包打到别的窗口 */
    private void injectWinFp(WebView vw) {
        int idx = winIndexOf(vw);
        if (idx >= 0) injectWinFp(vw, idx);
    }

    private String fpJs(JSONObject p) {
        return "(function(p){try{"
                + "var n=window.navigator;"
                + "function S(o,k,v){try{Object.defineProperty(o,k,{get:function(){return v;},configurable:true});}catch(e){}}"
                + "if(p.ua)S(n,'userAgent',p.ua);S(n,'platform',p.platform);S(n,'language',p.lang);"
                + "S(n,'languages',[p.lang,'zh-CN']);S(n,'hardwareConcurrency',p.cores);"
                + "S(n,'deviceMemory',p.mem);S(n,'maxTouchPoints',p.touch);"
                + "try{S(window,'devicePixelRatio',p.dpr);}catch(e){}"
                + "try{S(screen,'width',p.w);S(screen,'height',p.h);S(screen,'availWidth',p.w);"
                + "S(screen,'availHeight',p.ah);S(screen,'colorDepth',24);S(screen,'pixelDepth',24);}catch(e){}"
                + "if(window.WebGLRenderingContext&&WebGLRenderingContext.prototype.getParameter){"
                + "var g=WebGLRenderingContext.prototype.getParameter;"
                + "WebGLRenderingContext.prototype.getParameter=function(x){"
                + "if(x===37445)return p.gv;if(x===37446)return p.gr;return g.call(this,x);};}"
                + "}catch(e){}})(" + p.toString() + ");";
    }

    private int fpReadyCount() {
        ensureUaSlots();
        return winStore.urls.size();
    }

    /** 身份包重复数：设备参数签名相同的窗口数（UA 不重复时正常为 0） */
    private int fpDuplicateCount() {
        ensureUaSlots();
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        int dup = 0;
        for (int i = 0; i < winStore.urls.size(); i++) {
            String sig = fpSig(i);
            if (!seen.add(sig)) dup++;
        }
        return dup;
    }

    /** 把全部活着的窗口重新注入身份包；当前窗重载一次，确保网站从头看到新身份 */
    private void refreshAllFp() {
        ensureWinSlots();
        for (int i = 0; i < winStore.urls.size(); i++) {
            WebView vw = i < winStore.webs.size() ? winStore.webs.get(i) : null;
            if (vw != null) {
                applyWinUa(i, vw);
                injectWinFp(vw, i);
            }
        }
        if (web != null) {
            try { web.reload(); } catch (Throwable ignored) { }
        }
        Toast.makeText(this, "已重刷 " + winStore.urls.size() + " 个窗口的完整身份包，当前窗正在重载", Toast.LENGTH_SHORT).show();
        logMsg("（身份包）重刷全部：" + winStore.urls.size() + " 个窗口");
    }

    /** 只有“手机/平板/国内浏览器/常用 App”才拿来给窗口自动分配，桌面和爬虫不参与 */
    private static boolean isWindowUaPreset(String name) {
        if (name == null || name.length() == 0) return false;
        String low = name.toLowerCase(java.util.Locale.ROOT);
        /* 爬虫/蜘蛛不是浏览器身份：百度蜘蛛、Googlebot 之类不能分给窗口 */
        if (low.contains("蜘蛛") || low.contains("spider") || low.contains("crawler")
                || low.contains("bot") || low.contains("爬虫")) return false;
        String[] keys = { "Android", "iPhone", "iPad", "Windows", "Mac", "Linux", "ChromeOS",
                "微信", "QQ", "抖音", "快手", "小红书", "支付宝",
                "UC", "夸克", "百度", "搜狗", "360", "2345", "猎豹", "傲游", "世界之窗", "华为", "小米",
                "OPPO", "vivo", "荣耀", "三星", "一加", "真我", "iQOO", "魅族", "努比亚", "红魔", "索尼",
                "华硕", "摩托罗拉", "中兴", "联想", "HarmonyOS", "Alook", "Via", "X 浏览器", "Firefox Focus",
                "Edge", "Opera", "Brave", "Vivaldi", "搜狗", "360", "2345",
                "DuckDuckGo", "Yandex", "Opera GX", "Telegram", "LINE", "Facebook", "Instagram", "X（Twitter）",
                "Snapchat", "Pinterest", "Reddit", "LinkedIn", "YouTube", "Spotify", "Netflix", "Amazon" };
        for (String k : keys) if (name.contains(k)) return true;
        return false;
    }


    /** 4.14.96：设置页键位自检，防止加行时漏动作或写重复 key */
    static int settingsCount() { return SET_TAB.length; }

    static int settingsDuplicateCount() {
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        int dup = 0;
        for (int i = 0; i < SET_TAB.length; i++) {
            String k = SET_TAB[i][2];
            if (k == null || !seen.add(k)) dup++;
        }
        return dup;
    }

    /** 4.14.95：窗口池规模与重复检测，给自检和发布前脚本共用 */
    static int windowUaPoolSize() {
        int n = 0;
        for (int i = 0; i < UA_PRESETS.length; i++) {
            if (UA_PRESETS[i][1] != null && UA_PRESETS[i][1].length() > 0
                    && isWindowUaPreset(UA_PRESETS[i][0])) n++;
        }
        return n;
    }

    static int windowUaDuplicateCount() {
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        int dup = 0;
        for (int i = 0; i < UA_PRESETS.length; i++) {
            String ua = UA_PRESETS[i][1];
            if (ua == null || ua.length() == 0) continue;
            if (!isWindowUaPreset(UA_PRESETS[i][0])) continue;
            if (!seen.add(ua.toLowerCase())) dup++;
        }
        return dup;
    }

    /** 全表（含桌面/爬虫/App）也不允许有两条完全相同的 UA 别名 */
    static int allUaDuplicateCount() {
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        int dup = 0;
        for (int i = 0; i < UA_PRESETS.length; i++) {
            String ua = UA_PRESETS[i][1];
            if (ua == null || ua.length() == 0) continue;
            if (!seen.add(ua.toLowerCase())) dup++;
        }
        return dup;
    }

    /** 造一个不重复但结构合法的安卓 UA：机型 × 安卓版本 × Chrome 版本 × Build 尾号 */
    private String synthUniqueUa(java.util.HashSet<String> used) {
        String[] models = { "Pixel 8", "SM-S921B", "V2241A", "PJD110", "24129PN74C", "ALN-AL00",
                "PTP-AN00", "RMX5010", "CPH2583", "23127PN0CC", "M2407J9C", "XQ-CT72", "PGZ110",
                "SM-F741B", "moto xt2403-1", "ZTE A2024", "TB320FC", "ASUS_AI2401_A", "M2481", "NX733J" };
        int[] av = { 10, 11, 12, 13, 14, 15, 16 };
        int[] cv = { 118, 120, 124, 128, 130, 133, 136, 140, 142 };
        for (int t = 0; t < 200000; t++) {
            int n = uaWinSeq++;
            String model = models[n % models.length];
            int a = av[(n / models.length) % av.length];
            int c = cv[(n / (models.length * av.length)) % cv.length];
            int b = 100 + (n % 900);
            String ua = "Mozilla/5.0 (Linux; Android " + a + "; " + model
                    + " Build/UQ1A.240205." + String.format("%03d", b)
                    + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + c
                    + ".0.0.0 Mobile Safari/537.36";
            if (!used.contains(ua.toLowerCase())) return ua;
        }
        return "Mozilla/5.0 (Linux; Android 15; Pixel 8 Build/UQ1A." + (System.currentTimeMillis() % 1000000)
                + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36";
    }

    /** 造一个“指定族群”里不重复的 UA：品牌特征保留，机型/版本/补丁号逐窗变化 */
    private String synthFamilyUa(String fam, java.util.HashSet<String> used) {
        String[] models = { "Pixel 8", "SM-S921B", "V2241A", "PJD110", "24129PN74C", "ALN-AL00",
                "PTP-AN00", "RMX5010", "CPH2583", "23127PN0CC", "M2407J9C", "XQ-CT72", "PGZ110",
                "SM-F741B", "moto xt2403-1", "ZTE A2024", "TB320FC", "ASUS_AI2401_A", "M2481", "NX733J" };
        int[] av = { 11, 12, 13, 14, 15, 16 };
        int[] cv = { 118, 120, 124, 128, 130, 133, 136, 140, 142 };
        for (int t = 0; t < 200000; t++) {
            int n = uaWinSeq++;
            String model = models[n % models.length];
            int a = av[(n / models.length) % av.length];
            int c = cv[(n / (models.length * av.length)) % cv.length];
            int b = 100 + (n % 900);
            String ua;
            if (isIosPriorityFamily(fam) && (n & 1) == 1) {
                ua = iosBrandUa(fam, n);
            } else if ("Firefox".equals(fam)) {
                int fv = 130 + (n % 12);
                ua = "Mozilla/5.0 (Android " + a + "; Mobile; rv:" + fv + ".0) Gecko/" + fv
                        + ".0 Firefox/" + fv + ".0";
            } else if ("Safari".equals(fam)) {
                int ios = 18;
                int sub = 1 + (n % 7);
                ua = "Mozilla/5.0 (iPhone; CPU iPhone OS " + ios + "_" + sub
                        + " like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/" + ios
                        + "." + sub + " Mobile/15E148 Safari/604.1";
            } else {
                String base = "Mozilla/5.0 (Linux; Android " + a + "; " + model
                        + " Build/UQ1A.240205." + String.format("%03d", b)
                        + ") AppleWebKit/537.36 (KHTML, like Gecko) ";
                String tail;
                if ("UC".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 UCBrowser/18.0."
                        + (1 + n % 9) + "." + (1000 + n % 900) + " Mobile Safari/537.36";
                else if ("夸克".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 Quark/10.0."
                        + (1 + n % 9) + "." + (300 + n % 700) + " Mobile Safari/537.36";
                else if ("百度".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 T7/21.2."
                        + (n % 40) + "." + (10 + n % 80) + " Mobile Safari/537.36";
                else if ("QQ".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 MQQBrowser/16."
                        + (1 + n % 9) + " Mobile Safari/537.36";
                else if ("微信".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 Mobile Safari/537.36 MicroMessenger/8.0.5"
                        + (n % 10) + ".2680(0x28002A3B) WeChat/arm64 Weixin NetType/WIFI Language/zh_CN";
                else if ("华为".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.5735.196 HuaweiBrowser/16.0."
                        + (1 + n % 9) + "." + (300 + n % 200) + " Mobile Safari/537.36";
                else if ("小米".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.4896.127 Mobile Safari/537.36 XiaoMi/MiuiBrowser/19.0."
                        + (1 + n % 9) + "." + (100 + n % 900);
                else if ("三星".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.0.0 Mobile Safari/537.36 SamsungBrowser/27."
                        + (n % 10) + " Chrome/" + c + ".0.0.0";
                else if ("OPPO".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 Mobile Safari/537.36 HeyTapBrowser/46."
                        + (1 + n % 9) + ".0.1";
                else if ("一加".equals(fam) || "真我".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 Mobile Safari/537.36 HeyTapBrowser/45."
                        + (1 + n % 9) + ".0.1";
                else if ("vivo".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 Mobile Safari/537.36 VivoBrowser/26."
                        + (n % 10) + ".0.1";
                else if ("荣耀".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 Mobile Safari/537.36 HonorBrowser/15."
                        + (1 + n % 9) + "." + (300 + n % 200);
                else if ("魅族".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 Mobile Safari/537.36 MZBrowser/11."
                        + (n % 10);
                else if ("努比亚".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 Mobile Safari/537.36 NubiaBrowser/15."
                        + (n % 10);
                else if ("红魔".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 Mobile Safari/537.36 RedMagic/10."
                        + (n % 10);
                else if ("索尼".equals(fam)) tail = "Chrome/" + c + ".0.0.0 Mobile Safari/537.36";
                else if ("华硕".equals(fam)) tail = "Chrome/" + c + ".0.0.0 Mobile Safari/537.36";
                else if ("摩托罗拉".equals(fam)) tail = "Chrome/" + c + ".0.0.0 Mobile Safari/537.36";
                else if ("中兴".equals(fam)) tail = "Chrome/" + c + ".0.0.0 Mobile Safari/537.36";
                else if ("联想".equals(fam)) tail = "Chrome/" + c + ".0.0.0 Mobile Safari/537.36";
                else if ("Edge".equals(fam)) tail = "Chrome/" + c + ".0.0.0 Mobile Safari/537.36 EdgA/" + (140 + n % 3) + ".0."
                        + (3000 + n % 400) + "." + (50 + n % 50);
                else if ("Opera".equals(fam)) tail = "Chrome/" + c + ".0.0.0 Mobile Safari/537.36 OPR/" + (88 + n % 8) + ".0.0.0";
                else if ("Brave".equals(fam)) tail = "Chrome/" + c + ".0.0.0 Mobile Safari/537.36 Brave/1." + (70 + n % 9);
                else if ("Vivaldi".equals(fam)) tail = "Chrome/" + c + ".0.0.0 Mobile Safari/537.36 Vivaldi/7." + (1 + n % 9);
                else if ("搜狗".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 Mobile Safari/537.36 SogouMobileBrowser/17."
                        + (n % 10) + ".0.210";
                else if ("360".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.6261.120 Mobile Safari/537.36 360 Aphone Browser (13."
                        + (n % 10) + ".1.1200)";
                else if ("2345".equals(fam)) tail = "Version/4.0 Chrome/" + c + ".0.4896.58 Mobile Safari/537.36 2345Browser/10."
                        + (n % 10) + ".0";
                else tail = "Chrome/" + c + ".0.0.0 Mobile Safari/537.36";
                ua = base + tail;
            }
            if (!used.contains(ua.toLowerCase())) return ua;
        }
        return synthUniqueUa(used);
    }

    /** 4.17.0：优先品牌补 iOS 形态，避免 UC/百度/Firefox/QQ/微信/夸克 全是安卓 */
    private boolean isIosPriorityFamily(String fam) {
        return "UC".equals(fam) || "百度".equals(fam) || "Firefox".equals(fam)
                || "QQ".equals(fam) || "微信".equals(fam) || "夸克".equals(fam);
    }

    private String iosBrandUa(String fam, int n) {
        int ios = 17 + (n % 3);
        int sub = 1 + (n % 7);
        String head = "Mozilla/5.0 (iPhone; CPU iPhone OS " + ios + "_" + sub
                + " like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 ";
        if ("UC".equals(fam)) return head + "UCBrowser/18.0." + (1 + n % 9) + "."
                + (1000 + n % 900) + " Mobile Safari/604.1";
        if ("百度".equals(fam)) return head + "baidubrowser/13." + (1 + n % 9) + "."
                + (10 + n % 80) + " Mobile Safari/604.1";
        if ("QQ".equals(fam)) return head + "MQQBrowser/16." + (1 + n % 9)
                + " Mobile Safari/604.1";
        if ("微信".equals(fam)) return head + "MicroMessenger/8.0.5" + (n % 10)
                + ".2680(0x28002A3B) WeChat/arm64 Weixin NetType/WIFI Language/zh_CN";
        if ("夸克".equals(fam)) return head + "Quark/10.0." + (1 + n % 9) + "."
                + (300 + n % 700) + " Mobile Safari/604.1";
        if ("Firefox".equals(fam)) {
            int fv = 130 + (n % 12);
            return head + "FxiOS/" + fv + ".0 Mobile/15E148 Safari/605.1.15";
        }
        return head + "Mobile Safari/604.1";
    }

    /** 给新窗口挑一个当前还没人用的标识；预设用完就按品牌合成，窗口再多也不撞 */
    private String nextUniqueUa() {
        ensureUaSlots();
        java.util.HashSet<String> used = new java.util.HashSet<String>();
        for (int i = 0; i < winStore.uas.size(); i++) {
            String u = winStore.uas.get(i);
            if (u != null && u.length() > 0) used.add(u.toLowerCase());
        }
        int pol = uaPolicy();
        String fam = uaFamily();
        if (pol == UA_POLICY_FAMILY && fam.length() > 0 && !"自动".equals(fam)) {
            String f = synthFamilyUa(fam, used);
            if (f != null && f.length() > 0 && !used.contains(f.toLowerCase())) return f;
        }
        /* 4.17.0：品牌轮转。每个调度周期优先品牌各 2 次，其它品牌各 1 次。
           先找该品牌未用的内置预设，找不到就用该品牌模板合成，不再统一掉进 Android Chrome。 */
        int total = UA_PRESETS.length;
        int cycle = IdentityPool.CYCLE;
        for (int step = 0; step < cycle * 4; step++) {
            String want = IdentityPool.familyAt(uaBrandSeq++);
            for (int s = 0; s < total; s++) {
                int i = (uaWinSeq + s) % total;
                String name = UA_PRESETS[i][0];
                String ua = UA_PRESETS[i][1];
                if (!isWindowUaPreset(name) || ua == null || ua.length() == 0) continue;
                if (!IdentityPool.matches(want, name)) continue;
                if (used.contains(ua.toLowerCase())) continue;
                uaWinSeq = (i + 1) % total;
                return ua;
            }
            String f = synthFamilyUa(want, used);
            if (f != null && f.length() > 0 && !used.contains(f.toLowerCase())) return f;
        }
        return synthUniqueUa(used);
    }

    private WebView ensureWin(int idx) {
        ensureWinSlots();
        if (idx < 0 || idx >= winStore.urls.size()) return web;
        WebView vw = winStore.webs.get(idx);
        if (vw == null) {
            vw = new WebView(this);
            setupWeb(vw);
            applyWinUa(idx, vw);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
            vw.setLayoutParams(lp);
            vw.setVisibility(View.GONE);
            if (webHost != null) webHost.addView(vw, 0, lp);
            winStore.webs.set(idx, vw);
        }
        return vw;
    }

    /** 找到某个 WebView 对应的窗口下标，后台页回调只改自己那条记录 */
    private int winIndexOf(WebView v) {
        if (v == null) return -1;
        for (int i = 0; i < winStore.webs.size(); i++) if (winStore.webs.get(i) == v) return i;
        return -1;
    }

    /** 真正销毁一个窗口的 WebView，释放它的渲染内存 */
    private void destroyWin(WebView vw) {
        if (vw == null) return;
        try { vw.onPause(); } catch (Throwable ignored) { }
        try { vw.loadUrl("about:blank"); } catch (Throwable ignored) { }
        try { vw.clearHistory(); } catch (Throwable ignored) { }
        try { if (webHost != null) webHost.removeView(vw); } catch (Throwable ignored) { }
        try { vw.destroy(); } catch (Throwable ignored) { }
    }

    /* 4.15.2：单个窗口的渲染进程死亡后，只重建这个窗口，不牵连整应用。
       计数只用于避免“同一个窗口连续崩溃→无限重建”，不是窗口数量上限。 */
    private final java.util.HashSet<WebView> rendererRecovering = new java.util.HashSet<WebView>();
    private final java.util.HashMap<Integer, Integer> rendererFailCount = new java.util.HashMap<Integer, Integer>();

    private void recoverRendererGone(final WebView dead, final boolean crashed, final String seenUrl) {
        if (dead == null) return;
        if (!rendererRecovering.add(dead)) return;
        final int idx = winIndexOf(dead);
        if (idx < 0) { rendererRecovering.remove(dead); return; }
        String prior = idx < winStore.urls.size() ? winStore.urls.get(idx) : HOME;
        String last = seenUrl;
        if (last == null || last.length() == 0 || last.startsWith("about:")) {
            last = (idx == tabCur && curUrl != null && curUrl.length() > 0 && !curUrl.startsWith("about:"))
                    ? curUrl : prior;
        }
        final String url = (last == null || last.length() == 0) ? HOME : last;
        final int fails = (rendererFailCount.containsKey(Integer.valueOf(idx))
                ? rendererFailCount.get(Integer.valueOf(idx)).intValue() : 0) + 1;
        rendererFailCount.put(Integer.valueOf(idx), Integer.valueOf(fails));
        ui.post(new Runnable() {
            public void run() {
                try {
                    if (idx >= winStore.webs.size() || winStore.webs.get(idx) != dead) return;
                    boolean isCur = (idx == tabCur);
                    if (web == dead) web = null;
                    destroyWin(dead);
                    winStore.webs.set(idx, null);
                    if (idx < winStore.titles.size()) winStore.titles.set(idx, "渲染进程已重建");
                    if (idx < winStore.loading.size()) winStore.loading.set(idx, Boolean.FALSE);
                    String target = (url == null || url.length() == 0) ? HOME : url;
                    if (isCur) {
                        /* 同一窗口连续两次以上崩溃，先停在空白页，避免把应用拖进崩溃循环；
                           用户点刷新仍可继续加载原地址。 */
                        if (fails >= 2) {
                            winStore.urls.set(idx, target);
                            activateTab(idx, "about:blank");
                            Toast.makeText(MainActivity.this,
                                    "第 " + (idx + 1) + " 窗渲染进程连续崩溃，已停在空白页；地址栏点 ▶ 可重试",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            activateTab(idx, target);
                            Toast.makeText(MainActivity.this,
                                    "第 " + (idx + 1) + " 窗渲染进程" + (crashed ? "崩溃" : "被系统回收") + "，已自动重建",
                                    Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        winStore.urls.set(idx, target);
                        Toast.makeText(MainActivity.this,
                                "第 " + (idx + 1) + " 窗渲染进程" + (crashed ? "崩溃" : "被系统回收") + "，切回该窗时自动重建",
                                Toast.LENGTH_SHORT).show();
                    }
                    logMsg("（渲染）第 " + (idx + 1) + " 窗 " + (crashed ? "崩溃" : "被回收")
                            + "，已隔离重建；其它窗口不受影响");
                    refreshCtxIndexes();
                    updateWinBadge();
                } catch (Throwable t) {
                    logMsg("（渲染）重建窗口失败：" + t.getMessage());
                } finally {
                    rendererRecovering.remove(dead);
                }
            }
        });
    }


    /** 全部窗口换一批：先把旧 WebView 真正销毁，再重建槽位，不能只截断列表 */
    private void destroyAllWinViews() {
        for (int i = 0; i < winStore.webs.size(); i++) {
            WebView vw = winStore.webs.get(i);
            if (vw != null) destroyWin(vw);
        }
        winStore.clearWebViews();
        web = null;
    }

    /** 一次性收拢窗口前先停掉所有执行上下文，避免 tab 数组只剩一个、runCtx 还指向已销毁 WebView */
    private void stopRunsForWindowReset(String why) {
        java.util.ArrayList<RunCtx> all = new java.util.ArrayList<RunCtx>(runCtxs.values());
        int n = 0;
        for (RunCtx c : all) {
            if (c == null || !c.running) continue;
            n++;
            enterCtx(c);
            try { endRunState(); } finally { leaveCtx(c); }
        }
        runCtxs.clear();
        activeCtx = null;
        running = false;
        paused = false;
        stepPending = false;
        waitingPage = false;
        batchMode = false;
        batchPaused = false;
        batchActive = 0;
        batchPos = 0;
        batchOk = 0;
        batchFail = 0;
        batchSkip = 0;
        batchQueue.clear();
        batchReport.setLength(0);
        batchWaitTok++;
        stepTok++;
        if (batchBar != null) batchBar.setVisibility(View.GONE);
        if (batchPauseBtn != null) batchPauseBtn.setText("暂停");
        syncWakeLock();
        if (n > 0) logMsg("（窗口）" + why + "：已停止 " + n + " 个执行中的窗口");
    }

    /** 关闭其他窗口：保留当前窗口的全部字段与 wid，其余真正 destroy */
    private void closeOtherWindowsKeepCurrent() {
        winStore.ensure();
        if (winStore.size() <= 1) return;
        int cur = Math.max(0, Math.min(tabCur, winStore.size() - 1));
        WebView keepWeb = cur < winStore.webs.size() ? winStore.webs.get(cur) : null;
        if (keepWeb == null) keepWeb = web;
        stopRunsForWindowReset("关闭其他窗口");
        for (int i = 0; i < winStore.webs.size(); i++) {
            WebView vw = winStore.webs.get(i);
            if (vw != null && vw != keepWeb) destroyWin(vw);
        }
        winStore.keepOnly(cur);
        if (winStore.size() > 0 && keepWeb != null) winStore.webs.set(0, keepWeb);
        saveWinCookieJars();
        saveWindowSnapshot();
        setTabCurrent(0);
        web = keepWeb;
        refreshCtxIndexes();
        updateWinBadge();
        activateTab(0, winStore.urls.get(0));
    }

    /** 关掉某个窗口：结构只走 WindowStore，运行上下文按稳定 wid 清理，不再手工搬下标 */
    private void removeWindowAt(int idx) {
        winStore.ensure();
        if (idx < 0 || idx >= winStore.size() || winStore.size() <= 1) return;
        boolean closedCur = idx == tabCur;
        long nextWid = tabCurWid;
        if (closedCur) {
            if (idx + 1 < winStore.size()) nextWid = winStore.widAt(idx + 1);
            else if (idx > 0) nextWid = winStore.widAt(idx - 1);
        }
        if (batchMode) {
            stopRunsForWindowReset("单关窗口前收拢批量");
        } else {
            RunCtx closing = ctxOf(idx);
            if (closing != null && closing.running) {
                if (activeCtx == closing) {
                    enterCtx(closing);
                    try { endRunState(); } finally { leaveCtx(closing); }
                } else {
                    closing.running = false;
                    closing.ended = true;
                    closing.paused = false;
                    closing.stepPending = false;
                    closing.waitingPage = false;
                    closing.stepTok++;
                    runCtxs.remove(Long.valueOf(closing.wid));
                }
            }
        }
        WebView closingWeb = idx < winStore.webs.size() ? winStore.webs.get(idx) : null;
        if (closingWeb != null) {
            if (closingWeb == web) web = null;
            destroyWin(closingWeb);
        }
        long removedWid = winStore.removeAt(idx);
        if (removedWid > 0L) runCtxs.remove(Long.valueOf(removedWid));
        saveWinCookieJars();
        if (closedCur) tabCurWid = nextWid;
        syncTabCurrent();
        refreshCtxIndexes();
        updateWinBadge();
        syncWakeLock();
        /* 4.15.1：关掉当前窗时即使别的窗口还在跑脚本，也必须把可见页面切到邻窗；
           否则 web 已被销毁，activeCtx 又非空，界面会停在空白页。 */
        if ((closedCur || web == null) && tabCur >= 0 && tabCur < winStore.size()) {
            activateTab(tabCur, winStore.urls.get(tabCur));
        }
        freezeIdleWindows();
        saveWindowSnapshot();
    }

    /** 结构变化后，把所有 RunCtx 的显示下标按 wid 重新对位；找不到窗口的上下文判定结束 */
    private void refreshCtxIndexes() {
        java.util.ArrayList<Long> dead = new java.util.ArrayList<Long>();
        for (RunCtx c : new java.util.ArrayList<RunCtx>(runCtxs.values())) {
            if (c == null) continue;
            int ni = winStore.indexOfWid(c.wid);
            if (ni < 0) {
                c.running = false;
                c.ended = true;
                dead.add(Long.valueOf(c.wid));
            } else {
                c.win = ni;
            }
        }
        for (Long wid : dead) runCtxs.remove(wid);
        if (activeCtx != null) {
            int ni = winStore.indexOfWid(activeCtx.wid);
            if (ni < 0) activeCtx = null;
            else activeCtx.win = ni;
        }
    }

    /** 不再按“最近 3 个”销毁：后台窗口保留页面和 JS，只把画面藏起来 */

    private boolean hasRunningCtx(int idx) {
        RunCtx c = ctxOf(idx);
        return c != null && c.running;
    }

    /** 真正还在走步骤的窗口：暂停中的窗口允许冻结，继续时会先恢复 WebView */
    private boolean isActiveRunWin(int idx) {
        RunCtx c = ctxOf(idx);
        return c != null && c.running && !c.paused;
    }

    /**
     * 4.17.0 活跃窗口池：当前窗是 HOT；其余保留 WebView 的是 WARM；超过 warmMax 的按 LRU 降为 COLD。
     * COLD 只销毁 WebView、保留窗口记录、URL、UA、Cookie 和滚动/表单快照，窗口数量本身没有上限。
     */
    private void enforceWarmPool() {
        try {
            if (warmMax <= 0) return; // 0 = 不限制 WARM 数，只保留窗口数无上限
            winStore.ensure();
            java.util.ArrayList<Integer> cand = new java.util.ArrayList<Integer>();
            for (int i = 0; i < winStore.webs.size(); i++) {
                if (i == tabCur) continue;
                if (winStore.webs.get(i) == null) continue;
                if (isActiveRunWin(i)) continue;
                cand.add(Integer.valueOf(i));
            }
            if (cand.size() <= warmMax) return;
            java.util.Collections.sort(cand, new java.util.Comparator<Integer>() {
                public int compare(Integer a, Integer b) {
                    long wa = lastUsedOf(winStore.widAt(a.intValue()));
                    long wb = lastUsedOf(winStore.widAt(b.intValue()));
                    return wb < wa ? -1 : (wb > wa ? 1 : 0);
                }
            });
            for (int k = warmMax; k < cand.size(); k++) {
                captureAndDemote(cand.get(k).intValue());
            }
        } catch (Throwable ignored) { }
    }

    private long lastUsedOf(long wid) {
        Long t = windowLastUsed.get(Long.valueOf(wid));
        return t == null ? 0L : t.longValue();
    }

    private void touchWindow(long wid) {
        windowLastUsed.put(Long.valueOf(wid), Long.valueOf(System.currentTimeMillis()));
    }

    private void captureAndDemote(int idx) {
        if (idx < 0 || idx >= winStore.webs.size()) return;
        final WebView vw = winStore.webs.get(idx);
        if (vw == null) return;
        final long wid = winStore.widAt(idx);
        final java.util.concurrent.atomic.AtomicBoolean done =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        final Runnable finish = new Runnable() {
            public void run() {
                if (!done.compareAndSet(false, true)) return;
                ui.post(new Runnable() {
                    public void run() {
                        int now = winStore.indexOfWid(wid);
                        if (now < 0 || now >= winStore.webs.size()) return;
                        if (winStore.webs.get(now) != vw) return;
                        try {
                            String u = vw.getUrl();
                            if (u != null && u.length() > 0 && !u.startsWith("about:")
                                    && now < winStore.urls.size()) winStore.urls.set(now, u);
                            String t = vw.getTitle();
                            if (t != null && now < winStore.titles.size()) winStore.titles.set(now, t);
                        } catch (Throwable ignored) { }
                        winStore.webs.set(now, null);
                        destroyWin(vw);
                        scheduleWindowSnapshot();
                    }
                });
            }
        };
        try {
            vw.evaluateJavascript(
                    "(function(){try{var s={x:window.scrollX||0,y:window.scrollY||0,v:{}};"
                    + "var es=document.querySelectorAll('input,textarea,select');"
                    + "for(var i=0;i<es.length;i++){var e=es[i];var k=e.id||e.name;if(!k)continue;"
                    + "var ty=(e.type||'').toLowerCase();if(ty==='password'||ty==='file'||ty==='hidden')continue;"
                    + "if(ty==='checkbox'||ty==='radio')s.v[k]=e.checked;else s.v[k]=e.value;}"
                    + "return JSON.stringify(s);}catch(e){return '{}';}})()",
                    new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String value) {
                            try {
                                Object o = new org.json.JSONTokener(value).nextValue();
                                if (o instanceof String) o = new JSONObject((String) o);
                                if (o instanceof JSONObject) {
                                    coldUiStates.put(Long.valueOf(wid), (JSONObject) o);
                                }
                            } catch (Throwable ignored) { }
                            finish.run();
                        }
                    });
        } catch (Throwable ignored) {
            finish.run();
            return;
        }
        ui.postDelayed(finish, 1500);
    }

    private void restoreColdUiState(WebView vw, int idx) {
        if (vw == null || idx < 0 || idx >= winStore.size()) return;
        try {
            long wid = winStore.widAt(idx);
            JSONObject st = coldUiStates.remove(Long.valueOf(wid));
            if (st == null) return;
            String lit = JSONObject.quote(st.toString());
            vw.evaluateJavascript("(function(s){try{var v=s.v||{};"
                    + "var es=document.querySelectorAll('input,textarea,select');"
                    + "for(var i=0;i<es.length;i++){var e=es[i];var k=e.id||e.name;if(!k||!(k in v))continue;"
                    + "var ty=(e.type||'').toLowerCase();if(ty==='password'||ty==='file'||ty==='hidden')continue;"
                    + "if(ty==='checkbox'||ty==='radio')e.checked=!!v[k];else e.value=v[k];}"
                    + "window.scrollTo(s.x||0,s.y||0);}catch(e){}})(" + lit + ")", null);
        } catch (Throwable ignored) { }
    }

    /** 空闲窗口冻结：画面隐藏 + WebView.onPause，停掉后台定时器与合成，降 CPU/温度 */
    private void freezeIdleWindows() {
        if (!freezeBg) return;
        for (int i = 0; i < winStore.webs.size(); i++) {
            if (i == tabCur) continue;
            if (isActiveRunWin(i)) continue;
            WebView vw = winStore.webs.get(i);
            if (vw != null) { try { vw.onPause(); } catch (Throwable ignored) { } }
        }
    }

    /** 关闭冻结时恢复所有窗口 */
    private void resumeAllWindows() {
        for (int i = 0; i < winStore.webs.size(); i++) {
            WebView vw = winStore.webs.get(i);
            if (vw != null) { try { vw.onResume(); } catch (Throwable ignored) { } }
        }
    }

    /**
     * 切窗口：每个窗口一个独立 WebView，页面状态留在各自 WebView。
     * 空闲窗口只 onPause 停掉渲染和定时器（跑脚本的窗口不冻结），切回 onResume 恢复，
     * 既保留页面又不让几十个后台页一起空转。
     */
    private void activateTab(final int idx, final String url) {
        if (idx < 0 || idx >= winStore.urls.size()) return;
        WebView nv = ensureWin(idx);
        if (nv == null) return;
        WebView old = web;
        if (old != null && old != nv) {
            try { old.setVisibility(View.GONE); } catch (Throwable ignored) { }
            int oi = winIndexOf(old);
            if (freezeBg && (oi < 0 || !isActiveRunWin(oi))) {
                try { old.onPause(); } catch (Throwable ignored) { }
            }
        }
        web = nv;
        setTabCurrent(idx);
        touchWindow(tabCurWid);
        try { nv.setVisibility(View.VISIBLE); } catch (Throwable ignored) { }
        try { nv.onResume(); } catch (Throwable ignored) { }
        updateWinBadge();
        refreshNav();
        curUrl = winStore.urls.get(idx);
        curTitle = idx < winStore.titles.size() ? winStore.titles.get(idx) : "";
        apiSetUrl(curUrl);
        String target = (url == null || url.length() == 0) ? winStore.urls.get(idx) : url;
        applyWinUa(idx, nv);
        boolean cookieReload = cookieIsolation && !jarOf(idx).isEmpty() && old != null && old != nv;
        activateJar(idx, target);
        String now = null;
        try { now = nv.getUrl(); } catch (Throwable ignored) { }
        if (target != null && target.length() > 0 && !target.equals(now)) {
            try { nv.loadUrl(target); } catch (Throwable ignored) { }
        } else if (cookieReload) {
            try { nv.reload(); } catch (Throwable ignored) { }
        }
        try { injectBridge(); } catch (Throwable ignored) { }
        /* 一次性多开时，新窗刚创建、页面还没切到；这里统一把非当前的空闲窗冻结住，
           否则十个新窗虽然 GONE，后台仍在合成和跑定时器。 */
        freezeIdleWindows();
        enforceWarmPool();
    }

    /** 全部窗口收拢成一个：保留当前页，其它真正销毁；结构交给 WindowStore */
    private void resetWindows(String url) {
        for (int i = 0; i < winStore.webs.size(); i++) {
            WebView vw = winStore.webs.get(i);
            if (vw != null && vw != web) destroyWin(vw);
        }
        winStore.ensure();
        if (winStore.size() == 0) {
            winStore.add(url == null || url.length() == 0 ? HOME : url,
                    "新窗口", "", false, false, new WinCookieJar(), false);
        }
        winStore.webs.set(0, web);
        winStore.keepOnly(0);
        setTabCurrent(0);
        refreshCtxIndexes();
        try { if (web != null) web.loadUrl(url); } catch (Throwable ignored) { }
        updateWinBadge();
        saveWindowSnapshot();
    }

    private boolean tryAddWindow(String url, String title) {
        ensureWinSlots();
        if (winStore.urls.isEmpty()) recordTab(curUrl);
        /* 4.16.0：新建前先把已有空标识/重复标识收口，保证“新窗一开，全窗都不重复” */
        fillUniqueUa(false);
        if (web == null) {
            Toast.makeText(this, "新建失败：网页控件还没准备好，稍等一下再试", Toast.LENGTH_SHORT).show();
            logMsg("（窗口）新建失败：网页控件为空");
            return false;
        }
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null && am.getMemoryClass() < 128) {
                Toast.makeText(this, "（提示）设备可用内存偏低（" + am.getMemoryClass() + " MB），窗口开多了容易被系统回收",
                        Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) { }
        try {
            String nu = nextUniqueUa();
            int ni = winStore.add(url == null || url.length() == 0 ? HOME : url,
                    title == null ? "新窗口" : title, nu, false, true,
                    new WinCookieJar(), false);
            setTabCurrent(ni);
            ensureWinSlots();
            updateWinBadge();
            scheduleWindowSnapshot();
            return true;
        } catch (Throwable t) {
            Toast.makeText(this, "新建失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
            logMsg("（窗口）新建异常：" + t.getMessage());
            return false;
        }
    }

    /** 一键多开：分片建窗，主线程每片最多 10 个，剩余交给下一帧，避免大面积 ANR */
    private void multiOpen(final int n) {
        long now = System.currentTimeMillis();
        if (multiBusy) {
            Toast.makeText(this, "正在创建窗口，请稍候", Toast.LENGTH_SHORT).show();
            return;
        }
        if (now - lastMulti < 800) return;
        lastMulti = now;
        if (winStore.urls.isEmpty()) recordTab(curUrl);
        /* 4.16.0：一键多开前先给原窗口补独立标识，避免第 1 窗停留在“全局” */
        fillUniqueUa(false);
        multiBusy = true;
        final int total = n;
        final int[] made = { 0 };
        ui.postDelayed(new Runnable() {
            public void run() {
                int chunk = 0;
                while (made[0] < total && chunk < 10) {
                    if (!tryAddWindow(HOME, "新窗口")) break;
                    made[0]++;
                    chunk++;
                }
                updateWinBadge();
                if (made[0] < total && chunk > 0) {
                    ui.postDelayed(this, 80);
                    return;
                }
                multiBusy = false;
                setTabCurrent(winStore.urls.size() - 1);
                updateWinBadge();
                activateTab(tabCur, HOME);
                saveWindowSnapshot();
                Toast.makeText(MainActivity.this, made[0] == total
                        ? ("已新建 " + made[0] + " 个窗口，共 " + winStore.urls.size() + " 个")
                        : ("已新建 " + made[0] + " 个（请求 " + total + " 个，其余创建失败），共 " + winStore.urls.size() + " 个"),
                        Toast.LENGTH_SHORT).show();
                showTabs();
            }
        }, 0);
    }

    /* ---------------- 批量任务：所有窗口按顺序各跑一遍 ---------------- */

    private void startBatchRun() {
        if (anyRunning()) {
            Toast.makeText(this, "还有窗口在跑脚本：先点「停止全部」再开批量任务", Toast.LENGTH_SHORT).show();
            return;
        }
        if (steps == null || steps.length() == 0) {
            Toast.makeText(this, "脚本列表是空的：先「＋添加」或「录制」生成脚本", Toast.LENGTH_SHORT).show();
            return;
        }
        if (winStore.urls.size() < 2) {
            Toast.makeText(this, "现在只有 1 个窗口，先「一键多开」再加几个", Toast.LENGTH_SHORT).show();
            return;
        }
        batchMode = true;
        batchPaused = false;
        batchPos = 0;
        batchActive = 0;
        batchOk = 0;
        batchFail = 0;
        batchSkip = 0;
        batchWaitTok++;
        batchQueue.clear();
        batchReport.setLength(0);
        int n = winStore.size();
        for (int k = 0; k < n; k++) batchQueue.add(Long.valueOf(winStore.widAt((tabCur + k) % n)));
        batchMax = Math.max(1, getSharedPreferences("ab_ui", 0).getInt("batch_concurrency", 2));
        if (batchBar != null) batchBar.setVisibility(View.VISIBLE);
        if (batchPauseBtn != null) batchPauseBtn.setText("暂停");
        updateBatchBar("准备开始");
        logMsg("▶ 批量任务开始：共 " + n + " 个窗口，默认同时跑 " + batchMax + " 个（窗口数不设上限）");
        Toast.makeText(this, "批量任务开始：" + n + " 个窗口，同时跑 " + batchMax + " 个", Toast.LENGTH_LONG).show();
        pumpBatch();
    }

    /** 并发泵：只负责“补位”，哪个窗口空出来就补下一个，不再切换当前窗口 */
    private void pumpBatch() {
        if (!batchMode) return;
        if (batchPaused) { updateBatchBar(null); return; }
        while (batchActive < batchMax && batchPos < batchQueue.size()) {
            long wid = batchQueue.get(batchPos).longValue();
            batchPos++;
            int idx = winStore.indexOfWid(wid);
            if (idx < 0) { batchSkip++; continue; }
            RunCtx c = ctxOf(idx);
            if (c != null && c.running) { batchActive++; continue; }
            JSONArray copySteps = null;
            JSONObject copyData = null;
            try { copySteps = new JSONArray(steps.toString()); } catch (Throwable t) { copySteps = steps; }
            try { copyData = new JSONObject(data.toString()); } catch (Throwable t) { copyData = data; }
            batchActive++;
            boolean ok = startWindowRun(idx, copySteps, copyData, true, batchPos - 1);
            if (!ok) {
                batchActive = Math.max(0, batchActive - 1);
                batchFail++;
                batchReport.append("✗ 第 ").append(batchPos).append(" 个窗口 ").append(tabHost(winStore.urls.get(idx)))
                        .append("：窗口启动失败\n");
                continue;
            }
            if (idx < winStore.titles.size()) {
                String nm = winStore.titles.get(idx);
                logMsg("〔批量 " + batchPos + "/" + batchQueue.size() + "〕窗口" + (idx + 1) + " 启动：" + nm);
            }
            updateBatchBar(null);
        }
        if (batchActive == 0 && batchPos >= batchQueue.size()) finishBatch("批量任务完成");
    }


    /** 等这个窗口页面加载完再启动脚本；由 onPageFinished 的 RunCtx 路由接管 */
    /** 批量控制条：运行中/排队/成功/失败/跳过 */
    private void updateBatchBar(String curName) {
        if (batchInfo == null || !batchMode) return;
        int total = batchQueue.size();
        int queued = Math.max(0, total - batchPos);
        StringBuilder sb = new StringBuilder();
        sb.append("批量 ").append(batchActive).append(" 运行 / ").append(queued).append(" 排队 / ").append(total).append(" 总")
          .append("　✓").append(batchOk).append("　✗").append(batchFail);
        if (batchSkip > 0) sb.append("　↷").append(batchSkip);
        if (batchPaused) sb.append("　· 已暂停");
        if (curName != null && curName.length() > 0) sb.append("\n当前：").append(curName);
        batchInfo.setText(sb.toString());
    }

    /** 批量暂停/继续：暂停所有正在跑的窗口；继续时各自从自己的当前步骤接着跑 */
    private void toggleBatchPause() {
        if (!batchMode) return;
        boolean target = !batchPaused;
        batchPaused = target;
        if (batchPauseBtn != null) batchPauseBtn.setText(target ? "继续" : "暂停");
        java.util.ArrayList<RunCtx> all = new java.util.ArrayList<RunCtx>(runCtxs.values());
        for (RunCtx c : all) {
            if (c == null || !c.running) continue;
            enterCtx(c);
            try {
                c.paused = target;
                paused = target;
                try { web.evaluateJavascript("window.__AB_PAUSE=" + target + ";", null); } catch (Throwable ignored) { }
                if (!target) { stepTok++; schedStep(0); }
            } finally {
                leaveCtx(c);
            }
        }
        updateBatchBar(null);
    }

    /** 跳过当前窗口：只结束当前窗，批次继续补位 */
    private void skipBatchWindow() {
        if (!batchMode) {
            Toast.makeText(this, "现在没有批量任务在跑", Toast.LENGTH_SHORT).show();
            return;
        }
        RunCtx c = currentRunCtx();
        if (c == null || !c.batch) {
            Toast.makeText(this, "当前窗口不在批量任务里", Toast.LENGTH_SHORT).show();
            return;
        }
        String nm = c.name;
        batchSkip++;
        batchReport.append("↷ 第 ").append(c.batchOrder + 1).append(" 个窗口 ").append(nm).append("：手动跳过\n");
        logMsg("〔批量〕手动跳过窗口" + (c.win + 1) + "：" + nm);
        enterCtx(c);
        try {
            batchActive = Math.max(0, batchActive - 1);
            endRunState();
        } finally { leaveCtx(c); }
        updateBatchBar(null);
        ui.postDelayed(new Runnable() { public void run() { pumpBatch(); } }, 300);
    }

    private void finishBatch(String why) {
        batchMode = false;
        batchPaused = false;
        batchWaitTok++;
        batchActive = 0;
        if (batchBar != null) batchBar.setVisibility(View.GONE);
        String msg = why + "：成功 " + batchOk + " 个，失败 " + batchFail + " 个"
                + (batchSkip > 0 ? "，跳过 " + batchSkip + " 个" : "") + "，共 " + batchQueue.size() + " 个";
        logMsg("■ " + msg);
        final String report = batchReport.length() == 0
                ? (batchSkip > 0 ? "跳过的窗口没有跑脚本，其余窗口已执行完成。" : "每个窗口都已执行完成。")
                : batchReport.toString();
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        try {
            new AlertDialog.Builder(this, R.style.ABDialog)
                    .setTitle("批量任务结束")
                    .setMessage(msg + "\n\n" + report)
                    .setPositiveButton("知道了", null)
                    .show();
        } catch (Throwable ignored) { }
    }

    private void winsMenuAction(int which) {
        if (which == 0) {
            if (batchMode || anyRunning()) stopBatchAll("已停止执行多个窗口");
            else Toast.makeText(this, "当前没有在执行脚本", Toast.LENGTH_SHORT).show();
        } else if (which == 1) {
            if (batchMode) toggleBatchPause();
            else if (anyRunning()) togglePause();
            else Toast.makeText(this, "当前没有在执行脚本", Toast.LENGTH_SHORT).show();
        } else if (which == 8) {
            showBatchConcurrencyDialog();
        } else if (which == 9) {
            showCookiePool();
        } else if (which == 2) {
            startBatchRun();
        } else if (which == 3) {
            for (int i = 0; i < winStore.urls.size(); i++) {
                if (i == tabCur) web.reload();
            }
            Toast.makeText(this, "已刷新全部 " + winStore.urls.size() + " 个窗口", Toast.LENGTH_SHORT).show();
        } else if (which == 4) {
            final int willClose = Math.max(0, winStore.urls.size() - 1);
            if (willClose == 0) {
                Toast.makeText(this, "现在只有一个窗口，没什么可关的", Toast.LENGTH_SHORT).show();
                return;
            }
            new AlertDialog.Builder(this, R.style.ABDialog)
                    .setTitle("关闭其他 " + willClose + " 个窗口？")
                    .setMessage("只保留当前第 " + (tabCur + 1) + " 个窗口，其余 " + willClose + " 个都会被关掉，"
                            + "里面的页面进度、登录态都找不回来。")
                    .setPositiveButton("关闭其他", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int i) {
                            int before = winStore.urls.size();
                            closeOtherWindowsKeepCurrent();
                            Toast.makeText(MainActivity.this, "已关闭其他 " + (before - 1) + " 个窗口，只剩当前这一个", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        } else if (which == 5) {
            Toast.makeText(this, "脚本列表为空：先「＋添加」或「录制」", Toast.LENGTH_SHORT).show();
            startRun();
        } else if (which == 7) {
            // 清单 T051：所有窗口都关掉，回到单个首页窗口，并清掉历史栈释放内存
            final int cnt = winStore.urls.size();
            if (cnt <= 1 && winStore.urls.size() > 0 && winStore.urls.get(0).equals(HOME)) {
                Toast.makeText(this, "已经是单个首页窗口了", Toast.LENGTH_SHORT).show();
                return;
            }
            new AlertDialog.Builder(this, R.style.ABDialog)
                    .setTitle("关闭全部 " + cnt + " 个窗口？")
                    .setMessage("全部关掉后回到一个干净的首页窗口，当前页的进度和登录态都会丢。")
                    .setPositiveButton("全部关闭", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int i) {
                            stopRunsForWindowReset("关闭全部窗口");
                            winStore.clear();
                            winStore.add(HOME, "新窗口", "", false, false, new WinCookieJar(), false);
                            saveWinCookieJars();
                            setTabCurrent(0);
                            try { if (web != null) web.clearHistory(); } catch (Throwable ignored) { }
                            resetWindows(HOME);
                            applyWinUa(0, web);
                            activateTab(0, HOME);
                            Toast.makeText(MainActivity.this, "已关闭全部窗口，回到首页", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        } else {
            java.util.ArrayList<String[]> bm = readList(bmPref());
            if (bm == null || bm.isEmpty()) {
                Toast.makeText(MainActivity.this, "书签是空的：先在网页里点「加入书签」", Toast.LENGTH_SHORT).show();
                return;
            }
            stopRunsForWindowReset("打开书签窗口");
            destroyAllWinViews();
            winStore.clear();
            for (String[] a : bm) {
                winStore.add(a[1], a[0], "", false, false, new WinCookieJar(), false);
            }
            /* 同上：先补齐全部槽位，再逐窗分配；不能在上面的循环里边 add 边 nextUniqueUa */
            ensureUaSlots();
            for (int bi2 = 0; bi2 < winStore.urls.size(); bi2++) winStore.uas.set(bi2, nextUniqueUa());
            setTabCurrent(0);
            // 恢复时按最近使用时间排序：最常用的窗口排在最前（T057）
            for (String[] a : bm) touchTab(a[1], a[0]);
            sortTabsByRecent();
            setTabCurrent(0);
            ensureWinSlots();
            activateTab(0, winStore.urls.get(0));
        }
    }

    /** 底部 [n]：多窗口列表，和原版一样 */
    /** 长按「新建窗口」：选择空白页还是从当前页派生（T050） */
    private void showNewTabCard(final Dialog tabsDlg, final View anchor) {
        final String cur = tabCur >= 0 && tabCur < winStore.urls.size() ? winStore.urls.get(tabCur) : HOME;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_pop_card);
        box.setPadding(dp(2), dp(4), dp(2), dp(4));

        TextView head = new TextView(this);
        head.setText("新建窗口 · 用哪种起始页");
        head.setTextSize(10f);
        head.setTextColor(0xFF7C8695);
        head.setPadding(dp(10), dp(2), dp(10), dp(3));
        box.addView(head);

        final Dialog[] holder = new Dialog[1];
        String[] items = new String[]{"新建空白页", "复制当前页"};
        for (int i = 0; i < items.length; i++) {
            TextView it = new TextView(this);
            it.setText(items[i]);
            it.setTextSize(11.5f);
            it.setTextColor(0xFFF0F0F0);
            it.setPadding(dp(10), 0, dp(10), 0);
            it.setGravity(Gravity.CENTER_VERTICAL);
            it.setBackgroundResource(R.drawable.sel_pop_item);
            final int which = i;
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { if (holder[0] != null) holder[0].dismiss(); } catch (Throwable ignored) { }
                    if (which == 0) {
                        Toast.makeText(MainActivity.this, "新窗口从首页开始", Toast.LENGTH_SHORT).show();
                        dg("新窗口：空白页");
                    } else {
                        String t = tabCur < winStore.titles.size() ? winStore.titles.get(tabCur) : "";
                        tryAddWindow(cur, t.length() > 0 ? (t + " · 副本") : tabHost(cur) + " 副本");
                        /* tryAddWindow 只入列表并改 tabCur，不会切 web；这里必须真正激活副本，
                           否则 tabCur 指向新窗、web 仍是旧窗，后续刷新/冻结/脚本都会错位。 */
                        activateTab(winStore.urls.size() - 1, cur);
                        Toast.makeText(MainActivity.this, "新窗口从当前页复制：" + cut(tabHost(cur), 18), Toast.LENGTH_SHORT).show();
                    }
                    try { tabsDlg.dismiss(); } catch (Throwable ignored) { }
                    showTabs();
                }
            });
            box.addView(it, new LinearLayout.LayoutParams(-1, dp(33)));
        }
        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(11f);
        cancel.setTextColor(0xFF9AA1AC);
        cancel.setBackgroundResource(R.drawable.sel_pop_item);
        cancel.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        cancel.setPadding(dp(10), 0, dp(10), 0);
        box.addView(cancel, new LinearLayout.LayoutParams(-1, dp(30)));

        final Dialog d = popBelow(box, anchor, dp(120));
        holder[0] = d;
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        d.show();
    }

    private void showTabs() {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF2B2B2B, 0, dp(12)));
        card.setPadding(dp(4), dp(4), dp(4), dp(6));

        final ScrollView sv = new ScrollView(this);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < Math.max(1, winStore.urls.size()); i++) {
            final String u = i < winStore.urls.size() ? winStore.urls.get(i) : HOME;
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(4);
            list.addView(buildTabRow(dlg, i, u), rlp);
        }
        int maxSh = (int) (getResources().getDisplayMetrics().heightPixels * 0.42f);
        int sh = Math.min(maxSh, 4 * dp(68));
        android.widget.FrameLayout sbox = new android.widget.FrameLayout(this);
        sbox.setClipChildren(true);
        sv.setFillViewport(false);
        sbox.addView(sv, new android.widget.FrameLayout.LayoutParams(-1, -1));
        card.addView(sbox, new LinearLayout.LayoutParams(-1, sh));

        View div = new View(this);
        div.setBackgroundColor(0xFF555861);
        card.addView(div, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setBackgroundColor(0xFF2B2B2B);
        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(14);
        cancel.setTextColor(0xFFEDEDED);
        cancel.setGravity(Gravity.CENTER);
        TextView mk = new TextView(this);
        mk.setText("新建窗口");
        mk.setTextSize(14);
        mk.setTextColor(0xFFEDEDED);
        mk.setGravity(Gravity.CENTER);
        TextView more = new TextView(this);
        more.setText("⋮");
        more.setTextSize(16);
        more.setTextColor(0xFFEDEDED);
        more.setGravity(Gravity.CENTER);
        foot.addView(cancel, new LinearLayout.LayoutParams(0, dp(46), 1f));
        View d1 = new View(this);
        d1.setBackgroundColor(0xFF555861);
        foot.addView(d1, new LinearLayout.LayoutParams(1, dp(46)));
        foot.addView(mk, new LinearLayout.LayoutParams(0, dp(46), 1.4f));
        View d2 = new View(this);
        d2.setBackgroundColor(0xFF555861);
        foot.addView(d2, new LinearLayout.LayoutParams(1, dp(46)));
        foot.addView(more, new LinearLayout.LayoutParams(dp(50), dp(46)));
        card.addView(foot);

        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); } });
        mk.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                showNewTabCard(dlg, mk);
                return true;
            }
        });
        mk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!tryAddWindow(HOME, "新窗口")) return;
                final int ni = winStore.urls.size() - 1;
                LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(-1, -2);
                rlp2.topMargin = dp(4);
                list.addView(buildTabRow(dlg, ni, HOME), rlp2);
                sv.post(new Runnable() { public void run() { sv.fullScroll(View.FOCUS_DOWN); } });
                activateTab(ni, HOME);
                Toast.makeText(MainActivity.this, "已新建第 " + winStore.urls.size() + " 个窗口", Toast.LENGTH_SHORT).show();
            }
        });
        more.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.dismiss();
                showWinsMenu();
            }
        });

        dlg.setContentView(card, new LinearLayout.LayoutParams(-1, -2));
        dlg.show();
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams wl = w.getAttributes();
            wl.gravity = Gravity.BOTTOM;
            wl.dimAmount = 0.3f;
            w.setAttributes(wl);
            wl.gravity = Gravity.BOTTOM;
            w.setAttributes(wl);
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.96f),
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    /** 顶部 ⋮：页面属性 / 截屏，和原版一样 */
    private void pageMenu() {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF2F2F2F, 0, 2));

        String[] items = { "页面属性", "运行环境", "截屏", "日志记录" };
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(items[i]);
            tv.setTextSize(14);
            tv.setTextColor(0xFFEDEDED);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(16), dp(11), dp(16), dp(11));
            tv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    dlg.dismiss();
                    if (idx == 0) showPageProps();
                    else if (idx == 1) showEnvProps();
                    else if (idx == 2) doScreenshot();
                    else showLogBook();
                }
            });
            card.addView(tv, new LinearLayout.LayoutParams(dp(120), -2));
        }
        dlg.setContentView(card, new LinearLayout.LayoutParams(dp(120), -2));
        dlg.show();
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams wl = w.getAttributes();
            wl.gravity = Gravity.TOP | Gravity.RIGHT;
            wl.x = dp(4);
            wl.y = dp(50);
            w.setAttributes(wl);
        }
    }

    /** 页面采集脚本：统计内容、收集可定位/可编辑元素（存入 window.__abEls） */
    private static final String JS_INSPECT = "(function(){try{"
            + "window.__abEls=[];"
            + "var b=document.body||document.documentElement;"
            + "var txt=(b.innerText||'').replace(/\\s+/g,' ').trim();"
            + "var all=document.getElementsByTagName('*');"
            + "window.__abSel=function(e){var p=[];while(e&&e.nodeType===1&&p.length<5){var s=e.tagName.toLowerCase();"
            + "if(e.id){p.unshift('#'+e.id);break;}"
            + "var cl=(typeof e.className==='string'?e.className:'').trim().split(' ')[0];if(cl)s+='.'+cl;"
            + "if(e.parentElement){var i=1,pr=e;while((pr=pr.previousElementSibling)){if(pr.tagName===e.tagName)i++;}"
            + "if(i>1)s+=':nth-of-type('+i+')';}"
            + "p.unshift(s);e=e.parentElement;}return p.join(' > ');};"
            + "var items=[],CAP=80;"
            + "function push(e,k){if(!e||items.length>=CAP)return;var ix=items.length;window.__abEls.push(e);"
            + "var t=(e.innerText||e.value||e.alt||e.getAttribute('src')||'').replace(/\\s+/g,' ').trim();"
            + "if(t.length>22)t=t.substring(0,22)+'…';"
            + "var cls=(typeof e.className==='string'?e.className:'').split(' ')[0];"
            + "var lb=e.tagName.toLowerCase()+(e.id?'#'+e.id:(cls?'.'+cls:''));"
            + "items.push({i:ix,k:k,l:lb,t:t});}"
            + "var hs=document.querySelectorAll('h1,h2,h3,h4,h5');for(var i=0;i<hs.length&&i<18;i++)push(hs[i],'h');"
            + "var fs=document.forms;for(var i=0;i<fs.length&&i<4;i++)push(fs[i],'f');"
            + "var im=document.images;for(var i=0;i<im.length&&i<20;i++)push(im[i],'i');"
            + "var lk=document.links;for(var i=0;i<lk.length&&i<24;i++)push(lk[i],'a');"
            + "var ip=document.querySelectorAll('input,button,select,textarea');for(var i=0;i<ip.length&&i<16;i++)push(ip[i],'n');"
            + "return JSON.stringify({title:document.title||'',url:location.href||'',cs:document.characterSet||'',"
            + "rd:document.readyState||'',chars:txt.length,img:im.length,link:lk.length,sc:document.scripts.length,"
            + "fm:fs.length,el:all.length,items:items});"
            + "}catch(e){return JSON.stringify({err:String(e)});}})()";

    /** 点页取元素：开启后点页面元素即回调 Bridge.pick */
    private static final String JS_PICK = "(function(){window.__abPickOn=false;"
            + "if(!window.__abPickL){window.__abPickL=function(ev){"
            + "if(!window.__abPickOn)return;var e=ev.target;"
            + "if(!e||!e.tagName||e.tagName.toLowerCase()==='body')return;"
            + "ev.preventDefault();ev.stopPropagation();window.__abPickOn=false;"
            + "window.__abPickEl=e;var o=e.getAttribute('style');e.style.outline='3px solid #ff3b30';"
            + "setTimeout(function(){if(o===null)e.removeAttribute('style');else e.setAttribute('style',o);},900);"
            + "var sel='';try{sel=window.__abSel?window.__abSel(e):e.tagName.toLowerCase();}catch(x){sel=e.tagName.toLowerCase();}"
            + "try{Android.pick(JSON.stringify({tag:e.tagName.toLowerCase(),"
            + "txt:String(e.innerText||e.value||'').replace(/\\s+/g,' ').substring(0,40),sel:sel}));}catch(x){}"
            + "};document.addEventListener('click',window.__abPickL,true);}"
            + "window.__abPickOn=true;return true;})()";

    /** 撤销上一步改动 */
    private static final String JS_UNDO = "(function(){var u=window.__abUndo;"
            + "if(!u||!u.length)return '0';try{u.pop()();}catch(x){}return String(u.length);})()";

    /** 页面属性 →「找可用地址」：手填网址，以域名为唯一线索做解析体检并给出可用地址 */
    private void hideInput(View v) {
        try {
            android.view.inputmethod.InputMethodManager im =
                    (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
        } catch (Throwable ignored) { }
    }

    /** 页面属性 →「修改首页文件」：直接编辑首页源码，存到私有目录后立即生效 */
    private void showHomeSourceEditor() {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF191E24, 0xFF323A45, 14));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(10), dp(8), dp(4));
        TextView title = new TextView(this);
        title.setText("修改首页文件");
        title.setTextSize(15);
        title.setTextColor(0xFFFFFFFF);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextSize(12.5f);
        close.setTextColor(0xFF7B92FF);
        close.setPadding(dp(8), dp(4), dp(10), dp(4));
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { hideInput(card); dlg.dismiss(); }
        });
        head.addView(close, new LinearLayout.LayoutParams(-2, -2));
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(6), dp(14), dp(10));

        TextView tip = new TextView(this);
        tip.setText("改的是内置首页的源码（按钮、文字、链接都在这），保存后立即重载首页。改坏了点「恢复默认」就能还原。");
        tip.setTextSize(11.5f);
        tip.setTextColor(0xFF9AA6B2);
        tip.setLineSpacing(dp(2), 1f);
        body.addView(tip, new LinearLayout.LayoutParams(-1, -2));

        final EditText ed = new EditText(this);
        ed.setTextSize(11.5f);
        ed.setTextColor(0xFFEDEDED);
        ed.setHintTextColor(0xFF7C858F);
        ed.setGravity(Gravity.TOP | Gravity.LEFT);
        ed.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        ed.setBackgroundDrawable(roundBox(0xFF23262B, 0xFF3F4550, 2));
        ed.setPadding(dp(10), dp(8), dp(10), dp(8));
        try {
            ed.setTypeface(android.graphics.Typeface.MONOSPACE);
        } catch (Throwable ignored) { }
        String src = readHomeSource();
        ed.setText(src);
        try { ed.setSelection(0); } catch (Throwable ignored) { }
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, dp(320));
        elp.topMargin = dp(8);
        body.addView(ed, elp);

        final TextView status = new TextView(this);
        status.setTextSize(10);
        status.setTextColor(0xFF8E9AA8);
        status.setText("当前：内置首页" + (homeFile().exists() ? "（已改过）" : ""));
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(-1, -2);
        stp.topMargin = dp(4);
        body.addView(status, stp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(10);
        TextView save = pill("保存并重载", new Runnable() {
            public void run() {
                String txt = ed.getText() == null ? "" : ed.getText().toString();
                if (txt.trim().length() == 0) {
                    Toast.makeText(MainActivity.this, "内容为空，没保存", Toast.LENGTH_SHORT).show();
                    return;
                }
                try {
                    java.io.FileOutputStream fo = new java.io.FileOutputStream(homeFile());
                    fo.write(txt.getBytes("UTF-8"));
                    fo.flush();
                    fo.close();
                } catch (Throwable t) {
                    Toast.makeText(MainActivity.this, "保存失败：" + t.getMessage(), Toast.LENGTH_LONG).show();
                    return;
                }
                hideInput(card);
                dlg.dismiss();
                refreshHomeUrl();
                try { web.loadUrl(HOME); } catch (Throwable ignored) { }
                Toast.makeText(MainActivity.this, "首页已更新", Toast.LENGTH_SHORT).show();
            }
        });
        save.setTextSize(12.5f);
        save.setBackgroundDrawable(roundBox(0xFF7B92FF, 0, 2));
        save.setTextColor(0xFF1B1E23);
        row.addView(save, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView reset = pill("恢复默认", new Runnable() {
            public void run() {
                boolean had = homeFile().exists();
                try { homeFile().delete(); } catch (Throwable ignored) { }
                hideInput(card);
                dlg.dismiss();
                refreshHomeUrl();
                try { web.loadUrl(HOME); } catch (Throwable ignored) { }
                Toast.makeText(MainActivity.this, had ? "已恢复内置首页" : "本来就没改过", Toast.LENGTH_SHORT).show();
            }
        });
        reset.setTextSize(12.5f);
        LinearLayout.LayoutParams rp2 = new LinearLayout.LayoutParams(0, -2, 1f);
        rp2.leftMargin = dp(8);
        row.addView(reset, rp2);
        body.addView(row, rlp);

        card.addView(body, new LinearLayout.LayoutParams(-1, -2));
        dlg.setContentView(card);
        dlg.setCanceledOnTouchOutside(false);
        try {
            Window w = dlg.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(0x00000000));
                w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.95f), -2);
                w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
        } catch (Throwable ignored) { }
        dlg.show();
    }

    /* ===== 首页列表式编辑 4.11.0 ===== */

    private static final int HI_TITLE = 0;
    private static final int HI_LINK = 1;

    private static class HomeItem {
        int type;
        String text;
        int ts, te;
        String href;
        int hs = -1, he = -1;
    }

    private static String homeDecode(String x) {
        if (x == null) return "";
        String r = x.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<")
                   .replace("&gt;", ">").replace("&quot;", "\"");
        return r.replaceAll("\\s+", " ").trim();
    }

    private static boolean inRanges(java.util.List<int[]> rs, int p) {
        for (int i = 0; i < rs.size(); i++) {
            int[] r = rs.get(i);
            if (p >= r[0] && p < r[1]) return true;
        }
        return false;
    }

    private static int[] firstTextSpan(String src, int from, int to) {
        if (to > src.length()) to = src.length();
        int i = from;
        while (i < to) {
            int lt = src.indexOf('<', i);
            int limit = (lt < 0 || lt > to) ? to : lt;
            String seg = src.substring(i, limit);
            int a = 0, b = seg.length();
            while (a < b && Character.isWhitespace(seg.charAt(a))) a++;
            while (b > a && Character.isWhitespace(seg.charAt(b - 1))) b--;
            if (b > a && !homeDecode(seg.substring(a, b)).isEmpty()) return new int[]{i + a, i + b};
            if (lt < 0 || lt > to) return null;
            int gt = src.indexOf('>', lt);
            if (gt < 0 || gt > to) return null;
            i = gt + 1;
        }
        return null;
    }

    private java.util.List<HomeItem> parseHomeItems(String src) {
        java.util.List<HomeItem> out = new java.util.ArrayList<HomeItem>();
        java.util.List<int[]> skip = new java.util.ArrayList<int[]>();
        String[] tags = {"head", "style", "script", "title", "noscript"};
        for (int t = 0; t < tags.length; t++) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("<" + tags[t] + "\\b[\\s\\S]*?</" + tags[t] + ">",
                    java.util.regex.Pattern.CASE_INSENSITIVE).matcher(src);
            while (m.find()) skip.add(new int[]{m.start(), m.end()});
        }
        java.util.regex.Matcher dm = java.util.regex.Pattern.compile("<dt\\b[^>]*>([\\s\\S]*?)</dt>",
                java.util.regex.Pattern.CASE_INSENSITIVE).matcher(src);
        while (dm.find()) {
            int[] sp = firstTextSpan(src, dm.start(1), dm.end(1));
            if (sp == null) continue;
            HomeItem it = new HomeItem();
            it.type = HI_TITLE;
            it.text = homeDecode(src.substring(sp[0], sp[1]));
            it.ts = sp[0];
            it.te = sp[1];
            out.add(it);
        }
        java.util.regex.Matcher am = java.util.regex.Pattern.compile("<a\\b[^>]*>",
                java.util.regex.Pattern.CASE_INSENSITIVE).matcher(src);
        while (am.find()) {
            if (inRanges(skip, am.start())) continue;
            int close = src.indexOf("</a>", am.end());
            if (close < 0) continue;
            int[] sp = firstTextSpan(src, am.end(), close);
            if (sp == null) continue;
            HomeItem it = new HomeItem();
            it.type = HI_LINK;
            it.text = homeDecode(src.substring(sp[0], sp[1]));
            it.ts = sp[0];
            it.te = sp[1];
            java.util.regex.Matcher hm = java.util.regex.Pattern.compile("href\\s*=\\s*[\"']").matcher(src);
            hm.region(am.start(), am.end());
            if (hm.find()) {
                int q = hm.end();
                char quote = src.charAt(q - 1);
                int qe = src.indexOf(quote, q);
                if (qe > 0 && qe <= am.end()) { it.href = src.substring(q, qe).trim(); it.hs = q; it.he = qe; }
            }
            out.add(it);
        }
        java.util.Collections.sort(out, new java.util.Comparator<HomeItem>() {
            public int compare(HomeItem a, HomeItem b) { return a.ts - b.ts; }
        });
        return out;
    }

    private String applyItemEdit(String src, HomeItem it, String newText, String newHref) {
        StringBuilder sb = new StringBuilder(src);
        boolean hasHref = (newHref != null && it.hs >= 0 && it.he > it.hs && it.he <= src.length());
        if (hasHref && it.hs > it.ts) {
            sb.replace(it.hs, it.he, newHref);
            sb.replace(it.ts, it.te, newText);
        } else {
            sb.replace(it.ts, it.te, newText);
            if (hasHref) sb.replace(it.hs, it.he, newHref);
        }
        return sb.toString();
    }

    private void saveHomeSource(String txt) throws java.io.IOException {
        java.io.FileOutputStream fo = new java.io.FileOutputStream(homeFile());
        fo.write(txt.getBytes("UTF-8"));
        fo.flush();
        fo.close();
    }

    /* ---------- 统一的弹窗外观 ---------- */

    private LinearLayout uiCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF191E24, 0xFF323A45, 14));
        return card;
    }

    private LinearLayout uiHead(LinearLayout card, String text, final Dialog dlg, final View softTarget) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(18), dp(14), dp(12), dp(10));
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(16);
        t.setTextColor(0xFFF3F6FA);
        try { t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD); } catch (Throwable ignored) { }
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextSize(12);
        close.setTextColor(0xFFA9B6FF);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(12), dp(5), dp(12), dp(5));
        close.setBackgroundDrawable(roundBox(0xFF262D36, 0xFF3A424E, 11));
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (softTarget != null) hideInput(softTarget);
                dlg.dismiss();
            }
        });
        head.addView(close, new LinearLayout.LayoutParams(-2, -2));
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));
        View line = new View(this);
        line.setBackgroundColor(0xFF2B323C);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, dp(1));
        llp.leftMargin = dp(14);
        llp.rightMargin = dp(14);
        card.addView(line, llp);
        return head;
    }

    private EditText uiInput(String hint, float size) {
        EditText et = new EditText(this);
        et.setTextSize(size);
        et.setTextColor(0xFFEDF1F6);
        et.setHintTextColor(0xFF6F7885);
        et.setBackgroundDrawable(roundBox(0xFF20262D, 0xFF39424E, 10));
        et.setPadding(dp(12), dp(9), dp(12), dp(9));
        et.setHint(hint);
        et.setSingleLine(true);
        return et;
    }

    private android.graphics.drawable.Drawable uiRowBg(int fill, int stroke) {
        try {
            return new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x33FFFFFF),
                    roundBox(fill, stroke, 10), null);
        } catch (Throwable t) {
            return roundBox(fill, stroke, 10);
        }
    }

    private TextView uiBtn(String text, boolean primary) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12.5f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(10), dp(10), dp(10), dp(10));
        if (primary) {
            tv.setTextColor(0xFF12161B);
            tv.setBackgroundDrawable(roundBox(0xFF7B92FF, 0, 12));
        } else {
            tv.setTextColor(0xFFD5DCE5);
            tv.setBackgroundDrawable(roundBox(0xFF262D36, 0xFF39424E, 12));
        }
        return tv;
    }

    private void uiWindow(Dialog dlg, float widthRatio) {
        dlg.setCanceledOnTouchOutside(false);
        try {
            Window w = dlg.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(0x00000000));
                w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * widthRatio), -2);
                w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
        } catch (Throwable ignored) { }
        dlg.show();
    }

    /** 页面属性 →「修改首页文件」：把首页里的按钮和标题一条条列出来，点哪条改哪条 */
    private void showHomeEditor() {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = uiCard();

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(2), dp(16), dp(14));

        TextView tip = new TextView(this);
        tip.setText("下面就是首页现成的内容。按钮点开能改“显示文字”和“跳转链接”，分组标题点开只改文字；存一项就立刻生效。");
        tip.setTextSize(11);
        tip.setTextColor(0xFF8792A1);
        tip.setLineSpacing(dp(3), 1f);
        body.addView(tip, new LinearLayout.LayoutParams(-1, -2));

        final EditText search = uiInput("找哪一条：输入按钮文字或网址片段", 12f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(10);
        body.addView(search, slp);

        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(box, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-1, dp(330));
        vlp.topMargin = dp(10);
        body.addView(sv, vlp);

        final TextView status = new TextView(this);
        status.setTextSize(10);
        status.setTextColor(0xFF7C8794);
        status.setText(homeFile().exists() ? "● 当前：已改过的首页" : "● 当前：内置首页");
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(-1, -2);
        stp.topMargin = dp(6);
        body.addView(status, stp);

        final String[] srcRef = new String[]{readHomeSource()};
        final java.util.List<HomeItem> items = parseHomeItems(srcRef[0]);
        final boolean[] dirty = new boolean[]{false};
        final Runnable[] renderRef = new Runnable[1];

        renderRef[0] = new Runnable() {
            public void run() {
                box.removeAllViews();
                String q = search.getText() == null ? "" : search.getText().toString().trim().toLowerCase();
                int shown = 0;
                for (int i = 0; i < items.size(); i++) {
                    final HomeItem it = items.get(i);
                    if (q.length() > 0 && it.type == HI_TITLE && it.text != null
                            && it.text.toLowerCase().indexOf(q) < 0) continue;
                    if (q.length() > 0 && it.type == HI_LINK) {
                        String tx = it.text == null ? "" : it.text.toLowerCase();
                        String hh = it.href == null ? "" : it.href.toLowerCase();
                        if (tx.indexOf(q) < 0 && hh.indexOf(q) < 0) continue;
                    }
                    LinearLayout row = new LinearLayout(MainActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setPadding(0, 0, dp(10), 0);
                    row.setBackgroundDrawable(uiRowBg(0xFF21272F, 0xFF333B47));

                    View bar = new View(MainActivity.this);
                    bar.setBackgroundColor(it.type == HI_TITLE ? 0xFFE0A93C : 0xFF6E86F5);
                    row.addView(bar, new LinearLayout.LayoutParams(dp(3), -1));

                    LinearLayout col = new LinearLayout(MainActivity.this);
                    col.setOrientation(LinearLayout.VERTICAL);
                    col.setPadding(dp(11), dp(9), dp(6), dp(9));

                    TextView t1 = new TextView(MainActivity.this);
                    t1.setText(it.type == HI_TITLE ? it.text : it.text);
                    t1.setTextSize(it.type == HI_TITLE ? 12.5f : 13.5f);
                    t1.setTextColor(it.type == HI_TITLE ? 0xFFF0D79B : 0xFFC9D3FF);
                    if (it.type == HI_TITLE) {
                        try { t1.setTypeface(t1.getTypeface(), android.graphics.Typeface.BOLD); } catch (Throwable ignored) { }
                    }
                    col.addView(t1, new LinearLayout.LayoutParams(-1, -2));

                    if (it.type == HI_LINK && it.href != null && it.href.length() > 0) {
                        TextView t2 = new TextView(MainActivity.this);
                        t2.setText(it.href);
                        t2.setTextSize(9.5f);
                        t2.setTextColor(0xFF75808D);
                        t2.setSingleLine(true);
                        t2.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                        LinearLayout.LayoutParams t2p = new LinearLayout.LayoutParams(-1, -2);
                        t2p.topMargin = dp(2);
                        col.addView(t2, t2p);
                    } else if (it.type == HI_TITLE) {
                        TextView t3 = new TextView(MainActivity.this);
                        t3.setText("分组标题 · 只改文字");
                        t3.setTextSize(9.5f);
                        t3.setTextColor(0xFF75808D);
                        LinearLayout.LayoutParams t3p = new LinearLayout.LayoutParams(-1, -2);
                        t3p.topMargin = dp(2);
                        col.addView(t3, t3p);
                    }
                    row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

                    row.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            showHomeItemEditor(it, new Runnable() {
                                public void run() {
                                    srcRef[0] = readHomeSource();
                                    items.clear();
                                    items.addAll(parseHomeItems(srcRef[0]));
                                    dirty[0] = false;
                                    renderRef[0].run();
                                    status.setText("● 已生效：首页已经换成新的了");
                                }
                            });
                        }
                    });
                    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
                    ilp.topMargin = dp(6);
                    box.addView(row, ilp);
                    shown++;
                }
                if (shown == 0) {
                    TextView none = new TextView(MainActivity.this);
                    none.setText("没有匹配的内容，换个词试试");
                    none.setTextSize(12f);
                    none.setTextColor(0xFFFFA6A6);
                    none.setPadding(dp(2), dp(10), dp(2), dp(10));
                    box.addView(none, new LinearLayout.LayoutParams(-1, -2));
                }
            }
        };
        renderRef[0].run();

        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable s) { renderRef[0].run(); }
        });

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(10);
        TextView all = uiBtn("整份源码", false);
        all.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                hideInput(card);
                dlg.dismiss();
                showHomeSourceEditor();
            }
        });
        row2.addView(all, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView reset = uiBtn("恢复默认", false);
        reset.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean had = homeFile().exists();
                try { homeFile().delete(); } catch (Throwable ignored) { }
                hideInput(card);
                dirty[0] = false;
                dlg.dismiss();
                refreshHomeUrl();
                try { web.loadUrl(HOME); } catch (Throwable ignored) { }
                Toast.makeText(MainActivity.this, had ? "已恢复内置首页" : "本来就没改过", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams rp2 = new LinearLayout.LayoutParams(0, -2, 1f);
        rp2.leftMargin = dp(8);
        row2.addView(reset, rp2);
        body.addView(row2, rlp);

        uiHead(card, "修改首页文件", dlg, card);
        card.addView(body, new LinearLayout.LayoutParams(-1, -2));
        dlg.setContentView(card);
        uiWindow(dlg, 0.95f);
    }

    /** 改一条：显示文字 + 跳转链接；点保存立刻生效 */
    private void showHomeItemEditor(final HomeItem it, final Runnable afterSave) {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = uiCard();

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(10), dp(16), dp(14));

        TextView lb1 = new TextView(this);
        lb1.setText("显示文字");
        lb1.setTextSize(11);
        lb1.setTextColor(0xFF8792A1);
        body.addView(lb1, new LinearLayout.LayoutParams(-1, -2));

        final EditText et = uiInput("按钮上显示的字", 13f);
        et.setText(it.text);
        LinearLayout.LayoutParams e1 = new LinearLayout.LayoutParams(-1, -2);
        e1.topMargin = dp(4);
        body.addView(et, e1);

        final EditText eh;
        if (it.type == HI_LINK) {
            TextView lb2 = new TextView(this);
            lb2.setText("跳转链接");
            lb2.setTextSize(11);
            lb2.setTextColor(0xFF8792A1);
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(-1, -2);
            l2.topMargin = dp(11);
            body.addView(lb2, l2);

            eh = uiInput("http://…", 11.5f);
            eh.setText(it.href == null ? "" : it.href);
            eh.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
            LinearLayout.LayoutParams e2 = new LinearLayout.LayoutParams(-1, -2);
            e2.topMargin = dp(4);
            body.addView(eh, e2);
        } else {
            eh = null;
        }

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(14);
        TextView save = uiBtn("保存并立即生效", true);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String nt = et.getText() == null ? "" : et.getText().toString().trim();
                if (nt.length() == 0) {
                    Toast.makeText(MainActivity.this, "文字不能为空", Toast.LENGTH_SHORT).show();
                    return;
                }
                String nh = null;
                if (eh != null) {
                    nh = eh.getText() == null ? "" : eh.getText().toString().trim();
                    if (nh.length() == 0) nh = null;
                    if (nh != null && !nh.startsWith("http") && !nh.startsWith("/") && !nh.startsWith("#")) {
                        nh = "http://" + nh;
                    }
                }
                String src = readHomeSource();
                if (it.te > src.length() || it.ts >= it.te) {
                    Toast.makeText(MainActivity.this, "首页内容变过了，重开一次面板", Toast.LENGTH_SHORT).show();
                    return;
                }
                String ns = applyItemEdit(src, it, nt, nh);
                try {
                    saveHomeSource(ns);
                } catch (Throwable t) {
                    Toast.makeText(MainActivity.this, "保存失败：" + t.getMessage(), Toast.LENGTH_LONG).show();
                    return;
                }
                // 存完立刻换上，不等关面板
                refreshHomeUrl();
                try { web.loadUrl(HOME); } catch (Throwable ignored) { }
                hideInput(card);
                dlg.dismiss();
                Toast.makeText(MainActivity.this, "已保存，首页已更新", Toast.LENGTH_SHORT).show();
                afterSave.run();
            }
        });
        btns.addView(save, new LinearLayout.LayoutParams(0, -2, 1.35f));
        TextView cancel = uiBtn("取消", false);
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { hideInput(card); dlg.dismiss(); }
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.leftMargin = dp(8);
        btns.addView(cancel, cp);
        body.addView(btns, blp);

        uiHead(card, it.type == HI_TITLE ? "改分组标题" : "改按钮", dlg, card);
        card.addView(body, new LinearLayout.LayoutParams(-1, -2));
        dlg.setContentView(card);
        uiWindow(dlg, 0.92f);
    }

    private void showFindLivePanel(final String preset) {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF191E24, 0xFF323A45, 14));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(10), dp(8), dp(4));
        TextView title = new TextView(this);
        title.setText("找可用地址");
        title.setTextSize(15);
        title.setTextColor(0xFFFFFFFF);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextSize(12.5f);
        close.setTextColor(0xFF7B92FF);
        close.setPadding(dp(8), dp(4), dp(10), dp(4));
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        head.addView(close, new LinearLayout.LayoutParams(-2, -2));
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(6), dp(14), dp(10));

        TextView tip = new TextView(this);
        tip.setText("填网址或域名都行，只填域名会自动补 http://。判断只走域名解析：有 IP 就直接给地址，查不到就说清死在哪一步。");
        tip.setTextSize(11.5f);
        tip.setTextColor(0xFF9AA6B2);
        tip.setLineSpacing(dp(2), 1f);
        body.addView(tip, new LinearLayout.LayoutParams(-1, -2));

        final EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setHint("例如 pk11.cn 或 homeapi.i8wan.com/login.action");
        et.setTextSize(12.5f);
        et.setTextColor(0xFFEDEDED);
        et.setHintTextColor(0xFF7C858F);
        et.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        et.setBackgroundDrawable(roundBox(0xFF23262B, 0xFF3F4550, 2));
        et.setPadding(dp(10), dp(8), dp(10), dp(8));
        String cu = "";
        try { cu = web.getUrl(); } catch (Throwable ignored) { }
        String pre = preset != null ? preset : "";
        if (cu != null && cu.startsWith("http")) pre = cu;
        et.setText(pre);
        et.setSelection(pre.length());
        et.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
        elp.topMargin = dp(8);
        body.addView(et, elp);

        final LinearLayout resBox = new LinearLayout(this);
        resBox.setOrientation(LinearLayout.VERTICAL);
        final ScrollView resScroll = new ScrollView(this);
        resScroll.addView(resBox, new LinearLayout.LayoutParams(-1, -2));
        final LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(6);
        body.addView(resScroll, rlp);

        final TextView status = new TextView(this);
        status.setTextSize(11.5f);
        status.setTextColor(0xFFCBD2DC);
        status.setLineSpacing(dp(2), 1f);
        status.setTextIsSelectable(true);
        resBox.addView(status, new LinearLayout.LayoutParams(-1, -2));

        final Runnable go = new Runnable() {
            public void run() {
                hideInput(et);
                String raw = et.getText() == null ? "" : et.getText().toString().trim();
                if (raw.length() == 0) {
                    Toast.makeText(MainActivity.this, "先填一个网址或域名", Toast.LENGTH_SHORT).show();
                    return;
                }
                String v = raw;
                if (!v.toLowerCase().startsWith("http://") && !v.toLowerCase().startsWith("https://")) v = "http://" + v;
                String host = "";
                try { host = android.net.Uri.parse(v).getHost(); } catch (Throwable ignored) { }
                if (host == null || host.length() == 0) {
                    Toast.makeText(MainActivity.this, "这个网址看不出域名，检查一下", Toast.LENGTH_SHORT).show();
                    return;
                }
                resBox.removeAllViews();
                status.setText("正在查 " + host + " 的解析记录…");
                status.setTextColor(0xFF9AA6B2);
                resBox.addView(status, new LinearLayout.LayoutParams(-1, -2));
                final String fHost = host;
                final String fUrl = v;
                new Thread(new Runnable() {
                    public void run() {
                        final java.util.List<String[]> items = new java.util.ArrayList<String[]>();
                        String n0 = "";
                        try { n0 = dnsVerdict(fHost, items); } catch (Throwable ignored) { }
                        final String note = n0;
                        ui.post(new Runnable() {
                            public void run() {
                                resBox.removeAllViews();
                                final Runnable fit = new Runnable() {
                                    public void run() {
                                        resBox.post(new Runnable() {
                                            public void run() {
                                                int h = resBox.getHeight();
                                                rlp.height = h > dp(210) ? dp(210) : -2;
                                                resScroll.setLayoutParams(rlp);
                                            }
                                        });
                                    }
                                };
                                TextView head2 = new TextView(MainActivity.this);
                                head2.setText(fHost);
                                head2.setTextSize(12f);
                                head2.setTextColor(0xFFEDEDED);
                                head2.setPadding(0, dp(2), 0, dp(4));
                                resBox.addView(head2, new LinearLayout.LayoutParams(-1, -2));

                                TextView nt = new TextView(MainActivity.this);
                                nt.setText(note);
                                nt.setTextSize(11f);
                                nt.setTextColor(0xFF8E9AA8);
                                nt.setLineSpacing(dp(2), 1f);
                                nt.setTextIsSelectable(true);
                                resBox.addView(nt, new LinearLayout.LayoutParams(-1, -2));

                                if (items.size() == 0) {
                                    TextView none = new TextView(MainActivity.this);
                                    none.setText("没有找到可用的地址。");
                                    none.setTextSize(12f);
                                    none.setTextColor(0xFFFFA6A6);
                                    none.setPadding(0, dp(8), 0, 0);
                                    resBox.addView(none, new LinearLayout.LayoutParams(-1, -2));
                                    fit.run();
                                    return;
                                }
                                for (int i = 0; i < items.size(); i++) {
                                    final String u = items.get(i)[0];
                                    String t = items.get(i)[1];
                                    TextView it = new TextView(MainActivity.this);
                                    it.setText((t != null && t.length() > 0 ? t + "\n" : "") + u);
                                    it.setTextSize(12f);
                                    it.setTextColor(0xFF9DB2FF);
                                    it.setLineSpacing(dp(2), 1f);
                                    it.setPadding(dp(2), dp(8), dp(2), dp(8));
                                    it.setBackgroundDrawable(roundBox(0xFF23262B, 0xFF3F4550, 2));
                                    it.setOnClickListener(new View.OnClickListener() {
                                        public void onClick(View v2) {
                                            dlg.dismiss();
                                            try { web.loadUrl(u); } catch (Throwable ignored) { }
                                        }
                                    });
                                    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
                                    ilp.topMargin = dp(6);
                                    resBox.addView(it, ilp);
                                }
                                fit.run();
                            }
                        });
                    }
                }).start();
            }
        };

        et.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, KeyEvent ev) {
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO
                        || actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                        || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    go.run();
                    return true;
                }
                return false;
            }
        });

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView go2 = pill("开始查", go);
        go2.setTextSize(12.5f);
        go2.setBackgroundDrawable(roundBox(0xFF7B92FF, 0, 2));
        go2.setTextColor(0xFF1B1E23);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -2);
        glp.topMargin = dp(10);
        btns.addView(go2, glp);
        body.addView(btns, new LinearLayout.LayoutParams(-1, -2));

        card.addView(body, new LinearLayout.LayoutParams(-1, -2));
        dlg.setContentView(card);
        dlg.setCanceledOnTouchOutside(true);
        try {
            Window w = dlg.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(0x00000000));
                w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.92f), -2);
                w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
        } catch (Throwable ignored) { }
        dlg.show();
    }

    /** 顶部 ⋮ →「页面属性」：只看网页本身——内容统计、结构大纲、元素查看与就地修改 */
    private void showPageProps() {
        web.evaluateJavascript(JS_INSPECT, new android.webkit.ValueCallback<String>() {
            public void onReceiveValue(String val) {
                String raw = val;
                try {
                    if (raw != null && raw.length() > 1 && raw.charAt(0) == '"')
                        raw = new org.json.JSONTokener(raw).nextValue().toString();
                } catch (Exception ignored) { }
                JSONObject o = new JSONObject();
                try { o = new JSONObject(raw == null ? "{}" : raw); } catch (Exception ignored) { }
                showPageCard(o);
            }
        });
    }

    /** 全工程统一卡片列表：序号圆标、标题/副标题、圆角描边、右侧箭头。 */
    private LinearLayout buildCardRow(int index, String text) {
        String raw = text == null ? "" : text;
        String title = raw, sub = "第 " + (index + 1) + " 项";
        String state = "";
        if (raw.indexOf('\u0001') > 0) {
            state = raw.substring(0, raw.indexOf('\u0001')).trim();
            String line = raw.substring(raw.indexOf('\u0001') + 1);
            title = line;
            sub = "";
        } else {
            int nl = raw.indexOf('\n');
            if (nl >= 0) { title = raw.substring(0, nl); sub = raw.substring(nl + 1); }
        }
        java.util.regex.Matcher pm = java.util.regex.Pattern.compile("((?:\\d{1,3}\\.){3}\\d{1,3}:\\d{2,5})").matcher(title);
        if (pm.find()) {
            String ip = pm.group(1);
            title = ip;
            String tail = raw.replace(ip, "").replace("\u3000", " ").trim();
            sub = tail.length() == 0 ? sub : tail;
        }

        int accent = UiTheme.pack().accent;
        if (state.startsWith("✓")) accent = UiTheme.pack().success;
        else if (state.startsWith("×")) accent = UiTheme.pack().danger;
        else if (state.startsWith("○")) accent = UiTheme.pack().warn;

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setMinimumHeight(dp(64));
        row.setBackgroundDrawable(DreamUi.raised(this, 18, state.length() > 0));
        row.setElevation(dp(4));
        try { row.setClipToOutline(true); } catch (Throwable ignored) { }

        LinearLayout badgeBox = new LinearLayout(this);
        badgeBox.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{UiTheme.blend(accent, 0xFFFFFFFF, 0.25f), accent});
        bg.setCornerRadius(dp(13));
        bg.setStroke(dp(1), UiTheme.alpha(accent, 0xB0));
        badgeBox.setBackgroundDrawable(bg);
        TextView badge = new TextView(this);
        badge.setText(state.length() > 0 ? state.substring(0, 1) : (index < 9 ? "0" + (index + 1) : String.valueOf(index + 1)));
        badge.setTextSize(state.length() > 0 ? 16f : 11f);
        badge.setTextColor(UiTheme.pack().onAccent);
        badge.setGravity(Gravity.CENTER);
        badge.setTypeface(badge.getTypeface(), android.graphics.Typeface.BOLD);
        badgeBox.addView(badge, new LinearLayout.LayoutParams(-1, -1));
        row.addView(badgeBox, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12), 0, dp(6), 0);

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(13.5f);
        tv.setTextColor(UiTheme.pack().text);
        tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        body.addView(tv, new LinearLayout.LayoutParams(-1, -2));

        TextView sv = new TextView(this);
        sv.setText(sub.length() == 0 ? (state.length() > 0 ? "已检测" : "已就绪") : sub);
        sv.setTextSize(10.5f);
        sv.setTextColor(UiTheme.pack().textDim);
        sv.setMaxLines(2);
        sv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sv.setPadding(0, dp(4), 0, 0);
        body.addView(sv, new LinearLayout.LayoutParams(-1, -2));

        row.addView(body, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(22f);
        arrow.setTextColor(UiTheme.pack().accent);
        arrow.setGravity(Gravity.CENTER);
        row.addView(arrow, new LinearLayout.LayoutParams(dp(24), dp(40)));
        return row;
    }

    private void styleCardList(ListView lv) {
        lv.setDivider(null);
        lv.setDividerHeight(dp(10));
        lv.setPadding(dp(2), dp(6), dp(2), dp(12));
        lv.setClipToPadding(false);
        lv.setSelector(new ColorDrawable(0));
        lv.setCacheColorHint(0);
        lv.setVerticalScrollBarEnabled(false);
    }

    private class CardAdapter extends ArrayAdapter<String> {
        CardAdapter(java.util.List<String> items) { super(MainActivity.this, 0, items); }
        @Override public View getView(int position, View convertView, ViewGroup parent) {
            return buildCardRow(position, getItem(position));
        }
    }

    private TextView pill(String text, final Runnable r) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11.5f);
        tv.setTextColor(UiTheme.pack().text);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setPadding(dp(12), 0, dp(12), 0);
        tv.setMinHeight(dp(38));
        tv.setBackgroundDrawable(UiKit.secondary(this));
        tv.setElevation(dp(3));
        tv.setOnTouchListener(new UiKit.DepthTouchListener(0.96f));
        tv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (r != null) r.run(); }
        });
        return tv;
    }

    private LinearLayout pillRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(3), 0, dp(3));
        return row;
    }

    private void markPill(TextView p, boolean on) {
        p.setTextColor(on ? UiTheme.pack().onAccent : UiTheme.pack().textDim);
        p.setBackgroundDrawable(on ? UiKit.primary(this) : UiKit.secondary(this));
        p.setElevation(dp(on ? 5 : 2));
    }

    private void addPill(LinearLayout row, TextView p) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.rightMargin = dp(3);
        row.addView(p, lp);
    }

    private TextView sectionLabel(String t) {
        TextView tv = new TextView(this);
        String s = t == null ? "" : t.replace("【", "").replace("】", "").trim();
        tv.setText(s.toUpperCase());
        tv.setTextSize(10.5f);
        tv.setTextColor(UiTheme.pack().accent);
        try { tv.setLetterSpacing(0.16f); } catch (Throwable ignored) { }
        tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        tv.setPadding(dp(2), dp(14), dp(2), dp(6));
        return tv;
    }

    private void showTrCover() {
        if (true) return;
        try {
            if (trCover == null) return;
            trCover.setVisibility(View.VISIBLE);
            final Runnable kill = new Runnable() {
                public void run() { hideTrCover(); }
            };
            trCoverKill = kill;
            ui.postDelayed(kill, 4200);
        } catch (Throwable ignored) { }
    }

    private void hideTrCover() {
        try {
            if (trCoverKill != null) { ui.removeCallbacks(trCoverKill); trCoverKill = null; }
            if (trCover == null) return;
            if (trCover.getVisibility() != View.VISIBLE) return;
            trCover.animate().alpha(0f).setDuration(180).withEndAction(new Runnable() {
                public void run() {
                    try { trCover.setVisibility(View.GONE); trCover.setAlpha(1f); } catch (Throwable ignored) { }
                }
            }).start();
        } catch (Throwable ignored) { }
    }

    private void translatePage(final boolean auto) {
        try {
            if (web == null) return;
            String cu = null;
            try { cu = web.getUrl(); } catch (Throwable ignored) { }
            if (cu != null && (cu.startsWith("file:") || cu.startsWith("about:")
                    || cu.startsWith("data:") || cu.startsWith("chrome-error:"))) return; /* 本地提示页不翻译 */
            if (auto) transStartedLoad = loadAt;
            String js = Js.readAsset(this, "trans.js");
            // 注：auto 补译不重置 MAP，只在首轮完成后追加
            // 页面加载完成后始终整页重扫一次：首轮往往跑在半成品 DOM 上
            String tail = ";(function(){try{window.__AB_TR_RESET();var n=window.__AB_TR_START?window.__AB_TR_START(700):0;if(n>0&&typeof Android!=='undefined'&&Android.trStart)Android.trStart(n);return String(n);}catch(e){return '0';}})()";
            web.evaluateJavascript(js + tail,
                new android.webkit.ValueCallback<String>() {
                    public void onReceiveValue(String v) {
                        String n = v == null ? "" : v.replace("\"", "").trim();
                        int cnt = 0;
                        try { cnt = Integer.parseInt(n); } catch (Throwable ignored) { }
                        if (cnt <= 0) {
                            hideTrCover();
                            if (!auto) Toast.makeText(MainActivity.this, "这个页面没有需要翻译的外文（或本来就是中文）", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        logMsg("网页翻译：已提交 " + cnt + " 段文字，正在译成中文…", false);
                        if (!auto) Toast.makeText(MainActivity.this, "正在翻译 " + cnt + " 段文字…", Toast.LENGTH_SHORT).show();
                    }
                });
        } catch (Throwable ignored) { }
    }

    private void pageRun(String js, String msg) {
        try {
            web.evaluateJavascript(js, null);
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) { }
    }

    private void copyFromPage(String js, final String what) {
        try {
            web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
                public void onReceiveValue(String val) {
                    String raw = val;
                    try {
                        if (raw != null && raw.length() > 1 && raw.charAt(0) == '"')
                            raw = new org.json.JSONTokener(raw).nextValue().toString();
                    } catch (Exception ignored) { }
                    try {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText(what, raw == null ? "" : raw));
                        Toast.makeText(MainActivity.this, what + " 已复制", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "复制失败", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        } catch (Exception ignored) { }
    }

    private void showPageCard(final JSONObject o) {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(DreamUi.raised(this, 26, true));
        card.setPadding(dp(12), dp(8), dp(12), dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView kicker = UiKit.text(this, "PAGE  /  INSPECTOR", 9.5f, UiTheme.pack().accent);
        try { kicker.setLetterSpacing(0.18f); } catch (Throwable ignored) { }
        kicker.setTypeface(kicker.getTypeface(), android.graphics.Typeface.BOLD);
        titles.addView(kicker, new LinearLayout.LayoutParams(-1, -2));
        TextView title = UiKit.text(this, "页面属性", 23f, UiTheme.pack().text);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setPadding(0, dp(2), 0, 0);
        titles.addView(title, new LinearLayout.LayoutParams(-1, -2));
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(DreamUi.close(this, new Runnable() { public void run() { dlg.dismiss(); } }),
                new LinearLayout.LayoutParams(dp(38), dp(38)));
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        quick.setPadding(dp(2), dp(2), dp(2), dp(6));
        TextView revert = DreamUi.button(this, "还原页面", 2, new Runnable() {
            public void run() {
                dlg.dismiss();
                try { web.reload(); } catch (Exception ignored) { }
                Toast.makeText(MainActivity.this, "已重新加载，改动已还原", Toast.LENGTH_SHORT).show();
            }
        });
        TextView copy = DreamUi.button(this, "复制报告", 1, new Runnable() {
            public void run() {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("页面属性", pageReport(o)));
                    Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) { }
            }
        });
        quick.addView(revert, new LinearLayout.LayoutParams(0, dp(40), 1f));
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        qlp.leftMargin = dp(8);
        quick.addView(copy, qlp);
        card.addView(quick, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setPadding(dp(2), dp(2), dp(2), dp(6));
        String[] labs = {"正文", "图片", "链接", "节点"};
        String[] vals = {String.valueOf(o.optInt("chars")), String.valueOf(o.optInt("img")),
                String.valueOf(o.optInt("link")), String.valueOf(o.optInt("el"))};
        int[] colors = {UiTheme.pack().accent, UiTheme.pack().success, UiTheme.pack().warn, UiTheme.pack().accent2};
        for (int i = 0; i < 4; i++) {
            LinearLayout tile = DreamUi.stat(this, labs[i], vals[i], colors[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = dp(6);
            stats.addView(tile, lp);
        }
        card.addView(stats, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout info = DreamUi.panel(this);
        info.setPadding(dp(13), dp(10), dp(13), dp(8));
        String pageTitle = o.optString("title", "（无标题）");
        String pageUrl = o.optString("url", "");
        info.addView(DreamUi.data(this, "标题", pageTitle), new LinearLayout.LayoutParams(-1, -2));
        info.addView(DreamUi.data(this, "网址", cutMid(pageUrl, 78)), new LinearLayout.LayoutParams(-1, -2));
        String status = "字符集 " + o.optString("cs", "?") + "　·　状态 " + o.optString("rd", "?") + "　·　"
                + (lastSpent > 0 ? "加载 " + lastSpent + " ms" : "加载完成");
        TextView st = UiKit.text(this, status, 10.5f, UiTheme.pack().textDim);
        st.setPadding(0, dp(4), 0, 0);
        info.addView(st, new LinearLayout.LayoutParams(-1, -2));
        card.addView(info, new LinearLayout.LayoutParams(-1, -2));

        final EditText search = darkInput("搜索元素", "文字 / 标签 / id", "");
        card.addView(search, new LinearLayout.LayoutParams(-1, dp(50)));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(2), dp(4), dp(2), dp(4));

        body.addView(DreamUi.group(this, "页面操作"), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout r0 = pillRow();
        addPill(r0, pill("点页取元素", new Runnable() {
            public void run() { pageRun(JS_PICK, "已开启点选，回页面点你要的元素"); }
        }));
        addPill(r0, pill("隐藏浮层", new Runnable() {
            public void run() {
                pageRun("(function(){var n=0,a=document.getElementsByTagName('*');"
                        + "for(var i=0;i<a.length;i++){var e=a[i];try{var cs=getComputedStyle(e);"
                        + "var z=parseInt(cs.zIndex||'0');"
                        + "if((cs.position==='fixed'||cs.position==='sticky')||(cs.position==='absolute'&&z>=1000&&e.offsetWidth>=innerWidth*0.6)){"
                        + "e.style.display='none';n++;}}catch(x){}}return n;})()", "已隐藏遮挡层");
            }
        }));
        addPill(r0, pill("显示全部", new Runnable() {
            public void run() {
                pageRun("(function(){var n=0,a=document.getElementsByTagName('*');"
                        + "for(var i=0;i<a.length;i++){var e=a[i];"
                        + "if(e.style&&e.style.display==='none'){e.style.display='';n++;}}return n;})()", "已恢复被隐藏的元素");
            }
        }));
        body.addView(r0, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout r1 = pillRow();
        addPill(r1, pill("标出链接", new Runnable() {
            public void run() {
                pageRun("(function(){var a=document.links;for(var i=0;i<a.length;i++){a[i].style.outline='2px solid #ff3b30';}return a.length;})()", "已标出全部链接");
            }
        }));
        addPill(r1, pill("标出图片", new Runnable() {
            public void run() {
                pageRun("(function(){var a=document.images;for(var i=0;i<a.length;i++){a[i].style.outline='2px solid #34c759';}return a.length;})()", "已标出全部图片");
            }
        }));
        addPill(r1, pill("字号 +", new Runnable() {
            public void run() {
                pageRun("(function(){var z=parseFloat(document.body.getAttribute('data-abz')||'1');z=Math.min(z+0.1,2.5);"
                        + "document.body.setAttribute('data-abz',z);document.body.style.zoom=z;return z;})()", "字号已放大");
            }
        }));
        body.addView(r1, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout r2 = pillRow();
        addPill(r2, pill("字号 -", new Runnable() {
            public void run() {
                pageRun("(function(){var z=parseFloat(document.body.getAttribute('data-abz')||'1');z=Math.max(z-0.1,0.5);"
                        + "document.body.setAttribute('data-abz',z);document.body.style.zoom=z;return z;})()", "字号已缩小");
            }
        }));
        addPill(r2, pill("提取正文", new Runnable() {
            public void run() {
                copyFromPage("(function(){var b=document.body||{};return String(b.innerText||'').trim();})()", "正文");
            }
        }));
        addPill(r2, pill("提取链接", new Runnable() {
            public void run() {
                copyFromPage("(function(){var a=document.links,o=[];for(var i=0;i<a.length;i++){o.push(String(a[i].innerText||'').trim().substring(0,30)+' | '+a[i].href);}"
                        + "return o.join('\\n');})()", "全部链接");
            }
        }));
        body.addView(r2, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout r3 = pillRow();
        addPill(r3, pill("提取图片", new Runnable() {
            public void run() {
                copyFromPage("(function(){var a=document.images,o=[];for(var i=0;i<a.length;i++){o.push(a[i].src);}return o.join('\\n');})()", "全部图片地址");
            }
        }));
        addPill(r3, pill("只要文字", new Runnable() {
            public void run() {
                pageRun("(function(){var t=(document.body.innerText||'');"
                        + "document.body.innerHTML='<pre style=\"white-space:pre-wrap;font:16px sans-serif;padding:12px\">'"
                        + "+t.replace(/&/g,'&amp;').replace(/</g,'&lt;')+'</pre>';})()", "已切换为纯文字视图");
            }
        }));
        addPill(r3, pill("清描边", new Runnable() {
            public void run() {
                pageRun("(function(){var a=document.getElementsByTagName('*');for(var i=0;i<a.length;i++){a[i].style.outline='';}"
                        + "for(var i=0;i<document.links.length;i++){document.links[i].style.outline='';}"
                        + "for(var i=0;i<document.images.length;i++){document.images[i].style.outline='';}})()", "描边已清除");
            }
        }));
        body.addView(r3, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout r4 = pillRow();
        addPill(r4, pill("滚动置顶", new Runnable() {
            public void run() { pageRun("window.scrollTo(0,0)", "已回到页首"); }
        }));
        addPill(r4, pill("撤销一步", new Runnable() {
            public void run() {
                try {
                    web.evaluateJavascript(JS_UNDO, new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String v) {
                            String raw = v == null ? "" : v.replace("\"", "");
                            Toast.makeText(MainActivity.this,
                                    raw.equals("0") ? "没有可撤销的改动" : ("已撤销，还剩 " + raw + " 步"),
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                } catch (Exception ignored) { }
            }
        }));
        addPill(r4, pill("刷新本页", new Runnable() {
            public void run() {
                web.getSettings().setCacheMode(WebSettings.LOAD_DEFAULT);
                web.reload();
                Toast.makeText(MainActivity.this, "已按最新内容重新加载", Toast.LENGTH_SHORT).show();
            }
        }));
        body.addView(r4, new LinearLayout.LayoutParams(-1, -2));

        JSONArray items = o.optJSONArray("items");
        int n = items == null ? 0 : items.length();

        body.addView(DreamUi.group(this, "元素筛选"), new LinearLayout.LayoutParams(-1, -2));
        final LinearLayout krow = pillRow();
        final String[] kNames = { "全部", "标题", "图片", "链接", "控件" };
        final int[] kCur = { 0 };
        final Runnable[] apply = new Runnable[1];
        final TextView[] kBtns = new TextView[kNames.length];
        for (int i = 0; i < kNames.length; i++) {
            final int k = i;
            kBtns[i] = pill(kNames[i], new Runnable() {
                public void run() { kCur[0] = k; for (int j = 0; j < kBtns.length; j++) markPill(kBtns[j], j == k); if (apply[0] != null) apply[0].run(); }
            });
            addPill(krow, kBtns[i]);
        }
        body.addView(krow, new LinearLayout.LayoutParams(-1, -2));

        final TextView sh = UiKit.text(this, "共 " + n + " 个元素，点一行查看 / 修改", 10.5f, UiTheme.pack().textDim);
        sh.setPadding(dp(4), dp(8), dp(4), dp(4));
        body.addView(sh, new LinearLayout.LayoutParams(-1, -2));

        final LinearLayout els = new LinearLayout(this);
        els.setOrientation(LinearLayout.VERTICAL);
        final java.util.ArrayList<View> rows = new java.util.ArrayList<View>();
        final java.util.ArrayList<String> keys = new java.util.ArrayList<String>();
        final java.util.ArrayList<String> rkinds = new java.util.ArrayList<String>();
        for (int i = 0; i < n; i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null) continue;
            final int ix = it.optInt("i", -1);
            final String kind = it.optString("k", "n");
            final String label = it.optString("l", "?");
            final String text = it.optString("t", "");
            String mark = kind.equals("h") ? "H" : kind.equals("i") ? "图" : kind.equals("a") ? "链"
                    : kind.equals("f") ? "表" : "控";

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.setBackgroundDrawable(DreamUi.raised(this, 14, false));
            row.setElevation(dp(2));
            TextView badge = UiKit.text(this, mark, 10f, UiTheme.pack().accent);
            badge.setGravity(Gravity.CENTER);
            badge.setTypeface(badge.getTypeface(), android.graphics.Typeface.BOLD);
            badge.setBackgroundDrawable(UiKit.chip(this, true));
            row.addView(badge, new LinearLayout.LayoutParams(dp(34), dp(34)));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView tv = UiKit.text(this, label, 12f, UiTheme.pack().text);
            tv.setSingleLine(true);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(tv, new LinearLayout.LayoutParams(-1, -2));
            if (text.length() > 0) {
                TextView sv = UiKit.text(this, text, 10f, UiTheme.pack().textDim);
                sv.setSingleLine(true);
                sv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                sv.setPadding(0, dp(2), 0, 0);
                col.addView(sv, new LinearLayout.LayoutParams(-1, -2));
            }
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
            clp.leftMargin = dp(10);
            row.addView(col, clp);
            TextView ar = UiKit.text(this, "›", 18f, UiTheme.pack().accent);
            ar.setGravity(Gravity.CENTER);
            row.addView(ar, new LinearLayout.LayoutParams(dp(20), -2));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showElOps(ix, kind, label, text); }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = dp(8);
            els.addView(row, rlp);
            rows.add(row);
            keys.add((mark + label + " " + text + " " + kind).toLowerCase());
            rkinds.add(kind);
        }
        body.addView(els, new LinearLayout.LayoutParams(-1, -2));

        final TextView empty = UiKit.text(this, "没有匹配的元素", 12f, UiTheme.pack().textDim);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(2), dp(18), dp(2), dp(18));
        empty.setVisibility(View.GONE);
        body.addView(empty, new LinearLayout.LayoutParams(-1, -2));

        apply[0] = new Runnable() {
            public void run() {
                String q = search.getText() == null ? "" : search.getText().toString().trim().toLowerCase();
                String want = kCur[0] == 0 ? "" : kCur[0] == 1 ? "h" : kCur[0] == 2 ? "i" : kCur[0] == 3 ? "a" : "n";
                int shown = 0;
                for (int i = 0; i < rows.size(); i++) {
                    boolean hit = (want.length() == 0 || rkinds.get(i).equals(want))
                            && (q.length() == 0 || keys.get(i).contains(q));
                    rows.get(i).setVisibility(hit ? View.VISIBLE : View.GONE);
                    if (hit) shown++;
                }
                empty.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
                sh.setText("共 " + rows.size() + " 个元素，当前显示 " + shown + " 个（" + kNames[kCur[0]] + "）");
            }
        };
        markPill(kBtns[0], true);

        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { if (apply[0] != null) apply[0].run(); }
            public void afterTextChanged(android.text.Editable s) { }
        });

        ScrollView sv = new ScrollView(this);
        sv.setFadingEdgeLength(0);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(body, new LinearLayout.LayoutParams(-1, -2));
        int svH = Math.max(dp(330), Math.min(dp(520), (int) (getResources().getDisplayMetrics().heightPixels * 0.62f)));
        card.addView(sv, new LinearLayout.LayoutParams(-1, svH));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, dp(8), 0, 0);
        TextView close = DreamUi.button(this, "关闭", 0, new Runnable() { public void run() { dlg.dismiss(); } });
        footer.addView(close, new LinearLayout.LayoutParams(-1, dp(44)));
        card.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        int w = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
        dlg.setContentView(card, new LinearLayout.LayoutParams(w, -2));
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface dd) { if (pageCardDlg == dlg) pageCardDlg = null; }
        });
        pageCardDlg = dlg;
        dlg.show();
        Window dw = dlg.getWindow();
        if (dw != null) {
            dw.setBackgroundDrawable(new ColorDrawable(0));
            dw.setLayout(w, WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    private String pageSummary(JSONObject o) {
        StringBuilder sb = new StringBuilder();
        if (o.has("err")) return "采集失败：" + o.optString("err");
        sb.append("标题：").append(o.optString("title", "（无）")).append("\n");
        String url = o.optString("url", "");
        sb.append("网址：").append(url.length() > 60 ? url.substring(0, 60) + "…" : url).append("\n");
        sb.append("字符集：").append(o.optString("cs", "?")).append("　状态：").append(o.optString("rd", "?"));
        if (lastSpent > 0) {
            sb.append("\n加载耗时：").append(lastSpent).append(" ms")
              .append(lastSpent <= 1000 ? "（秒开）" : "（可点下方刷新本页再试）");
        }
        sb.append("\n【内容】\n正文文字：").append(o.optInt("chars")).append(" 字");
        sb.append("　图片：").append(o.optInt("img")).append(" 张\n");
        sb.append("链接：").append(o.optInt("link")).append(" 个");
        sb.append("　脚本：").append(o.optInt("sc")).append(" 个");
        sb.append("　表单：").append(o.optInt("fm")).append(" 个\n");
        sb.append("节点总数：").append(o.optInt("el")).append(" 个");
        return sb.toString();
    }

    private String pageReport(JSONObject o) {
        StringBuilder sb = new StringBuilder(pageSummary(o));
        JSONArray items = o.optJSONArray("items");
        int n = items == null ? 0 : items.length();
        sb.append("\n\n【元素清单】\n");
        for (int i = 0; i < n; i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null) continue;
            sb.append("  ").append(it.optString("l", "?"));
            String t = it.optString("t", "");
            if (t.length() > 0) sb.append(" · ").append(t);
            sb.append("\n");
        }
        sb.append("\n\n【内核】\nUA：").append(web.getSettings().getUserAgentString());
        return sb.toString();
    }

    /** 元素检查：取计算样式与位置，异步回填到小卡片 */
    private void elInspect(final int ix, final String label) {
        try {
            web.evaluateJavascript("(function(){var e=" + elRef(ix) + ";if(!e)return '{}';"
                    + "var cs=getComputedStyle(e),r=e.getBoundingClientRect();var p=[],t=e;"
                    + "while(t&&t.tagName&&p.length<6){p.push(t.tagName.toLowerCase()+(t.id?'#'+t.id:''));t=t.parentElement;}"
                    + "return JSON.stringify({sel:(window.__abSel?window.__abSel(e):''),path:p.reverse().join(' > '),x:Math.round(r.left),y:Math.round(r.top+(window.scrollY||0)),"
                    + "w:Math.round(r.width),h:Math.round(r.height),fs:cs.fontSize,color:cs.color,bg:cs.backgroundColor,"
                    + "disp:cs.display,vis:cs.visibility,z:cs.zIndex,pos:cs.position,"
                    + "txt:String(e.innerText||'').replace(/\\s+/g,' ').substring(0,80)});})()",
                    new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String val) {
                            String raw = val;
                            try {
                                if (raw != null && raw.length() > 1 && raw.charAt(0) == '"')
                                    raw = new org.json.JSONTokener(raw).nextValue().toString();
                            } catch (Exception ignored) { }
                            JSONObject q = new JSONObject();
                            try { q = new JSONObject(raw == null ? "{}" : raw); } catch (Exception ignored) { }
                            StringBuilder sb = new StringBuilder();
                            sb.append("元素：").append(label).append("\n");
                            sb.append("路径：").append(q.optString("path", "?")).append("\n");
                            String sel = q.optString("sel", "");
                            if (sel.length() > 0) sb.append("选择器：").append(sel).append("\n");
                            sb.append("位置：左 ").append(q.optInt("x")).append("　上 ").append(q.optInt("y"))
                                    .append("　宽 ").append(q.optInt("w")).append("　高 ").append(q.optInt("h")).append("\n");
                            sb.append("字体：").append(q.optString("fs", "?"));
                            sb.append("　颜色：").append(q.optString("color", "?")).append("\n");
                            sb.append("背景：").append(q.optString("bg", "?")).append("\n");
                            sb.append("定位：").append(q.optString("pos", "?")).append("　层级 z-index：").append(q.optString("z", "?")).append("\n");
                            sb.append("显示：").append(q.optString("disp", "?")).append("　可见性：").append(q.optString("vis", "?")).append("\n");
                            sb.append("文字：").append(q.optString("txt", "")).append("\n");
                            sb.append("\n【可做的事】改文字、改颜色、改字号、加粗、改链接/图片、克隆、删除、隐藏，"
                                    + "都在元素操作菜单里。");
                            showPropsCard("元素检查 · " + label, sb.toString());
                        }
                    });
        } catch (Exception ignored) { }
    }

    private void elCopyHtml(final int ix) {
        try {
            web.evaluateJavascript("(function(){var e=" + elRef(ix) + ";"
                    + "return e?String(e.outerHTML||''):'';})()", new android.webkit.ValueCallback<String>() {
                public void onReceiveValue(String val) {
                    String raw = val;
                    try {
                        if (raw != null && raw.length() > 1 && raw.charAt(0) == '"')
                            raw = new org.json.JSONTokener(raw).nextValue().toString();
                    } catch (Exception ignored) { }
                    try {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("元素HTML", raw == null ? "" : raw));
                        Toast.makeText(MainActivity.this, "元素 HTML 已复制", Toast.LENGTH_SHORT).show();
                    } catch (Exception ignored) { }
                }
            });
        } catch (Exception ignored) { }
    }

    private void elCopySel(final int ix) {
        try {
            web.evaluateJavascript("(function(){var e=" + elRef(ix) + ";"
                    + "return e&&window.__abSel?window.__abSel(e):'';})()", new android.webkit.ValueCallback<String>() {
                public void onReceiveValue(String val) {
                    String raw = val;
                    try {
                        if (raw != null && raw.length() > 1 && raw.charAt(0) == '"')
                            raw = new org.json.JSONTokener(raw).nextValue().toString();
                    } catch (Exception ignored) { }
                    if (raw == null || raw.length() == 0) {
                        Toast.makeText(MainActivity.this, "该元素取不到选择器", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("选择器", raw));
                        Toast.makeText(MainActivity.this, "选择器已复制：" + raw, Toast.LENGTH_LONG).show();
                    } catch (Exception ignored) { }
                }
            });
        } catch (Exception ignored) { }
    }

    private void elStyle(int ix, String prop, String val) {
        elRun("e.style[" + JSONObject.quote(prop) + "]=" + JSONObject.quote(val == null ? "" : val) + ";", ix);
        Toast.makeText(this, "样式已修改", Toast.LENGTH_SHORT).show();
    }

    private void elClone(int ix) {
        elRun("if(e.parentNode)e.parentNode.insertBefore(e.cloneNode(true),e.nextSibling);", ix);
        Toast.makeText(this, "已克隆该元素，副本插在原元素后面", Toast.LENGTH_SHORT).show();
    }

    private void elToggleBold(int ix) {
        elRun("var w=getComputedStyle(e).fontWeight;e.style.fontWeight=(w==='700'||w==='bold')?'normal':'bold';", ix);
        Toast.makeText(this, "已切换加粗", Toast.LENGTH_SHORT).show();
    }

    /** 单个元素的操作菜单 */
    private void showElOps(final int ix, final String kind, final String label, final String cur) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF2F333A, 0, 3));

        TextView head = new TextView(this);
        head.setText(label + (cur.length() > 0 ? "\n" + cur : ""));
        head.setTextSize(12f);
        head.setTextColor(0xFFFFFFFF);
        head.setPadding(dp(14), dp(12), dp(14), dp(8));
        head.setLineSpacing(dp(2), 1f);
        head.setMaxLines(2);
        head.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        String[] ops = kind.equals("i")
                ? new String[]{ "定位高亮", "元素检查", "复制选择器", "改图片地址", "改颜色", "改字号", "加粗切换", "复制 HTML", "克隆元素", "隐藏", "删除元素", "取消" }
                : kind.equals("a")
                ? new String[]{ "定位高亮", "元素检查", "复制选择器", "改文字", "改链接地址", "改颜色", "改字号", "加粗切换", "复制 HTML", "克隆元素", "隐藏", "删除元素", "取消" }
                : new String[]{ "定位高亮", "元素检查", "复制选择器", "改文字", "改颜色", "改字号", "加粗切换", "复制 HTML", "克隆元素", "隐藏", "删除元素", "取消" };
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < ops.length; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(ops[i]);
            tv.setTextSize(13.5f);
            tv.setTextColor(ops[i].equals("删除元素") ? 0xFFFF8A8A : (ops[i].equals("取消") ? 0xFF9AA6B2 : 0xFFEDEDED));
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(10), dp(9), dp(10), dp(9));
            tv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                    String op = ops[idx];
                    if (op.equals("定位高亮")) elHighlight(ix);
                    else if (op.equals("元素检查")) elInspect(ix, label);
                    else if (op.equals("复制选择器")) elCopySel(ix);
                    else if (op.equals("隐藏")) elRun("e.style.display='none';", ix);
                    else if (op.equals("删除元素")) elRun("if(e.parentNode)e.parentNode.removeChild(e);", ix);
                    else if (op.equals("复制 HTML")) elCopyHtml(ix);
                    else if (op.equals("克隆元素")) elClone(ix);
                    else if (op.equals("加粗切换")) elToggleBold(ix);
                    else if (op.equals("改颜色")) {
                        askInput("改颜色", "颜色值，如 #ff0000", "", new OnText() {
                            public void run(String s) { elStyle(ix, "color", s); }
                        });
                    } else if (op.equals("改字号")) {
                        askInput("改字号", "字号，如 20px", "", new OnText() {
                            public void run(String s) { elStyle(ix, "fontSize", s); }
                        });
                    } else if (op.equals("改图片地址")) {
                        askInput("改图片地址", "新的图片 URL", "", new OnText() {
                            public void run(String s) { elSetAttr(ix, "src", s); }
                        });
                    } else if (op.equals("改链接地址")) {
                        askInput("改链接地址", "新的链接 URL", "", new OnText() {
                            public void run(String s) { elSetAttr(ix, "href", s); }
                        });
                    } else if (op.equals("改文字")) {
                        askInput("改文字", "新的文字内容", cur, new OnText() {
                            public void run(String s) { elSetText(ix, s); }
                        });
                    }
                }
            });
            list.addView(tv, new LinearLayout.LayoutParams(-1, -2));
            View ln = new View(this);
            ln.setBackgroundColor(0xFF383D45);
            list.addView(ln, new LinearLayout.LayoutParams(-1, 1));
        }
        ScrollView sv = new ScrollView(this);
        sv.setFadingEdgeLength(0);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(list, new LinearLayout.LayoutParams(-1, -2));
        card.addView(sv, new LinearLayout.LayoutParams(-1, dp(390)));

        d.setContentView(card, new LinearLayout.LayoutParams(dp(250), -2));
        d.show();
    }

    private interface OnText { void run(String s); }

    private void askInput(String title, String hint, String preset, final OnText cb) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF2F333A, 0, 3));
        card.setPadding(dp(14), dp(12), dp(14), dp(10));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(13.5f);
        t.setTextColor(0xFFFFFFFF);
        card.addView(t, new LinearLayout.LayoutParams(-1, -2));

        final EditText et = new EditText(this);
        et.setText(preset == null ? "" : preset);
        et.setHint(hint);
        et.setTextSize(13f);
        et.setTextColor(0xFFEDEDED);
        et.setHintTextColor(0xFF7C858F);
        et.setSingleLine(false);
        et.setMaxLines(3);
        et.setBackgroundDrawable(roundBox(0xFF23262B, 0xFF3F4550, 2));
        et.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        card.addView(et, lp);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.END);
        bar.setPadding(0, dp(8), 0, 0);
        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(13f);
        cancel.setTextColor(0xFF9AA6B2);
        cancel.setPadding(dp(10), dp(6), dp(10), dp(6));
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); }
        });
        bar.addView(cancel, new LinearLayout.LayoutParams(-2, -2));
        TextView ok = new TextView(this);
        ok.setText("确定");
        ok.setTextSize(13f);
        ok.setTextColor(0xFF7B92FF);
        ok.setPadding(dp(12), dp(6), dp(4), dp(6));
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String s = et.getText() == null ? "" : et.getText().toString();
                d.dismiss();
                cb.run(s);
            }
        });
        bar.addView(ok, new LinearLayout.LayoutParams(-2, -2));
        card.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        d.setContentView(card, new LinearLayout.LayoutParams(dp(300), -2));
        d.show();
    }

    /** ix<0 表示「点页取元素」刚选中的那一个 */
    private String elRef(int ix) {
        return ix < 0 ? "(window.__abPickEl||null)" : "(window.__abEls&&window.__abEls[" + ix + "])";
    }

    /** 改页面前先压一份快照，供「撤销上一步」还原（最近 20 步） */
    private void elRun(String body, int ix) {
        try {
            web.evaluateJavascript("(function(){var e=" + elRef(ix) + ";"
                    + "if(!e)return;window.__abUndo=window.__abUndo||[];"
                    + "var p=e.parentNode,nx=e.nextSibling,st=e.getAttribute('style'),hx=e.innerHTML;"
                    + "window.__abUndo.push(function(){try{if(p&&!e.parentNode)p.insertBefore(e,nx);"
                    + "if(st===null)e.removeAttribute('style');else e.setAttribute('style',st);e.innerHTML=hx;}catch(x){}});"
                    + "while(window.__abUndo.length>20)window.__abUndo.shift();"
                    + "try{" + body + "}catch(x){}})()", null);
        } catch (Exception ignored) { }
    }

    private void elHighlight(int ix) {
        try {
            web.evaluateJavascript("(function(){var e=" + elRef(ix) + ";if(!e)return;"
                    + "try{e.scrollIntoView({block:'center'});}catch(x){try{e.scrollIntoView();}catch(y){}}"
                    + "var o=e.style.outline,w=e.style.outlineOffset;"
                    + "e.style.outline='3px solid #ff3b30';e.style.outlineOffset='2px';"
                    + "setTimeout(function(){e.style.outline=o;e.style.outlineOffset=w;},2400);})()", null);
            Toast.makeText(this, "已定位并高亮，3 秒后自动取消", Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) { }
    }

    private void elSetText(int ix, String v) {
        elRun("e.innerText=" + JSONObject.quote(v == null ? "" : v) + ";", ix);
        Toast.makeText(this, "文字已修改，已写回网页", Toast.LENGTH_SHORT).show();
    }

    private void elSetAttr(int ix, String attr, String v) {
        elRun("e.setAttribute(" + JSONObject.quote(attr) + "," + JSONObject.quote(v == null ? "" : v) + ");", ix);
        Toast.makeText(this, "已修改", Toast.LENGTH_SHORT).show();
    }


    /** 顶部 ⋮ →「运行环境」：窗口 / 设备 / 内存 / 内核 / 页面，自适应宽高分组展示 */
    private void showEnvProps() {
        java.util.List<String[]> rows = new java.util.ArrayList<String[]>();

        String g = "窗口";
        rows.add(new String[] { g, "当前窗口", "第 " + (tabCur + 1) + " 个 / 共 " + winStore.urls.size() + " 个" });
        int listN = Math.min(winStore.urls.size(), 4);
        for (int i = 0; i < listN; i++) rows.add(new String[] { g, "窗口 " + (i + 1), shorten(winStore.urls.get(i), 42) });
        if (winStore.urls.size() > 4) rows.add(new String[] { g, "其它窗口", "另有 " + (winStore.urls.size() - 4) + " 个" });

        g = "设备";
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        rows.add(new String[] { g, "屏幕", dm.widthPixels + " × " + dm.heightPixels + " 像素" });
        rows.add(new String[] { g, "可视区", web.getWidth() + " × " + web.getHeight() + " 像素" });
        rows.add(new String[] { g, "密度", String.format(Locale.CHINA, "%.2f", dm.density) + "（" + dm.densityDpi + " dpi）" });
        rows.add(new String[] { g, "字体缩放", String.format(Locale.CHINA, "%.2f", getResources().getConfiguration().fontScale) });
        rows.add(new String[] { g, "语言", Locale.getDefault().toString() });
        String net = "未联网";
        try {
            android.net.ConnectivityManager cmg = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cmg == null ? null : cmg.getActiveNetworkInfo();
            if (ni != null && ni.isConnected()) net = ni.getType() == android.net.ConnectivityManager.TYPE_WIFI ? "WiFi" : ni.getTypeName();
        } catch (Exception ignored) { }
        rows.add(new String[] { g, "网络", net });

        g = "内存";
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) / 1048576L;
        long max = rt.maxMemory() / 1048576L;
        rows.add(new String[] { g, "已用", used + " MB / 上限 " + max + " MB" });
        rows.add(new String[] { g, "日志", logBuf.toString().split("\n").length + " 条" });

        g = "内核";
        try {
            android.content.pm.PackageInfo cur = android.webkit.WebView.getCurrentWebViewPackage();
            if (cur != null) rows.add(new String[] { g, "WebView", cur.versionName + "（" + cur.packageName + "）" });
        } catch (Throwable ignored) { }
        rows.add(new String[] { g, "浏览器标识", uaModeName() });
        rows.add(new String[] { g, "UA", shorten(web.getSettings().getUserAgentString(), 44) });
        WebSettings st = web.getSettings();
        rows.add(new String[] { g, "功能", "JS " + (st.getJavaScriptEnabled() ? "开" : "关")
                + " · DOM " + (st.getDomStorageEnabled() ? "开" : "关")
                + " · 多窗口 " + (st.supportMultipleWindows() ? "开" : "关") });
        rows.add(new String[] { g, "文本缩放", st.getTextZoom() + "%" });
        String cmode = "默认";
        try {
            int mc = st.getCacheMode();
            cmode = mc == WebSettings.LOAD_CACHE_ELSE_NETWORK ? "优先缓存"
                    : mc == WebSettings.LOAD_NO_CACHE ? "不走缓存" : "默认";
        } catch (Throwable ignored) { }
        rows.add(new String[] { g, "缓存模式", cmode + (fastCache ? "（秒开开）" : "") });

        g = "页面";
        rows.add(new String[] { g, "加载进度", progress.getProgress() + "%" });
        rows.add(new String[] { g, "导航", "可后退 " + (web.canGoBack() ? "是" : "否") + " · 可前进 " + (web.canGoForward() ? "是" : "否") });
        String urlNow = curUrl != null && curUrl.length() > 0 ? curUrl : (web.getUrl() == null ? "" : web.getUrl());
        try {
            String ck = android.webkit.CookieManager.getInstance().getCookie(urlNow);
            rows.add(new String[] { g, "Cookie", ck == null ? "无" : (ck.split(";").length + " 条 · " + ck.length() + " 字符") });
        } catch (Exception ignored) { }
        rows.add(new String[] { g, "地址", shorten(urlNow, 42) });

        showEnvCard(rows);
    }

    private String shorten(String t, int n) {
        if (t == null) return "";
        if (t.length() <= n) return t;
        int head = Math.max(8, n - 12);
        return t.substring(0, head) + "…" + t.substring(t.length() - 10);
    }

    /* 运行环境卡片：宽度按屏幕自适应（手机不贴边、平板不撑满），高度封顶 62% 屏，超了内部滚动 */
    private void showEnvCard(final java.util.List<String[]> rows) {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int cw = Math.min(dm.widthPixels - dp(20), dp(430));
        int maxH = (int) (dm.heightPixels * 0.62f);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF191E24, 0xFF323A45, 14));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(10), dp(8), dp(6));
        TextView title = new TextView(this);
        title.setText("运行环境");
        title.setTextSize(15);
        title.setTextColor(0xFFFFFFFF);
        try { title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD); } catch (Throwable ignored) { }
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView refresh = new TextView(this);
        refresh.setText("刷新");
        refresh.setTextSize(12.5f);
        refresh.setTextColor(0xFF9FB4FF);
        refresh.setPadding(dp(8), dp(4), dp(8), dp(4));
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { try { dlg.dismiss(); } catch (Throwable ignored) { } showEnvProps(); }
        });
        head.addView(refresh, new LinearLayout.LayoutParams(-2, -2));
        TextView copyAll = new TextView(this);
        copyAll.setText("复制");
        copyAll.setTextSize(12.5f);
        copyAll.setTextColor(0xFF7B92FF);
        copyAll.setPadding(dp(8), dp(4), dp(10), dp(4));
        copyAll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    StringBuilder sb2 = new StringBuilder();
                    for (String[] r : rows) sb2.append("【").append(r[0]).append("】").append(r[1]).append("：").append(r[2]).append("\n");
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("运行环境", sb2.toString()));
                    Toast.makeText(MainActivity.this, "运行环境已复制", Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) { }
            }
        });
        head.addView(copyAll, new LinearLayout.LayoutParams(-2, -2));
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        ScrollView sv = new ScrollView(this);
        sv.setFadingEdgeLength(0);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, 0, 0, dp(6));

        String lastG = null;
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            if (lastG == null || !lastG.equals(r[0])) {
                lastG = r[0];
                body.addView(groupRow(r[0]), new LinearLayout.LayoutParams(-1, -2));
            }
            body.addView(envRow(r[1], r[2]), new LinearLayout.LayoutParams(-1, -2));
        }
        sv.addView(body, new LinearLayout.LayoutParams(-1, -2));
        card.addView(sv, new LinearLayout.LayoutParams(-1, Math.min(maxH, dp(380))));

        View div = new View(this);
        div.setBackgroundColor(0xFF2C333D);
        card.addView(div, new LinearLayout.LayoutParams(-1, 1));
        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextSize(14);
        close.setTextColor(0xFFDDE4EE);
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, dp(10), 0, dp(10));
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { try { dlg.dismiss(); } catch (Throwable ignored) { } }
        });
        card.addView(close, new LinearLayout.LayoutParams(-1, -2));

        dlg.setContentView(card, new LinearLayout.LayoutParams(cw, -2));
        dlg.show();
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams wl = w.getAttributes();
            wl.gravity = Gravity.TOP | Gravity.RIGHT;
            wl.x = dp(8);
            wl.y = dp(50);
            w.setAttributes(wl);
        }
    }

    /* 键值行：左边标签固定宽，右边值靠右单行省略，点一行直接复制这一项 */
    private View envRow(String label, final String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(9), dp(12), dp(9));
        android.graphics.drawable.RippleDrawable rd = null;
        try {
            rd = new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x1FFFFFFF), null, roundBox(0x00000000, 0, 0));
        } catch (Throwable ignored) { }
        if (rd != null) row.setBackgroundDrawable(rd);
        TextView k = new TextView(this);
        k.setText(label);
        k.setTextSize(11f);
        k.setTextColor(0xFF8792A1);
        k.setSingleLine(true);
        row.addView(k, new LinearLayout.LayoutParams(dp(78), -2));
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(11.5f);
        v.setTextColor(0xFFDDE4EE);
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setGravity(Gravity.RIGHT);
        row.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v0) {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText(label, value));
                    Toast.makeText(MainActivity.this, "已复制：" + label, Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) { }
            }
        });
        return row;
    }


    private void showPropsCard(final String headText, final String text) {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF191E24, 0xFF323A45, 14));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(10), dp(8), dp(4));
        TextView title = new TextView(this);
        title.setText(headText);
        title.setTextSize(15);
        title.setTextColor(0xFFFFFFFF);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView copy = new TextView(this);
        copy.setText("复制");
        copy.setTextSize(12.5f);
        copy.setTextColor(0xFF7B92FF);
        copy.setPadding(dp(10), dp(4), dp(10), dp(4));
        copy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText(headText, text));
                    Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) { }
            }
        });
        head.addView(copy, new LinearLayout.LayoutParams(-2, -2));
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        final TextView body = new TextView(this);
        body.setText(text);
        body.setTextSize(11.5f);
        body.setTextColor(0xFFCBD2DC);
        body.setLineSpacing(dp(2), 1f);
        body.setPadding(dp(14), dp(6), dp(14), dp(10));
        body.setTextIsSelectable(true);

        ScrollView sv = new ScrollView(this);
        sv.setFadingEdgeLength(0);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(body, new LinearLayout.LayoutParams(-1, -2));
        card.addView(sv, new LinearLayout.LayoutParams(-1, dp(96)));

        View div = new View(this);
        div.setBackgroundColor(0xFF3A4048);
        card.addView(div, new LinearLayout.LayoutParams(-1, 1));
        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextSize(14);
        close.setTextColor(0xFFEDEDED);
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        card.addView(close, new LinearLayout.LayoutParams(-1, dp(44)));

        dlg.setContentView(card, new LinearLayout.LayoutParams(dp(320), -2));
        dlg.show();
    }

    /** 顶部 ⋮ →「日志记录」：完整的加载/执行历史，可复制、可清空 */
    /* ---------- 日志记录：逐条查看 / 复制 / 编辑 / 删除 ---------- */

    private java.util.List<String> logLines() {
        java.util.ArrayList<String> ls = new java.util.ArrayList<String>();
        String t = logBuf.toString();
        if (t.length() == 0) return ls;
        if (t.endsWith("\n")) t = t.substring(0, t.length() - 1);
        for (String s : t.split("\n")) ls.add(s);
        return ls;
    }

    private void writeLogLines(java.util.List<String> ls) {
        logBuf.setLength(0);
        for (int i = 0; i < ls.size(); i++) logBuf.append(ls.get(i)).append('\n');
    }

    private void copyToClip(String text) {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("日志", text));
            Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "复制失败", Toast.LENGTH_SHORT).show();
        }
    }

    private String clipText() {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                    && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence c = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                return c == null ? "" : c.toString();
            }
        } catch (Exception ignored) { }
        return "";
    }

    /** 单条日志的编辑窗口：可改字、可粘贴、可还原 */
    private void showLogEdit(final int ix, final String oldLine, final Runnable after) {
        final EditText et = darkInput("日志内容", "可以改文字，也可以长按粘贴", oldLine);
        et.setSingleLine(false);
        et.setMinLines(4);
        et.setMaxLines(10);
        et.setGravity(Gravity.TOP | Gravity.START);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        TextView tip = UiKit.text(this, "这一条只影响本机日志记录，不会改动脚本或网页。", 10.5f, UiTheme.pack().textDim);
        tip.setPadding(dp(2), 0, dp(2), dp(6));
        wrap.addView(tip, new LinearLayout.LayoutParams(-1, -2));
        wrap.addView(et, new LinearLayout.LayoutParams(-1, dp(220)));
        final Runnable[] acts = new Runnable[2];
        acts[1] = new Runnable() {
            public void run() {
                String nv = et.getText().toString();
                java.util.List<String> ls = logLines();
                if (ix >= 0 && ix < ls.size()) ls.set(ix, nv.trim());
                writeLogLines(ls);
                if (logView != null && logView.getVisibility() == View.VISIBLE) logView.setText("");
                if (after != null) after.run();
                Toast.makeText(MainActivity.this, "已保存这一条", Toast.LENGTH_SHORT).show();
            }
        };
        darkDialog("编辑日志", wrap, new String[]{"取消", "保存"}, acts);
    }

    /** 单条日志的操作菜单 */
    private void showLogOps(final int ix, final String line, final Runnable after) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView sub = UiKit.text(this, cut(line, 110), 11.5f, UiTheme.pack().textDim);
        sub.setLineSpacing(dp(2), 1f);
        sub.setPadding(dp(2), 0, dp(2), dp(8));
        box.addView(sub, new LinearLayout.LayoutParams(-1, -2));

        String[] items = {"复制这一条", "编辑这一条", "删除这一条", "再复制一份到末尾"};
        for (int i = 0; i < items.length; i++) {
            final int k = i;
            TextView it = DreamUi.button(this, items[i], k == 2 ? 3 : 1, new Runnable() {
                public void run() {
                    if (k == 0) {
                        copyToClip(line);
                    } else if (k == 1) {
                        showLogEdit(ix, line, after);
                    } else if (k == 2) {
                        java.util.List<String> ls = logLines();
                        if (ix >= 0 && ix < ls.size()) ls.remove(ix);
                        writeLogLines(ls);
                        if (after != null) after.run();
                        Toast.makeText(MainActivity.this, "已删除这一条", Toast.LENGTH_SHORT).show();
                    } else {
                        java.util.List<String> ls = logLines();
                        String ts = new SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(new Date());
                        ls.add("[" + ts + "] " + line);
                        writeLogLines(ls);
                        if (after != null) after.run();
                        Toast.makeText(MainActivity.this, "已追加一份", Toast.LENGTH_SHORT).show();
                    }
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(44));
            lp.bottomMargin = dp(8);
            box.addView(it, lp);
        }
        showDark("这一条日志", box, "关闭", new Runnable() { public void run() { } });
    }

    /** 把日志铺成一行一条（可点、可筛选） */
    private void fillLogRows(final LinearLayout box, final ScrollView sv, final String filter,
                             final Dialog owner, final Runnable refresh) {
        final int[] keep = new int[2];
        try {
            int ch = sv.getChildCount() > 0 ? sv.getChildAt(0).getHeight() : 0;
            int vh = sv.getHeight();
            keep[0] = sv.getScrollY();
            keep[1] = (vh > 0 && keep[0] + vh >= ch - dp(48)) ? 1 : 0;
        } catch (Throwable ignored) { }
        box.removeAllViews();
        java.util.List<String> ls = logLines();
        String kw = filter == null ? "" : filter.trim().toLowerCase(Locale.CHINA);
        int shown = 0;
        int errors = 0;
        for (int i = 0; i < ls.size(); i++) {
            final int ix = i;
            final String line = ls.get(i);
            boolean bad = line.contains("失败") || line.contains("错误") || line.contains("异常") || line.contains("崩溃");
            if (bad) errors++;
            if (kw.length() > 0 && !line.toLowerCase(Locale.CHINA).contains(kw)) continue;
            shown++;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(9), dp(10), dp(9));
            row.setBackgroundDrawable(DreamUi.raised(this, 15, bad));
            row.setElevation(dp(2));

            String time = "";
            String msg = line;
            if (line.startsWith("[") && line.indexOf(']') > 0) {
                time = line.substring(1, line.indexOf(']'));
                msg = line.substring(line.indexOf(']') + 1).trim();
            }
            TextView t = UiKit.text(this, time.length() == 0 ? "LOG" : time, 10f,
                    bad ? UiTheme.pack().danger : UiTheme.pack().accent);
            t.setGravity(Gravity.CENTER);
            t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
            t.setBackgroundDrawable(UiKit.chip(this, bad));
            t.setPadding(dp(4), dp(2), dp(4), dp(2));
            row.addView(t, new LinearLayout.LayoutParams(dp(62), dp(34)));

            TextView body = UiKit.text(this, msg, 11.5f,
                    bad ? UiTheme.pack().danger : UiTheme.pack().text);
            body.setLineSpacing(dp(2), 1f);
            body.setMaxLines(6);
            body.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, -2, 1f);
            blp.leftMargin = dp(10);
            row.addView(body, blp);

            TextView more = UiKit.text(this, "⋯", 16f, UiTheme.pack().textFaint);
            more.setGravity(Gravity.CENTER);
            row.addView(more, new LinearLayout.LayoutParams(dp(24), dp(34)));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showLogOps(ix, line, refresh); }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) { copyToClip(line); return true; }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = dp(8);
            box.addView(row, rlp);
        }
        if (shown == 0) {
            TextView empty = UiKit.text(this, kw.length() > 0 ? "没有匹配的日志" : "暂无日志", 12f, UiTheme.pack().textDim);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12), dp(28), dp(12), dp(28));
            box.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        }
        try {
            owner.getWindow().getDecorView();
            TextView total = (TextView) owner.getWindow().getDecorView().findViewWithTag("log_total_val");
            TextView err = (TextView) owner.getWindow().getDecorView().findViewWithTag("log_err_val");
            TextView hit = (TextView) owner.getWindow().getDecorView().findViewWithTag("log_hit_val");
            if (total != null) total.setText(String.valueOf(ls.size()));
            if (err != null) err.setText(String.valueOf(errors));
            if (hit != null) hit.setText(String.valueOf(shown));
            final int rows = shown;
            sv.post(new Runnable() {
                public void run() {
                    LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) sv.getLayoutParams();
                    p.height = dp(Math.min(460, Math.max(120, rows * 54 + 8)));
                    sv.setLayoutParams(p);
                }
            });
        } catch (Throwable ignored) { }
        final ScrollView fsv = sv;
        final int prevY = keep[0];
        final boolean atBottom = keep[1] == 1 || keep[0] == 0;
        try {
            sv.post(new Runnable() {
                public void run() {
                    if (atBottom) fsv.fullScroll(ScrollView.FOCUS_DOWN);
                    else fsv.scrollTo(0, prevY);
                }
            });
        } catch (Exception ignored) { }
    }

    /** 冷启动后内存日志是空的：从私有日志文件回读最近若干行，让「日志记录」跨重启也能看到历史 */
    private void preloadLogTail() {
        if (logBuf.length() > 0) return;
        try {
            java.io.File pf = new java.io.File(getFilesDir(), "ablog.txt");
            if (!pf.exists()) return;
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            java.io.FileInputStream in = new java.io.FileInputStream(pf);
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bos.write(b, 0, n);
            in.close();
            String txt = new String(bos.toByteArray(), "UTF-8");
            String[] all = txt.split("\n");
            int from = Math.max(0, all.length - 150);
            StringBuilder sb = new StringBuilder();
            for (int i = from; i < all.length; i++) {
                if (all[i].trim().length() == 0) continue;
                sb.append(all[i]).append('\n');
            }
            logBuf.setLength(0);
            logBuf.append(sb);
        } catch (Throwable ignored) { }
    }

    /** 递归算目录占用，用于「关于」里说清几十兆都花在哪 */
    private long sizeOf(java.io.File dir) {
        if (dir == null || !dir.exists()) return 0;
        if (dir.isFile()) return dir.length();
        java.io.File[] fs = dir.listFiles();
        if (fs == null) return 0;
        long sum = 0;
        for (java.io.File f : fs) sum += sizeOf(f);
        return sum;
    }

    private String mb(long bytes) {
        if (bytes >= 1024L * 1024L) return String.format(Locale.CHINA, "%.1f 兆", bytes / 1048576.0);
        return String.format(Locale.CHINA, "%d KB", Math.max(1, bytes / 1024));
    }

    private void showLogBook() {
        preloadLogTail();
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(DreamUi.raised(this, 26, true));
        card.setPadding(dp(12), dp(8), dp(12), dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView kicker = UiKit.text(this, "TRACE  /  LOG BOOK", 9.5f, UiTheme.pack().accent);
        try { kicker.setLetterSpacing(0.18f); } catch (Throwable ignored) { }
        kicker.setTypeface(kicker.getTypeface(), android.graphics.Typeface.BOLD);
        titles.addView(kicker, new LinearLayout.LayoutParams(-1, -2));
        TextView title = UiKit.text(this, "运行日志", 23f, UiTheme.pack().text);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setPadding(0, dp(2), 0, 0);
        titles.addView(title, new LinearLayout.LayoutParams(-1, -2));
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(DreamUi.close(this, new Runnable() { public void run() { dlg.dismiss(); } }),
                new LinearLayout.LayoutParams(dp(38), dp(38)));
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setPadding(dp(2), dp(4), dp(2), dp(6));
        String[] labs = {"总行数", "错误", "匹配"};
        String[] tags = {"log_total_val", "log_err_val", "log_hit_val"};
        int[] colors = {UiTheme.pack().accent, UiTheme.pack().danger, UiTheme.pack().success};
        for (int i = 0; i < 3; i++) {
            LinearLayout tile = DreamUi.stat(this, labs[i], "0", colors[i]);
            ((TextView) tile.getChildAt(0)).setTag(tags[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = dp(8);
            stats.addView(tile, lp);
        }
        card.addView(stats, new LinearLayout.LayoutParams(-1, -2));

        final EditText filter = darkInput("筛选", "关键字 / 网址 / 时间", "");
        card.addView(filter, new LinearLayout.LayoutParams(-1, dp(50)));

        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final ScrollView sv = new ScrollView(this);
        sv.setFadingEdgeLength(0);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(box, new LinearLayout.LayoutParams(-1, -2));
        card.addView(sv, new LinearLayout.LayoutParams(-1, dp(380)));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, dp(8), 0, 0);
        TextView copyAll = DreamUi.button(this, "复制全部", 1, null);
        TextView clrAll = DreamUi.button(this, "清空", 3, null);
        TextView close = DreamUi.button(this, "关闭", 2, new Runnable() {
            public void run() { dlg.dismiss(); }
        });
        footer.addView(copyAll, new LinearLayout.LayoutParams(0, dp(44), 1f));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        lp2.leftMargin = dp(8);
        footer.addView(clrAll, lp2);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        lp3.leftMargin = dp(8);
        footer.addView(close, lp3);
        card.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        final Runnable[] ref = new Runnable[1];
        logBookRefresh = new Runnable() { public void run() { if (ref[0] != null) ref[0].run(); } };
        dlg.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            public void onDismiss(android.content.DialogInterface d) { logBookRefresh = null; }
        });
        ref[0] = new Runnable() {
            public void run() { fillLogRows(box, sv, filter.getText().toString(), dlg, ref[0]); }
        };

        filter.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { if (ref[0] != null) ref[0].run(); }
            public void afterTextChanged(android.text.Editable s) { }
        });
        copyAll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { copyToClip(logBuf.toString()); }
        });
        clrAll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                logBuf.setLength(0);
                if (logView != null) logView.setText("");
                ref[0].run();
                Toast.makeText(MainActivity.this, "日志已清空", Toast.LENGTH_SHORT).show();
            }
        });

        int w = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
        dlg.setContentView(card, new LinearLayout.LayoutParams(w, -2));
        ref[0].run();
        dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dlg.show();
        Window dw = dlg.getWindow();
        if (dw != null) {
            dw.setBackgroundDrawable(new ColorDrawable(0));
            dw.setLayout(w, WindowManager.LayoutParams.WRAP_CONTENT);
        }
        filter.clearFocus();
    }

    private void doScreenshot() {
        try {
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(
                    web.getWidth(), web.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(bm);
            web.draw(cv);
            String dir = android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_PICTURES).getAbsolutePath();
            java.io.File f = new java.io.File(dir, "ab_" + System.currentTimeMillis() + ".png");
            java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
            bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fo);
            fo.close();
            Toast.makeText(this, "已截图：" + f.getName(), Toast.LENGTH_LONG).show();
            logMsg("已截图 " + f.getAbsolutePath());
        } catch (Exception e) {
            Toast.makeText(this, "截图失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /* ---------------- 油猴脚本（用户脚本） ---------------- */

    private String wrapUserScript(String code, String key, String name) {
        return wrapUserScript(code, key, name, "");
    }

    private String wrapUserScript(String code, String key, String name, String deps) {
        StringBuilder sb = new StringBuilder();
        sb.append("(function(){try{");
        sb.append("var K=").append(JSONObject.quote(key)).append(";");
        sb.append("var NM=").append(JSONObject.quote(name == null ? "" : name)).append(";");
        sb.append("window.__AB_US_RUN=window.__AB_US_RUN||[];");
        sb.append("if(window.__AB_US_RUN.indexOf(K)>=0)return;window.__AB_US_RUN.push(K);");
        sb.append("window.__AB_GM_CB=window.__AB_GM_CB||{};");
        sb.append("window.__AB_GM_XHR=window.__AB_GM_XHR||function(id,st,txt){var c=window.__AB_GM_CB[id];if(!c)return;delete window.__AB_GM_CB[id];"
                + "var r={readyState:4,status:st,statusText:(st>=200&&st<400?'OK':'ERR'),responseText:txt,response:txt,finalUrl:c.url||''};"
                + "try{if(c.onreadystatechange)c.onreadystatechange(r);}catch(e){}"
                + "try{if(c.onload)c.onload(r);}catch(e){}"
                + "try{if(st>=200&&st<400){if(c.resolve)c.resolve(r);}else{if(c.reject)c.reject(r);}}catch(e){}"
                + "if(!(st>=200&&st<400)){try{Android.log('[脚本请求失败] '+(c.url||'')+' -> '+st);}catch(e){}}"
                + "};");
        sb.append("window.GM_log=window.GM_log||function(){};");
        sb.append("window.GM_addStyle=window.GM_addStyle||function(c){var e=document.createElement('style');e.textContent=c;(document.head||document.documentElement).appendChild(e);return e;};");
        sb.append("window.GM_getValue=window.GM_getValue||function(k,d){try{var v=localStorage.getItem('GM_'+k);return v==null?d:JSON.parse(v);}catch(e){return d;}};");
        sb.append("window.GM_setValue=window.GM_setValue||function(k,v){try{localStorage.setItem('GM_'+k,JSON.stringify(v));}catch(e){}};");
        sb.append("window.GM_deleteValue=window.GM_deleteValue||function(k){try{localStorage.removeItem('GM_'+k);}catch(e){}};");
        sb.append("window.GM_listValues=window.GM_listValues||function(){var r=[];try{for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);if(k&&k.indexOf('GM_')===0)r.push(k.slice(3));}}catch(e){}return r;};");
        sb.append("window.GM_addElement=window.GM_addElement||function(tag,attr,parent){var e=document.createElement(tag||'div');if(attr)for(var k in attr){try{if(k==='textContent')e.textContent=attr[k];else if(k==='innerHTML')e.innerHTML=attr[k];else if(k==='className')e.className=attr[k];else e.setAttribute(k,attr[k]);}catch(x){}}(parent||document.body||document.documentElement).appendChild(e);return e;};");
        sb.append("window.GM_info=window.GM_info||{scriptHandler:'AutoBrowserPro',version:'3.9.60',script:{name:'',namespace:'',version:'',description:''},GM_info:true};");
        sb.append("window.GM_registerMenuCommand=window.GM_registerMenuCommand||function(){return 1;};");
        sb.append("window.GM_unregisterMenuCommand=window.GM_unregisterMenuCommand||function(){};");
        sb.append("window.GM_notification=window.GM_notification||function(){};");
        sb.append("window.GM_openInTab=window.GM_openInTab||function(u){try{window.open(u,'_blank');}catch(e){try{Android.openSys(u);}catch(x){}}};");
        sb.append("window.GM_download=window.GM_download||function(o){try{Android.openSys(o&&o.url?o.url:String(o));}catch(e){}};");
        sb.append("window.GM_xmlhttpRequest=window.GM_xmlhttpRequest||function(o){o=o||{};var id='g'+Math.random().toString(36).slice(2)+Date.now();"
                + "window.__AB_GM_CB[id]=o;var hd='{}';try{hd=JSON.stringify(o.headers||{});}catch(e){}"
                + "try{if(o.onloadstart)o.onloadstart({readyState:1,status:0});}catch(e){}"
                + "try{Android.gmXhr(id,String(o.method||'GET'),String(o.url||''),hd,o.data==null?'':String(o.data));}catch(e){try{if(o.onerror)o.onerror({readyState:4,status:0,error:String(e)});}catch(x){}}return id;};");
        sb.append("window.GM=window.GM||{};");
        sb.append("window.GM.xmlHttpRequest=window.GM.xmlHttpRequest||function(o){o=o||{};return new Promise(function(res,rej){var oo={};for(var k in o)oo[k]=o[k];oo.resolve=res;oo.reject=rej;window.GM_xmlhttpRequest(oo);});};");
        sb.append("window.GM.addStyle=window.GM.addStyle||window.GM_addStyle;");
        sb.append("window.GM.log=window.GM.log||window.GM_log;");
        sb.append("window.GM.getValue=window.GM.getValue||window.GM_getValue;");
        sb.append("window.GM.setValue=window.GM.setValue||window.GM_setValue;");
        sb.append("window.GM.deleteValue=window.GM.deleteValue||window.GM_deleteValue;");
        sb.append("window.GM.listValues=window.GM.listValues||window.GM_listValues;");
        sb.append("window.GM.addElement=window.GM.addElement||window.GM_addElement;");
        sb.append("window.GM.notification=window.GM.notification||window.GM_notification;");
        sb.append("window.GM.openInTab=window.GM.openInTab||window.GM_openInTab;");
        sb.append("window.GM.download=window.GM.download||window.GM_download;");
        sb.append("window.GM.info=window.GM.info||window.GM_info;");
        sb.append("window.MonkeyConfig=window.MonkeyConfig||function(o){try{this._o=o||{};}catch(e){this._o={};}"
                + "this.get=function(k,d){var dd=(arguments.length>1)?d:(this._o&&this._o[k]);try{var v=window.GM_getValue('mc_'+String(k),dd);return v;}catch(e){return dd;}};"
                + "this.set=function(k,v){try{window.GM_setValue('mc_'+String(k),v);}catch(e){}return true;};"
                + "this.delete=function(k){try{window.GM_deleteValue('mc_'+String(k));}catch(e){}return true;};"
                + "this.list=function(){return this._o||{};};};");
        sb.append("window.GM_config=window.GM_config||{};");
        sb.append("window.unsafeWindow=window;");
        sb.append("try{");
        if (deps != null && deps.length() > 0) {
            sb.append("try{\n").append(deps).append("\n}catch(e){try{Android.log('[依赖报错] '+NM+'：'+(e&&e.message?e.message:String(e)));}catch(x){}}\n");
        }
        sb.append(code);
        sb.append("\n}catch(e){try{Android.log('[脚本报错] '+NM+'：'+(e&&e.message?e.message:String(e)));}catch(x){}console.log('[AB-UserScript]',e&&e.message?e.message:e);}");
        sb.append("try{Android.log('[脚本已运行] '+NM);}catch(e){}");
        sb.append("try{setTimeout(function(){var f=function(){try{document.dispatchEvent(new Event('DOMContentLoaded'));}catch(e){}try{window.dispatchEvent(new Event('load'));}catch(e){}};f();setTimeout(f,600);},0);}catch(e){}");
        sb.append("}catch(e){}})();");
        return sb.toString();
    }

    /** 网页加载完成后按规则注入启用的用户脚本 */
    private void injectUserScripts(String u) {
        if (u == null || u.length() == 0) return;
        if (!(u.startsWith("http://") || u.startsWith("https://"))) return;
        JSONArray arr = UserScriptStore.list(this);
        int n = 0;
        StringBuilder hit = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (!o.optBoolean("on", true)) continue;
            String code = o.optString("code", "");
            if (code == null || code.trim().length() == 0) continue;
            if (!UserScriptStore.matches(o.optString("match", ""), u)) continue;
            String nm = o.optString("name", "");
            String key = nm + "#" + u;
            java.util.List<String> rq = UserScriptStore.requires(code);
            StringBuilder deps = new StringBuilder();
            final java.util.List<String> miss = new java.util.ArrayList<String>();
            for (String ru : rq) {
                String cached = UserScriptStore.getReq(this, ru);
                if (cached == null || cached.length() == 0) miss.add(ru);
                else deps.append(cached).append("\n;\n");
            }
            if (miss.size() > 0) {
                final String fnm = nm;
                new Thread(new Runnable() {
                    public void run() {
                        int ok = 0;
                        for (String ru : miss) {
                            if (UserScriptStore.fetchReq(MainActivity.this, ru)) ok++;
                        }
                        final int fok = ok;
                        ui.post(new Runnable() {
                            public void run() {
                                StringBuilder fb = new StringBuilder();
                                for (String ru : miss) {
                                    String host = ru.replace("https://", "").replace("http://", "");
                                    if (host.length() > 40) host = host.substring(0, 40) + "…";
                                    fb.append(fb.length() == 0 ? "" : "、").append(host);
                                }
                                logMsg("脚本「" + fnm + "」依赖 " + fok + "/" + miss.size() + " 已缓存（" + fb + "），重新打开该网站即生效");
                            }
                        });
                    }
                }).start();
                continue;
            }
            try {
                web.evaluateJavascript(wrapUserScript(code, key, nm, deps.toString()), null);
                n++;
                if (hit.length() < 40) hit.append(hit.length() == 0 ? "" : "、").append(o.optString("name", ""));
            } catch (Throwable ignored) { }
        }
        if (n > 0) logMsg("注入脚本 " + n + " 个（" + hit + "）", false);
    }

    private Dialog darkDialog(String title, View content, String[] btns, final Runnable[] acts) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(DreamUi.raised(this, 24, true));
        card.setPadding(dp(12), dp(8), dp(12), dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(4), dp(2), dp(2), dp(4));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView kicker = UiKit.text(this, "DREAM UI  ·  PANEL", 9.5f, UiTheme.pack().accent);
        try { kicker.setLetterSpacing(0.18f); } catch (Throwable ignored) { }
        kicker.setTypeface(kicker.getTypeface(), android.graphics.Typeface.BOLD);
        titles.addView(kicker, new LinearLayout.LayoutParams(-1, -2));
        TextView t = UiKit.text(this, title, 20f, UiTheme.pack().text);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setPadding(0, dp(2), 0, 0);
        titles.addView(t, new LinearLayout.LayoutParams(-1, -2));
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(DreamUi.close(this, new Runnable() { public void run() { d.dismiss(); } }),
                new LinearLayout.LayoutParams(dp(38), dp(38)));
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout contentBox = new LinearLayout(this);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        contentBox.setPadding(dp(4), dp(6), dp(4), dp(6));
        contentBox.addView(content, new LinearLayout.LayoutParams(-1, -2));
        card.addView(contentBox, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, dp(8), 0, 0);
        for (int i = 0; i < btns.length; i++) {
            final int idx = i;
            TextView b = DreamUi.button(this, btns[i], i == btns.length - 1 ? 0 : 2, new Runnable() {
                public void run() { d.dismiss(); if (acts != null && idx < acts.length && acts[idx] != null) acts[idx].run(); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
            if (i > 0) lp.leftMargin = dp(8);
            footer.addView(b, lp);
        }
        card.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        int sw = getResources().getDisplayMetrics().widthPixels;
        d.setContentView(card, new LinearLayout.LayoutParams((int) (sw * 0.92f), -2));
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.dimAmount = 0.48f;
            w.setAttributes(wlp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        Window w2 = d.getWindow();
        if (w2 != null) w2.setLayout((int) (sw * 0.92f), WindowManager.LayoutParams.WRAP_CONTENT);
        return d;
    }

    /* ---------------- 脚本库（内置精选 / 油猴官网 / 网址安装） ---------------- */

    private int marketMode = 0; // 0=内置精选 1=油猴官网
    private boolean marketSingle = false; // true=只看某个源；false=全源聚合

    private void showScriptMarket(final LinearLayout scriptBox) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setPadding(dp(10), dp(8), dp(10), dp(2));
        final EditText q = darkInput("搜索", "关键词，或粘贴 .user.js 网址", "");
        searchRow.addView(q, new LinearLayout.LayoutParams(0, dp(40), 1f));
        TextView go = new TextView(this);
        go.setText("搜索");
        go.setTextSize(12.5f);
        go.setTextColor(0xFFEAEAEA);
        go.setGravity(Gravity.CENTER);
        go.setBackgroundDrawable(roundBox(0xFF3A3A3A, 0xFF666666, 4));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(64), dp(40));
        glp.leftMargin = dp(6);
        searchRow.addView(go, glp);
        content.addView(searchRow);

        final String[] SRC = { "内置精选", "脚本猫", "GitHub", "OpenUserJS", "GF镜像", "网页链接", "油猴官网" };
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(dp(10), dp(4), dp(10), dp(2));
        final TextView[] chip = new TextView[SRC.length];
        for (int i = 0; i < SRC.length; i++) {
            chip[i] = marketChip(SRC[i]);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(80), dp(32));
            if (i > 0) clp.leftMargin = dp(6);
            chips.addView(chip[i], clp);

        }
        HorizontalScrollView chs = new HorizontalScrollView(this);
        chs.setHorizontalScrollBarEnabled(false);
        chs.addView(chips);
        content.addView(chs);

        final TextView st = new TextView(this);
        st.setTextSize(10.5f);
        st.setTextColor(0xFFB8B8B8);
        st.setPadding(dp(12), dp(6), dp(12), dp(2));
        st.setText("输入关键词点「搜索」= 5 个源一起找；点下面的源名只看那一个源。");
        content.addView(st);

        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(8), dp(2), dp(8), dp(4));
        ScrollView sv = new ScrollView(this);
        sv.addView(list, new LinearLayout.LayoutParams(-1, -2));
        content.addView(sv, new LinearLayout.LayoutParams(-1, dp(300)));

        final Runnable[] paint = new Runnable[1];
        paint[0] = new Runnable() {
            public void run() {
                for (int i = 0; i < chip.length; i++) {
                    chip[i].setTextColor(marketMode == i ? 0xFFFFFFFF : 0xFFB8B8B8);
                    chip[i].setBackgroundDrawable(roundBox(marketMode == i ? 0xFF4A5A6A : 0xFF2E2E2E, 0xFF666666, 4));
                }
            }
        };

        final Runnable[] run = new Runnable[1];
        run[0] = new Runnable() {
            public void run() {
                final String kw = q.getText().toString().trim();
                if (kw.startsWith("http://") || kw.startsWith("https://")) {
                    st.setText("正在下载脚本源码…");
                    list.removeAllViews();
                    installFromUrl(kw, st, scriptBox);
                    return;
                }
                paint[0].run();
                if (!marketSingle && kw.length() > 0) {
                    st.setText("正在 5 个源里同时搜「" + kw + "」…");
                    list.removeAllViews();
                    new Thread(new Runnable() {
                        public void run() {
                            final List<UserScriptMarket.Item> items = UserScriptMarket.searchAll(kw);
                            ui.post(new Runnable() {
                                public void run() {
                                    st.setText("全源搜「" + kw + "」共 " + items.size() + " 条（标了来源，点「装」即装）");
                                    fillMarketList(list, items, st, scriptBox);
                                }
                            });
                        }
                    }).start();
                    return;
                }
                if (!marketSingle && marketMode == 0) {
                    List<UserScriptMarket.Item> items = UserScriptMarket.curate(kw);
                    st.setText("内置精选 " + items.size() + " 条" + (kw.length() > 0 ? "（关键词：" + kw + "）" : ""));
                    fillMarketList(list, items, st, scriptBox);
                    return;
                }
                if (marketMode == 5 && !(kw.startsWith("http://") || kw.startsWith("https://"))) {
                    st.setText("「网页链接」源请把脚本页网址粘到上面的输入框。");
                    list.removeAllViews();
                    return;
                }
                if (marketMode == 0) {
                    List<UserScriptMarket.Item> items = UserScriptMarket.curate(kw);
                    st.setText("内置精选 " + items.size() + " 条" + (kw.length() > 0 ? "（关键词：" + kw + "）" : ""));
                    fillMarketList(list, items, st, scriptBox);
                    return;
                }
                final int mode = marketMode;
                final String srcName = SRC[mode];
                st.setText("正在连" + srcName + "…");
                list.removeAllViews();
                new Thread(new Runnable() {
                    public void run() {
                        try {
                            List<UserScriptMarket.Item> r;
                            if (mode == 1) r = UserScriptMarket.scriptcat(kw);
                            else if (mode == 2) r = UserScriptMarket.github(kw);
                            else if (mode == 3) r = UserScriptMarket.openuserjs(kw);
                            else if (mode == 4) r = UserScriptMarket.gfm(kw);
                            else if (mode == 5) r = UserScriptMarket.webPage(kw);
                            else r = UserScriptMarket.greasyfork(kw);
                            final List<UserScriptMarket.Item> items = r;
                            ui.post(new Runnable() {
                                public void run() {
                                    st.setText(srcName + " 返回 " + items.size() + " 条");
                                    fillMarketList(list, items, st, scriptBox);
                                }
                            });
                        } catch (final Throwable e) {
                            ui.post(new Runnable() {
                                public void run() {
                                    if (mode == 6) {
                                        st.setText("连不上油猴官网。国内直连 greasyfork.org 常被拦，"
                                                + "开代理后重试；也可以换「脚本猫」「GitHub」「网页链接」。");
                                    } else {
                                        st.setText(srcName + " 这次没连上。换「脚本猫」再试，"
                                                + "或把脚本页网址粘到输入框点「从网址安装」。");
                                    }
                                }
                            });
                        }
                    }
                }).start();
            }
        };

        for (int i = 0; i < chip.length; i++) {
            final int idx = i;
            chip[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { marketSingle = true; marketMode = idx; run[0].run(); }
            });
        }
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { marketSingle = false; run[0].run(); }
        });

        final Dialog dlg = darkDialog("脚本库", content,
                new String[] { "关闭", "从网址安装" },
                new Runnable[] { null,
                        new Runnable() {
                            public void run() {
                                String u = q.getText().toString().trim();
                                if (!(u.startsWith("http://") || u.startsWith("https://"))) {
                                    Toast.makeText(MainActivity.this, "先把脚本网址填进上面的输入框", Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                dlgReloadMarket(u);
                            }
                        } });
        paint[0].run();
        run[0].run();
        dlg.show();
    }

    private TextView marketChip(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(11.5f);
        v.setTextColor(0xFFFFFFFF);
        v.setGravity(Gravity.CENTER);
        v.setBackgroundDrawable(roundBox(0xFF2E2E2E, 0xFF666666, 4));
        return v;
    }

    private void dlgReloadMarket(final String url) {
        installFromUrl(url, null, null);
    }

    private void fillMarketList(final LinearLayout list, final List<UserScriptMarket.Item> items,
                                final TextView st, final LinearLayout scriptBox) {
        list.removeAllViews();
        if (items == null || items.isEmpty()) {
            TextView e = new TextView(this);
            e.setText("没有结果，换个关键词试试。");
            e.setTextSize(12);
            e.setTextColor(0xFFB8B8B8);
            e.setPadding(dp(6), dp(16), dp(6), dp(16));
            list.addView(e);
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            final UserScriptMarket.Item it = items.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(9), dp(7), dp(6), dp(7));
            row.setBackgroundDrawable(roundBox(0xFF3A3A3A, 0, 5));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = dp(6);
            row.setLayoutParams(rlp);

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            TextView nm = new TextView(this);
            nm.setText(it.name);
            nm.setTextSize(12.5f);
            nm.setTextColor(0xFFFFFFFF);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            txt.addView(nm);
            TextView ds = new TextView(this);
            String d = (it.desc == null ? "" : it.desc.replace("\n", " "));
            if (it.installs > 0) d = d + " · " + it.installs + " 次安装";
            ds.setText(cut(d, 60));
            ds.setTextSize(10f);
            ds.setTextColor(0xFFAAAAAA);
            ds.setSingleLine(true);
            ds.setEllipsize(android.text.TextUtils.TruncateAt.END);
            txt.addView(ds);
            row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView btn = new TextView(this);
            btn.setText("装");
            btn.setTextSize(12f);
            btn.setTextColor(0xFF7FD8A0);
            btn.setGravity(Gravity.CENTER);
            btn.setPadding(dp(14), dp(6), dp(14), dp(6));
            btn.setBackgroundDrawable(roundBox(0xFF2B2B2B, 0xFF666666, 4));
            btn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { installMarketItem(it, st, scriptBox); }
            });
            row.addView(btn, new LinearLayout.LayoutParams(-2, -2));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showMarketDetail(it, st, scriptBox); }
            });
            list.addView(row, rlp);
        }
    }

    private void showMarketDetail(final UserScriptMarket.Item it, final TextView st, final LinearLayout scriptBox) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        final TextView body = new TextView(this);
        body.setTextSize(11.5f);
        body.setTextColor(0xFFCCCCCC);
        body.setLineSpacing(dp(3), 1.0f);
        final StringBuilder sb = new StringBuilder();
        sb.append("脚本名：").append(it.name).append('\n');
        if (it.installs > 0) sb.append("安装数：").append(it.installs).append('\n');
        String d0 = it.desc == null ? "" : it.desc.replace("\n", " ").trim();
        sb.append("简介：").append(d0.length() == 0 ? "（源站没有提供简介）" : d0).append('\n');
        String link = (it.pageUrl != null && it.pageUrl.length() > 0) ? it.pageUrl : it.codeUrl;
        if (link != null && link.startsWith("http")) sb.append("来源：").append(link).append('\n');
        sb.append('\n').append("正在拉取脚本头部，读取作者/版本/适配网址…");
        body.setText(sb.toString());
        ScrollView sv = new ScrollView(this);
        sv.addView(body, new LinearLayout.LayoutParams(-1, -2));
        content.addView(sv, new LinearLayout.LayoutParams(-1, dp(280)));
        final Dialog dlg = darkDialog("脚本详情", content,
                new String[] { "关闭", "安装这个脚本" },
                new Runnable[] { null, new Runnable() {
                    public void run() { installMarketItem(it, st, scriptBox); }
                } });
        dlg.show();
        new Thread(new Runnable() {
            public void run() {
                String metaText = null;
                String err = null;
                try {
                    UserScriptMarket.Item got = (it.code != null && it.code.contains("==UserScript=="))
                            ? it : UserScriptMarket.loadCode(it);
                    String[] m = UserScriptStore.parseMeta(got.code);
                    it.code = got.code;
                    it.match = got.match;
                    StringBuilder t = new StringBuilder();
                    t.append("脚本名：").append(it.name).append('\n');
                    if (m[2] != null) t.append("作者：").append(m[2]).append('\n');
                    if (m[3] != null) t.append("版本：").append(m[3]).append('\n');
                    if (it.installs > 0) t.append("安装数：").append(it.installs).append('\n');
                    String dd = m[1] != null ? m[1] : d0;
                    t.append("简介：").append(dd.length() == 0 ? "（无）" : dd).append('\n');
                    if (m[4] != null) t.append("适配网址：").append(m[4].replace("\n", "  ")).append('\n');
                    t.append("代码大小：").append(m[6]).append(" 字符").append('\n');
                    if (link != null && link.startsWith("http")) t.append("来源：").append(link).append('\n');
                    t.append('\n').append("点下面的「安装这个脚本」就能装到本机，打开匹配网页即生效。");
                    metaText = t.toString();
                } catch (Throwable e) {
                    err = e.getMessage();
                }
                final String mt = metaText;
                final String er = err;
                ui.post(new Runnable() {
                    public void run() {
                        if (mt != null) {
                            body.setText(mt);
                        } else {
                            body.setText(sb.toString().replace("正在拉取脚本头部，读取作者/版本/适配网址…",
                                    "头部没读到（" + (er == null ? "网络问题" : er) + "），仍然可以点「安装这个脚本」直接装。"));
                        }
                    }
                });
            }
        }).start();
    }

    private void installMarketItem(final UserScriptMarket.Item it, final TextView st, final LinearLayout scriptBox) {
        if (it.code != null && it.code.trim().length() > 0) {
            saveInstalled(it.name, it.match, it.code, scriptBox, st);
            return;
        }
        st.setText("正在下载 " + it.name + "…");
        new Thread(new Runnable() {
            public void run() {
                try {
                    final UserScriptMarket.Item got = UserScriptMarket.loadCode(it);
                    if (it.name != null && it.name.length() > 0 && !it.name.equals("未命名")) got.name = it.name;
                    ui.post(new Runnable() {
                        public void run() { saveInstalled(got.name, got.match, got.code, scriptBox, st); }
                    });
                } catch (final Throwable e) {
                    ui.post(new Runnable() {
                        public void run() {
                            st.setText("下载失败：这个脚本的源码地址连不上，换个脚本或挂代理再试。");
                        }
                    });
                }
            }
        }).start();
    }

    private void installFromUrl(String url, final TextView st, final LinearLayout scriptBox) {
        final String u = url;
        new Thread(new Runnable() {
            public void run() {
                try {
                    final UserScriptMarket.Item it0 = new UserScriptMarket.Item();
                    it0.codeUrl = u;
                    final UserScriptMarket.Item got = UserScriptMarket.loadCode(it0);
                    ui.post(new Runnable() {
                        public void run() {
                            saveInstalled(got.name, got.match, got.code, scriptBox, st);
                        }
                    });
                } catch (final Throwable e) {
                    ui.post(new Runnable() {
                        public void run() {
                            String msg = "地址连不上或不是脚本文件";
                            Toast.makeText(MainActivity.this, "安装失败：" + msg, Toast.LENGTH_LONG).show();
                            if (st != null) st.setText("安装失败：" + msg);
                        }
                    });
                }
            }
        }).start();
    }

    private void saveInstalled(String name, String match, String code, LinearLayout scriptBox, TextView st) {
        String n = name == null || name.trim().length() == 0 ? "导入脚本" : name.trim();
        String m = match == null || match.trim().length() == 0 ? "https://*/*" : match.trim();
        JSONArray arr = UserScriptStore.list(this);
        String id = UserScriptStore.newId();
        arr.put(UserScriptStore.mk(id, n, m, code, true));
        UserScriptStore.save(this, arr);
        logMsg("安装脚本：" + n + "（" + cut(m.replace("\n", " "), 40) + "）");
        if (st != null) st.setText("已安装「" + n + "」，回到列表可编辑或停用。");
        Toast.makeText(this, "已安装「" + n + "」", Toast.LENGTH_SHORT).show();
        if (scriptBox != null) fillUserScriptList(scriptBox);
    }

    private void showUserScripts() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        TextView tip = new TextView(this);
        tip.setText("网页打开后按规则自动注入。点名称编辑，点右侧方块启用/停用，改完重新打开网页生效。");
        tip.setTextSize(10.5f);
        tip.setTextColor(0xFFB8B8B8);
        tip.setPadding(dp(12), dp(7), dp(12), dp(4));
        content.addView(tip);

        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(2), dp(10), dp(6));
        ScrollView sv = new ScrollView(this);
        sv.addView(box, new LinearLayout.LayoutParams(-1, -2));
        int n = UserScriptStore.list(this).length();
        int listH = Math.min(dp(330), Math.max(dp(96), dp(66) * n + dp(8)));
        content.addView(sv, new LinearLayout.LayoutParams(-1, listH));

        final Dialog dlg = darkDialog("规则设置", content,
                new String[] { "关闭", "脚本库", "粘贴导入", "新建脚本" },
                new Runnable[] { null,
                        new Runnable() { public void run() { showScriptMarket(box); } },
                        new Runnable() { public void run() { importUserScript(box); } },
                        new Runnable() { public void run() { newUserScript(box); } } });
        fillUserScriptList(box);
        dlg.show();
    }

    private void fillUserScriptList(final LinearLayout box) {
        box.removeAllViews();
        JSONArray arr = UserScriptStore.list(this);
        if (arr.length() == 0) {
            TextView e = new TextView(this);
            e.setText("还没有脚本。点「新建脚本」或「粘贴导入」。");
            e.setTextSize(12);
            e.setTextColor(0xFFB8B8B8);
            e.setPadding(dp(6), dp(18), dp(6), dp(18));
            box.addView(e);
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            final JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            final String id = o.optString("id");
            final boolean on = o.optBoolean("on", true);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(6), dp(8));
            row.setBackgroundDrawable(roundBox(0xFF3A3A3A, 0, 5));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = dp(6);
            row.setLayoutParams(rlp);

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            TextView nm = new TextView(this);
            nm.setText(o.optString("name", "未命名") + (on ? "" : "（已停用）"));
            nm.setTextSize(12.5f);
            nm.setTextColor(on ? 0xFFFFFFFF : 0xFF9A9A9A);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            txt.addView(nm);
            TextView mt = new TextView(this);
            mt.setText(cut(o.optString("match", "").replace("\n", "  "), 48));
            mt.setTextSize(10f);
            mt.setTextColor(0xFFAAAAAA);
            mt.setSingleLine(true);
            mt.setEllipsize(android.text.TextUtils.TruncateAt.END);
            txt.addView(mt);
            txt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { editUserScript(id, box); }
            });
            row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView sw = new TextView(this);
            sw.setText(on ? "开" : "关");
            sw.setTextSize(11.5f);
            sw.setTextColor(on ? 0xFF7FD8A0 : 0xFFBBBBBB);
            sw.setGravity(Gravity.CENTER);
            sw.setPadding(dp(12), dp(6), dp(12), dp(6));
            sw.setBackgroundDrawable(roundBox(0xFF2B2B2B, 0xFF666666, 4));
            sw.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { setUserScriptOn(id, !on, box); }
            });
            row.addView(sw, new LinearLayout.LayoutParams(-2, -2));
            box.addView(row, rlp);
        }
    }

    private void setUserScriptOn(String id, boolean on, LinearLayout box) {
        JSONArray arr = UserScriptStore.list(this);
        int idx = UserScriptStore.indexOf(this, id);
        if (idx < 0) return;
        try {
            JSONObject o = arr.getJSONObject(idx);
            o.put("on", on);
            arr.put(idx, o);
            UserScriptStore.save(this, arr);
        } catch (Throwable ignored) { }
        logMsg((on ? "启用" : "停用") + "脚本 " + id, false);
        fillUserScriptList(box);
    }

    private void newUserScript(final LinearLayout box) {
        String id = UserScriptStore.newId();
        JSONArray arr = UserScriptStore.list(this);
        arr.put(UserScriptStore.mk(id, "新脚本", "https://*/*",
                "// 在这里写 JavaScript，例如：\nGM_addStyle('.ad{display:none!important}');", true));
        UserScriptStore.save(this, arr);
        editUserScript(id, box);
    }

    private void importUserScript(final LinearLayout box) {
        String txt = "";
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (cs != null) txt = cs.toString();
            }
        } catch (Throwable ignored) { }
        if (txt.length() < 10) {
            Toast.makeText(this, "剪贴板里没有脚本内容", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] hd = UserScriptStore.parseHeader(txt);
        String name = hd[0] == null ? "导入脚本" : hd[0];
        String match = hd[1] == null ? "https://*/*" : hd[1];
        JSONArray arr = UserScriptStore.list(this);
        String id = UserScriptStore.newId();
        arr.put(UserScriptStore.mk(id, name, match, txt, true));
        UserScriptStore.save(this, arr);
        logMsg("已导入脚本：" + name + "（" + cut(match.replace("\n", " "), 40) + "）");
        fillUserScriptList(box);
        Toast.makeText(this, "已导入「" + name + "」，建议核对匹配规则", Toast.LENGTH_SHORT).show();
    }

    private void editUserScript(final String id, final LinearLayout box) {
        final JSONObject o = UserScriptStore.find(this, id);
        if (o == null) return;

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(6), dp(12), dp(8));

        content.addView(gLabel("名称"), new LinearLayout.LayoutParams(-1, dp(24)));
        final EditText nameIn = darkInput("脚本名称", "名称", o.optString("name", ""));
        content.addView(nameIn, new LinearLayout.LayoutParams(-1, dp(40)));
        content.addView(gLabel("匹配网址（一行一条，可用 *）"), new LinearLayout.LayoutParams(-2, dp(24)));
        final EditText matchIn = darkInput("匹配", "https://*.example.com/*", o.optString("match", ""));
        matchIn.setSingleLine(false);
        matchIn.setMinLines(2);
        matchIn.setMaxLines(3);
        matchIn.setGravity(Gravity.TOP | Gravity.START);
        content.addView(matchIn, new LinearLayout.LayoutParams(-1, dp(62)));
        content.addView(gLabel("脚本代码"), new LinearLayout.LayoutParams(-1, dp(24)));
        final EditText codeIn = darkInput("代码", "// JavaScript", o.optString("code", ""));
        codeIn.setSingleLine(false);
        codeIn.setGravity(Gravity.TOP | Gravity.START);
        codeIn.setTypeface(android.graphics.Typeface.MONOSPACE);
        codeIn.setTextSize(11.5f);
        codeIn.setHorizontallyScrolling(false);
        codeIn.setPadding(dp(7), dp(5), dp(7), dp(5));
        content.addView(codeIn, new LinearLayout.LayoutParams(-1, dp(300)));

        darkDialog("编辑脚本", content, new String[] { "取消", "删除", "保存" },
                new Runnable[] { null,
                        new Runnable() {
                            public void run() { deleteUserScript(id, box); }
                        },
                        new Runnable() {
                            public void run() {
                                String name = nameIn.getText().toString().trim();
                                if (name.length() == 0) name = "未命名";
                                String match = matchIn.getText().toString().trim();
                                if (match.length() == 0) match = "https://*/*";
                                JSONArray arr = UserScriptStore.list(MainActivity.this);
                                int idx = UserScriptStore.indexOf(MainActivity.this, id);
                                if (idx >= 0) {
                                    try {
                                        JSONObject no = arr.getJSONObject(idx);
                                        no.put("name", name);
                                        no.put("match", match.replace("\r", ""));
                                        no.put("code", codeIn.getText().toString());
                                        arr.put(idx, no);
                                    } catch (Throwable ignored) { }
                                }
                                UserScriptStore.save(MainActivity.this, arr);
                                logMsg("已保存脚本：" + name);
                                fillUserScriptList(box);
                                Toast.makeText(MainActivity.this, "已保存，重新打开网页生效", Toast.LENGTH_SHORT).show();
                            }
                        } });
    }

    private void deleteUserScript(String id, LinearLayout box) {
        JSONArray arr = UserScriptStore.list(this);
        int idx = UserScriptStore.indexOf(this, id);
        if (idx < 0) return;
        JSONArray na = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            if (i == idx) continue;
            JSONObject o = arr.optJSONObject(i);
            if (o != null) na.put(o);
        }
        UserScriptStore.save(this, na);
        logMsg("已删除脚本 " + id, false);
        fillUserScriptList(box);
    }

    private void showMenu() {
        final Dialog d = new Dialog(this);
        menuDlg = d;
        /* 点任意位置（页面、空白、面板）都收起底部三横，不用先找关闭键 */
        d.setCancelable(true);
        d.setCanceledOnTouchOutside(true);
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface dd) { menuDlg = null; menuClosedAt = System.currentTimeMillis(); }
        });
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(UiKit.glass(this, 22, true));
        card.setPadding(dp(8), dp(12), dp(8), dp(12));
        card.setElevation(dp(10));

        TextView mtitle = UiKit.text(this, "快捷菜单", 13f, UiTheme.pack().text);
        try { mtitle.setTypeface(mtitle.getTypeface(), android.graphics.Typeface.BOLD); } catch (Throwable ignored) { }
        mtitle.setPadding(dp(12), dp(2), dp(12), 0);
        card.addView(mtitle, new LinearLayout.LayoutParams(-1, -2));
        TextView msub = UiKit.text(this, UiTheme.pack().title(), 10.5f, UiTheme.pack().textDim);
        msub.setPadding(dp(12), dp(2), dp(12), dp(8));
        card.addView(msub, new LinearLayout.LayoutParams(-1, -2));

        final String[] names = { "添加书签", "书签/历史", "刷新", "自动刷新", "标识", "录制脚本",
                "开发者模式", "下载目录", "代理", "设置",
                "查找本页", "分享本页", "复制链接", "打开本地文件", "清理数据", "退出" };
        final int[] icons = { R.drawable.menu_addbookmark, R.drawable.menu_bookmarkhistory,
                R.drawable.menu_reload, R.drawable.menu_autoreload, R.drawable.menu_account,
                R.drawable.menu_recording, R.drawable.ic_dev, R.drawable.ic_download,
                R.drawable.ic_proxy, R.drawable.menu_setting,
                R.drawable.ic_find, R.drawable.ic_share, R.drawable.ic_copy,
                R.drawable.ic_file, R.drawable.ic_clean, R.drawable.menu_exit };
        int rows = (names.length + 3) / 4;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 4; c++) {
                final int idx = r * 4 + c;
                if (idx >= names.length) {
                    View pad = new View(this);
                    pad.setVisibility(View.INVISIBLE);
                    row.addView(pad, new LinearLayout.LayoutParams(0, dp(52), 1f));
                    continue;
                }
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(0, dp(14), 0, dp(12));
                android.graphics.drawable.RippleDrawable crd = null;
                try {
                    crd = new android.graphics.drawable.RippleDrawable(
                            android.content.res.ColorStateList.valueOf(UiTheme.alpha(UiTheme.pack().accent, 0x33)),
                            UiKit.glassSoft(this, 14), roundBox(0x00000000, 0, 14));
                } catch (Throwable ignored) { }
                if (crd != null) cell.setBackgroundDrawable(crd);
                android.widget.ImageView ic = new android.widget.ImageView(this);
                ic.setImageResource(icons[idx]);
                ic.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
                cell.addView(ic, new LinearLayout.LayoutParams(-1, dp(26)));
                TextView lb = new TextView(this);
                lb.setText(names[idx]);
                lb.setTextSize(11.5f);
                lb.setTextColor(UiTheme.pack().textDim);
                lb.setPadding(0, dp(6), 0, 0);
                lb.setGravity(Gravity.CENTER);
                lb.setSingleLine(true);
                lb.setEllipsize(android.text.TextUtils.TruncateAt.END);
                cell.addView(lb, new LinearLayout.LayoutParams(-1, -2));
                cell.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { d.dismiss(); menuAction(idx); }
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
                clp.setMargins(dp(3), dp(3), dp(3), dp(3));
                row.addView(cell, clp);
            }
            card.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.leftMargin = dp(10);
        lp.rightMargin = dp(10);
        lp.bottomMargin = dp(6);
        d.setContentView(card, lp);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.gravity = Gravity.BOTTOM;
            wlp.y = dp(54);
            wlp.dimAmount = 0.25f;
            w.setAttributes(wlp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            /* 不能加 FLAG_NOT_TOUCH_MODAL：加了以后窗口外的触摸直接穿透给网页，
               Dialog 自己收不到 outside 事件，setCanceledOnTouchOutside 就形同虚设 */
            w.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        }
        d.show();
        Window ww = d.getWindow();
        if (ww != null) ww.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private void menuAction(int idx) {
        if (idx == 0) addBookmark();
        else if (idx == 1) showBookmarks();
        else if (idx == 2) web.reload();
        else if (idx == 3) autoRefresh();
        else if (idx == 4) uaDialog();
        else if (idx == 5) toggleRecord();
        else if (idx == 6) showDevPanel();
        else if (idx == 7) showDownloadDir();
        else if (idx == 8) showProxy();
        else if (idx == 9) showSettings();
        else if (idx == 10) findInPage();
        else if (idx == 11) sharePage();
        else if (idx == 12) copyPageUrl();
        else if (idx == 13) openLocalFile();
        else if (idx == 14) cleanBrowserData();
        else if (idx == 15) finish();
    }

    /* ---- 基础功能：查找 / 分享 / 复制链接 / 打开本地文件 / 清理数据 ---- */

    private void findInPage() {
        final EditText in = darkInput("查找本页", "输入要查找的文字", "");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(4), dp(14), dp(4));
        box.addView(in);
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("在页面里找文字")
                .setView(box)
                .setPositiveButton("查找", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dd, int w) {
                        String q = in.getText().toString();
                        if (q.length() == 0) return;
                        web.findAllAsync(q);
                        logMsg("查找本页：" + q);
                        Toast.makeText(MainActivity.this, "已高亮，继续点「下一个」看下一处", Toast.LENGTH_SHORT).show();
                        new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                                .setTitle(q)
                                .setItems(new String[]{ "下一个", "上一个", "结束查找" }, new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d2, int w2) {
                                        if (w2 == 0) web.findNext(true);
                                        else if (w2 == 1) web.findNext(false);
                                        else { web.clearMatches(); Toast.makeText(MainActivity.this, "已结束查找", Toast.LENGTH_SHORT).show(); }
                                    }
                                }).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void sharePage() {
        String u = currentUrl();
        try {
            Intent it = new Intent(Intent.ACTION_SEND);
            it.setType("text/plain");
            it.putExtra(Intent.EXTRA_TEXT, u);
            startActivity(Intent.createChooser(it, "分享这个链接"));
        } catch (Throwable t) {
            Toast.makeText(this, "分享失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void copyPageUrl() {
        String u = currentUrl();
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(android.content.ClipData.newPlainText("网址", u));
        Toast.makeText(this, "已复制：" + u, Toast.LENGTH_SHORT).show();
        logMsg("已复制当前链接：" + u);
    }

    private String currentUrl() {
        try {
            String u = web.getUrl();
            if (u != null && u.length() > 0) return u;
        } catch (Throwable ignored) { }
        return curUrl == null ? "about:blank" : curUrl;
    }

    private static final int REQ_OPEN_LOCAL = 102;

    private void openLocalFile() {
        try {
            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            it.addCategory(Intent.CATEGORY_OPENABLE);
            it.setType("*/*");
            startActivityForResult(it, REQ_OPEN_LOCAL);
        } catch (Throwable t) {
            Toast.makeText(this, "打不开文件选择器：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /** content:// 文件先复制到缓存再交给 WebView，WebView 读不了 content:// */
    private void loadLocalUri(Uri uri) {
        try {
            String nm = displayNameOf(uri);
            if (nm == null || nm.length() == 0) nm = "local.html";
            String low = nm.toLowerCase();
            if (!isWebDoc(low) && !low.endsWith(".apk")) {
                String mime = mimeOfName(low);
                android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_VIEW);
                it.setDataAndType(uri, mime);
                it.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try { it.setClipData(android.content.ClipData.newRawUri("", uri)); } catch (Throwable ignored) { }
                if (it.resolveActivity(getPackageManager()) != null) { startActivity(it); return; }
                android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND);
                send.setType(mime);
                send.putExtra(android.content.Intent.EXTRA_STREAM, uri);
                send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                send.setClipData(android.content.ClipData.newRawUri("", uri));
                startActivity(android.content.Intent.createChooser(send, "用哪个应用打开 " + nm));
                Toast.makeText(this, "没有能直接打开 " + nm + " 的应用，已改为分享", Toast.LENGTH_LONG).show();
                return;
            }
            java.io.File dir;
            if (low.endsWith(".apk")) {
                java.io.File base = android.os.Environment.getExternalStoragePublicDirectory(
                        android.os.Environment.DIRECTORY_DOWNLOADS);
                dir = new java.io.File(base, downloadSubdir());
            } else {
                dir = new java.io.File(getCacheDir(), "local");
            }
            if (!dir.exists()) dir.mkdirs();
            java.io.File f = new java.io.File(dir, nm.replaceAll("[\\\\/:*?\"<>|]", "_"));
            java.io.InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) throw new Exception("读不到这个文件");
            byte[] raw = readAllBytes(in);
            java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
            fo.write(raw);
            fo.close();
            if (low.endsWith(".apk")) { installApk(f); return; }
            recordTab(curUrl);
            web.loadUrl("file://" + f.getAbsolutePath());
            logMsg("已打开本地文件：" + nm + "（" + raw.length + " 字节）");
            Toast.makeText(this, "已打开本地文件：" + nm, Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, "打开本地文件失败：" + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void cleanBrowserData() {
        showConfirm("清理浏览器数据：Cookie、离线存储、缓存、页面历史，都会清掉。确定？", new Runnable() {
            public void run() {
                try {
                    android.webkit.CookieManager.getInstance().removeAllCookies(null);
                    android.webkit.CookieManager.getInstance().flush();
                } catch (Throwable ignored) { }
                try { android.webkit.WebStorage.getInstance().deleteAllData(); } catch (Throwable ignored) { }
                try { web.clearCache(true); } catch (Throwable ignored) { }
                try { web.clearHistory(); } catch (Throwable ignored) { }
                try { web.clearFormData(); } catch (Throwable ignored) { }
                Toast.makeText(MainActivity.this, "已清理 Cookie / 缓存 / 离线存储 / 页面历史", Toast.LENGTH_SHORT).show();
                logMsg("已清理浏览器数据（Cookie、缓存、离线存储、页面历史）");
            }
        });
    }

    private void autoRefresh() {
        final String[] items = { "关闭", "每 10 秒", "每 30 秒", "每 1 分钟", "每 5 分钟" };
        final int[] secs = { 0, 10, 30, 60, 300 };
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("自动刷新")
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        autoSec = secs[which];
                        getSharedPreferences("ab_ui", 0).edit().putInt("auto_refresh", autoSec).apply();
                        scheduleAuto();
                        Toast.makeText(MainActivity.this, autoSec == 0 ? "已关闭自动刷新" : ("每 " + autoSec + " 秒刷新一次"), Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void scheduleAuto() {
        ui.removeCallbacks(autoTick);
        if (autoSec > 0) ui.postDelayed(autoTick, autoSec * 1000L);
    }

    private final Runnable autoTick = new Runnable() {
        public void run() {
            if (autoSec > 0) {
                web.reload();
                ui.postDelayed(this, autoSec * 1000L);
            }
        }
    };

    /* ---------------- 书签 / 历史（原版 bookmarkhistory_layout） ---------------- */

    private String bmPref() { return "bookmarks"; }

    private void addBookmark() {
        final EditText tIn = darkInput("添加书签", "标题，例如 牛宝家园", curTitle == null || curTitle.length() == 0 ? "新书签" : curTitle);
        final EditText uIn = darkInput("添加书签", "网址", curUrl);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(2), dp(12), dp(8));
        box.addView(gLabel("标题"), new LinearLayout.LayoutParams(dp(60), dp(34)));
        box.addView(tIn, new LinearLayout.LayoutParams(-1, dp(40)));
        TextView gap = new TextView(this);
        gap.setHeight(dp(6));
        box.addView(gap);
        box.addView(gLabel("网址"), new LinearLayout.LayoutParams(dp(60), dp(34)));
        box.addView(uIn, new LinearLayout.LayoutParams(-1, dp(40)));
        showDark("添加书签", box, "保存", new Runnable() {
            public void run() {
                String t = ListCodec.clean(tIn.getText().toString());
                String u = ListCodec.clean(uIn.getText().toString());
                if (u.length() == 0) return;
                if (!u.contains("://")) u = "https://" + u;
                if (t.length() == 0) t = u;
                java.util.ArrayList<String[]> bm = readList(bmPref());
                for (int i = bm.size() - 1; i >= 0; i--) {
                    if (u.equals(bm.get(i)[1])) bm.remove(i);
                }
                bm.add(new String[] { t, u, "" });
                writeList(bmPref(), bm);
                Toast.makeText(MainActivity.this, "已添加书签", Toast.LENGTH_SHORT).show();
                askSyncToHome(t, u);
            }
        });
    }

    private java.util.ArrayList<String[]> readList(String key) {
        return ListCodec.parse(getSharedPreferences("ab_ui", 0).getString(key, ""));
    }

    private void writeList(String key, java.util.ArrayList<String[]> list) {
        getSharedPreferences("ab_ui", 0).edit().putString(key, ListCodec.join(list)).apply();
    }

    private void pushHistory(String title, String url) {
        if (url == null) return;
        if (url.startsWith("file:///android_asset")) return;
        java.util.ArrayList<String[]> h = readList("history");
        String time = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date());
        for (int i = 0; i < h.size(); i++) {
            if (h.get(i)[1].equals(url)) { h.remove(i); break; }
        }
        h.add(0, new String[] { ListCodec.clean(title == null || title.length() == 0 ? url : title), ListCodec.clean(url), time });
        while (h.size() > 200) h.remove(h.size() - 1);
        writeList("history", h);
    }

    /** 书签 / 历史 全屏页（原版：顶栏 50dp + 两个 tab + 白底两行列表 + 右下 ⋮） */
    private void showBookmarks() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout root = new FrameLayout(this);
        paintAppBg(root);

        final LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(0xFF171C22);
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(22);
        back.setTextColor(0xFFE8EDF4);
        back.setGravity(Gravity.CENTER);
        bar.addView(back, new LinearLayout.LayoutParams(dp(52), dp(50)));

        final TextView tabBm = new TextView(this);
        tabBm.setText("书签");
        tabBm.setTextSize(16);
        tabBm.setGravity(Gravity.CENTER);
        final TextView tabHis = new TextView(this);
        tabHis.setText("历史");
        tabHis.setTextSize(16);
        tabHis.setGravity(Gravity.CENTER);
        final FrameLayout cellBm = new FrameLayout(this);
        final FrameLayout cellHis = new FrameLayout(this);
        final View ulBm = new View(this);
        ulBm.setBackgroundColor(0xFF7B92FF);
        final View ulHis = new View(this);
        ulHis.setBackgroundColor(0xFF7B92FF);
        cellBm.addView(tabBm, new FrameLayout.LayoutParams(-1, -1));
        cellBm.addView(ulBm, new FrameLayout.LayoutParams(-1, dp(2), Gravity.BOTTOM));
        cellHis.addView(tabHis, new FrameLayout.LayoutParams(-1, -1));
        cellHis.addView(ulHis, new FrameLayout.LayoutParams(-1, dp(2), Gravity.BOTTOM));
        bar.addView(cellBm, new LinearLayout.LayoutParams(0, dp(50), 1f));
        bar.addView(cellHis, new LinearLayout.LayoutParams(0, dp(50), 1f));

        root.addView(bar, new FrameLayout.LayoutParams(-1, dp(50), Gravity.TOP));


        final ScrollView sv = new ScrollView(this);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(8), 0, dp(24));
        sv.addView(list, new FrameLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, -1);
        slp.topMargin = dp(50);
        root.addView(sv, slp);

        final TextView more = new TextView(this);
        more.setText("⋮");
        more.setTextSize(20);
        more.setTextColor(0xFFD5DCE5);
        more.setGravity(Gravity.CENTER);
        more.setBackgroundDrawable(roundBox(0xFF232A33, 0xFF313946, 12));
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.RIGHT | Gravity.BOTTOM);
        mlp.rightMargin = dp(10);
        mlp.bottomMargin = dp(10);
        root.addView(more, mlp);

        final int[] tab = { 0 };
        final Runnable[] renderBox = new Runnable[1];
        final Runnable render = new Runnable() {
            public void run() {
                list.removeAllViews();
                tabBm.setTextColor(tab[0] == 0 ? 0xFFFFFFFF : 0xFFB9B9B9);
                tabHis.setTextColor(tab[0] == 1 ? 0xFFFFFFFF : 0xFFB9B9B9);
                ulBm.setVisibility(tab[0] == 0 ? View.VISIBLE : View.INVISIBLE);
                ulHis.setVisibility(tab[0] == 1 ? View.VISIBLE : View.INVISIBLE);
                java.util.ArrayList<String[]> dataL = readList(tab[0] == 0 ? bmPref() : "history");
                if (dataL.isEmpty()) {
                    TextView e = new TextView(MainActivity.this);
                    e.setText(tab[0] == 0 ? "还没有书签，点菜单「添加书签」或右上角 ★ 添加" : "还没有浏览记录");
                    e.setTextSize(13);
                    e.setTextColor(0xFF8792A1);
                    e.setPadding(dp(16), dp(24), dp(16), dp(24));
                    list.addView(e);
                    return;
                }
                for (int i = 0; i < dataL.size(); i++) {
                    final String[] it = dataL.get(i);
                    final int idx = i;
                    LinearLayout row = new LinearLayout(MainActivity.this);
                    row.setOrientation(LinearLayout.VERTICAL);
                    row.setBackgroundDrawable(roundBox(0xFF191E24, 0xFF2B323C, 12));
                    row.setPadding(dp(14), dp(12), dp(14), dp(10));
                    TextView title = new TextView(MainActivity.this);
                    title.setText(it[0]);
                    title.setTextSize(15);
                    title.setTextColor(0xFFE8EDF4);
                    title.setSingleLine(true);
                    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    row.addView(title, new LinearLayout.LayoutParams(-1, -2));
                    TextView url = new TextView(MainActivity.this);
                    url.setText(it[1]);
                    url.setTextSize(11.5f);
                    url.setTextColor(0xFF8792A1);
                    url.setSingleLine(true);
                    url.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    row.addView(url, new LinearLayout.LayoutParams(-1, -2));
                    if (it[2].length() > 0) {
                        TextView tm = new TextView(MainActivity.this);
                        tm.setText(it[2]);
                        tm.setTextSize(10);
                        tm.setTextColor(0xFF6B7583);
                        tm.setGravity(Gravity.RIGHT);
                        row.addView(tm, new LinearLayout.LayoutParams(-1, -2));
                    }
                    View line = new View(MainActivity.this);
                    line.setBackgroundColor(0x00000000);
                    row.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                    rlp.leftMargin = dp(12);
                    rlp.rightMargin = dp(12);
                    rlp.topMargin = dp(8);
                    row.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            d.dismiss();
                            go(it[1]);
                        }
                    });
                    row.setOnLongClickListener(new View.OnLongClickListener() {
                        public boolean onLongClick(View v) {
                            new AlertDialog.Builder(MainActivity.this, R.style.ABDialog).setTitle("删除这一条吗？")
                                    .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                                        public void onClick(DialogInterface dd, int w) {
                                            java.util.ArrayList<String[]> l2 = readList(tab[0] == 0 ? bmPref() : "history");
                                            if (idx < l2.size()) l2.remove(idx);
                                            writeList(tab[0] == 0 ? bmPref() : "history", l2);
                                            renderBox[0].run();
                                        }
                                    }).setNegativeButton("取消", null).show();
                            return true;
                        }
                    });
                    list.addView(row, rlp);
                }
            }
        };
        renderBox[0] = render;
        render.run();
        tabBm.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tab[0] = 0; render.run(); } });
        tabHis.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tab[0] = 1; render.run(); } });
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        more.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String[] items = { "清空", "保存", "读取", "增加", "排序" };
                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog).setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dd, int which) {
                        String key = tab[0] == 0 ? bmPref() : "history";
                        if (which == 0) {
                            getSharedPreferences("ab_ui", 0).edit().putString(key, "").apply();
                            render.run();
                            Toast.makeText(MainActivity.this, "已清空", Toast.LENGTH_SHORT).show();
                        } else if (which == 1) {
                            File f = new File(getFilesDir(), tab[0] == 0 ? "bookmarks.txt" : "history.txt");
                            try {
                                java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
                                fo.write(ListCodec.join(readList(key)).getBytes("UTF-8"));
                                fo.close();
                                Toast.makeText(MainActivity.this, "已保存到\n" + f.getAbsolutePath(), Toast.LENGTH_LONG).show();
                            } catch (Exception e) {
                                Toast.makeText(MainActivity.this, "保存失败", Toast.LENGTH_SHORT).show();
                            }
                        } else if (which == 2) {
                            File f = new File(getFilesDir(), tab[0] == 0 ? "bookmarks.txt" : "history.txt");
                            if (!f.exists()) { Toast.makeText(MainActivity.this, "还没有保存过文件", Toast.LENGTH_SHORT).show(); return; }
                            try {
                                java.io.FileInputStream fi = new java.io.FileInputStream(f);
                                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                                byte[] buf = new byte[4096];
                                int r;
                                while ((r = fi.read(buf)) > 0) bo.write(buf, 0, r);
                                fi.close();
                                getSharedPreferences("ab_ui", 0).edit().putString(key, ListCodec.join(ListCodec.parse(bo.toString("UTF-8")))).apply();
                                render.run();
                                Toast.makeText(MainActivity.this, "已读取", Toast.LENGTH_SHORT).show();
                            } catch (Exception e) {
                                Toast.makeText(MainActivity.this, "读取失败", Toast.LENGTH_SHORT).show();
                            }
                        } else if (which == 3) {
                            d.dismiss();
                            addBookmark();
                        } else {
                            java.util.ArrayList<String[]> l2 = readList(key);
                            java.util.Collections.sort(l2, new java.util.Comparator<String[]>() {
                                public int compare(String[] a, String[] b) { return a[0].compareTo(b[0]); }
                            });
                            writeList(key, l2);
                            render.run();
                        }
                    }
                }).show();
            }
        });

        d.setContentView(root, new LinearLayout.LayoutParams(-1, -1));
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0xFF101418));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        }
        d.show();
        Window ww = d.getWindow();
        if (ww != null) ww.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
    }

    /** 脚本面板 ⋮：分享 / 导入 / 清空 / 保存 / 脚本商城 */
    private void panelMore() {
        final String[] items = { "分享", "导入", "清空", "保存", "脚本商城", "全局变量" };
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF1B2128, 0xFF3A424D, 12));

        for (int i = 0; i < items.length; i++) {
            final int which = i;
            if (i > 0) {
                View div = new View(this);
                div.setBackgroundColor(0xFF2E3540);
                card.addView(div, new LinearLayout.LayoutParams(-1, 1));
            }

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(6), 0, dp(6), 0);
            row.setBackgroundDrawable(roundBox(0x00000000, 0x00000000, 0));
            TextView lab = new TextView(this);
            lab.setText(items[i]);
            lab.setTextSize(12.5f);
            lab.setGravity(Gravity.CENTER);
            lab.setTextColor(0xFFDCE3EE);
            row.addView(lab, new LinearLayout.LayoutParams(0, dp(38), 1f));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    dlg.dismiss();
                    doMore(which);
                }
            });
            card.addView(row, new LinearLayout.LayoutParams(-1, dp(38)));
        }

        View div2 = new View(this);
        div2.setBackgroundColor(0xFF2E3540);
        card.addView(div2, new LinearLayout.LayoutParams(-1, 1));

        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(12.5f);
        cancel.setTextColor(0xFF8792A1);
        cancel.setGravity(Gravity.CENTER);
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        card.addView(cancel, new LinearLayout.LayoutParams(-1, dp(36)));

        FrameLayout holder = new FrameLayout(this);
        holder.setBackgroundColor(0x00000000);
        holder.addView(card, new FrameLayout.LayoutParams(dp(186), FrameLayout.LayoutParams.WRAP_CONTENT));
        dlg.setContentView(holder);
        dlg.show();
        try {
            Window ww = dlg.getWindow();
            if (ww != null) {
                ww.setBackgroundDrawable(new ColorDrawable(0x00000000));
                WindowManager.LayoutParams lp = ww.getAttributes();
                lp.gravity = Gravity.TOP | Gravity.LEFT;
                lp.x = 0;
                lp.y = 0;
                ww.setAttributes(lp);
                ww.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            }
        } catch (Throwable ignored) { }
        final FrameLayout fholder = holder;
        final LinearLayout fcard2 = card;
        holder.postDelayed(new Runnable() {
            public void run() {
                try {
                    FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) fcard2.getLayoutParams();
                    flp.gravity = Gravity.BOTTOM | Gravity.RIGHT;
                    flp.leftMargin = 0;
                    flp.topMargin = 0;
                    flp.rightMargin = dp(6);
                    View btn = findViewById(R.id.btn_more);
                    int bottomPx = dp(6);
                    if (btn != null) {
                        int[] a = new int[2];
                        int[] h = new int[2];
                        btn.getLocationOnScreen(a);
                        fholder.getLocationOnScreen(h);
                        int anchorTop = a[1] - h[1];
                        bottomPx = Math.max(dp(6), fholder.getHeight() - anchorTop + dp(6));
                    }
                    flp.bottomMargin = bottomPx;
                    fcard2.setLayoutParams(flp);
                } catch (Throwable ignored2) { }
            }
        }, 60);
    }

    /** 4.14.90 全局变量：每行「名字=值」，执行时把 {{名字}} / ${名字} 替换成值 */
    private void globalVarsDialog() {
        JSONObject vars = data == null ? null : data.optJSONObject("vars");
        StringBuilder sb = new StringBuilder();
        if (vars != null) {
            java.util.Iterator<String> it = vars.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (sb.length() > 0) sb.append("\n");
                sb.append(k).append("=").append(vars.optString(k, ""));
            }
        }
        final EditText et = darkInput("全局变量", "每行一个：名字=值，例如 phone=13800138000", sb.toString());
        et.setSingleLine(false);
        et.setMinLines(4);
        et.setGravity(Gravity.TOP | Gravity.LEFT);
        showDark("全局变量", wrap(et), "保存", new Runnable() {
            public void run() {
                JSONObject nv = new JSONObject();
                String[] lines = et.getText().toString().split("\r?\n");
                int bad = 0;
                for (int i = 0; i < lines.length; i++) {
                    String ln = lines[i].trim();
                    if (ln.length() == 0 || ln.startsWith("#")) continue;
                    int p = ln.indexOf('=');
                    if (p <= 0) { bad++; continue; }
                    String k = ln.substring(0, p).trim();
                    String v = ln.substring(p + 1).trim();
                    if (k.length() == 0) { bad++; continue; }
                    try { nv.put(k, v); } catch (Exception ignored) { bad++; }
                }
                try {
                    if (nv.length() == 0) data.remove("vars");
                    else data.put("vars", nv);
                } catch (Exception ignored) { }
                saveData();
                Toast.makeText(MainActivity.this,
                        nv.length() == 0 ? "全局变量已清空" : ("已保存 " + nv.length() + " 个全局变量" + (bad > 0 ? "，忽略 " + bad + " 行格式错误" : "")),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void doMore(int which) {
        if (which == 0) {
            shareScript();
        } else if (which == 1) {
            importPickZds();
        } else if (which == 4) {
            scriptMarket();
        } else if (which == 5) {
            globalVarsDialog();
        } else if (which == 2) {
            new AlertDialog.Builder(MainActivity.this, R.style.ABDialog).setTitle("确定清空所有脚本吗？")
                    .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dd, int w) {
                            steps = new JSONArray();
                            saveData();
                            refreshAll();
                            Toast.makeText(MainActivity.this, "已清空", Toast.LENGTH_SHORT).show();
                        }
                    }).setNegativeButton("取消", null).show();
        } else {
            saveScript();
        }
    }

    /* ---------------- 导入别人发来的脚本包 ---------------- */

    private static final int REQ_IMPORT_ZDS = 101;

    /** 从 VIEW / SEND 的 Intent 里接住脚本文件 */
    private void handleIncoming(Intent it) {
        if (it == null) return;
        String lp = it.getStringExtra("open_local_path");
        if (lp != null && lp.length() > 0) {
            final String fpath = lp;
            web.post(new Runnable() { public void run() {
                try {
                    recordTab(curUrl);
                    web.loadUrl(android.net.Uri.fromFile(new java.io.File(fpath)).toString());
                    logMsg("已打开本地网页：" + fpath);
                } catch (Throwable ignored) { }
            } });
            return;
        }
        String dlf = it.getStringExtra("dl_file");
        if (dlf != null && dlf.length() > 0) {
            pendingDlFile = dlf;
            ui.postDelayed(new Runnable() { public void run() { showDownloadDir(); } }, 250);
            return;
        }
        Uri u = null;
        String act = it.getAction();
        /* 外部给的 http(s) 链接是「用本浏览器打开」，不是脚本文件；以前会当文件读，报 No content provider */
        Uri du = it.getData();
        if (du != null) {
            String ds = du.toString();
            if (ds.startsWith("http://") || ds.startsWith("https://")) {
                final String furl = ds;
                web.post(new Runnable() { public void run() { try { web.loadUrl(furl); } catch (Throwable ignored) { } } });
                logMsg("外部链接已在浏览器打开：" + ds);
                return;
            }
        }
        if (Intent.ACTION_VIEW.equals(act)) {
            u = it.getData();
        } else if (Intent.ACTION_SEND.equals(act)) {
            try { u = (Uri) it.getParcelableExtra(Intent.EXTRA_STREAM); } catch (Throwable ignored) { }
            if (u == null) {
                String txt = it.getStringExtra(Intent.EXTRA_TEXT);
                if (txt != null && txt.trim().startsWith("{")) importZdsText(txt, null);
                return;
            }
        }
        if (u == null) return;
        final Uri fu = u;
        ui.postDelayed(new Runnable() {
            public void run() { importZdsFromUri(fu); }
        }, 900);
    }

    /** 点菜单里「导入脚本文件」→ 系统文件选择器 */
    private void importPickZds() {
        try {
            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            it.addCategory(Intent.CATEGORY_OPENABLE);
            it.setType("*/*");
            startActivityForResult(it, REQ_IMPORT_ZDS);
        } catch (Exception e) {
            Toast.makeText(this, "打不开文件选择器：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_IMPORT_ZDS && res == RESULT_OK && data != null && data.getData() != null) {
            importZdsFromUri(data.getData());
        }
        if (req == REQ_OPEN_LOCAL && res == RESULT_OK && data != null && data.getData() != null) {
            loadLocalUri(data.getData());
        }
    }


    private String displayNameOf(Uri uri) {
        try {
            android.database.Cursor c = getContentResolver().query(uri,
                    new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null) {
                String n = null;
                try { if (c.moveToFirst()) n = c.getString(0); } catch (Exception ignored) { }
                c.close();
                if (n != null && n.length() > 0) return n;
            }
        } catch (Exception ignored) { }
        String p = uri.getLastPathSegment();
        if (p == null) return null;
        if (p.indexOf('/') >= 0) p = p.substring(p.lastIndexOf('/') + 1);
        return p;
    }

    /** 一键导入：读文件 → 校验 → 存进脚本列表 → 问要不要马上载入 */
    private void importZdsFromUri(Uri uri) {
        byte[] raw;
        try {
            java.io.InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) throw new Exception("无法读取这个文件");
            raw = readAllBytes(in);
        } catch (Exception e) {
            Toast.makeText(this, "读取失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        String nm = displayNameOf(uri);
        if (isZipBytes(raw)) {
            importZip(raw, nm);
            return;
        }
        String t = "";
        try { t = new String(raw, "UTF-8"); } catch (Exception ignored) { t = ""; }
        importZdsText(t, nm);
    }

    private byte[] readAllBytes(java.io.InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        try { in.close(); } catch (Exception ignored) { }
        return bo.toByteArray();
    }

    private byte[] readEntryBytes(java.util.zip.ZipInputStream zin) throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = zin.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }

    private boolean isZipBytes(byte[] raw) {
        return raw != null && raw.length > 4 && raw[0] == 'P' && raw[1] == 'K';
    }

    private void importZdsText(String txt, String srcName) {
        if (txt == null) return;
        if (txt.startsWith("\uFEFF")) txt = txt.substring(1);
        txt = txt.trim();
        String clean = ScriptStore.unwrapPack(txt);
        if (clean == null) {
            Toast.makeText(this, "安全打包校验失败：文件被改动或已损坏，已拒绝导入", Toast.LENGTH_LONG).show();
            return;
        }
        txt = clean.trim();

        JSONObject o = parseLineZds(txt);
        if (o == null) {
            try { o = new JSONObject(txt); } catch (Exception ignored) { o = null; }
        }
        if (o == null) {
            Toast.makeText(this, "这不是脚本包：既不是标准 .zds，也不是原版「一行一个中文」的脚本", Toast.LENGTH_LONG).show();
            return;
        }
        JSONArray st = o.optJSONArray("steps");
        if (st == null) {
            Toast.makeText(this, "这不是脚本包，里面没有脚本列表（steps）", Toast.LENGTH_LONG).show();
            return;
        }
        int knownCnt = 0;
        int unknownCnt = 0;
        for (int i = 0; i < st.length(); i++) {
            JSONObject one = st.optJSONObject(i);
            if (one == null) continue;
            ScriptStore.normalizeStep(one);
            if (ScriptStore.isKnownType(one.optString("type"))) knownCnt++;
            else unknownCnt++;
        }

        File f = saveZdsFile(o, srcName);
        if (f == null) {
            Toast.makeText(this, "保存失败，写不进脚本目录", Toast.LENGTH_LONG).show();
            return;
        }
        final String fn = f.getName();
        final JSONObject fo = o;
        final JSONArray fst = st;
        logMsg("已导入脚本包：" + f.getAbsolutePath() + "（" + st.length() + " 条）");
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("脚本已导入")
                .setMessage("文件：" + fn + "\n脚本条数：" + st.length() + " 条"
                        + (unknownCnt == 0 ? "（类型全部识别）" : "（其中 " + unknownCnt + " 条类型写法不认识，已按原文保留）")
                        + "\n保存位置：" + f.getParentFile().getAbsolutePath()
                        + "\n\n已经放进脚本列表，要不要马上载入？")
                .setNeutralButton("查看内容", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { showScriptText(fn, fo, fst); }
                })
                .setPositiveButton("立即载入", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { loadScriptFile(fn); setPanel(true); }
                })
                .setNegativeButton("先放着", null)
                .show();
    }

    /** 存一份脚本到脚本目录，重名自动加序号 */
    private File saveZdsFile(JSONObject o, String srcName) {
        String name = srcName == null ? "" : srcName.trim();
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (name.toLowerCase().endsWith(".zdpk")) name = name.substring(0, name.length() - 5);
        if (!name.endsWith(".zds")) {
            if (name.length() == 0 || name.equals("zds")) {
                name = "导入_" + new SimpleDateFormat("MMdd_HHmm", Locale.CHINA).format(new Date()) + ".zds";
            } else {
                name = name + ".zds";
            }
        }
        File dir = scriptDir();
        File f = new File(dir, name);
        byte[] body;
        try {
            String txt = ScriptStore.toOriginalText(o);
            if (uiFlag("safe_pack", true)) txt = ScriptStore.wrapPack(txt);
            body = txt.getBytes("UTF-8");
        } catch (Exception e) { return null; }
        if (f.exists() && sameBytes(f, body)) return f;   // 同名同内容：直接复用，不造 guhuo(2).zds
        if (f.exists()) {
            String base = name.substring(0, name.length() - 4);
            for (int k = 2; k < 100; k++) {
                File t = new File(dir, base + "(" + k + ").zds");
                if (!t.exists()) { f = t; break; }
            }
            if (f.exists()) {
                Toast.makeText(this, "已有同名脚本且内容不同，本次另存为新文件", Toast.LENGTH_SHORT).show();
                return null;
            }
        }
        try {
            java.io.FileOutputStream out = new java.io.FileOutputStream(f);
            out.write(body);
            out.close();
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    /** 目标文件内容是否和即将写入的完全一样 */
    private boolean sameBytes(File f, byte[] b) {
        try {
            if (f.length() != b.length) return false;
            java.io.FileInputStream fin = new java.io.FileInputStream(f);
            byte[] old = readAllBytes(fin);
            fin.close();
            if (old == null || old.length != b.length) return false;
            for (int i = 0; i < b.length; i++) if (old[i] != b[i]) return false;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 原版「自动浏览器」的 .zds 是「一行一个 JSON」的中文格式，这里转成 App 结构 */
    private JSONObject parseLineZds(String txt) {
        String[] lines = txt.split("\r?\n");
        JSONArray arr = new JSONArray();
        int gDelay = 1500;
        int gLoop = 1;
        JSONObject gVars = null;
        int got = 0;
        for (int i = 0; i < lines.length; i++) {
            String ln = lines[i].trim();
            if (ln.length() == 0) continue;
            if (ln.indexOf("{") != 0) return null;
            JSONObject src;
            try { src = new JSONObject(ln); } catch (Exception e) { return null; }
            String ct = src.optString("脚本类型", src.optString("类型", ""));
            if (ct.length() == 0) return null;
            if (ct.equals("全局变量") || ct.equals("全局设置") || ct.equals("全局")) {
                if (src.has("执行延迟")) {
                    int d = src.optInt("执行延迟", 1500);
                    String unit = src.optString("时间单位", "毫秒");
                    if (unit.indexOf("秒") >= 0 && unit.indexOf("毫秒") < 0) d = d * 1000;
                    gDelay = d;
                }
                if (src.has("循环次数")) gLoop = src.optInt("循环次数", 1);
                JSONObject vars = src.optJSONObject("全局变量");
                if (vars == null) vars = src.optJSONObject("vars");
                if (vars != null && vars.length() > 0) gVars = vars;
                continue;
            }
            JSONObject st = srcToStep(src, ct);
            if (st != null) {
                arr.put(st);
                got++;
            }
        }
        if (got == 0) return null;
        JSONObject out = new JSONObject();
        try {
            out.put("steps", arr);
            out.put("delay", gDelay);
            out.put("loop", gLoop);
            if (gVars != null) out.put("vars", gVars);
        } catch (Exception ignored) { }
        return out;
    }

    /** 把原版的一行中文脚本，翻译成 App 认的步骤对象 */
    private JSONObject srcToStep(JSONObject src, String ct) {
        String type = ScriptStore.normalizeType(ct);
        if (type.length() == 0) return null;
        JSONObject s = ScriptStore.newStep(type);
        try {
            if (src.has("重复次数")) s.put("repeat", src.optInt("重复次数", 0));
            if (src.has("限制次数")) s.put("limit", src.optInt("限制次数", 0));
            String tx = src.optString("点击文字", "");
            if (tx.length() == 0) tx = src.optString("文字", "");
            if (tx.length() > 0) {
                s.put("param", tx);
                s.put("text_clicked", tx);
            }
            StringBuilder inputs = new StringBuilder();
            for (int k = 1; k <= 9; k++) {
                String v = src.optString("输入框" + k, "");
                if (v.length() > 0) {
                    if (inputs.length() > 0) inputs.append("\n");
                    inputs.append(v);
                }
            }
            if (inputs.length() == 0) {
                String one = src.optString("输入框", src.optString("输入内容", ""));
                if (one.length() > 0) inputs.append(one);
            }
            if (inputs.length() > 0) {
                s.put("inputlist", inputs.toString());
                s.put("param", inputs.toString());
            }
            String btn = src.optString("按钮文字", src.optString("按钮", ""));
            if (btn.length() > 0) {
                s.put("btn", btn);
                s.put("but_str", btn);
            }
            String any = src.optString("参数", "");
            if (any.length() > 0) s.put("param", any);
            if (ScriptStore.T_GOTO.equals(type) || ScriptStore.T_NEW_WINDOW.equals(type)) {
                String url = src.optString("网址", src.optString("进入网址", ""));
                if (url.length() > 0) s.put("param", url);
            }
            String w = src.optString("出现文字", src.optString("等待文字", ""));
            if (w.length() > 0) s.put("wait", w);
            String bf = src.optString("前置文", src.optString("前置文字", ""));
            if (bf.length() > 0) s.put("before", bf);
            String af = src.optString("后置文", src.optString("后置文字", ""));
            if (af.length() > 0) s.put("after", af);
            if (src.has("是否精确")) s.put("exact", src.optBoolean("是否精确", false));
            if (src.has("精确匹配")) s.put("exact", src.optBoolean("精确匹配", false));
            int idx = src.optInt("多个筛选", 0);
            if (idx > 0) s.put("index", idx);
            int dly = src.optInt("单独延迟", 0);
            if (dly <= 0) dly = src.optInt("延迟", 0);
            if (dly > 0) s.put("delay", dly);
            if (ScriptStore.T_SLEEP.equals(type)) {
                String ms = src.optString("延时", src.optString("毫秒", src.optString("param", "")));
                int v = 0;
                try { v = Integer.parseInt(ms.trim()); } catch (Exception ignored) { }
                if (v > 0) {
                    s.put("delay", v);
                    s.put("param", String.valueOf(v));
                }
            }
            ScriptStore.normalizeStep(s);
        } catch (Exception ignored) { }
        return s;
    }

    /** 处理 .zdpk（其实是个 zip）：里面的明文 .zds 直接导入，加密的 .enc2 说明清楚 */
    private void importZip(byte[] raw, String nm) {
        java.util.List<String> added = new java.util.ArrayList<String>();
        String firstScript = null;
        int encCnt = 0;
        int badCnt = 0;
        File keep = null;
        try {
            java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(raw));
            java.util.zip.ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                String en = e.getName();
                if (en.endsWith("/")) continue;
                String low = en.toLowerCase();
                if (low.endsWith(".enc2")) { encCnt++; continue; }
                if (low.endsWith(".zds")) {
                    String t = new String(readEntryBytes(zin), "UTF-8");
                    JSONObject o = parseLineZds(t);
                    if (o == null) {
                        try { o = new JSONObject(t); } catch (Exception ignored) { o = null; }
                    }
                    JSONArray st = o == null ? null : o.optJSONArray("steps");
                    if (st == null) { badCnt++; continue; }
                    for (int i = 0; i < st.length(); i++) {
                        JSONObject one = st.optJSONObject(i);
                        if (one != null) ScriptStore.normalizeStep(one);
                    }
                    String base = en.substring(en.lastIndexOf('/') + 1);
                    File f = saveZdsFile(o, base);
                    if (f != null) {
                        added.add(f.getName());
                        if (firstScript == null) { firstScript = f.getName(); }
                    }
                }
            }
            zin.close();
        } catch (Exception e) {
            Toast.makeText(this, "解包失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }

        if (!added.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < added.size() && i < 6; i++) {
                if (i > 0) sb.append("、");
                sb.append(added.get(i));
            }
            if (added.size() > 6) sb.append(" 等 ").append(added.size()).append(" 个");
            final String loadName = firstScript;
            logMsg("已从脚本包导入 " + added.size() + " 个脚本：" + sb);
            new AlertDialog.Builder(this, R.style.ABDialog)
                    .setTitle("脚本包已导入")
                    .setMessage("包：" + (nm == null ? "脚本包" : nm) + "\n"
                            + "导入脚本：" + added.size() + " 个（" + sb + "）\n"
                            + "保存位置：" + scriptDir().getAbsolutePath()
                            + (encCnt > 0 ? "\n\n另有 " + encCnt + " 个加密条目（.enc2）读不了，已跳过。" : "")
                            + "\n\n要不要马上载入第一个？")
                    .setPositiveButton("载入第一个", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { loadScriptFile(loadName); setPanel(true); }
                    })
                    .setNegativeButton("先放着", null)
                    .show();
            return;
        }

        keep = saveRawFile(raw, nm);
        if (encCnt > 0) {
            new AlertDialog.Builder(this, R.style.ABDialog)
                    .setTitle("这是加密的脚本包（.zdpk）")
                    .setMessage("包里 " + encCnt + " 个文件都是 .enc2 加密格式，密钥在原版 App 里面，当前版本解不开。\n\n"
                            + "可行的办法：\n1. 在原版「自动浏览器」里打开这个包，把脚本另存成 .zds 再发过来；\n"
                            + "2. 或者让发你的人直接导出 .zds（现在这版能直接读原版那种「一行一个中文」的 .zds）。\n\n"
                            + (keep != null ? "原包已经原样留在：" + keep.getAbsolutePath() : ""))
                    .setPositiveButton("知道了", null)
                    .show();
            return;
        }
        Toast.makeText(this, "这个压缩包里没有找到 .zds 脚本", Toast.LENGTH_LONG).show();
    }

    /** 原包留一份在脚本目录，不丢 */
    private File saveRawFile(byte[] raw, String nm) {
        String name = nm == null ? "脚本包" : nm.trim();
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (!name.toLowerCase().endsWith(".zdpk")) name = name + ".zdpk";
        File dir = scriptDir();
        File f = new File(dir, name);
        if (f.exists() && sameBytes(f, raw)) return f;   // 同名同内容：直接复用，不造 yeqiu(2).zdpk
        try {
            java.io.FileOutputStream out = new java.io.FileOutputStream(f);
            out.write(raw);
            out.close();
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    /** 把脚本包内容摊开给人看：几条、每步什么类型、参数是什么 */
    private void showScriptText(String fn, JSONObject o, JSONArray st) {
        StringBuilder sb = new StringBuilder();
        sb.append("文件：").append(fn).append("\n");
        sb.append("执行延迟：").append(toMs(o.optInt("delay", 1500))).append(" 毫秒");
        sb.append("    循环次数：").append(o.optInt("loop", 1)).append("\n\n");
        int n = st.length();
        for (int i = 0; i < n; i++) {
            JSONObject it = st.optJSONObject(i);
            if (it == null) continue;
            String type = it.optString("type", "");
            sb.append(i + 1).append(". ").append(ScriptStore.labelOf(type));
            String pr = it.optString("param", "");
            if (pr.length() > 0) sb.append("  →  ").append(pr);
            sb.append("\n");
            String before = it.optString("before", "");
            String after = it.optString("after", "");
            if (before.length() > 0) sb.append("     前置：").append(before).append("\n");
            if (after.length() > 0) sb.append("     后置：").append(after).append("\n");
            int idx = it.optInt("index", 0);
            if (idx != 0) sb.append("     第 ").append(idx).append(" 个匹配\n");
            if (it.optBoolean("exact", false)) sb.append("     完全匹配：是\n");
            int dly = it.optInt("delay", 0);
            if (dly > 0) sb.append("     单独延迟：").append(dly).append(" 毫秒\n");
        }
        if (n == 0) sb.append("（这个脚本包里没有任何步骤）");

        TextView tv = new TextView(this);
        tv.setText(sb.toString());
        tv.setTextSize(12f);
        tv.setTextColor(0xFFDDE3EA);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(10), dp(8), dp(10), dp(8));
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(tv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(340));
        sv.setLayoutParams(lp);
        showDark("脚本内容 · " + fn, sv, "关闭", null);
    }

    /** 分享脚本包：读取浏览器目录里已经保存的 .zds 文件，整个文件发给对方 */
    private void shareScript() {
        try {
            String name = getSharedPreferences("ab_ui", 0).getString("script_name", "");
            File f;
            if (name.length() == 0) {
                name = "脚本_" + new SimpleDateFormat("MMdd_HHmm", Locale.CHINA).format(new Date()) + ".zds";
                f = new File(scriptDir(), name);
                writeScript(f);
            } else {
                f = new File(scriptDir(), name.endsWith(".zds") ? name : name + ".zds");
                if (!f.exists() || f.length() == 0) writeScript(f);
            }

            Intent it = new Intent(Intent.ACTION_SEND);
            it.setType("application/octet-stream");
            it.putExtra(Intent.EXTRA_STREAM, ZdsProvider.shareUri(f.getName()));
            it.putExtra(Intent.EXTRA_SUBJECT, "自动浏览器Pro 脚本包 " + f.getName());
            it.putExtra("android.intent.extra.STREAM_NAME", f.getName());
            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(it, "分享脚本包 " + f.getName() + "（文件）"));
            logMsg("已分享脚本包文件：" + f.getAbsolutePath() + "（" + f.length() + " 字节）");
        } catch (Exception e) {
            Toast.makeText(this, "分享失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** 脚本商城：本地脚本一览（离线版，可分享/导入） */
    private void scriptMarket() {
        File[] fs = scriptDir().listFiles();
        final java.util.List<String> names = new ArrayList<String>();
        if (fs != null) for (File f : fs) if (f.getName().endsWith(".zds")) names.add(f.getName());
        if (names.isEmpty()) {
            new AlertDialog.Builder(this, R.style.ABDialog).setTitle("脚本商城")
                    .setMessage("本地还没有脚本。先把脚本「保存」，或从别人分享的脚本包粘贴导入，就会出现在这里。")
                    .setPositiveButton("导入文件", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { importPickZds(); }
                    })
                    .setNeutralButton("粘贴导入", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { pasteScript(); }
                    })
                    .setNegativeButton("关闭", null).show();
            return;
        }
        new AlertDialog.Builder(this, R.style.ABDialog).setTitle("脚本商城 · 本地已保存")
                .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        loadScriptFile(names.get(which));
                        Toast.makeText(MainActivity.this, "已导入 " + names.get(which), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("粘贴导入", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { pasteScript(); }
                })
                .show();
    }

    /** 预置标识按用途分组，卡片里分段展示 */
    private String uaGroup(int i) {
        String n = UA_PRESETS[i][0];
        if (n.startsWith("Windows") || n.startsWith("Mac") || n.startsWith("Linux")) return "桌面端";
        if (n.contains("蜘蛛") || n.startsWith("curl") || n.startsWith("Python")) return "爬虫 / 命令行";
        if (n.startsWith("TV")) return "电视盒子";
        if (n.startsWith("微信") || n.contains("QQ") || n.contains("抖音") || n.contains("百度 App")) return "应用内浏览器";
        return "移动端";
    }

    private void uaDialog() {
        final int cur = getSharedPreferences("ab_ui", 0).getInt("ua", 0);
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int cw = Math.min(dm.widthPixels - dp(24), dp(440));
        int maxH = (int) (dm.heightPixels * 0.60f);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF191E24, 0xFF323A45, 14));

        /* 头：标题 + 当前标识 */
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(16), dp(12), dp(16), dp(8));
        TextView title = new TextView(this);
        title.setText("浏览器标识");
        title.setTextSize(15);
        title.setTextColor(0xFFFFFFFF);
        try { title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD); } catch (Throwable ignored) { }
        head.addView(title);
        TextView sub = new TextView(this);
        sub.setText("当前：" + uaModeName() + "　·　点按切换 · 长按修改另存");
        sub.setTextSize(11f);
        sub.setTextColor(0xFF8FA3BF);
        sub.setPadding(0, dp(3), 0, 0);
        head.addView(sub);
        final TextView smart = new TextView(this);
        smart.setTextSize(11.5f);
        smart.setPadding(0, dp(6), 0, 0);
        final Runnable smartPaint = new Runnable() {
            public void run() {
                boolean on = getSharedPreferences("ab_ui", 0).getBoolean("ua_smart", false);
                smart.setText(on ? "智能标识：已开启（按网站自动换标识，点我关闭）"
                        : "智能标识：已关闭（按网站自动换标识，点我开启）");
                smart.setTextColor(on ? 0xFF9FD8A4 : 0xFF8FA3BF);
            }
        };
        smartPaint.run();
        smart.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean on = !getSharedPreferences("ab_ui", 0).getBoolean("ua_smart", false);
                getSharedPreferences("ab_ui", 0).edit().putBoolean("ua_smart", on).apply();
                smartUaHost = "";
                smartPaint.run();
                Toast.makeText(MainActivity.this, on ? "已开启：打开不同网站自动用对应标识" : "已关闭：固定使用你选的标识", Toast.LENGTH_SHORT).show();
            }
        });
        head.addView(smart);
        card.addView(head);

        View div0 = new View(this);
        div0.setBackgroundColor(0xFF2A313B);
        card.addView(div0, new LinearLayout.LayoutParams(-1, 1));

        /* 列表：分组 + 两行卡片 */
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        java.util.ArrayList<Integer> order = new java.util.ArrayList<Integer>();
        if (cur >= 0 && cur < UA_PRESETS.length && cur != 3) order.add(cur);
        if (cur != 0) order.add(0);
        for (int i = 1; i < UA_PRESETS.length; i++) {
            if (i == 3 || i == cur) continue;
            order.add(i);
        }
        String lastGroup = "";
        for (int oi = 0; oi < order.size(); oi++) {
            int i = order.get(oi);
            if (i != 0 && (UA_PRESETS[i][0] == null || UA_PRESETS[i][0].length() == 0)) continue;
            String g = (i == 0 || i == cur) ? "默认与当前" : uaGroup(i);
            if (!g.equals(lastGroup)) {
                lastGroup = g;
                TextView gh = new TextView(this);
                gh.setText(g);
                gh.setTextSize(11f);
                gh.setTextColor(0xFF7E93C9);
                gh.setPadding(dp(16), dp(10), dp(16), dp(4));
                list.addView(gh);
            }
            final int mode = i;
            final boolean sel = (i == cur);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(12), dp(8));
            row.setMinimumHeight(dp(64));
            row.setBackgroundDrawable(roundBox(sel ? 0xFF3E5C86 : 0xFF34495E,
                    sel ? 0xFF9CC0FF : 0xFF7193C4, dp(16)));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.leftMargin = dp(12);
            rowLp.rightMargin = dp(12);
            rowLp.bottomMargin = dp(8);
            row.setLayoutParams(rowLp);

            TextView badge = new TextView(this);
            badge.setText(sel ? "✓" : String.valueOf(oi + 1));
            badge.setTextSize(12f);
            badge.setTextColor(0xFFFFFFFF);
            badge.setGravity(Gravity.CENTER);
            badge.setBackgroundDrawable(roundBox(sel ? 0xFF43C08A : 0xFF5795F2, 0, dp(18)));
            row.addView(badge, new LinearLayout.LayoutParams(dp(36), dp(36)));

            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(12), 0, dp(6), 0);
            TextView nm = new TextView(this);
            nm.setText((sel ? "✓ " : "") + (i == 0 ? "默认（手机系统标识）" : UA_PRESETS[i][0]));
            nm.setTextSize(13.5f);
            nm.setTextColor(sel ? 0xFFDCE9FF : 0xFFF4F7FC);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (sel) try { nm.setTypeface(nm.getTypeface(), android.graphics.Typeface.BOLD); } catch (Throwable ignored) { }
            body.addView(nm, new LinearLayout.LayoutParams(-1, -2));

            TextView sb = new TextView(this);
            String ua = i == 0 ? "跟随手机系统默认标识" : UA_PRESETS[i][0].length() == 0 ? "自定义标识" : UA_PRESETS[i][1];
            sb.setText(g + " · " + ua);
            sb.setTextSize(10.5f);
            sb.setTextColor(0xFFB9C9DD);
            sb.setSingleLine(true);
            sb.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sb.setPadding(0, dp(3), 0, 0);
            body.addView(sb, new LinearLayout.LayoutParams(-1, -2));
            row.addView(body, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView arrow = new TextView(this);
            arrow.setText("›");
            arrow.setTextSize(24f);
            arrow.setTextColor(0xFFB9D6FF);
            arrow.setGravity(Gravity.CENTER);
            row.addView(arrow, new LinearLayout.LayoutParams(dp(24), dp(40)));

            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { dlg.dismiss(); } catch (Throwable ignored) { }
                    setUaMode(mode, false);
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    uaPresetOps(mode);
                    return true;
                }
            });
            list.addView(row);
        }
        ScrollView sv = new ScrollView(this);
        sv.setFadingEdgeLength(0);
        sv.addView(list);
        card.addView(sv, new LinearLayout.LayoutParams(-1, maxH));

        /* 底部操作 */
        View div1 = new View(this);
        div1.setBackgroundColor(0xFF2A313B);
        card.addView(div1, new LinearLayout.LayoutParams(-1, 1));
        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        ops.setGravity(Gravity.CENTER_VERTICAL);
        ops.setPadding(dp(12), dp(8), dp(12), dp(8));
        TextView center = new TextView(this);
        center.setText("标识中心");
        center.setTextSize(13f);
        center.setTextColor(0xFF9CC0FF);
        center.setGravity(Gravity.CENTER);
        center.setPadding(dp(8), dp(8), dp(8), dp(8));
        center.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { try { dlg.dismiss(); } catch (Throwable ignored) { } uaCenterDialog(); }
        });
        ops.addView(center, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView custom = new TextView(this);
        custom.setText("自定义标识…");
        custom.setTextSize(13f);
        custom.setTextColor(0xFF9CC0FF);
        custom.setGravity(Gravity.CENTER);
        custom.setPadding(dp(8), dp(8), dp(8), dp(8));
        custom.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { try { dlg.dismiss(); } catch (Throwable ignored) { } customUaDialog(); }
        });
        ops.addView(custom, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView mine = new TextView(this);
        mine.setText("我的标识（" + presetSavedCount() + "）");
        mine.setTextSize(13f);
        mine.setTextColor(0xFF9CC0FF);
        mine.setGravity(Gravity.CENTER);
        mine.setPadding(dp(8), dp(8), dp(8), dp(8));
        mine.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { try { dlg.dismiss(); } catch (Throwable ignored) { } showMyUas(); }
        });
        ops.addView(mine, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(ops);

        dlg.setContentView(card, new LinearLayout.LayoutParams(cw, -2));
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            android.view.WindowManager.LayoutParams lp = win.getAttributes();
            lp.dimAmount = 0.45f;
            win.setAttributes(lp);
            win.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        dlg.setCanceledOnTouchOutside(true);
        try { if (!isFinishing() && !isDestroyed()) dlg.show(); }
        catch (Throwable t) { logMsg("（标识）弹窗失败：" + t); }
    }

    /* ================= 标识中心：分配策略、标识库、全窗不重复检查 ================= */

    private String uaPolicyName() {
        int p = uaPolicy();
        if (p == UA_POLICY_RANDOM) return "随机";
        if (p == UA_POLICY_FAMILY) return "指定族群";
        return "轮转";
    }

    private TextView uaPill(String text, boolean on) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(11.5f);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(dp(12), dp(6), dp(12), dp(6));
        t.setTextColor(on ? 0xFFFFFFFF : 0xFFC9D3DF);
        t.setBackgroundDrawable(on ? roundBox(0xFF3D7BFF, 0xFF6FA8F5, dp(15))
                : roundBox(0xFF232A33, 0xFF394250, dp(15)));
        return t;
    }

    private int uaOwnCount() {
        int n = 0;
        ensureUaSlots();
        for (int i = 0; i < winStore.uas.size(); i++) if (winStore.uas.get(i).length() > 0) n++;
        return n;
    }

    /** 窗口实际生效的 UA：有独立标识用独立标识，空串才跟随全局 */
    private String effectiveUa(int idx) {
        ensureUaSlots();
        if (idx < 0 || idx >= winStore.uas.size()) return resolvedUa(null);
        String u = winStore.uas.get(idx);
        return u == null || u.length() == 0 ? resolvedUa(null) : u;
    }

    /** 重复统计按“实际生效 UA”算：空标识窗口跟随全局，也算进整窗去重，不能漏报 */
    private int uaDuplicateCount() {
        ensureUaSlots();
        int dup = 0;
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        for (int i = 0; i < winStore.urls.size(); i++) {
            String u = effectiveUa(i);
            if (u == null || u.length() == 0) continue;
            if (!seen.add(u.toLowerCase())) dup++;
        }
        return dup;
    }

    /**
     * 4.16.0 全窗标识收口：空标识 / 与实际生效 UA 重复的窗口都补成独立标识。
     * 锁定窗口只在“空标识”时补（空标识没有可锁定的值），有值的锁定窗口保持不动。
     * reloadCurrent 为 true 时刷新当前窗口页面，让新 UA 立即生效。
     */
    private int fillUniqueUa(boolean reloadCurrent) {
        ensureUaSlots();
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        int fixed = 0;
        for (int i = 0; i < winStore.urls.size(); i++) {
            String own = winStore.uas.get(i);
            String u = own == null || own.length() == 0 ? resolvedUa(null) : own;
            boolean empty = own == null || own.length() == 0;
            boolean bad = empty || u == null || u.length() == 0 || seen.contains(u.toLowerCase());
            if (bad && (!uaLocked(i) || empty)) {
                String nu = nextUniqueUa();
                winStore.uas.set(i, nu);
                winStore.uaLocks.set(i, Boolean.FALSE);
                fixed++;
                WebView vw = i < winStore.webs.size() ? winStore.webs.get(i) : null;
                if (vw != null) {
                    applyWinUa(i, vw);
                    if (reloadCurrent && vw == web) { try { vw.reload(); } catch (Throwable ignored) { } }
                }
                u = nu;
            }
            if (u != null && u.length() > 0) seen.add(u.toLowerCase());
        }
        return fixed;
    }

    /** 给所有空标识/重复标识的窗口补一个唯一标识 */
    private void dedupeAllUa() {
        int fixed = fillUniqueUa(true);
        Toast.makeText(this, fixed > 0 ? "已补齐 " + fixed + " 个窗口的独立标识" : "所有窗口标识都已经不重复",
                Toast.LENGTH_SHORT).show();
        logMsg("（标识中心）补齐不重复：" + fixed + " 个");
    }

    /** 身份包总览：每窗一套 UA + 屏幕/DPR/CPU/内存/GPU，可一键重刷 */
    private void fpCenterDialog() {
        ensureUaSlots();
        StringBuilder sb = new StringBuilder();
        sb.append("每窗一套独立身份，网站看到的不只是 UA。\n")
          .append("窗口 ").append(winStore.urls.size()).append(" 个 · 身份包 ").append(fpReadyCount())
          .append(" 套 · 参数重复 ").append(fpDuplicateCount()).append(" 个\n")
          .append("锁定标识的窗口，整套设备参数也一起锁定。\n\n");
        int shown = Math.min(winStore.urls.size(), 30);
        for (int i = 0; i < shown; i++) {
            sb.append(i == tabCur ? "▶ " : "  ").append("第 ").append(i + 1).append("窗 · ")
              .append(cut(uaShortLabel(i), 12)).append(uaLocked(i) ? " · 锁定" : "").append("\n    ")
              .append(fpDetail(i)).append("\n");
        }
        if (winStore.urls.size() > shown) sb.append("…… 另有 ").append(winStore.urls.size() - shown).append(" 个窗口\n");
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("每窗完整身份包")
                .setMessage(sb.toString())
                .setPositiveButton("重刷全部", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { refreshAllFp(); }
                })
                .setNeutralButton("只看当前窗", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Toast.makeText(MainActivity.this, "第 " + (tabCur + 1) + " 窗：" + fpDetail(tabCur),
                                Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    /** 4.17.0：UA 归到品牌，用于标识中心核对 141 窗品牌覆盖 */
    private String brandOfUa(String ua) {
        if (ua == null || ua.length() == 0) return "全局";
        if (ua.contains("UCBrowser")) return "UC";
        if (ua.contains("Quark")) return "夸克";
        if (ua.contains("baidubrowser") || ua.contains("T7/") || ua.contains("SearchCraft")) return "百度";
        if (ua.contains("MQQBrowser") || ua.contains(" QQ/")) return "QQ";
        if (ua.contains("MicroMessenger") || ua.contains("WeChat")) return "微信";
        if (ua.contains("SogouMobileBrowser")) return "搜狗";
        if (ua.contains("2345Browser")) return "2345";
        if (ua.contains("OPR/")) return "Opera";
        if (ua.contains("Brave/")) return "Brave";
        if (ua.contains("Vivaldi/")) return "Vivaldi";
        if (ua.contains("MZBrowser")) return "魅族";
        if (ua.contains("NubiaBrowser")) return "努比亚";
        if (ua.contains("RedMagic")) return "红魔";
        if (ua.contains("SamsungBrowser")) return "三星";
        if (ua.contains("HuaweiBrowser") || ua.contains("HarmonyOS")) return "华为";
        if (ua.contains("MiuiBrowser")) return "小米";
        if (ua.contains("HeyTapBrowser")) return "OPPO";
        if (ua.contains("VivoBrowser")) return "vivo";
        if (ua.contains("HonorBrowser")) return "荣耀";
        if (ua.contains("Firefox")) return "Firefox";
        if (ua.contains("Edg")) return "Edge";
        if (ua.contains("360 Aphone")) return "360";
        if (ua.contains("Chrome/")) return "Chrome";
        if (ua.contains("Safari/")) return "Safari";
        return "其它";
    }

    private String brandStatsLine() {
        java.util.LinkedHashMap<String, Integer> cnt = new java.util.LinkedHashMap<String, Integer>();
        for (int i = 0; i < winStore.size(); i++) {
            String b = brandOfUa(effectiveUa(i));
            Integer n = cnt.get(b);
            cnt.put(b, Integer.valueOf(n == null ? 1 : n.intValue() + 1));
        }
        StringBuilder sb = new StringBuilder("品牌：");
        for (int i = 0; i < IdentityPool.PRIORITY.length; i++) {
            String b = IdentityPool.PRIORITY[i];
            Integer n = cnt.get(b);
            if (i > 0) sb.append(" · ");
            sb.append(b).append(' ').append(n == null ? 0 : n.intValue());
        }
        sb.append(" · 族群 ").append(cnt.size()).append(" 个");
        return sb.toString();
    }

    private void uaCenterDialog() {
        uaCenterDialog(0);
    }

    /** 4.16.0：标识中心按页展示，窗口再多也能逐窗换标识，不截断在前 40 个 */
    private void uaCenterDialog(final int page) {
        ensureUaSlots();
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int cw = Math.min(dm.widthPixels - dp(24), dp(460));
        int ch = (int) (dm.heightPixels * 0.78f);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF191E24, 0xFF323A45, 14));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(16), dp(13), dp(16), dp(8));
        TextView title = new TextView(this);
        title.setText("标识中心");
        title.setTextSize(15.5f);
        title.setTextColor(0xFFFFFFFF);
        try { title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD); } catch (Throwable ignored) { }
        head.addView(title);
        TextView sub = new TextView(this);
        sub.setText("内置 " + UA_PRESETS.length + " 条 + 无限合成 · 可自动分配 " + uaPoolCount() + " 条 · "
                + winStore.urls.size() + " 个窗口（独立 " + uaOwnCount() + "，重复 " + uaDuplicateCount() + "）\n"
                + "完整身份包 " + fpReadyCount() + "/" + winStore.urls.size()
                + "（设备参数重复 " + fpDuplicateCount() + "）\n"
                + brandStatsLine());
        sub.setTextSize(10.5f);
        sub.setTextColor(0xFF8FA3BF);
        sub.setPadding(0, dp(3), 0, 0);
        head.addView(sub);
        card.addView(head);

        View div0 = new View(this);
        div0.setBackgroundColor(0xFF2A313B);
        card.addView(div0, new LinearLayout.LayoutParams(-1, 1));

        ScrollView sv = new ScrollView(this);
        sv.setFadingEdgeLength(0);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(8), dp(14), dp(10));
        sv.addView(body, new LinearLayout.LayoutParams(-1, -2));

        TextView ph = new TextView(this);
        ph.setText("新窗口分配策略 · 当前：" + uaPolicyName() + (uaPolicy() == UA_POLICY_FAMILY ? "（" + uaFamily() + "）" : ""));
        ph.setTextSize(11.5f);
        ph.setTextColor(0xFF9CC0FF);
        ph.setPadding(0, dp(2), 0, dp(6));
        body.addView(ph);

        LinearLayout prow = new LinearLayout(this);
        prow.setOrientation(LinearLayout.HORIZONTAL);
        String[] pn = { "轮转", "随机", "指定族群" };
        for (int p = 0; p < pn.length; p++) {
            final int pp = p;
            TextView pill = uaPill(pn[p], uaPolicy() == p);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = dp(6);
            pill.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    setUaPolicy(pp);
                    Toast.makeText(MainActivity.this, "新窗口标识改为：" + pn[pp], Toast.LENGTH_SHORT).show();
                    dlg.dismiss();
                    uaCenterDialog();
                }
            });
            prow.addView(pill, lp);
        }
        body.addView(prow);

        TextView fh = new TextView(this);
        fh.setText("指定族群（族内仍逐窗不重复）");
        fh.setTextSize(10.5f);
        fh.setTextColor(0xFF7C8695);
        fh.setPadding(0, dp(10), 0, dp(5));
        body.addView(fh);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout frow = new LinearLayout(this);
        frow.setOrientation(LinearLayout.HORIZONTAL);
        for (int fi = 0; fi < UA_FAMILIES.length; fi++) {
            final String fam = UA_FAMILIES[fi];
            TextView pill = uaPill(fam, fam.equals(uaFamily()) && uaPolicy() == UA_POLICY_FAMILY);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(6);
            pill.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    getSharedPreferences("ab_ui", 0).edit().putString("ua_family", fam)
                            .putInt("ua_policy", "自动".equals(fam) ? UA_POLICY_ROTATE : UA_POLICY_FAMILY).apply();
                    Toast.makeText(MainActivity.this, "新窗口标识族群：" + fam, Toast.LENGTH_SHORT).show();
                    dlg.dismiss();
                    uaCenterDialog();
                }
            });
            frow.addView(pill, lp);
        }
        hsv.addView(frow);
        body.addView(hsv, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        ops.setPadding(0, dp(12), 0, dp(4));
        TextView fix = new TextView(this);
        fix.setText("补齐全部不重复");
        fix.setTextSize(12f);
        fix.setTextColor(0xFFFFFFFF);
        fix.setGravity(Gravity.CENTER);
        fix.setPadding(dp(8), dp(9), dp(8), dp(9));
        fix.setBackgroundDrawable(roundBox(0xFF3D7BFF, 0xFF6FA8F5, dp(9)));
        fix.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dedupeAllUa();
                dlg.dismiss();
                uaCenterDialog();
            }
        });
        ops.addView(fix, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView fp = new TextView(this);
        fp.setText("身份包");
        fp.setTextSize(12f);
        fp.setTextColor(0xFF9CC0FF);
        fp.setGravity(Gravity.CENTER);
        fp.setPadding(dp(8), dp(9), dp(8), dp(9));
        fp.setBackgroundDrawable(roundBox(0xFF232A33, 0xFF394250, dp(9)));
        fp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); fpCenterDialog(); }
        });
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, -2, 1f);
        flp.leftMargin = dp(6);
        ops.addView(fp, flp);
        TextView lib = new TextView(this);
        lib.setText("标识库");
        lib.setTextSize(12f);
        lib.setTextColor(0xFF9CC0FF);
        lib.setGravity(Gravity.CENTER);
        lib.setPadding(dp(8), dp(9), dp(8), dp(9));
        lib.setBackgroundDrawable(roundBox(0xFF232A33, 0xFF394250, dp(9)));
        lib.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String[] cats = { "全部", "浏览器", "手机系统", "应用内", "桌面端", "其他" };
                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                        .setTitle("看哪一类标识？")
                        .setItems(cats, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dd, int w) {
                                dlg.dismiss();
                                uaLibraryDialog("全部".equals(cats[w]) ? "" : cats[w]);
                            }
                        }).show();
            }
        });
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, -2, 1f);
        llp.leftMargin = dp(6);
        ops.addView(lib, llp);
        body.addView(ops);

        TextView wh = new TextView(this);
        wh.setText("当前窗口 · 点一下换一个不重复标识");
        wh.setTextSize(10.5f);
        wh.setTextColor(0xFF9CC0FF);
        wh.setPadding(0, dp(12), 0, dp(4));
        body.addView(wh);

        int totalWin = winStore.urls.size();
        int pageSize = 40;
        int pages = Math.max(1, (totalWin + pageSize - 1) / pageSize);
        final int pg = Math.max(0, Math.min(page, pages - 1));
        int start = pg * pageSize;
        int end = Math.min(totalWin, start + pageSize);
        for (int i = start; i < end; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(7), dp(8), dp(7));
            row.setBackgroundDrawable(roundBox(i == tabCur ? 0xFF2D4361 : 0xFF232A33,
                    i == tabCur ? 0xFF5E8DFF : 0xFF394250, dp(9)));
            TextView no = new TextView(this);
            no.setText(String.valueOf(i + 1));
            no.setTextSize(10.5f);
            no.setTextColor(0xFFFFFFFF);
            no.setGravity(Gravity.CENTER);
            no.setBackgroundDrawable(roundBox(i == tabCur ? 0xFF3D7BFF : 0xFF4A5564, 0, dp(10)));
            row.addView(no, new LinearLayout.LayoutParams(dp(22), dp(22)));
            TextView name = new TextView(this);
            name.setText(uaShortLabel(i) + " · " + fpShort(i) + (uaLocked(i) ? " · 锁定" : ""));
            name.setTextSize(11.5f);
            name.setTextColor(i == tabCur ? 0xFFDCE9FF : 0xFFE6EBF2);
            name.setSingleLine(true);
            name.setPadding(dp(8), 0, dp(4), 0);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView go = new TextView(this);
            go.setText("换 →");
            go.setTextSize(10.5f);
            go.setTextColor(0xFF9CC0FF);
            row.addView(go, new LinearLayout.LayoutParams(-2, -2));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (idx == tabCur && uaLocked(idx)) {
                        Toast.makeText(MainActivity.this, "第 " + (idx + 1) + " 窗标识已锁定，先解锁再换", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String nu = nextUniqueUa();
                    winStore.uas.set(idx, nu);
                    WebView vw = idx < winStore.webs.size() ? winStore.webs.get(idx) : null;
                    if (vw != null) {
                        applyWinUa(idx, vw);
                        if (vw == web) { try { vw.reload(); } catch (Throwable ignored) { } }
                    }
                    Toast.makeText(MainActivity.this, "第 " + (idx + 1) + " 窗已换成 " + cut(uaShortLabel(idx), 10), Toast.LENGTH_SHORT).show();
                    dlg.dismiss();
                    uaCenterDialog(pg);
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = dp(4);
            body.addView(row, rlp);
        }
        if (pages > 1) {
            LinearLayout nav = new LinearLayout(this);
            nav.setOrientation(LinearLayout.HORIZONTAL);
            nav.setGravity(Gravity.CENTER_VERTICAL);
            nav.setPadding(0, dp(6), 0, dp(2));
            TextView prev = uaPill("上一页", false);
            prev.setTextColor(pg > 0 ? 0xFFC9D3DF : 0xFF616B78);
            prev.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (pg > 0) { dlg.dismiss(); uaCenterDialog(pg - 1); }
                }
            });
            nav.addView(prev, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView info = new TextView(this);
            info.setText("第 " + (pg + 1) + "/" + pages + " 页 · 共 " + totalWin + " 窗");
            info.setTextSize(10.5f);
            info.setTextColor(0xFF9CC0FF);
            info.setGravity(Gravity.CENTER);
            nav.addView(info, new LinearLayout.LayoutParams(0, -2, 1.5f));
            TextView next = uaPill("下一页", false);
            next.setTextColor(pg + 1 < pages ? 0xFFC9D3DF : 0xFF616B78);
            next.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (pg + 1 < pages) { dlg.dismiss(); uaCenterDialog(pg + 1); }
                }
            });
            nav.addView(next, new LinearLayout.LayoutParams(0, -2, 1f));
            body.addView(nav);
        }

        card.addView(sv, new LinearLayout.LayoutParams(-1, ch - dp(112)));

        View div1 = new View(this);
        div1.setBackgroundColor(0xFF2A313B);
        card.addView(div1, new LinearLayout.LayoutParams(-1, 1));
        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.END);
        foot.setPadding(dp(12), dp(7), dp(12), dp(7));
        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextSize(12.5f);
        close.setTextColor(0xFFC9D3DF);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(20), dp(8), dp(20), dp(8));
        close.setBackgroundDrawable(roundBox(0xFF232A33, 0xFF394250, dp(15)));
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); } });
        foot.addView(close, new LinearLayout.LayoutParams(-2, -2));
        card.addView(foot);

        dlg.setContentView(card, new LinearLayout.LayoutParams(cw, ch));
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams lp = win.getAttributes();
            lp.dimAmount = 0.45f;
            win.setAttributes(lp);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        dlg.setCanceledOnTouchOutside(true);
        try { if (!isFinishing() && !isDestroyed()) dlg.show(); }
        catch (Throwable t) { logMsg("（标识中心）弹窗失败：" + t); }
    }

    /** 标识库里的一类：浏览器 / 手机系统 / 应用内 / 桌面端 / 其他 */
    private String uaCat(int i) {
        String n = UA_PRESETS[i][0];
        if (n == null || n.length() == 0) return "其他";
        if (n.startsWith("Windows") || n.startsWith("Mac") || n.startsWith("Linux") || n.startsWith("ChromeOS")) return "桌面端";
        String[] app = { "微信", "QQ", "抖音", "快手", "小红书", "支付宝", "Telegram", "LINE",
                "Facebook", "Instagram", "X（Twitter）", "Snapchat", "Pinterest", "Reddit",
                "LinkedIn", "YouTube", "Spotify", "Netflix", "Amazon", "百度 App" };
        for (String a : app) if (n.contains(a)) return "应用内";
        String[] br = { "UC", "夸克", "百度浏览器", "QQ 浏览器", "搜狗", "360", "2345", "猎豹",
                "傲游", "世界之窗", "Alook", "Via", "X 浏览器", "Firefox", "DuckDuckGo",
                "Yandex", "Opera", "Chrome", "Edge", "Safari", "三星 Internet", "Brave", "Vivaldi" };
        for (String b : br) if (n.contains(b)) return "浏览器";
        String[] ph = { "Android", "iPhone", "iPad", "华为", "小米", "OPPO", "vivo", "荣耀",
                "三星", "一加", "真我", "iQOO", "魅族", "努比亚", "红魔", "索尼", "华硕",
                "摩托罗拉", "中兴", "联想", "HarmonyOS", "鸿蒙", "智能音箱", "TV" };
        for (String p : ph) if (n.contains(p)) return "手机系统";
        return "其他";
    }

    /** 标识库列表：点一条直接给当前窗口，长按复制完整 UA */
    private void uaLibraryDialog(String cat) {
        ensureUaSlots();
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int cw = Math.min(dm.widthPixels - dp(24), dp(460));
        int ch = (int) (dm.heightPixels * 0.78f);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(roundBox(0xFF191E24, 0xFF323A45, 14));
        TextView title = new TextView(this);
        title.setText((cat.length() == 0 ? "全部" : cat) + "标识库");
        title.setTextSize(15.5f);
        title.setTextColor(0xFFFFFFFF);
        title.setPadding(dp(16), dp(13), dp(16), dp(3));
        try { title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD); } catch (Throwable ignored) { }
        card.addView(title);
        TextView sub = new TextView(this);
        sub.setText("点一条 → 直接给当前第 " + (tabCur + 1) + " 窗；长按复制完整 UA");
        sub.setTextSize(10.5f);
        sub.setTextColor(0xFF8FA3BF);
        sub.setPadding(dp(16), 0, dp(16), dp(9));
        card.addView(sub);
        View div0 = new View(this);
        div0.setBackgroundColor(0xFF2A313B);
        card.addView(div0, new LinearLayout.LayoutParams(-1, 1));

        ScrollView sv = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12), dp(8), dp(12), dp(10));
        sv.addView(body);
        int cnt = 0;
        for (int i = 0; i < UA_PRESETS.length; i++) {
            String nm = UA_PRESETS[i][0];
            if (nm == null || nm.length() == 0) continue;
            if (cat.length() > 0 && !cat.equals(uaCat(i))) continue;
            cnt++;
            final String name = nm;
            final String ua = UA_PRESETS[i][1];
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(10), dp(7), dp(10), dp(7));
            row.setBackgroundDrawable(roundBox(0xFF232A33, 0xFF394250, dp(9)));
            TextView n = new TextView(this);
            n.setText(name);
            n.setTextSize(11.5f);
            n.setTextColor(0xFFF4F7FC);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(n);
            TextView u = new TextView(this);
            u.setText(uaCat(i) + " · " + ua);
            u.setTextSize(9.5f);
            u.setTextColor(0xFFAAB8C8);
            u.setSingleLine(true);
            u.setEllipsize(android.text.TextUtils.TruncateAt.END);
            u.setPadding(0, dp(2), 0, 0);
            row.addView(u);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (winStore.urls.isEmpty()) return;
                    String nu = ua;
                    for (int j = 0; j < winStore.uas.size(); j++) {
                        if (j != tabCur && nu.equalsIgnoreCase(winStore.uas.get(j))) {
                            Toast.makeText(MainActivity.this, "这个标识已被第 " + (j + 1) + " 窗使用，"
                                    + "想不重复请用「补齐全部不重复」", Toast.LENGTH_LONG).show();
                        }
                    }
                    winStore.uas.set(tabCur, nu);
                    WebView vw = tabCur < winStore.webs.size() ? winStore.webs.get(tabCur) : null;
                    if (vw != null) {
                        applyWinUa(tabCur, vw);
                        if (vw == web) { try { vw.reload(); } catch (Throwable ignored) { } }
                    }
                    Toast.makeText(MainActivity.this, "第 " + (tabCur + 1) + " 窗已换成「" + cut(name, 18) + "」",
                            Toast.LENGTH_SHORT).show();
                    dlg.dismiss();
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) { copyToClip(ua); return true; }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = dp(4);
            body.addView(row, rlp);
        }
        if (cnt == 0) {
            TextView empty = new TextView(this);
            empty.setText("这一类还没有标识。");
            empty.setTextSize(11.5f);
            empty.setTextColor(0xFF8FA3BF);
            empty.setPadding(dp(8), dp(12), dp(8), dp(12));
            body.addView(empty);
        }
        card.addView(sv, new LinearLayout.LayoutParams(-1, ch - dp(108)));
        View div1 = new View(this);
        div1.setBackgroundColor(0xFF2A313B);
        card.addView(div1, new LinearLayout.LayoutParams(-1, 1));
        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.END);
        foot.setPadding(dp(12), dp(7), dp(12), dp(7));
        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextSize(12.5f);
        close.setTextColor(0xFFC9D3DF);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(20), dp(8), dp(20), dp(8));
        close.setBackgroundDrawable(roundBox(0xFF232A33, 0xFF394250, dp(15)));
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); } });
        foot.addView(close);
        card.addView(foot);

        dlg.setContentView(card, new LinearLayout.LayoutParams(cw, ch));
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams lp = win.getAttributes();
            lp.dimAmount = 0.45f;
            win.setAttributes(lp);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        dlg.setCanceledOnTouchOutside(true);
        try { if (!isFinishing() && !isDestroyed()) dlg.show(); }
        catch (Throwable t) { logMsg("（标识库）弹窗失败：" + t); }
    }

    /* ================= 标识：长按修改，另存到「我的标识」，内置库不动 ================= */

    private void uaPresetOps(final int mode) {
        if (mode == 0) {
            uaSaveAsMine("系统标识 副本", cleanMobileUa());
            return;
        }
        final String[] items = { "修改并另存到我的标识", "复制完整 UA" };
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle(UA_PRESETS[mode][0])
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 1) { copyToClip(UA_PRESETS[mode][1]); return; }
                        uaSaveAsMine(UA_PRESETS[mode][0] + " 副本", UA_PRESETS[mode][1]);
                    }
                }).show();
    }

    private void uaSaveAsMine(String defName, final String ua) {
        final EditText nameIn = darkInput("另存到我的标识", "名字", defName);
        final EditText uaIn = darkInput("UA 内容", "单行 UA", ua);
        uaIn.setSingleLine(false);
        uaIn.setMinLines(3);
        uaIn.setGravity(Gravity.TOP | Gravity.LEFT);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(4), dp(14), dp(4));
        TextView tip = new TextView(this);
        tip.setText("改完会作为新条目存进「我的标识」，内置标识库不会被改动。");
        tip.setTextSize(11.5f);
        tip.setTextColor(0xFF93A0AF);
        box.addView(tip);
        box.addView(nameIn);
        box.addView(uaIn, new LinearLayout.LayoutParams(-1, dp(110)));
        showDark("修改并另存", box, "保存并打开我的标识", new Runnable() {
            public void run() {
                String err = validateUa(uaIn.getText().toString());
                if (err != null) {
                    Toast.makeText(MainActivity.this, "保存失败：" + err, Toast.LENGTH_LONG).show();
                    return;
                }
                String nm = nameIn.getText().toString().trim();
                if (nm.length() == 0) nm = "我的标识";
                saveMyUa(nm, uaIn.getText().toString().trim());
                Toast.makeText(MainActivity.this, "已存入我的标识（共 " + presetSavedCount() + " 条）", Toast.LENGTH_SHORT).show();
                showMyUas();
            }
        });
    }

    /* ================= 开发者工具：内容自动分类，不用点网页 ================= */

    private void devContent() {
        String js = "(function(){var o=[];function p(t,txt,u){txt=(txt||'').replace(/\\s+/g,' ').trim();"
                + "if(!txt&&!u)return;if(o.length<700)o.push(t+'|'+txt.slice(0,120)+'|'+(u||''));}"
                + "var i,es;"
                + "es=document.querySelectorAll('button,input[type=button],input[type=submit],[role=button]');"
                + "for(i=0;i<es.length;i++)p('按钮',es[i].innerText||es[i].value,'');"
                + "es=document.querySelectorAll('a[href]');for(i=0;i<es.length;i++)p('链接',es[i].innerText,es[i].href);"
                + "es=document.querySelectorAll('input,textarea,select');for(i=0;i<es.length;i++)p('输入框',(es[i].placeholder||es[i].name||es[i].id||es[i].type),'');"
                + "es=document.images;for(i=0;i<es.length;i++)p('图片',es[i].alt,es[i].currentSrc||es[i].src);"
                + "es=document.querySelectorAll('video,audio,source');for(i=0;i<es.length;i++)p('媒体',es[i].title||'',es[i].currentSrc||es[i].src);"
                + "es=document.querySelectorAll('h1,h2,h3,p,li');for(i=0;i<es.length&&i<200;i++)p('文本',es[i].innerText,'');"
                + "return o.join('\\n');})()";
        Toast.makeText(this, "正在自动分类本页内容…", Toast.LENGTH_SHORT).show();
        try {
            web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
                public void onReceiveValue(String v) {
                    String raw = jsUnquote(v);
                    final java.util.ArrayList<String> all = new java.util.ArrayList<String>();
                    if (raw != null) for (String line : raw.split("\n")) if (line.indexOf('|') > 0) all.add(line);
                    devContentFilter(all, "全部");
                }
            });
        } catch (Throwable t) {
            Toast.makeText(this, "读取失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void devContentFilter(final java.util.ArrayList<String> all, final String kind) {
        final java.util.ArrayList<String> rows = new java.util.ArrayList<String>();
        for (String line : all) {
            String[] p = line.split("\\|", 3);
            if (p.length < 3) continue;
            if ("全部".equals(kind) || kind.equals(p[0])) rows.add(line);
        }
        final java.util.ArrayList<String> show = new java.util.ArrayList<String>();
        for (String line : rows) {
            String[] p = line.split("\\|", 3);
            show.add("【" + p[0] + "】" + (p[1].length() == 0 ? p[2] : p[1]));
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(4), dp(14), dp(4));
        LinearLayout filter = new LinearLayout(this);
        filter.setOrientation(LinearLayout.HORIZONTAL);
        filter.addView(pill("分类：" + kind, new Runnable() {
            public void run() {
                final String[] kinds = { "全部", "按钮", "链接", "输入框", "图片", "媒体", "文本" };
                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                        .setTitle("看哪一类？")
                        .setItems(kinds, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dd, int w) { devContentFilter(all, kinds[w]); }
                        }).show();
            }
        }));
        TextView cnt = new TextView(this);
        cnt.setText("  " + rows.size() + " 条");
        cnt.setTextSize(12f);
        cnt.setTextColor(0xFF93A0AF);
        filter.addView(cnt);
        box.addView(filter);
        final ListView lv = new ListView(this);
        styleCardList(lv);
        lv.setAdapter(new CardAdapter(show));
        box.addView(lv, new LinearLayout.LayoutParams(-1, dp(360)));
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v2, int i, long id) {
                String[] parts = rows.get(i).split("\\|", 3);
                final String ty = parts[0], text = parts[1], url = parts[2];
                final java.util.ArrayList<String> ops = new java.util.ArrayList<String>();
                if (text.length() > 0) { ops.add("复制文字"); ops.add("生成点击步骤"); }
                if (url.length() > 0) { ops.add("复制地址"); ops.add("下载"); }
                if (ops.size() == 0) return;
                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                        .setTitle(cut(text.length() == 0 ? url : text, 30))
                        .setItems(ops.toArray(new String[0]), new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dd, int w) {
                                String op = ops.get(w);
                                if ("复制文字".equals(op)) copyToClip(text);
                                else if ("复制地址".equals(op)) copyToClip(url);
                                else if ("下载".equals(op)) download(url, web.getSettings().getUserAgentString(), null, null);
                                else devElementAction("step", text);
                            }
                        }).show();
            }
        });
        showDark("内容分类 · " + kind + "（不用点网页，自动抓取）", box, "关闭", new Runnable() { public void run() { } });
    }

    /* ================= 智能标识：按网页所属站点自动选 UA ================= */

    private String smartUaHost = "";

    private void smartUa(String url) {
        try {
            /* 本窗已有独立标识时，智能标识绝不覆盖：否则多窗口身份会被全局 UA 串掉 */
            if (hasOwnUa(tabCur)) return;
            if (!getSharedPreferences("ab_ui", 0).getBoolean("ua_smart", false)) return;
            if (url == null || !url.startsWith("http")) return;
            String host = android.net.Uri.parse(url).getHost();
            if (host == null || host.length() == 0 || host.equals(smartUaHost)) return;
            smartUaHost = host;
            int mode = -1;
            String h = host.toLowerCase();
            if (h.contains("weixin") || h.contains("wechat") || h.contains("mp.weixin")) mode = uaFind("微信内置浏览器（安卓）");
            else if (h.contains("douyin") || h.contains("iesdouyin")) mode = uaFind("抖音内置浏览器");
            else if (h.contains("baidu.com")) mode = uaFind("百度 App 内网页");
            else if (h.contains("qq.com") || h.contains("qzone")) mode = uaFind("手机 QQ 浏览器");
            else if (h.startsWith("m.") || h.contains(".m.") || h.contains("mobile")) mode = uaFind("Android 15 · Chrome 133");
            else if (h.contains("github") || h.contains("google") || h.contains("stackoverflow")
                    || h.contains("microsoft") || h.contains("developer")) mode = uaFind("Windows 11 · Chrome 133");
            if (mode > 0) {
                getSharedPreferences("ab_ui", 0).edit().putInt("ua", mode).apply();
                applyUa(web.getSettings());
                logMsg("智能标识：" + host + " → " + UA_PRESETS[mode][0]);
            }
        } catch (Throwable ignored) { }
    }

    private int uaFind(String name) {
        for (int i = 0; i < UA_PRESETS.length; i++) if (UA_PRESETS[i][0].equals(name)) return i;
        return -1;
    }

    /* ================= 内置代理池：一键更新、一键测速 ================= */

    /** 从公开代理源拉一批 HTTP 代理存进本地池；拉不到就明说，不编造 */
    /** 并发检测池内代理，可用的按延迟排序，自动把最快的填进代理设置 */
    /* ================= 代理：HTTP 代理，网页请求真正走代理 ================= */

    private int proxyFailStreak = 0;

    /** 代理连续失败计数：3 次就自动换下一个已测节点，换不到就回退直连 */
    private void noteProxyFail() {
        proxyFailStreak++;
        if (proxyFailStreak < 3) return;
        proxyFailStreak = 0;
        final String next = ProxyPool.failover(this);
        final String msg = next == null
                ? "当前代理连续失败，已回退直连：池内没有其它可用节点"
                : "当前代理连续失败，已自动切换到 " + next;
        logMsg("（代理）" + msg);
        ui.post(new Runnable() {
            public void run() {
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                try { refreshProxyStatCached(); } catch (Throwable ignored) { }
            }
        });
    }

    private java.lang.ref.WeakReference<TextView> proxyStatRef =
            new java.lang.ref.WeakReference<TextView>(null);

    private void refreshProxyStatCached() {
        TextView stat = proxyStatRef.get();
        if (stat != null) refreshProxyStat(stat);
    }

    private boolean proxyOn() {
        android.content.SharedPreferences sp = getSharedPreferences("ab_proxy", 0);
        return sp.getBoolean("on", false) && sp.getString("host", "").length() > 0;
    }

    private java.net.Proxy proxyObj() {
        android.content.SharedPreferences sp = getSharedPreferences("ab_proxy", 0);
        if ("socks5".equals(sp.getString("scheme", "http"))) return null;
        return new java.net.Proxy(java.net.Proxy.Type.HTTP,
                new java.net.InetSocketAddress(sp.getString("host", ""), sp.getInt("port", 8080)));
    }

    /**
     * 解析新建窗口里的「窗口代理」：支持 1.2.3.4:8080、
     * http://1.2.3.4:8080、socks5://1.2.3.4:1080、user:pass@1.2.3.4:8080。
     * 返回 { scheme, host, port, user, pass }，解析不了返回 null。
     */
    private String[] parseWindowProxy(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.length() == 0) return null;
        String scheme = "http";
        if (s.toLowerCase().startsWith("socks5://")) { scheme = "socks5"; s = s.substring(9); }
        else if (s.toLowerCase().startsWith("http://")) { s = s.substring(7); }
        else if (s.toLowerCase().startsWith("https://")) { s = s.substring(8); }
        String user = "", pass = "";
        int at = s.lastIndexOf('@');
        if (at > 0) {
            String up = s.substring(0, at);
            s = s.substring(at + 1);
            int c = up.indexOf(':');
            if (c > 0) { user = up.substring(0, c); pass = up.substring(c + 1); }
            else user = up;
        }
        String host;
        int port = 8080;
        int c1 = s.indexOf(':');
        if (c1 > 0) {
            host = s.substring(0, c1);
            String ps = s.substring(c1 + 1);
            int c2 = ps.indexOf(':');
            if (c2 > 0) { pass = ps.substring(c2 + 1); ps = ps.substring(0, c2); }
            try { port = Integer.parseInt(ps.trim()); } catch (Throwable ignored) { }
        } else host = s;
        if (host.length() == 0) return null;
        return new String[]{ scheme, host, String.valueOf(port), user, pass };
    }

    private String proxyScheme() {
        return getSharedPreferences("ab_proxy", 0).getString("scheme", "http");
    }

    private String proxyHost() {
        return getSharedPreferences("ab_proxy", 0).getString("host", "");
    }

    private int proxyPort() {
        return getSharedPreferences("ab_proxy", 0).getInt("port", 8080);
    }

    private String proxyUser() {
        return getSharedPreferences("ab_proxy", 0).getString("user", "");
    }

    private String proxyPass() {
        return getSharedPreferences("ab_proxy", 0).getString("pass", "");
    }


    private String proxyAuth() {
        android.content.SharedPreferences sp = getSharedPreferences("ab_proxy", 0);
        String u = sp.getString("user", "");
        if (u.length() == 0) return "";
        return proxyAuth(u, sp.getString("pass", ""));
    }

    private String proxyAuth(String u, String p) {
        if (u == null || u.length() == 0) return "";
        String raw = u + ":" + (p == null ? "" : p);
        try {
            return "Basic " + android.util.Base64.encodeToString(raw.getBytes("UTF-8"), android.util.Base64.NO_WRAP);
        } catch (Throwable t) { return ""; }
    }

    private java.net.Proxy proxyObjFor(String host, int port) {
        if (host == null || host.length() == 0) return java.net.Proxy.NO_PROXY;
        return new java.net.Proxy(java.net.Proxy.Type.HTTP, new java.net.InetSocketAddress(host, port));
    }

    private void showProxy() {
        final android.content.SharedPreferences sp = getSharedPreferences("ab_proxy", 0);
        ProxyPool.migrate(this);
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        paintAppBg(root);
        root.setPadding(dp(12), dp(10), dp(12), dp(10));

        final TextView stat = new TextView(this);
        stat.setTag("proxy_stat");
        proxyStatRef = new java.lang.ref.WeakReference<TextView>(stat);

        final TextView closeX = DreamUi.close(this, new Runnable() { public void run() { d.dismiss(); } });
        LinearLayout head = DreamUi.header(this, "NETWORK  /  PROXY MESH", "代理节点",
                "全局 HTTP / SOCKS5 节点池 · 可一键测速、识别地区、自动切换；窗口也可单独绑代理。", closeX);
        root.addView(head, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setPadding(dp(4), dp(2), dp(4), dp(6));

        final TextView sw = new TextView(this);
        sw.setTag("proxy_switch");
        sw.setTextSize(12f);
        sw.setGravity(Gravity.CENTER);
        sw.setSingleLine(true);
        sw.setPadding(dp(14), 0, dp(14), 0);
        sw.setMinHeight(dp(42));
        final Runnable paint = new Runnable() {
            public void run() {
                boolean on = sp.getBoolean("on", false);
                sw.setText(on ? "◉  代理已开启" : "○  代理已关闭");
                sw.setTextColor(on ? UiTheme.pack().onAccent : UiTheme.pack().text);
                sw.setBackgroundDrawable(on ? UiKit.primary(MainActivity.this) : UiKit.secondary(MainActivity.this));
            }
        };
        paint.run();
        sw.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                sp.edit().putBoolean("on", !sp.getBoolean("on", false)).apply();
                paint.run();
                refreshProxyStat(stat);
                Toast.makeText(MainActivity.this, sp.getBoolean("on", false) ? "已开启，刷新网页后走代理" : "已关闭", Toast.LENGTH_SHORT).show();
            }
        });
        topRow.addView(sw, new LinearLayout.LayoutParams(0, dp(42), 1f));

        TextView loadBtn = DreamUi.button(this, "载入列表", 1, new Runnable() {
            public void run() {
                refreshProxyStat(stat);
                fillProxyGood(root, sp, stat);
                Toast.makeText(MainActivity.this, "已载入 " + ProxyPool.count(MainActivity.this) + " 条", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        llp.leftMargin = dp(8);
        topRow.addView(loadBtn, llp);
        root.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setPadding(dp(2), dp(2), dp(2), dp(6));
        TextView poolVal = null, goodVal = null, srcVal = null;
        int[] colors = {UiTheme.pack().accent, UiTheme.pack().success, UiTheme.pack().warn};
        String[] labs = {"池内节点", "已测可用", "候选源"};
        String[] tags = {"proxy_pool_val", "proxy_good_val", "proxy_src_val"};
        for (int i = 0; i < 3; i++) {
            LinearLayout tile = DreamUi.stat(this, labs[i], "0", colors[i]);
            TextView val = (TextView) tile.getChildAt(0);
            val.setTag(tags[i]);
            if (i == 0) poolVal = val; else if (i == 1) goodVal = val; else srcVal = val;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = dp(8);
            stats.addView(tile, lp);
        }
        root.addView(stats, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout statusPanel = DreamUi.panel(this, true);
        statusPanel.setPadding(dp(13), dp(10), dp(13), dp(8));
        stat.setTextSize(11.5f);
        stat.setTextColor(UiTheme.pack().textDim);
        stat.setTextIsSelectable(true);
        statusPanel.addView(stat, new LinearLayout.LayoutParams(-1, -2));

        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        bar.setVisibility(View.GONE);
        try {
            bar.getIndeterminateDrawable().setColorFilter(UiTheme.pack().accent,
                    android.graphics.PorterDuff.Mode.SRC_IN);
        } catch (Throwable ignored) { }
        statusPanel.addView(bar, new LinearLayout.LayoutParams(-1, dp(4)));

        final TextView out = new TextView(this);
        out.setTextSize(11.5f);
        out.setTextColor(UiTheme.pack().success);
        out.setTextIsSelectable(true);
        out.setPadding(0, dp(6), 0, 0);
        statusPanel.addView(out, new LinearLayout.LayoutParams(-1, -2));
        root.addView(statusPanel, new LinearLayout.LayoutParams(-1, -2));

        final ProxyPool.Cb cb = new ProxyPool.Cb() {
            public void progress(final String text) {
                ui.post(new Runnable() {
                    public void run() {
                        bar.setVisibility(View.VISIBLE);
                        out.setText(text);
                    }
                });
            }
            public void done(final String text) {
                ui.post(new Runnable() {
                    public void run() {
                        bar.setVisibility(View.GONE);
                        out.setText(text);
                        refreshProxyStat(stat);
                        fillProxyGood(root, sp, stat);
                    }
                });
            }
        };

        root.addView(DreamUi.group(this, "一键操作"), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout ops1 = new LinearLayout(this);
        ops1.setOrientation(LinearLayout.HORIZONTAL);
        android.widget.HorizontalScrollView ops1Scroll = new android.widget.HorizontalScrollView(this);
        ops1Scroll.setHorizontalScrollBarEnabled(false);
        ops1Scroll.addView(ops1);
        int opGap = dp(8);
        ops1.addView(DreamUi.button(this, "拉节点", 0, new Runnable() {
            public void run() {
                final String[] opts = { "一万条", "十万条", "一百万条", "一亿条（源有限，给多少存多少）" };
                final int[] vals = { 10000, 100000, 1000000, 100000000 };
                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                        .setTitle("10 秒极速更新：选择目标条数")
                        .setItems(opts, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dd, int which) {
                                ProxyPool.update(MainActivity.this, vals[which], cb);
                            }
                        }).show();
            }
        }), opLp(opGap));
        ops1.addView(DreamUi.button(this, "检测可用", 1, new Runnable() {
            public void run() {
                final String[] regions = { "全球全部", "中国 CN", "美国 US", "日本 JP", "新加坡 SG", "韩国 KR", "港台 HK/TW", "欧洲 EU", "其他地区", "仅未识别" };
                final String[] rcodes = { "ALL", "CN", "US", "JP", "SG", "KR", "HK", "EU", "OTHER", "??" };
                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                        .setTitle("检测哪个地区的节点？")
                        .setItems(regions, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dd, final int ri) {
                                final String region = rcodes[ri];
                                final String[] opts = { "先测前 1000 条（快）", "测前一万条", "全部检测（耗时长）" };
                                final int[] vals = { 1000, 10000, 0 };
                                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                                        .setTitle("检测范围？")
                                        .setItems(opts, new DialogInterface.OnClickListener() {
                                            public void onClick(DialogInterface d2, int which) {
                                                ProxyPool.test(MainActivity.this, vals[which], 256, region, cb);
                                            }
                                        }).show();
                            }
                        }).show();
            }
        }), opLp(opGap));
        ops1.addView(DreamUi.button(this, "一键最优", 1, new Runnable() {
            public void run() {
                out.setText("正在测前 300 条，挑最快节点…");
                ProxyPool.autoBest(MainActivity.this, 300, new ProxyPool.Cb() {
                    public void progress(final String text) {
                        ui.post(new Runnable() { public void run() { bar.setVisibility(View.VISIBLE); out.setText(text); } });
                    }
                    public void done(final String text) {
                        ui.post(new Runnable() {
                            public void run() {
                                bar.setVisibility(View.GONE);
                                out.setText(text);
                                refreshProxyStat(stat);
                                fillProxyGood(root, sp, stat);
                            }
                        });
                    }
                });
            }
        }), opLp(opGap));
        ops1.addView(DreamUi.button(this, "停止", 2, new Runnable() {
            public void run() { ProxyPool.cancel(); bar.setVisibility(View.GONE); out.setText("已发送停止指令"); }
        }), opLp(opGap));
        ops1.addView(DreamUi.button(this, "识别地区", 1, new Runnable() {
            public void run() { ProxyPool.geoLookup(MainActivity.this, 2000, cb); }
        }), opLp(opGap));
        ops1.addView(DreamUi.button(this, "源诊断", 2, new Runnable() {
            public void run() {
                final java.util.ArrayList<String> rows = ProxyPool.srcLogTop(MainActivity.this, 3000);
                final int[] sourceStats = ProxyPool.srcStats(MainActivity.this);
                LinearLayout box = new LinearLayout(MainActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                TextView h = new TextView(MainActivity.this);
                h.setText("候选源 " + ProxyPool.sourceCount(MainActivity.this) + " 个　｜　已完成 " + sourceStats[0]
                        + " 个　｜　有数据 " + sourceStats[1] + " 个　｜　提取 " + sourceStats[2]
                        + " 条\n长按任意源：查看详情 / 编辑地址 / 删除自定义源；有效源自动置顶。");
                h.setTextSize(11.5f);
                h.setTextColor(UiTheme.pack().textDim);
                h.setLineSpacing(dp(2), 1f);
                box.addView(h, new LinearLayout.LayoutParams(-1, -2));

                final java.util.ArrayList<String[]> items = new java.util.ArrayList<String[]>();
                final java.util.HashSet<String> inLog = new java.util.HashSet<String>();
                for (String u : ProxyPool.userSources(MainActivity.this)) {
                    if (inLog.add(u)) items.add(new String[]{ "0", u });
                }
                for (String r : rows) {
                    String[] pr = ProxyPool.sourceParts(r);
                    if (inLog.add(pr[1])) items.add(pr);
                    else for (int k = 0; k < items.size(); k++) if (items.get(k)[1].equals(pr[1])) items.set(k, pr);
                }
                if (items.size() == 0) items.add(new String[]{ "0", "还没有更新记录，先点「拉节点」跑一轮" });

                final java.util.ArrayList<String> show = new java.util.ArrayList<String>();
                for (String[] it : items) {
                    boolean mine = ProxyPool.isUserSource(MainActivity.this, it[1]);
                    String cnt = ProxyPool.sourceParts(it[0] + "\t" + it[1])[0];
                    show.add((mine ? "★ 自定义源" : "候选源") + "\n" + cnt + " 条 · " + cut(it[1], 80));
                }
                ListView lv = new ListView(MainActivity.this);
                styleCardList(lv);
                final CardAdapter srcAdapter = new CardAdapter(show);
                lv.setAdapter(srcAdapter);
                box.addView(lv, new LinearLayout.LayoutParams(-1, dp(400)));
                lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                    public void onItemClick(AdapterView<?> pa, View v, int i, long id) {
                        if (i < 0 || i >= items.size()) return;
                        showSourceDetail(items.get(i), i, show, srcAdapter, box);
                    }
                });
                lv.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
                    public boolean onItemLongClick(AdapterView<?> pa, View v, int i, long id) {
                        if (i < 0 || i >= items.size()) return true;
                        showSourceDetail(items.get(i), i, show, srcAdapter, box);
                        return true;
                    }
                });
                showDark("源诊断｜全部已完成源（点击 / 长按看详情）", box, "关闭", new Runnable() { public void run() { } });
            }
        }), opLp(opGap));
        root.addView(ops1Scroll, new LinearLayout.LayoutParams(-1, -2));

        final LinearLayout goodBox = new LinearLayout(this);
        goodBox.setOrientation(LinearLayout.VERTICAL);
        goodBox.setTag("good");
        root.addView(goodBox, new LinearLayout.LayoutParams(-1, 0, 1f));

        final LinearLayout adv = new LinearLayout(this);
        adv.setOrientation(LinearLayout.VERTICAL);
        adv.setVisibility(View.GONE);
        final EditText host = darkInput("代理服务器", "主机或 IP，例如 127.0.0.1", sp.getString("host", ""));
        final EditText port = darkInput("端口", "例如 8080", String.valueOf(sp.getInt("port", 8080)));
        host.setTag("proxy_host");
        port.setTag("proxy_port");
        port.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        final EditText user = darkInput("用户名（可空）", "没有就留空", sp.getString("user", ""));
        final EditText pass = darkInput("密码（可空）", "没有就留空", sp.getString("pass", ""));
        LinearLayout manual = new LinearLayout(this);
        manual.setOrientation(LinearLayout.VERTICAL);
        manual.addView(host, fieldLp());
        manual.addView(port, fieldLp());
        manual.addView(user, fieldLp());
        manual.addView(pass, fieldLp());
        adv.addView(manual);

        LinearLayout ops2 = new LinearLayout(this);
        ops2.setOrientation(LinearLayout.HORIZONTAL);
        ops2.addView(DreamUi.button(this, "保存并生效", 0, new Runnable() {
            public void run() {
                int pt;
                try { pt = Integer.parseInt(port.getText().toString().trim()); }
                catch (Throwable t) { pt = 8080; }
                sp.edit().putString("host", host.getText().toString().trim())
                        .putInt("port", pt)
                        .putString("user", user.getText().toString().trim())
                        .putString("pass", pass.getText().toString()).apply();
                refreshProxyStat(stat);
                Toast.makeText(MainActivity.this, "已保存，刷新网页生效", Toast.LENGTH_SHORT).show();
            }
        }), opLp(opGap));
        ops2.addView(DreamUi.button(this, "测试当前", 1, new Runnable() {
            public void run() {
                out.setText("正在通过代理访问测试页…");
                new Thread(new Runnable() {
                    public void run() {
                        String r;
                        try {
                            long t0 = System.currentTimeMillis();
                            if ("socks5".equals(proxyScheme())) {
                                long cost = Socks5.probe(proxyHost(), proxyPort(), proxyUser(), proxyPass(),
                                        new String[]{"http://www.baidu.com/robots.txt",
                                                "http://www.gstatic.com/generate_204"}, 8000);
                                if (cost > 0) r = "测试成功：SOCKS5 隧道已建立，耗时 " + cost + " 毫秒";
                                else r = "测试失败：节点握手没通过（SOCKS5），换个节点再试";
                                final String fr0 = r;
                                ui.post(new Runnable() { public void run() { out.setText(fr0); } });
                                return;
                            }
                            java.net.HttpURLConnection c = (java.net.HttpURLConnection)
                                    new java.net.URL("https://www.baidu.com/").openConnection(proxyObj());
                            c.setConnectTimeout(12000);
                            c.setReadTimeout(15000);
                            String pa = proxyAuth();
                            if (pa.length() > 0) c.setRequestProperty("Proxy-Authorization", pa);
                            int code = c.getResponseCode();
                            r = "测试成功：HTTP " + code + "，耗时 " + (System.currentTimeMillis() - t0) + " 毫秒";
                            c.disconnect();
                        } catch (Throwable t) {
                            r = "测试失败：" + ProxyPool.friendlyError(t.getMessage()) + "。换个节点再试一次。";
                        }
                        final String fr = r;
                        ui.post(new Runnable() { public void run() { out.setText(fr); } });
                    }
                }).start();
            }
        }), opLp(opGap));
        ops2.addView(DreamUi.button(this, "导入节点", 2, new Runnable() {
            public void run() {
                final EditText box = darkInput("粘贴节点", "每行一个，如 1.2.3.4:8080，可整段粘贴", "");
                box.setSingleLine(false);
                box.setMinLines(6);
                LinearLayout wrap = new LinearLayout(MainActivity.this);
                wrap.setOrientation(LinearLayout.VERTICAL);
                wrap.addView(box, new LinearLayout.LayoutParams(-1, dp(180)));
                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                        .setTitle("导入自己的节点")
                        .setView(wrap)
                        .setPositiveButton("导入", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dd, int w) {
                                int n = ProxyPool.importText(MainActivity.this, box.getText().toString());
                                refreshProxyStat(stat);
                                fillProxyGood(root, sp, stat);
                                out.setText(n > 0 ? ("已导入 " + n + " 条节点，点列表里的节点测速即可用")
                                        : "没识别到有效节点，格式要 IP:端口");
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
            }
        }), opLp(opGap));
        ops2.addView(DreamUi.button(this, "清空池", 3, new Runnable() {
            public void run() {
                showConfirm("清空代理池与测速结果？", new Runnable() {
                    public void run() {
                        ProxyPool.clear(MainActivity.this);
                        refreshProxyStat(stat);
                        goodBox.removeAllViews();
                        out.setText("已清空");
                    }
                });
            }
        }), opLp(opGap));
        adv.addView(ops2, new LinearLayout.LayoutParams(-1, -2));

        TextView advToggle = UiKit.text(this, "⌄  手动节点 / 导入 / 清空", 11f, UiTheme.pack().textDim);
        advToggle.setPadding(dp(6), dp(12), dp(6), dp(4));
        advToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                adv.setVisibility(adv.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            }
        });
        root.addView(advToggle);
        root.addView(adv);

        TextView tip = UiKit.text(this, "节点存应用私有文件，不占设置存储 · 公开源给多少存多少 · 检测可随时停",
                10f, UiTheme.pack().textFaint);
        tip.setPadding(dp(6), dp(4), dp(6), dp(2));
        root.addView(tip);

        d.setContentView(root);
        dlDialog = d;
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface dd) { if (dlDialog == d) dlDialog = null; }
        });
        Window w = d.getWindow();
        if (w != null) { w.setBackgroundDrawable(new ColorDrawable(0)); w.setLayout(-1, -1); }
        d.show();
        refreshProxyStat(stat);
        fillProxyGood(root, sp, stat);
    }

    private LinearLayout.LayoutParams opLp(int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(42));
        lp.leftMargin = gap;
        return lp;
    }

    private LinearLayout.LayoutParams fieldLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(50));
        lp.topMargin = dp(8);
        return lp;
    }

    private void refreshProxyStat(TextView stat) {
        try {
            android.content.SharedPreferences sp = getSharedPreferences("ab_proxy", 0);
            String h = sp.getString("host", "（未填）");
            int pool = ProxyPool.count(this), good = ProxyPool.goodCount(this), src = ProxyPool.sourceCount(this);
            String proto = "socks5".equals(sp.getString("scheme", "http")) ? "SOCKS5" : "HTTP";
            stat.setText((sp.getBoolean("on", false) ? "● 已开启　" : "○ 未开启　")
                    + "当前节点：" + h + (h.length() > 0 && h.indexOf(':') > 0 ? "" : ":" + sp.getInt("port", 8080))
                    + "　·　" + proto + "\n检测、测速与地区识别都在本机完成；结果实时写回节点池。");
            if (stat.getRootView() != null) {
                TextView pv = (TextView) stat.getRootView().findViewWithTag("proxy_pool_val");
                TextView gv = (TextView) stat.getRootView().findViewWithTag("proxy_good_val");
                TextView sv = (TextView) stat.getRootView().findViewWithTag("proxy_src_val");
                if (pv != null) pv.setText(String.valueOf(pool));
                if (gv != null) gv.setText(String.valueOf(good));
                if (sv != null) sv.setText(String.valueOf(src));
            }
        } catch (Throwable ignored) { }
    }

    /** 节点状态缓存：地址 -> 延迟/失败，地址 -> 国家码 */
    private final java.util.HashMap<String, Long> nodeCost = new java.util.HashMap<String, Long>();
    private final java.util.HashMap<String, String> nodeGeo = new java.util.HashMap<String, String>();


    private String nodeCountry(String addr, String cc) {
        String g = nodeGeo.get(addr);
        if (g != null && g.length() > 0 && !"??".equals(g)) return ProxyPool.regionLabel(g);
        if (cc != null && cc.length() > 0 && !"??".equals(cc)) return ProxyPool.regionLabel(cc);
        return "未知";
    }

    private String nodeSubText(String addr, String cc) {
        Long c = nodeCost.get(addr);
        String st;
        if (c == null) st = "○ 未检测";
        else if (c > 0) st = "✓ " + c + " 毫秒";
        else st = "× 不可用";
        String proto = ProxyPool.schemeOf(addr).equals("socks5") ? " · SOCKS5" : "";
        return st + " · " + nodeCountry(addr, cc) + proto;
    }

    private String nodeRowText(String addr, String cc) {
        String st = nodeSubText(addr, cc);
        String mark = st.startsWith("✓") ? "✓" : (st.startsWith("×") ? "×" : "○");
        String rest = st.substring(1).trim();
        Long c = nodeCost.get(addr);
        String right;
        if (c == null) right = "未检测 · " + nodeCountry(addr, cc);
        else if (c > 0) right = c + " 毫秒 · " + nodeCountry(addr, cc);
        else right = "不可用 · " + nodeCountry(addr, cc);
        return mark + "\u0001" + ProxyPool.hostPortOf(addr) + "\u3000\u3000" + right;
    }

    /** 直接把某条节点设为当前代理（主机/端口/协议/开关全同步） */
    private void applyNode(final android.content.SharedPreferences sp, final LinearLayout root,
                          final TextView stat, final String addr) {
        try {
            String[] hp = ProxyPool.hostPortOf(addr).split(":");
            sp.edit().putString("host", hp[0].trim())
                    .putInt("port", Integer.parseInt(hp[1].trim()))
                    .putString("scheme", ProxyPool.schemeOf(addr))
                    .putString("user", "").putString("pass", "")
                    .putString("fail", "").putBoolean("on", true).apply();
            View h = root.findViewWithTag("proxy_host");
            View pt = root.findViewWithTag("proxy_port");
            if (h instanceof EditText) ((EditText) h).setText(hp[0].trim());
            if (pt instanceof EditText) ((EditText) pt).setText(hp[1].trim());
            View toggle = root.findViewWithTag("proxy_switch");
            if (toggle instanceof TextView) {
                ((TextView) toggle).setText("代理已开启（点我关闭）");
                toggle.setBackgroundDrawable(roundBox(0xFF4B6CB7, 0, 12));
            }
            refreshProxyStat(stat);
            Toast.makeText(MainActivity.this, "已使用节点：" + ProxyPool.hostPortOf(addr)
                    + "（" + (ProxyPool.schemeOf(addr).equals("socks5") ? "SOCKS5" : "HTTP") + "），刷新网页生效", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(MainActivity.this, "节点格式异常：" + addr, Toast.LENGTH_SHORT).show();
        }
    }

    /** 测一条再启用；测不通就不动当前节点 */
    private void testAndUse(final android.content.SharedPreferences sp, final LinearLayout root,
                            final TextView stat, final String addr, final Runnable afterOk) {
        stat.setText("正在检测 " + addr + " …（未通过不会替换当前节点）");
        ProxyPool.testOne(this, addr, new ProxyPool.TestCb() {
            public void result(final boolean ok, final long cost, final String text) {
                ui.post(new Runnable() {
                    public void run() {
                        nodeCost.put(addr, ok ? cost : -1L);
                        if (afterOk != null) afterOk.run();
                        if (!ok) {
                            Toast.makeText(MainActivity.this, text, Toast.LENGTH_LONG).show();
                            refreshProxyStat(stat);
                            return;
                        }
                        applyNode(sp, root, stat, addr);
                    }
                });
            }
        });
    }

    /** 节点列表：顶部一键检测（自动识别国家中文名），点击测速启用，长按编辑/删除 */
    /** 延迟小的排前面：可用按毫秒升序，未检测的排最后 */
    private void sortByCost(final java.util.ArrayList<String> entries, final java.util.ArrayList<String> ccs) {
        final java.util.HashMap<String, String> m = new java.util.HashMap<String, String>();
        for (int i = 0; i < entries.size() && i < ccs.size(); i++) m.put(entries.get(i), ccs.get(i));
        java.util.Collections.sort(entries, new java.util.Comparator<String>() {
            public int compare(String a, String b) {
                Long ca = nodeCost.get(a), cb = nodeCost.get(b);
                int ra = ca == null ? 2 : (ca > 0 ? 0 : 3);
                int rb = cb == null ? 2 : (cb > 0 ? 0 : 3);
                if (ra != rb) return ra - rb;
                long va = ca == null ? Long.MAX_VALUE : Math.abs(ca);
                long vb = cb == null ? Long.MAX_VALUE : Math.abs(cb);
                return Long.compare(va, vb);
            }
        });
        ccs.clear();
        for (String e : entries) ccs.add(m.containsKey(e) ? m.get(e) : "??");
    }

    private void fillProxyGood(final LinearLayout root, final android.content.SharedPreferences sp, final TextView stat) {
        try {
            LinearLayout goodBox = null;
            for (int i = 0; i < root.getChildCount(); i++) {
                View v = root.getChildAt(i);
                if (v instanceof LinearLayout && "good".equals(v.getTag())) goodBox = (LinearLayout) v;
            }
            if (goodBox == null) return;
            goodBox.removeAllViews();

            final java.util.ArrayList<String> entries = new java.util.ArrayList<String>();
            final java.util.ArrayList<String> ccs = new java.util.ArrayList<String>();
            final java.util.HashSet<String> used = new java.util.HashSet<String>();
            for (String g : ProxyPool.goodTop(this, 300)) {
                String[] p = g.split("\\|");
                if (p.length < 2) continue;
                String addr = p[1];
                String cc = p.length > 2 ? p[2] : "??";
                if (!used.add(addr)) continue;
                try { nodeCost.put(addr, Long.parseLong(p[0].trim())); } catch (Throwable ignored) { }
                entries.add(addr);
                ccs.add(cc);
            }
            for (String e : ProxyPool.poolTop(this, 1000)) {
                String addr = e.split("\\|")[0];
                if (!used.add(addr)) continue;
                entries.add(addr);
                ccs.add(e.indexOf('|') > 0 ? e.substring(e.indexOf('|') + 1) : "??");
            }
            sortByCost(entries, ccs);

            LinearLayout panel = DreamUi.panel(this, true);
            panel.setPadding(dp(12), dp(10), dp(12), dp(8));
            LinearLayout heading = new LinearLayout(this);
            heading.setOrientation(LinearLayout.HORIZONTAL);
            heading.setGravity(Gravity.CENTER_VERTICAL);
            TextView h = UiKit.text(this, "可用节点", 17f, UiTheme.pack().text);
            h.setTypeface(h.getTypeface(), android.graphics.Typeface.BOLD);
            heading.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView countTag = UiKit.text(this, entries.size() + " 条", 10.5f, UiTheme.pack().accent);
            countTag.setBackgroundDrawable(UiKit.chip(this, true));
            countTag.setPadding(dp(8), dp(2), dp(8), dp(2));
            heading.addView(countTag, new LinearLayout.LayoutParams(-2, -2));
            panel.addView(heading, new LinearLayout.LayoutParams(-1, -2));

            TextView sub = UiKit.text(this, "点一行测速并启用 · 长按可编辑 / 删除 / 复制；不可用节点会被自动移出。",
                    10.5f, UiTheme.pack().textDim);
            sub.setPadding(0, dp(4), 0, dp(8));
            panel.addView(sub, new LinearLayout.LayoutParams(-1, -2));

            final TextView checkAllBtn = DreamUi.button(this, "一键检测 + 识别国家", 0, null);
            panel.addView(checkAllBtn, new LinearLayout.LayoutParams(-1, dp(44)));

            if (entries.size() == 0) {
                TextView empty = UiKit.text(this, "本地还没有节点：先点「拉节点」拉取并保存，再回来检测。", 12f, UiTheme.pack().textDim);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(dp(12), dp(28), dp(12), dp(28));
                panel.addView(empty, new LinearLayout.LayoutParams(-1, -2));
                goodBox.addView(panel, new LinearLayout.LayoutParams(-1, 0, 1f));
                return;
            }

            final java.util.ArrayList<String> rows = new java.util.ArrayList<String>();
            for (int i = 0; i < entries.size(); i++) rows.add(nodeRowText(entries.get(i), ccs.get(i)));
            final CardAdapter nodeAdapter = new CardAdapter(rows);
            final ListView lv = new ListView(this);
            styleCardList(lv);
            lv.setAdapter(nodeAdapter);
            panel.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1f));
            goodBox.addView(panel, new LinearLayout.LayoutParams(-1, 0, 1f));

            checkAllBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    checkAllBtn.setEnabled(false);
                    checkAllBtn.setText("检测中…（结果实时刷新）");
                    stat.setText("正在检测 " + entries.size() + " 条，32 线程并行，不可用节点会自动移出…");
                    final java.util.HashSet<String> dead = new java.util.HashSet<String>();
                    final boolean[] queued = { false };
                    final Runnable flush = new Runnable() {
                        public void run() {
                            queued[0] = false;
                            for (int i = entries.size() - 1; i >= 0; i--) {
                                if (dead.contains(entries.get(i))) {
                                    entries.remove(i);
                                    if (i < ccs.size()) ccs.remove(i);
                                }
                            }
                            sortByCost(entries, ccs);
                            rows.clear();
                            for (int i = 0; i < entries.size(); i++) rows.add(nodeRowText(entries.get(i), ccs.get(i)));
                            nodeAdapter.notifyDataSetChanged();
                            countTag.setText(entries.size() + " 条");
                        }
                    };
                    final Runnable kick = new Runnable() {
                        public void run() {
                            if (queued[0]) return;
                            queued[0] = true;
                            ui.postDelayed(flush, 120);
                        }
                    };
                    ProxyPool.testList(MainActivity.this, new java.util.ArrayList<String>(entries), 256, new ProxyPool.ListTestCb() {
                        public void item(final int index, final String addr, final boolean ok, final long cost) {
                            nodeCost.put(addr, ok ? cost : -1L);
                            if (!ok) {
                                dead.add(addr);
                                ProxyPool.deleteEntry(MainActivity.this, addr);
                            }
                            kick.run();
                        }
                        public void done(final String text) {
                            ui.post(new Runnable() {
                                public void run() {
                                    flush.run();
                                    Toast.makeText(MainActivity.this, text, Toast.LENGTH_SHORT).show();
                                }
                            });
                            new Thread(new Runnable() {
                                public void run() {
                                    String[] ips = new String[entries.size()];
                                    for (int i = 0; i < entries.size(); i++) ips[i] = ProxyPool.hostPortOf(entries.get(i)).split(":")[0];
                                    final String[] got = ProxyPool.geoBatch(ips);
                                    for (int i = 0; i < got.length; i++) nodeGeo.put(entries.get(i), got[i]);
                                    ProxyPool.applyGeo(MainActivity.this, ips, got);
                                    ui.post(new Runnable() {
                                        public void run() {
                                            flush.run();
                                            checkAllBtn.setEnabled(true);
                                            checkAllBtn.setText("一键检测 + 识别国家");
                                            refreshProxyStat(stat);
                                            Toast.makeText(MainActivity.this,
                                                    "检测完成，国家已中文显示；列表剩 " + entries.size() + " 条",
                                                    Toast.LENGTH_LONG).show();
                                        }
                                    });
                                }
                            }, "proxy-geo-list").start();
                        }
                    });
                }
            });

            lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                public void onItemClick(AdapterView<?> p, View v, final int i, long id) {
                    if (i < 0 || i >= entries.size()) return;
                    final String addr = entries.get(i);
                    final Runnable repaint = new Runnable() {
                        public void run() {
                            if (i < rows.size()) rows.set(i, nodeRowText(addr, ccs.get(i)));
                            nodeAdapter.notifyDataSetChanged();
                        }
                    };
                    lv.setEnabled(false);
                    testAndUse(sp, root, stat, addr, new Runnable() {
                        public void run() { repaint.run(); lv.setEnabled(true); }
                    });
                }
            });

            lv.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
                public boolean onItemLongClick(AdapterView<?> p, View v, final int i, long id) {
                    if (i < 0 || i >= entries.size()) return true;
                    final String addr = entries.get(i);
                    final String cc = ccs.get(i);
                    final String[] items = { "使用此节点（测速后启用）", "编辑这个节点", "删除这个节点", "复制 IP:端口" };
                    new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                            .setTitle(ProxyPool.hostPortOf(addr) + "　" + nodeCountry(addr, cc))
                            .setItems(items, new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface dd, int w) {
                                    if (w == 0) {
                                        lv.setEnabled(false);
                                        testAndUse(sp, root, stat, addr, new Runnable() {
                                            public void run() {
                                                if (i < rows.size()) rows.set(i, nodeRowText(addr, ccs.get(i)));
                                                nodeAdapter.notifyDataSetChanged();
                                                lv.setEnabled(true);
                                            }
                                        });
                                    } else if (w == 1) {
                                        editNodeDialog(addr, sp, root, stat);
                                    } else if (w == 2) {
                                        showConfirm("删除节点 " + ProxyPool.hostPortOf(addr) + " ？", new Runnable() {
                                            public void run() {
                                                ProxyPool.deleteEntry(MainActivity.this, addr);
                                                refreshProxyStat(stat);
                                                fillProxyGood(root, sp, stat);
                                                Toast.makeText(MainActivity.this, "已删除", Toast.LENGTH_SHORT).show();
                                            }
                                        });
                                    } else {
                                        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                                getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText("节点", ProxyPool.hostPortOf(addr)));
                                        Toast.makeText(MainActivity.this, "已复制 " + ProxyPool.hostPortOf(addr), Toast.LENGTH_SHORT).show();
                                    }
                                }
                            }).show();
                    return true;
                }
            });
        } catch (Throwable t) {
            Toast.makeText(this, "节点列表加载失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /** 源详情面板：查看、编辑（自动加入自定义源并置顶）、删除自定义源、复制 */
    private void showSourceDetail(final String[] item, final int index, final java.util.ArrayList<String> show,
                                  final CardAdapter adapter, final View anchor) {
        String url = item[1];
        String cnt = item[0];
        boolean mine = ProxyPool.isUserSource(this, url);
        int live = 0;
        try { live = Integer.parseInt(cnt.trim()); } catch (Throwable ignored) { }
        String body = "地址：" + url
                + "\n状态：" + (mine ? "自定义源（置顶优先扫描）" : "内置源")
                + "\n本次提取：" + live + " 条" + (live == 0 ? "（已扫描完成但没返回节点）" : "")
                + "\n格式：http/https 文本源，每行或 JSON 里带 IP:端口 即可被识别";
        final String[] acts = mine
                ? new String[]{ "编辑源地址", "删除自定义源", "复制地址" }
                : new String[]{ "编辑源地址（转为自定义源）", "复制地址" };
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle(cut(url, 40))
                .setMessage(body)
                .setItems(acts, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int w) {
                        String act = acts[w];
                        if (act.startsWith("编辑源地址")) {
                            editSourceDialog(url);
                        } else if (act.startsWith("删除")) {
                            if (ProxyPool.removeUserSource(MainActivity.this, url)) {
                                Toast.makeText(MainActivity.this, "已删除自定义源", Toast.LENGTH_SHORT).show();
                                if (index >= 0 && index < show.size()) { show.remove(index); adapter.notifyDataSetChanged(); }
                            } else {
                                Toast.makeText(MainActivity.this, "内置源不能删除", Toast.LENGTH_SHORT).show();
                            }
                        } else {
                            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                    getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("源地址", url));
                            Toast.makeText(MainActivity.this, "已复制源地址", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void editSourceDialog(final String oldUrl) {
        final EditText box = darkInput("源地址", "https:// 或 http:// 开头的清单地址", oldUrl);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(4), dp(12), dp(4));
        TextView tip = new TextView(this);
        tip.setText("保存后这条源会作为「自定义源」置顶优先扫描；原内置源保留在内置清单里。");
        tip.setTextSize(11f);
        tip.setTextColor(0xFF93A0AF);
        wrap.addView(tip);
        wrap.addView(box);
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("编辑源地址")
                .setView(wrap)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dd, int w) {
                        String ne = box.getText().toString().trim();
                        boolean ok = ProxyPool.editUserSource(MainActivity.this, oldUrl, ne);
                        Toast.makeText(MainActivity.this, ok ? "已保存，下一轮「一键拉节点」会优先扫这条"
                                : "地址无效（必须以 http:// 或 https:// 开头）", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 编辑节点：改地址/协议，保存后回写池子 */
    private void editNodeDialog(final String addr, final android.content.SharedPreferences sp,
                                final LinearLayout root, final TextView stat) {
        final String cur = (ProxyPool.schemeOf(addr).equals("socks5") ? "socks5://" : "http://")
                + ProxyPool.hostPortOf(addr);
        final EditText box = darkInput("节点地址", "如 1.2.3.4:8080，或 socks5://1.2.3.4:1080", cur);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(4), dp(12), dp(4));
        TextView tip = new TextView(this);
        tip.setText("支持 http:// 与 socks5:// 前缀；不带前缀按 HTTP 处理。保存后同步改到节点池。");
        tip.setTextSize(11f);
        tip.setTextColor(0xFF93A0AF);
        wrap.addView(tip);
        wrap.addView(box);
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("编辑节点")
                .setView(wrap)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dd, int w) {
                        String text = box.getText().toString().trim();
                        boolean ok = ProxyPool.replaceEntry(MainActivity.this, addr, text);
                        Toast.makeText(MainActivity.this, ok ? "已保存节点修改" : "格式不对，需要 IP:端口", Toast.LENGTH_SHORT).show();
                        refreshProxyStat(stat);
                        fillProxyGood(root, sp, stat);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** WebView 拦截：窗口有独立代理就用窗口的，否则用全局代理 */
    private android.webkit.WebResourceResponse proxyFetch(android.webkit.WebResourceRequest req) {
        return proxyFetch(req, null, -1);
    }

    private android.webkit.WebResourceResponse proxyFetch(android.webkit.WebResourceRequest req, String winProxy, int wpi) {
        String[] wp = parseWindowProxy(winProxy);
        String pScheme = wp != null ? wp[0] : proxyScheme();
        String pHost = wp != null ? wp[1] : proxyHost();
        int pPort = wp != null ? Integer.parseInt(wp[2]) : proxyPort();
        String pUser = wp != null ? wp[3] : proxyUser();
        String pPass = wp != null ? wp[4] : proxyPass();
        if (pHost == null || pHost.length() == 0 || req == null || req.getUrl() == null) return null;
        String url = req.getUrl().toString();
        if ("socks5".equals(pScheme)) {
            String method = req.getMethod() == null ? "GET" : req.getMethod().toUpperCase();
            if (!"GET".equals(method) && !"HEAD".equals(method)) return null;
            java.util.HashMap<String, String> hs = new java.util.HashMap<String, String>();
            try {
                java.util.Map<String, String> h0 = req.getRequestHeaders();
                if (h0 != null) hs.putAll(h0);
            } catch (Throwable ignored) { }
            try {
                if (cookieIsolation && wpi >= 0) {
                    String ck = jarOf(wpi).headerFor(url);
                    if (ck.length() > 0) hs.put("Cookie", ck);
                }
            } catch (Throwable ignored) { }
            Socks5.Resp resp = Socks5.fetch(method, url, hs, pHost, pPort,
                    pUser, pPass, 25000, 12 * 1024 * 1024);
            if (resp.error != null || resp.code <= 0) {
                logMsg("（SOCKS5）请求失败，已回退直连：" + ProxyPool.friendlyError(resp.error));
                noteProxyFail();
                return null;
            }
            proxyFailStreak = 0;
            return Socks5.toWebResponse(resp);
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null;
        String method = req.getMethod() == null ? "GET" : req.getMethod().toUpperCase();
        // WebResourceRequest 拿不到 POST 请求体，拦截会丢数据，POST 一律回退直连
        if (!"GET".equals(method) && !"HEAD".equals(method)) return null;
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection(proxyObjFor(pHost, pPort));
            c.setConnectTimeout(20000);
            c.setReadTimeout(25000);
            c.setRequestMethod(method);
            c.setInstanceFollowRedirects(true);
            try {
                java.util.Map<String, String> hs = req.getRequestHeaders();
                if (hs != null) {
                    for (java.util.Map.Entry<String, String> e : hs.entrySet()) {
                        String k = e.getKey();
                        if (k == null) continue;
                        String lk = k.toLowerCase();
                        if (lk.equals("host") || lk.equals("connection") || lk.equals("accept-encoding")
                                || lk.equals("proxy-authorization") || lk.equals("content-length")) continue;
                        c.setRequestProperty(k, e.getValue());
                    }
                }
            } catch (Throwable ignored) { }
            try {
                if (cookieIsolation && wpi >= 0) {
                    String ck = jarOf(wpi).headerFor(url);
                    if (ck.length() > 0) c.setRequestProperty("Cookie", ck);
                }
            } catch (Throwable ignored) { }
            c.setRequestProperty("Accept-Encoding", "identity");
            String pa = proxyAuth(pUser, pPass);
            if (pa.length() > 0) c.setRequestProperty("Proxy-Authorization", pa);
            int code = c.getResponseCode();
            try {
                if (cookieIsolation && wpi >= 0) {
                    java.util.List<String> sc = c.getHeaderFields().get("Set-Cookie");
                    if (sc == null) sc = c.getHeaderFields().get("set-cookie");
                    if (sc != null) {
                        for (String one : sc) jarOf(wpi).addSetCookie(url, one);
                        saveWinCookieJars();
                    }
                }
            } catch (Throwable ignored) { }
            proxyFailStreak = 0;
            String mime = c.getContentType();
            String enc = "UTF-8";
            if (mime != null) {
                int ci = mime.toLowerCase().indexOf("charset=");
                if (ci >= 0) {
                    enc = mime.substring(ci + 8).split("[; ]")[0].trim();
                    mime = mime.substring(0, ci).replace(";", "").trim();
                }
                int si = mime.indexOf(';');
                if (si > 0) mime = mime.substring(0, si).trim();
            }
            if (mime == null || mime.length() == 0) mime = "application/octet-stream";
            java.util.Map<String, String> rh = new java.util.HashMap<String, String>();
            for (java.util.Map.Entry<String, java.util.List<String>> e : c.getHeaderFields().entrySet()) {
                String k = e.getKey();
                if (k == null) continue;
                String lk = k.toLowerCase();
                if (lk.equals("transfer-encoding") || lk.equals("connection") || lk.equals("content-encoding")
                        || lk.equals("content-length") || lk.equals("keep-alive")) continue;
                java.util.List<String> vs = e.getValue();
                if (vs != null && vs.size() > 0) rh.put(k, vs.get(0));
            }
            java.io.InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (is == null) is = new java.io.ByteArrayInputStream(new byte[0]);
            String reason = c.getResponseMessage();
            if (reason == null || reason.length() == 0) reason = "OK";
            return new android.webkit.WebResourceResponse(mime, enc, code, reason, rh, is);
        } catch (Throwable t) {
            logMsg("（代理）请求失败，已回退直连：" + ProxyPool.friendlyError(t.getMessage()));
            noteProxyFail();
            return null;
        }
    }

    private int presetSavedCount() {
        try {
            String raw = getSharedPreferences("ab_ui", 0).getString("ua_my", "");
            if (raw.length() == 0) return 0;
            return raw.split("\n").length;
        } catch (Throwable t) { return 0; }
    }

    /* 标识格式校验：以 Mozilla/curl/python 等开头且含字母数字、不含换行，太短或带控制字符一律拒收 */
    private String validateUa(String v) {
        if (v == null) return "内容为空";
        String t = v.trim();
        if (t.length() < 8) return "太短了，不像有效的 UA";
        if (t.length() > 900) return "太长了，单条不超过 900 字符";
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c < 32 || c == 127) return "含换行或控制字符，必须是单行";
        }
        if (!t.matches("^[A-Za-z][A-Za-z0-9_.-]*[ /].*$")) return "格式不对：应以产品名开头，如 Mozilla/5.0 (...)";
        if (t.contains("\"") || t.contains("<") || t.contains(">")) return "含引号或尖括号，请去掉";
        return null;
    }

    private void saveMyUa(String name, String ua) {
        String raw = getSharedPreferences("ab_ui", 0).getString("ua_my", "");
        String clean = name.replace("|", " ").replace("\n", " ").trim();
        String line = clean + "|" + ua.trim();
        getSharedPreferences("ab_ui", 0).edit().putString("ua_my", raw.length() == 0 ? line + "\n" : raw + line + "\n").apply();
    }

    private java.util.ArrayList<String[]> myUas() {
        java.util.ArrayList<String[]> out = new java.util.ArrayList<String[]>();
        String raw = getSharedPreferences("ab_ui", 0).getString("ua_my", "");
        for (String line : raw.split("\n")) {
            String l = line.trim();
            if (l.length() == 0) continue;
            int i = l.indexOf('|');
            if (i < 0) continue;
            out.add(new String[] { l.substring(0, i), l.substring(i + 1) });
        }
        return out;
    }

    /* 「我的标识」页：列出已保存的自定义标识，点用 / 长按删 */
    private void showMyUas() {
        final java.util.ArrayList<String[]> list = myUas();
        String[] items = new String[list.size() + 1];
        for (int i = 0; i < list.size(); i++) items[i] = list.get(i)[0] + "　(" + Math.min(60, list.get(i)[1].length()) + " 字符)";
        items[list.size()] = "＋ 添加新的标识";
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("我的标识（" + list.size() + " 条）")
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == list.size()) { customUaDialog(); return; }
                        myUaOps(which);
                    }
                })
                .setNegativeButton("关闭", null)
                .setOnDismissListener(null)
                .show();
    }

    /** 我的标识条目操作：应用 / 编辑 / 删除 */
    private void myUaOps(final int index) {
        final java.util.ArrayList<String[]> list = myUas();
        if (index < 0 || index >= list.size()) return;
        final String[] item = list.get(index);
        final String[] ops = { "应用", "编辑", "删除" };
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle(item[0])
                .setItems(ops, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            getSharedPreferences("ab_ui", 0).edit().putString("ua_custom", item[1]).putInt("ua", 3).apply();
                            reloadAsUa();
                        } else if (which == 1) {
                            final EditText nameIn = darkInput("名字", "名字", item[0]);
                            final EditText uaIn = darkInput("UA", "单行 UA", item[1]);
                            uaIn.setSingleLine(false);
                            uaIn.setMinLines(3);
                            LinearLayout box = new LinearLayout(MainActivity.this);
                            box.setOrientation(LinearLayout.VERTICAL);
                            box.setPadding(dp(14), dp(4), dp(14), dp(4));
                            box.addView(nameIn);
                            box.addView(uaIn, new LinearLayout.LayoutParams(-1, dp(110)));
                            showDark("编辑我的标识", box, "保存", new Runnable() {
                                public void run() {
                                    String err = validateUa(uaIn.getText().toString());
                                    if (err != null) {
                                        Toast.makeText(MainActivity.this, err, Toast.LENGTH_LONG).show();
                                        return;
                                    }
                                    StringBuilder raw = new StringBuilder();
                                    for (int i = 0; i < list.size(); i++) {
                                        if (i == index) raw.append(nameIn.getText().toString().trim().replace("|", " "))
                                                .append("|").append(uaIn.getText().toString().trim()).append("\n");
                                        else raw.append(list.get(i)[0]).append("|").append(list.get(i)[1]).append("\n");
                                    }
                                    getSharedPreferences("ab_ui", 0).edit().putString("ua_my", raw.toString()).apply();
                                    Toast.makeText(MainActivity.this, "已保存", Toast.LENGTH_SHORT).show();
                                    showMyUas();
                                }
                            });
                        } else {
                            StringBuilder raw = new StringBuilder();
                            for (int i = 0; i < list.size(); i++) {
                                if (i != index) raw.append(list.get(i)[0]).append("|").append(list.get(i)[1]).append("\n");
                            }
                            getSharedPreferences("ab_ui", 0).edit().putString("ua_my", raw.toString()).apply();
                            Toast.makeText(MainActivity.this, "已删除", Toast.LENGTH_SHORT).show();
                            showMyUas();
                        }
                    }
                }).show();
    }

    private void customUaDialog() {
        final EditText nameIn = darkInput("自定义标识", "给这条标识起个名字，如「公司内网浏览器」",
                getSharedPreferences("ab_ui", 0).getString("ua_custom_name", ""));
        final EditText et = new EditText(this);
        et.setTextSize(12.5f);
        String curUa = getSharedPreferences("ab_ui", 0).getString("ua_custom", "");
        if (curUa.length() == 0) {
            /* 没存过自定义：剪贴板里若有像 UA 的整串就直接带入，省去手贴 */
            String cl = clipText();
            if (cl != null) {
                cl = cl.trim();
                if (validateUa(cl) == null && (cl.startsWith("Mozilla/") || cl.startsWith("curl/") || cl.startsWith("python"))) curUa = cl;
            }
        }
        et.setText(curUa);
        et.setHint("粘贴任意 UA，例如 Mozilla/5.0 (...)");
        et.setMinLines(2);
        et.setGravity(Gravity.TOP | Gravity.LEFT);
        final TextView verdict = new TextView(this);
        verdict.setTextSize(10.5f);
        verdict.setTextColor(0xFF7C8794);
        verdict.setPadding(dp(4), dp(4), dp(4), dp(2));
        verdict.setText("输入后点「校验并保存」，格式不合格会明确写出原因。");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(6), dp(14), dp(4));
        box.addView(nameIn, new LinearLayout.LayoutParams(-1, dp(42)));
        box.addView(et, new LinearLayout.LayoutParams(-1, dp(96)));
        box.addView(verdict, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        ops.setPadding(0, dp(4), 0, 0);
        final EditText etRef = et;
        final EditText nameRef = nameIn;
        final TextView vdRef = verdict;
        ops.addView(pill("校验格式", new Runnable() {
            public void run() {
                String err = validateUa(etRef.getText().toString());
                if (err == null) {
                    vdRef.setTextColor(0xFF8FE1B0);
                    vdRef.setText("✓ 格式通过：" + etRef.getText().toString().trim().length() + " 字符，单行、无控制字符。");
                } else {
                    vdRef.setTextColor(0xFFFFA6A6);
                    vdRef.setText("✗ " + err);
                }
            }
        }), new LinearLayout.LayoutParams(-2, -2));
        ops.addView(pill("我的标识（" + presetSavedCount() + "）", new Runnable() {
            public void run() { showMyUas(); }
        }), new LinearLayout.LayoutParams(-2, -2));
        box.addView(ops, new LinearLayout.LayoutParams(-1, -2));
        showDark("自定义标识", box, "校验并保存", new Runnable() {
            public void run() {
                String v = et.getText().toString().trim();
                String err = validateUa(v);
                if (err != null) {
                    Toast.makeText(MainActivity.this, "保存失败：" + err, Toast.LENGTH_LONG).show();
                    return;
                }
                String nm = nameIn.getText().toString().trim();
                if (nm.length() == 0) nm = "自定义标识";
                getSharedPreferences("ab_ui", 0).edit().putString("ua_custom", v)
                        .putString("ua_custom_name", nm).putInt("ua", 3).apply();
                saveMyUa(nm, v);
                Toast.makeText(MainActivity.this, "✓ 校验通过，已保存到「我的标识」并应用", Toast.LENGTH_SHORT).show();
                reloadAsUa();
            }
        });
    }

    private void download(String url, String ua, String cd, String mime) {
        try {
            if (url.startsWith("blob:") || url.startsWith("data:")) {
                Toast.makeText(this, "该下载为页面内存数据，暂不支持", Toast.LENGTH_SHORT).show();
                return;
            }
            String fn = android.webkit.URLUtil.guessFileName(url, cd, mime);
            String sub = downloadSubdir();
            /* 4.14.94：统一走 DownloadCompat；先「完成时通知」，ROM 不认再退回普通通知。
               这里不再只捕 SecurityException，IllegalArgumentException 同样要能退回。 */
            long id = DownloadCompat.enqueue(this, new DownloadCompat.RequestFactory() {
                public DownloadManager.Request build() {
                    return buildDownloadRequest(url, ua, mime, fn, sub);
                }
            });
            clearFailedDownload();
            watchDownload(id, fn);
            notifyDownloadStart(fn);
            logMsg("开始下载: " + fn + " → Download/" + sub);
            ui.postDelayed(new Runnable() { public void run() { showDownloadDir(); } }, 350);
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg == null || msg.length() == 0) msg = "系统下载服务拒绝了这次任务";
            if (msg.contains("visibility") || msg.contains("Invalid value")) {
                msg = "系统不接受下载通知模式，已自动退回普通模式仍未成功；请检查存储权限";
            }
            Toast.makeText(this, "下载失败：" + msg, Toast.LENGTH_LONG).show();
            rememberFailedDownload(url, ua, cd, mime, android.webkit.URLUtil.guessFileName(url, cd, mime));
            logMsg("下载失败：" + msg + "（" + url + "），已记下，可在下载页一键重试");
        }
    }

    /** 记住最后一次失败的下载，下载页可一键原样重试 */
    private void rememberFailedDownload(String url, String ua, String cd, String mime, String fn) {
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("url", url).put("ua", ua == null ? "" : ua)
             .put("cd", cd == null ? "" : cd).put("mime", mime == null ? "" : mime)
             .put("fn", fn == null ? "" : fn).put("ts", System.currentTimeMillis());
            getSharedPreferences("ab_ui", 0).edit().putString("dl_last_fail", o.toString()).apply();
        } catch (Throwable ignored) { }
    }

    private void clearFailedDownload() {
        try { getSharedPreferences("ab_ui", 0).edit().remove("dl_last_fail").apply(); } catch (Throwable ignored) { }
    }

    private org.json.JSONObject lastFailedDownload() {
        try {
            String s = getSharedPreferences("ab_ui", 0).getString("dl_last_fail", "");
            if (s == null || s.length() == 0) return null;
            org.json.JSONObject o = new org.json.JSONObject(s);
            return o.optString("url", "").length() == 0 ? null : o;
        } catch (Throwable t) { return null; }
    }

    /** 组装一次下载请求：参数固定，静默/普通通知只决定可见性 */
    private DownloadManager.Request buildDownloadRequest(String url, String ua, String mime, String fn, String sub) {
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
        r.setMimeType(mime);
        r.addRequestHeader("User-Agent", ua);
        r.setTitle(fn);
        r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, sub + "/" + fn);
        return r;
    }

    /** 盯着这个下载任务，完成后弹「点我定位」通知，而不是点一下就消失 */
    private void watchDownload(final long id, final String fn) {
        new Thread(new Runnable() {
            public void run() {
                DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
                if (dm == null) { logMsg("下载服务不可用，停止观察：" + fn); return; }
                for (int i = 0; i < 3600 && dlWatchAlive; i++) {
                    try { Thread.sleep(2000); } catch (Throwable ignored) { }
                    android.database.Cursor c = null;
                    try {
                        DownloadManager.Query q = new DownloadManager.Query().setFilterById(id);
                        c = dm.query(q);
                        if (c != null && c.moveToFirst()) {
                            int st = c.getInt(c.getColumnIndex(DownloadManager.COLUMN_STATUS));
                            if (st == DownloadManager.STATUS_SUCCESSFUL) { postDownloadDone(fn); return; }
                            if (st == DownloadManager.STATUS_FAILED) { logMsg("下载失败：" + fn); return; }
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        if (c != null) { try { c.close(); } catch (Throwable ignored) { } }
                    }
                }
            }
        }, "dl-watch").start();
    }

    private void postDownloadDone(final String fn) {
        logMsg("下载完成：" + fn + "（点通知可定位）");
        ui.post(new Runnable() {
            public void run() {
                if (!dlWatchAlive || isFinishing()) return;
                if (Build.VERSION.SDK_INT >= 17 && isDestroyed()) return;
                Toast.makeText(MainActivity.this, "下载完成：" + fn + "\n到「下载目录」里可直接定位", Toast.LENGTH_LONG).show();
                try {
                    NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                    String ch = "ab_dl2";
                    if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(ch) == null) {
                        nm.createNotificationChannel(new NotificationChannel(ch, "下载", NotificationManager.IMPORTANCE_HIGH));
                    }
                    Intent it = new Intent(MainActivity.this, MainActivity.class);
                    it.setAction("com.vmb.auto.OPEN_DOWNLOAD");
                    it.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    it.putExtra("dl_file", fn);
                    PendingIntent pi = PendingIntent.getActivity(MainActivity.this, 8001, it,
                            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
                    Notification.Builder b = Build.VERSION.SDK_INT >= 26
                            ? new Notification.Builder(MainActivity.this, ch) : new Notification.Builder(MainActivity.this);
                    b.setSmallIcon(R.mipmap.ic_launcher)
                            .setContentTitle("下载完成：" + fn)
                            .setContentText("点这里 → 打开下载目录并定位到这个文件")
                            .setContentIntent(pi).setAutoCancel(true);
                    nm.notify(8001, b.build());
                    /* 下载页正开着就重开一次，顺手定位到新文件 */
                    if (dlDialog != null && dlDialog.isShowing()) {
                        dlDialog.dismiss();
                        pendingDlFile = fn;
                        showDownloadDir();
                    }
                } catch (Throwable t) { logMsg("通知失败：" + t.getMessage()); }
            }
        });
    }

    /** 开始下载：应用自己的进行中通知，点它也能回下载页 */
    private void notifyDownloadStart(final String fn) {
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{ "android.permission.POST_NOTIFICATIONS" }, 1002);
                Toast.makeText(this, "通知权限没开：先去允许通知，下载完才能点通知定位；下载页已经给你打开了",
                        Toast.LENGTH_LONG).show();
            }
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            String ch = "ab_dl2";
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(ch) == null) {
                NotificationChannel c = new NotificationChannel(ch, "下载", NotificationManager.IMPORTANCE_HIGH);
                c.setDescription("下载进度与完成提醒");
                nm.createNotificationChannel(c);
            }
            Intent it = new Intent(this, MainActivity.class);
            it.setAction("com.vmb.auto.OPEN_DOWNLOAD");
            it.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            it.putExtra("dl_file", fn);
            PendingIntent pi = PendingIntent.getActivity(this, 8001, it,
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, ch) : new Notification.Builder(this);
            b.setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("正在下载：" + fn)
                    .setContentText("点这里 → 打开下载页看进度")
                    .setContentIntent(pi)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true);
            nm.notify(8001, b.build());
        } catch (Throwable t) { logMsg("下载通知失败：" + t.getMessage()); }
    }

    private String pendingDlFile = null;
    private android.app.Dialog dlDialog = null;

    /** 下载目录：系统「下载」里的独立子目录，默认 自动浏览器，可在设置里改 */
    private String downloadSubdir() {
        String s = getSharedPreferences("ab_ui", 0).getString("download_subdir", "自动浏览器");
        s = s == null ? "" : s.trim().replaceAll("[/\\\\:*?\"<>|]", "");
        return s.length() == 0 ? "自动浏览器" : s;
    }

    private void showDownloadDir() {
        if (dlDialog != null && dlDialog.isShowing()) {
            dlDialog.dismiss();
            dlDialog = null;
        }
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        paintAppBg(root);
        root.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("下载");
        title.setTextSize(18f);
        title.setTextColor(0xFFE9EEF5);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextSize(18f);
        close.setTextColor(0xFF9AA6B4);
        close.setPadding(dp(12), dp(4), dp(4), dp(4));
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        top.addView(close);
        root.addView(top);

        final TextView path = new TextView(this);
        path.setTextSize(11.5f);
        path.setTextColor(0xFF93A0AF);
        path.setTextIsSelectable(true);
        path.setPadding(0, dp(6), 0, dp(6));
        root.addView(path);

        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        ops.addView(pill("改目录名", new Runnable() { public void run() { renameDownloadDir(); } }));
        ops.addView(pill("复制路径", new Runnable() {
            public void run() { copyToClip(downloadDirFile().getAbsolutePath()); }
        }));
        final org.json.JSONObject failed = lastFailedDownload();
        if (failed != null) {
            String fn = failed.optString("fn", "上次的文件");
            ops.addView(pill("重试 " + (fn.length() > 12 ? fn.substring(0, 12) + "…" : fn), new Runnable() {
                public void run() {
                    download(failed.optString("url", ""), failed.optString("ua", ""),
                            failed.optString("cd", ""), failed.optString("mime", ""));
                }
            }));
        }
        ops.addView(pill("系统下载页", new Runnable() {
            public void run() {
                try {
                    startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW)
                            .setDataAndType(android.net.Uri.parse("content://downloads/public_downloads"), "*/*"));
                } catch (Throwable t) {
                    Toast.makeText(MainActivity.this, "打不开系统下载页，可用「复制路径」", Toast.LENGTH_SHORT).show();
                }
            }
        }));
        root.addView(ops);

        final TextView stat = new TextView(this);
        stat.setTextSize(11.5f);
        stat.setTextColor(0xFF93A0AF);
        stat.setPadding(0, dp(6), 0, dp(2));
        root.addView(stat);

        final java.util.ArrayList<java.io.File> files = new java.util.ArrayList<java.io.File>();
        final ListView lv = new ListView(this);
        styleCardList(lv);
        lv.setDivider(new ColorDrawable(0xFF232A33));
        lv.setDividerHeight(dp(1));
        final BaseAdapter ad = new BaseAdapter() {
            public int getCount() { return files.size(); }
            public Object getItem(int i) { return files.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup p) {
                java.io.File f = files.get(i);
                return buildCardRow(i, f.getName() + "\n" + fmtSize(f.length()) + " · "
                        + fmtTime(f.lastModified()) + " · 长按分享/重命名/删除");
            }
        };
        lv.setAdapter(ad);
        root.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1f));

        final Runnable refresh = new Runnable() {
            public void run() {
                java.io.File dir = downloadDirFile();
                path.setText("保存到：" + dir.getAbsolutePath());
                files.clear();
                long total = 0;
                try {
                    java.io.File[] fs = dir.listFiles();
                    if (fs != null) {
                        java.util.Arrays.sort(fs, new java.util.Comparator<java.io.File>() {
                            public int compare(java.io.File a, java.io.File b) {
                                return Long.compare(b.lastModified(), a.lastModified());
                            }
                        });
                        for (java.io.File f : fs) if (f.isFile()) { files.add(f); total += f.length(); }
                    }
                } catch (Throwable t) { logMsg("读取下载目录失败: " + t); }
                stat.setText("共 " + files.size() + " 个文件，合计 " + fmtSize(total) + "（点按打开，长按更多）");
                ad.notifyDataSetChanged();
            }
        };
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int i, long id) { openDownload(files.get(i)); }
        });
        lv.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> p, View v, int i, long id) {
                downloadOps(files.get(i), refresh);
                return true;
            }
        });

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.RIGHT);
        bottom.setPadding(0, dp(8), 0, 0);
        bottom.addView(pill("清空全部", new Runnable() {
            public void run() {
                showConfirm("删除下载目录里全部 " + files.size() + " 个文件？不可恢复。", new Runnable() {
                    public void run() {
                        int n = 0;
                        for (java.io.File f : files) if (f.delete()) n++;
                        Toast.makeText(MainActivity.this, "已删除 " + n + " 个文件", Toast.LENGTH_SHORT).show();
                        refresh.run();
                    }
                });
            }
        }));
        bottom.addView(pill("刷新", new Runnable() { public void run() { refresh.run(); } }));
        root.addView(bottom);

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setLayout(-1, -1);
        }
        d.show();
        refresh.run();
        if (pendingDlFile != null) {
            String want = pendingDlFile;
            int pos = -1;
            for (int i = 0; i < files.size(); i++) if (files.get(i).getName().equals(want)) { pos = i; break; }
            if (pos >= 0) {
                lv.setSelection(pos);
                lv.setItemChecked(pos, true);
                path.setText("已定位：" + files.get(pos).getAbsolutePath());
                Toast.makeText(this, "已定位到下载文件：" + want, Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "目录里还没出现 " + want + "，可能还在写入，点「刷新」再看", Toast.LENGTH_LONG).show();
            }
            pendingDlFile = null;
        }
    }

    private java.io.File downloadDirFile() {
        java.io.File dir = new java.io.File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), downloadSubdir());
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static String fmtSize(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(java.util.Locale.US, "%.1f KB", b / 1024f);
        if (b < 1024L * 1024 * 1024) return String.format(java.util.Locale.US, "%.2f MB", b / 1048576f);
        return String.format(java.util.Locale.US, "%.2f GB", b / 1073741824f);
    }

    private static String fmtTime(long ms) {
        return new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US).format(new java.util.Date(ms));
    }

    private void openDownload(java.io.File f) {
        if (f == null || !f.exists() || f.length() <= 0) {
            Toast.makeText(this, "文件不存在或大小为 0，重新下载一次", Toast.LENGTH_LONG).show();
            return;
        }
        String name = f.getName().toLowerCase();
        if (name.endsWith(".apk")) { installApk(f); return; }
        if (isViewerFile(name)) { openInViewer(f); return; }
        String mime = mimeOfName(name);
        if (isWebDoc(name)) { openDocInApp(f); return; }
        android.net.Uri uri = ZdsProvider.downloadUri(f.getName());
        android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_VIEW);
        it.setDataAndType(uri, mime);
        it.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        try { it.setClipData(android.content.ClipData.newRawUri("", uri)); } catch (Throwable ignored) { }
        boolean has = false;
        try { has = it.resolveActivity(getPackageManager()) != null; } catch (Throwable ignored) { }
        if (has) {
            try { startActivity(it); return; } catch (Throwable t) { logMsg("（打开）失败：" + t); }
        }
        shareDownload(f, mime, "这台手机没有能直接打开 ." + extOf(f.getName())
                + " 的应用，已改为分享；也可以长按文件选「分享」发给能打开的应用");
    }

    /** 内置查看器能离线打开的类型 */
    private static boolean isViewerFile(String n) {
        return n.endsWith(".zip") || n.endsWith(".pdf") || n.endsWith(".epub")
                || n.endsWith(".docx") || n.endsWith(".xlsx") || n.endsWith(".pptx")
                || n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg")
                || n.endsWith(".gif") || n.endsWith(".webp") || n.endsWith(".bmp")
                || n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".webm")
                || n.endsWith(".avi") || n.endsWith(".mov") || n.endsWith(".3gp")
                || n.endsWith(".mp3") || n.endsWith(".wav") || n.endsWith(".flac")
                || n.endsWith(".ogg") || n.endsWith(".m4a") || n.endsWith(".aac");
    }

    private void openInViewer(java.io.File f) {
        try {
            android.content.Intent it = new android.content.Intent(this, FileViewerActivity.class);
            it.putExtra("path", f.getAbsolutePath());
            it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(it);
        } catch (Throwable t) {
            Toast.makeText(this, "查看器打不开：" + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static boolean isWebDoc(String n) {
        return n.endsWith(".html") || n.endsWith(".htm") || n.endsWith(".txt")
                || n.endsWith(".log") || n.endsWith(".md") || n.endsWith(".json")
                || n.endsWith(".js") || n.endsWith(".css") || n.endsWith(".xml") || n.endsWith(".csv");
    }

    private static String mimeOfName(String n) {
        if (n.endsWith(".apk")) return "application/vnd.android.package-archive";
        if (n.endsWith(".zip")) return "application/zip";
        if (n.endsWith(".rar")) return "application/x-rar-compressed";
        if (n.endsWith(".7z")) return "application/x-7z-compressed";
        if (n.endsWith(".tar")) return "application/x-tar";
        if (n.endsWith(".gz")) return "application/gzip";
        if (n.endsWith(".html") || n.endsWith(".htm")) return "text/html";
        if (n.endsWith(".txt") || n.endsWith(".log") || n.endsWith(".md")) return "text/plain";
        if (n.endsWith(".json")) return "application/json";
        if (n.endsWith(".js") || n.endsWith(".mjs")) return "application/javascript";
        if (n.endsWith(".css")) return "text/css";
        if (n.endsWith(".xml")) return "application/xml";
        if (n.endsWith(".csv")) return "text/csv";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".bmp")) return "image/bmp";
        if (n.endsWith(".svg")) return "image/svg+xml";
        if (n.endsWith(".mp4")) return "video/mp4";
        if (n.endsWith(".mkv")) return "video/x-matroska";
        if (n.endsWith(".webm")) return "video/webm";
        if (n.endsWith(".avi")) return "video/x-msvideo";
        if (n.endsWith(".mov")) return "video/quicktime";
        if (n.endsWith(".3gp")) return "video/3gpp";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".wav")) return "audio/wav";
        if (n.endsWith(".flac")) return "audio/flac";
        if (n.endsWith(".ogg") || n.endsWith(".oga")) return "audio/ogg";
        if (n.endsWith(".m4a") || n.endsWith(".aac")) return "audio/mp4";
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".doc")) return "application/msword";
        if (n.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if (n.endsWith(".xls")) return "application/vnd.ms-excel";
        if (n.endsWith(".xlsx")) return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        if (n.endsWith(".ppt")) return "application/vnd.ms-powerpoint";
        if (n.endsWith(".pptx")) return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        if (n.endsWith(".epub")) return "application/epub+zip";
        if (n.endsWith(".torrent")) return "application/x-bittorrent";
        return "application/octet-stream";
    }

    /** 网页/文本直接在自家 WebView 打开；返回键能退回原页面 */
    private void openDocInApp(java.io.File f) {
        try {
            recordTab(curUrl);
            web.loadUrl("file://" + f.getAbsolutePath());
            logMsg("已在本机打开：" + f.getName());
            Toast.makeText(this, "已在浏览器里打开 " + f.getName() + "，按返回键回上一页", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "打开失败：" + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void shareDownload(java.io.File f, String mime, String tip) {
        try {
            android.net.Uri uri = ZdsProvider.downloadUri(f.getName());
            android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND);
            send.setType(mime);
            send.putExtra(android.content.Intent.EXTRA_STREAM, uri);
            send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(android.content.ClipData.newRawUri("", uri));
            startActivity(android.content.Intent.createChooser(send, "分享 " + f.getName()));
            if (tip != null && tip.length() > 0)
                Toast.makeText(this, tip, Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "分享也失败了：" + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** 装 APK：先确认「安装未知应用」权限，再拉起系统安装器；失败把真实原因说出来，绝不静默 */
    private void installApk(java.io.File f) {
        if (!f.exists() || f.length() <= 0) {
            Toast.makeText(this, "安装包不存在或已损坏，重新下载一次", Toast.LENGTH_LONG).show();
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(this, "请先允许「安装未知应用」：找到本应用，把开关打开后再点安装", Toast.LENGTH_LONG).show();
            try {
                android.content.Intent st = new android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:" + getPackageName()));
                st.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(st);
            } catch (Throwable t) {
                try {
                    startActivity(new android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Throwable ignored) { }
            }
            return;
        }
        android.net.Uri uri = ZdsProvider.downloadUri(f.getName());
        android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_VIEW);
        it.setDataAndType(uri, "application/vnd.android.package-archive");
        it.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        try { it.setClipData(android.content.ClipData.newRawUri("", uri)); } catch (Throwable ignored) { }
        try {
            startActivity(it);
            return;
        } catch (Throwable t) {
            logMsg("（安装）直接拉起失败：" + t);
        }
        try {
            android.content.Intent alt = new android.content.Intent(android.content.Intent.ACTION_VIEW);
            alt.setDataAndType(uri, "application/vnd.android.package-archive");
            alt.setClassName("com.android.packageinstaller",
                    "com.android.packageinstaller.PackageInstallerActivity");
            alt.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            alt.setClipData(android.content.ClipData.newRawUri("", uri));
            startActivity(alt);
            return;
        } catch (Throwable t2) {
            logMsg("（安装）系统安装器也打不开：" + t2);
        }
        try {
            android.content.Intent alt2 = new android.content.Intent(android.content.Intent.ACTION_VIEW);
            alt2.setDataAndType(uri, "application/vnd.android.package-archive");
            alt2.setClassName("com.google.android.packageinstaller",
                    "com.android.packageinstaller.PackageInstallerActivity");
            alt2.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            alt2.setClipData(android.content.ClipData.newRawUri("", uri));
            startActivity(alt2);
            return;
        } catch (Throwable t3) { }
        Toast.makeText(this, "安装器打不开，请到系统「文件管理」里找到 Download/"
                + downloadSubdir() + " 目录手动点安装", Toast.LENGTH_LONG).show();
    }

    private static String extOf(String n) {
        int i = n == null ? -1 : n.lastIndexOf('.');
        return i > 0 ? n.substring(i + 1) : "文件";
    }

    /** 把单个文件压成同名 zip，放在同目录 */
    private void compressToZip(final java.io.File f, final Runnable refresh) {
        final java.io.File out = new java.io.File(f.getParentFile(), f.getName() + ".zip");
        if (out.exists()) {
            Toast.makeText(this, "同目录已经有 " + out.getName() + "，先删掉再压", Toast.LENGTH_LONG).show();
            return;
        }
        new Thread(new Runnable() { public void run() {
            java.util.zip.ZipOutputStream zo = null;
            java.io.FileInputStream in = null;
            try {
                zo = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(out));
                zo.putNextEntry(new java.util.zip.ZipEntry(f.getName()));
                in = new java.io.FileInputStream(f);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) zo.write(buf, 0, n);
                zo.closeEntry();
                zo.close(); zo = null;
                in.close(); in = null;
                final long size = out.length();
                ui.post(new Runnable() { public void run() {
                    Toast.makeText(MainActivity.this, "已压缩：" + out.getName() + "（" + (size / 1024) + " KB）",
                            Toast.LENGTH_LONG).show();
                    if (refresh != null) refresh.run();
                } });
            } catch (Throwable t) {
                final String msg = t.getMessage();
                try { if (zo != null) zo.close(); } catch (Throwable ignored) { }
                try { if (in != null) in.close(); } catch (Throwable ignored) { }
                out.delete();
                ui.post(new Runnable() { public void run() {
                    Toast.makeText(MainActivity.this, "压缩失败：" + msg, Toast.LENGTH_LONG).show();
                } });
            }
        } }).start();
    }

    private void downloadOps(final java.io.File f, final Runnable refresh) {
        final String[] items = { "打开", "分享", "重命名", "删除", "压缩成 zip", "复制文件名" };
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle(f.getName())
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dd, int which) {
                        if (which == 0) openDownload(f);
                        else if (which == 1) {
                            try {
                                android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_SEND);
                                it.setType(mimeOfName(f.getName().toLowerCase()));
                                it.putExtra(android.content.Intent.EXTRA_STREAM, ZdsProvider.downloadUri(f.getName()));
                                it.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(android.content.Intent.createChooser(it, "分享 " + f.getName()));
                            } catch (Throwable t) {
                                Toast.makeText(MainActivity.this, "分享失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
                            }
                        } else if (which == 2) {
                            final EditText in = darkInput("重命名", "文件名（含后缀）", f.getName());
                            LinearLayout box = new LinearLayout(MainActivity.this);
                            box.setOrientation(LinearLayout.VERTICAL);
                            box.setPadding(dp(14), dp(4), dp(14), dp(4));
                            box.addView(in);
                            showDark("重命名", box, "确定", new Runnable() {
                                public void run() {
                                    String nm = in.getText().toString().trim();
                                    if (nm.length() == 0 || nm.contains("/") || nm.contains("..")) {
                                        Toast.makeText(MainActivity.this, "文件名不合法", Toast.LENGTH_SHORT).show();
                                        return;
                                    }
                                    boolean ok = f.renameTo(new java.io.File(f.getParentFile(), nm));
                                    Toast.makeText(MainActivity.this, ok ? "已重命名" : "重命名失败（可能重名）", Toast.LENGTH_SHORT).show();
                                    refresh.run();
                                }
                            });
                        } else if (which == 3) {
                            showConfirm("删除「" + f.getName() + "」？", new Runnable() {
                                public void run() {
                                    boolean ok = f.delete();
                                    Toast.makeText(MainActivity.this, ok ? "已删除" : "删除失败", Toast.LENGTH_SHORT).show();
                                    refresh.run();
                                }
                            });
                        } else if (which == 4) {
                            compressToZip(f, refresh);
                        } else copyToClip(f.getName());
                    }
                }).show();
    }

    private void renameDownloadDir() {
        final EditText in = darkInput("下载目录", "只填文件夹名，不要带斜杠", downloadSubdir());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(4), dp(14), dp(4));
        TextView tip = new TextView(this);
        tip.setText("位于系统「下载」里面，改动只影响之后的下载，已有文件不搬动。");
        tip.setTextSize(11.5f);
        tip.setTextColor(0xFF93A0AF);
        box.addView(tip);
        box.addView(in);
        showDark("下载目录", box, "保存并生效", new Runnable() {
            public void run() {
                String nm = in.getText().toString().trim().replaceAll("[/\\\\:*?\"<>|]", "");
                if (nm.length() == 0) nm = "自动浏览器";
                getSharedPreferences("ab_ui", 0).edit().putString("download_subdir", nm).apply();
                Toast.makeText(MainActivity.this, "下载将保存到：" + downloadDirFile().getAbsolutePath(), Toast.LENGTH_LONG).show();
                logMsg("下载目录改为 " + downloadDirFile().getAbsolutePath());
            }
        });
    }

    private void showConfirm(String msg, final Runnable onYes) {
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setMessage(msg)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) { onYes.run(); }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /* ================= 开发者模式面板 ================= */

    private void showDevPanel() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        paintAppBg(root);
        root.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("开发者工具");
        title.setTextSize(18f);
        title.setTextColor(0xFFE9EEF5);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView sw = new TextView(this);
        sw.setTextSize(12.5f);
        sw.setPadding(dp(14), dp(6), dp(14), dp(6));
        sw.setTextColor(0xFFFFFFFF);
        final Runnable paint = new Runnable() {
            public void run() {
                sw.setText(devMode ? "记录中" : "未记录");
                sw.setBackgroundDrawable(roundBox(devMode ? 0xFF4B6CB7 : 0xFF2A323C, 0, 14));
            }
        };
        paint.run();
        sw.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                devMode = !devMode;
                getSharedPreferences("ab_ui", 0).edit().putBoolean("dev_mode", devMode).apply();
                WebView.setWebContentsDebuggingEnabled(devMode);
                paint.run();
                Toast.makeText(MainActivity.this, devMode
                        ? "已开启：记录控制台、网络请求与每步参数，可用电脑 chrome://inspect 调试"
                        : "已关闭记录（下面的工具仍可用）", Toast.LENGTH_SHORT).show();
            }
        });
        top.addView(sw);
        TextView close = new TextView(this);
        close.setText("  ✕");
        close.setTextSize(18f);
        close.setTextColor(0xFF9AA6B4);
        close.setPadding(dp(10), dp(4), dp(2), dp(4));
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        top.addView(close);
        root.addView(top);

        TextView tip = new TextView(this);
        tip.setText("顶部开关决定「控制台 / 网络请求 / 脚本参数」是否记录，其余工具随时可用。");
        tip.setTextSize(11.5f);
        tip.setTextColor(0xFF93A0AF);
        tip.setPadding(0, dp(6), 0, dp(8));
        root.addView(tip);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        devRow(list, "内容分类", "自动抓取按钮/链接/输入框/图片/媒体/文本，不用点网页", new Runnable() {
            public void run() { devContent(); }
        });
        devRow(list, "审查元素", "点选网页里的元素，看标签、类名、文本、HTML、位置路径", new Runnable() {
            public void run() { devInspect(); }
        });
        devRow(list, "控制台", "console 日志与 JS 报错，底部可直接运行 JS", new Runnable() {
            public void run() { devConsole(); }
        });
        devRow(list, "页面资源", "图片 / 脚本 / 样式 / 链接 / 媒体，可复制地址、可下载", new Runnable() {
            public void run() { devResources(); }
        });
        devRow(list, "网络请求", "本页发出的请求地址与方法，可复制清空", new Runnable() {
            public void run() { devNetwork(); }
        });
        devRow(list, "存储", "查看本站 Cookie 与本地存储 localStorage", new Runnable() {
            public void run() { devStorage(); }
        });
        devRow(list, "网页源码", "带行号查看，可复制、可导出到下载目录", new Runnable() {
            public void run() { devViewSource(); }
        });
        devRow(list, "页面查找", "页内搜索关键词，高亮并逐条跳转", new Runnable() {
            public void run() { devFindInPage(); }
        });
        devRow(list, "样式注入", "自定义 CSS：夜间、去悬浮、大字体，可按本站记住", new Runnable() {
            public void run() { devCssInject(); }
        });
        devRow(list, "JS 片段库", "常用脚本存起来，一键在当前页运行", new Runnable() {
            public void run() { devSnippets(); }
        });
        devRow(list, "表单助手", "列出输入框，批量填充、显示密码、清空表单", new Runnable() {
            public void run() { devFormHelper(); }
        });
        devRow(list, "性能报告", "加载耗时、节点数、资源数、JS 堆占用", new Runnable() {
            public void run() { devPerf(); }
        });
        devRow(list, "单步试跑", "选脚本里的某一步单独跑一遍", new Runnable() {
            public void run() {
                d.dismiss();
                setPanel(true);
                devPickStep();
            }
        });

        ScrollView sv = new ScrollView(this);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setLayout(-1, -1);
        }
        d.show();
    }

    /* ================= 开发者工具 · 扩展功能（不与已有入口重复） ================= */

    /** 审查元素后对选中元素动手：改文本 / 隐藏 / 删除 / 生成点击步骤 */
    private void devElementAction(final String action, final String oldText) {
        if ("step".equals(action)) {
            String t = oldText == null ? "" : oldText.trim();
            if (t.length() == 0) {
                Toast.makeText(this, "这个元素没有文本，无法生成「点击文字」步骤", Toast.LENGTH_SHORT).show();
                return;
            }
            if (t.length() > 30) t = t.substring(0, 30);
            try {
                JSONObject o = new JSONObject();
                o.put("type", ScriptStore.T_CLICK_TEXT);
                o.put("param", t);
                o.put("text_clicked", t);
                steps.put(o);
                refreshAll();
                saveData();
                setPanel(true);
                Toast.makeText(this, "已把「点击文字 " + t + "」加到脚本末尾", Toast.LENGTH_LONG).show();
                logMsg("审查元素生成步骤：点击文字 " + t);
            } catch (Throwable t2) {
                Toast.makeText(this, "生成失败：" + t2.getMessage(), Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if ("text".equals(action)) {
            final EditText in = darkInput("修改元素文本", "只改当前页面，不影响服务器", oldText);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(14), dp(4), dp(14), dp(4));
            box.addView(in);
            showDark("修改元素文本", box, "应用到页面", new Runnable() {
                public void run() {
                    String js = "(function(){var e=window.__AB_DEV_EL;if(!e)return '没有选中元素';"
                            + "if(e.tagName==='INPUT'||e.tagName==='TEXTAREA')e.value="
                            + org.json.JSONObject.quote(in.getText().toString())
                            + ";else e.innerText=" + org.json.JSONObject.quote(in.getText().toString())
                            + ";return '已修改';})()";
                    web.evaluateJavascript(js, null);
                }
            });
            return;
        }
        String js = "hide".equals(action)
                ? "(function(){var e=window.__AB_DEV_EL;if(!e)return '没有选中元素';e.style.display='none';return '已隐藏（刷新恢复）';})()"
                : "(function(){var e=window.__AB_DEV_EL;if(!e)return '没有选中元素';e.parentNode.removeChild(e);return '已删除（刷新恢复）';})()";
        web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
            public void onReceiveValue(String v) { Toast.makeText(MainActivity.this, jsUnquote(v), Toast.LENGTH_SHORT).show(); }
        });
    }

    /** 页内查找：原生高亮，可逐条跳转 */
    private void devFindInPage() {
        final EditText in = darkInput("页面查找", "输入要在本页找的文字", "");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(4), dp(14), dp(4));
        box.addView(in);
        final TextView stat = new TextView(this);
        stat.setTextSize(12f);
        stat.setTextColor(0xFF93A0AF);
        stat.setPadding(0, dp(6), 0, 0);
        box.addView(stat);
        try {
            web.setFindListener(new WebView.FindListener() {
                public void onFindResultReceived(int active, int total, boolean done) {
                    stat.setText("匹配 " + total + " 处，当前第 " + (active + 1) + " 处");
                }
            });
        } catch (Throwable ignored) { }
        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        ops.addView(pill("开始查找", new Runnable() {
            public void run() { web.findAllAsync(in.getText().toString()); }
        }));
        ops.addView(pill("下一个", new Runnable() { public void run() { web.findNext(true); } }));
        ops.addView(pill("上一个", new Runnable() { public void run() { web.findNext(false); } }));
        ops.addView(pill("清除高亮", new Runnable() {
            public void run() { web.clearMatches(); stat.setText("已清除"); }
        }));
        box.addView(ops);
        showDark("页面查找", box, "关闭", new Runnable() { public void run() { } });
    }

    /** 样式注入：按站点记住，页面加载完自动套用 */
    private String devCssKey(String url) {
        String host = "";
        try { host = android.net.Uri.parse(url).getHost(); } catch (Throwable ignored) { }
        return "dev_css_" + (host == null ? "" : host);
    }

    private void devApplyCss(String css) {
        String js = "(function(){var id='ab_dev_css';var old=document.getElementById(id);if(old)old.parentNode.removeChild(old);"
                + "var st=document.createElement('style');st.id=id;st.type='text/css';st.appendChild(document.createTextNode("
                + org.json.JSONObject.quote(css) + "));document.head.appendChild(st);return '样式已注入';})()";
        try { web.evaluateJavascript(js, null); } catch (Throwable ignored) { }
    }

    private void devAutoCss(String url) {
        try {
            String css = getSharedPreferences("ab_dev", 0).getString(devCssKey(url), "");
            if (css.length() > 0) devApplyCss(css);
        } catch (Throwable ignored) { }
    }

    private void devCssInject() {
        final String key = devCssKey(web == null ? "" : web.getUrl());
        final android.content.SharedPreferences sp = getSharedPreferences("ab_dev", 0);
        final EditText in = darkInput("样式注入", "输入 CSS，例如 body{background:#111!important;color:#ddd!important}", sp.getString(key, ""));
        in.setSingleLine(false);
        in.setMinLines(4);
        in.setGravity(Gravity.TOP | Gravity.LEFT);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(4), dp(14), dp(4));
        box.addView(in, new LinearLayout.LayoutParams(-1, dp(130)));
        LinearLayout tpl = new LinearLayout(this);
        tpl.setOrientation(LinearLayout.HORIZONTAL);
        tpl.addView(pill("夜间模板", new Runnable() {
            public void run() { in.setText("html,body{background:#121212!important;color:#ddd!important;} *{background-color:transparent;} a{color:#8ab4f8!important;} img{opacity:.85!important;}"); }
        }));
        tpl.addView(pill("去悬浮广告", new Runnable() {
            public void run() { in.setText("*[style*='fixed'],*[style*='sticky']{display:none!important;} "); }
        }));
        tpl.addView(pill("大字体", new Runnable() {
            public void run() { in.setText("body,body *{font-size:18px!important;line-height:1.7!important;}"); }
        }));
        box.addView(tpl);
        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        ops.addView(pill("只应用一次", new Runnable() {
            public void run() {
                devApplyCss(in.getText().toString());
                Toast.makeText(MainActivity.this, "已注入，刷新后失效", Toast.LENGTH_SHORT).show();
            }
        }));
        ops.addView(pill("本站记住", new Runnable() {
            public void run() {
                sp.edit().putString(key, in.getText().toString()).apply();
                devApplyCss(in.getText().toString());
                Toast.makeText(MainActivity.this, "已保存，以后打开本站自动套用", Toast.LENGTH_SHORT).show();
            }
        }));
        ops.addView(pill("清除本站样式", new Runnable() {
            public void run() {
                sp.edit().remove(key).apply();
                devApplyCss("");
                Toast.makeText(MainActivity.this, "已清除", Toast.LENGTH_SHORT).show();
            }
        }));
        box.addView(ops);
        showDark("样式注入（CSS）", box, "关闭", new Runnable() { public void run() { } });
    }

    /** JS 片段库：把常用脚本存起来反复用 */
    private org.json.JSONArray devSnippetArr() {
        try {
            return new org.json.JSONArray(getSharedPreferences("ab_dev", 0).getString("snippets", "[]"));
        } catch (Throwable t) { return new org.json.JSONArray(); }
    }

    private void devSnippets() {
        final org.json.JSONArray arr = devSnippetArr();
        final String[] names = new String[arr.length() + 1];
        names[0] = "＋ 新增片段";
        for (int i = 0; i < arr.length(); i++) names[i + 1] = arr.optJSONObject(i).optString("name");
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("JS 片段库")
                .setItems(names, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dd, int which) {
                        if (which == 0) { devSnippetEdit("", "", -1); return; }
                        final int idx = which - 1;
                        final JSONObject o = arr.optJSONObject(idx);
                        final String[] ops = { "运行", "编辑", "删除", "复制代码" };
                        new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                                .setTitle(o.optString("name"))
                                .setItems(ops, new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d2, int w2) {
                                        if (w2 == 0) devRunSnippet(o.optString("code"));
                                        else if (w2 == 1) devSnippetEdit(o.optString("name"), o.optString("code"), idx);
                                        else if (w2 == 2) {
                                            try {
                                                org.json.JSONArray na = devSnippetArr();
                                                org.json.JSONArray out = new org.json.JSONArray();
                                                for (int i = 0; i < na.length(); i++) if (i != idx) out.put(na.get(i));
                                                getSharedPreferences("ab_dev", 0).edit().putString("snippets", out.toString()).apply();
                                                Toast.makeText(MainActivity.this, "已删除", Toast.LENGTH_SHORT).show();
                                            } catch (Throwable ignored) { }
                                        } else copyToClip(o.optString("code"));
                                    }
                                }).show();
                    }
                }).show();
    }


    private void devRunSnippet(String code) {
        try {
            web.evaluateJavascript("(function(){try{return String(eval(" + org.json.JSONObject.quote(code)
                            + "));}catch(e){return 'JS错误: '+e;}})()",
                    new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String v) {
                            String r = jsUnquote(v);
                            Toast.makeText(MainActivity.this, "返回：" + (r.length() == 0 ? "（无）" : cut(r, 60)), Toast.LENGTH_LONG).show();
                            copyToClip(r);
                        }
                    });
        } catch (Throwable t) {
            Toast.makeText(this, "运行失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void devSnippetEdit(String name, String code, final int index) {
        final EditText nIn = darkInput("片段名称", "例如：去视频暂停", name);
        final EditText cIn = darkInput("JS 代码", "要保存的 JS", code);
        cIn.setSingleLine(false);
        cIn.setMinLines(3);
        cIn.setGravity(Gravity.TOP | Gravity.LEFT);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(4), dp(14), dp(4));
        box.addView(nIn);
        box.addView(cIn, new LinearLayout.LayoutParams(-1, dp(120)));
        showDark(index < 0 ? "新增 JS 片段" : "编辑 JS 片段", box, "保存", new Runnable() {
            public void run() {
                try {
                    org.json.JSONArray arr = devSnippetArr();
                    JSONObject o = new JSONObject();
                    o.put("name", nIn.getText().toString().trim());
                    o.put("code", cIn.getText().toString());
                    if (index < 0) arr.put(o); else arr.put(index, o);
                    getSharedPreferences("ab_dev", 0).edit().putString("snippets", arr.toString()).apply();
                    Toast.makeText(MainActivity.this, "已保存", Toast.LENGTH_SHORT).show();
                } catch (Throwable t) {
                    Toast.makeText(MainActivity.this, "保存失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    /** 表单助手：看清本页有哪些输入框，可批量填充 / 显示密码 / 清空 */
    private void devFormHelper() {
        String js = "(function(){var o=[];var es=document.querySelectorAll('input,textarea,select');"
                + "for(var i=0;i<es.length;i++){var e=es[i];o.push((i+1)+'. <'+e.tagName.toLowerCase()+'> type='+(e.type||'-')"
                + "+' name='+(e.name||'-')+' id='+(e.id||'-')+' 提示='+(e.placeholder||'-')+' 值='+String(e.value||'').slice(0,60));}"
                + "return o.length?o.join('\\n'):'本页没有表单输入框';})()";
        try {
            web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
                public void onReceiveValue(String v) {
                    final String info = jsUnquote(v);
                    LinearLayout box = new LinearLayout(MainActivity.this);
                    box.setOrientation(LinearLayout.VERTICAL);
                    box.setPadding(dp(14), dp(4), dp(14), dp(4));
                    TextView t = new TextView(MainActivity.this);
                    t.setText(info);
                    t.setTextSize(12f);
                    t.setTextColor(0xFFE6ECF3);
                    t.setTextIsSelectable(true);
                    ScrollView sv = new ScrollView(MainActivity.this);
                    sv.addView(t);
                    box.addView(sv, new LinearLayout.LayoutParams(-1, dp(300)));
                    LinearLayout ops = new LinearLayout(MainActivity.this);
                    ops.setOrientation(LinearLayout.HORIZONTAL);
                    ops.addView(pill("填充空文本框", new Runnable() {
                        public void run() {
                            web.evaluateJavascript("(function(){var es=document.querySelectorAll('input[type=text],input:not([type]),input[type=email],input[type=number],input[type=tel],textarea');"
                                    + "for(var i=0;i<es.length;i++){if(!es[i].value){es[i].value='test'+(i+1);es[i].dispatchEvent(new Event('input',{bubbles:true}));}}return '已填充';})()", null);
                        }
                    }));
                    ops.addView(pill("显示密码", new Runnable() {
                        public void run() {
                            web.evaluateJavascript("(function(){var es=document.querySelectorAll('input[type=password]');for(var i=0;i<es.length;i++)es[i].type='text';return '已显示 '+es.length+' 个密码框';})()", null);
                        }
                    }));
                    ops.addView(pill("清空表单", new Runnable() {
                        public void run() {
                            web.evaluateJavascript("(function(){var es=document.querySelectorAll('input,textarea');for(var i=0;i<es.length;i++){if(es[i].type==='checkbox'||es[i].type==='radio')es[i].checked=false;else es[i].value='';}return '已清空';})()", null);
                        }
                    }));
                    ops.addView(pill("复制结构", new Runnable() { public void run() { copyToClip(info); } }));
                    box.addView(ops);
                    showDark("表单助手", box, "关闭", new Runnable() { public void run() { } });
                }
            });
        } catch (Throwable t) {
            Toast.makeText(this, "读取失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /** 性能报告：加载耗时、节点与资源规模、JS 堆 */
    private void devPerf() {
        String js = "(function(){var o=[];try{var n=performance.timing;"
                + "o.push('DNS：'+(n.domainLookupEnd-n.domainLookupStart)+' 毫秒');"
                + "o.push('连接：'+(n.connectEnd-n.connectStart)+' 毫秒');"
                + "o.push('首字节：'+(n.responseStart-n.requestStart)+' 毫秒');"
                + "o.push('页面加载：'+(n.loadEventEnd-n.navigationStart)+' 毫秒');"
                + "o.push('DOM 就绪：'+(n.domContentLoadedEventEnd-n.navigationStart)+' 毫秒');}catch(e){o.push('计时不可用: '+e);}"
                + "o.push('DOM 节点：'+document.getElementsByTagName('*').length);"
                + "o.push('图片：'+document.images.length);"
                + "o.push('脚本：'+document.scripts.length);"
                + "o.push('iframe：'+document.querySelectorAll('iframe').length);"
                + "try{o.push('资源请求：'+performance.getEntriesByType('resource').length);}catch(e){}"
                + "try{if(performance.memory){o.push('JS 堆已用：'+Math.round(performance.memory.usedJSHeapSize/1048576)+' MB');"
                + "o.push('JS 堆上限：'+Math.round(performance.memory.jsHeapSizeLimit/1048576)+' MB');}}catch(e){}"
                + "return o.join('\\n');})()";
        try {
            web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
                public void onReceiveValue(String v) {
                    final String r = jsUnquote(v);
                    LinearLayout box = new LinearLayout(MainActivity.this);
                    box.setOrientation(LinearLayout.VERTICAL);
                    box.setPadding(dp(14), dp(4), dp(14), dp(4));
                    TextView t = new TextView(MainActivity.this);
                    t.setText(r);
                    t.setTextSize(13f);
                    t.setTextColor(0xFFE6ECF3);
                    t.setTextIsSelectable(true);
                    box.addView(t);
                    showDark("性能报告", box, "复制", new Runnable() { public void run() { copyToClip(r); } });
                }
            });
        } catch (Throwable t) {
            Toast.makeText(this, "读取失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /** 请求重放：把网络记录里的地址再发一次，看状态码 / 耗时 / 内容 */
    private void devReplay(final String url) {
        Toast.makeText(this, "正在重放…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            public void run() {
                final StringBuilder sb = new StringBuilder();
                try {
                    long t0 = System.currentTimeMillis();
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setConnectTimeout(12000);
                    c.setReadTimeout(15000);
                    c.setRequestProperty("User-Agent", web.getSettings().getUserAgentString());
                    String ck = android.webkit.CookieManager.getInstance().getCookie(url);
                    if (ck != null) c.setRequestProperty("Cookie", ck);
                    int code = c.getResponseCode();
                    long cost = System.currentTimeMillis() - t0;
                    sb.append("地址：").append(url).append("\n");
                    sb.append("状态码：").append(code).append("\n");
                    sb.append("耗时：").append(cost).append(" 毫秒\n");
                    sb.append("类型：").append(c.getContentType()).append("\n");
                    sb.append("长度：").append(c.getContentLength()).append(" 字节\n\n");
                    java.io.InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
                    if (is != null) {
                        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                        byte[] buf = new byte[4096];
                        int n, total = 0;
                        while ((n = is.read(buf)) > 0 && total < 20000) { bo.write(buf, 0, n); total += n; }
                        is.close();
                        sb.append("内容预览：\n").append(new String(bo.toByteArray()).substring(0, Math.min(1500, bo.size())));
                    }
                    c.disconnect();
                } catch (Throwable t) {
                    sb.append("重放失败：").append(t.toString());
                }
                ui.post(new Runnable() {
                    public void run() {
                        LinearLayout box = new LinearLayout(MainActivity.this);
                        box.setOrientation(LinearLayout.VERTICAL);
                        box.setPadding(dp(14), dp(4), dp(14), dp(4));
                        TextView t = new TextView(MainActivity.this);
                        t.setText(sb.toString());
                        t.setTextSize(12f);
                        t.setTextColor(0xFFE6ECF3);
                        t.setTextIsSelectable(true);
                        ScrollView sv = new ScrollView(MainActivity.this);
                        sv.addView(t);
                        box.addView(sv, new LinearLayout.LayoutParams(-1, dp(340)));
                        showDark("请求重放结果", box, "复制", new Runnable() {
                            public void run() { copyToClip(sb.toString()); }
                        });
                    }
                });
            }
        }).start();
    }

    /** 控制台命令历史：最近 50 条，点选直接回填 */
    private void devSaveHistory(String code) {
        try {
            String old = getSharedPreferences("ab_dev", 0).getString("js_history", "[]");
            org.json.JSONArray a = new org.json.JSONArray(old);
            org.json.JSONArray b = new org.json.JSONArray();
            b.put(code);
            for (int i = 0; i < a.length() && b.length() < 50; i++) {
                String s = a.optString(i);
                if (!s.equals(code)) b.put(s);
            }
            getSharedPreferences("ab_dev", 0).edit().putString("js_history", b.toString()).apply();
        } catch (Throwable ignored) { }
    }

    private void devShowHistory(final EditText in) {
        try {
            final org.json.JSONArray a = new org.json.JSONArray(getSharedPreferences("ab_dev", 0).getString("js_history", "[]"));
            if (a.length() == 0) {
                Toast.makeText(this, "还没有运行过 JS", Toast.LENGTH_SHORT).show();
                return;
            }
            final String[] items = new String[a.length()];
            for (int i = 0; i < a.length(); i++) items[i] = cut(a.optString(i), 40);
            new AlertDialog.Builder(this, R.style.ABDialog)
                    .setTitle("命令历史（点选回填）")
                    .setItems(items, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dd, int which) { in.setText(a.optString(which)); }
                    }).show();
        } catch (Throwable ignored) { }
    }


    /* ---------- 审查元素 ---------- */

    private void devInspect() {
        try {
            java.io.InputStream is = getAssets().open("dev_pick.js");
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            is.close();
            String js = new String(bo.toByteArray(), "UTF-8");
            web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
                public void onReceiveValue(String v) {
                    Toast.makeText(MainActivity.this, jsUnquote(v), Toast.LENGTH_LONG).show();
                }
            });
        } catch (Throwable t) {
            Toast.makeText(this, "注入失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void showDevPickResult(String json) {
        try {
            JSONObject o = new JSONObject(json);
            final String path = o.optString("path");
            final String text = o.optString("text");
            final String html = o.optString("html");
            StringBuilder sb = new StringBuilder();
            sb.append("标签：").append(o.optString("tag")).append("\n");
            if (o.optString("id").length() > 0) sb.append("id：").append(o.optString("id")).append("\n");
            if (o.optString("cls").length() > 0) sb.append("class：").append(o.optString("cls")).append("\n");
            if (o.optString("href").length() > 0) sb.append("链接：").append(o.optString("href")).append("\n");
            if (o.optString("src").length() > 0) sb.append("资源：").append(o.optString("src")).append("\n");
            sb.append("位置尺寸：").append(o.optString("rect")).append("\n");
            sb.append("元素路径：").append(path).append("\n\n");
            sb.append("文本：\n").append(text.length() == 0 ? "（空）" : text).append("\n\n");
            sb.append("HTML：\n").append(html);

            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(14), dp(4), dp(14), dp(4));
            TextView t = new TextView(this);
            t.setText(sb.toString());
            t.setTextSize(12f);
            t.setTextColor(0xFFE6ECF3);
            t.setTextIsSelectable(true);
            ScrollView sv = new ScrollView(this);
            sv.addView(t);
            box.addView(sv, new LinearLayout.LayoutParams(-1, dp(340)));
            LinearLayout ops = new LinearLayout(this);
            ops.setOrientation(LinearLayout.HORIZONTAL);
            ops.setPadding(0, dp(8), 0, 0);
            ops.addView(pill("复制文本", new Runnable() { public void run() { copyToClip(text); } }));
            ops.addView(pill("复制路径", new Runnable() { public void run() { copyToClip(path); } }));
            ops.addView(pill("复制 HTML", new Runnable() { public void run() { copyToClip(html); } }));
            box.addView(ops);
            LinearLayout edit = new LinearLayout(this);
            edit.setOrientation(LinearLayout.HORIZONTAL);
            edit.setPadding(0, dp(4), 0, 0);
            edit.addView(pill("修改文本", new Runnable() { public void run() { devElementAction("text", text); } }));
            edit.addView(pill("隐藏元素", new Runnable() { public void run() { devElementAction("hide", text); } }));
            edit.addView(pill("删除元素", new Runnable() { public void run() { devElementAction("remove", text); } }));
            edit.addView(pill("生成点击步骤", new Runnable() { public void run() { devElementAction("step", text); } }));
            box.addView(edit);
            showDark("审查元素", box, "关闭", new Runnable() { public void run() { } });
        } catch (Throwable t) {
            Toast.makeText(this, "解析元素失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /* ---------- 控制台 ---------- */

    private void devConsole() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        paintAppBg(root);
        root.setPadding(dp(14), dp(12), dp(14), dp(12));
        root.addView(devTitle(d, "控制台（console 与 JS 报错）"));

        final TextView body = new TextView(this);
        body.setTextSize(11.5f);
        body.setTextColor(0xFFD6DEE8);
        body.setTextIsSelectable(true);
        final ScrollView sv = new ScrollView(this);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        final Runnable refresh = new Runnable() {
            public void run() {
                StringBuilder sb = new StringBuilder();
                synchronized (devConsole) {
                    if (devConsole.size() == 0) sb.append(devMode
                            ? "还没有日志，刷新网页或操作一下再看。"
                            : "记录开关没开。回到上一页点「未记录」开启后，再刷新网页即可看到 console 与报错。");
                    for (int i = devConsole.size() - 1; i >= 0; i--) sb.append(devConsole.get(i)).append("\n");
                }
                body.setText(sb.toString());
            }
        };
        refresh.run();

        final EditText in = darkInput("运行 JS", "输入 JS，例如 document.title", "");
        in.setSingleLine(false);
        in.setMinLines(2);
        in.setGravity(Gravity.TOP | Gravity.LEFT);
        root.addView(in, new LinearLayout.LayoutParams(-1, dp(80)));
        final TextView out = new TextView(this);
        out.setTextSize(12f);
        out.setTextColor(0xFF9FD8A4);
        out.setTextIsSelectable(true);
        out.setPadding(0, dp(6), 0, 0);
        root.addView(out);

        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        ops.addView(pill("运行", new Runnable() {
            public void run() {
                String code = in.getText().toString();
                try {
                    web.evaluateJavascript("(function(){try{return String(eval("
                                    + org.json.JSONObject.quote(code) + "));}catch(e){return 'JS错误: '+e;}})()",
                            new android.webkit.ValueCallback<String>() {
                                public void onReceiveValue(String v) {
                                    String r = jsUnquote(v);
                                    out.setText("返回：" + (r.length() == 0 ? "（无）" : r));
                                }
                            });
                    devSaveHistory(code);
                } catch (Throwable t) { out.setText("执行失败：" + t.getMessage()); }
            }
        }));
        ops.addView(pill("刷新", new Runnable() { public void run() { refresh.run(); } }));
        ops.addView(pill("清空", new Runnable() {
            public void run() { synchronized (devConsole) { devConsole.clear(); } refresh.run(); }
        }));
        ops.addView(pill("复制", new Runnable() {
            public void run() { copyToClip(body.getText().toString()); }
        }));
        ops.addView(pill("历史", new Runnable() { public void run() { devShowHistory(in); } }));
        root.addView(ops);

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) { w.setBackgroundDrawable(new ColorDrawable(0)); w.setLayout(-1, -1); }
        d.show();
    }

    private View devTitle(final Dialog d, String name) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(name);
        t.setTextSize(16.5f);
        t.setTextColor(0xFFE9EEF5);
        t.setPadding(0, 0, 0, dp(8));
        wrap.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView c = new TextView(this);
        c.setText("✕");
        c.setTextSize(17f);
        c.setTextColor(0xFF9AA6B4);
        c.setPadding(dp(10), 0, dp(2), dp(8));
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        wrap.addView(c);
        return wrap;
    }

    /* ---------- 页面资源 ---------- */

    private void devResources() {
        final String[] kinds = { "全部", "图片", "脚本", "样式", "链接", "媒体", "其他" };
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("看哪类资源？")
                .setItems(kinds, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dd, int which) { devResourceList(kinds[which]); }
                }).show();
    }

    private void devResourceList(final String kind) {
        String js = "(function(){var o=[];function p(t,u){if(u&&(u.indexOf('http')===0||u.indexOf('//')===0))o.push(t+'|'+u);}"
                + "var i,es;"
                + "es=document.images;for(i=0;i<es.length;i++)p('图片',es[i].currentSrc||es[i].src);"
                + "es=document.scripts;for(i=0;i<es.length;i++)if(es[i].src)p('脚本',es[i].src);"
                + "es=document.querySelectorAll('link[href]');for(i=0;i<es.length;i++)p(es[i].rel&&es[i].rel.indexOf('stylesheet')>=0?'样式':'其他',es[i].href);"
                + "es=document.querySelectorAll('a[href]');for(i=0;i<es.length;i++)p('链接',es[i].href);"
                + "es=document.querySelectorAll('video,source,audio');for(i=0;i<es.length;i++)p('媒体',es[i].currentSrc||es[i].src);"
                + "try{var rs=performance.getEntriesByType('resource');for(i=0;i<rs.length;i++)p('其他',rs[i].name);}catch(e){}"
                + "var seen={},r=[];for(i=0;i<o.length;i++){if(!seen[o[i]]){seen[o[i]]=1;r.push(o[i]);}}"
                + "return r.slice(0,600).join('\\n');})()";
        Toast.makeText(this, "正在收集页面资源…", Toast.LENGTH_SHORT).show();
        try {
            web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
                public void onReceiveValue(String v) {
                    String raw = jsUnquote(v);
                    final java.util.ArrayList<String> urls = new java.util.ArrayList<String>();
                    if (raw != null) {
                        for (String line : raw.split("\n")) {
                            int k = line.indexOf('|');
                            if (k <= 0) continue;
                            String t = line.substring(0, k);
                            String u = line.substring(k + 1);
                            if ("全部".equals(kind) || kind.equals(t)) urls.add(t + "  " + u);
                        }
                    }
                    LinearLayout box = new LinearLayout(MainActivity.this);
                    box.setOrientation(LinearLayout.VERTICAL);
                    box.setPadding(dp(14), dp(4), dp(14), dp(4));
                    TextView stat = new TextView(MainActivity.this);
                    stat.setText(kind + "：共 " + urls.size() + " 条。点按复制地址，长按下载（媒体/图片/脚本等）。");
                    stat.setTextSize(11.5f);
                    stat.setTextColor(0xFF93A0AF);
                    box.addView(stat);
                    final ListView lv = new ListView(MainActivity.this);
        styleCardList(lv);
                    ArrayAdapter<String> ad = new CardAdapter(urls);
                    lv.setAdapter(ad);
                    box.addView(lv, new LinearLayout.LayoutParams(-1, dp(360)));
                    lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                        public void onItemClick(AdapterView<?> p, View v2, int i, long id) {
                            copyToClip(urls.get(i).substring(urls.get(i).indexOf("  ") + 2));
                        }
                    });
                    lv.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
                        public boolean onItemLongClick(AdapterView<?> p, View v2, int i, long id) {
                            String u = urls.get(i).substring(urls.get(i).indexOf("  ") + 2);
                            download(u, web.getSettings().getUserAgentString(), null, null);
                            return true;
                        }
                    });
                    showDark("页面资源 · " + kind, box, "关闭", new Runnable() { public void run() { } });
                }
            });
        } catch (Throwable t) {
            Toast.makeText(this, "收集失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /* ---------- 网络请求 ---------- */

    private void devNetwork() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(4), dp(14), dp(4));
        final TextView t = new TextView(this);
        t.setTextSize(11.5f);
        t.setTextColor(0xFFD6DEE8);
        t.setTextIsSelectable(true);
        StringBuilder sb = new StringBuilder();
        synchronized (devNet) {
            if (devNet.size() == 0) sb.append(devMode ? "还没有记录，刷新网页后再看。" : "记录开关没开，回上一页开启后再刷新网页。");
            for (int i = devNet.size() - 1; i >= 0; i--) sb.append(devNet.get(i)).append("\n");
        }
        t.setText(sb.toString());
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        box.addView(sv, new LinearLayout.LayoutParams(-1, dp(380)));
        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        ops.addView(pill("复制全部", new Runnable() { public void run() { copyToClip(t.getText().toString()); } }));
        ops.addView(pill("清空", new Runnable() {
            public void run() { synchronized (devNet) { devNet.clear(); } t.setText("已清空"); }
        }));
        ops.addView(pill("重放请求", new Runnable() {
            public void run() {
                final java.util.ArrayList<String> urls = new java.util.ArrayList<String>();
                synchronized (devNet) {
                    for (int i = devNet.size() - 1; i >= 0; i--) {
                        String line = devNet.get(i);
                        int k = line.indexOf("  ");
                        if (k > 0 && line.startsWith("GET")) urls.add(line.substring(k + 2));
                    }
                }
                if (urls.size() == 0) {
                    Toast.makeText(MainActivity.this, "没有可重放的 GET 请求", Toast.LENGTH_SHORT).show();
                    return;
                }
                final String[] items = urls.toArray(new String[0]);
                new AlertDialog.Builder(MainActivity.this, R.style.ABDialog)
                        .setTitle("重放哪条？（带本站 UA 与 Cookie）")
                        .setItems(items, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dd, int which) { devReplay(urls.get(which)); }
                        }).show();
            }
        }));
        box.addView(ops);
        showDark("网络请求（最近 400 条，新的在前）", box, "关闭", new Runnable() { public void run() { } });
    }

    /* ---------- 存储 ---------- */

    private void devStorage() {
        final String u = web == null ? "" : web.getUrl();
        String ck = "";
        try { ck = android.webkit.CookieManager.getInstance().getCookie(u); } catch (Throwable ignored) { }
        final String cookie = ck == null || ck.length() == 0 ? "（本站没有 Cookie）" : ck.replace("; ", "\n");
        try {
            web.evaluateJavascript("(function(){try{var o=[];for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);"
                            + "o.push(k+' = '+String(localStorage.getItem(k)).slice(0,300));}"
                            + "return o.length?o.join('\\n'):'（本站没有 localStorage）';}catch(e){return '读取失败: '+e;}})()",
                    new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String v) {
                            final String ls = jsUnquote(v);
                            LinearLayout box = new LinearLayout(MainActivity.this);
                            box.setOrientation(LinearLayout.VERTICAL);
                            box.setPadding(dp(14), dp(4), dp(14), dp(4));
                            TextView t = new TextView(MainActivity.this);
                            t.setText("【Cookie】\n" + cookie + "\n\n【localStorage】\n" + ls);
                            t.setTextSize(12f);
                            t.setTextColor(0xFFE6ECF3);
                            t.setTextIsSelectable(true);
                            ScrollView sv = new ScrollView(MainActivity.this);
                            sv.addView(t);
                            box.addView(sv, new LinearLayout.LayoutParams(-1, dp(360)));
                            LinearLayout ops = new LinearLayout(MainActivity.this);
                            ops.setOrientation(LinearLayout.HORIZONTAL);
                            ops.addView(pill("复制 Cookie", new Runnable() { public void run() { copyToClip(cookie); } }));
                            ops.addView(pill("复制本地存储", new Runnable() { public void run() { copyToClip(ls); } }));
                            ops.addView(pill("清空本站存储", new Runnable() {
                                public void run() {
                                    showConfirm("清空本站 Cookie 与 localStorage？退出登录态，不可恢复。", new Runnable() {
                                        public void run() {
                                            try {
                                                android.webkit.CookieManager.getInstance().removeAllCookies(null);
                                                web.evaluateJavascript("try{localStorage.clear();sessionStorage.clear();}catch(e){}", null);
                                                Toast.makeText(MainActivity.this, "已清空", Toast.LENGTH_SHORT).show();
                                            } catch (Throwable ignored) { }
                                        }
                                    });
                                }
                            }));
                            box.addView(ops);
                            showDark("存储 · " + u, box, "关闭", new Runnable() { public void run() { } });
                        }
                    });
        } catch (Throwable t) {
            Toast.makeText(this, "读取失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /* ---------- 网页源码 ---------- */

    private void devViewSource() {
        Toast.makeText(this, "正在读取源码…", Toast.LENGTH_SHORT).show();
        try {
            web.evaluateJavascript("(function(){return document.documentElement.outerHTML;})()",
                    new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String v) {
                            final String html = jsUnquote(v);
                            StringBuilder numbered = new StringBuilder();
                            String[] lines = html.split("\n");
                            int limit = Math.min(lines.length, 3000);
                            for (int i = 0; i < limit; i++) {
                                numbered.append(String.format(java.util.Locale.US, "%4d  ", i + 1))
                                        .append(lines[i]).append("\n");
                                if (numbered.length() > 300000) { numbered.append("\n……（太长，已截断，完整请用「导出」）"); break; }
                            }
                            LinearLayout box = new LinearLayout(MainActivity.this);
                            box.setOrientation(LinearLayout.VERTICAL);
                            box.setPadding(dp(14), dp(4), dp(14), dp(4));
                            TextView t = new TextView(MainActivity.this);
                            t.setText(numbered.toString());
                            t.setTextSize(10.5f);
                            t.setTypeface(android.graphics.Typeface.MONOSPACE);
                            t.setTextColor(0xFFD6DEE8);
                            t.setTextIsSelectable(true);
                            HorizontalScrollView hs = new HorizontalScrollView(MainActivity.this);
                            hs.addView(t);
                            ScrollView sv = new ScrollView(MainActivity.this);
                            sv.addView(hs);
                            box.addView(sv, new LinearLayout.LayoutParams(-1, dp(380)));
                            LinearLayout ops = new LinearLayout(MainActivity.this);
                            ops.setOrientation(LinearLayout.HORIZONTAL);
                            ops.addView(pill("复制源码", new Runnable() { public void run() { copyToClip(html); } }));
                            ops.addView(pill("导出到下载目录", new Runnable() { public void run() { devDumpHtml(); } }));
                            box.addView(ops);
                            showDark("网页源码（带行号）", box, "关闭", new Runnable() { public void run() { } });
                        }
                    });
        } catch (Throwable t) {
            Toast.makeText(this, "读取失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void devRow(LinearLayout list, String name, String desc, final Runnable r) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackgroundDrawable(roundBox(0xFF181E26, 0xFF2A323D, 12));
        TextView n = new TextView(this);
        n.setText(name);
        n.setTextSize(14.5f);
        n.setTextColor(0xFFE6ECF3);
        row.addView(n);
        TextView s = new TextView(this);
        s.setText(desc);
        s.setTextSize(11.5f);
        s.setTextColor(0xFF8D99A8);
        s.setPadding(0, dp(3), 0, 0);
        row.addView(s);
        row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(8);
        list.addView(row, lp);
    }

    /** evaluateJavascript 的返回值是 JSON 编码的字符串，这里还原成原文 */
    private static String jsUnquote(String v) {
        if (v == null) return "";
        try {
            if (v.startsWith("\"")) return new org.json.JSONArray("[" + v + "]").getString(0);
        } catch (Throwable ignored) { }
        return v;
    }

    private void devDumpHtml() {
        Toast.makeText(this, "正在导出本页源码…", Toast.LENGTH_SHORT).show();
        try {
            web.evaluateJavascript("(function(){return document.documentElement.outerHTML;})()",
                    new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String v) {
                            try {
                                String html = jsUnquote(v);
                                String host = "page";
                                try { host = android.net.Uri.parse(web.getUrl()).getHost(); } catch (Throwable ignored) { }
                                if (host == null || host.length() == 0) host = "page";
                                String fn = host + "-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
                                        .format(new java.util.Date()) + ".html";
                                java.io.File f = new java.io.File(downloadDirFile(), fn);
                                java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
                                fo.write(html.getBytes("UTF-8"));
                                fo.close();
                                Toast.makeText(MainActivity.this, "已导出：" + f.getAbsolutePath(), Toast.LENGTH_LONG).show();
                                logMsg("导出源码 " + fn + "（" + fmtSize(f.length()) + "）");
                            } catch (Throwable t) {
                                Toast.makeText(MainActivity.this, "导出失败：" + t.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        }
                    });
        } catch (Throwable t) {
            Toast.makeText(this, "导出失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void devPickStep() {
        if (steps == null || steps.length() == 0) {
            Toast.makeText(this, "当前脚本是空的，先读取或添加步骤", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] items = new String[steps.length()];
        for (int i = 0; i < steps.length(); i++) {
            JSONObject o = steps.optJSONObject(i);
            String ty = o == null ? "" : ScriptStore.labelOf(o.optString("type"));
            String pm = o == null ? "" : o.optString("param");
            if (pm.length() == 0 && o != null) pm = o.optString("text_clicked");
            items[i] = (i + 1) + ". " + ty + (pm.length() == 0 ? "" : "  " + cut(pm, 18));
        }
        new AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("试跑哪一步？（只跑这一步，跑完即停）")
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dd, int which) { testStep(which); }
                }).show();
    }

    /* ---------------- 深色弹窗小部件 ---------------- */

    /** 全屏页面统一用主界面的深蓝紫渐变底，避免设置/书签/代理/下载各是一块纯黑 */
    private void paintAppBg(View v) {
        try { v.setBackgroundDrawable(UiKit.dreamBackground(this)); } catch (Throwable ignored) { }
    }

    private GradientDrawable roundBox(int fill, int stroke, float radius) {
        ThemePack p = UiTheme.pack();
        int a = android.graphics.Color.alpha(fill);
        if (a < 0x30) {
            GradientDrawable clear = new GradientDrawable();
            clear.setColor(0x00000000);
            return clear;
        }
        int r = android.graphics.Color.red(fill);
        int g = android.graphics.Color.green(fill);
        int b = android.graphics.Color.blue(fill);
        int hi = Math.max(r, Math.max(g, b));
        int lo = Math.min(r, Math.min(g, b));
        boolean state = hi - lo > 0x46 || (r > 0xB0 && g < 0x80) || (g > 0xA0 && r < 0x90);
        int radiusDp = (int) Math.max(12f, radius);
        if (state) {
            GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{UiTheme.blend(fill, 0xFFFFFFFF, 0.18f), fill,
                            UiTheme.darken(fill, 0.18f)});
            sg.setCornerRadius(dp(radiusDp));
            sg.setStroke(dp(1), UiTheme.blend(stroke == 0 ? fill : stroke, 0xFFFFFFFF, 0.24f));
            return sg;
        }
        int top = UiTheme.blend(p.card, 0xFFFFFFFF, 0.10f);
        int bottom = UiTheme.darken(p.card, 0.20f);
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, p.card, bottom});
        glass.setCornerRadius(dp(radiusDp));
        glass.setStroke(dp(1), stroke == 0 ? p.stroke : UiTheme.alpha(p.accent, 0x66));
        return glass;
    }

    private EditText darkInput(String title, String hint, String def) {
        EditText et = new EditText(this);
        et.setTextSize(14);
        et.setTextColor(UiTheme.pack().text);
        et.setHintTextColor(UiTheme.pack().textFaint);
        et.setBackgroundDrawable(DreamUi.raised(this, 15, false));
        et.setPadding(dp(14), dp(11), dp(14), dp(11));
        et.setHint(title == null || title.length() == 0 ? hint : title + " · " + hint);
        et.setText(def);
        et.setSingleLine(true);
        et.setSelectAllOnFocus(false);
        return et;
    }

    private LinearLayout wrap(View v) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(8), dp(16), dp(4));
        l.addView(v, new LinearLayout.LayoutParams(-1, dp(50)));
        return l;
    }

    private void showDark(String title, View content, String okText, final Runnable onOk) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(DreamUi.raised(this, 24, true));
        card.setPadding(dp(12), dp(8), dp(12), dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(4), dp(2), dp(2), dp(4));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView kicker = UiKit.text(this, "DREAM UI  ·  SHEET", 9.5f, UiTheme.pack().accent);
        try { kicker.setLetterSpacing(0.18f); } catch (Throwable ignored) { }
        kicker.setTypeface(kicker.getTypeface(), android.graphics.Typeface.BOLD);
        titles.addView(kicker, new LinearLayout.LayoutParams(-1, -2));
        TextView t = UiKit.text(this, title, 20f, UiTheme.pack().text);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setPadding(0, dp(2), 0, 0);
        titles.addView(t, new LinearLayout.LayoutParams(-1, -2));
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(DreamUi.close(this, new Runnable() { public void run() { d.dismiss(); } }),
                new LinearLayout.LayoutParams(dp(38), dp(38)));
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout contentBox = new LinearLayout(this);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        contentBox.setPadding(dp(4), dp(8), dp(4), dp(6));
        contentBox.addView(content, new LinearLayout.LayoutParams(-1, -2));
        card.addView(contentBox, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, dp(8), 0, 0);
        TextView cancel = DreamUi.button(this, "取消", 2, new Runnable() {
            public void run() { d.dismiss(); }
        });
        TextView ok = DreamUi.button(this, okText, 0, new Runnable() {
            public void run() { d.dismiss(); if (onOk != null) onOk.run(); }
        });
        footer.addView(cancel, new LinearLayout.LayoutParams(0, dp(46), 0.7f));
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0, dp(46), 1.3f);
        olp.leftMargin = dp(8);
        footer.addView(ok, olp);
        card.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        int swd = getResources().getDisplayMetrics().widthPixels;
        d.setContentView(card, new LinearLayout.LayoutParams((int) (swd * 0.90f), -2));
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.dimAmount = 0.48f;
            w.setAttributes(wlp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        Window w2 = d.getWindow();
        if (w2 != null) w2.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.90f), WindowManager.LayoutParams.WRAP_CONTENT);
    }

    /* ---------------- 小工具 ---------------- */

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    /** 中间截断：头尾都留，尾巴留得多一点 —— 网址/文件名/长文字的关键信息往往在末尾 */
    private String cutMid(String s, int n) {
        if (s == null) return "";
        s = s.replace("\n", " ");
        if (s.length() <= n) return s;
        int head = (n - 1) / 3;
        int tail = n - 1 - head;
        if (head < 1) head = 1;
        if (tail < 1) tail = 1;
        return s.substring(0, head) + "…" + s.substring(s.length() - tail);
    }

    private String cut(String s, int n) {
        if (s == null) return "";
        return s.length() > n ? s.substring(0, n) + "…" : s;
    }

    private void logMsg(final String m) {
        logMsg(m, true);
    }

    /** show=false：只写进「日志记录」，不刷到底部那一条 */
    /** 纯文件诊断：不弹窗、不看界面也能拿到现场 */
    private void dg(String s) {
        try {
            java.io.File f = new java.io.File(getFilesDir(), "abdiag.txt");
            if (f.length() > 65536) f.delete();
            java.io.FileOutputStream fo = new java.io.FileOutputStream(f, true);
            fo.write((s + "\n").getBytes("UTF-8"));
            fo.close();
        } catch (Throwable ignored) { }
    }

    private void logMsg(final String m, final boolean show) {
        if (m == null) return;
        final String t = m.trim();
        if (t.length() == 0) return;
        /* 私有目录一定可写；外部「自动浏览器/ablog.txt」只在有权限时顺带写一份，
           以前只写外部，权限没给时写失败被静默吞掉，日志就永远停在上一次成功的时刻 */
        String ts0 = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date());
        String line0 = "[" + ts0 + "] " + t + "\n";
        try {
            java.io.File pf = new java.io.File(getFilesDir(), "ablog.txt");
            if (pf.length() > 131072) {
                java.io.File lock = new java.io.File(getFilesDir(), "ablog.old.txt");
                lock.delete();
                pf.renameTo(lock);
            }
            java.io.FileOutputStream lo = new java.io.FileOutputStream(pf, true);
            lo.write(line0.getBytes("UTF-8"));
            lo.close();
        } catch (Throwable ignored) { }
        try {
            if (hasAllFiles()) {
                java.io.File lf = new java.io.File("/storage/emulated/0/自动浏览器/ablog.txt");
                if (lf.length() > 131072) lf.delete();
                java.io.FileOutputStream lo2 = new java.io.FileOutputStream(lf, true);
                lo2.write(line0.getBytes("UTF-8"));
                lo2.close();
            }
        } catch (Throwable ignored) { }
        ui.post(new Runnable() {
            public void run() {
                String ts = new SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(new Date());
                logBuf.append('[').append(ts).append("] ").append(t).append('\n');
                if (logBuf.length() > 24000) logBuf.delete(0, logBuf.length() - 16000);
                if (logBookRefresh != null) {
                    try { logBookRefresh.run(); } catch (Throwable ignored) { }
                }
                if (!show) return;
                if (logView == null || logView.getVisibility() != android.view.View.VISIBLE) return;
                String[] lines = logBuf.toString().trim().split("\n");
                StringBuilder show = new StringBuilder();
                int from = Math.max(0, lines.length - 4);  // 固定 4 行，高度恒定不抖
                for (int i = from; i < lines.length; i++) {
                    if (i > from) show.append('\n');
                    show.append(lines[i]);
                }
                logView.setText(show.toString());
            }
        });
    }

    /* ---------------- 生命周期 ---------------- */

    @Override
    protected void onResume() {
        super.onResume();
        if (freezeBg) {
            /* 只恢复当前窗和真正在跑的窗口；空闲窗口保持冻结，避免一回到前台几十个页面一起醒。 */
            for (int i = 0; i < winStore.webs.size(); i++) {
                if (i != tabCur && !hasRunningCtx(i)) continue;
                WebView vw = winStore.webs.get(i);
                if (vw != null) { try { vw.onResume(); } catch (Throwable ignored) { } }
            }
            freezeIdleWindows();
        } else {
            resumeAllWindows();
        }
        // 离开超过 30 分钟：网页大概率已被系统回收，提前说一声，免得以为是脚本卡了
        if (bgAtMs > 0) {
            long gone = System.currentTimeMillis() - bgAtMs;
            bgAtMs = 0;
            if (gone >= 30L * 60L * 1000L) {
                int min = (int) (gone / 60000L);
                Toast.makeText(this, "离开了 " + min + " 分钟，网页可能已失效；若页面空白请点刷新或重进网址", Toast.LENGTH_LONG).show();
                logMsg("（前台）后台 " + min + " 分钟后回来，提示网页可能失效");
            }
        }
        if (recording) injectRecorder();
        final android.content.SharedPreferences sp = getSharedPreferences("ab_ui", 0);
        if (!hasAllFiles() && !sp.getBoolean("asked_all_files", false)) {
            sp.edit().putBoolean("asked_all_files", true).apply();
            ui.postDelayed(new Runnable() {
                public void run() { askAllFiles(); }
            }, 1600);
        }
    }

    @Override
    protected void onPause() {
        bgAtMs = System.currentTimeMillis();
        // 退到后台就把内存里的脚本、设置落盘，避免被系统直接杀掉时丢改动
        try { saveData(); } catch (Throwable ignored) { }
        try { saveWindowSnapshot(); } catch (Throwable ignored) { }
        try { saveWinCookieJars(); } catch (Throwable ignored) { }
        for (int i = 0; i < winStore.webs.size(); i++) {
            WebView vw = winStore.webs.get(i);
            if (vw == null) continue;
            /* 4.14.94：正在走步骤的窗口不能跟着 Activity 一起 onPause，
               否则前台服务还在、脚本却停了。只暂停空闲/已暂停的窗口。 */
            if (isActiveRunWin(i)) continue;
            try { vw.onPause(); } catch (Throwable ignored) { }
        }
        super.onPause();
    }

    @Override
    /** 系统喊内存紧：先还掉“可再生”的大块（验证码会话、翻译缓存），别等被系统杀 */
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        try {
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                OcrDddd idle = OcrDddd.peek();
                if (idle != null) idle.releaseIdle(60000);
                WebTranslate.trimMemory();
                /* 4.14.95：不设窗口硬上限，低内存时只回收后台空闲 WebView 的渲染内存，
                   不销毁窗口、不丢页面；正在跑脚本的窗口和当前窗口跳过。 */
                for (int i = 0; i < winStore.webs.size(); i++) {
                    if (i == tabCur || isActiveRunWin(i)) continue;
                    WebView vw = winStore.webs.get(i);
                    if (vw != null) { try { vw.freeMemory(); } catch (Throwable ignored) { } }
                }
                enforceWarmPool();
            }
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
                OcrDddd now = OcrDddd.peek();
                if (now != null) now.releaseNow();
            }
        } catch (Throwable ignored) { }
    }

    public void onLowMemory() {
        super.onLowMemory();
        try { OcrDddd now2 = OcrDddd.peek(); if (now2 != null) now2.releaseNow(); WebTranslate.trimMemory(); } catch (Throwable ignored) { }
    }

    protected void onDestroy() {
        dlWatchAlive = false;
        try { saveWindowSnapshot(); } catch (Throwable ignored) { }
        try { saveWinCookieJars(); } catch (Throwable ignored) { }
        ui.removeCallbacksAndMessages(null);
        try { stopService(new Intent(this, KeepAliveService.class)); } catch (Throwable ignored) { }
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Throwable ignored) { }
        wakeLock = null;
        for (int i = 0; i < winStore.webs.size(); i++) {
            WebView vw = winStore.webs.get(i);
            if (vw == null) continue;
            try { vw.onPause(); } catch (Throwable ignored) { }
            try { vw.loadUrl("about:blank"); } catch (Throwable ignored) { }
            try { vw.destroy(); } catch (Throwable ignored) { }
        }
        WebView last = web;
        if (last != null && !winStore.webs.contains(last)) {
            try { last.onPause(); } catch (Throwable ignored) { }
            try { last.destroy(); } catch (Throwable ignored) { }
        }
        winStore.clearWebViews();
        web = null;
        super.onDestroy();
    }

    /* ---------------- 适配器 ---------------- */

    private class StepAdapter extends BaseAdapter {
        public int getCount() { return steps.length(); }
        public Object getItem(int p) { return p >= steps.length() ? null : steps.optJSONObject(p); }
        public long getItemId(int p) { return p; }
        public int getViewTypeCount() { return 1; }

        public View getView(int pos, View cv, ViewGroup parent) {
          try {
            if (cv == null || cv.findViewById(R.id.step_param) == null)
                cv = LayoutInflater.from(MainActivity.this).inflate(R.layout.row_step, parent, false);
            JSONObject o = steps.optJSONObject(pos);
            if (o == null) o = ScriptStore.newStep(ScriptStore.T_SLEEP);
            TextView handle = cv.findViewById(R.id.step_handle);
            if (handle != null) {
                final int hp = pos;
                handle.setOnTouchListener(new View.OnTouchListener() {
                    public boolean onTouch(View v, MotionEvent e) {
                        if (e.getAction() == MotionEvent.ACTION_DOWN) {
                            if (running) {
                                Toast.makeText(MainActivity.this, "执行中不能调整顺序，先点「暂停」或「停止」", Toast.LENGTH_SHORT).show();
                                return true;
                            }
                            if (selMode) {
                                Integer key = Integer.valueOf(hp);
                                if (selSet.contains(key)) selSet.remove(key); else selSet.add(key);
                                adapter.notifyDataSetChanged();
                                stepCount.setText("已选 " + selSet.size() + " 步 · 点此删除");
                                return true;
                            }
                            dragPos = hp;
                            v.setAlpha(0.45f);
                            try { stepList.setEnabled(false); } catch (Throwable ignored) { }
                            return true;
                        }
                        if (dragPos < 0) return false;
                        if (e.getAction() == MotionEvent.ACTION_MOVE) {
                            int ty = (int) e.getRawY();
                            int to = stepList.pointToPosition((int) e.getRawX(), ty);
                            if (to >= 0 && to < steps.length()) moveStepTo(dragPos, to);
                            return true;
                        }
                        if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                            int from = dragPos;
                            dragPos = -1;
                            v.setAlpha(1f);
                            try { stepList.setEnabled(true); } catch (Throwable ignored) { }
                            if (from >= 0) {
                                if (e.getAction() == MotionEvent.ACTION_UP) {
                                    saveData();
                                    logMsg("（列表）第 " + (from + 1) + " 步移到第 " + (currentDragEnd + 1) + " 位");
                                }
                                currentDragEnd = -1;
                                refreshAll();
                            }
                            return true;
                        }
                        return false;
                    }
                });
            }
            TextView idx = cv.findViewById(R.id.step_index);
            TextView repBadge = cv.findViewById(R.id.step_rep);
            TextView type = cv.findViewById(R.id.step_type);
            TextView param = cv.findViewById(R.id.step_param);
            boolean selOn = selMode && selSet.contains(Integer.valueOf(pos));
            cv.setBackgroundColor(selOn ? 0x336FA8F5 : 0x00000000);
            boolean done = doneSet.contains(pos) && pos != hlIdx && !isFailStep(pos);
            idx.setText(selOn ? "✓" : (done ? "✓" : String.valueOf(pos + 1)));
            // 序号到三位数（100 步以上）塞不进 15dp 正圆，换等高的圆角胶囊，避免 3 位数被压成两行
            int numNow = pos + 1;
            if (!done && numNow >= 100) {
                idx.setBackgroundResource(R.drawable.bg_step_num_wide);
                idx.setPadding(dp(4), 0, dp(4), 0);
                idx.setTextSize(7.5f);
                /* 序号在 FrameLayout 里，LayoutParams 是 FrameLayout$LayoutParams，
                   之前强转 LinearLayout$LayoutParams 直接 ClassCastException（读取后整片崩的原因） */
                ViewGroup.LayoutParams ilp = idx.getLayoutParams();
                ilp.width = dp(26);
                idx.setLayoutParams(ilp);
            } else {
                idx.setBackgroundResource(R.drawable.bg_step_num);
                idx.setPadding(0, 0, 0, 0);
                idx.setTextSize(8.5f);
                ViewGroup.LayoutParams ilp = idx.getLayoutParams();
                ilp.width = dp(15);
                idx.setLayoutParams(ilp);
            }
            idx.setTextColor(done ? 0xFF5FD08A : (pos == hlIdx ? 0xFF8FB4FF : (isFailStep(pos) ? 0xFFFF7B7B : 0xFFA9B6C8)));
            int repN = o.optInt("repeat", 0);
            int limN = o.optInt("limit", 0);
            int limLeft = limN;
            if (limN > 0) {
                String lk = pos + "|" + o.optString("type") + "|" + o.optString("param", "") + "|" + o.optString("btn", "");
                int used = stepRuns.containsKey(lk) ? stepRuns.get(lk).intValue() : 0;
                limLeft = Math.max(0, limN - used);
            }
            if (repBadge != null) {
                if (repN > 1 || limN > 0) {
                    Integer left = repLeft.get(pos);
                    int show = left == null ? repN : left;
                    if (show < 0) show = 0;
                    String badge;
                    boolean vis = true;
                    if (repN > 1 && limN > 0) badge = show + "/" + limLeft; // 剩下的重复次数 / 剩余可执行次数
                    else if (repN > 1) { badge = String.valueOf(show); vis = show > 0; }
                    else { badge = "限" + limLeft; vis = limLeft > 0; }      // 只设了限制次数：显示还剩几次，用满后角标隐藏
                    repBadge.setText(badge);
                    // 「限5」「3/5」这类 3 个字以上的角标塞不进 12dp 正圆，换成等高的圆角胶囊，避免被裁
                    if (badge.length() > 2) {
                        try {
                            repBadge.setBackgroundResource(R.drawable.bg_step_rep_wide);
                            repBadge.setPadding(dp(3), 0, dp(3), 0);
                            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, dp(12));
                            lp.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
                            repBadge.setLayoutParams(lp);
                        } catch (Throwable ignored) { }
                    } else {
                        try {
                            repBadge.setBackgroundResource(R.drawable.bg_step_rep);
                            repBadge.setPadding(0, 0, 0, 0);
                            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(dp(12), dp(12));
                            lp.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
                            repBadge.setLayoutParams(lp);
                        } catch (Throwable ignored) { }
                    }
                    repBadge.setVisibility(vis ? android.view.View.VISIBLE : android.view.View.GONE);
                } else {
                    repBadge.setVisibility(android.view.View.GONE);
                }
            }
            String ty = o.optString("type");
            type.setText(ScriptStore.labelOf(ty));
            String p = o.optString("param", "");
            if (ScriptStore.T_CLICK_TEXT.equals(ty)) {
                String c = o.optString("text_clicked", "");
                if (c.length() > 0) p = c;
            } else if (ScriptStore.T_CAPTCHA.equals(ty)) {
                String mode = o.optString("cap_mode", "0");
                p = "1".equals(mode) ? "打码接口" : "内置识别";
                String capPos = o.optString("text_before", o.optString("text_behind", ""));
                if (capPos.trim().length() > 0 && p.length() < 10) p = p + " · " + capPos.trim();
            } else if (ScriptStore.T_SUBMIT.equals(ty)) {
                String[] ins = o.optString("inputlist", o.optString("param", "")).split("\n");
                String first = "";
                int cnt = 0;
                for (int k = 0; k < ins.length; k++) {
                    String v = ins[k].trim();
                    if (v.length() > 0) { cnt++; if (first.length() == 0) first = v; }
                }
                if (first.length() > 0) {
                    p = cnt > 1 ? (first + " 等" + cnt + "项") : first;
                } else {
                    p = o.optString("but_str", o.optString("btn", ""));
                    if (p.length() == 0) p = "提交";
                }
            }
            if (p.length() == 0) p = ScriptStore.T_RELOAD.equals(ty) ? "当前页面" : "—";
            /* 4.14.90「完整显示子脚本」：逻辑步骤把真假分支脚本直接标在行上，不用点进去猜 */
            if (uiFlag("show_sub", true)
                    && (ScriptStore.T_LOGIC_TEXT.equals(ty) || ScriptStore.T_LOGIC_TIME.equals(ty)
                    || ScriptStore.T_LOGIC_NUM.equals(ty) || ScriptStore.T_COMPARE_NUM.equals(ty))) {
                String tr = o.optString("run_true", "").trim();
                String fa = o.optString("run_false", "").trim();
                if (tr.length() > 0 || fa.length() > 0) {
                    p = p + " · 真:" + (tr.length() == 0 ? "继续" : tr) + " 假:" + (fa.length() == 0 ? "继续" : fa);
                }
            }
            param.setText(cutMid(p, uiFlag("show_sub", true) ? 34 : 18));
            boolean off = o.optBoolean("disabled", false) || o.optBoolean("off", false);
            TextView dl = cv.findViewById(R.id.step_delay);
            if (dl != null) {
                int dly = o.optInt("delay", 0);
                if (dly > 0 && !off) {
                    dl.setText(dly >= 1000 ? (String.format("%.1f", dly / 1000f) + "s") : (dly + "ms"));
                    dl.setVisibility(android.view.View.VISIBLE);
                } else {
                    dl.setVisibility(android.view.View.GONE);
                }
            }
            boolean hl = pos == hlIdx;
            boolean bad = isFailStep(pos);
            // 禁用/被开关关闭的步骤整行压暗，一眼能看出这一步不会执行
            cv.setAlpha(off ? (hl ? 0.85f : 0.42f) : 1f);
            cv.setBackgroundColor(hl ? 0x333D7BFF : (bad ? 0x33FF4D4F : 0x00000000));
            type.setTextColor(hl ? 0xFF8FB4FF : (bad ? 0xFFFF7B7B : 0xFFA9B6C8));
            param.setTextColor(hl ? 0xFFFFFFFF : (bad ? 0xFFFFC9C9 : 0xFFF0F0F0));
            return cv;
          } catch (Throwable t) {
            /* 某一步数据异常时退回一行简单文本，绝不让整个浏览器因为列表渲染闪退 */
            logMsg("（列表）第 " + (pos + 1) + " 步渲染异常：" + t);
            TextView fallback = new TextView(MainActivity.this);
            fallback.setText((pos + 1) + ". （此步数据异常，长按可删除）");
            fallback.setTextSize(12f);
            fallback.setTextColor(0xFFFF9A9A);
            fallback.setPadding(dp(12), dp(10), dp(12), dp(10));
            return fallback;
          }
        }
    }

    /** 原版列表那种小字明细：是否启用 / 脚本类型 / 多个筛选 / 按钮文字 / 输入框N … */

    private void trProg(int filled, int total) {
        trProgCnt += filled;
        if (trTotalSeg <= 0) trTotalSeg = total;
        if (trTotalSeg < 40) {
            if (trProgCnt >= 40 && trProgCnt / 40 > trLastPct) {
                trLastPct = trProgCnt / 40;
                logMsg("网页翻译：已译 " + trProgCnt + " 段", false);
            }
            return;
        }
        int pct = (int) (trProgCnt * 100L / trTotalSeg);
        if (pct > 100) pct = 100;
        if (pct >= trLastPct + 10) {
            trLastPct = pct;
            logMsg("网页翻译：已译 " + trProgCnt + "/" + trTotalSeg + " 段（" + pct + "%）", false);
        }
    }

    /* ---------------- JS 桥 ---------------- */

    public class Bridge {
        /* 4.15.0：Bridge 持有自己的 WebView，回调时反查窗口，不保存可变下标 */
        private final WebView view;
        public Bridge(WebView v) { this.view = v; }

        /** 审查元素：网页里点选某个元素后，把它的标签/类名/文本/HTML 回传到这里 */
        @JavascriptInterface
        public void devPick(final String json) {
            ui.post(new Runnable() {
                public void run() { showDevPickResult(json); }
            });
        }

        /** 找可用地址：从失败网址反推关键词，去搜索引擎翻，再逐个探测哪些真的能打开 */
        @JavascriptInterface
        public void findLive(final String failUrl, final String host, final String kw) {
            new Thread(new Runnable() {
                public void run() {
                    java.util.List<String[]> items = new java.util.ArrayList<String[]>();
                    String q = "";
                    String searchUrl = "";
                    String core = "";
                    try {
                        q = liveSearchQuery(host, failUrl, kw);
                        searchUrl = "https://www.baidu.com/s?wd=" + android.net.Uri.encode(host == null ? q : host);
                        core = liveCore(host, kw);
                        /* 以域名为唯一线索：先做解析体检，活着就直接用它的地址，死的说清死因 */
                        String note = "";
                        try { note = dnsVerdict(host, items); } catch (Throwable ignored) { }
                        pushLive(q, searchUrl, items, note);
                    } catch (Throwable ignored) { }
                }
            }).start();
        }

        @JavascriptInterface
        public void copyText(final String t) {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("url", t == null ? "" : t));
                runOnUiThread(new Runnable() {
                    public void run() {
                        try { Toast.makeText(MainActivity.this, "网址已复制", Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
                    }
                });
            } catch (Throwable ignored) { }
        }

        @JavascriptInterface
        public void trStart(final int n) {
            runOnUiThread(new Runnable() {
                public void run() {
                    transStartedLoad = loadAt;
                    trTotalSeg = n < 0 ? 0 : n;
                    trProgCnt = 0;
                    trLastPct = -1;
                    if (n <= 0) { hideTrCover(); logMsg("网页翻译：本页无需翻译", false); return; }
                    showTrCover();
                    logMsg("网页翻译：已提交 " + n + " 段文字，正在译成中文…", false);
                }
            });
        }

        @JavascriptInterface
        public void trFront() {
            runOnUiThread(new Runnable() {
                public void run() {
                    hideTrCover();
                    logMsg("网页翻译：首屏已显示中文，其余段落后台继续补译", false);
                }
            });
        }

        @JavascriptInterface
        public void trDone() {
            runOnUiThread(new Runnable() {
                public void run() {
                    hideTrCover();
                    logMsg("网页翻译：本页翻译完成", false);
                    WebTranslate.flushPack();
                    try {
                        String t = web.getTitle();
                        if (t != null && t.length() > 0 && !urlBar.hasFocus()) urlBar.setText(t);
                    } catch (Throwable ignored) { }
                }
            });
        }

        private boolean sane(String src, String zh) {
            if (src == null || zh == null) return false;
            String s = zh.trim();
            if (s.length() == 0) return false;
            boolean zhHan = false;
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c >= 0x4e00 && c <= 0x9fa5) { zhHan = true; break; }
            }
            boolean srcLatin = false;
            int run = 0;
            for (int i = 0; i < src.length(); i++) {
                char c = src.charAt(i);
                if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                    run++;
                    if (run >= 2) { srcLatin = true; break; }
                } else run = 0;
            }
            if (srcLatin && !zhHan) return false;
            if (src.length() >= 25 && s.length() * 4 < src.length()) return false;
            return true;
        }

        private void putAt(JSONArray a, int i, String v) {
            try { a.put(i, v); } catch (Throwable ignored) { }
        }

        @JavascriptInterface
        public void toast(final String m) {
            ui.post(new Runnable() { public void run() { Toast.makeText(MainActivity.this, m, Toast.LENGTH_SHORT).show(); } });
        }

        @JavascriptInterface
        public void log(final String m) {
            logMsg(m);
        }

        /** 交给系统浏览器打开（内置浏览器被站点拦下时用） */
        @JavascriptInterface
        public void openSys(final String u) {
            ui.post(new Runnable() {
                public void run() {
                    try {
                        Intent it = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u));
                        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(it);
                        Toast.makeText(MainActivity.this, "已交给系统浏览器打开", Toast.LENGTH_SHORT).show();
                    } catch (Throwable t) {
                        Toast.makeText(MainActivity.this, "没有可用的系统浏览器", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        /** 「点页取元素」：页面点中的元素回调 */
        @JavascriptInterface
        public void pick(final String json) {
            ui.post(new Runnable() {
                public void run() {
                    JSONObject p = new JSONObject();
                    try { p = new JSONObject(json == null ? "{}" : json); } catch (Exception ignored) { }
                    String tag = p.optString("tag", "");
                    String kind = tag.equals("img") ? "i" : tag.equals("a") ? "a" : "n";
                    String sel = p.optString("sel", tag);
                    logMsg("点选元素：" + sel, false);
                    showElOps(-1, kind, sel, p.optString("txt", ""));
                }
            });
        }

        @JavascriptInterface
        public void stepDone(final String result) {
            ui.post(new Runnable() {
                public void run() {
                    RunCtx c = ctxOf(view);
                    if (c == null || !c.running) return;
                    enterCtx(c);
                    try {
                        if (!stepPending || !running) return;
                        stepPending = false;
                        token++;
                        if (result == null || !result.startsWith("FAIL")) {
                            okRound++;
                        }
                        if (devMode) logMsg("　　[dev] stepDone → " + result, false);
                        if (result != null && result.startsWith("FAIL")) {
                            failCount++;
                            failRound++;
                            logMsg("✖ 这一步失败：" + result);
                            JSONObject bad = runSteps == null ? null : runSteps.optJSONObject(runIdx);
                            int bi = matchHlIdx(bad);
                            if (bi < 0) bi = runIdx;
                            if (bi >= 0) {
                                failIdx = bi;
                                failReason = result;
                                try {
                                    String sn = String.valueOf(bi + 1);
                                    if (!failLines.contains(sn)) failLines.add(sn);
                                } catch (Throwable ignored) { }
                                try { if (adapter != null) adapter.notifyDataSetChanged(); } catch (Throwable ignored) { }
                            }
                            boolean stopOnFail = getSharedPreferences("ab_ui", 0).getBoolean("fail_stop", false);
                            JSONArray failSteps = c.scriptData == null ? null : c.scriptData.optJSONArray("failSteps");
                            boolean hasFailPlan = failSteps != null && failSteps.length() > 0;
                            if (stopOnFail && !hasFailPlan) {
                                logMsg("■ 已停止：你在设置里开了「某步失败就停止」");
                                stopRun("第 " + (bi >= 0 ? bi + 1 : runIdx + 1) + " 步失败");
                                return;
                            }
                            logMsg("（失败继续）第 " + (bi >= 0 ? bi + 1 : runIdx + 1)
                                    + " 步已标红，脚本继续走下一步；要停就手动点停止");
                        }
                        advance();
                    } finally {
                        leaveCtx(c);
                    }
                }
            });
        }

        @JavascriptInterface
        public void rec(final String type, final String param, final String index, final String exact) {
            ui.post(new Runnable() {
                public void run() {
                    if (!recording) return;
                    int idx = 0;
                    try { idx = Integer.parseInt(index); } catch (Exception ignored) { }
                    addRecordedStep(type, param, idx, "1".equals(exact));
                }
            });
        }

        /** 网页翻译：一批文本先在缓存里过一遍，剩下的合并成一到多个请求，最后回灌页面 */
        private final java.util.concurrent.ExecutorService trPool =
                java.util.concurrent.Executors.newFixedThreadPool(4);

        @JavascriptInterface
        public void tr(final String idsJson, final String textsJson) {
            if (idsJson == null || textsJson == null) return;
            final String idj = idsJson;
            try {
                final JSONArray texts = new JSONArray(textsJson);
                final int n = texts.length();
                final JSONArray out = new JSONArray();
                for (int i = 0; i < n; i++) putAt(out, i, "");
                java.util.ArrayList<Integer> miss = new java.util.ArrayList<Integer>();
                for (int i = 0; i < n; i++) {
                    String src = texts.optString(i, "");
                    String hit = WebTranslate.cached(src);
                    if (hit != null && hit.length() > 0) putAt(out, i, hit);
                    else miss.add(i);
                }
                java.util.ArrayList<java.util.ArrayList<Integer>> parts =
                        new java.util.ArrayList<java.util.ArrayList<Integer>>();
                java.util.ArrayList<Integer> cur = null;
                int chars = 0;
                for (int p = 0; p < miss.size(); p++) {
                    String src = texts.optString(miss.get(p), "");
                    int bl = src.length();
                    try { bl = src.getBytes("UTF-8").length; } catch (Throwable ignored) { }
                    if (cur == null || chars + bl > 800 || (cur != null && cur.size() >= 6)) {
                        cur = new java.util.ArrayList<Integer>();
                        parts.add(cur);
                        chars = 0;
                    }
                    cur.add(miss.get(p));
                    chars += bl + 1;
                }
                final int totalParts = parts.size();
                final java.util.concurrent.atomic.AtomicInteger left =
                        new java.util.concurrent.atomic.AtomicInteger(totalParts);
                final long t0 = System.currentTimeMillis();
                if (totalParts == 0) { afterTr(idj, out, n); return; }
                for (int pi = 0; pi < totalParts; pi++) {
                    final java.util.ArrayList<Integer> part = parts.get(pi);
                    trPool.execute(new Runnable() {
                        public void run() {
                            long ts = System.currentTimeMillis();
                            int ok = 0;
                            try {
                                java.util.ArrayList<String> srcs = new java.util.ArrayList<String>();
                                for (int k = 0; k < part.size(); k++) srcs.add(texts.optString(part.get(k), ""));
                                java.util.List<String> cy = WebTranslate.caiyun(srcs);
                                if (cy != null && cy.size() == srcs.size()) {
                                    for (int k = 0; k < part.size(); k++) {
                                        String src = srcs.get(k);
                                        String tv = cy.get(k);
                                        if (tv == null) continue;
                                        tv = tv.trim();
                                        if (tv.length() == 0) continue;
                                        if (!sane(src, tv)) continue;
                                        synchronized (out) { putAt(out, part.get(k), tv); }
                                        WebTranslate.putCache(src, tv);
                                        ok++;
                                    }
                                    return;
                                }
                                StringBuilder sb = new StringBuilder();
                                for (int k = 0; k < part.size(); k++) {
                                    if (k > 0) sb.append('\n');
                                    sb.append(texts.optString(part.get(k), ""));
                                }
                                String zh = WebTranslate.oneRaw(sb.toString());
                                String[] lines = zh == null ? null : zh.split("\n");
                                if (lines != null && lines.length == part.size()) {
                                    for (int k = 0; k < part.size(); k++) {
                                        String src = texts.optString(part.get(k), "");
                                        String t = lines[k].trim();
                                        if (t.length() > 0 && sane(src, t)) {
                                            synchronized (out) { putAt(out, part.get(k), t); }
                                            WebTranslate.putCache(src, t);
                                            ok++;
                                        }
                                    }
                                } else {
                                    for (int k = 0; k < part.size(); k++) {
                                        String src = texts.optString(part.get(k), "");
                                        String t = WebTranslate.one(src);
                                        if (t != null && t.length() > 0 && sane(src, t)) {
                                            synchronized (out) { putAt(out, part.get(k), t); }
                                            ok++;
                                        }
                                    }
                                }
                            } catch (Throwable ignored) {
                            } finally {
                                final String emsg = "网页翻译：块 " + part.size() + " 段 用时 "
                                        + ((System.currentTimeMillis() - ts) / 1000) + "s 成功 " + ok;
                                ui.post(new Runnable() { public void run() { logMsg(emsg, false); } });
                                if (left.decrementAndGet() == 0) {
                                    afterTr(idj, out, n);
                                    final long el = (System.currentTimeMillis() - t0) / 1000;
                                    ui.post(new Runnable() { public void run() {
                                        logMsg("网页翻译：本批 " + n + " 段请求全部结束，共 " + el + "s", false); } });
                                }
                            }
                        }
                    });
                }
            } catch (Throwable ignored) { }
        }

        /** 一批处理完：算进度、回灌页面、把新译文刷进本地站点包 */
        private final java.util.concurrent.ConcurrentLinkedQueue<String[]> trOutQ =
                new java.util.concurrent.ConcurrentLinkedQueue<String[]>();

        /** 诊断：JS 直接写文件，绕开日志弹窗 */
        @JavascriptInterface
        public void diag(String s) {
            try {
                java.io.File f = new java.io.File(MainActivity.this.getFilesDir(), "abdiag.txt");
                if (f.length() > 65536) f.delete();
                java.io.FileOutputStream fo = new java.io.FileOutputStream(f, true);
                fo.write((s + "\n").getBytes("UTF-8"));
                fo.close();
            } catch (Throwable t) { }
        }

        /** 页面链接点击 → 由 App 主动加载，绕开 WebView 的点击/拦截乱象 */
        /** 带按钮文字的版本：用来记住“用户点的是哪个游戏/哪个入口”，找活链时当搜索词 */
        @JavascriptInterface
        public void openUrl(final String u, final String label) {
            try {
                if (label != null) {
                    lastClickLabel = label.trim();
                    lastClickLabelAt = System.currentTimeMillis();
                }
            } catch (Throwable ignored) { }
            openUrl(u);
        }

        @JavascriptInterface
        public void openUrl(final String u) {
            ui.post(new Runnable() {
                public void run() {
                    try {
                        if (u != null && u.length() > 0) {
                            dg("OPN " + u);
                            web.loadUrl(u);
                        }
                    } catch (Throwable ignored) { }
                }
            });
        }

        @JavascriptInterface
        public void inv() {
            ui.post(new Runnable() {
                public void run() {
                    try { web.invalidate(); } catch (Throwable ignored) { }
                }
            });
        }

        /** 页面轮询取回翻译结果：不依赖 evaluateJavascript 回灌，避免回调丢失 */
        @JavascriptInterface
        public String pollTr() {
            String[] p = trOutQ.poll();
            if (p == null) return "";
            try {
                return "{\"i\":" + JSONObject.quote(p[0]) + ",\"r\":" + JSONObject.quote(p[1]) + "}";
            } catch (Throwable t) { return ""; }
        }

        private void afterTr(String idj, JSONArray out, int n) {
            int filled = 0;
            for (int i = 0; i < out.length(); i++) {
                if (out.optString(i, "").length() > 0) filled++;
            }
            final int nf = filled;
            ui.post(new Runnable() { public void run() { trProg(nf, n); } });
            final String res = out.toString();
            trOutQ.add(new String[]{idj, res});
            ui.post(new Runnable() {
                public void run() {
                    try {
                        web.evaluateJavascript("try{window.__AB_TR_DONE&&window.__AB_TR_DONE("
                                + org.json.JSONObject.quote(idj) + "," + org.json.JSONObject.quote(res) + ");}catch(e){}", null);
                    } catch (Throwable ignored) { }
                }
            });
            ui.post(new Runnable() {
                public void run() {
                    try {
                        web.evaluateJavascript("var it=(document.body&&document.body.innerText)||'';window.__AB_WCN=0;"
                              + "var tc=(document.body&&document.body.textContent)||'';"
                              + "var a=(it.match(/[\\u4e00-\\u9fff]/g)||[]).length;"
                              + "var b=(tc.match(/[\\u4e00-\\u9fff]/g)||[]).length;"
                              + "var el=document.querySelectorAll('*').length;"
                              + "var tx=0;var tw=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT,null,false);while(tw.nextNode())tx++;"
                              + ";"
                              + "'|可'+a+'|全'+b+'|元'+el+'|文'+tx",
                                new android.webkit.ValueCallback<String>() {
                                    public void onReceiveValue(String v) { logMsg("tr-diag " + v, false); }
                                });
                        web.invalidate();
                    } catch (Throwable ignored) { }
                }
            });
            WebTranslate.flushPack();
        }

        @JavascriptInterface
        public void gmXhr(final String id, final String method, final String url, final String headersJson, final String body) {
            new Thread(new Runnable() {
                public void run() {
                    int code = 0;
                    String text = "";
                    String m = (method == null || method.length() == 0) ? "GET" : method.toUpperCase();
                    try {
                        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                        c.setConnectTimeout(15000);
                        c.setReadTimeout(25000);
                        c.setInstanceFollowRedirects(true);
                        c.setRequestMethod(m);
                        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13; " + android.os.Build.MODEL
                                + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36");
                        if (headersJson != null && headersJson.length() > 2) {
                            try {
                                JSONObject h = new JSONObject(headersJson);
                                java.util.Iterator<String> it = h.keys();
                                while (it.hasNext()) {
                                    String k = it.next();
                                    try { c.setRequestProperty(k, h.optString(k, "")); } catch (Throwable ignored) { }
                                }
                            } catch (Throwable ignored) { }
                        }
                        if (body != null && body.length() > 0 && !m.equals("GET") && !m.equals("HEAD")) {
                            c.setDoOutput(true);
                            java.io.OutputStream os = c.getOutputStream();
                            os.write(body.getBytes("UTF-8"));
                            os.flush();
                            os.close();
                        }
                        code = c.getResponseCode();
                        java.io.InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
                        if (is != null) {
                            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = is.read(buf)) > 0) {
                                bo.write(buf, 0, n);
                                if (bo.size() > 4000000) break;
                            }
                            is.close();
                            text = bo.toString("UTF-8");
                        }
                    } catch (Throwable t) {
                        code = 0;
                        text = "";
                    }
                    final int fc = code;
                    final String ft = text;
                    ui.post(new Runnable() {
                        public void run() {
                            try {
                                web.evaluateJavascript("window.__AB_GM_XHR&&window.__AB_GM_XHR("
                                        + JSONObject.quote(id) + "," + fc + "," + JSONObject.quote(ft) + ");", null);
                            } catch (Throwable ignored) { }
                        }
                    });
                }
            }).start();
        }

        @JavascriptInterface
        public void openPanel() {
            ui.post(new Runnable() { public void run() { setPanel(true); } });
        }

        @JavascriptInterface
        public void startRecord() {
            ui.post(new Runnable() { public void run() { if (!recording) toggleRecord(); } });
        }

        @JavascriptInterface
        public String info() {
            return "AutoBrowserPro/3.1";
        }
    }
}
