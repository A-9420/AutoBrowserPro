package com.vmb.auto;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 代理池：文件流式存储（支持万级到亿级目标），多源并发抓取，分批测速，地区识别。
 * 源清单在 assets/proxy_sources.txt（600+ 条具体地址），逐个扫；抓不到就跳过，不伪造节点。
 */
public class ProxyPool {

    public interface Cb {
        void progress(String text);
        void done(String text);
    }

    private static volatile boolean stop = false;
    public static void cancel() { stop = true; }

    public static File poolFile(Context ctx) { return new File(ctx.getFilesDir(), "proxy_pool.txt"); }
    public static File goodFile(Context ctx) { return new File(ctx.getFilesDir(), "proxy_good.txt"); }
    private static File srcLogFile(Context ctx) { return new File(ctx.getFilesDir(), "proxy_src_log.txt"); }

    public static int count(Context ctx) { return countLines(poolFile(ctx)); }
    public static int goodCount(Context ctx) { return countLines(goodFile(ctx)); }

    private static int countLines(File f) {
        int n = 0;
        try {
            if (!f.exists()) return 0;
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)));
            String line;
            while ((line = r.readLine()) != null) if (line.trim().length() > 0) n++;
            r.close();
        } catch (Throwable ignored) { }
        return n;
    }

    /** 旧版存在 SharedPreferences 里的小池子迁移到文件 */
    public static void migrate(Context ctx) {
        try {
            File f = poolFile(ctx);
            if (f.exists()) return;
            String raw = ctx.getSharedPreferences("ab_proxy", 0).getString("pool", "");
            if (raw.length() > 0) {
                BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f)));
                w.write(raw);
                w.close();
            }
        } catch (Throwable ignored) { }
    }

    /* ---------------- 源清单 ---------------- */

    public static int sourceCount(Context ctx) {
        int n = 0;
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(
                    ctx.getAssets().open("proxy_sources.txt")));
            while (r.readLine() != null) n++;
            r.close();
        } catch (Throwable ignored) { }
        return n;
    }

    private static ArrayList<String> loadSources(Context ctx) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(
                    ctx.getAssets().open("proxy_sources.txt")));
            String line;
            while ((line = r.readLine()) != null) {
                String t = line.trim();
                if (t.length() > 0 && !t.startsWith("#")) out.add(t);
            }
            r.close();
        } catch (Throwable ignored) { }
        java.util.LinkedHashSet<String> ordered = new java.util.LinkedHashSet<String>();
        for (String u : userSources(ctx)) ordered.add(u);
        try {
            File log = srcLogFile(ctx);
            if (log.exists()) {
                BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(log)));
                String line;
                while ((line = r.readLine()) != null) {
                    String[] p = line.split("\t");
                    if (p.length > 1) ordered.add(p[1]);
                }
                r.close();
            }
        } catch (Throwable ignored) { }
        for (String u : out) if (u.contains("proxylist.download") || u.contains("proxyscrape.com") || u.contains("geonode.com")) ordered.add(u);
        ordered.addAll(out);
        return new ArrayList<String>(ordered);
    }

    private static final LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<String>();

    /** 10 秒极速更新：256 路并发，硬截止落盘，慢源不能拖住整轮。 */
    public static void update(final Context ctx, final int target, final Cb cb) {
        stop = false;
        migrate(ctx);
        final ArrayList<String> sources = loadSources(ctx);
        if (sources.isEmpty()) { cb.done("源清单为空，安装包可能不完整"); return; }
        new Thread(new Runnable() {
            public void run() {
                final long deadline = System.currentTimeMillis() + 10000L;
                final AtomicInteger added = new AtomicInteger();
                final AtomicInteger scanned = new AtomicInteger();
                final AtomicInteger liveSrc = new AtomicInteger();
                final int oldCount = count(ctx);
                final java.util.Set<String> seen = Collections.synchronizedSet(new HashSet<String>());
                final StringBuilder srcLog = new StringBuilder();
                BufferedWriter w = null;
                ExecutorService ex = null;
                try {
                    if (target <= 1000000) {
                        File f = poolFile(ctx);
                        if (f.exists()) {
                            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)));
                            String line;
                            while ((line = r.readLine()) != null) {
                                String t = line.trim();
                                if (t.length() > 0) seen.add(entryAddr(t));
                            }
                            r.close();
                        }
                    }
                    w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(poolFile(ctx), true)), 1024 * 256);
                    ex = Executors.newFixedThreadPool(256);
                    for (final String src : sources) {
                        ex.execute(new Runnable() {
                            public void run() {
                                try {
                                    if (stop || System.currentTimeMillis() >= deadline) return;
                                    int got = grabSource(src, deadline);
                                    scanned.incrementAndGet();
                                    if (got > 0) liveSrc.incrementAndGet();
                                    // 已完成源无论有没有数据都记录，不能再从诊断列表里消失。
                                    synchronized (srcLog) { srcLog.append(got).append('\t').append(src).append('\n'); }
                                } catch (Throwable ignored) { }
                            }
                        });
                    }
                    ex.shutdown();
                    long lastProgress = 0;
                    while (!stop && System.currentTimeMillis() < deadline && oldCount + added.get() < target) {
                        String item = queue.poll(80, TimeUnit.MILLISECONDS);
                        if (item != null) {
                            if (target > 1000000 || seen.add(entryAddr(item))) {
                                w.write(item);
                                w.newLine();
                                added.incrementAndGet();
                            }
                        }
                        long now = System.currentTimeMillis();
                        if (now - lastProgress >= 250) {
                            lastProgress = now;
                            cb.progress("极速更新中：256 路并发，已响应 " + scanned.get() + "/" + sources.size()
                                    + " 源，有数据 " + liveSrc.get() + " 个，新增 " + added.get()
                                    + " 条，剩 " + Math.max(0, (deadline - now + 999) / 1000) + " 秒");
                        }
                    }
                    // 截止后立即收走已经到达的数据，不再等待任何慢源。
                    String item;
                    long drainEnd = System.currentTimeMillis() + 150L;
                    while (System.currentTimeMillis() < drainEnd && (item = queue.poll()) != null) {
                        if (target <= 1000000 && !seen.add(entryAddr(item))) continue;
                        w.write(item);
                        w.newLine();
                        added.incrementAndGet();
                    }
                    stop = true;
                    ex.shutdownNow();
                    w.flush();
                    w.close();
                    w = null;
                    synchronized (srcLog) { saveSrcLog(ctx, srcLog.toString()); }
                    int total = count(ctx);
                    cb.done("10 秒极速更新完成：有数据源 " + liveSrc.get() + " 个，本次新增 " + added.get()
                            + " 条，池内共 " + total + " 条。慢源已跳过，点「源诊断」可查看有效源。");
                } catch (Throwable t) {
                    stop = true;
                    try { if (ex != null) ex.shutdownNow(); } catch (Throwable ignored) { }
                    try { if (w != null) w.close(); } catch (Throwable ignored) { }
                    cb.done("更新失败：" + t.getMessage());
                }
            }
        }, "proxy-fast-update").start();
    }

    private static String entryAddr(String e) {
        int k = e.indexOf('|');
        return k > 0 ? e.substring(0, k) : e;
    }

    /** 协议：socks5 或 http */
    public static String schemeOf(String addr) {
        String a = entryAddr(addr);
        return a.toLowerCase(java.util.Locale.ROOT).startsWith("socks5://") ? "socks5" : "http";
    }

    /** 去掉协议前缀与地区字段，只留 host:port */
    public static String hostPortOf(String addr) {
        String a = entryAddr(addr);
        int p = a.indexOf("://");
        if (p > 0) a = a.substring(p + 3);
        return a;
    }

    /** 抓一个源：文本/JSON 都按 IP:端口 正则提取，返回条数 */
    private static int grabSource(String url, long deadline) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            int left = (int) Math.max(1, deadline - System.currentTimeMillis());
            c.setConnectTimeout(Math.min(3500, left));
            c.setReadTimeout(Math.min(5500, left));
            c.setRequestProperty("User-Agent", "Mozilla/5.0 AutoBrowserPro");
            if (c.getResponseCode() != 200) return 0;
            InputStream is = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n, total = 0;
            while (System.currentTimeMillis() < deadline && total < 3 * 1024 * 1024
                    && (n = is.read(buf)) > 0) { bo.write(buf, 0, n); total += n; }
            is.close();
            c.disconnect();
            String body = new String(bo.toByteArray(), "UTF-8");
            boolean socks = url.toLowerCase(java.util.Locale.ROOT).contains("socks");
            String prefix = socks ? "socks5://" : "";
            int got = 0;
            Matcher m = Pattern.compile("(\\d{1,3}(?:\\.\\d{1,3}){3})[\\s:\"',|]{1,3}(\\d{2,5})").matcher(body);
            while (m.find()) {
                int port = Integer.parseInt(m.group(2));
                if (port < 1 || port > 65535) continue;
                queue.offer(prefix + m.group(1) + ":" + port + "|??");
                got++;
                if (got > 40000) break;
            }
            // JSON 源（geonode 等）：按 data[] 正规解析，字段顺序长，正则窗口不可靠
            if (body.length() > 2 && body.charAt(0) == '{' && body.indexOf("\"data\"") >= 0) {
                try {
                    JSONObject root = new JSONObject(body);
                    JSONArray arr = root.optJSONArray("data");
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            String ip = o.optString("ip", "");
                            String ps = o.optString("port", "");
                            if (ip.length() == 0 || ps.length() == 0) continue;
                            int port = Integer.parseInt(ps);
                            if (port < 1 || port > 65535) continue;
                            String pr = o.optString("protocols", "http");
                            if (pr.contains("socks") && !socks) continue;
                            queue.offer(prefix + ip + ":" + port + "|??");
                            got++;
                            if (got > 40000) break;
                        }
                    }
                } catch (Throwable ignored) { }
            }
            if (got == 0 && body.indexOf("\"ip\"") >= 0 && body.indexOf("\"port\"") >= 0) {
                Matcher jm = Pattern.compile("\"ip\"\\s*:\\s*\"((?:\\d{1,3}\\.){3}\\d{1,3})\"[\\s\\S]{0,160}?\"port\"\\s*:\\s*\"?(\\d{2,5})\"?").matcher(body);
                while (jm.find()) {
                    int port = Integer.parseInt(jm.group(2));
                    if (port < 1 || port > 65535) continue;
                    queue.offer(prefix + jm.group(1) + ":" + port + "|??");
                    got++;
                    if (got > 40000) break;
                }
            }
            return got;
        } catch (Throwable ignored) { }
        return 0;
    }

    private static void saveSrcLog(Context ctx, String text) {
        try {
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(
                    new FileOutputStream(srcLogFile(ctx), false)));
            w.write(text);
            w.close();
        } catch (Throwable ignored) { }
    }

    /** 源诊断：有效源在前，其余已完成源也保留；格式「条数 TAB 地址」。 */
    public static ArrayList<String> srcLogTop(Context ctx, int limit) {
        ArrayList<String> all = readSrcLog(ctx);
        Collections.sort(all, new java.util.Comparator<String>() {
            public int compare(String a, String b) {
                return srcCount(b) - srcCount(a);
            }
        });
        if (all.size() > limit) return new ArrayList<String>(all.subList(0, limit));
        return all;
    }

    /** 返回：已完成源数、有数据源数、累计提取节点数。 */
    public static int[] srcStats(Context ctx) {
        ArrayList<String> all = readSrcLog(ctx);
        int live = 0, proxies = 0;
        for (String row : all) {
            int n = srcCount(row);
            if (n > 0) live++;
            proxies += n;
        }
        return new int[] { all.size(), live, proxies };
    }

    private static int srcCount(String row) {
        try { return Integer.parseInt(row.split("\t")[0]); }
        catch (Throwable ignored) { return 0; }
    }

    private static ArrayList<String> readSrcLog(Context ctx) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            File f = srcLogFile(ctx);
            if (!f.exists()) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)));
            String line;
            while ((line = r.readLine()) != null) if (line.trim().length() > 0) out.add(line);
            r.close();
        } catch (Throwable ignored) { }
        return out;
    }

    /* ---------------- 地区识别 ---------------- */

    public static void geoLookup(final Context ctx, final int limit, final Cb cb) {
        stop = false;
        new Thread(new Runnable() {
            public void run() {
                try {
                    File f = poolFile(ctx);
                    if (!f.exists()) { cb.done("池子是空的，先更新代理。"); return; }
                    ArrayList<String> lines = new ArrayList<String>();
                    BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)));
                    String line;
                    while ((line = r.readLine()) != null) lines.add(line.trim());
                    r.close();
                    int changed = 0, queried = 0;
                    for (int i = 0; i < lines.size() && queried < limit && !stop; i += 100) {
                        StringBuilder body = new StringBuilder("[");
                        ArrayList<Integer> idx = new ArrayList<Integer>();
                        for (int j = i; j < Math.min(i + 100, lines.size()) && queried < limit; j++) {
                            String[] p = lines.get(j).split("\\|");
                            if (p.length > 1 && !"??".equals(p[1])) continue;
                            if (body.length() > 1) body.append(",");
                            body.append("\"").append(p[0].split(":")[0]).append("\"");
                            idx.add(j);
                            queried++;
                        }
                        body.append("]");
                        if (idx.size() == 0) continue;
                        try {
                            HttpURLConnection c = (HttpURLConnection)
                                    new URL("http://ip-api.com/batch?fields=query,countryCode").openConnection();
                            c.setRequestMethod("POST");
                            c.setDoOutput(true);
                            c.setConnectTimeout(12000);
                            c.setReadTimeout(15000);
                            c.setRequestProperty("Content-Type", "application/json");
                            java.io.OutputStream os = c.getOutputStream();
                            os.write(body.toString().getBytes("UTF-8"));
                            os.close();
                            BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
                            StringBuilder resp = new StringBuilder();
                            String l2;
                            while ((l2 = br.readLine()) != null) resp.append(l2);
                            br.close();
                            JSONArray arr = new JSONArray(resp.toString());
                            for (int k = 0; k < arr.length() && k < idx.size(); k++) {
                                JSONObject o = arr.optJSONObject(k);
                                if (o == null) continue;
                                String cc = o.optString("countryCode");
                                if (cc.length() > 0) {
                                    lines.set(idx.get(k), lines.get(idx.get(k)).split("\\|")[0] + "|" + cc);
                                    changed++;
                                }
                            }
                            cb.progress("地区识别中：已查 " + queried + " 个，新识别 " + changed + " 个");
                            Thread.sleep(1400); // 免费接口限速
                        } catch (Throwable ignored) { }
                    }
                    BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f, false)));
                    for (String l3 : lines) { w.write(l3); w.newLine(); }
                    w.close();
                    cb.done("地区识别完成：新识别 " + changed + " 个，共查询 " + queried + " 个。其余可下次再识别。");
                } catch (Throwable t) {
                    cb.done("地区识别失败：" + t.getMessage());
                }
            }
        }).start();
    }

    /** 地区筛选：ALL/CN/US/JP/SG/KR/HK/TW/EU/OTHER/?? */
    public static boolean regionMatch(String entry, String region) {
        if (region == null || region.length() == 0 || "ALL".equals(region)) return true;
        String cc = "??";
        int k = entry.indexOf('|');
        if (k > 0) cc = entry.substring(k + 1);
        if ("EU".equals(region))
            return "DE FR GB NL IT ES SE NO FI PL RU UA CH AT BE IE PT DK CZ".contains(cc);
        if ("OTHER".equals(region))
            return !"??".equals(cc) && !"CN US JP SG KR HK TW".contains(cc)
                    && !"DE FR GB NL IT ES SE NO FI PL RU UA CH AT BE IE PT DK CZ".contains(cc);
        return region.equals(cc);
    }

    /* ---------------- 测速 ---------------- */

    public static void test(final Context ctx, final int maxTest, final int threads,
                            final String region, final Cb cb) {
        stop = false;
        migrate(ctx);
        new Thread(new Runnable() {
            public void run() {
                try {
                    final List<String> good = Collections.synchronizedList(new ArrayList<String>());
                    final AtomicInteger done = new AtomicInteger();
                    final AtomicInteger total = new AtomicInteger();
                    BufferedWriter gw = new BufferedWriter(new OutputStreamWriter(
                            new FileOutputStream(goodFile(ctx), false)));
                    gw.close();
                    ExecutorService ex = Executors.newFixedThreadPool(threads);
                    BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(poolFile(ctx))));
                    int batch = Math.max(200, threads * 20);
                    ArrayList<String> buf = new ArrayList<String>();
                    String line;
                    while (!stop && (maxTest <= 0 || total.get() < maxTest)) {
                        line = r.readLine();
                        if (line == null) break;
                        String t = line.trim();
                        if (t.length() > 0 && regionMatch(t, region)) { buf.add(t); total.incrementAndGet(); }
                        if (buf.size() < batch) continue;
                        final ArrayList<String> cur = new ArrayList<String>(buf);
                        buf.clear();
                        final CountDownLatch latch = new CountDownLatch(cur.size());
                        for (final String addr : cur) {
                            ex.execute(new Runnable() {
                                public void run() {
                                    try {
                                        long cost = probe(addr);
                                        if (cost > 0) {
                                            good.add(cost + "|" + addr);
                                            cb.progress("检测中：已测 " + done.incrementAndGet() + " 条，可用 " + good.size()
                                                    + " 条，最新可用 " + addr + "（" + cost + " 毫秒）");
                                        } else done.incrementAndGet();
                                    } catch (Throwable ignored) { }
                                    finally { latch.countDown(); }
                                }
                            });
                        }
                        latch.await();
                        cb.progress("检测中：已测 " + done.get() + " / " + total.get() + "，可用 " + good.size() + " 条");
                    }
                    r.close();
                    ex.shutdownNow();
                    Collections.sort(good);
                    BufferedWriter w = new BufferedWriter(new OutputStreamWriter(
                            new FileOutputStream(goodFile(ctx), false)));
                    for (String g : good) { w.write(g); w.newLine(); }
                    w.close();
                    if (good.size() > 0) {
                        String best = good.get(0);
                        String addr = best.split("\\|")[1];
                        String[] hp = hostPortOf(addr).split(":");
                        ctx.getSharedPreferences("ab_proxy", 0).edit()
                                .putString("host", hp[0]).putInt("port", Integer.parseInt(hp[1]))
                                .putString("scheme", schemeOf(addr))
                                .putString("fail", "").putBoolean("on", true).apply();
                        cb.done((stop ? "已停止。" : "检测完成。") + "共测 " + done.get() + " 条，可用 " + good.size()
                                + " 条。最快 " + addr + "（" + best.split("\\|")[0] + " 毫秒），已自动填入并开启代理。");
                    } else {
                        cb.done((stop ? "已停止。" : "检测完成。") + "共测 " + done.get()
                                + " 条，没有可用节点。免费代理失效快，建议重新更新一批。");
                    }
                } catch (Throwable t) {
                    cb.done("检测失败：" + t.getMessage());
                }
            }
        }).start();
    }

    public interface TestCb { void result(boolean ok, long cost, String text); }
    public interface ListTestCb {
        void item(int index, String addr, boolean ok, long cost);
        void done(String text);
    }

    /** 检测当前列表，逐条回传状态，最后统一合并可用节点。 */
    public static void testList(final Context ctx, final ArrayList<String> entries, final int threads, final ListTestCb cb) {
        stop = false;
        new Thread(new Runnable() {
            public void run() {
                final AtomicInteger finished = new AtomicInteger();
                final AtomicInteger alive = new AtomicInteger();
                final List<String> good = Collections.synchronizedList(new ArrayList<String>());
                final java.util.Set<String> failed = Collections.synchronizedSet(new java.util.HashSet<String>());
                ExecutorService ex = Executors.newFixedThreadPool(threads);
                final CountDownLatch all = new CountDownLatch(entries.size());
                for (int i = 0; i < entries.size(); i++) {
                    final int index = i;
                    final String entry = entries.get(i);
                    ex.execute(new Runnable() {
                        public void run() {
                            String addr = entry.indexOf('|') > 0 ? entry.substring(0, entry.indexOf('|')) : entry;
                            long cost = stop ? -1 : probe(addr);
                            boolean ok = cost > 0;
                            if (ok) {
                                good.add(cost + "|" + entry);
                                alive.incrementAndGet();
                            } else {
                                failed.add(addr);
                            }
                            cb.item(index, addr, ok, cost);
                            finished.incrementAndGet();
                            all.countDown();
                        }
                    });
                }
                try { all.await(); } catch (Throwable ignored) { }
                ex.shutdownNow();
                synchronized (ProxyPool.class) {
                    ArrayList<String> merged = new ArrayList<String>(good);
                    for (String old : goodTop(ctx, 1000000)) {
                        String a = old.indexOf('|') > 0 ? old.split("\\|")[1] : old;
                        if (!failed.contains(a)) merged.add(old);
                    }
                    Collections.sort(merged);
                    java.util.LinkedHashSet<String> unique = new java.util.LinkedHashSet<String>();
                    java.util.HashSet<String> addrSeen = new java.util.HashSet<String>();
                    for (String g : merged) {
                        String[] p = g.split("\\|");
                        if (p.length > 1 && addrSeen.add(p[1])) unique.add(g);
                    }
                    try {
                        BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(goodFile(ctx), false)));
                        for (String g : unique) { w.write(g); w.newLine(); }
                        w.close();
                    } catch (Throwable ignored) { }
                }
                cb.done((stop ? "列表检测已停止：" : "列表检测完成：") + "已测 " + finished.get()
                        + " 条，已测可用 " + alive.get() + " 条，已测不可用 " + (finished.get() - alive.get()) + " 条");
            }
        }, "proxy-test-list").start();
    }

    /** 列表单节点优先检测：成功才由界面启用，并把结果写入可用节点文件。 */
    public static void testOne(final Context ctx, final String entry, final TestCb cb) {
        new Thread(new Runnable() {
            public void run() {
                final String addr = entry.indexOf('|') > 0 ? entry.substring(0, entry.indexOf('|')) : entry;
                long cost = probe(addr);
                if (cost > 0) {
                    rememberGood(ctx, cost + "|" + entry);
                    cb.result(true, cost, "检测通过：" + addr + "，延迟 " + cost + " 毫秒");
                } else {
                    cb.result(false, -1, "检测未通过：" + addr + "，当前节点未更换");
                }
            }
        }, "proxy-test-one").start();
    }

    private static synchronized void rememberGood(Context ctx, String item) {
        try {
            String addr = item.split("\\|")[1];
            ArrayList<String> all = goodTop(ctx, 1000000);
            ArrayList<String> kept = new ArrayList<String>();
            kept.add(item);
            for (String old : all) {
                String[] p = old.split("\\|");
                if (p.length > 1 && !addr.equals(p[1])) kept.add(old);
            }
            Collections.sort(kept);
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(goodFile(ctx), false)));
            for (String g : kept) { w.write(g); w.newLine(); }
            w.close();
        } catch (Throwable ignored) { }
    }

    /** 检测目标：先打国内可达的 baidu，再兜底 google 204；任一成功即算可用 */
    private static String[] PROBE_TARGETS = {
            "http://www.baidu.com/robots.txt",
            "http://www.gstatic.com/generate_204"
    };

    private static long probe(String addr) {
        String hpStr = hostPortOf(addr);
        String[] hp = hpStr.split(":");
        if (hp.length < 2) return -1;
        int port;
        try { port = Integer.parseInt(hp[1].trim()); } catch (Throwable t) { return -1; }
        if ("socks5".equals(schemeOf(addr))) {
            return Socks5.probe(hp[0].trim(), port, "", "", PROBE_TARGETS, 6000);
        }
        Proxy px = new Proxy(Proxy.Type.HTTP, new InetSocketAddress(hp[0].trim(), port));
        for (String target : PROBE_TARGETS) {
            try {
                long t0 = System.currentTimeMillis();
                HttpURLConnection c = (HttpURLConnection) new URL(target).openConnection(px);
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
                c.setInstanceFollowRedirects(false);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 AutoBrowserPro");
                c.setRequestProperty("Accept-Encoding", "identity");
                int code = c.getResponseCode();
                try { c.disconnect(); } catch (Throwable ignored) { }
                if (code > 0 && code < 400) return System.currentTimeMillis() - t0;
            } catch (Throwable ignored) { }
        }
        return -1;
    }

    public static ArrayList<String> poolTop(Context ctx, int limit) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            File f = poolFile(ctx);
            if (!f.exists()) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)));
            String line;
            while ((line = r.readLine()) != null && out.size() < limit) {
                String t = line.trim();
                if (t.length() > 0) out.add(t);
            }
            r.close();
        } catch (Throwable ignored) { }
        return out;
    }

    public static ArrayList<String> goodTop(Context ctx, int limit) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            File f = goodFile(ctx);
            if (!f.exists()) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)));
            String line;
            while ((line = r.readLine()) != null && out.size() < limit)
                if (line.trim().length() > 0) out.add(line.trim());
            r.close();
        } catch (Throwable ignored) { }
        return out;
    }

    public static void clear(Context ctx) {
        stop = true;
        try { poolFile(ctx).delete(); } catch (Throwable ignored) { }
        try { goodFile(ctx).delete(); } catch (Throwable ignored) { }
        try { srcLogFile(ctx).delete(); } catch (Throwable ignored) { }
    }

    /* ---------------- 一键最优 / 手工导入 / 自动切换 ---------------- */

    /** 只测前 maxTest 条，挑最快自动启用；用于面板上的「一键最优」 */
    public static void autoBest(final Context ctx, final int maxTest, final Cb cb) {
        test(ctx, maxTest, 96, "ALL", cb);
    }

    /** 用户手动粘贴的节点（每行一个，IP:端口 或 http://IP:端口，允许混杂其它文字），追加进池 */
    public static int importText(Context ctx, String text) {
        if (text == null) return 0;
        int added = 0;
        try {
            File f = poolFile(ctx);
            HashSet<String> seen = new HashSet<String>();
            if (f.exists()) {
                BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)));
                String line;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    if (t.length() > 0) seen.add(entryAddr(t));
                }
                r.close();
            }
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f, true)));
            Matcher m = Pattern.compile("(?:(socks5|socks4)://)?(\\d{1,3}(?:\\.\\d{1,3}){3})\\s*[:：]\\s*(\\d{2,5})").matcher(text);
            while (m.find()) {
                String sc = m.group(1);
                String ip = m.group(2);
                int port;
                try { port = Integer.parseInt(m.group(3)); } catch (Throwable t) { continue; }
                if (port < 1 || port > 65535) continue;
                if (!seen.add(ip + ":" + port)) continue;
                w.write((sc != null ? "socks5://" : "") + ip + ":" + port + "|??");
                w.newLine();
                added++;
            }
            w.close();
        } catch (Throwable ignored) { }
        return added;
    }

    /** 当前节点连续失败后取下一个已测可用节点（跳过自身），返回新的 "ip:port" 或 null */
    public static String failover(Context ctx) {
        try {
            android.content.SharedPreferences sp = ctx.getSharedPreferences("ab_proxy", 0);
            String cur = sp.getString("host", "") + ":" + sp.getInt("port", 8080);
            java.util.ArrayList<String> good = goodTop(ctx, 50);
            if (good.isEmpty()) return null;
            for (String g : good) {
                String[] p = g.split("\\|");
                if (p.length < 2) continue;
                String addr = p[1];
                String hpStr = hostPortOf(addr);
                if (hpStr.equals(cur)) continue;
                String[] hp = hpStr.split(":");
                if (hp.length < 2) continue;
                sp.edit().putString("host", hp[0]).putInt("port", Integer.parseInt(hp[1]))
                        .putString("scheme", schemeOf(addr))
                        .putString("fail", "").putBoolean("on", true).apply();
                return (schemeOf(addr).equals("socks5") ? "socks5://" : "") + hpStr;
            }
        } catch (Throwable ignored) { }
        return null;
    }

    /* ---------------- 国家中文名 / 自定义源 / 节点编辑 / 批量归属 ---------------- */

    private static final String[][] CC_CN = {
            {"CN","中国"},{"HK","中国香港"},{"TW","中国台湾"},{"MO","中国澳门"},
            {"US","美国"},{"JP","日本"},{"KR","韩国"},{"SG","新加坡"},{"MY","马来西亚"},
            {"TH","泰国"},{"VN","越南"},{"PH","菲律宾"},{"ID","印度尼西亚"},{"IN","印度"},
            {"PK","巴基斯坦"},{"BD","孟加拉"},{"LK","斯里兰卡"},{"NP","尼泊尔"},{"KH","柬埔寨"},
            {"LA","老挝"},{"MM","缅甸"},{"MN","蒙古"},{"KZ","哈萨克斯坦"},{"UZ","乌兹别克斯坦"},
            {"AE","阿联酋"},{"SA","沙特阿拉伯"},{"QA","卡塔尔"},{"KW","科威特"},{"BH","巴林"},
            {"OM","阿曼"},{"IL","以色列"},{"TR","土耳其"},{"IR","伊朗"},{"IQ","伊拉克"},
            {"GB","英国"},{"DE","德国"},{"FR","法国"},{"NL","荷兰"},{"BE","比利时"},
            {"LU","卢森堡"},{"CH","瑞士"},{"AT","奥地利"},{"IT","意大利"},{"ES","西班牙"},
            {"PT","葡萄牙"},{"IE","爱尔兰"},{"SE","瑞典"},{"NO","挪威"},{"FI","芬兰"},
            {"DK","丹麦"},{"IS","冰岛"},{"PL","波兰"},{"CZ","捷克"},{"SK","斯洛伐克"},
            {"HU","匈牙利"},{"RO","罗马尼亚"},{"BG","保加利亚"},{"GR","希腊"},{"HR","克罗地亚"},
            {"RS","塞尔维亚"},{"SI","斯洛文尼亚"},{"EE","爱沙尼亚"},{"LV","拉脱维亚"},{"LT","立陶宛"},
            {"UA","乌克兰"},{"BY","白俄罗斯"},{"RU","俄罗斯"},{"MD","摩尔多瓦"},{"AL","阿尔巴尼亚"},
            {"CA","加拿大"},{"MX","墨西哥"},{"BR","巴西"},{"AR","阿根廷"},{"CL","智利"},
            {"CO","哥伦比亚"},{"PE","秘鲁"},{"VE","委内瑞拉"},{"EC","厄瓜多尔"},{"UY","乌拉圭"},
            {"PY","巴拉圭"},{"BO","玻利维亚"},{"CR","哥斯达黎加"},{"PA","巴拿马"},{"GT","危地马拉"},
            {"AU","澳大利亚"},{"NZ","新西兰"},{"ZA","南非"},{"EG","埃及"},{"NG","尼日利亚"},
            {"KE","肯尼亚"},{"MA","摩洛哥"},{"DZ","阿尔及利亚"},{"TN","突尼斯"},{"GH","加纳"},
            {"ET","埃塞俄比亚"},{"TZ","坦桑尼亚"},{"UG","乌干达"},{"ZW","津巴布韦"},{"MU","毛里求斯"}
    };

    /** 两位国家码转中文名；未知返回「未知」 */
    public static String countryCn(String cc) {
        if (cc == null) return "未知";
        String c = cc.trim().toUpperCase(java.util.Locale.ROOT);
        if (c.length() == 0 || "??".equals(c)) return "未知";
        for (String[] row : CC_CN) if (row[0].equals(c)) return row[1];
        return c;
    }

    /** 地区显示：中文本国名（含原始码） */
    public static String regionLabel(String cc) {
        String cn = countryCn(cc);
        String c = cc == null ? "??" : cc.trim().toUpperCase(java.util.Locale.ROOT);
        if ("未知".equals(cn)) return cn;
        return cn + "（" + c + "）";
    }

    /* 自定义源：用户自己加/改的源，置顶优先扫描 */
    public static File userSrcFile(Context ctx) { return new File(ctx.getFilesDir(), "proxy_sources_user.txt"); }

    public static ArrayList<String> userSources(Context ctx) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            File f = userSrcFile(ctx);
            if (!f.exists()) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)));
            String line;
            while ((line = r.readLine()) != null) {
                String t = line.trim();
                if (t.length() > 0 && !out.contains(t)) out.add(t);
            }
            r.close();
        } catch (Throwable ignored) { }
        return out;
    }

    public static boolean isUserSource(Context ctx, String url) {
        return url != null && userSources(ctx).contains(url.trim());
    }

    /** 追加一个自定义源；只接受 http/https，重复不再添加 */
    public static boolean addUserSource(Context ctx, String url) {
        try {
            String t = url == null ? "" : url.trim();
            if (!t.startsWith("http://") && !t.startsWith("https://")) return false;
            if (t.contains(" ")) return false;
            if (userSources(ctx).contains(t)) return false;
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(userSrcFile(ctx), true)));
            w.write(t);
            w.newLine();
            w.close();
            return true;
        } catch (Throwable ignored) { }
        return false;
    }

    /** 改一条自定义源；原源是内置源时等价于新增 */
    public static boolean editUserSource(Context ctx, String oldUrl, String newUrl) {
        String t = newUrl == null ? "" : newUrl.trim();
        if (!t.startsWith("http://") && !t.startsWith("https://")) return false;
        if (oldUrl != null && !oldUrl.equals(t)) removeUserSource(ctx, oldUrl);
        return addUserSource(ctx, t);
    }

    public static boolean removeUserSource(Context ctx, String url) {
        try {
            ArrayList<String> all = userSources(ctx);
            if (!all.remove(url == null ? "" : url.trim())) return false;
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(userSrcFile(ctx), false)));
            for (String u : all) { w.write(u); w.newLine(); }
            w.close();
            return true;
        } catch (Throwable ignored) { }
        return false;
    }

    /** 源详情：一条记录拆成「提取条数 / 地址」 */
    public static String[] sourceParts(String row) {
        if (row == null) return new String[]{"0", ""};
        int k = row.indexOf('\t');
        if (k < 0) return new String[]{"0", row.trim()};
        return new String[]{row.substring(0, k).trim(), row.substring(k + 1).trim()};
    }

    /** 改节点：把池子里 oldAddr 换成 newEntry（含协议前缀与地区） */
    public static boolean replaceEntry(Context ctx, String oldAddr, String newEntry) {
        try {
            String oa = hostPortOf(oldAddr);
            String ne = newEntry == null ? "" : newEntry.trim();
            if (ne.length() == 0) return false;
            String scheme = schemeOf(ne);
            String hp = hostPortOf(ne);
            if (hp.indexOf(':') <= 0) return false;
            String[] hpParts = hp.split(":");
            try { Integer.parseInt(hpParts[1].trim()); } catch (Throwable t) { return false; }
            String cc = "??";
            int bar = ne.lastIndexOf('|');
            if (bar >= 0 && bar + 1 < ne.length()) {
                String t = ne.substring(bar + 1).trim();
                if (t.length() > 0) cc = t;
            }
            String line = ("socks5".equals(scheme) ? "socks5://" : "") + hp + "|" + cc;
            rewrite(poolFile(ctx), oa, line, true);
            rewrite(goodFile(ctx), oa, null, false);
            return true;
        } catch (Throwable ignored) { }
        return false;
    }

    /** 删节点：池子与可用列表一起删 */
    public static boolean deleteEntry(Context ctx, String addr) {
        try {
            String oa = hostPortOf(addr);
            rewrite(poolFile(ctx), oa, null, false);
            rewrite(goodFile(ctx), oa, null, false);
            return true;
        } catch (Throwable ignored) { }
        return false;
    }

    /** 重写文件：命中 old 的行替换为 repl（null 表示删除）；replaceMode 为 true 时替换，否则删除 */
    private static void rewrite(File f, String oldHostPort, String repl, boolean replaceMode) {
        try {
            if (!f.exists()) return;
            ArrayList<String> keep = new ArrayList<String>();
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)));
            String line;
            boolean hit = false;
            while ((line = r.readLine()) != null) {
                String t = line.trim();
                if (t.length() == 0) continue;
                String[] seg = t.split("\\|");
                int addrIdx = 0;
                if (seg.length > 1) {
                    try { Long.parseLong(seg[0].trim()); addrIdx = 1; } catch (Throwable ignored) { }
                }
                String addr = seg.length > addrIdx ? seg[addrIdx] : t;
                if (hostPortOf(addr).equals(oldHostPort)) {
                    hit = true;
                    if (replaceMode && repl != null) { keep.add(repl); continue; }
                    continue;
                }
                keep.add(t);
            }
            r.close();
            if (!hit && replaceMode && repl != null) keep.add(repl);
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f, false)));
            for (String k2 : keep) { w.write(k2); w.newLine(); }
            w.close();
        } catch (Throwable ignored) { }
    }

    /** 批量查归属：阻塞调用，返回与入参等长的国家码数组（失败项为 ??） */
    public static String[] geoBatch(String[] ips) {
        String[] out = new String[ips.length];
        for (int i = 0; i < out.length; i++) out[i] = "??";
        for (int base = 0; base < ips.length; base += 100) {
            int end = Math.min(base + 100, ips.length);
            StringBuilder body = new StringBuilder("[");
            for (int i = base; i < end; i++) {
                if (i > base) body.append(",");
                body.append("\"").append(ips[i]).append("\"");
            }
            body.append("]");
            try {
                HttpURLConnection c = (HttpURLConnection)
                        new URL("http://ip-api.com/batch?fields=query,countryCode").openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(12000);
                c.setReadTimeout(15000);
                c.setRequestProperty("Content-Type", "application/json");
                java.io.OutputStream os = c.getOutputStream();
                os.write(body.toString().getBytes("UTF-8"));
                os.close();
                BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
                StringBuilder resp = new StringBuilder();
                String l;
                while ((l = br.readLine()) != null) resp.append(l);
                br.close();
                JSONArray arr = new JSONArray(resp.toString());
                for (int k = 0; k < arr.length() && base + k < out.length; k++) {
                    JSONObject o = arr.optJSONObject(k);
                    if (o == null) continue;
                    String cc = o.optString("countryCode", "");
                    if (cc.length() > 0) out[base + k] = cc;
                }
            } catch (Throwable ignored) { }
            try { Thread.sleep(1400); } catch (Throwable ignored) { }
        }
        return out;
    }

    /** 把归属写回池子与可用列表（按 IP 匹配），返回写入条数 */
    public static int applyGeo(Context ctx, String[] ips, String[] ccs) {
        int n = 0;
        try {
            n += applyGeoFile(poolFile(ctx), ips, ccs);
            n += applyGeoFile(goodFile(ctx), ips, ccs);
        } catch (Throwable ignored) { }
        return n;
    }

    private static int applyGeoFile(File f, String[] ips, String[] ccs) {
        int changed = 0;
        try {
            if (!f.exists()) return 0;
            ArrayList<String> lines = new ArrayList<String>();
            java.util.HashMap<String, String> map = new java.util.HashMap<String, String>();
            for (int i = 0; i < ips.length; i++) if (ips[i] != null && ccs[i] != null) map.put(ips[i], ccs[i]);
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)));
            String line;
            while ((line = r.readLine()) != null) {
                String t = line.trim();
                if (t.length() == 0) continue;
                String[] p = t.split("\\|");
                int addrIdx = 0;
                if (p.length > 1) {
                    try { Long.parseLong(p[0].trim()); addrIdx = 1; } catch (Throwable ignored) { }
                }
                if (p.length <= addrIdx) { lines.add(t); continue; }
                String addr = p[addrIdx];
                String ip = hostPortOf(addr).split(":")[0];
                if (map.containsKey(ip)) {
                    String cc = map.get(ip);
                    ArrayList<String> f2 = new ArrayList<String>();
                    for (int i2 = 0; i2 < p.length; i2++) f2.add(p[i2]);
                    if (f2.size() > addrIdx + 1) f2.set(addrIdx + 1, cc); else f2.add(cc);
                    StringBuilder b = new StringBuilder();
                    for (int i2 = 0; i2 < f2.size(); i2++) { if (i2 > 0) b.append('|'); b.append(f2.get(i2)); }
                    t = b.toString();
                    changed++;
                }
                lines.add(t);
            }
            r.close();
            if (changed > 0) {
                BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f, false)));
                for (String l2 : lines) { w.write(l2); w.newLine(); }
                w.close();
            }
        } catch (Throwable ignored) { }
        return changed;
    }


    /** 把底层异常（证书转储、英文报错）翻译成一句人话 */
    public static String friendlyError(String raw) {
        if (raw == null) return "未知错误";
        String s = raw.replaceAll("[\\r\\n\\t]+", " ").trim();
        String l = s.toLowerCase(java.util.Locale.ROOT);
        if (l.contains("data: version") || l.contains("x509") || l.contains("certificate")
                || l.contains("certpath") || l.contains("sslhandshake") || l.contains("sslpeerunverified")
                || (l.contains("hostname") && l.contains("verify")))
            return "节点证书异常（可能被劫持，或根本不是代理）";
        if (l.contains("timeout") || l.contains("timed out")) return "节点响应超时（太慢或已失效）";
        if (l.contains("refused")) return "节点拒绝连接（端口没开或已关停）";
        if (l.contains("unknownhost") || l.contains("unable to resolve") || l.contains("nodename nor servname"))
            return "节点地址解析失败";
        if (l.contains("unreachable") || l.contains("econnrefused") || l.contains("no route"))
            return "网络不通，先检查手机网络";
        if (l.contains("407")) return "节点需要用户名密码";
        if (l.contains("403") || l.contains("401")) return "节点要求认证或被封";
        if (l.contains("connection reset") || l.contains("broken pipe") || l.contains("unexpected end"))
            return "节点中途断开";
        if (l.contains("proxy") && l.contains("tunnel")) return "节点不支持这种请求（隧道被拒）";
        if (s.length() > 100) s = s.substring(0, 100) + "…";
        return s;
    }

    /** 是否属于「检测不可用」的状态 */
    public static boolean isDeadCost(long cost) { return cost <= 0; }

}
