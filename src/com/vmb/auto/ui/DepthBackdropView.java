package com.vmb.auto.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

/**
 * 4.18 拟 3D 静态景深背景。
 * 不跑动画循环，只在尺寸/主题/滚动变化时重绘；装饰层透明度低，正文始终可读。
 */
public class DepthBackdropView extends View {
    private ThemePack pack = ThemePack.generic();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap base;
    private float scrollPx;
    private int w, h;

    public DepthBackdropView(Context c) {
        super(c);
        setLayerType(Build.VERSION.SDK_INT >= 21 ? View.LAYER_TYPE_SOFTWARE : View.LAYER_TYPE_NONE, null);
    }

    public void setPack(ThemePack p) {
        if (p == null) p = ThemePack.generic();
        pack = p;
        base = null;
        invalidate();
    }

    public void setScrollPx(float px) {
        if (Math.abs(scrollPx - px) < 0.5f) return;
        scrollPx = px;
        invalidate();
    }

    @Override protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        super.onSizeChanged(nw, nh, ow, oh);
        w = nw; h = nh; base = null;
    }

    private void buildBase() {
        if (w <= 0 || h <= 0) return;
        base = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(base);
        LinearGradient lg = new LinearGradient(0, 0, w * 0.35f, h,
                new int[]{pack.bgTop, pack.bgMid, pack.bgBottom}, new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP);
        paint.setShader(lg);
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        drawGlow(c, w * 0.82f, h * 0.10f, Math.max(w, h) * 0.45f, pack.glow1);
        drawGlow(c, w * 0.12f, h * 0.92f, Math.max(w, h) * 0.40f, pack.glow2);

        drawStars(c);
        drawMotif(c, 0.18f, 0);
        drawFog(c, h * 0.56f, 0.10f);
        drawMotif(c, 0.34f, 1);
    }

    private void drawGlow(Canvas c, float cx, float cy, float r, int color) {
        RadialGradient rg = new RadialGradient(cx, cy, Math.max(1f, r),
                new int[]{color, UiTheme.alpha(color, 0x00)}, new float[]{0f, 1f},
                Shader.TileMode.CLAMP);
        paint.setShader(rg);
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
    }

    private void drawStars(Canvas c) {
        java.util.Random rnd = new java.util.Random(pack.id.hashCode() + 20260418L);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 42; i++) {
            float x = rnd.nextFloat() * w;
            float y = rnd.nextFloat() * h * 0.55f;
            float r = 0.6f + rnd.nextFloat() * 1.4f;
            int a = 16 + rnd.nextInt(34);
            paint.setColor(UiTheme.alpha(pack.accent2, a));
            c.drawCircle(x, y, r, paint);
        }
    }

    private void drawFog(Canvas c, float cy, float alpha) {
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 3; i++) {
            paint.setColor(UiTheme.alpha(0xFFFFFFFF, (int) (alpha * 255)));
            RectF r = new RectF(-w * 0.2f, cy + i * h * 0.035f, w * 1.2f, cy + i * h * 0.035f + h * 0.05f);
            c.drawOval(r, paint);
        }
    }

    private void drawMotif(Canvas c, float baseY, int layer) {
        float shift = scrollPx * (layer == 0 ? 0.06f : 0.12f);
        float y = h * baseY - shift;
        int color = layer == 0
                ? UiTheme.alpha(pack.accent, 0x2E)
                : UiTheme.alpha(pack.accent2, 0x24);
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        String fam = pack.family == null ? "generic" : pack.family;
        if ("mountain".equals(fam)) drawMountain(c, y, layer);
        else if ("water".equals(fam)) drawWater(c, y, layer);
        else if ("palace".equals(fam)) drawPalace(c, y, layer);
        else if ("skyline".equals(fam)) drawSkyline(c, y, layer);
        else if ("arcade".equals(fam)) drawArcade(c, y, layer);
        else if ("snow".equals(fam)) drawSnow(c, y, layer);
        else if ("palm".equals(fam)) drawPalm(c, y, layer);
        else if ("dune".equals(fam)) drawDune(c, y, layer);
        else drawGeneric(c, y, layer);
    }

    private void drawMountain(Canvas c, float y, int layer) {
        Path p = new Path();
        p.moveTo(-w * 0.1f, y + h * 0.26f);
        p.lineTo(-w * 0.1f, y + h * 0.10f);
        p.cubicTo(w * 0.06f, y - h * 0.06f, w * 0.15f, y + h * 0.02f, w * 0.25f, y + h * 0.09f);
        p.cubicTo(w * 0.36f, y - h * 0.05f, w * 0.44f, y - h * 0.02f, w * 0.55f, y + h * 0.12f);
        p.cubicTo(w * 0.66f, y + h * 0.01f, w * 0.76f, y - h * 0.04f, w * 0.88f, y + h * 0.08f);
        p.lineTo(w * 1.1f, y + h * 0.26f);
        p.close();
        c.drawPath(p, paint);
        if (layer == 1) {
            paint.setColor(UiTheme.alpha(pack.accent, 0x3A));
            for (int i = 0; i < 7; i++) {
                float bx = w * (0.08f + i * 0.11f);
                float bh = h * (0.035f + (i % 3) * 0.018f);
                c.drawRect(bx, y + h * 0.22f - bh, bx + w * 0.035f, y + h * 0.22f, paint);
            }
        }
    }

    private void drawWater(Canvas c, float y, int layer) {
        Path p = new Path();
        p.moveTo(0, y + h * 0.26f);
        for (int i = 0; i <= 8; i++) {
            float x = w * i / 8f;
            p.lineTo(x, y + h * 0.20f + (i % 2 == 0 ? 0 : -h * 0.012f));
        }
        p.lineTo(w, y + h * 0.28f); p.close(); c.drawPath(p, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(UiTheme.dp(getContext(), 3));
        paint.setColor(UiTheme.alpha(pack.accent2, 0x48));
        RectF bridge = new RectF(w * 0.28f, y + h * 0.08f, w * 0.72f, y + h * 0.28f);
        c.drawArc(bridge, 180, 180, false, paint);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 5; i++) {
            float bx = w * (0.10f + i * 0.18f);
            Path roof = new Path();
            roof.moveTo(bx, y + h * 0.22f);
            roof.lineTo(bx + w * 0.055f, y + h * 0.15f);
            roof.lineTo(bx + w * 0.11f, y + h * 0.22f);
            roof.close();
            c.drawPath(roof, paint);
        }
    }

    private void drawPalace(Canvas c, float y, int layer) {
        float yy = y + h * 0.24f;
        c.drawRect(w * 0.12f, yy, w * 0.88f, yy + h * 0.04f, paint);
        for (int i = 0; i < 4; i++) {
            float bx = w * (0.18f + i * 0.16f);
            Path roof = new Path();
            roof.moveTo(bx, yy);
            roof.lineTo(bx + w * 0.07f, yy - h * 0.075f);
            roof.lineTo(bx + w * 0.14f, yy);
            roof.close();
            c.drawPath(roof, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(UiTheme.dp(getContext(), 2));
        paint.setColor(UiTheme.alpha(pack.accent2, 0x56));
        Path eave = new Path();
        eave.moveTo(w * 0.16f, y + h * 0.13f);
        eave.quadTo(w * 0.24f, y + h * 0.10f, w * 0.34f, y + h * 0.13f);
        eave.quadTo(w * 0.44f, y + h * 0.10f, w * 0.54f, y + h * 0.13f);
        eave.quadTo(w * 0.64f, y + h * 0.10f, w * 0.74f, y + h * 0.13f);
        c.drawPath(eave, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawSkyline(Canvas c, float y, int layer) {
        java.util.Random rnd = new java.util.Random(20260418L + layer);
        float base = y + h * 0.28f;
        for (int i = 0; i < 14; i++) {
            float bw = w * (0.035f + rnd.nextFloat() * 0.045f);
            float bh = h * (0.04f + rnd.nextFloat() * 0.13f);
            float bx = w * (i / 14f) + w * 0.01f;
            c.drawRect(bx, base - bh, bx + bw, base, paint);
        }
        if (layer == 1) {
            paint.setColor(UiTheme.alpha(pack.accent2, 0x56));
            for (int i = 0; i < 24; i++) {
                float x = w * (0.04f + rnd.nextFloat() * 0.9f);
                float yy = base - h * (0.02f + rnd.nextFloat() * 0.12f);
                c.drawRect(x, yy, x + w * 0.005f, yy + h * 0.006f, paint);
            }
        }
    }

    private void drawArcade(Canvas c, float y, int layer) {
        float base = y + h * 0.27f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(UiTheme.dp(getContext(), 3));
        paint.setColor(UiTheme.alpha(pack.accent, 0x52));
        for (int i = 0; i < 6; i++) {
            RectF r = new RectF(w * (0.04f + i * 0.16f), base - h * 0.10f,
                    w * (0.14f + i * 0.16f), base);
            c.drawArc(r, 180, 180, false, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        c.drawRect(0, base, w, base + h * 0.03f, paint);
    }

    private void drawSnow(Canvas c, float y, int layer) {
        Path p = new Path();
        p.moveTo(-w * 0.05f, y + h * 0.28f);
        p.lineTo(w * 0.16f, y + h * 0.02f);
        p.lineTo(w * 0.30f, y + h * 0.17f);
        p.lineTo(w * 0.48f, y - h * 0.05f);
        p.lineTo(w * 0.66f, y + h * 0.16f);
        p.lineTo(w * 0.82f, y + h * 0.03f);
        p.lineTo(w * 1.05f, y + h * 0.28f);
        p.close();
        c.drawPath(p, paint);
        paint.setColor(UiTheme.alpha(0xFFFFFFFF, layer == 0 ? 0x36 : 0x22));
        Path cap = new Path();
        cap.moveTo(w * 0.16f, y + h * 0.02f); cap.lineTo(w * 0.24f, y + h * 0.10f);
        cap.lineTo(w * 0.10f, y + h * 0.10f); cap.close(); c.drawPath(cap, paint);
        cap.reset();
        cap.moveTo(w * 0.48f, y - h * 0.05f); cap.lineTo(w * 0.57f, y + h * 0.07f);
        cap.lineTo(w * 0.38f, y + h * 0.07f); cap.close(); c.drawPath(cap, paint);
    }

    private void drawPalm(Canvas c, float y, int layer) {
        float base = y + h * 0.28f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(UiTheme.dp(getContext(), 4));
        paint.setColor(UiTheme.alpha(pack.accent, 0x46));
        for (int i = 0; i < 4; i++) {
            float x = w * (0.16f + i * 0.2f);
            Path trunk = new Path();
            trunk.moveTo(x, base);
            trunk.quadTo(x + w * 0.02f, base - h * 0.10f, x + w * 0.015f, base - h * 0.18f);
            c.drawPath(trunk, paint);
            for (int k = 0; k < 4; k++) {
                Path leaf = new Path();
                leaf.moveTo(x + w * 0.015f, base - h * 0.18f);
                leaf.quadTo(x + w * (0.05f + k * 0.01f), base - h * 0.21f,
                        x + w * (0.08f + k * 0.01f), base - h * 0.17f + k * h * 0.01f);
                c.drawPath(leaf, paint);
            }
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawDune(Canvas c, float y, int layer) {
        Path p = new Path();
        p.moveTo(0, y + h * 0.30f);
        p.cubicTo(w * 0.20f, y + h * 0.18f, w * 0.40f, y + h * 0.28f, w * 0.60f, y + h * 0.20f);
        p.cubicTo(w * 0.78f, y + h * 0.13f, w * 0.92f, y + h * 0.26f, w, y + h * 0.22f);
        p.lineTo(w, y + h * 0.32f); p.lineTo(0, y + h * 0.32f); p.close();
        c.drawPath(p, paint);
        paint.setColor(UiTheme.alpha(pack.accent2, 0x42));
        Path gate = new Path();
        gate.moveTo(w * 0.44f, y + h * 0.22f); gate.lineTo(w * 0.44f, y + h * 0.12f);
        gate.lineTo(w * 0.56f, y + h * 0.12f); gate.lineTo(w * 0.56f, y + h * 0.22f);
        gate.close(); c.drawPath(gate, paint);
    }

    private void drawGeneric(Canvas c, float y, int layer) {
        drawMountain(c, y, layer);
        paint.setColor(UiTheme.alpha(0xFFFFFFFF, layer == 0 ? 0x18 : 0x10));
        for (int i = 0; i < 2; i++) {
            RectF r = new RectF(w * (0.12f + i * 0.4f), y + h * (0.02f + i * 0.03f),
                    w * (0.42f + i * 0.4f), y + h * (0.06f + i * 0.03f));
            c.drawOval(r, paint);
        }
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (base == null) buildBase();
        if (base != null) c.drawBitmap(base, 0, 0, null);
        if (scrollPx != 0f) {
            paint.setColor(UiTheme.alpha(pack.accent2, 0x10));
            c.drawRect(0, 0, w, Math.min(h * 0.2f, Math.abs(scrollPx) * 0.05f), paint);
        }
        drawVignette(c);
    }

    private void drawVignette(Canvas c) {
        LinearGradient lg = new LinearGradient(0, 0, 0, h,
                new int[]{0x44000000, 0x00000000, 0x22000000}, new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP);
        paint.setShader(lg);
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }
}
