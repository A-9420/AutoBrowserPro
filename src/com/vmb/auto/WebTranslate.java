package com.vmb.auto;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 免密钥网页翻译：
 *  - 使用 Bing 网页翻译的公开前端接口；
 *  - 支持一次请求翻译多行（用换行拼接），显著减少请求数；
 *  - 内存 + 本地持久化缓存，回访同一站点近乎瞬时。
 */
public class WebTranslate {

    public static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0";

    private static String ig = null;
    private static String key = null;
    private static String token = null;
    private static long expireAt = 0;

    private static Context appCtx = null;
    private static SharedPreferences sp = null;
    private static int spCount = 0;
    private static boolean spLoaded = false;

    /* ------- 本地站点翻译包：按域名落盘的 <md5>\t<中文> ------- */
    private static String curHost = null;
    private static java.io.File packFile = null;
    private static final Map<String, String> pack = new LinkedHashMap<String, String>(4096, 0.75f, true) {
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) { return size() > 8000; }
    };
    private static final java.util.ArrayList<String> packBuf = new java.util.ArrayList<String>();
    private static int packDirty = 0;

    private static final Map<String, String> cache = new LinkedHashMap<String, String>(800, 0.75f, true) {
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > 6000;
        }
    };

    public static void init(Context c) {
        appCtx = c.getApplicationContext();
        try {
            sp = c.getSharedPreferences("ab_tr", 0);
            spCount = sp.getInt("n", 0);
            ig = sp.getString("ig", null);
            key = sp.getString("tk", null);
            token = sp.getString("to", null);
            expireAt = sp.getLong("ex", 0);
            if (spCount > 1200) { sp.edit().clear().putInt("n", 0).apply(); spCount = 0; }
            trimPackDir(12L * 1024 * 1024);
        } catch (Throwable ignored) { }
    }

    /** 切站：切换域名时先把上一站的包刷盘，再载入新站的本地翻译包 */
    public static void setHost(String host) {
        flushPack();
        pack.clear();
        packFile = null;
        curHost = host;
        if (host == null || host.length() == 0) return;
        try {
            java.io.File dir = new java.io.File(appCtx.getFilesDir(), "trpack");
            if (!dir.exists()) dir.mkdirs();
            String safe = host.replaceAll("[^a-zA-Z0-9._-]", "_");
            packFile = new java.io.File(dir, safe + ".tsv");
            if (packFile.exists() && packFile.length() < 2L * 1024 * 1024) {
                java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(
                        new java.io.FileInputStream(packFile), "UTF-8"), 1 << 16);
                String line;
                while ((line = br.readLine()) != null) {
                    int t = line.indexOf('\t');
                    if (t <= 0 || t + 1 >= line.length()) continue;
                    pack.put(line.substring(0, t), line.substring(t + 1));
                }
                br.close();
            }
        } catch (Throwable ignored) { }
    }

    /** 把新译好的条目刷进本地站点包（攒 200 条或切站/收尾时刷） */
    public static void flushPack() {
        if (packBuf.isEmpty() || packFile == null) return;
        try {
            java.io.BufferedWriter bw = new java.io.BufferedWriter(new java.io.OutputStreamWriter(
                    new java.io.FileOutputStream(packFile, true), "UTF-8"), 1 << 16);
            for (String l : packBuf) { bw.write(l); bw.write('\n'); }
            bw.flush();
            bw.close();
            packBuf.clear();
            if (packFile.length() > 2L * 1024 * 1024) { packFile.delete(); }
        } catch (Throwable ignored) { }
    }

    private static void packPut(String src, String zh) {
        synchronized (pack) {
            pack.put(src, zh);
            if (packFile != null) {
                packBuf.add(md5(src) + "\t" + zh);
                if (packBuf.size() >= 200) flushPack();
            }
        }
    }

    private static String md5(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] b = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x));
            return sb.substring(0, 16);
        } catch (Throwable t) {
            return String.valueOf(s.hashCode());
        }
    }

    /** 查缓存（内存优先，其次本地持久化） */
    public static String cached(String src) {
        if (src == null) return null;
        String k = src.trim();
        if (k.length() == 0) return null;
        synchronized (cache) {
            String hit = cache.get(k);
            if (hit != null) {
                String zh = toSimplified(hit);
                if (zh != null && zh.trim().equalsIgnoreCase(k)) return null;
                return zh;
            }
        }
        synchronized (pack) {
            String hit = pack.get(md5(k));
            if (hit != null && hit.length() > 0) {
                cache.put(k, hit);
                return toSimplified(hit);
            }
        }
        if (sp != null) {
            try {
                String hit = sp.getString("c" + md5(k), null);
                if (hit != null) {
                    hit = toSimplified(hit);
                    synchronized (cache) { cache.put(k, hit); }
                    return hit;
                }
            } catch (Throwable ignored) { }
        }
        return null;
    }

    public static void putCache(String src, String zh) {
        if (src == null || zh == null) return;
        String k = src.trim();
        if (k.length() == 0) return;
        if (zh.trim().equalsIgnoreCase(k)) return;
        synchronized (cache) { cache.put(k, zh); }
        packPut(k, zh);
        if (sp != null) {
            /* 翻译回调可能在多个线程同时落盘：计数与 clear 必须串行，否则 12000 上限会被并发绕过 */
            synchronized (WebTranslate.class) {
                try {
                    /* 上限 1200：SharedPreferences 整个 XML 常驻内存，条目越多越吃 RAM */
                    if (spCount > 1200) { sp.edit().clear().putInt("n", 0).apply(); spCount = 0; }
                    sp.edit().putString("c" + md5(k), zh).putInt("n", spCount + 1).apply();
                    spCount++;
                } catch (Throwable ignored) { }
            }
        }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        try { in.close(); } catch (Throwable ignored) { }
        return new String(bo.toByteArray(), "UTF-8");
    }

    private static synchronized boolean ensureToken() { return fetchTok() != null; }

    /** Bing 的 token 一次性有效：每次请求前取一枚新的，返回 {ig,key,token} */
    private static String[] fetchTok() {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL("https://cn.bing.com/translator").openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Connection", "close");
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
            c.setRequestProperty("Accept", "text/html,application/xhtml+xml");
            c.setRequestProperty("Accept-Encoding", "gzip");
            int code = c.getResponseCode();
            if (code != 200) {
                android.util.Log.e("ABTR", "caiyun http " + code);
                return null;
            }
            String html = readAllGz(c);
            Matcher m1 = Pattern.compile("IG:\"([0-9A-Fa-f]+)\"").matcher(html);
            Matcher m2 = Pattern.compile("params_AbusePreventionHelper\\s*=\\s*\\[(\\d+)\\s*,\\s*\"([^\"]+)\"\\s*,\\s*(\\d+)\\]").matcher(html);
            if (!m1.find() || !m2.find()) return null;
            return new String[] { m1.group(1), m2.group(1), m2.group(2) };
        } catch (Throwable t) {
            return null;
        }
    }

    /** 带 gzip 解码的读取：翻译页有 600 多 KB，解压后传输量降到几十 KB */
    private static String readAllGz(HttpURLConnection c) throws Exception {
        InputStream in = c.getInputStream();
        String enc = c.getContentEncoding();
        InputStream real = in;
        if (enc != null && enc.toLowerCase().contains("gzip")) real = new java.util.zip.GZIPInputStream(in);
        return readAll(real);
    }

    /** MyMemory 免费接口：一次请求直出中文，不用先下 600KB 令牌页，弱网下快得多 */
    private static String mmOne(String s) {
        try {
            String q = URLEncoder.encode(s, "UTF-8").replace("+", "%20");
            String url = "https://api.mymemory.translated.net/get?q=" + q + "&langpair=autodetect%7Czh-CN";
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(9000);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept-Encoding", "gzip");
            c.setRequestProperty("Connection", "close");
            if (c.getResponseCode() != 200) return null;
            String resp = readAllGz(c);
            if (resp == null) return null;
            JSONObject o = new JSONObject(resp);
            if (o.optInt("responseStatus", 200) != 200) return null;
            JSONObject rd = o.optJSONObject("responseData");
            String t = rd == null ? null : rd.optString("translatedText", "");
            if (t == null || t.length() == 0) return null;
            String up = t.toUpperCase();
            if (up.startsWith("QUERY LENGTH LIMIT") || up.startsWith("MYMEMORY WARNING")) return null;
            t = t.replace("&#39;", "'").replace("&quot;", "\"").replace("&amp;", "&");
            return toSimplified(t);
        } catch (Throwable t) {
            return null;
        }
    }

    public static final String CY_TOKEN = "token 3975l6lr5pcbvidl6jl2";

    /** 彩云小译批量：一次翻多段，返回与输入等长；失败返回 null */
    public static java.util.List<String> caiyun(java.util.List<String> texts) {
        if (texts == null || texts.isEmpty()) return null;
        try {
            JSONArray arr = new JSONArray();
            for (String t : texts) arr.put(t == null ? "" : t);
            JSONObject body = new JSONObject();
            body.put("source", arr);
            body.put("trans_type", "auto2zh");
            body.put("request_id", "ab" + System.currentTimeMillis()
                    + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 6));
            body.put("detect", true);
            HttpURLConnection c = (HttpURLConnection) new URL(
                    "https://api.interpreter.caiyunai.com/v1/translator").openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(15000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("x-authorization", CY_TOKEN);
            OutputStream os = c.getOutputStream();
            os.write(body.toString().getBytes("UTF-8"));
            os.flush();
            os.close();
            int code = c.getResponseCode();
            if (code != 200) {
                String eb = "";
                try { eb = readAll(c.getErrorStream()); } catch (Throwable q) { }
                if (eb == null) eb = "";
                if (eb.length() > 140) eb = eb.substring(0, 140);
                android.util.Log.e("ABTR", "caiyun http " + code + " " + eb);
                return null;
            }
            String resp = readAll(c.getInputStream());
            if (resp == null) return null;
            JSONObject j = new JSONObject(resp);
            JSONArray tg = j.optJSONArray("target");
            if (tg == null || tg.length() != texts.size()) {
                android.util.Log.e("ABTR", "caiyun shape rc=" + j.optInt("rc", -1)
                        + " tg=" + (tg == null ? -1 : tg.length()) + " need=" + texts.size());
                return null;
            }
            java.util.ArrayList<String> out = new java.util.ArrayList<String>();
            for (int i = 0; i < tg.length(); i++) {
                String z = tg.optString(i, "");
                out.add(z == null ? "" : toSimplified(z));
            }
            return out;
        } catch (Throwable t) {
            android.util.Log.e("ABTR", "caiyun ex " + t);
            return null;
        }
    }

    /** 原样翻译（可含换行，用于合并批量），不带缓存。失败返回 null。 */
    public static String oneRaw(String text) {
        if (text == null) return null;
        String s = text;
        if (s.trim().length() == 0) return null;
        String mm = mmOne(s);
        if (mm != null) return mm;
        return oneRaw0(s, false);
    }

    private static String oneRawRetry(String text) { return oneRaw0(text, true); }

    private static String oneRaw0(String text, boolean retried) {
        if (text == null) return null;
        String s = text;
        if (s.trim().length() == 0) return null;
        String[] tk = fetchTok();
        if (tk == null) return null;
        ig = tk[0]; key = tk[1]; token = tk[2];
        try {
            String body = "fromLang=auto-detect&to=zh-Hans&text=" + URLEncoder.encode(s, "UTF-8")
                    + "&key=" + URLEncoder.encode(tk[1], "UTF-8")
                    + "&token=" + URLEncoder.encode(tk[2], "UTF-8");
            HttpURLConnection c = (HttpURLConnection) new URL(
                    "https://cn.bing.com/ttranslatev3?isVertical=1&IG=" + tk[0] + "&IID=translator.5028.1").openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(9000);
            c.setRequestProperty("Connection", "close");
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            c.setRequestProperty("Referer", "https://cn.bing.com/translator");
            OutputStream os = c.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.flush();
            os.close();
            if (c.getResponseCode() != 200) {
                return retried ? null : oneRawRetry(s);
            }
            String resp = readAll(c.getInputStream());
            if (resp == null || !resp.startsWith("[")) {
                return retried ? null : oneRawRetry(s);
            }
            JSONArray a = new JSONArray(resp);
            JSONObject o = a.optJSONObject(0);
            if (o == null) return null;
            JSONArray tr = o.optJSONArray("translations");
            JSONObject t0 = tr == null ? null : tr.optJSONObject(0);
            if (t0 == null) return null;
            String zh = t0.optString("text", "");
            if (zh.length() == 0) return null;
            return toSimplified(zh);
        } catch (Throwable t) {
            return retried ? null : oneRawRetry(s);
        }
    }

    private static final char[] TRA = "於與個這們來時對為說會後將檔頁點線開關還過進處實現發務應該間題問嗎麼樣種級體數學單雙邊網絡統瀏覽設選擇項據轉讓從當經濟壓縮程式碼執行".toCharArray();
    private static final char[] SIM = "于与个这们来时对为说会后将档页点线开关还过进处实现发务应该间题问吗么样种级体数学单双边网络统浏览设选择项据转让从当经济压缩代码执行".toCharArray();

    /** 把译文里夹带的常见繁体字统一成简体 */
    public static String toSimplified(String s) {
        if (s == null) return null;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char out = c;
            for (int k = 0; k < TRA.length; k++) {
                if (TRA[k] == c) { out = SIM[k]; break; }
            }
            sb.append(out);
        }
        return sb.toString();
    }

    /** 单段翻译（带缓存）。 */
    public static String one(String text) {
        if (text == null) return null;
        String hit = cached(text);
        if (hit != null) return hit;
        String zh = oneRaw(text.trim());
        if (zh != null) {
            putCache(text, zh);
            return zh;
        }
        return null;
    }

    public static void warmUp() {
        new Thread(new Runnable() {
            public void run() { ensureToken(); }
        }).start();
    }

    /** 翻译包目录总量配额：超了按“最久没改”删老站点包，避免几十兆常年堆着 */
    public static void trimPackDir(long maxBytes) {
        try {
            java.io.File dir = new java.io.File(appCtx.getFilesDir(), "trpack");
            java.io.File[] fs = dir.listFiles();
            if (fs == null || fs.length == 0) return;
            long total = 0;
            java.util.List<java.io.File> list = new java.util.ArrayList<java.io.File>();
            for (java.io.File f : fs) { if (f.isFile()) { total += f.length(); list.add(f); } }
            if (total <= maxBytes) return;
            java.util.Collections.sort(list, new java.util.Comparator<java.io.File>() {
                public int compare(java.io.File a, java.io.File b) {
                    return Long.valueOf(a.lastModified()).compareTo(b.lastModified());
                }
            });
            for (java.io.File f : list) {
                if (total <= maxBytes) break;
                total -= f.length();
                f.delete();
            }
        } catch (Throwable ignored) { }
    }

    public static void trimMemory() {
        try { synchronized (cache) { cache.clear(); } } catch (Throwable ignored) { }
        try { synchronized (pack) { pack.clear(); } } catch (Throwable ignored) { }
    }

}
