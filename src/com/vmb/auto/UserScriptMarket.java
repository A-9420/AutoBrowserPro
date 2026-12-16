package com.vmb.auto;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/** 油猴脚本来源：内置精选（离线可用） / 油猴官网接口 / 任意脚本直链 */
public class UserScriptMarket {

    public static class Item {
        public String name = "";
        public String match = "";
        public String desc = "";
        public String code = "";
        public String codeUrl = "";
        public String pageUrl = "";
        public int installs = 0;
    }

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 13; Pixel 6) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.0 Mobile Safari/537.36";

    public static String httpGet(String url, int timeoutSec) throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(pctEncodeUrl(url)).openConnection();
            c.setConnectTimeout(timeoutSec * 1000);
            c.setReadTimeout(timeoutSec * 1000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "*/*");
            c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
            int code = c.getResponseCode();
            if (code >= 400) throw new Exception("HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return bo.toString("UTF-8");
        } finally {
            if (c != null) try { c.disconnect(); } catch (Throwable ignored) { }
        }
    }

    /* ---------------- 内置精选 ---------------- */

    public static List<Item> curate(String q) {
        List<Item> out = new ArrayList<Item>();
        String s = q == null ? "" : q.trim().toLowerCase();
        String[][] set = CURATED;
        for (int i = 0; i < set.length; i++) {
            Item it = new Item();
            it.name = set[i][0];
            it.match = set[i][1];
            it.desc = set[i][2];
            it.code = set[i][3];
            if (s.length() == 0 || it.name.toLowerCase().contains(s) || it.desc.toLowerCase().contains(s)
                    || it.match.toLowerCase().contains(s)) out.add(it);
        }
        return out;
    }

    /* ---------------- 油猴官网 ---------------- */

    public static List<Item> greasyfork(String q) throws Exception {
        String url = "https://greasyfork.org/scripts.json?q="
                + java.net.URLEncoder.encode(q == null ? "" : q, "UTF-8");
        return fromJson(httpGet(url, 15));
    }

    public static List<Item> fromJson(String body) throws Exception {
        List<Item> out = new ArrayList<Item>();
        String t = body == null ? "" : body.trim();
        if (t.startsWith("<")) throw new Exception("返回的是网页，不是脚本清单");
        JSONArray arr;
        if (t.startsWith("{")) {
            JSONObject o = new JSONObject(t);
            arr = o.optJSONArray("scripts");
        } else {
            arr = new JSONArray(t);
        }
        if (arr == null) throw new Exception("清单为空");
        for (int i = 0; i < arr.length() && i < 40; i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Item it = new Item();
            it.name = o.optString("name", "未命名");
            it.desc = o.optString("description", "");
            it.installs = o.optInt("total_installs", 0);
            it.codeUrl = o.optString("code_url", "");
            it.pageUrl = o.optString("url", "");
            it.match = o.optString("match", "");
            it.code = o.optString("code", "");
            if (it.codeUrl.length() == 0 && it.pageUrl.length() == 0) continue;
            out.add(it);
        }
        return out;
    }

    /** greasyfork 页面链接 -> 可直接下载源码的链接 */
    public static String toRawUrl(String url) {
        if (url == null) return null;
        String u = url.trim();
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?:greasyfork\\.org|greasyfork\\.org\\.cn|update\\.greasyfork\\.org|update\\.greasyfork\\.org\\.cn|gfork\\.zh-tw\\.eu\\.org)[^ ]*?/scripts/(\\d+)").matcher(u);
        if (m.find()) return "https://update.greasyfork.org.cn/scripts/" + m.group(1) + "/x.user.js";
        m = java.util.regex.Pattern.compile("scriptcat\\.org/script/(\\d+)").matcher(u);
        if (m.find()) return "https://scriptcat.org/api/v2/scripts/" + m.group(1) + "/code";
        int gi = u.indexOf("github.com/");
        int gb = u.indexOf("/blob/", gi + 10);
        if (gi >= 0 && gb > 0) {
            String repo = u.substring(gi + "github.com/".length(), gb);
            String rest = u.substring(gb + "/blob/".length());
            return "https://raw.githubusercontent.com/" + repo + "/" + rest;
        }
        return u;
    }

    public static Item fetchCode(String url) throws Exception {
        String body = httpGet(toRawUrl(url), 20);
        if (body == null || body.length() < 20) throw new Exception("内容是空的");
        if (!body.contains("==UserScript==") && !body.contains("function")) throw new Exception("这不是脚本内容");
        Item it = new Item();
        String[] hd = UserScriptStore.parseHeader(body);
        it.name = hd[0] == null ? "导入脚本" : hd[0];
        it.match = hd[1] == null ? "https://*/*" : hd[1];
        it.desc = "来自 " + url;
        it.code = body;
        it.codeUrl = url;
        return it;
    }


    /* ---------------- 脚本猫（scriptcat.org） ---------------- */

    public static List<Item> scriptcat(String q) throws Exception {
        String url = "https://scriptcat.org/api/v2/scripts?page=1&size=30&keyword=" + enc(q);
        String body = httpGet(url, 15);
        String t = body.trim();
        if (t.startsWith("<")) throw new Exception("返回的是网页");
        JSONObject o = new JSONObject(t);
        JSONObject data = o.optJSONObject("data");
        if (data == null) throw new Exception("清单为空");
        JSONArray arr = data.optJSONArray("list");
        List<Item> out = new ArrayList<Item>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length() && i < 30; i++) {
            JSONObject o2 = arr.optJSONObject(i);
            if (o2 == null) continue;
            Item it = new Item();
            it.name = o2.optString("name", "未命名");
            it.desc = o2.optString("description", "");
            it.installs = o2.optInt("total_install", 0);
            int id = o2.optInt("id", 0);
            if (id <= 0) continue;
            it.codeUrl = "https://scriptcat.org/api/v2/scripts/" + id + "/code";
            it.pageUrl = "https://scriptcat.org/script/" + id;
            out.add(it);
        }
        return out;
    }

    /* ---------------- GitHub ---------------- */

    public static List<Item> github(String q) throws Exception {
        String kw = (q == null || q.trim().length() == 0) ? "userscript" : q.trim() + " userscript";
        String url = "https://api.github.com/search/repositories?q=" + enc(kw)
                + "&per_page=20&sort=stars&order=desc";
        String body = httpGet(url, 20);
        String t = body.trim();
        if (t.startsWith("<")) throw new Exception("返回的是网页");
        JSONArray arr = new JSONObject(t).optJSONArray("items");
        List<Item> out = new ArrayList<Item>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length() && i < 20; i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String full = o.optString("full_name", "");
            if (full.length() == 0) continue;
            Item it = new Item();
            it.name = full;
            it.desc = o.optString("description", "");
            it.installs = o.optInt("stargazers_count", 0);
            it.codeUrl = "ghrepo:" + full;
            it.pageUrl = "https://github.com/" + full;
            out.add(it);
        }
        return out;
    }

    /* ---------------- 网页链接（openuserjs / userscript.zone / via / 任意脚本页） ---------------- */

    public static List<Item> webPage(String pageUrl) throws Exception {
        String link = findUserJsOnPage(pageUrl);
        if (link == null) throw new Exception("这个页面里没找到 .user.js 链接");
        Item it = new Item();
        it.name = "网页脚本";
        it.desc = "从页面提取到的脚本";
        it.codeUrl = link;
        it.pageUrl = pageUrl;
        List<Item> out = new ArrayList<Item>();
        out.add(it);
        return out;
    }

    public static String findUserJsOnPage(String pageUrl) throws Exception {
        String html = httpGet(pageUrl, 20);
        if (html == null) return null;
        String raw = grabAttr(html, "/install/");
        if (raw == null) raw = grabAttr(html, "/scripts/scripts/");
        if (raw == null) raw = grabHrefEndingUserJs(html);
        if (raw == null) return null;
        String abs = absUrl(pageUrl, raw);
        if (abs == null || abs.equals(pageUrl)) return null;
        return abs;
    }

    /** 在 HTML 里找第一个包含 key 的 href 值（不依赖正则） */
    private static String grabAttr(String html, String key) {
        int i = html.indexOf(key);
        if (i < 0) return null;
        int h = html.lastIndexOf("href=", i);
        if (h < 0 || i - h > 260) h = -1;
        int start;
        if (h >= 0) {
            start = h + 5;
            char c = html.charAt(start);
            if (c == '"' || c == '\'') start++;
        } else {
            int q = html.lastIndexOf('"', i);
            int q2 = html.lastIndexOf('\'', i);
            int m = q > q2 ? q : q2;
            if (m < 0 || i - m > 260) return null;
            start = m + 1;
        }
        int end = start;
        while (end < html.length()) {
            char c = html.charAt(end);
            if (c == '"' || c == '\'' || c == ' ' || c == '>' || c == '<') break;
            end++;
        }
        if (end <= start) return null;
        String v = html.substring(start, end);
        return v.startsWith("/") || v.startsWith("http") ? v : null;
    }

    private static String grabHrefEndingUserJs(String html) {
        int i = html.indexOf(".user.js");
        if (i < 0) return null;
        int h = html.lastIndexOf("href=", i);
        if (h < 0 || i - h > 200) return null;
        int start = h + 5;
        char c = html.charAt(start);
        if (c == '"' || c == '\'') start++;
        int end = start;
        while (end < html.length()) {
            char c2 = html.charAt(end);
            if (c2 == '"' || c2 == '\'' || c2 == ' ' || c2 == '>' || c2 == '<') break;
            end++;
        }
        if (end <= start) return null;
        return html.substring(start, end);
    }

    private static String absUrl(String base, String u) {
        if (u == null) return null;
        String t = u.trim();
        if (t.startsWith("http://") || t.startsWith("https://")) return t;
        String origin = originOf(base);
        if (t.startsWith("//")) return "https:" + t;
        if (t.startsWith("/")) return origin + t;
        return origin + "/" + t;
    }

    private static String originOf(String u) {
        try {
            java.net.URL x = new java.net.URL(u);
            return x.getProtocol() + "://" + x.getHost() + (x.getPort() > 0 ? ":" + x.getPort() : "");
        } catch (Throwable e) {
            return "";
        }
    }

    /* ---------------- 统一下载：直链 / 脚本猫接口 / GitHub 仓库 / 任意脚本页 ---------------- */

    public static Item loadCode(Item it) throws Exception {
        if (it == null) throw new Exception("空结果");
        if (it.code != null && it.code.trim().length() > 0 && it.code.contains("==UserScript==")) return it;
        String src = it.codeUrl != null && it.codeUrl.length() > 0 ? it.codeUrl : it.pageUrl;
        if (src == null || src.length() == 0) throw new Exception("没有可下载的地址");
        String code;
        if (src.startsWith("ghrepo:")) {
            code = githubRaw(src.substring(7));
        } else {
            code = fetchScript(src, 0);
        }
        if (code == null || !code.contains("==UserScript==")) throw new Exception("这不是脚本内容");
        Item got = new Item();
        String[] hd = UserScriptStore.parseHeader(code);
        got.name = hd[0] == null || hd[0].length() == 0 ? it.name : hd[0];
        got.match = hd[1] == null || hd[1].length() == 0 ? "https://*/*" : hd[1];
        got.desc = it.desc;
        got.installs = it.installs;
        got.code = code;
        got.codeUrl = src;
        got.pageUrl = it.pageUrl;
        return got;
    }

    private static String fetchScript(String url, int depth) throws Exception {
        if (depth > 2) throw new Exception("找不到脚本源码");
        String body = httpGet(toRawUrl(url), 25);
        if (body == null) throw new Exception("内容是空的");
        String t = body.trim();
        if (t.startsWith("{")) {
            try {
                JSONObject o = new JSONObject(t);
                JSONObject d = o.optJSONObject("data");
                if (d != null) {
                    JSONObject sc = d.optJSONObject("script");
                    if (sc != null) {
                        String c = sc.optString("code", "");
                        if (c.contains("==UserScript==")) return c;
                    }
                }
            } catch (Throwable ignored) { }
        }
        if (!t.startsWith("<") && t.contains("==UserScript==")) return body;
        String link = findUserJsOnPage(url);
        if (link == null) throw new Exception("这个页面里没找到脚本源码");
        return fetchScript(link, depth + 1);
    }

    private static String githubRaw(String full) throws Exception {
        String t = httpGet("https://api.github.com/repos/" + full + "/git/trees/HEAD?recursive=1", 20).trim();
        JSONArray tree = new JSONObject(t).optJSONArray("tree");
        if (tree == null) throw new Exception("仓库读不到");
        java.util.List<String> hits = new ArrayList<String>();
        for (int i = 0; i < tree.length(); i++) {
            JSONObject o = tree.optJSONObject(i);
            if (o == null) continue;
            String path = o.optString("path", "");
            if (path.endsWith(".user.js")) hits.add(path);
        }
        if (hits.isEmpty()) throw new Exception("仓库里没有 .user.js 文件");
        String pick = hits.get(0);
        for (int i = 0; i < hits.size(); i++) {
            String h = hits.get(i);
            if (pick.indexOf('/') >= 0 && h.indexOf('/') < 0) pick = h;
        }
        return httpGet("https://raw.githubusercontent.com/" + full + "/HEAD/" + pick, 25);
    }

    private static String enc(String q) {
        try {
            return java.net.URLEncoder.encode(q == null ? "" : q, "UTF-8");
        } catch (Throwable e) {
            return "";
        }
    }


    /* ---------------- OpenUserJS ---------------- */

    public static List<Item> openuserjs(String q) throws Exception {
        String url = "https://openuserjs.org/?p=1"
                + (q != null && q.trim().length() > 0 ? "&q=" + enc(q.trim()) : "");
        String html = httpGet(url, 20);
        List<Item> out = new ArrayList<Item>();
        int idx = 0;
        while (out.size() < 24) {
            int a = html.indexOf("href=\"/scripts/", idx);
            if (a < 0) break;
            int st = a + 15;
            int e = html.indexOf('"', st);
            if (e < 0) break;
            String path = html.substring(st, e);
            idx = e;
            int k = path.indexOf('/');
            if (k <= 0) continue;
            String user = path.substring(0, k);
            String raw = path.substring(k + 1);
            String name;
            try {
                name = java.net.URLDecoder.decode(raw, "UTF-8");
            } catch (Throwable t2) {
                name = raw;
            }
            if (name.length() == 0) continue;
            if (name.startsWith("search") || name.startsWith("_")) continue;
            Item it = new Item();
            it.name = name;
            it.desc = "作者 " + user + " · OpenUserJS";
            it.pageUrl = "https://openuserjs.org/scripts/" + user + "/" + enc(name);
            it.codeUrl = it.pageUrl;
            out.add(it);
        }
        return out;
    }

    /* ---------------- 全源聚合搜索：一个关键词，5 个源同时搜 ---------------- */

    public static List<Item> searchAll(final String kw) {
        final String key = kw == null ? "" : kw.trim();
        final String[] TAG = { "内置精选", "脚本猫", "GitHub", "OpenUserJS", "GF镜像" };
        final int n = TAG.length;
        final ArrayList<List<Item>> res = new ArrayList<List<Item>>();
        for (int i = 0; i < n; i++) res.add(null);
        final CountDownLatch latch = new CountDownLatch(n);
        for (int i = 0; i < n; i++) {
            final int idx = i;
            Thread th = new Thread(new Runnable() {
                public void run() {
                    try {
                        List<Item> r = null;
                        if (idx == 0) r = curate(key);
                        else if (idx == 1) r = scriptcat(key);
                        else if (idx == 2) r = github(key);
                        else if (idx == 3) r = openuserjs(key);
                        else r = gfm(key);
                        res.set(idx, r);
                    } catch (Throwable t) {
                        res.set(idx, null);
                    } finally {
                        latch.countDown();
                    }
                }
            });
            th.setDaemon(true);
            th.start();
        }
        try {
            latch.await(30, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Throwable ignored) { }

        List<Item> out = new ArrayList<Item>();
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        for (int i = 0; i < n; i++) {
            List<Item> r = res.get(i);
            if (r == null) continue;
            for (Item it : r) {
                if (it == null || it.name == null || it.name.length() == 0) continue;
                String k = it.name.trim().toLowerCase();
                if (seen.contains(k)) continue;
                seen.add(k);
                it.desc = "[" + TAG[i] + "] " + (it.desc == null ? "" : it.desc);
                out.add(it);
            }
        }
        return out;
    }

    /* ---------------- GF 镜像（gfork 精选 + update.greasyfork.org.cn 直链） ---------------- */

    public static List<Item> gfm(String q) throws Exception {
        String html = httpGet("https://gfork.zh-tw.eu.org/", 25);
        List<Item> out = new ArrayList<Item>();
        String low = q == null ? "" : q.trim().toLowerCase();
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("<a href=\"scripts/(\\d+)/\">([^<]*)</a>").matcher(html);
        String descs[] = new String[1];
        int count = 0;
        while (m.find() && count < 120) {
            String id = m.group(1);
            String name = m.group(2).trim();
            if (name.length() == 0) continue;
            int e = html.indexOf("</article>", m.end());
            String desc = "";
            if (e > m.end()) {
                String blk = html.substring(m.end(), e);
                int d = blk.indexOf("<div class=\"desc\">");
                if (d >= 0) {
                    int de = blk.indexOf("</div>", d);
                    if (de > d) desc = blk.substring(d + 19, de).trim();
                }
            }
            if (low.length() > 0 && !(name.toLowerCase().contains(low) || desc.toLowerCase().contains(low))) continue;
            Item it = new Item();
            it.name = name;
            it.desc = desc;
            it.pageUrl = "https://gfork.zh-tw.eu.org/scripts/" + id + "/";
            it.codeUrl = "https://update.greasyfork.org.cn/scripts/" + id + "/x.user.js";
            out.add(it);
            count++;
        }
        if (out.isEmpty()) throw new Exception("镜像站没拿到脚本");
        return out;
    }

    private static String pctEncodeUrl(String u) {
        if (u == null) return null;
        StringBuilder sb = new StringBuilder(u.length() + 16);
        for (int i = 0; i < u.length(); i++) {
            char c = u.charAt(i);
            if (c <= 32 || c > 127) {
                sb.append('%');
                String hx = Integer.toHexString((int) c).toUpperCase();
                if (hx.length() < 2) sb.append('0');
                sb.append(hx);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /* ---------------- 内置脚本 ---------------- */

    private static final String[][] CURATED = {
            {
                "CSDN 纯净阅读",
                "https://blog.csdn.net/*\nhttps://*.blog.csdn.net/*",
                "去掉顶栏、推荐位、左侧工具条，放开正文高度限制",
                "GM_addStyle('#csdn-toolbar,.recommend-box,.more-toolbox,.tool-box,.passport-box," +
                ".toolbar-advert,#toolbarBoxOverlay,.left-tool,.csdn-side-toolbar{display:none!important}');\n" +
                "(function(){var t=document.querySelector('#content_views');\n" +
                "if(t){t.style.maxHeight='none';t.style.overflow='visible';}})();"
            },
            {
                "知乎去浮标",
                "*://*.zhihu.com/*",
                "去掉「App 内打开」浮标、登录弹层和底部推荐条",
                "(function(){\n" +
                "GM_addStyle('.OpenInAppButton,.AppBanner,.BottomBanner{display:none!important}');\n" +
                "var K=['App内打开','打开App','下载知乎'];\n" +
                "function kill(){var els=document.querySelectorAll('div,section,span,a,button');\n" +
                "for(var i=0;i<els.length;i++){var e=els[i];var tx=(e.innerText||'').replace(/\\s+/g,'');\n" +
                "if(tx.length>0&&tx.length<14){for(var k=0;k<K.length;k++){\n" +
                "if(tx.indexOf(K[k])>=0){var p=e;for(var j=0;j<4&&p.parentNode;j++)p=p.parentNode;\n" +
                "if(p&&p.parentNode)p.parentNode.removeChild(p);break;}}}}\n" +
                "kill();setTimeout(kill,1200);setTimeout(kill,2500);})();"
            },
            {
                "B站去广告位",
                "*://*.bilibili.com/*",
                "去掉首页频道推荐位、视频页广告卡与悬浮条",
                "GM_addStyle('.bili-header-channel,.ad-report,.floor-single-card," +
                ".video-card-ad-small,.slide-ad-exp,.ad-floor-cover{display:none!important}');"
            },
            {
                "百度搜索结果去推广",
                "*://*.baidu.com/s*",
                "去掉标「广告」「推广」的条目，只留自然结果",
                "(function(){\n" +
                "GM_addStyle('[data-tuiguang],.ec_tuiguang_pplink,.c-tips-container{display:none!important}');\n" +
                "function clean(){var r=document.querySelectorAll('div.result,div.result-op,div.c-container');\n" +
                "for(var i=0;i<r.length;i++){var t=(r[i].innerText||'').slice(0,80);\n" +
                "if(t.indexOf('广告')>=0||t.indexOf('推广')>=0){r[i].style.display='none';}}}\n" +
                "clean();setTimeout(clean,1500);})();"
            },
            {
                "自动展开全文",
                "*://blog.csdn.net/*\n*://*.jianshu.com/*\n*://*.zhihu.com/*\n*://*.cnblogs.com/*",
                "自动点「展开阅读全文」「阅读全文」「展开」按钮",
                "(function(){\n" +
                "var keys=['展开阅读全文','阅读全文','展开全文','显示全部'];\n" +
                "function go(){var els=document.querySelectorAll('div,span,a,button');\n" +
                "for(var i=0;i<els.length;i++){var e=els[i];var tx=(e.innerText||'').replace(/\\s+/g,'');\n" +
                "for(var k=0;k<keys.length;k++){if(tx===keys[k]){try{e.click();}catch(x){}}}}}\n" +
                "go();setTimeout(go,1200);setTimeout(go,3000);})();"
            },
            {
                "网页夜间模式",
                "*://*/*",
                "整页反色，图片视频再反回来，睡前看长文用",
                "GM_addStyle('html{filter:invert(1) hue-rotate(180deg)}" +
                "img,video,svg,.avatar{filter:invert(1) hue-rotate(180deg)!important}');"
            },
            {
                "去掉吸顶浮条",
                "*://*/*",
                "清理顶部悬浮的关注条、下载条、App 引导条",
                "(function(){\n" +
                "var H=window.innerHeight,W=window.innerWidth;\n" +
                "function clean(){var els=document.querySelectorAll('div,header,section,aside');\n" +
                "for(var i=0;i<els.length;i++){var e=els[i];var st=getComputedStyle(e);\n" +
                "if(st.position!=='fixed'&&st.position!=='sticky')continue;\n" +
                "var r=e.getBoundingClientRect();if(r.height<=0||r.height>H*0.22)continue;\n" +
                "if(r.width<W*0.7||r.top>H*0.35)continue;\n" +
                "var t=(e.innerText||'').replace(/\\s+/g,'').slice(0,40);\n" +
                "if(/关注|下载|打开|安装|客户端|App/.test(t)){e.parentNode&&e.parentNode.removeChild(e);}}}\n" +
                "clean();setTimeout(clean,1500);})();"
            },
    };
}
