package com.vmb.auto.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.List;

/**
 * 4.21.0 定位页（完整版，一次性给全）。
 *
 * 一页装下定位这条链路的全部状态与动作：
 *   当前城市 / 省 / 区 / 坐标 / 精度 / 来源 / 定位时间 / 缓存是否过期
 *   一键定位（分阶段进度）· 手动选城市（全量搜索 + 省份筛选）
 *   系统定位开关 · 应用权限设置 · 清除定位
 *   网页定位总开关 · 只给城市中心坐标 · 站点授权清理
 */
public final class LocatePage {
    public interface Host {
        void onThemePack(ThemePack p, String message);
    }

    private static WeakReference<LocatePage> LIVE;

    private final Activity a;
    private final Host host;
    private final Runnable onClose;
    private final FrameLayout root;
    private final LinearLayout body;
    private TextView stageText;
    private TextView locateBtn;
    private boolean locating;
    private String stageMsg;

    public static View build(Activity a, Host host, Runnable onClose, boolean autoStart) {
        LocatePage page = new LocatePage(a, host, onClose);
        LIVE = new WeakReference<LocatePage>(page);
        if (autoStart) page.root.post(new Runnable() {
            public void run() { page.tryLocate(); }
        });
        return page.root;
    }

    /** 权限回调统一从这里进来；没有打开的定位页就什么都不做。 */
    public static void deliverPermissionResult(int[] grantResults) {
        LocatePage p = LIVE == null ? null : LIVE.get();
        if (p == null) return;
        boolean ok = false;
        if (grantResults != null) {
            for (int i = 0; i < grantResults.length; i++) {
                if (grantResults[i] == android.content.pm.PackageManager.PERMISSION_GRANTED) { ok = true; break; }
            }
        }
        if (ok) p.tryLocate();
        else {
            p.setStage("没有拿到定位权限，可以手动选城市，或去系统设置里打开");
            p.render();
        }
    }

    private LocatePage(Activity a, Host host, Runnable onClose) {
        this.a = a;
        this.host = host;
        this.onClose = onClose;

        root = new FrameLayout(a);
        root.setBackgroundDrawable(UiKit.dreamBackground(a));
        root.setClickable(true);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout head = DreamUi.header(a, "LOCATION ENGINE · 4.21", "定位与本地主题",
                "省市 · 区县 · 精度 · 来源全部可见。坐标只存本机，不上传。", DreamUi.close(a, new Runnable() {
                    public void run() { closePage(); }
                }));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.setMargins(dp(12), dp(8), dp(12), 0);
        col.addView(head, hlp);

        ScrollView sv = new ScrollView(a);
        body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(4), dp(14), dp(28));
        sv.addView(body, new LinearLayout.LayoutParams(-1, -2));
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        render();
    }

    private void closePage() {
        LocalThemeEngine.cancel();
        LIVE = null;
        if (onClose != null) onClose.run();
    }

    /* ---------------- 渲染 ---------------- */

    private void render() {
        if (body == null) return;
        body.removeAllViews();
        LocalThemeEngine.Fix f = LocalThemeEngine.loadFix(a);
        int perm = LocalThemeEngine.permissionState(a);
        boolean svc = LocalThemeEngine.serviceEnabled(a);

        /* 1) 状态总览 */
        addGroup("当前定位");
        LinearLayout card = DreamUi.panel(a);
        LinearLayout stats = DreamUi.row(a,
                DreamUi.stat(a, "城市", f.valid() ? f.city : "未定位",
                        f.valid() ? UiTheme.pack().accent : UiTheme.pack().textDim),
                DreamUi.stat(a, "精度", f.valid() ? f.accText() : "—", UiTheme.pack().accent2));
        card.addView(stats, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout stats2 = DreamUi.row(a,
                DreamUi.stat(a, "来源", f.valid() ? f.sourceText() : "—", UiTheme.pack().warn),
                DreamUi.stat(a, "更新", f.time > 0 ? f.agoText() : "从未", UiTheme.pack().textDim));
        LinearLayout.LayoutParams s2lp = new LinearLayout.LayoutParams(-1, -2);
        s2lp.topMargin = dp(8);
        card.addView(stats2, s2lp);

        addData(card, "省份 / 区县", (f.province.length() == 0 ? "未记录" : f.province)
                + (f.district.length() == 0 ? "" : " · " + f.district));
        addData(card, "纹样族", ThemePack.familyName(ThemePack.forCity(f.city, f.province, f.district).family)
                + " · " + ThemePack.forCity(f.city, f.province, f.district).motif);
        addData(card, "坐标", f.coordText());
        addData(card, "缓存", cacheText(f));
        addData(card, "权限 / 开关", permText(perm) + "　·　" + (svc ? "系统定位已开" : "系统定位已关"));
        addPanel(card);

        /* 2) 一键定位 */
        locateBtn = UiKit.button(a, locating ? "正在定位…" : "立即定位（只取城市，可回退）", true);
        locateBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { tryLocate(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.topMargin = dp(12);
        body.addView(locateBtn, lp);

        stageText = UiKit.text(a, stageMsg != null ? stageMsg : stageHint(perm, svc, f),
                11.5f, UiTheme.pack().textDim);
        stageText.setPadding(dp(4), dp(6), dp(4), 0);
        stageText.setLineSpacing(dp(2), 1f);
        body.addView(stageText, new LinearLayout.LayoutParams(-1, -2));

        /* 3) 动作区 */
        LinearLayout acts = DreamUi.row(a,
                DreamUi.button(a, "手动选城市", 1, new Runnable() {
                    public void run() { showCityPicker(); }
                }),
                DreamUi.button(a, "系统定位设置", 2, new Runnable() {
                    public void run() { LocalThemeEngine.openLocationSettings(a); }
                }));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(10);
        body.addView(acts, alp);

        LinearLayout acts2 = DreamUi.row(a,
                DreamUi.button(a, "应用权限设置", 2, new Runnable() {
                    public void run() { LocalThemeEngine.openAppSettings(a); }
                }),
                DreamUi.button(a, "清除定位", 3, new Runnable() {
                    public void run() { confirmClear(); }
                }));
        LinearLayout.LayoutParams alp2 = new LinearLayout.LayoutParams(-1, -2);
        alp2.topMargin = dp(8);
        body.addView(acts2, alp2);

        /* 4) 网页定位 */
        addGroup("网页定位（给网页的坐标另算）");
        LinearLayout web = DreamUi.panel(a);
        web.addView(toggle("允许网页获取定位", "默认关闭。开启后，网页请求定位时会按站点询问；拒绝不影响浏览。",
                LocalThemeEngine.webGeoAllowed(a), new ToggleAction() {
                    public void run(boolean on) { LocalThemeEngine.setWebGeoAllowed(a, on); render(); }
                }), new LinearLayout.LayoutParams(-1, -2));
        web.addView(divider(), new LinearLayout.LayoutParams(-1, 1));
        web.addView(toggle("只给城市中心坐标", "开启后网页拿到的是城市中心点（约 5 公里误差），不会暴露你的真实位置。",
                LocalThemeEngine.webGeoCityOnly(a), new ToggleAction() {
                    public void run(boolean on) { LocalThemeEngine.setWebGeoCityOnly(a, on); render(); }
                }), new LinearLayout.LayoutParams(-1, -2));
        web.addView(divider(), new LinearLayout.LayoutParams(-1, 1));
        addData(web, "已记住站点", LocalThemeEngine.siteGrantCount(a) + " 个");
        TextView clearSites = DreamUi.button(a, "清空站点授权", 2, new Runnable() {
            public void run() {
                LocalThemeEngine.clearSites(a);
                toast("已清空所有站点定位授权");
                render();
            }
        });
        LinearLayout.LayoutParams cslp = new LinearLayout.LayoutParams(-1, -2);
        cslp.topMargin = dp(10);
        web.addView(clearSites, cslp);
        addPanel(web);

        /* 5) 隐私 */
        addGroup("隐私边界");
        LinearLayout pv = DreamUi.panel(a);
        TextView t = UiKit.text(a, "城市、省、区、坐标、精度、来源、时间只写在本机 ab_geo 配置里，不上传、不进日志、不随脚本导出。"
                + "关闭网页定位时，任何网页都拿不到位置；开启后也可以只给城市中心坐标。", 11.5f, UiTheme.pack().textDim);
        t.setLineSpacing(dp(3), 1f);
        pv.addView(t, new LinearLayout.LayoutParams(-1, -2));
        addPanel(pv);
    }

    private String cacheText(LocalThemeEngine.Fix f) {
        if (!f.valid() ) return "还没有可用结果";
        if (f.stale()) return "已超过 7 天，建议重新定位：" + f.agoText();
        if (f.fresh()) return "新鲜可用（30 分钟内）：" + f.agoText();
        return "可用，但已超过 30 分钟：" + f.agoText();
    }

    private String permText(int perm) {
        if (perm == LocalThemeEngine.PERM_GRANTED) return "已授权";
        if (perm == LocalThemeEngine.PERM_DENIED) return "已拒绝，可再次申请";
        if (perm == LocalThemeEngine.PERM_BLOCKED) return "永久拒绝，需去设置";
        return "未申请";
    }

    private String stageHint(int perm, boolean svc, LocalThemeEngine.Fix f) {
        if (perm == LocalThemeEngine.PERM_BLOCKED) return "权限被永久拒绝：点「应用权限设置」打开定位权限，回来再点立即定位。";
        if (perm == LocalThemeEngine.PERM_DENIED) return "上次拒绝了定位：再点立即定位会重新申请，也可以直接手动选城市。";
        if (perm == LocalThemeEngine.PERM_UNKNOWN) return "第一次使用会申请定位权限；拒绝也不影响使用，可手动选城市。";
        if (!svc) return "系统定位开关关着：点「系统定位设置」打开，或直接手动选城市。";
        if (f.stale()) return "上次定位已经超过 7 天，建议重新定位一次。";
        return "已经有定位结果；再点一次会刷新坐标并更新城市。";
    }

    private void setStage(String s) {
        stageMsg = s;
        if (stageText != null) stageText.setText(s);
    }

    private void addGroup(String title) {
        View g = DreamUi.group(a, title);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        body.addView(g, lp);
    }

    private void addPanel(View v) {
        body.addView(v, new LinearLayout.LayoutParams(-1, -2));
    }

    private void addData(LinearLayout card, String label, String value) {
        card.addView(DreamUi.data(a, label, value), new LinearLayout.LayoutParams(-1, -2));
    }

    private View divider() {
        View v = new View(a);
        v.setBackgroundColor(UiTheme.pack().strokeSoft);
        return v;
    }

    private interface ToggleAction { void run(boolean on); }

    private View toggle(String title, String sub, final boolean on, final ToggleAction action) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(10), dp(2), dp(10));

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = UiKit.text(a, title, 13.5f, UiTheme.pack().text);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        col.addView(t, new LinearLayout.LayoutParams(-1, -2));
        TextView s = UiKit.text(a, sub, 11f, UiTheme.pack().textDim);
        s.setLineSpacing(dp(2), 1f);
        s.setPadding(0, dp(4), 0, 0);
        col.addView(s, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
        row.addView(col, clp);

        final TextView sw = new TextView(a);
        sw.setText(on ? "●  已开启" : "○  已关闭");
        sw.setTextSize(10.5f);
        sw.setTextColor(on ? UiTheme.pack().onAccent : UiTheme.pack().textDim);
        sw.setGravity(Gravity.CENTER);
        sw.setMinWidth(dp(66));
        sw.setPadding(dp(8), 0, dp(8), 0);
        sw.setBackgroundDrawable(on ? UiKit.primary(a) : UiKit.ghost(a, 14));
        sw.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean next = !on;
                action.run(next);
                sw.setText(next ? "●  已开启" : "○  已关闭");
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, dp(32));
        slp.leftMargin = dp(10);
        row.addView(sw, slp);
        return row;
    }

    /* ---------------- 动作 ---------------- */

    private void tryLocate() {
        if (locating) return;
        int perm = LocalThemeEngine.permissionState(a);
        if (perm == LocalThemeEngine.PERM_UNKNOWN || perm == LocalThemeEngine.PERM_DENIED) {
            LocalThemeEngine.requestPermission(a);
            setStage("正在申请定位权限…");
            return;
        }
        if (perm == LocalThemeEngine.PERM_BLOCKED) {
            confirmOpenAppSettings();
            return;
        }
        if (!LocalThemeEngine.serviceEnabled(a)) {
            confirmOpenLocationSettings();
            return;
        }
        locating = true;
        if (locateBtn != null) locateBtn.setText("正在定位…");
        setStage("〔开始〕先取坐标，再反查城市；12 秒没结果就回退到上次定位。");
        LocalThemeEngine.locate(a, new LocalThemeEngine.Callback() {
            public void onStage(int stage, String text) {
                setStage(stageLabel(stage) + text);
            }
            public void onResult(LocalThemeEngine.Fix fix, ThemePack pack, boolean located, String message) {
                locating = false;
                if (locateBtn != null) locateBtn.setText("立即定位（只取城市，可回退）");
                if (located && pack != null) {
                    if (host != null) host.onThemePack(pack, message);
                } else {
                    toast(message);
                }
                setStage(stageLabel(3) + message);
                render();
            }
        });
    }

    private String stageLabel(int stage) {
        if (stage == 0) return "〔权限〕";
        if (stage == 1) return "〔取点〕";
        if (stage == 2) return "〔反查〕";
        return "〔完成〕";
    }

    private void confirmOpenAppSettings() {
        UiDialog.show(a, "定位权限已被永久拒绝",
                hintView("系统不会再次弹出授权框。点「去设置」，在权限里把「位置信息」改成允许，然后回到这里再点立即定位。"),
                "取消", "去设置", null, new UiDialog.Action() {
                    public void run(Dialog d) { LocalThemeEngine.openAppSettings(a); }
                }, false, false);
    }

    private void confirmOpenLocationSettings() {
        UiDialog.show(a, "系统定位开关是关的",
                hintView("去系统设置里打开「位置信息」，否则拿不到坐标。也可以直接手动选城市。"),
                "取消", "去打开", null, new UiDialog.Action() {
                    public void run(Dialog d) { LocalThemeEngine.openLocationSettings(a); }
                }, false, false);
    }

    private void confirmClear() {
        UiDialog.show(a, "清除定位与主题",
                hintView("会清掉本机保存的城市、省、区、坐标、精度、来源与定位时间，界面回到「山河云纹」。网页定位授权不受影响。"),
                "取消", "清除", null, new UiDialog.Action() {
                    public void run(Dialog d) {
                        LocalThemeEngine.clearSaved(a);
                        if (host != null) host.onThemePack(ThemePack.generic(), "已清除定位，恢复山河云纹");
                        toast("已清除定位");
                        render();
                    }
                }, false, false);
    }

    private View hintView(String s) {
        TextView t = UiKit.text(a, s, 12.5f, UiTheme.pack().textDim);
        t.setLineSpacing(dp(3), 1f);
        t.setPadding(dp(16), dp(14), dp(16), dp(16));
        return t;
    }

    private void toast(String s) {
        try { Toast.makeText(a, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
    }

    /* ---------------- 手动选城市 ---------------- */

    private void showCityPicker() {
        final UiList list = new UiList(a);
        list.header("选择城市", "共收录 " + CityGeo.size() + " 个城市；点一行立刻切换主题");
        final Dialog[] ref = new Dialog[1];
        final String[] q = {""};
        final String[] prov = {""};

        String[] pv = CityGeo.provinces();
        String[] chips = new String[pv.length + 1];
        chips[0] = "全部";
        for (int i = 0; i < pv.length; i++) chips[i + 1] = pv[i];
        list.filters(chips, 0, new UiList.Filter() {
            public void onFilter(int index) {
                prov[0] = index == 0 ? "" : CityGeo.provinces()[index - 1];
                fillCities(list, q[0], prov[0], ref[0]);
            }
        });
        list.search("搜索城市或省份，例如：重庆、杭州、新疆", new UiList.Query() {
            public void onQuery(String text) {
                q[0] = text;
                fillCities(list, q[0], prov[0], ref[0]);
            }
        });
        fillCities(list, "", "", null);

        Dialog d = UiDialog.show(a, "手动选择城市", list, "取消", null, new UiDialog.Action() {
            public void run(Dialog dd) { }
        }, null, true, true);
        ref[0] = d;
    }

    private void fillCities(UiList list, String query, String province, final Dialog dlg) {
        if (list == null) return;
        list.clearRows();
        String q = query == null ? "" : query.trim();
        String p = province == null ? "" : province.trim();
        List<CityGeo.City> all = q.length() > 0 ? CityGeo.search(q) : CityGeo.search("");
        LocalThemeEngine.Fix cur = LocalThemeEngine.loadFix(a);
        int n = 0;
        String lastProv = null;
        for (int i = 0; i < all.size(); i++) {
            final CityGeo.City c = all.get(i);
            if (p.length() > 0 && !c.province.equals(p)) continue;
            if (lastProv == null || !lastProv.equals(c.province)) {
                lastProv = c.province;
                list.section(c.province);
            }
            boolean sel = c.name.equals(cur.city);
            list.row(c.name, c.province, sel ? "当前" : null, UiTheme.pack().accent,
                    new View.OnClickListener() {
                        public void onClick(View v) {
                            ThemePack tp = LocalThemeEngine.applyManual(a, c.name, c.province, "");
                            if (host != null) host.onThemePack(tp, "已切换为 " + tp.title());
                            try { if (dlg != null && dlg.isShowing()) dlg.dismiss(); } catch (Throwable ignored) { }
                            render();
                        }
                    });
            n++;
            if (n >= 120) break;
        }
        list.showEmpty(q.length() > 0 ? "没有匹配的城市，换个关键词试试" : "该省份还没有收录城市");
        list.footer(n >= 120 ? "结果较多，已显示前 120 个，输入关键词可以缩小范围。" : "未收录的城市会分到所属省份的纹样族。");
    }

    private int dp(float v) {
        return UiTheme.dp(a, v);
    }
}
