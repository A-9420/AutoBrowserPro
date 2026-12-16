package com.vmb.auto;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * 轻量 SOCKS5 客户端：自己做握手与 CONNECT 隧道，HTTP 直接走隧道，HTTPS 在隧道上再包一层 TLS。
 * 只做无认证与用户名/密码认证（RFC1929），够用公开节点与自建节点。
 */
public class Socks5 {

    /** 一条已建立的隧道 */
    public static class Tunnel {
        public Socket socket;
        public boolean tls;
        public InputStream in;
        public OutputStream out;
    }

    public static class Resp {
        public int code;
        public String reason = "";
        public String mime = "application/octet-stream";
        public byte[] body = new byte[0];
        public String error;
    }

    /** 建立到 dstHost:dstPort 的隧道；失败抛出 IOException */
    public static Tunnel open(String proxyHost, int proxyPort, String user, String pass,
                              String dstHost, int dstPort, int timeoutMs) throws IOException {
        Socket raw = new Socket();
        raw.connect(new InetSocketAddress(proxyHost, proxyPort), timeoutMs);
        raw.setSoTimeout(timeoutMs);
        InputStream in = raw.getInputStream();
        OutputStream out = raw.getOutputStream();

        // 1) 问候：无认证 + 用户名密码
        boolean needAuth = user != null && user.length() > 0;
        out.write(needAuth ? new byte[]{5, 2, 0, 2} : new byte[]{5, 1, 0});
        out.flush();
        byte[] hello = readN(in, 2);
        if (hello[0] != 5) throw new IOException("不是 SOCKS5 代理");
        if (hello[1] == (byte) 0xFF) throw new IOException("代理不接受我们的认证方式");
        if (hello[1] == 2) {
            byte[] u = user.getBytes("UTF-8");
            byte[] p = (pass == null ? "" : pass).getBytes("UTF-8");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            bo.write(1);
            bo.write(u.length);
            bo.write(u);
            bo.write(p.length);
            bo.write(p);
            out.write(bo.toByteArray());
            out.flush();
            byte[] ar = readN(in, 2);
            if (ar[1] != 0) throw new IOException("代理认证失败");
        }

        // 2) CONNECT 目标
        byte[] hostBytes = dstHost.getBytes("UTF-8");
        ByteArrayOutputStream req = new ByteArrayOutputStream();
        req.write(5);
        req.write(1);
        req.write(0);
        req.write(3);            // 域名类型，避免 IPv6 与 DNS 解析差异
        req.write(hostBytes.length);
        req.write(hostBytes);
        req.write(dstPort >> 8);
        req.write(dstPort & 0xFF);
        out.write(req.toByteArray());
        out.flush();

        byte[] head = readN(in, 4);
        if (head[0] != 5) throw new IOException("代理应答格式异常");
        if (head[1] != 0) throw new IOException("代理拒绝连接，代码 " + head[1]);
        int atyp = head[3];
        if (atyp == 1) readN(in, 4 + 2);
        else if (atyp == 3) {
            int len = readN(in, 1)[0] & 0xFF;
            readN(in, len + 2);
        } else if (atyp == 4) readN(in, 16 + 2);

        Tunnel t = new Tunnel();
        t.socket = raw;
        t.in = in;
        t.out = out;
        return t;
    }

    /** 通过 SOCKS5 发一个 HTTP GET/HEAD，整体读进内存（页面体量可控，避免分块编码问题） */
    public static Resp fetch(String method, String url, Map<String, String> headers,
                             String proxyHost, int proxyPort, String user, String pass,
                             int timeoutMs, int maxBytes) {
        Resp r = new Resp();
        Tunnel t = null;
        try {
            java.net.URL u = new java.net.URL(url);
            String scheme = u.getProtocol().toLowerCase(Locale.ROOT);
            boolean https = "https".equals(scheme);
            int port = u.getPort() > 0 ? u.getPort() : (https ? 443 : 80);
            String host = u.getHost();
            String path = u.getPath() == null || u.getPath().length() == 0 ? "/" : u.getPath();
            if (u.getQuery() != null) path = path + "?" + u.getQuery();

            t = open(proxyHost, proxyPort, user, pass, host, port, timeoutMs);
            Socket s = t.socket;
            if (https) {
                SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                        .createSocket(s, host, port, true);
                ssl.startHandshake();
                s = ssl;
            }
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();

            StringBuilder req = new StringBuilder();
            req.append(method).append(' ').append(path).append(" HTTP/1.1\r\n");
            req.append("Host: ").append(host).append("\r\n");
            req.append("Connection: close\r\n");
            req.append("Accept-Encoding: identity\r\n");
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    String k = e.getKey();
                    if (k == null || e.getValue() == null) continue;
                    String lk = k.toLowerCase(Locale.ROOT);
                    if (lk.equals("host") || lk.equals("connection") || lk.equals("accept-encoding")
                            || lk.equals("content-length") || lk.equals("proxy-authorization")) continue;
                    req.append(k).append(": ").append(e.getValue()).append("\r\n");
                }
            }
            req.append("\r\n");
            out.write(req.toString().getBytes("UTF-8"));
            out.flush();

            // 状态行 + 头
            String status = readLine(in);
            if (status == null || !status.startsWith("HTTP/")) throw new IOException("响应无效");
            String[] sp = status.split(" ", 3);
            try { r.code = Integer.parseInt(sp[1]); } catch (Throwable e) { r.code = 0; }
            r.reason = sp.length > 2 ? sp[2] : "OK";
            String mimeHeader = null;
            String line;
            while ((line = readLine(in)) != null && line.length() > 0) {
                int c = line.indexOf(':');
                if (c <= 0) continue;
                String k = line.substring(0, c).trim();
                String v = line.substring(c + 1).trim();
                if (k.equalsIgnoreCase("content-type")) mimeHeader = v;
            }
            if (mimeHeader != null) {
                int ci = mimeHeader.toLowerCase(Locale.ROOT).indexOf("charset=");
                r.mime = ci > 0 ? mimeHeader.substring(0, ci).replace(";", "").trim() : mimeHeader;
            }
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                body.write(buf, 0, n);
                if (body.size() > maxBytes) break;
            }
            r.body = body.toByteArray();
            return r;
        } catch (Throwable e) {
            r.error = e.getClass().getSimpleName() + ": " + e.getMessage();
            return r;
        } finally {
            try { if (t != null) t.socket.close(); } catch (Throwable ignored) { }
        }
    }

    /** 探测：走隧道取一个小文件，能拿到 200/2xx 就算可用 */
    public static long probe(String proxyHost, int proxyPort, String user, String pass,
                             String[] targets, int timeoutMs) {
        for (String target : targets) {
            Map<String, String> hs = new HashMap<String, String>();
            hs.put("User-Agent", "Mozilla/5.0 AutoBrowserPro");
            long t0 = System.currentTimeMillis();
            Resp r = fetch("GET", target, hs, proxyHost, proxyPort, user, pass, timeoutMs, 64 * 1024);
            if (r.error == null && r.code > 0 && r.code < 400) return System.currentTimeMillis() - t0;
        }
        return -1;
    }

    /** 生成可直接交给 WebView 的响应 */
    public static android.webkit.WebResourceResponse toWebResponse(Resp r) {
        if (r == null || r.error != null || r.code <= 0) return null;
        String enc = "UTF-8";
        Map<String, String> rh = new HashMap<String, String>();
        return new android.webkit.WebResourceResponse(r.mime, enc, r.code, r.reason,
                rh, new ByteArrayInputStream(r.body));
    }

    private static byte[] readN(InputStream in, int n) throws IOException {
        byte[] b = new byte[n];
        int off = 0;
        while (off < n) {
            int got = in.read(b, off, n - off);
            if (got <= 0) throw new IOException("连接被关闭");
            off += got;
        }
        return b;
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') bo.write(c);
            if (bo.size() > 4096) break;
        }
        if (c < 0 && bo.size() == 0) return null;
        return new String(bo.toByteArray(), "UTF-8");
    }
}
