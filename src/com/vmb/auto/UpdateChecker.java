package com.vmb.auto;

import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.DialogInterface;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 版本更新：启动时静默拉取更新描述 JSON，发现更高 versionCode 就进弹窗。
 * JSON 形如 {"versionCode":459,"versionName":"4.14.48","url":"https://.../xxx.apk","notes":"更新说明"}
 * 更新地址可在 设置 → 关于 → 检查更新 里长按修改。
 */
public class UpdateChecker {

    public static final String DEFAULT_URL = "https://raw.githubusercontent.com/A-9420/autobrowserpro-update/main/update.json";
    /** 旧的内置地址（内容停在 4.14.48），用户存过就自动换成新地址 */
    private static final String OLD_DEFAULT = "https://aka.doubaocdn.com/s/HfvoacJ6sh";
    /** 曾经编译进旧安装包的一次性地址，读到就换稳定地址 */
    private static final String[] OLD_ONE_OFF = {
            "https://aka.doubaocdn.com/s/5A4Vx0EEvL",
            "https://aka.doubaocdn.com/s/sttUjmAPyN"
    };

    /** 有效更新地址：没配过或还是旧内置地址，都用最新内置地址 */
    public static String effectiveUrl(Context ctx) {
        String u = ctx.getSharedPreferences("ab_ui", 0).getString("update_url", DEFAULT_URL);
        String t = u == null ? "" : u.trim();
        if (t.length() == 0 || OLD_DEFAULT.equals(t)) return DEFAULT_URL;
        for (String old : OLD_ONE_OFF) if (old.equals(t)) return DEFAULT_URL;
        return t;
    }

    public static void check(final Context ctx, final boolean manual) {
        final android.content.SharedPreferences sp = ctx.getSharedPreferences("ab_ui", 0);
        final String addr = effectiveUrl(ctx);
        if (addr == null || addr.trim().length() == 0) {
            if (manual) toast(ctx, "还没填更新地址：设置 → 关于 → 检查更新 → 修改更新地址");
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                int cur = 0;
                try {
                    cur = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionCode;
                } catch (Throwable ignored) { }
                final int fcur = cur;
                final int ignore = sp.getInt("update_ignore", 0);
                String[] tries = candidates(addr.trim());
                JSONObject best = null;
                int bestVc = -1;
                String reason = null;
                for (String u : tries) {
                    try {
                        JSONObject o = fetch(u);
                        int vc = o.optInt("versionCode", 0);
                        /* 缓存里的旧版本不能当成"已是最新"：取所有源里版本号最大的那个 */
                        if (vc > bestVc) { best = o; bestVc = vc; }
                        if (vc > fcur && ignore != vc) break;
                    } catch (Throwable t) {
                        reason = friendly(t);
                    }
                }
                if (best == null) {
                    final String r = reason == null ? "网络不给力，更新信息没拉下来" : reason;
                    if (manual) new Handler(Looper.getMainLooper()).post(new Runnable() {
                        public void run() { showFailDialog(ctx, r, addr); }
                    });
                    return;
                }
                final JSONObject obj = best;
                final int vc = bestVc;
                final String vn = obj.optString("versionName", "");
                final String apk = obj.optString("url", "");
                final String notes = obj.optString("notes", "");
                if (vc > fcur && ignore != vc) {
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        public void run() { showDialog(ctx, vc, vn, apk, notes); }
                    });
                } else if (manual) {
                    toast(ctx, vc > fcur ? "已忽略 " + vn + "（vc" + vc + "），可在更新地址页点「恢复启动自动提示」"
                            : "已是最新版（vc" + fcur + "）" + (vc > 0 && vc != fcur ? "；线上是 vc" + vc : ""));
                }
            }
        }).start();
    }

    /** 主地址 + 国内可用的镜像（GitHub raw 在国内经常超时） */
    private static String[] candidates(String addr) {
        java.util.LinkedHashSet<String> list = new java.util.LinkedHashSet<String>();
        boolean raw = false;
        try {
            raw = "raw.githubusercontent.com".equals(new java.net.URI(addr).getHost());
        } catch (Throwable ignored) { }
        if (raw) {
            /* raw 在国内经常 5 秒超时、还带 CDN 缓存。先走镜像，raw 留作兜底。 */
            addMirrors(list, addr);
            list.add(addr);
        } else {
            list.add(addr);
            addMirrors(list, addr);
        }
        if (!list.contains(DEFAULT_URL)) {
            boolean defaultRaw = false;
            try {
                defaultRaw = "raw.githubusercontent.com".equals(new java.net.URI(DEFAULT_URL).getHost());
            } catch (Throwable ignored) { }
            if (defaultRaw) addMirrors(list, DEFAULT_URL);
            list.add(DEFAULT_URL);
        }
        return list.toArray(new String[0]);
    }

    private static void addMirrors(java.util.Set<String> list, String addr) {
        try {
            java.net.URI u = new java.net.URI(addr);
            if ("raw.githubusercontent.com".equals(u.getHost())) {
                String path = u.getPath();                 // /owner/repo/branch/file
                String[] seg = path.split("/");
                if (seg.length >= 5) {
                    list.add("https://cdn.jsdelivr.net/gh/" + seg[1] + "/" + seg[2] + "@" + seg[3] + "/" + seg[4]);
                    list.add("https://raw.gitmirror.com/" + seg[1] + "/" + seg[2] + "/" + seg[3] + "/" + seg[4]);
                    /* GitHub API 走默认分支，不吃 raw 的 CDN 缓存，raw/jsDelivr 滞后时兜底 */
                    list.add("https://api.github.com/repos/" + seg[1] + "/" + seg[2] + "/contents/" + seg[4]);
                }
            }
        } catch (Throwable ignored) { }
    }

    private static JSONObject fetch(String addr) throws Exception {
        HttpURLConnection c = null;
        try {
            String u = addr;
            try {
                java.net.URI uri = new java.net.URI(addr);
                /* GitHub raw 会缓存几分钟：加时间戳直接打回源站，避免刚发版还读到旧 JSON */
                if ("raw.githubusercontent.com".equals(uri.getHost())) {
                    u = addr + (addr.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis();
                }
            } catch (Throwable ignored) { }
            c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(5000);
            c.setReadTimeout(7000);
            c.setUseCaches(false);
            c.setRequestProperty("Cache-Control", "no-cache");
            c.setRequestProperty("Pragma", "no-cache");
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "AutoBrowserPro-Update");
            boolean api = false;
            try { api = "api.github.com".equals(new java.net.URI(addr).getHost()); } catch (Throwable ignored) { }
            if (api) {
                c.setRequestProperty("Accept", "application/vnd.github.raw+json");
                c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            } else {
                c.setRequestProperty("Accept", "application/json,*/*");
            }
            int code = c.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code);
            InputStream is = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try {
                byte[] buf = new byte[4096];
                int n, total = 0;
                while ((n = is.read(buf)) > 0 && total < 65536) { bo.write(buf, 0, n); total += n; }
            } finally {
                try { is.close(); } catch (Throwable ignored) { }
            }
            String body = new String(bo.toByteArray(), "UTF-8").trim();
            if (body.length() == 0) throw new Exception("EMPTY");
            if (body.charAt(0) != '{') throw new Exception("NOT_JSON");
            return new JSONObject(body);
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** 把英文异常翻成人话，别再把 timeout 直接糊到脸上 */
    private static String friendly(Throwable t) {
        if (t == null) return "未知错误";
        String cls = t.getClass().getSimpleName();
        String m = t.getMessage() == null ? "" : t.getMessage();
        String low = m.toLowerCase();
        if (t instanceof java.net.SocketTimeoutException || low.contains("timeout") || low.contains("timed out")) {
            return "连接更新服务器超时。GitHub 的 raw 地址在国内经常被卡，已自动试过国内镜像也没通；"
                    + "换个网络（关掉代理/VPN 或切 Wi-Fi）再点一次，或在「修改更新地址」里填国内可访问的地址。";
        }
        if (t instanceof java.net.UnknownHostException || low.contains("unknown host")) {
            return "域名解析失败，像是当前网络断了或 DNS 被拦。检查网络后重试。";
        }
        if (t instanceof java.net.ConnectException || low.contains("failed to connect") || low.contains("connection refused")) {
            return "连不上更新服务器（连接被拒）。可能是代理/VPN 拦截，或该地址已失效。";
        }
        if (t instanceof javax.net.ssl.SSLException || low.contains("ssl") || low.contains("certificate")) {
            return "更新地址的证书校验没过。若开了抓包/代理，先关掉再试。";
        }
        if (low.contains("http 404")) return "更新地址返回 404，文件不存在或地址已改，请到「修改更新地址」换成新地址。";
        if (low.startsWith("http ")) return "更新服务器返回异常状态（" + m + "），地址可能失效或服务器在维护。";
        if (m.equals("EMPTY")) return "更新地址返回了空内容，地址多半不对。";
        if (m.equals("NOT_JSON")) return "更新地址返回的不是版本信息（可能被网络劫持或填成了网页地址）。";
        if (t instanceof org.json.JSONException) return "更新信息格式不对（JSON 解析失败），地址内容可能被改坏了。";
        return "检查更新失败：" + (m.length() == 0 ? cls : m);
    }

    private static void showFailDialog(Context ctx, String reason, String addr) {
        new AlertDialog.Builder(ctx, R.style.ABDialog)
                .setTitle("检查更新失败")
                .setMessage(reason + "\n\n当前地址：\n" + addr)
                .setPositiveButton("重试", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) { check(ctx, true); }
                })
                .setNeutralButton("修改地址", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        toast(ctx, "到 设置 → 关于 → 检查更新 → 修改更新地址，粘贴能打开的 update.json 地址");
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private static void showDialog(final Context ctx, final int vc, String vn, final String apk, String notes) {
        new AlertDialog.Builder(ctx, R.style.ABDialog)
                .setTitle("发现新版本 " + vn + "（vc" + vc + "）")
                .setMessage(notes.length() == 0 ? "有新版本可用，是否下载更新？" : notes)
                .setPositiveButton("立即更新", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        download(ctx, apk, vc);
                    }
                })
                .setNeutralButton("忽略本版", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        ctx.getSharedPreferences("ab_ui", 0).edit().putInt("update_ignore", vc).apply();
                    }
                })
                .setNegativeButton("以后再说", null)
                .show();
    }

    private static void download(final Context ctx, final String apk, final int vc) {
        try {
            if (apk == null || apk.trim().length() == 0) {
                toast(ctx, "更新包地址为空：请到更新地址页检查 update.json 的 url");
                return;
            }
            final String sub = ctx.getSharedPreferences("ab_ui", 0).getString("download_subdir", "自动浏览器");
            DownloadCompat.enqueue(ctx, new DownloadCompat.RequestFactory() {
                public DownloadManager.Request build() {
                    DownloadManager.Request r = new DownloadManager.Request(Uri.parse(apk.trim()));
                    r.setTitle("自动浏览器 Pro 更新 vc" + vc);
                    r.setMimeType("application/vnd.android.package-archive");
                    r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                            sub + "/AutoBrowserPro-vc" + vc + ".apk");
                    return r;
                }
            });
            toast(ctx, "更新包开始下载，完成后在「下载目录」里点按安装");
        } catch (Throwable t) {
            String m = t.getMessage();
            if (m == null || m.length() == 0) m = "系统下载服务拒绝了这次任务";
            toast(ctx, "下载失败：" + m);
        }
    }

    private static void toast(final Context ctx, final String m) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            public void run() { Toast.makeText(ctx, m, Toast.LENGTH_LONG).show(); }
        });
    }
}
