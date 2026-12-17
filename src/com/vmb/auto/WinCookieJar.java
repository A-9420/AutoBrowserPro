package com.vmb.auto;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;

/**
 * 一个窗口自己的 Cookie 容器。
 *
 * Android 的 CookieManager 是进程级单例，多个 WebView 默认共用一份 Cookie。
 * 这里给每个窗口维护一张 host -> Cookie 头的表，并在主框架请求上按窗口注入，
 * 从而让同一台手机上的两个窗口可以各自保持自己的登录态。
 *
 * 说明：JS 里 document.cookie 和表单 POST 仍然会落到系统 CookieManager，
 * 因此本类只负责页面导航的 Cookie 隔离；跨窗口并发 POST 无法完全隔离，
 * 这是单进程 WebView 的系统限制，不冒充“真隔离”。
 */
public class WinCookieJar {

    /** host（不带端口） -> "a=1; b=2" */
    public HashMap<String, String> hosts = new HashMap<String, String>();
    /** 最近一次使用时间，用于容器池排序 */
    public long lastUsed = 0;

    public static String hostOf(String url) {
        if (url == null || url.length() == 0) return "";
        try {
            String h = android.net.Uri.parse(url).getHost();
            return h == null ? "" : h.toLowerCase(Locale.US);
        } catch (Throwable t) {
            return "";
        }
    }

    public synchronized boolean isEmpty() {
        return hosts.isEmpty();
    }

    public synchronized int cookieCount() {
        int n = 0;
        for (String v : hosts.values()) {
            if (v == null || v.length() == 0) continue;
            for (String one : v.split(";")) if (one.trim().length() > 0) n++;
        }
        return n;
    }

    public synchronized int hostCount() {
        return hosts.size();
    }

    /** 取当前 URL 应该带的 Cookie 头；精确域优先，再按父域从长到短补，不重复同名 Cookie */
    public synchronized String headerFor(String url) {
        String host = hostOf(url);
        if (host.length() == 0) return "";
        java.util.ArrayList<String> keys = new java.util.ArrayList<String>(hosts.keySet());
        java.util.Collections.sort(keys, new java.util.Comparator<String>() {
            public int compare(String a, String b) {
                String ba = a == null ? "" : (a.startsWith(".") ? a.substring(1) : a);
                String bb = b == null ? "" : (b.startsWith(".") ? b.substring(1) : b);
                if (ba.equals(host) && !bb.equals(host)) return -1;
                if (bb.equals(host) && !ba.equals(host)) return 1;
                if (ba.length() != bb.length()) return bb.length() - ba.length();
                return ba.compareTo(bb);
            }
        });
        StringBuilder sb = new StringBuilder();
        java.util.HashSet<String> names = new java.util.HashSet<String>();
        for (String key : keys) {
            if (key == null || key.length() == 0) continue;
            String base = key.startsWith(".") ? key.substring(1) : key;
            if (!host.equals(base) && !host.endsWith("." + base)) continue;
            String v = hosts.get(key);
            if (v == null || v.length() == 0) continue;
            for (String one : v.split(";")) {
                String t = one.trim();
                if (t.length() == 0) continue;
                int eq = t.indexOf('=');
                String name = eq > 0 ? t.substring(0, eq).trim() : t;
                if (name.length() == 0 || !names.add(name)) continue;
                if (sb.length() > 0) sb.append("; ");
                sb.append(t);
            }
        }
        return sb.toString();
    }

    /** 用系统 CookieManager 抓到的整条 Cookie 覆盖这个 host */
    public synchronized void putHost(String host, String cookieLine) {
        if (host == null || host.length() == 0) return;
        host = host.toLowerCase(Locale.US);
        if (cookieLine == null || cookieLine.trim().length() == 0) {
            hosts.remove(host);
        } else {
            hosts.put(host, cookieLine.trim());
        }
        lastUsed = System.currentTimeMillis();
    }

    /** 解析 Set-Cookie，合并 name=value；Path/HttpOnly/SameSite 等属性不参与存储 */
    public synchronized void addSetCookie(String url, String setCookie) {
        if (setCookie == null) return;
        String host = hostOf(url);
        if (host.length() == 0) return;
        String first = setCookie.split(";", 2)[0].trim();
        int eq = first.indexOf('=');
        if (eq <= 0) return;
        String name = first.substring(0, eq).trim();
        if (name.length() == 0) return;
        String domain = host;
        try {
            String[] parts = setCookie.split(";");
            for (int i = 1; i < parts.length; i++) {
                String p = parts[i].trim();
                String pl = p.toLowerCase(Locale.US);
                /* 必须是属性名 domain=，不能把 xdomain= 之类误当 Domain */
                if (pl.startsWith("domain=")) {
                    String dm = p.substring(7).trim().toLowerCase(Locale.US);
                    String base = dm.startsWith(".") ? dm.substring(1) : dm;
                    /* 只接受当前 host 本身或它的父域，拒绝外域 Set-Cookie 污染容器 */
                    if (base.length() > 0 && (host.equals(base) || host.endsWith("." + base))) domain = dm;
                }
            }
        } catch (Throwable ignored) { }
        String old = hosts.get(domain);
        StringBuilder sb = new StringBuilder();
        if (old != null && old.length() > 0) {
            for (String one : old.split(";")) {
                String t = one.trim();
                if (t.length() == 0) continue;
                int e2 = t.indexOf('=');
                String n2 = e2 > 0 ? t.substring(0, e2).trim() : t;
                if (n2.equals(name)) continue;
                if (sb.length() > 0) sb.append("; ");
                sb.append(t);
            }
        }
        if (sb.length() > 0) sb.append("; ");
        sb.append(first);
        hosts.put(domain, sb.toString());
        lastUsed = System.currentTimeMillis();
    }

    public synchronized java.util.ArrayList<String> hostKeys() {
        return new java.util.ArrayList<String>(hosts.keySet());
    }

    public synchronized void clear() {
        hosts.clear();
        lastUsed = 0;
    }

    public synchronized JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            for (String k : hosts.keySet()) o.put(k, hosts.get(k));
            o.put("__last", lastUsed);
        } catch (Throwable ignored) { }
        return o;
    }

    public static WinCookieJar fromJson(JSONObject o) {
        WinCookieJar j = new WinCookieJar();
        if (o == null) return j;
        try {
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                if ("__last".equals(k)) { j.lastUsed = o.optLong(k, 0); continue; }
                String v = o.optString(k, "");
                if (v != null && v.length() > 0) j.hosts.put(k.toLowerCase(Locale.US), v);
            }
        } catch (Throwable ignored) { }
        return j;
    }
}
