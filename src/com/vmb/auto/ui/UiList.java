package com.vmb.auto.ui;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 唯一通用列表模板：标题 + 搜索 + 筛选 chips + 分组 + 通用行 + 空态/脚注 */
public class UiList extends LinearLayout {
    public interface Query { void onQuery(String text); }
    public interface Filter { void onFilter(int index); }

    private final LinearLayout body;
    private final LinearLayout head;
    private final TextView empty;
    private final TextView footer;
    private final LinearLayout chips;
    private EditText search;
    private Query query;
    private Filter filter;
    private int rowCount;

    public UiList(Context c) {
        super(c);
        setOrientation(VERTICAL);
        setBackgroundDrawable(UiKit.glass(c, 18, true));
        setPadding(UiTheme.dp(c, 6), UiTheme.dp(c, 8), UiTheme.dp(c, 6), UiTheme.dp(c, 8));
        setElevation(UiTheme.dp(c, 4));

        head = new LinearLayout(c);
        head.setOrientation(VERTICAL);
        addView(head, new LinearLayout.LayoutParams(-1, -2));

        chips = new LinearLayout(c);
        chips.setOrientation(HORIZONTAL);
        chips.setPadding(UiTheme.dp(c, 8), UiTheme.dp(c, 4), UiTheme.dp(c, 8), UiTheme.dp(c, 6));

        body = new LinearLayout(c);
        body.setOrientation(VERTICAL);
        addView(body, new LinearLayout.LayoutParams(-1, -2));

        empty = new TextView(c);
        empty.setTextSize(12f);
        empty.setTextColor(UiTheme.pack().textDim);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(UiTheme.dp(c, 12), UiTheme.dp(c, 26),
                UiTheme.dp(c, 12), UiTheme.dp(c, 26));
        empty.setVisibility(GONE);
        addView(empty, new LinearLayout.LayoutParams(-1, -2));

        footer = new TextView(c);
        footer.setTextSize(10.5f);
        footer.setTextColor(UiTheme.pack().textFaint);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(UiTheme.dp(c, 8), UiTheme.dp(c, 6),
                UiTheme.dp(c, 8), UiTheme.dp(c, 4));
        footer.setVisibility(GONE);
        addView(footer, new LinearLayout.LayoutParams(-1, -2));
    }

    public UiList header(String title, String sub) {
        TextView t = UiKit.title(getContext(), title);
        t.setPadding(UiTheme.dp(getContext(), 10), UiTheme.dp(getContext(), 6),
                UiTheme.dp(getContext(), 10), 0);
        head.addView(t, new LinearLayout.LayoutParams(-1, -2));
        if (sub != null && sub.length() > 0) {
            TextView s = UiKit.subtitle(getContext(), sub);
            s.setPadding(UiTheme.dp(getContext(), 10), UiTheme.dp(getContext(), 3),
                    UiTheme.dp(getContext(), 10), UiTheme.dp(getContext(), 6));
            head.addView(s, new LinearLayout.LayoutParams(-1, -2));
        }
        return this;
    }

    public UiList search(String hint, Query q) {
        query = q;
        int pad = UiTheme.dp(getContext(), 8);
        search = new EditText(getContext());
        search.setSingleLine(true);
        search.setTextSize(13f);
        search.setTextColor(UiTheme.pack().text);
        search.setHintTextColor(UiTheme.pack().textFaint);
        search.setHint(hint);
        search.setBackgroundDrawable(UiKit.input(getContext()));
        search.setPadding(UiTheme.dp(getContext(), 12), 0, UiTheme.dp(getContext(), 12), 0);
        LinearLayout wrap = new LinearLayout(getContext());
        wrap.setPadding(pad, pad, pad, UiTheme.dp(getContext(), 4));
        wrap.addView(search, new LinearLayout.LayoutParams(-1, UiTheme.dp(getContext(), 40)));
        head.addView(wrap, new LinearLayout.LayoutParams(-1, -2));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (query != null) query.onQuery(s == null ? "" : s.toString().trim());
            }
            public void afterTextChanged(Editable s) { }
        });
        return this;
    }

    public UiList filters(String[] labels, int selected, Filter f) {
        filter = f;
        chips.removeAllViews();
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView chip = new TextView(getContext());
            chip.setText(labels[i]);
            chip.setTextSize(11.5f);
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setPadding(UiTheme.dp(getContext(), 12), 0,
                    UiTheme.dp(getContext(), 12), 0);
            chip.setTextColor(i == selected ? UiTheme.pack().accent : UiTheme.pack().textDim);
            chip.setBackgroundDrawable(UiKit.chip(getContext(), i == selected));
            chip.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    for (int k = 0; k < chips.getChildCount(); k++) {
                        TextView t = (TextView) chips.getChildAt(k);
                        boolean on = k == idx;
                        t.setTextColor(on ? UiTheme.pack().accent : UiTheme.pack().textDim);
                        t.setBackgroundDrawable(UiKit.chip(getContext(), on));
                    }
                    if (filter != null) filter.onFilter(idx);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, UiTheme.dp(getContext(), 28));
            lp.rightMargin = UiTheme.dp(getContext(), 6);
            chips.addView(chip, lp);
        }
        HorizontalScrollView hs = new HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        head.addView(hs, new LinearLayout.LayoutParams(-1, -2));
        return this;
    }

    public UiList section(String title) {
        TextView t = UiKit.section(getContext(), title);
        body.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return this;
    }

    public UiRow row(String title, String sub) {
        UiRow r = new UiRow(getContext());
        r.set(title, sub);
        addRow(r);
        return r;
    }

    public UiRow row(String title, String sub, String badge, int badgeColor, OnClickListener click) {
        UiRow r = new UiRow(getContext());
        r.set(title, sub, 0, badge, badgeColor, true, click);
        addRow(r);
        return r;
    }

    public void addRow(UiRow r) {
        if (rowCount > 0) body.addView(UiKit.divider(getContext()),
                new LinearLayout.LayoutParams(-1, 1));
        body.addView(r, new LinearLayout.LayoutParams(-1, -2));
        rowCount++;
        empty.setVisibility(GONE);
    }

    public UiList custom(View v) {
        body.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return this;
    }

    public void clearRows() {
        body.removeAllViews();
        rowCount = 0;
        empty.setVisibility(GONE);
    }

    public void showEmpty(String text) {
        empty.setText(text);
        empty.setVisibility(rowCount == 0 ? VISIBLE : GONE);
    }

    public UiList footer(String text) {
        footer.setText(text);
        footer.setVisibility(text != null && text.length() > 0 ? VISIBLE : GONE);
        return this;
    }

    public void applyQuery(String q) {
        if (search != null) search.setText(q);
    }

    public EditText searchView() { return search; }
    public int rowCount() { return rowCount; }
}
