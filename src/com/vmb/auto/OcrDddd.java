package com.vmb.auto;

import android.content.Context;
import android.graphics.Bitmap;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.FloatBuffer;
import java.util.Collections;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/**
 * 内置离线验证码识别（ddddocr 的 ONNX 模型装在包里，不联网、不依赖任何 key）。
 * 输入：验证码 Bitmap；输出：识别出的字符串（认不出就返回空，绝不编答案）。
 */
public class OcrDddd {

    private static OcrDddd inst;

    private OrtEnvironment env;
    private OrtSession session;
    private String[] charset;
    private boolean ready;
    private String lastErr = "";
    private byte[] modelBytes;      /* 模型原始字节（13M）留着复用，避免每次重新读 assets */
    private long lastUse = 0;

    /** 只取已经创建过的实例，不触发模型加载：内存回收路径专用，避免“为了省内存反而加载模型” */
    public static synchronized OcrDddd peek() {
        return inst;
    }

    public static synchronized OcrDddd get(Context c) {
        if (inst == null) inst = new OcrDddd();
        if (!inst.ready) {
            if (inst.modelBytes != null) inst.openSession();        /* 手里还有模型字节，直接重开会话 */
            else inst.load(c.getApplicationContext());
        }
        return inst;
    }

    private boolean loaded;

    public String getLastError() {
        return lastErr;
    }

    private void load(Context ctx) {
        loaded = true;
        try {
            charset = readCharset(ctx);
            if (charset == null || charset.length < 100) throw new RuntimeException("字符表没读到");
            modelBytes = readAll(ctx.getAssets().open("ocr/ddddocr.onnx"));
            if (modelBytes == null || modelBytes.length < 1000000) throw new RuntimeException("模型没读到");
            openSession();
            ready = session != null;
        } catch (Throwable e) {
            ready = false;
            lastErr = String.valueOf(e);
            android.util.Log.e("abocr", "load fail: " + e, e);
        }
    }

    /** 建 onnx 会话（只从内存字节建，不再读磁盘）；会话是本类里唯一的大块原生内存 */
    private void openSession() {
        try {
            if (modelBytes == null) return;
            env = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opt = new OrtSession.SessionOptions();
            opt.setIntraOpNumThreads(2);
            session = env.createSession(modelBytes, opt);
            ready = true;
        } catch (Throwable e) {
            ready = false;
            lastErr = String.valueOf(e);
            android.util.Log.e("abocr", "openSession fail: " + e, e);
        }
    }

    /** 空闲超过 idleMs 就关掉会话：验证码识别只在少数站点偶尔用，不该常驻几十兆原生内存 */
    public synchronized void releaseIdle(long idleMs) {
        if (session == null) return;
        if (lastUse == 0 || System.currentTimeMillis() - lastUse < idleMs) return;
        try { session.close(); } catch (Throwable ignored) { }
        session = null;
        ready = false;
        android.util.Log.i("abocr", "会话空闲释放，内存已归还");
    }

    /** 强制释放会话（内存吃紧 / 退出时调用） */
    public synchronized void releaseNow() {
        if (session == null) return;
        try { session.close(); } catch (Throwable ignored) { }
        session = null;
        ready = false;
    }

    private String[] readCharset(Context ctx) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(
                ctx.getAssets().open("ocr/charset_old.txt"), "UTF-8"));
        String[] out = new String[8210];
        int i = 0;
        String line;
        while ((line = br.readLine()) != null && i < out.length) {
            if (line.equals("<blank>")) line = "";
            else if (line.equals("<space>")) line = " ";
            out[i++] = line;
        }
        br.close();
        if (i != out.length) return null;
        return out;
    }

    private byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int r;
        while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
        in.close();
        return bo.toByteArray();
    }

    public boolean isReady() {
        return ready;
    }

    /** 最近一次识别的可信度（非空白字符位置上最高概率的平均值，0~1） */
    public float lastConfidence = 0f;

    /** 识别一张验证码图；失败返回空串 */
    public String recognize(Bitmap src) {
        return recognize(src, true);
    }

    /** alnumOnly=true 时只保留 ASCII 字母数字（验证码站点基本都是这类字符） */
    public String recognize(Bitmap src, boolean alnumOnly) {
        if (src == null) return "";
        if (!ready) {
            /* 会话被空闲释放过：这里重建，用户无感 */
            if (modelBytes != null) openSession();
            if (!ready) return "";
        }
        lastUse = System.currentTimeMillis();
        OnnxTensor t = null;
        OrtSession.Result rs = null;
        Bitmap g = null;   /* 缩放图每次识别新建，用完必须回收，否则长脚本里验证码一多内存持续涨 */
        try {
            int H = 64;
            int W = Math.max(8, (int) Math.round(src.getWidth() * (64.0 / src.getHeight())));
            g = Bitmap.createScaledBitmap(src, W, H, true);
            if (g != null) {
                int[] probe = new int[Math.min(g.getWidth() * g.getHeight(), 4000)];
                double pm = 0; int pmin = 255, pmax = 0;
                for (int i = 0; i < probe.length; i++) {
                    int q = g.getPixel(i % g.getWidth(), i / g.getWidth());
                    int gv = (((q >> 16) & 255) * 299 + ((q >> 8) & 255) * 587 + (q & 255) * 114) / 1000;
                    pm += gv; if (gv < pmin) pmin = gv; if (gv > pmax) pmax = gv;
                }
                android.util.Log.i("abocr", "src cfg=" + src.getConfig() + " hasAlpha=" + src.hasAlpha() + " " + src.getWidth() + "x" + src.getHeight()
                        + " | scaled mean=" + (int) (pm / probe.length) + " min=" + pmin + " max=" + pmax
                        + " | firstPx=" + Integer.toHexString(probe[0]));
            }
            int[] px = new int[W * H];
            g.getPixels(px, 0, W, 0, 0, W, H);
            float[] f = new float[W * H];
            for (int i = 0; i < px.length; i++) {
                int p = px[i];
                int gray = (((p >> 16) & 255) * 299 + ((p >> 8) & 255) * 587 + (p & 255) * 114) / 1000;
                f[i] = gray / 255.0f;
            }
            t = OnnxTensor.createTensor(env, FloatBuffer.wrap(f), new long[]{1, 1, H, W});
            rs = session.run(Collections.singletonMap("input1", t));
            OnnxTensor out = (OnnxTensor) rs.get(0);
            long[] shape = out.getInfo().getShape();   // [seq, 1, classes] 或 [1, seq, classes]
            FloatBuffer fb = out.getFloatBuffer();
            int seq, cls;
            boolean seqFirst;
            if (shape.length == 3 && shape[1] == 1) {
                seq = (int) shape[0]; cls = (int) shape[2]; seqFirst = true;
            } else if (shape.length == 3) {
                seq = (int) shape[1]; cls = (int) shape[2]; seqFirst = false;
            } else {
                return "";
            }
            android.util.Log.i("abocr", "shape=" + shape.length + " [" + shape[0] + "," + shape[1] + "," + shape[2] + "] W=" + W + " srcW=" + src.getWidth());
            StringBuilder sb = new StringBuilder();
            StringBuilder raw = new StringBuilder();
            String dbgTop = "";
            int prev = -1;
            double sumConf = 0;
            int cntConf = 0;
            for (int s = 0; s < seq; s++) {
                int base = seqFirst ? s * cls : s * cls;
                float best = -Float.MAX_VALUE;
                int bi = 0;
                for (int c = 0; c < cls; c++) {
                    float v = fb.get(base + c);
                    if (v > best) { best = v; bi = c; }
                }
                if (bi == 0) { prev = 0; continue; }   // blank
                sumConf += best;
                cntConf++;
                if (cntConf <= 8 && cls > 1) {
                    float b2 = -Float.MAX_VALUE; int i2 = 0;
                    for (int c = 0; c < cls; c++) { if (c != bi) { float v = fb.get(base + c); if (v > b2) { b2 = v; i2 = c; } } }
                    dbgTop += " " + (s) + ":" + bi + "/" + String.format("%.2f", best) + "(" + String.format("%.2f", b2) + ")";
                }
                if (cntConf <= 8) raw.append(bi < charset.length ? charset[bi] : "?");
                if (bi != prev) {
                    if (bi < charset.length) {
                        String ch = charset[bi];
                        if (alnumOnly) {
                            StringBuilder ok = new StringBuilder();
                            for (int k2 = 0; k2 < ch.length(); k2++) {
                                char cc = ch.charAt(k2);
                                if ((cc >= '0' && cc <= '9') || (cc >= 'a' && cc <= 'z') || (cc >= 'A' && cc <= 'Z'))
                                    ok.append(cc);
                            }
                            ch = ok.toString();
                        }
                        sb.append(ch);
                    }
                    prev = bi;
                }
            }
            lastConfidence = cntConf == 0 ? 0f : (float) (sumConf / cntConf);
            android.util.Log.i("abocr", "chars=" + cntConf + " out=" + sb.toString() + " raw=" + raw + " top=" + dbgTop);
            return sb.toString();
        } catch (Throwable e) {
            lastErr = String.valueOf(e);
            android.util.Log.e("abocr", "recognize fail: " + e, e);
            return "";
        } finally {
            try { if (rs != null) rs.close(); } catch (Throwable ignored) { }
            try { if (t != null) t.close(); } catch (Throwable ignored) { }
            try { if (g != null && g != src && !g.isRecycled()) g.recycle(); } catch (Throwable ignored) { }
        }
    }
}
