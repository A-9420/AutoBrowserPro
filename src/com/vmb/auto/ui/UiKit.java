package com.vmb.auto.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 统一控件工厂：页面里不再各自拼背景、字号与间距 */
public final class UiKit {
    private UiKit() { }

    public static GradientDrawable round(Context c, int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(UiTheme.dp(c, radiusDp));
        if (stroke != 0) g.setStroke(UiTheme.dp(c, 1f), stroke);
        return g;
    }

    /** 玻璃卡片：上浅下深的线性渐变 + 描边，形成静态 3D 厚度 */
    public static GradientDrawable glass(Context c, float radiusDp, boolean strong) {
        ThemePack p = UiTheme.pack();
        int top = UiTheme.blend(p.card, 0xFFFFFFFF, strong ? 0.10f : 0.06f);
        int bottom = UiTheme.darken(p.card, strong ? 0.18f : 0.10f);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, p.card, bottom});
        g.setCornerRadius(UiTheme.dp(c, radiusDp));
        g.setStroke(UiTheme.dp(c, 1f), strong ? p.stroke : p.strokeSoft);
        return g;
    }

    public static GradientDrawable glassSoft(Context c, float radiusDp) {
        return glass(c, radiusDp, false);
    }

    /** 全屏页面底色：主题上中下三段渐变，供设置/书签/代理/下载等页复用 */
    public static GradientDrawable background(Context c) {
        ThemePack p = UiTheme.pack();
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{p.bgTop, p.bgMid, p.bgBottom});
        return g;
    }

    /** 页面级 3D 底：三段渐变 + 两团极光 + 底部厚度。所有全屏页统一走这里。 */
    public static Drawable dreamBackground(Context c) {
        ThemePack p = UiTheme.pack();
        GradientDrawable base = background(c);
        GradientDrawable g1 = new GradientDrawable();
        g1.setShape(GradientDrawable.RECTANGLE);
        g1.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g1.setGradientRadius(UiTheme.dp(c, 260));
        g1.setGradientCenter(0.18f, 0.04f);
        g1.setColors(new int[]{UiTheme.alpha(p.glow1, 0x66), 0x00000000});
        GradientDrawable g2 = new GradientDrawable();
        g2.setShape(GradientDrawable.RECTANGLE);
        g2.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g2.setGradientRadius(UiTheme.dp(c, 300));
        g2.setGradientCenter(0.86f, 0.52f);
        g2.setColors(new int[]{UiTheme.alpha(p.glow2, 0x4A), 0x00000000});
        GradientDrawable depth = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0x66000000, 0x00000000});
        LayerDrawable layer = new LayerDrawable(new Drawable[]{base, g1, g2, depth});
        return layer;
    }

    public static GradientDrawable input(Context c) {
        ThemePack p = UiTheme.pack();
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{UiTheme.blend(p.surface2, 0xFFFFFFFF, 0.05f), p.surface});
        g.setCornerRadius(UiTheme.dp(c, 12));
        g.setStroke(UiTheme.dp(c, 1f), p.strokeSoft);
        return g;
    }

    public static GradientDrawable primary(Context c) {
        ThemePack p = UiTheme.pack();
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{p.accent, p.accent2});
        g.setCornerRadius(UiTheme.dp(c, 14));
        return g;
    }

    public static GradientDrawable secondary(Context c) {
        ThemePack p = UiTheme.pack();
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{UiTheme.blend(p.surface2, 0xFFFFFFFF, 0.08f), p.surface2});
        g.setCornerRadius(UiTheme.dp(c, 14));
        g.setStroke(UiTheme.dp(c, 1f), p.stroke);
        return g;
    }

    public static GradientDrawable ghost(Context c, float radiusDp) {
        ThemePack p = UiTheme.pack();
        GradientDrawable g = new GradientDrawable();
        g.setColor(UiTheme.alpha(p.surface2, 0x88));
        g.setCornerRadius(UiTheme.dp(c, radiusDp));
        g.setStroke(UiTheme.dp(c, 1f), p.strokeSoft);
        return g;
    }

    public static GradientDrawable danger(Context c) {
        ThemePack p = UiTheme.pack();
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{UiTheme.darken(p.danger, 0.12f), p.danger});
        g.setCornerRadius(UiTheme.dp(c, 14));
        return g;
    }

    public static GradientDrawable chip(Context c, boolean active) {
        ThemePack p = UiTheme.pack();
        int fill = active ? UiTheme.alpha(p.accent, 0x33) : UiTheme.alpha(p.surface2, 0xB0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(UiTheme.dp(c, 13));
        g.setStroke(UiTheme.dp(c, 1f), active ? UiTheme.alpha(p.accent, 0xAA) : p.strokeSoft);
        return g;
    }

    public static GradientDrawable badge(Context c, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(UiTheme.alpha(color, 0x2A));
        g.setCornerRadius(UiTheme.dp(c, 8));
        g.setStroke(UiTheme.dp(c, 1f), UiTheme.alpha(color, 0x88));
        return g;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(UiTheme.pack().strokeSoft);
        return v;
    }

    public static LinearLayout card(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundDrawable(glass(c, 18, false));
        box.setPadding(UiTheme.dp(c, 14), UiTheme.dp(c, 12),
                UiTheme.dp(c, 14), UiTheme.dp(c, 12));
        box.setElevation(UiTheme.dp(c, 6));
        try { box.setClipToOutline(true); } catch (Throwable ignored) { }
        return box;
    }

    public static TextView text(Context c, String s, float sizeSp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView title(Context c, String s) {
        TextView t = text(c, s, 16f, UiTheme.pack().text);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    public static TextView subtitle(Context c, String s) {
        return text(c, s, 12f, UiTheme.pack().textDim);
    }

    public static TextView section(Context c, String s) {
        TextView t = text(c, s, 11f, UiTheme.pack().accent);
        try { t.setLetterSpacing(0.06f); } catch (Throwable ignored) { }
        t.setPadding(UiTheme.dp(c, 4), UiTheme.dp(c, 8),
                UiTheme.dp(c, 4), UiTheme.dp(c, 6));
        return t;
    }

    public static TextView button(Context c, String s, boolean primary) {
        TextView b = text(c, s, 14f, primary ? UiTheme.pack().onAccent : UiTheme.pack().text);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setPadding(UiTheme.dp(c, 16), 0, UiTheme.dp(c, 16), 0);
        b.setBackgroundDrawable(primary ? primary(c) : secondary(c));
        b.setMinHeight(UiTheme.dp(c, 44));
        b.setOnTouchListener(new DepthTouchListener(primary ? 0.94f : 0.96f));
        return b;
    }

    public static RippleDrawable ripple(Context c, boolean circular) {
        try {
            return new RippleDrawable(ColorStateList.valueOf(UiTheme.alpha(UiTheme.pack().accent, 0x33)),
                    null, circular ? round(c, 0, 0, 24) : null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 静态 3D 按压：只做一次 120ms 缩放，不常驻动画 */
    public static final class DepthTouchListener implements View.OnTouchListener {
        private final float scale;
        public DepthTouchListener(float scale) { this.scale = scale; }
        public boolean onTouch(View v, android.view.MotionEvent e) {
            if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(scale).scaleY(scale).setDuration(90).start();
            } else if (e.getAction() == android.view.MotionEvent.ACTION_UP
                    || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
            }
            return false;
        }
    }
}
