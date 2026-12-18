package com.vmb.auto.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 4.20.2 全工程统一弹窗。
 *
 * 所有旧 AlertDialog.Builder 直接换成 DreamDialog.Builder，调用方式不变：
 * setTitle / setMessage / setItems / setView / setPositiveButton / setNegativeButton / setNeutralButton。
 * 视觉统一走 DreamUi：深空玻璃、青色霓虹、圆角 26dp、顶部 kicker、右上关闭。
 *
 * 列表与正文都放进限高 ScrollView，杜绝“最后一项被圆角裁掉”。
 */
public final class DreamDialog {
    private DreamDialog() { }

    public static final class Builder {
        private final Context c;
        private CharSequence title;
        private CharSequence message;
        private CharSequence[] items;
        private DialogInterface.OnClickListener itemClick;
        private View custom;
        private CharSequence positiveText;
        private DialogInterface.OnClickListener positiveClick;
        private CharSequence negativeText;
        private DialogInterface.OnClickListener negativeClick;
        private CharSequence neutralText;
        private DialogInterface.OnClickListener neutralClick;
        private boolean cancelable = true;
        private DialogInterface.OnDismissListener dismissListener;

        public Builder(Context c) { this.c = c; }

        /** 兼容旧调用 new Builder(ctx, R.style.ABDialog)，样式参数不再使用。 */
        public Builder(Context c, int ignoredStyle) { this.c = c; }

        public Builder setTitle(CharSequence t) { title = t; return this; }
        public Builder setTitle(int res) { title = c.getText(res); return this; }
        public Builder setMessage(CharSequence m) { message = m; return this; }
        public Builder setMessage(int res) { message = c.getText(res); return this; }

        public Builder setItems(CharSequence[] list, DialogInterface.OnClickListener l) {
            items = list;
            itemClick = l;
            return this;
        }

        public Builder setView(View v) { custom = v; return this; }

        public Builder setPositiveButton(CharSequence t, DialogInterface.OnClickListener l) {
            positiveText = t;
            positiveClick = l;
            return this;
        }

        public Builder setPositiveButton(int res, DialogInterface.OnClickListener l) {
            positiveText = c.getText(res);
            positiveClick = l;
            return this;
        }

        public Builder setNegativeButton(CharSequence t, DialogInterface.OnClickListener l) {
            negativeText = t;
            negativeClick = l;
            return this;
        }

        public Builder setNegativeButton(int res, DialogInterface.OnClickListener l) {
            negativeText = c.getText(res);
            negativeClick = l;
            return this;
        }

        public Builder setNeutralButton(CharSequence t, DialogInterface.OnClickListener l) {
            neutralText = t;
            neutralClick = l;
            return this;
        }

        public Builder setNeutralButton(int res, DialogInterface.OnClickListener l) {
            neutralText = c.getText(res);
            neutralClick = l;
            return this;
        }

        public Builder setCancelable(boolean b) { cancelable = b; return this; }

        public Builder setOnDismissListener(DialogInterface.OnDismissListener l) {
            dismissListener = l;
            return this;
        }

        public Dialog show() {
            return build();
        }

        public Dialog create() {
            return build();
        }

        public Dialog build() {
            final Dialog d = new Dialog(c);
            d.requestWindowFeature(Window.FEATURE_NO_TITLE);
            if (dismissListener != null) d.setOnDismissListener(dismissListener);
            d.setCancelable(cancelable);
            d.setCanceledOnTouchOutside(cancelable);

            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundDrawable(DreamUi.raised(c, 26, true));
            card.setPadding(dp(12), dp(10), dp(12), dp(12));
            card.setElevation(dp(14));

            // 顶部：kicker + 标题 + 关闭
            LinearLayout head = new LinearLayout(c);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(dp(4), dp(2), dp(2), dp(6));

            LinearLayout titles = new LinearLayout(c);
            titles.setOrientation(LinearLayout.VERTICAL);
            TextView kicker = UiKit.text(c, "DREAM UI  ·  DIALOG", 9.5f, UiTheme.pack().accent);
            try { kicker.setLetterSpacing(0.18f); } catch (Throwable ignored) { }
            kicker.setTypeface(kicker.getTypeface(), Typeface.BOLD);
            kicker.setIncludeFontPadding(false);
            titles.addView(kicker, new LinearLayout.LayoutParams(-1, -2));

            TextView t = UiKit.text(c, title == null ? "" : title.toString(), 19f, UiTheme.pack().text);
            t.setTypeface(t.getTypeface(), Typeface.BOLD);
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setPadding(0, dp(3), dp(4), 0);
            titles.addView(t, new LinearLayout.LayoutParams(-1, -2));
            head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));

            head.addView(DreamUi.close(c, new Runnable() {
                public void run() { d.dismiss(); }
            }), new LinearLayout.LayoutParams(dp(38), dp(38)));
            card.addView(head, new LinearLayout.LayoutParams(-1, -2));

            View line = UiKit.divider(c);
            card.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));

            // 正文 / 列表 / 自定义内容
            if (items != null && items.length > 0) {
                final MaxHeightScrollView sv = new MaxHeightScrollView(c, (int) (screenH(c) * 0.56f));
                LinearLayout list = new LinearLayout(c);
                list.setOrientation(LinearLayout.VERTICAL);
                list.setPadding(0, dp(2), 0, dp(2));
                for (int i = 0; i < items.length; i++) {
                    final int which = i;
                    LinearLayout row = new LinearLayout(c);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(8), 0, dp(8), 0);
                    row.setMinimumHeight(dp(52));
                    row.setBackgroundDrawable(UiKit.ghost(c, 14));

                    TextView idx = UiKit.text(c, String.format("%02d", i + 1), 10.5f,
                            UiTheme.pack().accent);
                    idx.setTypeface(idx.getTypeface(), Typeface.BOLD);
                    idx.setGravity(Gravity.CENTER);
                    row.addView(idx, new LinearLayout.LayoutParams(dp(34), dp(34)));

                    TextView label = UiKit.text(c, items[i] == null ? "" : items[i].toString(),
                            14f, UiTheme.pack().text);
                    label.setSingleLine(false);
                    label.setMaxLines(2);
                    label.setPadding(dp(6), dp(7), dp(6), dp(7));
                    row.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

                    TextView arrow = UiKit.text(c, "›", 19f, UiTheme.pack().textDim);
                    arrow.setGravity(Gravity.CENTER);
                    row.addView(arrow, new LinearLayout.LayoutParams(dp(26), dp(34)));

                    row.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            d.dismiss();
                            if (itemClick != null) itemClick.onClick(d, which);
                        }
                    });
                    row.setOnTouchListener(new UiKit.DepthTouchListener(0.985f));

                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                    rlp.topMargin = i == 0 ? 0 : dp(6);
                    list.addView(row, rlp);
                }
                sv.addView(list, new LinearLayout.LayoutParams(-1, -2));
                card.addView(sv, new LinearLayout.LayoutParams(-1, -2));
            } else if (custom != null) {
                MaxHeightScrollView sv = new MaxHeightScrollView(c, (int) (screenH(c) * 0.58f));
                sv.setPadding(0, dp(8), 0, dp(4));
                sv.addView(custom, new LinearLayout.LayoutParams(-1, -2));
                card.addView(sv, new LinearLayout.LayoutParams(-1, -2));
            } else if (message != null && message.length() > 0) {
                MaxHeightScrollView sv = new MaxHeightScrollView(c, (int) (screenH(c) * 0.54f));
                sv.setPadding(0, dp(8), 0, dp(4));
                TextView body = UiKit.text(c, message.toString(), 13f, UiTheme.pack().textDim);
                body.setLineSpacing(dp(4), 1.08f);
                body.setTextIsSelectable(true);
                sv.addView(body, new LinearLayout.LayoutParams(-1, -2));
                card.addView(sv, new LinearLayout.LayoutParams(-1, -2));
            } else {
                View spacer = new View(c);
                card.addView(spacer, new LinearLayout.LayoutParams(-1, dp(8)));
            }

            // 底部按钮
            if (positiveText != null || negativeText != null || neutralText != null) {
                card.addView(UiKit.divider(c), new LinearLayout.LayoutParams(-1, dp(1)));
                LinearLayout foot = new LinearLayout(c);
                foot.setOrientation(LinearLayout.HORIZONTAL);
                foot.setGravity(Gravity.CENTER_VERTICAL);
                foot.setPadding(0, dp(10), 0, 0);

                int count = (positiveText != null ? 1 : 0)
                        + (negativeText != null ? 1 : 0)
                        + (neutralText != null ? 1 : 0);
                if (negativeText != null) addButton(foot, negativeText, 2, count,
                        new Runnable() { public void run() { d.dismiss(); if (negativeClick != null) negativeClick.onClick(d, -2); } });
                if (neutralText != null) addButton(foot, neutralText, 2, count,
                        new Runnable() { public void run() { d.dismiss(); if (neutralClick != null) neutralClick.onClick(d, -3); } });
                if (positiveText != null) addButton(foot, positiveText, 0, count,
                        new Runnable() { public void run() { d.dismiss(); if (positiveClick != null) positiveClick.onClick(d, -1); } });
                card.addView(foot, new LinearLayout.LayoutParams(-1, -2));
            }

            int sw = screenW(c);
            int width = (int) (sw * 0.92f);
            d.setContentView(card, new LinearLayout.LayoutParams(width, -2));
            Window w = d.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.gravity = Gravity.CENTER;
                lp.dimAmount = 0.56f;
                w.setAttributes(lp);
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
            d.show();
            Window w2 = d.getWindow();
            if (w2 != null) {
                w2.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
                w2.setGravity(Gravity.CENTER);
            }
            return d;
        }

        private void addButton(LinearLayout foot, CharSequence text, int kind, int count,
                               final Runnable click) {
            TextView b = DreamUi.button(c, text == null ? "" : text.toString(), kind, click);
            b.setTextSize(12.5f);
            b.setSingleLine(true);
            b.setPadding(dp(8), 0, dp(8), 0);
            LinearLayout.LayoutParams lp;
            if (count <= 1) {
                lp = new LinearLayout.LayoutParams(-1, dp(46));
            } else {
                lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
                if (foot.getChildCount() > 0) lp.leftMargin = dp(7);
            }
            foot.addView(b, lp);
        }

        private int dp(int v) { return UiTheme.dp(c, v); }

        private static int screenW(Context c) {
            return c.getResources().getDisplayMetrics().widthPixels;
        }

        private static int screenH(Context c) {
            return c.getResources().getDisplayMetrics().heightPixels;
        }
    }

    /** 限高滚动容器：内容少时自适应，内容多时到上限后内部滚动。 */
    public static final class MaxHeightScrollView extends ScrollView {
        private final int maxH;

        public MaxHeightScrollView(Context c, int maxH) {
            super(c);
            this.maxH = maxH;
            setFadingEdgeLength(0);
            setVerticalScrollBarEnabled(false);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            super.onMeasure(widthSpec, heightSpec);
            if (maxH > 0 && getMeasuredHeight() > maxH) {
                setMeasuredDimension(getMeasuredWidth(), maxH);
            }
        }
    }
}
