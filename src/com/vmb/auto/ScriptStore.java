package com.vmb.auto;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.security.MessageDigest;

/** 脚本集（步骤列表）+ 全局设置 */
public class ScriptStore {

    private static final String PREF = "ab_script";

    public static final String T_CLICK_TEXT = "click_text";
    public static final String T_SUBMIT = "submit";
    public static final String T_RELOAD = "reload";
    public static final String T_GOTO = "goto";
    public static final String T_RUN_LOCAL = "run_local";
    public static final String T_CHANGE_SCRIPT = "change_script";
    public static final String T_RUN_PLUGIN = "run_plugin";
    public static final String T_LOGIC_TEXT = "logic_text";
    public static final String T_LOGIC_TIME = "logic_time";
    public static final String T_LOGIC_NUM = "logic_num";
    public static final String T_CAPTCHA = "captcha";
    public static final String T_COMPARE_NUM = "compare_num";
    public static final String T_TEXT_REPLACE = "text_replace";
    public static final String T_PAUSE = "pause";
    public static final String T_STOP = "stop";
    public static final String T_NEW_WINDOW = "new_window";
    public static final String T_SLEEP = "sleep";
    public static final String T_BACK = "back";
    public static final String T_FORWARD = "forward";
    public static final String T_CLICK_IMAGE = "click_image";
    public static final String T_SCRIPT_INFO = "script_info";
    public static final String T_NOTICE = "notice";
    public static final String T_CONTROL = "control";
    public static final String T_RESET_LIMIT = "reset_limit";
    public static final String T_JS = "js";
    /** 等待页面出现指定文字：Js 里本来就有执行分支，4.14.92 补回类型表，不再是“未识别” */
    public static final String T_WAIT_TEXT = "wait_text";
    public static final String T_RAND_SLEEP = "rand_sleep";
    public static final String T_CLOSE_WIN = "close_win";
    public static final String T_CLIP = "clip";
    /** 原版 type_base：在脚本中途写全局变量，格式 param 每行「名字=值」 */
    public static final String T_BASE = "base";

    /** 与原版「脚本类型」顺序一致 */
    public static final String[] TYPES = {
            T_CLICK_TEXT, T_SUBMIT, T_RELOAD, T_GOTO, T_RUN_LOCAL, T_CHANGE_SCRIPT, T_RUN_PLUGIN,
            T_LOGIC_TEXT, T_LOGIC_TIME, T_LOGIC_NUM, T_CAPTCHA, T_COMPARE_NUM, T_TEXT_REPLACE,
            T_PAUSE, T_STOP, T_NEW_WINDOW, T_SLEEP, T_BACK, T_FORWARD, T_CLICK_IMAGE,
            T_SCRIPT_INFO, T_NOTICE, T_CONTROL, T_RESET_LIMIT,
            T_JS, T_RAND_SLEEP, T_CLOSE_WIN, T_CLIP, T_BASE, T_WAIT_TEXT
    };

    public static final String[] TYPE_LABELS = {
            "点击文字", "输入框提交", "刷新网页", "进入网址", "执行本地脚本集", "脚本替换", "执行插件",
            "逻辑脚本-出现文字", "逻辑脚本-时间对比", "逻辑脚本-数值对比", "验证码图片识别", "数值对比",
            "网页文字替换", "脚本暂停", "脚本停止", "新建窗口并执行脚本", "延时脚本", "网页后退",
            "网页前进", "点击图片", "脚本说明", "通知栏提醒", "控制脚本开关", "重置限制次数",
            "执行JavaScript", "随机延时", "关闭当前窗口", "复制文字到剪贴板", "设置全局变量", "等待文字出现"
    };

    private static final String[] INFOS = {
            "*使用这个脚本来点击网页中的文字链接（注:只能点击普通文字链接，按钮类型的可能需要输入框提交脚本才能点击）",
            "*使用这个脚本来提交页面中的表单",
            "*重新加载当前网页",
            "*在脚本里跳到指定网址",
            "*执行已保存的另一个脚本集",
            "*把当前脚本集替换为另一个脚本集",
            "*调用插件执行动作",
            "*判断页面上是否出现某段文字，出现才继续",
            "*按设定的时间点判断是否继续",
            "*判断页面上的数值大小，按结果走不同分支",
            "*识别页面上的验证码图片并填入输入框",
            "*按页面上数值的大小关系去点击文字",
            "*把页面上的文字替换成别的文字",
            "*暂停正在运行的脚本",
            "*停止正在运行的脚本",
            "*新建一个窗口并在里面执行脚本",
            "*单纯等待一段时间后继续",
            "*网页后退一页",
            "*网页前进一页",
            "*按图片位置点击页面（适合图片按钮）",
            "*写一段脚本说明，仅作备注用",
            "*执行到这一步时发一条通知栏提醒",
            "*打开或关闭指定序号的脚本",
            "*把脚本的限制次数清零",
            "*在页面里执行一段 JavaScript（可用 AB.xxx 接口）",
            "*在设定的最短/最长毫秒之间随机等一会儿",
            "*关掉当前这个窗口，切到剩下的窗口",
            "*把一段文字放进系统剪贴板",
            "*在脚本中途写入全局变量，参数每行「名字=值」，后续步骤用 {{名字}} 或 ${名字} 引用",
            "*等页面上出现指定文字后再继续，最多等 20 秒"
    };

    public static String infoOf(String type) {
        for (int i = 0; i < TYPES.length; i++) if (TYPES[i].equals(type)) return INFOS[i];
        return "";
    }

    /** 档位：0=简易 1=普通 2=高级（与原版「简易/普通/高级」对应） */
    public static final String[] LEVELS = { "简易", "普通", "高级" };

    public static String levelLabel(int lv) {
        if (lv < 0 || lv >= LEVELS.length) lv = 1;
        return LEVELS[lv];
    }

    public static String labelOf(String type) {
        for (int i = 0; i < TYPES.length; i++) if (TYPES[i].equals(type)) return TYPE_LABELS[i];
        if (type != null) {
            String v = type.trim();
            if (v.length() > 0) return "未识别（" + v + "）";
        }
        return "未识别";
    }

    public static boolean isKnownType(String t) {
        if (t == null) return false;
        for (int i = 0; i < TYPES.length; i++) if (TYPES[i].equals(t)) return true;
        return false;
    }

    /** 把别人脚本里的类型写法（英文别名 / 中文标签）归一到本 App 的类型 key */
    public static String normalizeType(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.length() == 0) return "";
        for (int i = 0; i < TYPES.length; i++) if (TYPES[i].equalsIgnoreCase(t)) return TYPES[i];
        for (int i = 0; i < TYPE_LABELS.length; i++) if (TYPE_LABELS[i].equals(t)) return TYPES[i];
        /* 原版 strings.xml 里真实存在、但与本版显示名不同的类型名 */
        if (t.equals("执行JSP脚本")) return T_JS;
        if (t.equals("次数重置")) return T_RESET_LIMIT;
        if (t.equals("逻辑脚本-固定时间")) return T_LOGIC_TIME;
        String a = aliasOf(t.toLowerCase());
        if (a != null) return a;
        String uniq = null;
        for (int i = 0; i < TYPE_LABELS.length; i++) {
            if (t.length() >= 2 && TYPE_LABELS[i].contains(t)) {
                if (uniq != null) return t;
                uniq = TYPES[i];
            }
        }
        return uniq == null ? t : uniq;
    }

    private static String aliasOf(String l) {
        if (l.equals("click") || l.equals("tap") || l.equals("clicktext") || l.equals("点击")) return T_CLICK_TEXT;
        if (l.equals("submit") || l.equals("input") || l.equals("输入")) return T_SUBMIT;
        if (l.equals("reload") || l.equals("refresh") || l.equals("刷新")) return T_RELOAD;
        if (l.equals("goto") || l.equals("url") || l.equals("open") || l.equals("进入网址")) return T_GOTO;
        if (l.equals("sleep") || l.equals("delay") || l.equals("wait") || l.equals("延时")) return T_SLEEP;
        if (l.equals("rand_sleep") || l.equals("random") || l.equals("随机延时")) return T_RAND_SLEEP;
        if (l.equals("back") || l.equals("后退")) return T_BACK;
        if (l.equals("forward") || l.equals("前进")) return T_FORWARD;
        if (l.equals("js") || l.equals("javascript") || l.equals("script")) return T_JS;
        if (l.equals("stop") || l.equals("停止")) return T_STOP;
        if (l.equals("pause") || l.equals("暂停")) return T_PAUSE;
        if (l.equals("notice") || l.equals("notify") || l.equals("通知")) return T_NOTICE;
        if (l.equals("clip") || l.equals("copy") || l.equals("复制")) return T_CLIP;
        if (l.equals("click_image") || l.equals("image") || l.equals("点击图片")) return T_CLICK_IMAGE;
        if (l.equals("new_window") || l.equals("newwindow") || l.equals("新建窗口")) return T_NEW_WINDOW;
        if (l.equals("close_win") || l.equals("close") || l.equals("关闭窗口")) return T_CLOSE_WIN;
        if (l.equals("run_local") || l.equals("run_script") || l.equals("执行本地脚本集")) return T_RUN_LOCAL;
        if (l.equals("change_script") || l.equals("脚本替换")) return T_CHANGE_SCRIPT;
        if (l.equals("run_plugin") || l.equals("plugin") || l.equals("执行插件")) return T_RUN_PLUGIN;
        if (l.equals("script_info") || l.equals("info") || l.equals("说明")) return T_SCRIPT_INFO;
        if (l.equals("captcha") || l.equals("验证码")) return T_CAPTCHA;
        if (l.equals("text_replace") || l.equals("replace") || l.equals("文字替换")) return T_TEXT_REPLACE;
        if (l.equals("control") || l.equals("控制")) return T_CONTROL;
        if (l.equals("reset_limit") || l.equals("重置")) return T_RESET_LIMIT;
        if (l.equals("logic_text")) return T_LOGIC_TEXT;
        if (l.equals("logic_time")) return T_LOGIC_TIME;
        if (l.equals("logic_num")) return T_LOGIC_NUM;
        if (l.equals("compare_num")) return T_COMPARE_NUM;
        if (l.equals("wait_text") || l.equals("等待文字出现")) return T_WAIT_TEXT;
        /* 原版 3.4.1 资源里的类型名是 type_xxx，导入它导出的脚本时直接认 */
        if (l.equals("type_click")) return T_CLICK_TEXT;
        if (l.equals("type_submit")) return T_SUBMIT;
        if (l.equals("type_reload")) return T_RELOAD;
        if (l.equals("type_enter_site")) return T_GOTO;
        if (l.equals("type_run_local_scripts")) return T_RUN_LOCAL;
        if (l.equals("type_change_script")) return T_CHANGE_SCRIPT;
        if (l.equals("type_run_plugin")) return T_RUN_PLUGIN;
        if (l.equals("type_logic_textappear")) return T_LOGIC_TEXT;
        if (l.equals("type_logic_comparetime") || l.equals("type_logic_localtime_old")) return T_LOGIC_TIME;
        if (l.equals("type_logic_compare_num")) return T_LOGIC_NUM;
        if (l.equals("type_captcha_img_rec")) return T_CAPTCHA;
        if (l.equals("type_compare_num")) return T_COMPARE_NUM;
        if (l.equals("type_text_replace")) return T_TEXT_REPLACE;
        if (l.equals("type_pause_scripts")) return T_PAUSE;
        if (l.equals("type_stop_scripts")) return T_STOP;
        if (l.equals("type_new_window")) return T_NEW_WINDOW;
        if (l.equals("type_time_delay")) return T_SLEEP;
        if (l.equals("type_goback")) return T_BACK;
        if (l.equals("type_goforward")) return T_FORWARD;
        if (l.equals("type_click_img")) return T_CLICK_IMAGE;
        if (l.equals("type_script_info")) return T_SCRIPT_INFO;
        if (l.equals("type_script_notice")) return T_NOTICE;
        if (l.equals("type_control_enable")) return T_CONTROL;
        if (l.equals("type_reset_limitcount")) return T_RESET_LIMIT;
        if (l.equals("type_reset_limitcount_old")) return T_RESET_LIMIT;
        if (l.equals("type_base") || l.equals("全局变量") || l.equals("设置全局变量")) return T_BASE;
        if (l.equals("type_run_javascript") || l.equals("type_javascript")) return T_JS;
        return null;
    }

    /** 只在目标字段为空时写入，绝不覆盖已有值；重复归一必须幂等 */
    private static void putIfEmpty(JSONObject s, String key, String v) {
        try {
            if (v == null) return;
            String t = v.trim();
            if (t.length() == 0) return;
            if (s.optString(key, "").trim().length() == 0) s.put(key, t);
        } catch (Exception ignored) { }
    }

    private static void putIfEmptyInt(JSONObject s, String key, int v) {
        try {
            if (v == 0) return;
            if (s.optInt(key, 0) == 0) s.put(key, v);
        } catch (Exception ignored) { }
    }

    /**
     * 原版的「执行延迟 + 时间单位」转成本版内部毫秒。
     * 原版 time_units 顺序是 毫秒/秒/分钟，JSON 里可能存中文，也可能存 0/1/2。
     */
    private static int originalDelayMs(JSONObject s) {
        String raw = firstOf(s, "执行延迟", "单独延迟", "延时", "延迟");
        if (raw.length() == 0) return -1;
        double v;
        try {
            v = Double.parseDouble(raw.replaceAll("[^0-9.\\-]", ""));
        } catch (Exception e) {
            return -1;
        }
        if (v < 0) v = 0;
        String u = firstOf(s, "时间单位", "单位");
        long mult = 1L;
        /* 必须先判断“毫秒”：中文“毫秒”本身就包含“秒”字，原来会误乘 1000 */
        if (u.contains("毫秒") || u.trim().equals("0")) mult = 1L;
        else if (u.contains("秒") || u.trim().equals("1")) mult = 1000L;
        else if (u.contains("分") || u.trim().equals("2")) mult = 60000L;
        long ms = (long) (v * mult);
        if (ms > Integer.MAX_VALUE) ms = Integer.MAX_VALUE;
        return (int) ms;
    }

    /** 依次取第一个非空字段，兼容原版中文名、本版字段名与旧别名 */
    private static String firstOf(JSONObject s, String... keys) {
        if (keys == null) return "";
        for (int i = 0; i < keys.length; i++) {
            String v = s.optString(keys[i], "");
            if (v != null && v.trim().length() > 0) return v.trim();
        }
        return "";
    }

    private static boolean truthy(String v) {
        if (v == null) return false;
        String t = v.trim().toLowerCase();
        return t.equals("1") || t.equals("true") || t.equals("是") || t.equals("开")
                || t.equals("启用") || t.equals("勾选") || t.equals("yes");
    }

    /** 原版「数值判断」可能是纯数字，也可能是 小于|5、大于等于? 等复合串，统一拆成运算符+数字 */
    private static int judgePos(String v) {
        if (v == null) return -1;
        String t = v.trim();
        if (t.equals("0") || t.contains("小于") || t.contains("<")) return 0;
        if (t.equals("1") || t.contains("等于") || t.contains("=")) return 1;
        if (t.equals("2") || t.contains("大于") || t.contains(">")) return 2;
        return -1;
    }

    private static String judgeLabel(int p) {
        return p == 1 ? "等于" : (p == 2 ? "大于" : "小于");
    }

    /** 把外来脚本步骤补齐成 App 认的字段结构 */
    public static void normalizeStep(JSONObject s) {
        try {
            String t = s.optString("type", "");
            if (t.length() == 0) t = s.optString("t", "");
            if (t.length() == 0) t = s.optString("类型", "");
            if (t.length() == 0) t = s.optString("脚本类型", "");
            s.put("type", normalizeType(t));

            /* 原版序列化的是“本地化字段名”，不是资源名：
               在...之后 / 在...之前 / 完全匹配点击 / 输入框在...之后 / 输入框1..9 / 执行延迟+时间单位。
               4.14.92 只认了“前置文/后置文”等别名，原版 JSON 导入后这些字段全是空的，这里先落地。 */
            String behindCn = firstOf(s, "在...之后", "在…之后", "在...后", "在…后");
            if (behindCn.length() > 0) {
                putIfEmpty(s, "text_behind", behindCn);
                putIfEmpty(s, "before", behindCn);
            }
            String beforeCn = firstOf(s, "在...之前", "在…之前", "在...前", "在…前");
            if (beforeCn.length() > 0) {
                putIfEmpty(s, "text_before", beforeCn);
                putIfEmpty(s, "after", beforeCn);
            }
            String behindInput = firstOf(s, "输入框在...之后", "输入框在…之后", "text_behind_input");
            if (behindInput.length() > 0) putIfEmpty(s, "in_behind", behindInput);
            String beforeInput = firstOf(s, "输入框在...之前", "输入框在…之前", "text_before_input");
            if (beforeInput.length() > 0) putIfEmpty(s, "in_before", beforeInput);

            int multi = s.optInt("多个筛选", 0);
            if (multi == 0) multi = s.optInt("第几个", 0);
            putIfEmptyInt(s, "appear_num", multi);
            putIfEmptyInt(s, "index", multi);
            /* 文字替换的「多个筛选」0 是“随机一个”，不能因为 0 被当成默认值丢掉 */
            if (T_TEXT_REPLACE.equals(normalizeType(t))) {
                String mr = firstOf(s, "多个筛选", "第几个");
                if (mr.length() > 0) s.put("appear_num", mr);
            }

            if (s.optBoolean("完全匹配点击", false)) s.put("exact", true);
            else if (truthy(s.optString("完全匹配点击", ""))) s.put("exact", true);

            if (s.optInt("delay", 0) == 0) {
                int od = originalDelayMs(s);
                if (od >= 0) s.put("delay", od);
            }

            /* 原版输入框是动态行，序列化成 输入框1、输入框2……，不是 inputlist 一整段 */
            if (T_SUBMIT.equals(normalizeType(t)) && s.optString("inputlist", "").trim().length() == 0) {
                StringBuilder ib = new StringBuilder();
                for (int k = 1; k <= 20; k++) {
                    String one = s.optString("输入框" + k, "");
                    if (one.length() == 0 && k > 1) {
                        boolean anyLater = false;
                        for (int j = k + 1; j <= 20; j++) {
                            if (s.optString("输入框" + j, "").length() > 0) { anyLater = true; break; }
                        }
                        if (!anyLater) break;
                    }
                    if (ib.length() > 0) ib.append('\n');
                    ib.append(one);
                }
                if (ib.length() > 0) {
                    s.put("inputlist", ib.toString());
                    s.put("param", ib.toString());
                }
            }

            if (s.optString("param", "").length() == 0) {
                String alt = s.optString("text", "");
                if (alt.length() == 0) alt = s.optString("word", "");
                if (alt.length() == 0) alt = s.optString("value", "");
                if (alt.length() == 0) alt = s.optString("参数", "");
                if (alt.length() == 0) alt = s.optString("点击文字", "");
                if (alt.length() == 0) alt = s.optString("输入内容", "");
                if (alt.length() == 0) alt = s.optString("网址", "");
                if (alt.length() == 0) alt = s.optString("等待文字", "");
                if (alt.length() > 0) s.put("param", alt);
            }
            if (!s.has("index") || s.optInt("index", 0) == 0) {
                int idx = s.optInt("idx", s.optInt("序号", s.optInt("多个筛选", 0)));
                if (idx != 0) s.put("index", idx);
            }
            /* exact 可能是 true / "true" / "1" / "是"，老脚本和手写脚本里都有，统一按布尔解析 */
            boolean ex = s.optBoolean("exact", false) || s.optBoolean("exactly", false) || s.optBoolean("精确", false);
            String exs = s.optString("exact", "").trim().toLowerCase();
            if (exs.equals("1") || exs.equals("true") || exs.equals("是") || exs.equals("完全匹配")) ex = true;
            /* 原版 3.4.1 的字段名是 click_only_text_equal，导入老脚本必须认 */
            String ce = s.optString("click_only_text_equal", "").trim().toLowerCase();
            if (ce.equals("1") || ce.equals("true") || ce.equals("是") || ce.equals("完全匹配")) ex = true;
            /* 4.14.92：optBoolean 认不了「是」，这里按真值表解析，别把原版的完全匹配吞成 false */
            if (!ex) ex = truthy(firstOf(s, "是否精确", "精确匹配"));
            s.put("exact", ex);
            /* 关键：编辑器里点的是 text_clicked，执行引擎读 param。
               外部 .zds 只有 text_clicked 时 param 为空，JS 收到空文字会退化成“点页面第一个可点元素”，
               页面根本没有目标文字也返回成功——这里必须补齐 */
            if (T_CLICK_TEXT.equals(s.optString("type")) || T_COMPARE_NUM.equals(s.optString("type"))) {
                if (s.optString("param", "").length() == 0) {
                    String tc = s.optString("text_clicked", "");
                    if (tc.length() > 0) s.put("param", tc);
                }
                if (s.optString("before", "").length() == 0) s.put("before", s.optString("text_behind", ""));
                if (s.optString("after", "").length() == 0) s.put("after", s.optString("text_before", ""));
                if (s.optString("wait", "").length() == 0) s.put("wait", s.optString("text_appear", ""));
                if (s.optInt("index", 0) == 0 && s.optInt("appear_num", 0) != 0) s.put("index", s.optInt("appear_num", 0));
            }
            if (T_SUBMIT.equals(s.optString("type"))) {
                if (s.optString("param", "").length() == 0) s.put("param", s.optString("inputlist", ""));
                if (s.optString("btn", "").length() == 0) s.put("btn", s.optString("but_str", s.optString("按钮文字", s.optString("按钮", ""))));
                if (s.optInt("index", 0) == 0 && s.optInt("appear_num", 0) != 0) s.put("index", s.optInt("appear_num", 0));
                if (!s.has("regex")) {
                    String rg = firstOf(s, "输入为正则", "input_reg_transform").toLowerCase();
                    s.put("regex", rg.equals("1") || rg.equals("true") || rg.equals("是"));
                }
                if (!s.has("keep")) {
                    String ke = firstOf(s, "输入空以当前值提交", "input_empty_as_default").toLowerCase();
                    s.put("keep", ke.equals("1") || ke.equals("true") || ke.equals("是"));
                }
            }
            String ty = s.optString("type");
            /* 4.14.92：原版中文 JSON 的字段名与执行引擎字段并不一一对应。
               4.14.91 只补了公共字段，逻辑、验证码、控制开关、新建窗口这些类型
               导入后类型认出来了、参数却还是空的。这里按类型补齐，全部“有值才写”。 */
            if (T_LOGIC_TEXT.equals(ty)) {
                putIfEmpty(s, "text_appear", firstOf(s, "出现文字", "等待文字", "text_appear", "param", "wait"));
                putIfEmpty(s, "run_true", firstOf(s, "出现后执行", "正确则执行", "判断正确则执行", "run_true"));
                putIfEmpty(s, "run_false", firstOf(s, "未出现后执行", "失败则执行", "判断失败则执行", "run_false"));
            }
            if (T_LOGIC_TIME.equals(ty)) {
                putIfEmpty(s, "set_time", firstOf(s, "设定时间", "set_time", "param"));
                putIfEmpty(s, "run_true", firstOf(s, "到时间后执行", "时间之后则执行", "after_time", "run_true"));
                putIfEmpty(s, "run_false", firstOf(s, "未到时间后执行", "时间之前则执行", "before_time", "run_false"));
            }
            if (T_LOGIC_NUM.equals(ty) || T_COMPARE_NUM.equals(ty)) {
                String jv = firstOf(s, "数值判断", "判断", "compare_num_judge", "judge");
                String jp = firstOf(s, "数值判断方式", "compare_num_judge_pos");
                if (jv.length() > 0) {
                    /* 兼容 小于|5 / 大于:10 / 5,大于 三种常见写法；纯数字就原样保留 */
                    String[] parts = jv.split("[|,，:：]");
                    String num = "", op = "";
                    for (String one : parts) {
                        String x = one.trim();
                        if (x.length() == 0) continue;
                        if (judgePos(x) >= 0 && !x.matches("^-?\\d+(\\.\\d+)?$")) op = x;
                        else if (x.matches("^-?\\d+(\\.\\d+)?$")) num = x;
                        else if (op.length() == 0 && judgePos(x) >= 0) op = x;
                        else if (num.length() == 0) num = x;
                    }
                    if (num.length() == 0) {
                        for (String one : parts) {
                            String x = one.replaceAll("[^0-9.\\-]", "").trim();
                            if (x.length() > 0) { num = x; break; }
                        }
                    }
                    if (num.length() > 0) {
                        if (s.optString("compare_num_judge", "").length() == 0) s.put("compare_num_judge", num);
                    }
                    if (op.length() > 0 && s.optInt("compare_num_judge_pos", -1) < 0) {
                        int p0 = judgePos(op);
                        if (p0 >= 0) s.put("compare_num_judge_pos", p0);
                    }
                }
                if (jp.length() > 0 && s.optInt("compare_num_judge_pos", -1) < 0) {
                    int p1 = judgePos(jp);
                    if (p1 >= 0) s.put("compare_num_judge_pos", p1);
                }
                if (s.optString("compare_num_judge", "").length() == 0) {
                    String x = jv.replaceAll("[^0-9.\\-]", "").trim();
                    if (x.length() > 0) s.put("compare_num_judge", x);
                }
                putIfEmpty(s, "text_behind", firstOf(s, "前置文", "前置文字", "text_behind", "before"));
                putIfEmpty(s, "text_before", firstOf(s, "后置文", "后置文字", "text_before", "after"));
                putIfEmptyInt(s, "appear_num", s.optInt("多个筛选", s.optInt("第几个", 0)));
            }
            if (T_LOGIC_NUM.equals(ty)) {
                putIfEmpty(s, "run_true", firstOf(s, "成立则执行", "正确则执行", "run_true"));
                putIfEmpty(s, "run_false", firstOf(s, "不成立则执行", "失败则执行", "run_false"));
            }
            if (T_COMPARE_NUM.equals(ty)) {
                putIfEmpty(s, "text_clicked", firstOf(s, "点击文字", "text_clicked", "param"));
            }
            if (T_CAPTCHA.equals(ty)) {
                putIfEmpty(s, "appear_num", firstOf(s, "多个筛选", "appear_num"));
                putIfEmpty(s, "appear_num_input", firstOf(s, "输入框多个筛选", "appear_num_input"));
                putIfEmpty(s, "text_behind", firstOf(s, "前置文", "前置文字", "text_behind"));
                putIfEmpty(s, "text_before", firstOf(s, "后置文", "后置文字", "text_before"));
                putIfEmpty(s, "in_behind", firstOf(s, "输入框之前", "in_behind"));
                putIfEmpty(s, "in_before", firstOf(s, "输入框之后", "in_before"));
            }
            if (T_CONTROL.equals(ty)) {
                putIfEmpty(s, "script_sn", firstOf(s, "脚本序号", "script_sn", "param"));
                String fix = firstOf(s, "更改为", "fix_to");
                if (fix.length() > 0 && s.optString("fix_to", "").length() == 0) {
                    if (fix.equals("1") || fix.equals("开") || fix.equals("启用") || fix.equalsIgnoreCase("true")) fix = "开";
                    else if (fix.equals("0") || fix.equals("关") || fix.equals("禁用") || fix.equalsIgnoreCase("false")) fix = "关";
                    s.put("fix_to", fix);
                }
            }
            if (T_NEW_WINDOW.equals(ty)) {
                putIfEmpty(s, "bund_script", firstOf(s, "绑定脚本", "bund_script"));
                putIfEmpty(s, "window_ua", firstOf(s, "窗口UA标识", "window_ua"));
                putIfEmpty(s, "window_proxy", firstOf(s, "窗口代理", "window_proxy", "set_window_proxy"));
                String rn = firstOf(s, "绑定后立即执行", "run_now");
                if (rn.length() > 0 && !s.has("run_now")) s.put("run_now", truthy(rn));
            }
            if (T_PAUSE.equals(ty)) {
                String fn = firstOf(s, "执行完成提醒", "finish_notice");
                if (fn.length() > 0 && !s.has("finish_notice")) s.put("finish_notice", truthy(fn));
            }
            if (T_NOTICE.equals(ty)) {
                putIfEmpty(s, "content", firstOf(s, "提醒内容", "内容", "context", "content", "param"));
            }
            if (T_SCRIPT_INFO.equals(ty)) {
                putIfEmpty(s, "info", firstOf(s, "脚本说明", "说明", "info", "param"));
            }
            if (T_TEXT_REPLACE.equals(ty)) {
                putIfEmpty(s, "old_text", firstOf(s, "原文字", "old_text", "param"));
                putIfEmpty(s, "change_to", firstOf(s, "替换为", "新文字", "change_to"));
            }
            if (T_GOTO.equals(ty) && s.optString("param", "").length() == 0) {
                s.put("param", s.optString("网址", s.optString("进入网址", "")));
            }
            if (T_NEW_WINDOW.equals(ty)) {
                if (s.optString("enter_site", "").length() == 0) s.put("enter_site", s.optString("网址", s.optString("param", "")));
                if (s.optString("window_name", "").length() == 0) s.put("window_name", s.optString("窗口名称", ""));
            }
            if (T_TEXT_REPLACE.equals(ty)) {
                if (s.optString("old_text", "").length() == 0) s.put("old_text", s.optString("原文字", ""));
                if (s.optString("change_to", "").length() == 0) s.put("change_to", s.optString("新文字", ""));
            }
            if (T_JS.equals(ty) && s.optString("code", "").length() == 0) {
                s.put("code", s.optString("代码", s.optString("param", "")));
            }
            if ((T_NOTICE.equals(ty) || T_CLIP.equals(ty)) && s.optString("content", "").length() == 0) {
                s.put("content", s.optString("内容", s.optString("param", "")));
            }
            if (T_SCRIPT_INFO.equals(ty) && s.optString("info", "").length() == 0) {
                s.put("info", s.optString("说明", s.optString("param", "")));
            }
            if ((T_RUN_LOCAL.equals(ty) || T_CHANGE_SCRIPT.equals(ty)) && s.optString("script_name", "").length() == 0) {
                s.put("script_name", s.optString("脚本名称", s.optString("param", "")));
            }
            if (T_RUN_PLUGIN.equals(ty) && s.optString("plugin", "").length() == 0) {
                s.put("plugin", s.optString("插件名", s.optString("param", "")));
            }
            if (T_RAND_SLEEP.equals(ty)) {
                if (s.optInt("min_ms", 0) == 0) s.put("min_ms", s.optInt("最短", 500));
                if (s.optInt("max_ms", 0) == 0) s.put("max_ms", s.optInt("最长", 3000));
            }
            if (T_SLEEP.equals(ty)) {
                int ms = s.optInt("delay", 0);
                if (ms == 0) ms = s.optInt("延时", 0);
                if (ms == 0) {
                    try { ms = Integer.parseInt(s.optString("param", "0").trim()); } catch (Exception ignored) { }
                }
                if (ms > 0) s.put("delay", ms);
            }
            if (s.optInt("delay", 0) == 0) {
                int dly = s.optInt("单独延迟", s.optInt("延迟", 0));
                if (dly != 0) s.put("delay", dly);
            }
            if (s.optString("before", "").length() == 0) {
                String bf = s.optString("前置文", s.optString("前置文字", s.optString("前置", "")));
                if (bf.length() > 0) s.put("before", bf);
            }
            if (s.optString("after", "").length() == 0) {
                String af = s.optString("后置文", s.optString("后置文字", s.optString("后置", "")));
                if (af.length() > 0) s.put("after", af);
            }
            if (s.optString("wait", "").length() == 0) {
                String w = s.optString("出现文字", s.optString("等待文字", ""));
                if (w.length() > 0) s.put("wait", w);
            }
            /* 4.14.92：编辑器字段与执行字段双向补齐。
               只在导入后补 param，不补 text_clicked，用户点开这一步再保存，
               validate 就会拿空的 text_clicked 反向覆盖 param，导入的结果又丢了。 */
            String mirror = s.optString("type");
            if (T_CLICK_TEXT.equals(mirror) || T_COMPARE_NUM.equals(mirror)) {
                putIfEmpty(s, "text_clicked", firstOf(s, "text_clicked", "param"));
            }
            if (T_SUBMIT.equals(mirror)) {
                putIfEmpty(s, "inputlist", firstOf(s, "inputlist", "param"));
                putIfEmpty(s, "but_str", firstOf(s, "but_str", "btn", "按钮文字"));
                if (s.optInt("index", 0) == 0) {
                    int si = s.optInt("输入框多个筛选", 0);
                    if (si != 0) s.put("index", si);
                }
            }
            if (T_GOTO.equals(mirror)) putIfEmpty(s, "enter_site", firstOf(s, "enter_site", "param"));
            if (T_CLICK_IMAGE.equals(mirror) || T_CAPTCHA.equals(mirror)) {
                if (s.optInt("index", 0) == 0 && s.optInt("appear_num", 0) != 0) s.put("index", s.optInt("appear_num", 0));
                if (s.optInt("appear_num", 0) == 0 && s.optInt("index", 0) != 0) s.put("appear_num", s.optInt("index", 0));
            }
            if (T_NEW_WINDOW.equals(mirror)) {
                putIfEmpty(s, "enter_site", firstOf(s, "enter_site", "网址", "param"));
                putIfEmpty(s, "bund_script", firstOf(s, "bund_script", "绑定脚本"));
            }
            if (!s.has("level")) s.put("level", 1);
            int rep = s.optInt("repeat", 0);
            if (rep == 0) {
                int r2 = s.optInt("重复次数", 0);
                if (r2 != 0) s.put("repeat", r2);
            }
            int lim = s.optInt("limit", 0);
            if (lim == 0) {
                int l2 = s.optInt("限制次数", 0);
                if (l2 != 0) s.put("limit", l2);
            }
        } catch (Exception ignored) { }
    }

    public static String hintOf(String type) {
        return infoOf(type);
    }

    public static int indexOfType(String type) {
        for (int i = 0; i < TYPES.length; i++) if (TYPES[i].equals(type)) return i;
        return 0;
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static JSONObject load(Context c) {
        String raw = sp(c).getString("data", "");
        JSONObject o = null;
        if (raw != null && raw.length() > 0) {
            try {
                o = new JSONObject(raw);
                if (o.optJSONArray("steps") == null) o.put("steps", new JSONArray());
                if (o.optInt("delay", 0) <= 0) o.put("delay", 1500);
                if (o.optInt("loop", -1) < 0) o.put("loop", 1);
                JSONArray st = o.optJSONArray("steps");
                if (st != null && st.length() > 0) return o;
            } catch (Exception ignored) {
            }
        }
        // 主数据为空时，回退到上一份非空备份，避免列表被意外清成 0
        String bak = sp(c).getString("data_bak", "");
        if (bak != null && bak.length() > 0) {
            try {
                JSONObject b = new JSONObject(bak);
                JSONArray bst = b.optJSONArray("steps");
                if (bst != null && bst.length() > 0) {
                    if (b.optInt("delay", 0) <= 0) b.put("delay", 1500);
                    if (b.optInt("loop", -1) < 0) b.put("loop", 1);
                    save(c, b);
                    return b;
                }
            } catch (Exception ignored) {
            }
        }
        if (o != null) return o;
        JSONObject empty = new JSONObject();
        try {
            empty.put("delay", 1500);
            empty.put("loop", 1);
            empty.put("steps", new JSONArray());
        } catch (Exception ignored) {
        }
        return empty;
    }

    public static void save(Context c, JSONObject data) {
        String json = data.toString();
        SharedPreferences.Editor ed = sp(c).edit();
        ed.putString("data", json);
        try {
            JSONArray st = data.optJSONArray("steps");
            if (st != null && st.length() > 0) ed.putString("data_bak", json);
        } catch (Exception ignored) { }
        ed.commit();
    }

    public static JSONObject newStep(String type) {
        JSONObject s = new JSONObject();
        try {
            s.put("type", type);
            s.put("param", "");
            s.put("exact", false);
            s.put("index", 0);
            s.put("before", "");
            s.put("after", "");
            s.put("delay", 0);
            s.put("level", 1);
            s.put("wait", "");
        } catch (Exception ignored) {
        }
        return s;
    }

    /** 列表副标题，例如「完全匹配点击 是 · 第2个 · 出现「结果」 · 延迟 1500毫秒」 */
    public static String subLabel(JSONObject s, int globalDelay) {
        StringBuilder sb = new StringBuilder();
        if (s.optBoolean("disabled", false)) sb.append("【已禁用】");
        String type = s.optString("type");
        String wait = s.optString("wait", "");
        if (T_CLICK_TEXT.equals(type)) {
            String clicked = s.optString("text_clicked", s.optString("param", ""));
            sb.append("点击「").append(clicked).append("」");
            sb.append(" · 完全匹配 ").append(s.optBoolean("exact") ? "是" : "否");
            int idx = s.optInt("index", 0);
            if (idx > 0) sb.append(" · 第").append(idx).append("个");
            else if (idx < 0) sb.append(" · 倒数第").append(-idx).append("个");
            if (wait.length() > 0) sb.append(" · 等「").append(wait).append("」");
            String before = s.optString("before", "");
            String after = s.optString("after", "");
            if (before.length() > 0) sb.append(" · 在「").append(before).append("」之后");
            if (after.length() > 0) sb.append(" · 在「").append(after).append("」之前");
        } else if (T_CLICK_IMAGE.equals(type)) {
            int idx = s.optInt("index", 0);
            sb.append("第").append(idx <= 0 ? 1 : idx).append("张图");
        } else if (T_SUBMIT.equals(type)) {
            String inp = s.optString("inputlist", s.optString("param", ""));
            int idx = s.optInt("index", 0);
            int n = inp.split("\n").length;
            sb.append(n > 1 ? (n + "个输入框") : "输入框");
            sb.append("「").append(inp.split("\n")[0]).append("」");
            if (idx > 0) sb.append(" · 从第").append(idx).append("个开始");
            String btn = s.optString("but_str", s.optString("btn", ""));
            if (btn.length() > 0) sb.append(" · 按钮「").append(btn).append("」");
            String before = s.optString("before", "");
            String after = s.optString("after", "");
            if (before.length() > 0) sb.append(" · 在「").append(before).append("」之后");
            if (after.length() > 0) sb.append(" · 在「").append(after).append("」之前");
        } else if (T_SLEEP.equals(type)) {
            sb.append("等待 ").append(s.optInt("delay", 0) > 0 ? s.optInt("delay", 0) : s.optString("param", "0")).append(" 毫秒");
        }
        int d = s.optInt("delay", 0);
        if (sb.length() > 0) sb.append(" · ");
        sb.append("延迟 ").append(d > 0 ? d : globalDelay).append("毫秒");
        int rep = s.optInt("repeat", 0);
        if (rep > 1) sb.append(" · 重复 ").append(rep).append(" 次");
        int lim = s.optInt("limit", 0);
        if (lim > 0) sb.append(" · 限 ").append(lim).append(" 次");
        return sb.toString();
    }

    /** 按原版「自动浏览器」的写法导出：首行全局变量 + 一行一个中文 JSON（别人拿去能直接用） */
    public static String toOriginalText(JSONObject data) {
        StringBuilder sb = new StringBuilder();
        JSONObject head = new JSONObject();
        try {
            head.put("脚本类型", "全局变量");
            head.put("执行延迟", data.optInt("delay", 2000));
            head.put("时间单位", "毫秒");
            head.put("循环次数", data.optInt("loop", 3));
            JSONObject vars = data.optJSONObject("vars");
            if (vars != null && vars.length() > 0) head.put("全局变量", vars);
        } catch (Exception ignored) { }
        sb.append(head.toString()).append("\n");
        JSONArray arr = data.optJSONArray("steps");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject one = arr.optJSONObject(i);
                if (one == null) continue;
                try {
                    sb.append(stepToOriginal(one).toString()).append("\n");
                } catch (Exception ignored) { }
            }
        }
        return sb.toString();
    }

    /** 单个步骤 → 原版那一行中文 JSON */
    public static JSONObject stepToOriginal(JSONObject s) {
        JSONObject o = new JSONObject();
        String type = s.optString("type", T_CLICK_TEXT);
        String label = labelOf(type);
        try {
            if (label.indexOf("未识别") == 0) label = TYPE_LABELS[0];
            o.put("脚本类型", label);

            int idx = s.optInt("index", 0);
            if (idx == 0) idx = s.optInt("appear_num", 0);
            if (T_TEXT_REPLACE.equals(type)) {
                /* 文字替换的 0 = 随机一个、不填 = 全部替换，必须保留原值 */
                String an = s.optString("appear_num", "").trim();
                if (an.length() > 0) o.put("多个筛选", an);
            } else if (idx != 0) {
                o.put("多个筛选", idx);
            }
            int dly = s.optInt("delay", 0);
            if (dly > 0) {
                o.put("执行延迟", dly);
                o.put("时间单位", "毫秒");
            }
            int repX = s.optInt("repeat", 0);
            if (repX > 1) o.put("重复次数", repX);
            int limX = s.optInt("limit", 0);
            if (limX > 0) o.put("限制次数", limX);

            String bf = s.optString("before", s.optString("text_behind", ""));
            String af = s.optString("after", s.optString("text_before", ""));
            if (bf.length() > 0) o.put("在...之后", bf);
            if (af.length() > 0) o.put("在...之前", af);

            if (T_CLICK_TEXT.equals(type)) {
                o.put("点击文字", s.optString("text_clicked", s.optString("param", "")));
                if (s.optBoolean("exact", false)) o.put("完全匹配点击", true);
            } else if (T_SUBMIT.equals(type)) {
                String list = s.optString("inputlist", s.optString("param", ""));
                String[] vals = list.split("\n");
                for (int k = 0; k < vals.length && k < 20; k++) {
                    o.put("输入框" + (k + 1), vals[k]);
                }
                String btn = s.optString("but_str", s.optString("btn", ""));
                if (btn.length() > 0) o.put("按钮文字", btn);
                if (s.optBoolean("regex", false)) o.put("输入为正则", true);
                if (s.optBoolean("keep", false)) o.put("输入空以当前值提交", true);
            } else if (T_GOTO.equals(type)) {
                o.put("网址", s.optString("enter_site", s.optString("param", "")));
            } else if (T_SLEEP.equals(type)) {
                if (dly <= 0) {
                    int ms = 0;
                    try { ms = Integer.parseInt(s.optString("param", "0").trim()); } catch (Exception ignored) { }
                    if (ms > 0) { o.put("执行延迟", ms); o.put("时间单位", "毫秒"); }
                }
            } else if (T_NEW_WINDOW.equals(type)) {
                o.put("网址", s.optString("enter_site", s.optString("param", "")));
                o.put("窗口名称", s.optString("window_name", ""));
                String bs = s.optString("bund_script", "");
                if (bs.length() > 0) o.put("绑定脚本", bs);
                if (s.has("run_now")) o.put("绑定后立即执行", s.optBoolean("run_now", true));
                String px = s.optString("window_proxy", "");
                if (px.length() > 0) o.put("窗口代理", px);
                String ua = s.optString("window_ua", "");
                if (ua.length() > 0) o.put("窗口UA标识", ua);
            } else if (T_RUN_LOCAL.equals(type) || T_CHANGE_SCRIPT.equals(type)) {
                o.put("脚本名称", s.optString("script_name", s.optString("param", "")));
            } else if (T_RUN_PLUGIN.equals(type)) {
                o.put("插件名", s.optString("plugin", s.optString("param", "")));
            } else if (T_JS.equals(type)) {
                o.put("代码", s.optString("code", s.optString("param", "")));
            } else if (T_NOTICE.equals(type) || T_CLIP.equals(type)) {
                o.put("内容", s.optString("content", s.optString("param", "")));
            } else if (T_SCRIPT_INFO.equals(type)) {
                o.put("说明", s.optString("info", s.optString("param", "")));
            } else if (T_TEXT_REPLACE.equals(type)) {
                o.put("原文字", s.optString("old_text", ""));
                o.put("替换为", s.optString("change_to", ""));
            } else if (T_LOGIC_TEXT.equals(type)) {
                o.put("出现文字", s.optString("text_appear", s.optString("param", "")));
                String tr = s.optString("run_true", "");
                String fa = s.optString("run_false", "");
                if (tr.length() > 0) o.put("出现后执行", tr);
                if (fa.length() > 0) o.put("未出现后执行", fa);
            } else if (T_LOGIC_TIME.equals(type)) {
                o.put("设定时间", s.optString("set_time", s.optString("param", "")));
                String tr = s.optString("run_true", "");
                String fa = s.optString("run_false", "");
                if (tr.length() > 0) o.put("到时间后执行", tr);
                if (fa.length() > 0) o.put("未到时间后执行", fa);
            } else if (T_LOGIC_NUM.equals(type)) {
                o.put("数值判断", s.optString("compare_num_judge", ""));
                o.put("数值判断方式", judgeLabel(s.optInt("compare_num_judge_pos", 0)));
                int an = s.optInt("appear_num", 0);
                if (an != 0) o.put("多个筛选", an);
                String tr = s.optString("run_true", "");
                String fa = s.optString("run_false", "");
                if (tr.length() > 0) o.put("成立则执行", tr);
                if (fa.length() > 0) o.put("不成立则执行", fa);
            } else if (T_COMPARE_NUM.equals(type)) {
                o.put("数值判断", s.optString("compare_num_judge", ""));
                o.put("数值判断方式", judgeLabel(s.optInt("compare_num_judge_pos", 0)));
                o.put("点击文字", s.optString("text_clicked", s.optString("param", "")));
            } else if (T_CAPTCHA.equals(type)) {
                int ai = s.optInt("appear_num", 0);
                if (ai != 0) o.put("多个筛选", ai);
                int aii = s.optInt("appear_num_input", 0);
                if (aii != 0) o.put("输入框多个筛选", aii);
                String ib = s.optString("in_behind", "");
                String ia = s.optString("in_before", "");
                if (ib.length() > 0) o.put("输入框在...之后", ib);
                if (ia.length() > 0) o.put("输入框在...之前", ia);
            } else if (T_PAUSE.equals(type)) {
                if (s.optBoolean("finish_notice", false)) o.put("执行完成提醒", true);
            } else if (T_CONTROL.equals(type)) {
                o.put("脚本序号", s.optString("script_sn", s.optString("param", "")));
                String fix = s.optString("fix_to", "");
                if (fix.length() > 0) o.put("更改为", fix);
            } else if (T_WAIT_TEXT.equals(type)) {
                o.put("等待文字", s.optString("param", ""));
            } else if (T_RAND_SLEEP.equals(type)) {
                o.put("最短", s.optInt("min_ms", 500));
                o.put("最长", s.optInt("max_ms", 3000));
            } else if (T_BASE.equals(type)) {
                o.put("参数", s.optString("param", ""));
            } else {
                String pv = s.optString("param", "");
                if (pv.length() > 0) o.put("参数", pv);
            }

            String w = s.optString("wait", "");
            if (w.length() > 0) o.put("出现文字", w);
            String bf2 = s.optString("before", "");
            if (bf2.length() > 0) o.put("前置文", bf2);
            String af2 = s.optString("after", "");
            if (af2.length() > 0) o.put("后置文", af2);
        } catch (Exception ignored) { }
        return o;
    }

    /** 4.14.90 安全打包：校验头 + SHA-256，旧版导入器看到 #ABPACK2 会直接报“不是脚本”，不会误执行 */
    public static String wrapPack(String body) {
        try {
            String sha = sha256(body);
            return "#ABPACK2\n#SHA256:" + sha + "\n" + body;
        } catch (Exception e) {
            return body;
        }
    }

    /** 去掉 4.14.90 安全打包头；校验失败返回 null，调用方必须按“包损坏”处理，禁止继续解析 */
    public static String unwrapPack(String text) {
        if (text == null) return null;
        String t = text;
        if (t.startsWith("\uFEFF")) t = t.substring(1);
        if (!t.startsWith("#ABPACK2")) return t;
        int p1 = t.indexOf('\n');
        if (p1 < 0) return null;
        int p2 = t.indexOf('\n', p1 + 1);
        if (p2 < 0) return null;
        String head = t.substring(p1 + 1, p2).trim();
        String body = t.substring(p2 + 1);
        if (!head.startsWith("#SHA256:")) return null;
        try {
            if (!sha256(body).equalsIgnoreCase(head.substring(8).trim())) return null;
        } catch (Exception e) {
            return null;
        }
        return body;
    }

    private static String sha256(String s) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] d = md.digest(s.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length; i++) sb.append(String.format("%02x", d[i] & 0xff));
        return sb.toString();
    }

    /**
     * 全局变量替换：支持 {{名字}} 与 ${名字}，只替换步骤里的字符串值。
     * 返回副本，绝不动列表里的原步骤，避免执行一次就把脚本里的占位符改成死值。
     */
    public static JSONObject applyVars(JSONObject step, JSONObject vars) {
        if (step == null || vars == null || vars.length() == 0) return step;
        try {
            JSONObject out = new JSONObject(step.toString());
            java.util.Iterator<String> it = out.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object v = out.opt(k);
                if (!(v instanceof String)) continue;
                String s = (String) v;
                for (int pass = 0; pass < 3; pass++) {
                    String before = s;
                    java.util.Iterator<String> vi = vars.keys();
                    while (vi.hasNext()) {
                        String name = vi.next();
                        String val = vars.optString(name, "");
                        s = s.replace("{{" + name + "}}", val).replace("${" + name + "}", val);
                    }
                    if (s.equals(before)) break;
                }
                out.put(k, s);
            }
            return out;
        } catch (Exception e) {
            return step;
        }
    }
}
