package com.vmb.auto;

import android.webkit.WebView;

import java.util.ArrayList;

/**
 * 4.15.0 窗口结构唯一入口。
 *
 * 旧实现把同一个窗口拆成 8 个平行 ArrayList，关窗、排序、批量各写一套下标搬家，
 * 任何一条路径少搬一个数组，就会出现“窗口对不上、后台页指错窗”。
 *
 * 这里保留原数组给 1.9 万行既有代码读取，但结构变更只允许走本类：
 * 新增、删除、只保留当前、清空、排序、补齐，都在这一个地方完成。
 * 每个窗口另发一个单调递增的 wid，运行上下文与批量队列只认 wid，不认下标。
 */
public final class WindowStore {

    public final ArrayList<String> urls = new ArrayList<String>();
    public final ArrayList<String> titles = new ArrayList<String>();
    public final ArrayList<String> uas = new ArrayList<String>();
    public final ArrayList<Boolean> uaLocks = new ArrayList<Boolean>();
    public final ArrayList<Boolean> loading = new ArrayList<Boolean>();
    /** 每窗独立代理，空串=走全局/直连；4.17.0 起随窗口快照持久化 */
    public final ArrayList<String> proxies = new ArrayList<String>();
    public final ArrayList<WinCookieJar> jars = new ArrayList<WinCookieJar>();
    public final ArrayList<Boolean> cookieSeeds = new ArrayList<Boolean>();
    public final ArrayList<WebView> webs = new ArrayList<WebView>();
    /** 稳定身份：只增不减，不随排序/关窗变化 */
    public final ArrayList<Long> wids = new ArrayList<Long>();

    private long nextWid = 1L;

    public int size() {
        return urls.size();
    }

    public boolean isEmpty() {
        return urls.isEmpty();
    }

    public long widAt(int idx) {
        ensure();
        if (idx < 0 || idx >= wids.size()) return 0L;
        Long v = wids.get(idx);
        return v == null ? 0L : v.longValue();
    }

    public int indexOfWid(long wid) {
        if (wid <= 0L) return -1;
        for (int i = 0; i < wids.size(); i++) {
            Long v = wids.get(i);
            if (v != null && v.longValue() == wid) return i;
        }
        return -1;
    }

    /** 新增一个完整窗口，返回下标；wid 自动分配 */
    public int add(String url, String title, String ua, boolean uaLock,
                   boolean isLoading, WinCookieJar jar, boolean cookieSeed) {
        long wid = nextWid++;
        return addWithWid(wid, url, title, ua, uaLock, isLoading, jar, cookieSeed, null);
    }

    /** 保留原 wid 新增（只保留当前窗口、恢复窗口时使用） */
    public int addWithWid(long wid, String url, String title, String ua, boolean uaLock,
                          boolean isLoading, WinCookieJar jar, boolean cookieSeed, WebView wv) {
        return addWithWid(wid, url, title, ua, uaLock, isLoading, jar, cookieSeed, "", wv);
    }

    /** 4.17.0：恢复窗口时一并带回每窗代理 */
    public int addWithWid(long wid, String url, String title, String ua, boolean uaLock,
                          boolean isLoading, WinCookieJar jar, boolean cookieSeed,
                          String proxy, WebView wv) {
        if (wid <= 0L) wid = nextWid++;
        if (wid >= nextWid) nextWid = wid + 1L;
        urls.add(url == null ? "" : url);
        titles.add(title == null ? "" : title);
        uas.add(ua == null ? "" : ua);
        uaLocks.add(Boolean.valueOf(uaLock));
        loading.add(Boolean.valueOf(isLoading));
        proxies.add(proxy == null ? "" : proxy);
        jars.add(jar == null ? new WinCookieJar() : jar);
        cookieSeeds.add(Boolean.valueOf(cookieSeed));
        webs.add(wv);
        wids.add(Long.valueOf(wid));
        return urls.size() - 1;
    }

    /** 删除一个窗口的全部字段，返回被删窗口的 wid；调用方负责停 RunCtx */
    public long removeAt(int idx) {
        ensure();
        if (idx < 0 || idx >= urls.size()) return 0L;
        long wid = widAt(idx);
        urls.remove(idx);
        if (idx < titles.size()) titles.remove(idx);
        if (idx < uas.size()) uas.remove(idx);
        if (idx < uaLocks.size()) uaLocks.remove(idx);
        if (idx < loading.size()) loading.remove(idx);
        if (idx < proxies.size()) proxies.remove(idx);
        if (idx < jars.size()) jars.remove(idx);
        if (idx < cookieSeeds.size()) cookieSeeds.remove(idx);
        if (idx < webs.size()) webs.remove(idx);
        if (idx < wids.size()) wids.remove(idx);
        return wid;
    }

    /** 只保留一个窗口：字段和 wid 原样保留 */
    public void keepOnly(int idx) {
        ensure();
        if (idx < 0 || idx >= urls.size()) return;
        String u = urls.get(idx);
        String t = idx < titles.size() ? titles.get(idx) : "";
        String a = idx < uas.size() ? uas.get(idx) : "";
        boolean lk = idx < uaLocks.size() && uaLocks.get(idx).booleanValue();
        boolean ld = idx < loading.size() && loading.get(idx).booleanValue();
        String px = idx < proxies.size() ? proxies.get(idx) : "";
        WinCookieJar j = idx < jars.size() ? jars.get(idx) : null;
        boolean sd = idx < cookieSeeds.size() && cookieSeeds.get(idx).booleanValue();
        WebView wv = idx < webs.size() ? webs.get(idx) : null;
        long wid = widAt(idx);
        clear();
        addWithWid(wid, u, t, a, lk, ld, j, sd, px, wv);
    }

    /** 启动恢复：先暂存持久化的每窗 Cookie 容器，等窗口槽位补齐后再对齐 */
    public void replaceJars(ArrayList<WinCookieJar> list) {
        jars.clear();
        if (list != null) jars.addAll(list);
    }

    /** 销毁全部 WebView，但保留窗口条目（重置/退出时使用） */
    public void clearWebViews() {
        webs.clear();
    }

    /** 4.17.0：每窗代理读写；空串=走全局/直连 */
    public String proxyAt(int idx) {
        ensure();
        if (idx < 0 || idx >= proxies.size()) return "";
        String p = proxies.get(idx);
        return p == null ? "" : p.trim();
    }

    public void setProxy(int idx, String proxy) {
        ensure();
        if (idx < 0 || idx >= proxies.size()) return;
        proxies.set(idx, proxy == null ? "" : proxy.trim());
    }

    public void clear() {
        urls.clear();
        titles.clear();
        uas.clear();
        uaLocks.clear();
        loading.clear();
        proxies.clear();
        jars.clear();
        cookieSeeds.clear();
        webs.clear();
        wids.clear();
    }

    /** 按给定旧下标顺序重排全部字段；wid 跟着窗口走，不跟着下标走 */
    public void sortByOrder(ArrayList<Integer> ord) {
        ensure();
        int n = urls.size();
        if (ord == null || ord.size() != n) return;
        ArrayList<String> u2 = new ArrayList<String>();
        ArrayList<String> t2 = new ArrayList<String>();
        ArrayList<String> a2 = new ArrayList<String>();
        ArrayList<Boolean> l2 = new ArrayList<Boolean>();
        ArrayList<Boolean> d2 = new ArrayList<Boolean>();
        ArrayList<String> p2 = new ArrayList<String>();
        ArrayList<WinCookieJar> j2 = new ArrayList<WinCookieJar>();
        ArrayList<Boolean> s2 = new ArrayList<Boolean>();
        ArrayList<WebView> w2 = new ArrayList<WebView>();
        ArrayList<Long> i2 = new ArrayList<Long>();
        for (Integer o : ord) {
            int i = o.intValue();
            if (i < 0 || i >= n) continue;
            u2.add(urls.get(i));
            t2.add(i < titles.size() ? titles.get(i) : "");
            a2.add(i < uas.size() ? uas.get(i) : "");
            l2.add(Boolean.valueOf(i < uaLocks.size() && uaLocks.get(i).booleanValue()));
            d2.add(Boolean.valueOf(i < loading.size() && loading.get(i).booleanValue()));
            p2.add(i < proxies.size() ? proxies.get(i) : "");
            j2.add(i < jars.size() ? jars.get(i) : new WinCookieJar());
            s2.add(Boolean.valueOf(i < cookieSeeds.size() && cookieSeeds.get(i).booleanValue()));
            w2.add(i < webs.size() ? webs.get(i) : null);
            i2.add(Long.valueOf(widAt(i)));
        }
        clear();
        urls.addAll(u2);
        titles.addAll(t2);
        uas.addAll(a2);
        uaLocks.addAll(l2);
        loading.addAll(d2);
        proxies.addAll(p2);
        jars.addAll(j2);
        cookieSeeds.addAll(s2);
        webs.addAll(w2);
        wids.addAll(i2);
    }

    /** 所有平行数组按 urls 的长度补齐或裁短；缺 wid 的窗口补一个新身份 */
    public void ensure() {
        int n = urls.size();
        while (titles.size() < n) titles.add("");
        while (titles.size() > n) titles.remove(titles.size() - 1);
        while (uas.size() < n) uas.add("");
        while (uas.size() > n) uas.remove(uas.size() - 1);
        while (uaLocks.size() < n) uaLocks.add(Boolean.FALSE);
        while (uaLocks.size() > n) uaLocks.remove(uaLocks.size() - 1);
        while (loading.size() < n) loading.add(Boolean.FALSE);
        while (loading.size() > n) loading.remove(loading.size() - 1);
        while (proxies.size() < n) proxies.add("");
        while (proxies.size() > n) proxies.remove(proxies.size() - 1);
        while (jars.size() < n) jars.add(new WinCookieJar());
        while (jars.size() > n) jars.remove(jars.size() - 1);
        while (cookieSeeds.size() < n) cookieSeeds.add(Boolean.FALSE);
        while (cookieSeeds.size() > n) cookieSeeds.remove(cookieSeeds.size() - 1);
        while (webs.size() < n) webs.add(null);
        while (webs.size() > n) webs.remove(webs.size() - 1);
        while (wids.size() < n) wids.add(Long.valueOf(nextWid++));
        while (wids.size() > n) wids.remove(wids.size() - 1);
        for (int i = 0; i < n; i++) {
            Long v = wids.get(i);
            if (v == null || v.longValue() <= 0L) {
                wids.set(i, Long.valueOf(nextWid++));
            } else if (v.longValue() >= nextWid) {
                nextWid = v.longValue() + 1L;
            }
        }
    }

    /** 返回空串表示一致；否则给出具体哪个数组长度不对 */
    public String inconsistency() {
        int n = urls.size();
        StringBuilder sb = new StringBuilder();
        if (titles.size() != n) sb.append("titles=").append(titles.size()).append(" ");
        if (uas.size() != n) sb.append("uas=").append(uas.size()).append(" ");
        if (uaLocks.size() != n) sb.append("uaLocks=").append(uaLocks.size()).append(" ");
        if (loading.size() != n) sb.append("loading=").append(loading.size()).append(" ");
        if (proxies.size() != n) sb.append("proxies=").append(proxies.size()).append(" ");
        if (jars.size() != n) sb.append("jars=").append(jars.size()).append(" ");
        if (cookieSeeds.size() != n) sb.append("cookieSeeds=").append(cookieSeeds.size()).append(" ");
        if (webs.size() != n) sb.append("webs=").append(webs.size()).append(" ");
        if (wids.size() != n) sb.append("wids=").append(wids.size()).append(" ");
        if (sb.length() == 0) return "";
        return "窗口数组不一致：urls=" + n + "，" + sb.toString().trim();
    }
}
