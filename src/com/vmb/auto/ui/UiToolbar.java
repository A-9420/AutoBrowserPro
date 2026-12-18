package com.vmb.auto.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 统一全屏页顶栏：返回 + 标题 + 可选副标题 + 右侧动作 */
public class UiToolbar extends LinearLayout {
    private final TextView title;
    private final TextView sub;
    private final LinearLayout actions;

    public UiToolbar(Context c, String t, OnClickListener back) {
        super(c);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setBackgroundDrawable(UiKit.glass(c, 20, true));
        setPadding(UiTheme.dp(c, 8), 0, UiTheme.dp(c, 12), 0);
        setElevation(UiTheme.dp(c, 8));

        TextView b = UiKit.text(c, "‹", 24f, UiTheme.pack().text);
        b.setGravity(Gravity.CENTER);
        b.setBackgroundDrawable(UiKit.round(c, UiTheme.alpha(0xFFFFFFFF, 0x1A),
                UiTheme.pack().stroke, 12));
        if (back != null) b.setOnClickListener(back);
        addView(b, new LinearLayout.LayoutParams(UiTheme.dp(c, 36), UiTheme.dp(c, 36)));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(VERTICAL);
        col.setPadding(UiTheme.dp(c, 12), 0, 0, 0);
        title = UiKit.text(c, t == null ? "" : t, 16f, UiTheme.pack().text);
        try { title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD); } catch (Throwable ignored) { }
        col.addView(title, new LinearLayout.LayoutParams(-1, -2));
        sub = UiKit.text(c, "", 10.5f, UiTheme.pack().textDim);
        sub.setVisibility(GONE);
        col.addView(sub, new LinearLayout.LayoutParams(-1, -2));
        addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

        actions = new LinearLayout(c);
        actions.setOrientation(HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        addView(actions, new LinearLayout.LayoutParams(-2, -2));
    }

    public UiToolbar subtitle(String s) {
        if (s == null || s.length() == 0) { sub.setVisibility(GONE); return this; }
        sub.setText(s);
        sub.setVisibility(VISIBLE);
        return this;
    }

    public TextView addAction(String label, OnClickListener click) {
        TextView a = UiKit.text(getContext(), label, 12.5f, UiTheme.pack().accent);
        a.setGravity(Gravity.CENTER);
        a.setPadding(UiTheme.dp(getContext(), 10), 0, UiTheme.dp(getContext(), 6), 0);
        if (click != null) a.setOnClickListener(click);
        actions.addView(a, new LinearLayout.LayoutParams(-2, UiTheme.dp(getContext(), 40)));
        return a;
    }
}
