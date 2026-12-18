package com.vmb.auto.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 4.19 3D 梦幻版唯一页面骨架。
 * 所有页面都必须从这里取页头、卡片、统计块、按钮和分组标题，
 * 旧页面里散落的 roundBox / pill / 手写标题不再直接使用。
 */
public final class DreamUi {
    private DreamUi() { }

    /** 页头：小字 kicker + 大标题 + 副标题 + 右侧动作区。 */
    public static LinearLayout header(Context c, String kicker, String title, String sub, View trailing) {
        ThemePack p = UiTheme.pack();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(UiTheme.dp(c, 4), UiTheme.dp(c, 10),
                UiTheme.dp(c, 4), UiTheme.dp(c, 6));

        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        if (kicker != null && kicker.length() > 0) {
            TextView k = UiKit.text(c, kicker.toUpperCase(), 10f, p.accent);
            try { k.setLetterSpacing(0.18f); } catch (Throwable ignored) { }
            k.setTypeface(k.getTypeface(), Typeface.BOLD);
            k.setIncludeFontPadding(false);
            text.addView(k, new LinearLayout.LayoutParams(-1, -2));
        }
        TextView t = UiKit.text(c, title, 26f, p.text);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setIncludeFontPadding(false);
        t.setPadding(0, UiTheme.dp(c, 2), 0, 0);
        text.addView(t, new LinearLayout.LayoutParams(-1, -2));
        if (sub != null && sub.length() > 0) {
            TextView s = UiKit.text(c, sub, 11.5f, p.textDim);
            s.setLineSpacing(UiTheme.dp(c, 2), 1f);
            s.setPadding(0, UiTheme.dp(c, 5), 0, 0);
            text.addView(s, new LinearLayout.LayoutParams(-1, -2));
        }
        top.addView(text, new LinearLayout.LayoutParams(0, -2, 1f));
        if (trailing != null) {
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
            tp.leftMargin = UiTheme.dp(c, 8);
            top.addView(trailing, tp);
        }
        box.addView(top, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    public static TextView close(Context c, final Runnable click) {
        ThemePack p = UiTheme.pack();
        TextView x = UiKit.text(c, "✕", 18f, p.textDim);
        x.setGravity(Gravity.CENTER);
        x.setBackgroundDrawable(UiKit.ghost(c, 22));
        x.setLayoutParams(new LinearLayout.LayoutParams(UiTheme.dp(c, 40), UiTheme.dp(c, 40)));
        x.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (click != null) click.run(); }
        });
        return x;
    }

    /** 3D 浮雕面板：外描边 + 内高光 + 渐变底，四角 22dp。 */
    public static LinearLayout panel(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundDrawable(raised(c, 22, false));
        box.setElevation(UiTheme.dp(c, 8));
        box.setPadding(UiTheme.dp(c, 14), UiTheme.dp(c, 12),
                UiTheme.dp(c, 14), UiTheme.dp(c, 12));
        try { box.setClipToOutline(true); } catch (Throwable ignored) { }
        return box;
    }

    public static LinearLayout panel(Context c, boolean accent) {
        LinearLayout box = panel(c);
        if (accent) {
            box.setBackgroundDrawable(raised(c, 22, true));
        }
        return box;
    }

    /** 3D 卡片背景：底层深色厚边，中层玻璃渐变，顶层 1dp 内高光。 */
    public static Drawable raised(Context c, float radiusDp, boolean accent) {
        ThemePack p = UiTheme.pack();
        int top = UiTheme.blend(p.card, 0xFFFFFFFF, accent ? 0.16f : 0.10f);
        int mid = accent ? UiTheme.blend(p.card, p.accent, 0.18f) : p.card;
        int bottom = UiTheme.darken(mid, 0.22f);
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{p.surface2, p.surface, p.bgBottom});
        base.setCornerRadius(UiTheme.dp(c, radiusDp + 1));
        GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, mid, bottom});
        fill.setCornerRadius(UiTheme.dp(c, radiusDp));
        fill.setStroke(UiTheme.dp(c, 1f), accent ? UiTheme.alpha(p.accent, 0xAA) : p.stroke);
        GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{UiTheme.alpha(0xFFFFFFFF, accent ? 0x30 : 0x1E), 0x00000000});
        sheen.setCornerRadius(UiTheme.dp(c, radiusDp - 1));
        LayerDrawable layer = new LayerDrawable(new Drawable[]{base, fill, sheen});
        int inset = UiTheme.dp(c, 1);
        layer.setLayerInset(1, inset, inset, inset, inset);
        layer.setLayerInset(2, inset + UiTheme.dp(c, 1), inset + UiTheme.dp(c, 1),
                inset + UiTheme.dp(c, 1), UiTheme.dp(c, 10));
        return layer;
    }

    /** 统计瓦片：小标签 + 大数字，用于池内/可用/源数。 */
    public static LinearLayout stat(Context c, String label, String value, int color) {
        ThemePack p = UiTheme.pack();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(UiTheme.dp(c, 12), UiTheme.dp(c, 9),
                UiTheme.dp(c, 12), UiTheme.dp(c, 9));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{UiTheme.alpha(color, 0x22), UiTheme.alpha(p.surface, 0xD0)});
        g.setCornerRadius(UiTheme.dp(c, 15));
        g.setStroke(UiTheme.dp(c, 1f), UiTheme.alpha(color, 0x66));
        box.setBackgroundDrawable(g);

        TextView v = UiKit.text(c, value, 20f, p.text);
        v.setTypeface(v.getTypeface(), Typeface.BOLD);
        v.setIncludeFontPadding(false);
        box.addView(v, new LinearLayout.LayoutParams(-1, -2));
        TextView l = UiKit.text(c, label, 10f, p.textDim);
        try { l.setLetterSpacing(0.08f); } catch (Throwable ignored) { }
        l.setPadding(0, UiTheme.dp(c, 3), 0, 0);
        box.addView(l, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    /** 设计系统按钮：primary 实心，secondary 玻璃，ghost 轻量，danger 红。 */
    public static TextView button(Context c, String text, int kind, final Runnable click) {
        ThemePack p = UiTheme.pack();
        int color = kind == 0 ? p.onAccent : (kind == 3 ? p.danger : p.text);
        TextView b = UiKit.text(c, text, 12.5f, color);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setPadding(UiTheme.dp(c, 14), 0, UiTheme.dp(c, 14), 0);
        if (kind == 0) b.setBackgroundDrawable(UiKit.primary(c));
        else if (kind == 3) b.setBackgroundDrawable(UiKit.danger(c));
        else if (kind == 2) b.setBackgroundDrawable(UiKit.ghost(c, 13));
        else b.setBackgroundDrawable(UiKit.secondary(c));
        b.setMinHeight(UiTheme.dp(c, 42));
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (click != null) click.run(); }
        });
        b.setOnTouchListener(new UiKit.DepthTouchListener(0.96f));
        return b;
    }

    public static LinearLayout row(Context c, View... children) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < children.length; i++) {
            if (children[i] == null) continue;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = UiTheme.dp(c, 8);
            r.addView(children[i], lp);
        }
        return r;
    }

    /** 分组标题：细线 + 大写标题，替代旧【】文本。 */
    public static View group(Context c, String title) {
        ThemePack p = UiTheme.pack();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(UiTheme.dp(c, 2), UiTheme.dp(c, 12),
                UiTheme.dp(c, 2), UiTheme.dp(c, 6));
        TextView t = UiKit.text(c, title.toUpperCase(), 10.5f, p.accent);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        try { t.setLetterSpacing(0.16f); } catch (Throwable ignored) { }
        box.addView(t, new LinearLayout.LayoutParams(-2, -2));
        View line = new View(c);
        line.setBackgroundColor(p.strokeSoft);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiTheme.dp(c, 1), 1f);
        lp.leftMargin = UiTheme.dp(c, 10);
        box.addView(line, lp);
        return box;
    }

    /** 数据行：左标签右值，用于页面属性摘要。 */
    public static LinearLayout data(Context c, String label, String value) {
        ThemePack p = UiTheme.pack();
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UiTheme.dp(c, 4), 0, UiTheme.dp(c, 4));
        TextView l = UiKit.text(c, label, 11f, p.textDim);
        l.setSingleLine(true);
        row.addView(l, new LinearLayout.LayoutParams(UiTheme.dp(c, 82), -2));
        TextView v = UiKit.text(c, value, 11.5f, p.text);
        v.setSingleLine(false);
        v.setTextIsSelectable(true);
        row.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        return row;
    }
}
