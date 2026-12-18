package com.vmb.auto;

import org.json.JSONObject;

import java.util.HashSet;

/**
 * 4.14.95 脚本兼容自检：不联网、不执行网页动作，只把“导入 → 归一 → 导出 → 再导入”跑一遍。
 * 目的是在真机上直接看见哪一类原版脚本还会丢字段，而不是靠人一条条点。
 */
public class SelfTest {

    private static int pass, fail, skip;
    private static final StringBuilder LOG = new StringBuilder();

    public static String runReport() {
        pass = fail = skip = 0;
        LOG.setLength(0);
        long t0 = System.currentTimeMillis();

        section("类型表完整性");
        checkTypeTable();

        section("原版类型名兼容");
        checkOriginalLabels();

        section("原版中文 JSON 导入");
        checkChineseSteps();

        section("导出后再导入（字段不丢）");
        checkRoundTrip();

        section("安全打包三路径");
        checkPack();

        section("全局变量替换");
        checkVars();

        section("窗口标识池");
        checkUaPool();

        section("书签/历史字段净化");
        checkListCodec();

        section("设置键位完整性");
        checkSettings();

        section("窗口结构一致性");
        checkWindowStore();

        section("定位链路（4.21）");
        checkLocate();

        long ms = System.currentTimeMillis() - t0;
        StringBuilder head = new StringBuilder();
        head.append("自动浏览器 Pro 脚本兼容自检\n");
        head.append("通过 ").append(pass).append(" · 失败 ").append(fail)
                .append(" · 跳过 ").append(skip).append(" · 用时 ").append(ms).append(" ms\n");
        head.append(fail == 0 ? "结论：ALL PASS\n" : "结论：有 " + fail + " 项失败，下面标 FAIL 的就是要修的地方\n");
        head.append("--------------------------------\n");
        return head.append(LOG).toString();
    }

    public static int failCount() { return fail; }

    private static void section(String name) {
        LOG.append("\n[").append(name).append("]\n");
    }

    private static void ok(String name) { pass++; LOG.append("PASS  ").append(name).append('\n'); }

    private static void no(String name, String why) {
        fail++;
        LOG.append("FAIL  ").append(name);
        if (why != null && why.length() > 0) LOG.append("  → ").append(why);
        LOG.append('\n');
    }

    private static void sk(String name, String why) {
        skip++;
        LOG.append("SKIP  ").append(name);
        if (why != null && why.length() > 0) LOG.append("  → ").append(why);
        LOG.append('\n');
    }

    /** 定位完整版：离线城市库、最近邻反查、省份归属、纹样族覆盖，逐项在设备上真跑一遍。 */
    private static void checkLocate() {
        int n = com.vmb.auto.ui.CityGeo.size();
        if (n >= 300) ok("离线城市库 " + n + " 条"); else no("离线城市库条数", "只有 " + n + " 条，不足 300");

        double[][] pts = {
                {39.9042, 116.4074, 0}, // 北京
                {31.2304, 121.4737, 0}, // 上海
                {29.5630, 106.5505, 0}, // 重庆
                {30.5728, 104.0668, 0}, // 成都
                {43.8256, 87.6168, 0},  // 乌鲁木齐
                {29.6520, 91.1721, 0},  // 拉萨
                {18.2528, 109.5119, 0}, // 三亚
                {45.8038, 126.5349, 0}  // 哈尔滨
        };
        String[] want = {"北京", "上海", "重庆", "成都", "乌鲁木齐", "拉萨", "三亚", "哈尔滨"};
        for (int i = 0; i < pts.length; i++) {
            com.vmb.auto.ui.CityGeo.City c = com.vmb.auto.ui.CityGeo.nearest(pts[i][0], pts[i][1]);
            if (c == null) no("最近邻反查 " + want[i], "返回空");
            else if (!want[i].equals(c.name)) no("最近邻反查 " + want[i], "返回了 " + c.name);
            else if (com.vmb.auto.ui.CityGeo.nearestKm(pts[i][0], pts[i][1]) > 30d)
                no("最近邻距离 " + want[i], "超过 30 公里");
            else ok("最近邻反查 " + want[i] + "（" + Math.round(com.vmb.auto.ui.CityGeo.nearestKm(pts[i][0], pts[i][1])) + " km）");
        }

        if ("重庆".equals(com.vmb.auto.ui.CityGeo.provinceOf("重庆市"))) ok("省份归属：重庆");
        else no("省份归属：重庆", "返回 " + com.vmb.auto.ui.CityGeo.provinceOf("重庆市"));

        int pv = com.vmb.auto.ui.CityGeo.provinces().length;
        if (pv >= 34) ok("省级行政区覆盖 " + pv + " 个"); else no("省级行政区覆盖", "只有 " + pv + " 个");

        com.vmb.auto.ui.ThemePack t = com.vmb.auto.ui.ThemePack.forCity("杭州", "浙江", "西湖");
        if ("water".equals(t.family)) ok("城市纹样族：杭州 → 江南"); else no("城市纹样族：杭州", "给到了 " + t.family);
        if (t.title().contains("西湖")) ok("区县进标题：" + t.title()); else no("区县进标题", t.title());

        com.vmb.auto.ui.ThemePack a1 = com.vmb.auto.ui.ThemePack.forCity("苏州", "江苏", "");
        com.vmb.auto.ui.ThemePack a2 = com.vmb.auto.ui.ThemePack.forCity("苏州", "江苏", "");
        if (a1.accent == a2.accent) ok("同城主题色稳定"); else no("同城主题色稳定", "两次结果不同");
        com.vmb.auto.ui.ThemePack b1 = com.vmb.auto.ui.ThemePack.forCity("无锡", "江苏", "");
        if (b1.accent != a1.accent) ok("同族不同城有区分"); else no("同族不同城有区分", "苏州与无锡主色完全相同");

        if (com.vmb.auto.ui.ThemePack.familyCount() >= 15) ok("纹样族 " + com.vmb.auto.ui.ThemePack.familyCount() + " 个");
        else no("纹样族数量", "" + com.vmb.auto.ui.ThemePack.familyCount());

        com.vmb.auto.ui.LocalThemeEngine.Fix f = new com.vmb.auto.ui.LocalThemeEngine.Fix();
        f.city = "重庆"; f.province = "重庆"; f.acc = 35f; f.source = "gps"; f.time = System.currentTimeMillis();
        if (f.valid() && "35 米".equals(f.accText()) && f.fresh()) ok("定位结果展示字段");
        else no("定位结果展示字段", f.accText() + " / fresh=" + f.fresh());
    }

    private static void checkTypeTable() {
        HashSet<String> types = new HashSet<String>();
        HashSet<String> labels = new HashSet<String>();
        for (int i = 0; i < ScriptStore.TYPES.length; i++) {
            String t = ScriptStore.TYPES[i];
            if (!types.add(t)) no("类型 key 唯一：" + t, "重复定义");
            String lb = ScriptStore.labelOf(t);
            if (lb.startsWith("未识别")) no("类型有显示名：" + t, lb);
            if (!labels.add(lb)) no("类型显示名唯一：" + lb, "两个类型同名");
            if (ScriptStore.infoOf(t).length() == 0) no("类型有说明：" + t, "infoOf 为空");
        }
        ok("共 " + ScriptStore.TYPES.length + " 类，key / 显示名 / 说明均齐全且唯一");

        String[] ek = StepDialog.typeKeys();
        if (ek.length != ScriptStore.TYPES.length) {
            no("编辑器类型数量", "编辑器 " + ek.length + " 项，类型表 " + ScriptStore.TYPES.length + " 项（多了重复项）");
        } else {
            HashSet<String> ekeys = new HashSet<String>();
            boolean dup = false;
            for (int i = 0; i < ek.length; i++) if (!ekeys.add(ek[i])) dup = true;
            if (dup) no("编辑器类型不重复", "typeKeys 里存在重复 key");
            else ok("编辑器 " + ek.length + " 项与类型表一一对应，无重复");
        }
    }

    private static void checkOriginalLabels() {
        String[][] cases = {
                { "点击文字", ScriptStore.T_CLICK_TEXT },
                { "输入框提交", ScriptStore.T_SUBMIT },
                { "刷新网页", ScriptStore.T_RELOAD },
                { "进入网址", ScriptStore.T_GOTO },
                { "执行本地脚本集", ScriptStore.T_RUN_LOCAL },
                { "脚本替换", ScriptStore.T_CHANGE_SCRIPT },
                { "执行插件", ScriptStore.T_RUN_PLUGIN },
                { "逻辑脚本-出现文字", ScriptStore.T_LOGIC_TEXT },
                { "逻辑脚本-时间对比", ScriptStore.T_LOGIC_TIME },
                { "逻辑脚本-固定时间", ScriptStore.T_LOGIC_TIME },
                { "逻辑脚本-数值对比", ScriptStore.T_LOGIC_NUM },
                { "验证码图片识别", ScriptStore.T_CAPTCHA },
                { "数值对比", ScriptStore.T_COMPARE_NUM },
                { "网页文字替换", ScriptStore.T_TEXT_REPLACE },
                { "脚本暂停", ScriptStore.T_PAUSE },
                { "脚本停止", ScriptStore.T_STOP },
                { "新建窗口并执行脚本", ScriptStore.T_NEW_WINDOW },
                { "延时脚本", ScriptStore.T_SLEEP },
                { "网页后退", ScriptStore.T_BACK },
                { "网页前进", ScriptStore.T_FORWARD },
                { "点击图片", ScriptStore.T_CLICK_IMAGE },
                { "脚本说明", ScriptStore.T_SCRIPT_INFO },
                { "通知栏提醒", ScriptStore.T_NOTICE },
                { "控制脚本开关", ScriptStore.T_CONTROL },
                { "重置限制次数", ScriptStore.T_RESET_LIMIT },
                { "次数重置", ScriptStore.T_RESET_LIMIT },
                { "执行JSP脚本", ScriptStore.T_JS },
                { "全局变量", ScriptStore.T_BASE }
        };
        int good = 0;
        for (int i = 0; i < cases.length; i++) {
            String got = ScriptStore.normalizeType(cases[i][0]);
            if (cases[i][1].equals(got)) good++;
            else no("原版类型名：" + cases[i][0], "期望 " + cases[i][1] + "，实际 " + got);
        }
        if (good == cases.length) ok("原版 " + cases.length + " 个中文类型名全部认对");
        sk("加密脚本 / 网页源码替换", "原版 dex 被加固，缺真实字段样本，本版不猜测实现");
    }

    private static class Case {
        String name;
        JSONObject step = new JSONObject();
        String type;
        String key;
        String value;
        java.util.LinkedHashMap<String, String> expects = new java.util.LinkedHashMap<String, String>();
        java.util.ArrayList<String> mustExports = new java.util.ArrayList<String>();

        Case(String name, String type, String key, String value, String... kv) {
            this.name = name;
            this.type = type;
            this.key = key;
            this.value = value;
            try {
                step.put("脚本类型", name);
                for (int i = 0; i + 1 < kv.length; i += 2) step.put(kv[i], kv[i + 1]);
            } catch (Exception ignored) { }
        }

        Case expect(String k, String v) { expects.put(k, v); return this; }
        Case must(String... ks) { for (int i = 0; i < ks.length; i++) mustExports.add(ks[i]); return this; }
    }

    private static Case[] cases() {
        return new Case[] {
                new Case("点击文字", ScriptStore.T_CLICK_TEXT, "text_clicked", "立即领取",
                        "点击文字", "立即领取", "完全匹配点击", "是", "多个筛选", "2",
                        "执行延迟", "120", "时间单位", "毫秒", "出现文字", "结果",
                        "在...之后", "开始", "在...之前", "结束")
                        .expect("exact", "true").expect("index", "2").expect("delay", "120")
                        .expect("wait", "结果").expect("before", "开始").expect("after", "结束")
                        .must("点击文字", "完全匹配点击", "多个筛选", "在...之后", "在...之前", "出现文字"),
                new Case("输入框提交", ScriptStore.T_SUBMIT, "but_str", "提交",
                        "输入框1", "13800138000", "输入框2", "", "输入框3", "abc",
                        "按钮文字", "提交", "多个筛选", "1", "输入为正则", "是", "输入空以当前值提交", "是")
                        .expect("inputlist", "13800138000\n\nabc").expect("index", "1")
                        .expect("regex", "true").expect("keep", "true")
                        .must("输入框1", "输入框3", "按钮文字", "输入为正则", "输入空以当前值提交", "多个筛选"),
                new Case("刷新网页", ScriptStore.T_RELOAD, "type", ScriptStore.T_RELOAD),
                new Case("进入网址", ScriptStore.T_GOTO, "enter_site", "https://example.com/a",
                        "网址", "https://example.com/a"),
                new Case("执行本地脚本集", ScriptStore.T_RUN_LOCAL, "script_name", "登录.zds",
                        "脚本名称", "登录.zds"),
                new Case("脚本替换", ScriptStore.T_CHANGE_SCRIPT, "script_name", "主流程.zds",
                        "脚本名称", "主流程.zds"),
                new Case("执行插件", ScriptStore.T_RUN_PLUGIN, "plugin", "打码插件",
                        "插件名", "打码插件"),
                new Case("逻辑脚本-出现文字", ScriptStore.T_LOGIC_TEXT, "text_appear", "已登录",
                        "出现文字", "已登录", "出现后执行", "成功.zds", "未出现后执行", "重登.zds",
                        "在...之后", "欢迎", "在...之前", "退出")
                        .expect("before", "欢迎").expect("after", "退出")
                        .must("出现文字", "在...之后", "在...之前", "出现后执行", "未出现后执行"),
                new Case("逻辑脚本-时间对比", ScriptStore.T_LOGIC_TIME, "set_time", "08:30:00",
                        "设定时间", "08:30:00", "到时间后执行", "开始.zds", "未到时间后执行", "等待.zds")
                        .must("设定时间", "到时间后执行", "未到时间后执行"),
                new Case("逻辑脚本-数值对比", ScriptStore.T_LOGIC_NUM, "compare_num_judge", "5",
                        "数值判断", "大于|5", "多个筛选", "3", "成立则执行", "买.zds",
                        "不成立则执行", "等.zds", "在...之后", "价格", "在...之前", "元")
                        .expect("compare_num_judge_pos", "2").expect("appear_num", "3")
                        .expect("before", "价格").expect("after", "元")
                        .must("数值判断", "数值判断方式", "多个筛选", "在...之后", "在...之前"),
                new Case("验证码图片识别", ScriptStore.T_CAPTCHA, "appear_num_input", "2",
                        "多个筛选", "1", "输入框多个筛选", "2",
                        "输入框在...之后", "验证码", "输入框在...之前", "提交")
                        .expect("in_behind", "验证码").expect("in_before", "提交")
                        .must("多个筛选", "输入框多个筛选", "输入框在...之后", "输入框在...之前"),
                new Case("数值对比", ScriptStore.T_COMPARE_NUM, "compare_num_judge", "10",
                        "数值判断", "小于:10", "点击文字", "库存充足", "多个筛选", "1",
                        "在...之后", "库存")
                        .expect("compare_num_judge_pos", "0").expect("before", "库存")
                        .must("数值判断", "数值判断方式", "点击文字", "多个筛选", "在...之后"),
                new Case("网页文字替换", ScriptStore.T_TEXT_REPLACE, "change_to", "已结束",
                        "原文字", "进行中", "替换为", "已结束", "多个筛选", "0")
                        .expect("appear_num", "0")
                        .must("原文字", "替换为", "多个筛选"),
                new Case("脚本暂停", ScriptStore.T_PAUSE, "finish_notice", "true",
                        "执行完成提醒", "是").expect("finish_notice", "true"),
                new Case("脚本停止", ScriptStore.T_STOP, "type", ScriptStore.T_STOP),
                new Case("新建窗口并执行脚本", ScriptStore.T_NEW_WINDOW, "bund_script", "子脚本.zds",
                        "网址", "https://example.com", "窗口名称", "小号A", "绑定脚本", "子脚本.zds",
                        "绑定后立即执行", "是", "窗口代理", "127.0.0.1:7890")
                        .expect("run_now", "true").expect("window_proxy", "127.0.0.1:7890")
                        .must("网址", "窗口名称", "绑定脚本", "绑定后立即执行", "窗口代理"),
                new Case("延时脚本", ScriptStore.T_SLEEP, "delay", "2000", "执行延迟", "2", "时间单位", "秒")
                        .must("执行延迟", "时间单位"),
                new Case("网页后退", ScriptStore.T_BACK, "type", ScriptStore.T_BACK),
                new Case("网页前进", ScriptStore.T_FORWARD, "type", ScriptStore.T_FORWARD),
                new Case("点击图片", ScriptStore.T_CLICK_IMAGE, "appear_num", "3",
                        "多个筛选", "3", "在...之后", "图库").expect("before", "图库")
                        .must("多个筛选", "在...之后"),
                new Case("脚本说明", ScriptStore.T_SCRIPT_INFO, "info", "每天 8 点跑",
                        "说明", "每天 8 点跑"),
                new Case("通知栏提醒", ScriptStore.T_NOTICE, "content", "任务完成",
                        "提醒内容", "任务完成"),
                new Case("控制脚本开关", ScriptStore.T_CONTROL, "fix_to", "1",
                        "脚本序号", "2 5", "更改为", "1")
                        .expect("script_sn", "2 5").must("脚本序号", "更改为"),
                new Case("重置限制次数", ScriptStore.T_RESET_LIMIT, "type", ScriptStore.T_RESET_LIMIT),
                new Case("执行JavaScript", ScriptStore.T_JS, "code", "AB.toast('ok')",
                        "代码", "AB.toast('ok')"),
                new Case("随机延时", ScriptStore.T_RAND_SLEEP, "max_ms", "3000",
                        "最短", "500", "最长", "3000"),
                new Case("关闭当前窗口", ScriptStore.T_CLOSE_WIN, "type", ScriptStore.T_CLOSE_WIN),
                new Case("复制文字到剪贴板", ScriptStore.T_CLIP, "content", "卡号123",
                        "内容", "卡号123"),
                new Case("设置全局变量", ScriptStore.T_BASE, "param", "账号=abc",
                        "参数", "账号=abc"),
                new Case("等待文字出现", ScriptStore.T_WAIT_TEXT, "param", "加载完成",
                        "等待文字", "加载完成")
        };
    }

    private static String fieldStr(JSONObject s, String k) {
        if (!s.has(k)) return "";
        Object v = s.opt(k);
        if (v == null) return "";
        if (v instanceof Boolean) return String.valueOf(((Boolean) v).booleanValue());
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            if (Math.abs(d - Math.rint(d)) < 1e-9) return String.valueOf((long) d);
            return String.valueOf(d);
        }
        return String.valueOf(v);
    }

    private static void checkChineseSteps() {
        Case[] cs = cases();
        int good = 0;
        for (int i = 0; i < cs.length; i++) {
            Case c = cs[i];
            String why = null;
            try {
                JSONObject s = new JSONObject(c.step.toString());
                ScriptStore.normalizeStep(s);
                if (!c.type.equals(s.optString("type"))) why = "类型变成 " + s.optString("type");
                if (why == null && !c.key.equals("type") && !c.expects.containsKey(c.key)) {
                    if (fieldStr(s, c.key).length() == 0) why = "字段 " + c.key + " 为空";
                }
                if (why == null) {
                    for (java.util.Map.Entry<String, String> e : c.expects.entrySet()) {
                        String got = fieldStr(s, e.getKey());
                        if (!e.getValue().equals(got)) {
                            why = e.getKey() + " 应为「" + e.getValue() + "」，实际「" + got + "」";
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                why = e.toString();
            }
            if (why == null) { good++; ok(c.name); }
            else no(c.name, why);
        }
        if (good == cs.length) LOG.append("—— 中文步骤 ").append(cs.length).append(" 类全部字段到位\n");
    }

    private static void checkRoundTrip() {
        Case[] cs = cases();
        int good = 0;
        for (int i = 0; i < cs.length; i++) {
            Case c = cs[i];
            if (ScriptStore.T_BASE.equals(c.type)) { sk(c.name + " 导出回环", "原版无此类型，属本版扩展"); continue; }
            String why = null;
            try {
                JSONObject s = new JSONObject(c.step.toString());
                ScriptStore.normalizeStep(s);
                String line = ScriptStore.stepToOriginal(s).toString();
                JSONObject back = new JSONObject(line);
                ScriptStore.normalizeStep(back);
                if (!c.type.equals(back.optString("type"))) why = "回环后类型 " + back.optString("type");
                if (why == null && !c.key.equals("type") && back.optString(c.key, "").length() == 0) {
                    why = "回环后 " + c.key + " 丢失，导出为 " + line;
                }
                if (why == null) {
                    for (int k = 0; k < c.mustExports.size(); k++) {
                        String mk = c.mustExports.get(k);
                        if (fieldStr(back, mk).length() == 0) { why = "回环后导出字段「" + mk + "」丢失：" + line; break; }
                    }
                }
                if (why == null) {
                    for (java.util.Map.Entry<String, String> e : c.expects.entrySet()) {
                        String got = fieldStr(back, e.getKey());
                        if (!e.getValue().equals(got)) { why = "回环后 " + e.getKey() + " 应为「" + e.getValue() + "」，实际「" + got + "」：" + line; break; }
                    }
                }
            } catch (Exception e) {
                why = e.toString();
            }
            if (why == null) { good++; ok(c.name + " 导出回环"); }
            else no(c.name + " 导出回环", why);
        }
        if (good > 0) LOG.append("—— 回环通过 ").append(good).append(" 类\n");
    }

    private static void checkPack() {
        String body = "{\"steps\":[]}";
        String packed = ScriptStore.wrapPack(body);
        if (body.equals(ScriptStore.unwrapPack(packed))) ok("正常包可解");
        else no("正常包可解", "解出来不是原文");

        String bad = packed.replace("#SHA256:", "#SHA256:0");
        if (ScriptStore.unwrapPack(bad) == null) ok("篡改包被拒绝");
        else no("篡改包被拒绝", "校验失败却返回了内容");

        if (body.equals(ScriptStore.unwrapPack(body))) ok("明文包原样通过");
        else no("明文包原样通过", "明文被改动");
    }

    private static void checkUaPool() {
        int size = MainActivity.windowUaPoolSize();
        int dup = MainActivity.windowUaDuplicateCount();
        if (size >= 180) ok("窗口标识池数量：" + size);
        else no("窗口标识池数量", "只有 " + size + " 个，低于基线 180");
        if (dup == 0) ok("窗口标识池无重复");
        else no("窗口标识池无重复", "有 " + dup + " 个重复 UA");
        int allDup = MainActivity.allUaDuplicateCount();
        if (allDup == 0) ok("全表标识无重复别名");
        else no("全表标识无重复别名", "整张表还有 " + allDup + " 条完全相同的 UA");
    }

    private static void checkListCodec() {
        String title = ListCodec.clean("标题|A\n第二行");
        java.util.ArrayList<String[]> one = new java.util.ArrayList<String[]>();
        one.add(new String[] { title, "https://example.com/a?b=1", "2026-01-01" });
        String raw = ListCodec.join(one);
        java.util.ArrayList<String[]> two = ListCodec.parse(raw);
        if (two.size() == 1) ok("标题含竖线/换行仍是一条记录");
        else no("标题含竖线/换行仍是一条记录", "被拆成了 " + two.size() + " 条");
        if (two.size() == 1 && "标题｜A 第二行".equals(two.get(0)[0])
                && "https://example.com/a?b=1".equals(two.get(0)[1])) {
            ok("字段净化保留网址与三列结构");
        } else {
            no("字段净化保留网址与三列结构", two.size() == 0 ? "空" : two.get(0)[0] + " / " + two.get(0)[1]);
        }
    }


    /** 4.15.0：窗口结构只走 WindowStore；wid 必须跟窗口走，不能跟下标走 */
    private static void checkWindowStore() {
        WindowStore st = new WindowStore();
        st.add("https://a.example/1", "A", "UA-A", false, false, new WinCookieJar(), false);
        st.add("https://b.example/2", "B", "UA-B", true, true, new WinCookieJar(), true);
        st.add("https://c.example/3", "C", "UA-C", false, false, new WinCookieJar(), false);
        if (st.inconsistency().length() == 0) ok("新增三窗后 8 组字段长度一致");
        else no("新增三窗后 8 组字段长度一致", st.inconsistency());

        long wa = st.widAt(0), wb = st.widAt(1), wc = st.widAt(2);
        if (wa > 0 && wb > 0 && wc > 0 && wa != wb && wb != wc && wa != wc) ok("三个窗口 wid 唯一");
        else no("三个窗口 wid 唯一", wa + " / " + wb + " / " + wc);

        java.util.ArrayList<Integer> ord = new java.util.ArrayList<Integer>();
        ord.add(Integer.valueOf(2)); ord.add(Integer.valueOf(1)); ord.add(Integer.valueOf(0));
        st.sortByOrder(ord);
        if ("https://c.example/3".equals(st.urls.get(0)) && st.widAt(0) == wc
                && "https://b.example/2".equals(st.urls.get(1)) && st.widAt(1) == wb
                && "https://a.example/1".equals(st.urls.get(2)) && st.widAt(2) == wa) {
            ok("排序后 wid 跟窗口走");
        } else {
            no("排序后 wid 跟窗口走", st.urls.toString());
        }

        long removed = st.removeAt(1);
        if (removed == wb && st.size() == 2 && st.indexOfWid(wb) < 0
                && st.widAt(0) == wc && st.widAt(1) == wa) ok("删除中间窗后其余 wid 不变");
        else no("删除中间窗后其余 wid 不变", "removed=" + removed + " size=" + st.size());

        st.keepOnly(1);
        if (st.size() == 1 && "https://a.example/1".equals(st.urls.get(0)) && st.widAt(0) == wa
                && st.inconsistency().length() == 0) ok("只保留当前窗后字段与 wid 完整");
        else no("只保留当前窗后字段与 wid 完整", st.inconsistency());

        st.ensure();
        if (st.inconsistency().length() == 0 && st.wids.size() == 1) ok("ensure 不会制造额外槽位");
        else no("ensure 不会制造额外槽位", st.inconsistency());

        /* 复现旧 bug 的核心：关中间窗/排序后，运行上下文还能不能找到原窗口 */
        WindowStore life = new WindowStore();
        life.add("https://a/", "A", "", false, false, new WinCookieJar(), false);
        life.add("https://b/", "B", "", false, false, new WinCookieJar(), false);
        life.add("https://c/", "C", "", false, false, new WinCookieJar(), false);
        long la = life.widAt(0), lb = life.widAt(1), lc = life.widAt(2);
        java.util.LinkedHashMap<Long, String> ctx = new java.util.LinkedHashMap<Long, String>();
        ctx.put(Long.valueOf(la), "https://a/");
        ctx.put(Long.valueOf(lb), "https://b/");
        ctx.put(Long.valueOf(lc), "https://c/");
        long gone = life.removeAt(1);
        ctx.remove(Long.valueOf(gone));
        boolean okLife = true;
        for (java.util.Map.Entry<Long, String> e : ctx.entrySet()) {
            int at = life.indexOfWid(e.getKey().longValue());
            if (at < 0 || !e.getValue().equals(life.urls.get(at))) okLife = false;
        }
        if (okLife) ok("关中间窗后上下文仍指向原窗口");
        else no("关中间窗后上下文仍指向原窗口", "wid 与窗口对不上");

        java.util.ArrayList<Integer> rev = new java.util.ArrayList<Integer>();
        rev.add(Integer.valueOf(1)); rev.add(Integer.valueOf(0));
        life.sortByOrder(rev);
        boolean okSort = true;
        for (java.util.Map.Entry<Long, String> e : ctx.entrySet()) {
            int at = life.indexOfWid(e.getKey().longValue());
            if (at < 0 || !e.getValue().equals(life.urls.get(at))) okSort = false;
        }
        if (okSort) ok("排序后上下文仍指向原窗口");
        else no("排序后上下文仍指向原窗口", "wid 与窗口对不上");

        /* 4.15.1：多个窗口同 URL（例如都停在首页）时，当前窗口不能再靠 URL 认；
           必须靠 wid 找回，否则排序后会把当前窗切到另一个同 URL 的窗口。 */
        WindowStore same = new WindowStore();
        same.add("https://home/", "H1", "UA-1", false, false, new WinCookieJar(), false);
        same.add("https://home/", "H2", "UA-2", false, false, new WinCookieJar(), false);
        same.add("https://home/", "H3", "UA-3", false, false, new WinCookieJar(), false);
        long current = same.widAt(1);
        java.util.ArrayList<Integer> mix = new java.util.ArrayList<Integer>();
        mix.add(Integer.valueOf(2)); mix.add(Integer.valueOf(0)); mix.add(Integer.valueOf(1));
        same.sortByOrder(mix);
        int restored = same.indexOfWid(current);
        if (restored == 2 && "H2".equals(same.titles.get(restored))) ok("同URL多窗排序后当前窗仍按wid找回");
        else no("同URL多窗排序后当前窗仍按wid找回", "index=" + restored + " titles=" + same.titles);
    }

    private static void checkSettings() {
        int n = MainActivity.settingsCount();
        int dup = MainActivity.settingsDuplicateCount();
        if (n >= 40) ok("设置项数量：" + n);
        else no("设置项数量", "只有 " + n + " 项，低于 40 项基线");
        if (dup == 0) ok("设置键位无重复");
        else no("设置键位无重复", "有 " + dup + " 个重复 key");
    }

    private static void checkVars() throws RuntimeException {
        try {
            JSONObject vars = new JSONObject();
            vars.put("账号", "abc");
            vars.put("密码", "123");
            JSONObject step = new JSONObject();
            step.put("text_clicked", "登录{{账号}}");
            step.put("content", "${密码}");
            JSONObject out = ScriptStore.applyVars(step, vars);
            if ("登录abc".equals(out.optString("text_clicked")) && "123".equals(out.optString("content"))) {
                ok("{{名字}} 与 ${名字} 都替换");
            } else {
                no("全局变量替换", out.toString());
            }
            if ("登录{{账号}}".equals(step.optString("text_clicked"))) ok("替换不改原步骤");
            else no("替换不改原步骤", "原步骤被写死成 " + step.optString("text_clicked"));
        } catch (Exception e) {
            no("全局变量替换", e.toString());
        }
    }
}
