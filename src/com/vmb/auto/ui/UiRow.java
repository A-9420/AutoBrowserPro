package com.vmb.auto.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 唯一通用列表行：图标 + 标题 + 副标题 + 徽章 + 箭头 */
public class UiRow extends LinearLayout {
    private final ImageView icon;
    private final LinearLayout iconBox;
    private final TextView title;
    private final TextView sub;
    private final TextView badge;
    private final TextView chevron;

    public UiRow(Context c) {
        super(c);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(UiTheme.dp(c, 14), UiTheme.dp(c, 10),
                UiTheme.dp(c, 12), UiTheme.dp(c, 10));
        setMinimumHeight(UiTheme.dp(c, 56));
        android.graphics.drawable.RippleDrawable rip = UiKit.ripple(c, false);
        if (rip != null) setBackgroundDrawable(rip);

        iconBox = new LinearLayout(c);
        iconBox.setGravity(Gravity.CENTER);
        iconBox.setBackgroundDrawable(UiKit.round(c, UiTheme.alpha(UiTheme.pack().accent, 0x22),
                UiTheme.alpha(UiTheme.pack().accent, 0x55), 12));
        icon = new ImageView(c);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iconBox.addView(icon, new LinearLayout.LayoutParams(UiTheme.dp(c, 22), UiTheme.dp(c, 22)));
        addView(iconBox, new LinearLayout.LayoutParams(UiTheme.dp(c, 38), UiTheme.dp(c, 38)));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(VERTICAL);
        title = new TextView(c);
        title.setTextSize(14f);
        title.setTextColor(UiTheme.pack().text);
        title.setIncludeFontPadding(false);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(title, new LinearLayout.LayoutParams(-1, -2));
        sub = new TextView(c);
        sub.setTextSize(11f);
        sub.setTextColor(UiTheme.pack().textDim);
        sub.setIncludeFontPadding(false);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.setPadding(0, UiTheme.dp(c, 3), 0, 0);
        col.addView(sub, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
        clp.leftMargin = UiTheme.dp(c, 12);
        addView(col, clp);

        badge = new TextView(c);
        badge.setTextSize(10f);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(UiTheme.dp(c, 7), UiTheme.dp(c, 3),
                UiTheme.dp(c, 7), UiTheme.dp(c, 3));
        badge.setVisibility(GONE);
        addView(badge, new LinearLayout.LayoutParams(-2, -2));

        chevron = new TextView(c);
        chevron.setText("›");
        chevron.setTextSize(18f);
        chevron.setTextColor(UiTheme.pack().textFaint);
        chevron.setGravity(Gravity.CENTER);
        chevron.setPadding(UiTheme.dp(c, 6), 0, 0, 0);
        addView(chevron, new LinearLayout.LayoutParams(UiTheme.dp(c, 20), -2));
    }

    public UiRow set(String t, String s) {
        return set(t, s, 0, null, 0, true, null);
    }

    public UiRow set(String t, String s, int iconRes, String badgeText, int badgeColor,
                     boolean showChevron, OnClickListener click) {
        title.setText(t == null ? "" : t);
        if (s == null || s.length() == 0) {
            sub.setVisibility(GONE);
        } else {
            sub.setVisibility(VISIBLE);
            sub.setText(s);
        }
        if (iconRes != 0) {
            iconBox.setVisibility(VISIBLE);
            icon.setImageResource(iconRes);
        } else {
            iconBox.setVisibility(GONE);
        }
        if (badgeText != null && badgeText.length() > 0) {
            badge.setVisibility(VISIBLE);
            badge.setText(badgeText);
            int bc = badgeColor == 0 ? UiTheme.pack().accent : badgeColor;
            badge.setTextColor(bc);
            badge.setBackgroundDrawable(UiKit.badge(getContext(), bc));
        } else {
            badge.setVisibility(GONE);
        }
        chevron.setVisibility(showChevron ? VISIBLE : GONE);
        if (click != null) setOnClickListener(click);
        return this;
    }

    public UiRow bold(boolean b) {
        title.setTypeface(title.getTypeface(), b ? Typeface.BOLD : Typeface.NORMAL);
        return this;
    }

    public TextView titleView() { return title; }
    public TextView badgeView() { return badge; }
    public ImageView iconView() { return icon; }
}
