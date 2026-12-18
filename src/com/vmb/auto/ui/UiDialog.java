package com.vmb.auto.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 统一弹窗/底部弹层模板：玻璃卡片、标题、内容、按钮区 */
public final class UiDialog {
    private UiDialog() { }

    public interface Action { void run(Dialog d); }

    public static Dialog show(Context c, String title, View content,
                              String negative, String positive,
                              final Action onNegative, final Action onPositive,
                              boolean bottomSheet, boolean scrollable) {
        final Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(UiKit.glass(c, 22, true));
        card.setPadding(UiTheme.dp(c, 4), UiTheme.dp(c, 8),
                UiTheme.dp(c, 4), UiTheme.dp(c, 6));
        card.setElevation(UiTheme.dp(c, 12));

        LinearLayout header = new LinearLayout(c);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(UiTheme.dp(c, 16), UiTheme.dp(c, 10),
                UiTheme.dp(c, 16), UiTheme.dp(c, 8));
        TextView t = UiKit.title(c, title == null ? "" : title);
        t.setTextSize(17f);
        header.addView(t, new LinearLayout.LayoutParams(-1, -2));
        card.addView(header, new LinearLayout.LayoutParams(-1, -2));

        View div = UiKit.divider(c);
        card.addView(div, new LinearLayout.LayoutParams(-1, 1));

        if (scrollable) {
            ScrollView sv = new ScrollView(c);
            sv.setFadingEdgeLength(0);
            sv.addView(content, new LinearLayout.LayoutParams(-1, -2));
            card.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        } else {
            card.addView(content, new LinearLayout.LayoutParams(-1, -2));
        }

        View div2 = UiKit.divider(c);
        card.addView(div2, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout foot = new LinearLayout(c);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(UiTheme.dp(c, 12), UiTheme.dp(c, 9),
                UiTheme.dp(c, 12), UiTheme.dp(c, 9));
        foot.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        if (negative != null) {
            TextView n = UiKit.button(c, negative, false);
            n.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { d.dismiss(); if (onNegative != null) onNegative.run(d); }
            });
            foot.addView(n, new LinearLayout.LayoutParams(-2, UiTheme.dp(c, 42)));
        }
        if (positive != null) {
            TextView p = UiKit.button(c, positive, true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, UiTheme.dp(c, 42));
            lp.leftMargin = UiTheme.dp(c, 8);
            p.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { d.dismiss(); if (onPositive != null) onPositive.run(d); }
            });
            foot.addView(p, lp);
        }
        card.addView(foot, new LinearLayout.LayoutParams(-1, -2));

        int sw = UiTheme.widthPx();
        d.setContentView(card, new LinearLayout.LayoutParams((int) (sw * 0.92f), -2));
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.gravity = bottomSheet ? Gravity.BOTTOM : Gravity.CENTER;
            lp.dimAmount = 0.45f;
            if (bottomSheet) lp.y = UiTheme.dp(c, 18);
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        Window w2 = d.getWindow();
        if (w2 != null) {
            int hh = c.getResources().getDisplayMetrics().heightPixels;
            w2.setLayout((int) (sw * 0.92f), scrollable ? (int) (hh * 0.82f) : WindowManager.LayoutParams.WRAP_CONTENT);
        }
        return d;
    }
}
