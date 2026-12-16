package com.vmb.auto;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/** 油猴脚本（用户脚本）存储：名称 / 匹配规则 / 代码 / 开关 */
public class UserScriptStore {

    private static final String PREF = "ab_userscript";
    private static final String KEY = "list";

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static JSONArray list(Context c) {
        String raw = sp(c).getString(KEY, "");
        if (raw == null || raw.length() == 0) {
            JSONArray a = demo();
            save(c, a);
            return a;
        }
        try {
            return new JSONArray(raw);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public static void save(Context c, JSONArray a) {
        sp(c).edit().putString(KEY, a.toString()).commit();
    }

    public static JSONObject find(Context c, String id) {
        if (id == null || id.length() == 0) return null;
        JSONArray a = list(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return o;
        }
        return null;
    }

    public static int indexOf(Context c, String id) {
        JSONArray a = list(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return i;
        }
        return -1;
    }

    public static int countOn(Context c) {
        JSONArray a = list(c);
        int n = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optBoolean("on", true)) n++;
        }
        return n;
    }

    /* ---------- 依赖（@require / @resource）缓存 ---------- */

    private static SharedPreferences spReq(Context c) {
        return c.getSharedPreferences("ab_us_req", 0);
    }

    private static String reqKey(String url) {
        return "r_" + Integer.toHexString(url == null ? 0 : url.hashCode()) + "_" + (url == null ? 0 : url.length());
    }

    /** 解析头部 @require 的地址列表 */
    public static java.util.List<String> requires(String code) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        if (code == null) return out;
        String[] lines = code.split("[\\r\\n]+");
        for (String raw : lines) {
            String s = raw == null ? "" : raw.trim();
            if (s.length() == 0) continue;
            if (s.startsWith("// @require") || s.startsWith("//@require")) {
                String u = s.substring(s.indexOf("@require") + 8).trim();
                if (u.length() > 0) out.add(u);
            }
            if (s.contains("==/UserScript==")) break;
        }
        return out;
    }

    public static String getReq(Context c, String url) {
        try {
            return spReq(c).getString(reqKey(url), null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 下载一个依赖并缓存；返回是否成功 */
    public static boolean fetchReq(Context c, String url) {
        if (url == null || url.length() == 0) return false;
        try {
            if (url.contains("greasyfork.org/scripts/") && !url.contains("greasyfork.org.cn")) {
                url = url.replace("update.greasyfork.org", "update.greasyfork.org.cn").replace("greasyfork.org", "update.greasyfork.org.cn");
            }
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(20000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 400) return false;
            java.io.InputStream is = conn.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) {
                bo.write(buf, 0, n);
                if (bo.size() > 6000000) break;
            }
            is.close();
            String s = bo.toString("UTF-8");
            if (s.length() == 0) return false;
            spReq(c).edit().putString(reqKey(url), s).commit();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static String newId() {
        return "u" + System.currentTimeMillis();
    }

    public static JSONObject mk(String id, String name, String match, String code, boolean on) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name);
            o.put("match", match);
            o.put("code", code);
            o.put("on", on);
        } catch (Exception ignored) {
        }
        return o;
    }

    /**
     * 网址匹配。规则写法：一行一条，支持 * 通配（可跨 /），也接受 @match / @include 前缀，
     * 以及 re: 开头的正则。任意一行命中即执行。
     */
    public static boolean matches(String spec, String url) {
        if (spec == null || url == null) return false;
        String[] lines = spec.split("[\\r\\n]+");
        for (String raw : lines) {
            String s = raw == null ? "" : raw.trim();
            if (s.length() == 0) continue;
            if (s.startsWith("//")) continue;
            if (s.startsWith("@match")) s = s.substring(6).trim();
            else if (s.startsWith("@include")) s = s.substring(8).trim();
            if (s.length() == 0) continue;
            try {
                if (s.startsWith("re:")) {
                    if (url.matches(s.substring(3))) return true;
                    continue;
                }
                StringBuilder re = new StringBuilder();
                for (int i = 0; i < s.length(); i++) {
                    char ch = s.charAt(i);
                    if (ch == '*') re.append(".*");
                    else if ("\\.[]{}()+-^$|?".indexOf(ch) >= 0) re.append('\\').append(ch);
                    else re.append(ch);
                }
                if (url.matches(re.toString())) return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    /** 从油猴脚本头部解析出名称与匹配规则；解析不到返回 null 项 */
    public static String[] parseHeader(String code) {
        String[] r = new String[2];
        if (code == null) return r;
        String[] lines = code.split("[\\r\\n]+");
        StringBuilder ms = new StringBuilder();
        for (String raw : lines) {
            String s = raw == null ? "" : raw.trim();
            if (s.length() == 0) continue;
            if (s.startsWith("//") || s.startsWith("/*") || s.startsWith("*")) {
                String body = s.replaceFirst("^[/\\*\\s]+", "").trim();
                if (body.startsWith("@name")) {
                    String v = body.substring(5).trim();
                    if (v.length() > 0 && r[0] == null) r[0] = v;
                } else if (body.startsWith("@match")) {
                    String v = body.substring(6).trim();
                    if (v.length() > 0) ms.append(v).append('\n');
                } else if (body.startsWith("@include")) {
                    String v = body.substring(8).trim();
                    if (v.length() > 0) ms.append(v).append('\n');
                }
            }
            if (s.indexOf("==/UserScript==") >= 0) break;
        }
        if (ms.length() > 0) r[1] = ms.toString().trim();
        return r;
    }

    /** 解析完整头部：0=name 1=desc 2=author 3=version 4=match 5=namespace 6=size */
    public static String[] parseMeta(String code) {
        String[] r = new String[7];
        if (code == null) return r;
        r[6] = code.length() + "";
        StringBuilder ds = new StringBuilder();
        StringBuilder ms = new StringBuilder();
        String[] lines = code.split("[\r\n]+");
        for (String raw : lines) {
            String s = raw == null ? "" : raw.trim();
            if (s.length() == 0) continue;
            if (s.indexOf("==/UserScript==") >= 0) break;
            if (!(s.startsWith("//") || s.startsWith("/*") || s.startsWith("*"))) continue;
            String body = s.replaceFirst("^[/\\*\\s]+", "").trim();
            if (body.startsWith("@name:zh") || body.startsWith("@description:zh")) {
                int c = body.indexOf(':');
                int c2 = body.indexOf(':', c + 1);
                if (c2 > 0) body = body.substring(0, c) + body.substring(c2 + 1);
            }
            if (body.startsWith("@name ") || body.startsWith("@name\t")) {
                String v = body.substring(5).trim();
                if (r[0] == null && v.length() > 0) r[0] = v;
            } else if (body.startsWith("@description ") || body.startsWith("@description\t")
                    || body.startsWith("@description:")) {
                String v = body.substring(12).trim();
                if (v.length() > 0) ds.append(ds.length() > 0 ? " " : "").append(v);
            } else if (body.startsWith("@author ")) {
                String v = body.substring(7).trim();
                if (v.length() > 0) r[2] = v;
            } else if (body.startsWith("@version ")) {
                String v = body.substring(8).trim();
                if (v.length() > 0) r[3] = v;
            } else if (body.startsWith("@namespace ")) {
                String v = body.substring(10).trim();
                if (v.length() > 0) r[5] = v;
            } else if (body.startsWith("@match ") || body.startsWith("@include ")) {
                String v = body.substring(body.indexOf(' ') + 1).trim();
                if (v.length() > 0) ms.append(v).append('\n');
            }
        }
        r[1] = ds.length() == 0 ? null : ds.toString();
        r[4] = ms.length() == 0 ? null : ms.toString().trim();
        return r;
    }

    private static JSONArray demo() {
        JSONArray a = new JSONArray();
        a.put(mk("u_csdn", "CSDN 纯净阅读",
                "https://blog.csdn.net/*\nhttps://*.blog.csdn.net/*",
                "GM_addStyle('#csdn-toolbar,.recommend-box,.more-toolbox,.tool-box,.passport-box,' +\n"
                        + "'.toolbar-advert,#toolbarBoxOverlay,.left-tool,.csdn-side-toolbar{display:none!important}');\n"
                        + "(function(){var t=document.querySelector('#content_views');\n"
                        + "if(t){t.style.maxHeight='none';t.style.overflow='visible';}})();",
                true));
        a.put(mk("u_night", "网页夜间模式",
                "*://*/*",
                "GM_addStyle('html{filter:invert(1) hue-rotate(180deg)}' +\n"
                        + "'img,video,svg,.avatar{filter:invert(1) hue-rotate(180deg)!important}');",
                false));
        a.put(mk("u_title", "标题加标记（示例）",
                "*://*/*",
                "document.title='[AB] '+document.title;",
                false));
        return a;
    }
}
