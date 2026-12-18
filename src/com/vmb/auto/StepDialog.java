package com.vmb.auto;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 添加脚本弹窗（固定「简易」档位，字段集按原版 res/layout/script_add_*.xml 中无 custom:level 的行）
 * 版式：左固定 88dp 字段名 / 中间输入框 / 右 26dp 「?」
 */
public class StepDialog {

    public interface Callback { void onSaved(); }

    /* 字段规格：key, 标签, 类型, 是否必填(1/0) */
    /* 字段规格：key, 标签, 类型, 必填(1/0), 档位掩码
     * 掩码 a=各档都显示  np=普通及以上  p=仅高级（严格按原版 script_add_*.xml 的 custom:level） */
    private static final String[][] F_CLICK = {
            { "delay", "执行延迟", "D", "0", "np" },
            { "text_appear", "出现文字", "T", "0", "np" },
            { "text_behind", "在…之后", "T", "0", "p" },
            { "text_before", "在…之前", "T", "0", "p" },
            { "text_clicked", "点击文字", "T", "1", "a" },
            { "appear_num", "多个筛选", "T", "0", "p" },
            { "exact", "完全匹配点击", "C", "0", "np" },
            { "batch", "批量添加", "B", "0", "np" }
    };
    private static final String[][] F_SUBMIT = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "appear_num", "多个筛选", "T", "0", "np" },
            { "but_str", "按钮文字", "T", "0", "np" },
            { "inputlist", "输入框列表", "L", "1", "a" },
            { "input_regex", "输入为正则", "C", "0", "np" },
            { "submit_empty", "输入空以当前值提交", "C", "0", "np" },
            { "auto_submit", "无按钮文字也自动提交", "C", "0", "np" },
            /* 只有「高级」才出现的联动区：本步先识别验证码，再填值/提交 */
            { "sec_cap", "验证码联动 · 本步内识别", "X", "0", "p" },
            { "cap_inline", "开启验证码联动", "C", "0", "p" },
            { "cap_input_index", "验证码输入框序号", "T", "0", "p" },
            { "cap_anchor", "验证码图片在文字之后", "T", "0", "p" },
            { "cap_mode", "验证码识别方式", "O", "0", "p" },
            { "cap_rule", "验证码识别条件", "T", "0", "p" },
            { "cap_api", "打码接口地址", "T", "0", "p" },
            { "cap_key", "接口 Key", "T", "0", "p" }
    };
    private static final String[][] F_LOCAL = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "script_name", "本地脚本集", "F", "1", "a" }
    };
    private static final String[][] F_CHANGE = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "script_name", "替换为脚本集", "F", "1", "a" }
    };
    private static final String[][] F_DELAY_ONLY = {
            { "delay", "执行延迟", "D", "0", "a" }
    };
    private static final String[][] F_GOTO = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "enter_site", "进入网址", "T", "1", "a" },
            { "batch", "批量添加", "B", "0", "a" }
    };
    private static final String[][] F_PLUGIN = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "plugin", "执行插件", "F", "1", "a" }
    };
    private static final String[][] F_LOGIC_TEXT = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "text_appear", "出现文字", "T", "1", "a" },
            { "text_behind", "在…之后", "T", "0", "np" },
            { "text_before", "在…之前", "T", "0", "np" },
            { "run_true", "出现后执行", "F", "0", "a" },
            { "run_false", "未出现后执行", "F", "0", "a" }
    };
    private static final String[][] F_PAUSE_ROW = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "finish_notice", "执行完成提醒", "C", "0", "a" }
    };
    private static final String[][] F_LOGIC_TIME = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "set_time", "设定时间", "T", "1", "a" },
            { "run_true", "到时间后执行", "F", "0", "a" },
            { "run_false", "未到时间后执行", "F", "0", "a" }
    };
    private static final String[][] F_LOGIC_NUM = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "text_behind", "在…之后", "T", "0", "a" },
            { "text_before", "在…之前", "T", "0", "np" },
            { "appear_num", "第几个", "T", "0", "np" },
            { "compare_num_judge", "数值判断", "S", "1", "a" },
            { "run_true", "成立则执行", "F", "0", "a" },
            { "run_false", "不成立则执行", "F", "0", "a" }
    };
    private static final String[][] F_CAPTCHA = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "cap_step1", "第一步：验证码图片的位置", "X", "0", "a" },
            { "text_behind", "在…之后", "T", "0", "a" },
            { "text_before", "在…之前", "T", "0", "a" },
            { "appear_num", "第几个", "T", "0", "a" },
            { "cap_step2", "第二步：要填入验证码的输入框", "X", "0", "a" },
            { "in_behind", "在…之后", "T", "0", "a" },
            { "in_before", "在…之前", "T", "0", "a" },
            { "appear_num_input", "第几个", "T", "0", "a" },
            { "cap_step3", "第三步：怎么识别", "X", "0", "a" },
            { "cap_mode", "识别方式", "O", "0", "a" },
            { "cap_rule", "识别条件", "T", "1", "a" },
            { "cap_api", "打码接口地址", "T", "0", "a" },
            { "cap_key", "接口 Key", "T", "0", "a" }
    };
    private static final String[][] F_COMPARE_NUM = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "text_behind", "在…之后", "T", "0", "a" },
            { "compare_num_judge", "数值判断", "S", "1", "a" },
            { "text_clicked", "点击文字", "T", "1", "a" }
    };
    private static final String[][] F_REPLACE = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "old_text", "原文字:", "T", "1", "a" },
            { "change_to", "替换为:", "T", "0", "a" },
            { "appear_num", "多个筛选（不填=全部替换）", "T", "", "a" }
    };
    private static final String[][] F_NEW_WINDOW = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "window_name", "窗口名称", "T", "0", "a" },
            { "window_ua", "窗口UA标识", "T", "0", "a" },
            { "window_proxy", "窗口代理", "T", "0", "a" },
            { "enter_site", "进入网址", "T", "0", "a" },
            { "bund_script", "绑定脚本", "T", "0", "a" },
            { "run_now", "绑定后立即执行", "C", "0", "a" }
    };
    private static final String[][] F_IMG = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "text_behind", "在…之后", "T", "0", "a" },
            { "text_before", "在…之前", "T", "0", "a" },
            { "appear_num", "第几个", "T", "0", "a" }
    };
    private static final String[][] F_SCRIPT_INFO = {
            { "info", "请输入脚本说明:", "M", "0", "a" }
    };
    private static final String[][] F_NOTICE = {
            { "content", "提醒内容", "T", "1", "a" }
    };
    private static final String[][] F_CONTROL = {
            { "delay", "执行延迟", "D", "0", "a" },
            { "script_sn", "脚本序号（可空格分隔多个）", "T", "1", "a" },
            { "fix_to", "更改为:", "T", "1", "a" }
    };

    private static final String[][] F_JS = {
            { "code", "JavaScript 代码", "M", "1", "a" }
    };
    private static final String[][] F_RAND_SLEEP = {
            { "min_ms", "最短（毫秒）", "T", "1", "a" },
            { "max_ms", "最长（毫秒）", "T", "1", "a" }
    };
    private static final String[][] F_CLIP = {
            { "content", "要复制的文字", "T", "1", "a" }
    };
    /** 4.14.92：设置全局变量，每行「名字=值」，与执行引擎 T_BASE 一致 */
    private static final String[][] F_BASE = {
            { "param", "全局变量（每行 名字=值）", "M", "1", "a" }
    };
    /** 等待文字出现：只需要一个目标文字 */
    private static final String[][] F_WAIT = {
            { "param", "等待出现的文字", "T", "1", "a" }
    };

    /** 类型顺序与原版一致；第 3 列是字段表代号 */
    private static final String[][] TYPES = {
            { ScriptStore.T_CLICK_TEXT, "点击文字", "f" },
            { ScriptStore.T_SUBMIT, "输入框提交", "s" },
            { ScriptStore.T_RELOAD, "刷新网页", "d" },
            { ScriptStore.T_GOTO, "进入网址", "g" },
            { ScriptStore.T_RUN_LOCAL, "执行本地脚本集", "lf" },
            { ScriptStore.T_CHANGE_SCRIPT, "脚本替换", "cf" },
            { ScriptStore.T_RUN_PLUGIN, "执行插件", "p" },
            { ScriptStore.T_LOGIC_TEXT, "逻辑脚本-出现文字", "lt" },
            { ScriptStore.T_LOGIC_TIME, "逻辑脚本-时间对比", "ltm" },
            { ScriptStore.T_LOGIC_NUM, "逻辑脚本-数值对比", "ln" },
            { ScriptStore.T_CAPTCHA, "验证码图片识别", "cap" },
            { ScriptStore.T_COMPARE_NUM, "数值对比", "cn" },
            { ScriptStore.T_TEXT_REPLACE, "网页文字替换", "rp" },
            { ScriptStore.T_PAUSE, "脚本暂停", "pz" },
            { ScriptStore.T_STOP, "脚本停止", "st" },
            { ScriptStore.T_NEW_WINDOW, "新建窗口并执行脚本", "nw" },
            { ScriptStore.T_SLEEP, "延时脚本", "d" },
            { ScriptStore.T_BACK, "网页后退", "d" },
            { ScriptStore.T_FORWARD, "网页前进", "d" },
            { ScriptStore.T_CLICK_IMAGE, "点击图片", "img" },
            { ScriptStore.T_SCRIPT_INFO, "脚本说明", "inf" },
            { ScriptStore.T_NOTICE, "通知栏提醒", "nt" },
            { ScriptStore.T_CONTROL, "控制脚本开关", "ct" },
            { ScriptStore.T_RESET_LIMIT, "重置限制次数", "d" },
            { ScriptStore.T_JS, "执行JavaScript", "js" },
            { ScriptStore.T_RAND_SLEEP, "随机延时", "rs" },
            { ScriptStore.T_CLOSE_WIN, "关闭当前窗口", "d" },
            { ScriptStore.T_CLIP, "复制文字到剪贴板", "cp" },
            { ScriptStore.T_BASE, "设置全局变量", "b" },
            { ScriptStore.T_WAIT_TEXT, "等待文字出现", "w" }
    };

    private static final String[] TYPE_LABELS = new String[TYPES.length];
    private static final String[] UNITS = { "毫秒", "秒", "分钟" };
    private static final String[] LEVELS = { "简易", "普通", "高级" };

    /** 给自检用：编辑器实际可添加的类型 key，防止类型表重复或缺项 */
    static String[] typeKeys() {
        String[] out = new String[TYPES.length];
        for (int i = 0; i < TYPES.length; i++) out[i] = TYPES[i][0];
        return out;
    }
    private static final String[] NUM_JUDGE = { "小于", "等于", "大于" };

    static {
        for (int i = 0; i < TYPES.length; i++) TYPE_LABELS[i] = TYPES[i][1];
    }

    private static String[][] fieldsOf(String spec) {
        if ("f".equals(spec)) return F_CLICK;
        if ("s".equals(spec)) return F_SUBMIT;
        if ("g".equals(spec)) return F_GOTO;
        if ("p".equals(spec)) return F_PLUGIN;
        if ("lt".equals(spec)) return F_LOGIC_TEXT;
        if ("ltm".equals(spec)) return F_LOGIC_TIME;
        if ("ln".equals(spec)) return F_LOGIC_NUM;
        if ("cap".equals(spec)) return F_CAPTCHA;
        if ("cn".equals(spec)) return F_COMPARE_NUM;
        if ("lf".equals(spec)) return F_LOCAL;
        if ("cf".equals(spec)) return F_CHANGE;
        if ("rp".equals(spec)) return F_REPLACE;
        if ("nw".equals(spec)) return F_NEW_WINDOW;
        if ("img".equals(spec)) return F_IMG;
        if ("inf".equals(spec)) return F_SCRIPT_INFO;
        if ("nt".equals(spec)) return F_NOTICE;
        if ("ct".equals(spec)) return F_CONTROL;
        if ("js".equals(spec)) return F_JS;
        if ("rs".equals(spec)) return F_RAND_SLEEP;
        if ("cp".equals(spec)) return F_CLIP;
        if ("b".equals(spec)) return F_BASE;
        if ("w".equals(spec)) return F_WAIT;
        if ("pz".equals(spec) || "st".equals(spec)) return F_PAUSE_ROW;
        return F_DELAY_ONLY;
    }

    private static Context ctx;

    private static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    private static GradientDrawable box(int fill, int strokeColor, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        if (strokeColor != 0) g.setStroke(dp(ctx, 1), strokeColor);
        return g;
    }

    /* 颜色常量 */
    private static final int C_CARD = 0xF4070C18;
    private static final int C_DIV = 0x334C7BFF;
    private static final int C_WHITE = 0xFFF0F7FF;
    private static final int C_INPUT_BG = 0x1AFFFFFF;
    private static final int C_INPUT_BORDER = 0x557B92FF;
    private static final int C_INK = 0xFFEAF3FF;
    private static final int C_HINT = 0xFF8496B8;
    private static final int C_BTN_BG = 0x33233F73;
    private static final int C_BTN_BORDER = 0x667EA8FF;
    private static final int C_BLUE = 0xFF4FD8FF;

    /** 控件绑定表，收集时按下标取 */
    private final List<String[]> bKeys = new ArrayList<String[]>();
    private final List<View> bViews = new ArrayList<View>();

    private LinearLayout rows;
    private LinearLayout hlCard;
    private ScrollView bodySv;
    private boolean narrow;
    private int dlgW;
    private int typeIdx;
    private int levelIdx;
    private Pick levelPickRef;
    private TextView levelLab;
    private Runnable fitSv;
    private JSONObject cur;
    private JSONArray steps;
    private int pos;
    private MainActivity act;
    private Dialog dlg;
    private Callback cb;

    /** 弹窗锚点：给了就把弹窗贴着这一行下方展开（T087） */
    private View anchor;

    public static void show(final MainActivity act, final JSONArray steps, final int pos, final Callback cb) {
        show(act, steps, pos, cb, null);
    }

    public static void show(final MainActivity act, final JSONArray steps, final int pos, final Callback cb, final View anchor) {
        StepDialog d = new StepDialog();
        d.act = act;
        d.steps = steps;
        d.pos = pos;
        d.cb = cb;
        d.anchor = anchor;
        d.cur = pos >= 0 ? steps.optJSONObject(pos) : null;
        if (d.cur != null) d.cur = seed(d.cur);
        d.typeIdx = 0;
        if (d.cur != null) {
            String t = d.cur.optString("type", ScriptStore.T_CLICK_TEXT);
            for (int i = 0; i < TYPES.length; i++) if (TYPES[i][0].equals(t)) d.typeIdx = i;
            int lv = d.cur.optInt("level", 0);
            d.levelIdx = lv < 0 ? 0 : (lv > 2 ? 2 : lv);
        }
        ctx = act;
        d.build();
    }

    private void build() {
        dlg = new Dialog(act);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(box(C_CARD, 0x664FD8FF, dp(act, 22)));

        int pad = dp(act, 8);

        LinearLayout header = new LinearLayout(act);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(act, 14), dp(act, 10), dp(act, 12), dp(act, 8));
        TextView kicker = new TextView(act);
        kicker.setText("DREAM UI  ·  NODE EDITOR");
        kicker.setTextSize(9.5f);
        kicker.setTextColor(C_BLUE);
        try { kicker.setLetterSpacing(0.16f); } catch (Throwable ignored) { }
        kicker.setTypeface(kicker.getTypeface(), android.graphics.Typeface.BOLD);
        header.addView(kicker, new LinearLayout.LayoutParams(-1, -2));
        TextView title = new TextView(act);
        title.setText(pos >= 0 ? "修改脚本" : "添加脚本");
        title.setTextSize(17f);
        title.setTextColor(C_WHITE);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setPadding(0, dp(act, 2), 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView sub = new TextView(act);
        sub.setText("科幻节点编辑器 · 字段随档位展开");
        sub.setTextSize(10.5f);
        sub.setTextColor(C_HINT);
        sub.setPadding(0, dp(act, 2), 0, 0);
        header.addView(sub, new LinearLayout.LayoutParams(-1, -2));
        int sw = act.getResources().getDisplayMetrics().widthPixels;
        dlgW = (int) (sw * 0.92f);
        narrow = false;

        card.addView(header);

        View div1 = new View(act);
        div1.setBackgroundColor(C_DIV);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(-1, 1);
        divLp.leftMargin = pad;
        divLp.rightMargin = pad;
        card.addView(div1, divLp);

        ScrollView sv = new ScrollView(act);
        sv.setFadingEdgeLength(0);
        bodySv = sv;
        hlCard = card;
        LinearLayout body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(act, 12), dp(act, 6), dp(act, 12), dp(act, 8));
        sv.addView(body, new LinearLayout.LayoutParams(-1, -2));
        card.addView(sv, new LinearLayout.LayoutParams(-1, -2));

        rows = new LinearLayout(act);
        rows.setOrientation(LinearLayout.VERTICAL);

        // 首行：脚本类型 + ? （窄屏竖排，档位单独一行）
        final TextView help = infoBtn(ScriptStore.infoOf(TYPES[typeIdx][0]));
        final Pick typePick = picker(TYPE_LABELS, typeIdx, new OnPick() {
            public void picked(Pick p) {
                typeIdx = p.index;
                levelIdx = 0;
                if (levelPickRef != null) {
                    levelPickRef.index = 0;
                    levelPickRef.setText(LEVELS[0]);
                }
                rebuild();
                refitBody();
            }
        });
        final Pick levelPick = picker(LEVELS, levelIdx, new OnPick() {
            public void picked(Pick p) {
                levelIdx = p.index;
                rebuild();
                refitBody();
                Toast.makeText(act, "已切换到「" + LEVELS[levelIdx] + "」，本类型可填 "
                        + rows.getChildCount() + " 项", Toast.LENGTH_SHORT).show();
            }
        });
        levelPickRef = levelPick;

        LinearLayout head;
        if (narrow) {
            head = new LinearLayout(act);
            head.setOrientation(LinearLayout.VERTICAL);

            LinearLayout l1 = new LinearLayout(act);
            l1.setOrientation(LinearLayout.HORIZONTAL);
            l1.setGravity(Gravity.CENTER_VERTICAL);
            TextView lab1 = label("脚本类型");
            lab1.setTextSize(12);
            l1.addView(lab1, new LinearLayout.LayoutParams(0, dp(act, 20), 1f));
            l1.addView(help, new LinearLayout.LayoutParams(dp(act, 18), dp(act, 18)));
            head.addView(l1);

            head.addView(typePick, new LinearLayout.LayoutParams(-1, dp(act, 20)));

            LinearLayout l2 = new LinearLayout(act);
            l2.setOrientation(LinearLayout.HORIZONTAL);
            l2.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams l2lp = new LinearLayout.LayoutParams(-1, -2);
            l2lp.topMargin = dp(act, 5);
            head.addView(l2, l2lp);
            TextView lab2 = label("档位");
            levelLab = lab2;
            lab2.setTextSize(12);
            l2.addView(lab2, new LinearLayout.LayoutParams(0, dp(act, 20), 1f));
            l2.addView(levelPick, new LinearLayout.LayoutParams(dp(act, 64), dp(act, 22)));
        } else {
            head = new LinearLayout(act);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(nameLabel("脚本类型"));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(act, 26), 1f);
            tlp.leftMargin = dp(act, 5);
            head.addView(typePick, tlp);
            LinearLayout.LayoutParams llp0 = new LinearLayout.LayoutParams(dp(act, 54), dp(act, 26));
            llp0.leftMargin = dp(act, 5);
            head.addView(levelPick, llp0);
            head.addView(help, rightLp());
        }
        body.addView(head, rowLp());
        body.addView(rows);

        rebuild();

        View div2 = new View(act);
        div2.setBackgroundColor(C_DIV);
        card.addView(div2, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout footer = new LinearLayout(act);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(act, 12), dp(act, 8), dp(act, 12), dp(act, 10));
        TextView cancel = footerBtn("取消");
        cancel.setTextColor(C_HINT);
        footer.addView(cancel, new LinearLayout.LayoutParams(0, dp(act, 40), 1f));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(dp(act, 8), 1);
        footer.addView(new View(act), gap);
        TextView ok = footerBtn("写入节点");
        ok.setTextColor(0xFF04101C);
        ok.setTypeface(ok.getTypeface(), android.graphics.Typeface.BOLD);
        ok.setBackgroundDrawable(box(C_BLUE, 0, dp(act, 13)));
        footer.addView(ok, new LinearLayout.LayoutParams(0, dp(act, 40), 1f));
        card.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(dlgW, -2);
        dlg.setContentView(card, cardLp);
        // T091：原来点一下卡片外面就直接关，正在改的内容全丢、还不给提示。
        // 现在外面点了不关（要关请按「取消」/「确定」），返回键则先问一句。
        dlg.setCanceledOnTouchOutside(false);
        dlg.setOnKeyListener(new DialogInterface.OnKeyListener() {
            public boolean onKey(DialogInterface dg, int code, KeyEvent ev) {
                if (code == KeyEvent.KEYCODE_BACK && ev.getAction() == KeyEvent.ACTION_UP) {
                    new AlertDialog.Builder(act, R.style.ABDialog)
                            .setTitle("还没保存")
                            .setMessage("这一步的改动还没写进列表，返回就会丢掉。")
                            .setPositiveButton("继续编辑", null)
                            .setNegativeButton("丢掉改动", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface x, int w) { dlg.dismiss(); }
                            })
                            .show();
                    return true;
                }
                return false;
            }
        });

        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.32f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }

        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                JSONObject s = ScriptStore.newStep(TYPES[typeIdx][0]);
                try {
                    collect(s);
                    if (!validate(s)) return;
                } catch (Exception e) {
                    Toast.makeText(act, "保存失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
                    return;
                }
                try {
                    if (pos >= 0) steps.put(pos, s); else steps.put(s);
                } catch (Exception ignored) { }
                histPush("enter_site", s.optString("enter_site", ""));
                histPush("text_clicked", s.optString("text_clicked", ""));
                cb.onSaved();
                dlg.dismiss();
            }
        });

        dlg.show();
        int maxH = (int) (act.getResources().getDisplayMetrics().heightPixels * 0.82f);
        int total = card.getHeight();
        if (total > maxH) {
            int svh = Math.max(dp(act, 120), maxH - (total - sv.getHeight()));
            sv.getLayoutParams().height = svh;
            card.requestLayout();
        }
        Window ww = dlg.getWindow();
        if (ww != null) {
            int h = ww.getAttributes().height;
            ww.setLayout(dlgW, h);
            WindowManager.LayoutParams gg = ww.getAttributes();
            // 不再居中：键盘一弹就把输入框盖在下面。改成顶部锚定，键盘出现时窗口还能被顶起来
            gg.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            gg.x = 0;
            gg.y = dp(act, 48);
            if (anchor != null) {
                int[] loc = new int[2];
                anchor.getLocationOnScreen(loc);
                int screenH = act.getResources().getDisplayMetrics().heightPixels;
                int cardH = Math.min(card.getHeight(), maxH);
                int below = screenH - (loc[1] + anchor.getHeight()) - dp(act, 8);
                int above = loc[1] - dp(act, 8);
                if (below >= dp(act, 180)) {
                    // 贴在该行正下方
                    gg.y = loc[1] + anchor.getHeight() + dp(act, 2);
                    if (cardH > below) {
                        int svh = Math.max(dp(act, 90), below - (cardH - Math.min(sv.getHeight(), maxH)));
                        sv.getLayoutParams().height = svh;
                        card.requestLayout();
                    }
                } else if (above >= dp(act, 200)) {
                    // 下方不够就翻到该行上方，底边贴着这一行的顶
                    gg.y = Math.max(dp(act, 8), above - Math.min(cardH, above - dp(act, 4)));
                }
            }
            ww.setAttributes(gg);
            try {
                ww.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                        | WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED);
            } catch (Throwable ignored) { }
        }
    }

    /* ---------------- T099 字段历史值 ---------------- */

    private boolean histKeys(String key) {
        return "enter_site".equals(key) || "text_clicked".equals(key);
    }

    private java.io.File histFile() {
        return new java.io.File(act.getFilesDir(), "ab_hist.txt");
    }

    /** 一行一条：key<TAB>value，同一字段只留最近 5 条不同的 */
    private java.util.List<String> histGet(String key) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        if (key == null || key.length() == 0) return out;
        try {
            java.io.File f = histFile();
            if (!f.exists()) return out;
            java.io.BufferedReader br = new java.io.BufferedReader(
                    new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
            String ln;
            while ((ln = br.readLine()) != null) {
                int t = ln.indexOf('\t');
                if (t <= 0) continue;
                if (!ln.substring(0, t).equals(key)) continue;
                String v = ln.substring(t + 1);
                if (v.length() == 0 || out.contains(v)) continue;
                out.add(v);
                if (out.size() >= 5) break;
            }
            br.close();
        } catch (Throwable ignored) { }
        return out;
    }

    private void histPush(String key, String val) {
        if (!histKeys(key)) return;
        val = val == null ? "" : val.trim();
        if (val.length() == 0) return;
        try {
            java.util.List<String> old = new java.util.ArrayList<String>();
            java.io.File f = histFile();
            if (f.exists()) {
                java.io.BufferedReader br = new java.io.BufferedReader(
                        new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
                String ln;
                while ((ln = br.readLine()) != null) if (ln.trim().length() > 0) old.add(ln);
                br.close();
            }
            java.util.List<String> keep = new java.util.ArrayList<String>();
            keep.add(key + "\t" + val);
            int same = 0;
            for (String ln : old) {
                int t = ln.indexOf('\t');
                String k = t > 0 ? ln.substring(0, t) : "";
                String v = t > 0 ? ln.substring(t + 1) : "";
                if (k.equals(key)) {
                    if (v.equals(val)) continue;
                    same++;
                    if (same >= 5) continue;
                }
                keep.add(ln);
            }
            java.io.BufferedWriter bw = new java.io.BufferedWriter(
                    new java.io.OutputStreamWriter(new java.io.FileOutputStream(f), "UTF-8"));
            for (String ln : keep) { bw.write(ln); bw.write("\n"); }
            bw.close();
        } catch (Throwable ignored) { }
    }

    /** 历史值小卡片，点一条直接回填 */
    private void showHist(final EditText et, final String key) {
        final java.util.List<String> vals = histGet(key);
        if (vals.isEmpty()) {
            Toast.makeText(act, "这个字段还没有历史值，先存几条再说", Toast.LENGTH_SHORT).show();
            return;
        }
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(box(C_CARD, 0, 0));
        int pad = dp(act, 10);

        TextView t = new TextView(act);
        t.setText("最近用过的 " + vals.size() + " 条");
        t.setTextSize(12.5f);
        t.setTextColor(0xFF9AA1AC);
        t.setPadding(pad, pad, pad, dp(act, 4));
        card.addView(t);

        for (int i = 0; i < vals.size(); i++) {
            final String v = vals.get(i);
            TextView it = new TextView(act);
            String show = v.length() > 40 ? v.substring(0, 40) + "…" : v;
            it.setText(show);
            it.setTextSize(13);
            it.setTextColor(C_WHITE);
            it.setSingleLine(true);
            it.setPadding(pad, dp(act, 8), pad, dp(act, 8));
            it.setBackgroundDrawable(box(0x1EFFFFFF, 0, dp(act, 6)));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
            ilp.topMargin = dp(act, 3);
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) {
                    et.setText(v);
                    et.setSelection(et.getText().length());
                    d.dismiss();
                }
            });
            card.addView(it, ilp);
        }

        TextView cl = new TextView(act);
        cl.setText("清空这个字段的历史");
        cl.setTextSize(12f);
        cl.setTextColor(0xFFFF7B7B);
        cl.setGravity(Gravity.CENTER);
        cl.setPadding(pad, dp(act, 9), pad, dp(act, 9));
        cl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    java.io.File f = histFile();
                    java.util.List<String> keep = new java.util.ArrayList<String>();
                    java.io.BufferedReader br = new java.io.BufferedReader(
                            new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
                    String ln;
                    while ((ln = br.readLine()) != null) {
                        int tt = ln.indexOf('\t');
                        if (tt > 0 && ln.substring(0, tt).equals(key)) continue;
                        if (ln.trim().length() > 0) keep.add(ln);
                    }
                    br.close();
                    java.io.BufferedWriter bw = new java.io.BufferedWriter(
                            new java.io.OutputStreamWriter(new java.io.FileOutputStream(f), "UTF-8"));
                    for (String ln2 : keep) { bw.write(ln2); bw.write("\n"); }
                    bw.close();
                } catch (Throwable ignored) { }
                d.dismiss();
                Toast.makeText(act, "已清空该字段的历史", Toast.LENGTH_SHORT).show();
            }
        });
        card.addView(cl);
        d.setContentView(card, new LinearLayout.LayoutParams((int) (dlgW * 0.92f), -2));
        d.setCanceledOnTouchOutside(true);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.28f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            lp.gravity = Gravity.CENTER;
        }
        d.show();
    }

    /** 把 v2 之前只存 param/before/after/wait 的老脚本，映射成新字段，便于编辑时回显 */
    private static JSONObject seed(JSONObject old) {
        JSONObject o;
        try { o = new JSONObject(old.toString()); } catch (Exception e) { return old; }
        String type = o.optString("type");
        String param = o.optString("param", "");
        try {
            if (ScriptStore.T_CLICK_TEXT.equals(type) || ScriptStore.T_COMPARE_NUM.equals(type)) {
                if (o.optString("text_clicked", "").length() == 0) o.put("text_clicked", param);
                if (o.optString("text_appear", "").length() == 0) o.put("text_appear", o.optString("wait", ""));
                if (o.optString("text_behind", "").length() == 0) o.put("text_behind", o.optString("before", ""));
                if (o.optString("text_before", "").length() == 0) o.put("text_before", o.optString("after", ""));
            } else if (ScriptStore.T_SUBMIT.equals(type)) {
                if (o.optString("inputlist", "").length() == 0) o.put("inputlist", param);
                if (o.optString("but_str", "").length() == 0) o.put("but_str", o.optString("btn", ""));
                if (!o.has("input_regex")) o.put("input_regex", o.optBoolean("regex", false));
                if (!o.has("submit_empty")) o.put("submit_empty", o.optBoolean("keep", false));
            } else if (ScriptStore.T_RUN_LOCAL.equals(type) || ScriptStore.T_CHANGE_SCRIPT.equals(type)) {
                if (o.optString("script_name", "").length() == 0) o.put("script_name", param);
            } else if (ScriptStore.T_RUN_PLUGIN.equals(type)) {
                if (o.optString("plugin", "").length() == 0) o.put("plugin", param);
            } else if (ScriptStore.T_GOTO.equals(type) || ScriptStore.T_NEW_WINDOW.equals(type)) {
                if (o.optString("enter_site", "").length() == 0) o.put("enter_site", param);
            } else if (ScriptStore.T_LOGIC_TEXT.equals(type)) {
                if (o.optString("text_appear", "").length() == 0) o.put("text_appear", param);
            } else if (ScriptStore.T_NOTICE.equals(type) || ScriptStore.T_CLIP.equals(type)) {
                if (o.optString("content", "").length() == 0) o.put("content", param);
            } else if (ScriptStore.T_JS.equals(type)) {
                if (o.optString("code", "").length() == 0) o.put("code", param);
            } else if (ScriptStore.T_SCRIPT_INFO.equals(type)) {
                if (o.optString("info", "").length() == 0) o.put("info", param);
            } else if (ScriptStore.T_TEXT_REPLACE.equals(type)) {
                if (o.optString("old_text", "").length() == 0) o.put("old_text", param);
            }
        } catch (Exception ignored) { }
        return o;
    }

    /** 窄屏（1/3 屏宽）：字段名在上、输入框在下 */
    private View buildRowNarrow(String key, String name, String kind, boolean req) {
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView lab = label(name);
        lab.setTextSize(12);
        top.addView(lab, new LinearLayout.LayoutParams(0, dp(act, 20), 1f));
        top.addView(infoBtn(infoFor(key)), new LinearLayout.LayoutParams(dp(act, 18), dp(act, 18)));
        col.addView(top, new LinearLayout.LayoutParams(-1, -2));

        if ("D".equals(kind)) {
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            EditText et = input(1, false);
            et.setHint("选填");
            String dv = cur != null ? cur.optString(key, "") : "";
            et.setText(dv);
            row.addView(et, new LinearLayout.LayoutParams(0, dp(act, 20), 1f));
            Pick unit = picker(UNITS, cur != null ? cur.optInt("unit", 0) : 0, null);
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(dp(act, 52), dp(act, 20));
            ulp.leftMargin = dp(act, 4);
            row.addView(unit, ulp);
            col.addView(row, new LinearLayout.LayoutParams(-1, -2));
            bind(key, "T", et);
            bind("unit", "P", unit);
            return col;
        }

        if ("O".equals(kind)) {
            LinearLayout orow = new LinearLayout(act);
            orow.setOrientation(LinearLayout.HORIZONTAL);
            orow.setGravity(Gravity.CENTER_VERTICAL);
            orow.addView(nameLabel(name), new LinearLayout.LayoutParams(dp(act, 74), dp(act, 20)));
            final Pick opk = picker(optionsFor(key), cur != null ? cur.optInt(key, 0) : 0, null);
            LinearLayout.LayoutParams oplp = new LinearLayout.LayoutParams(0, dp(act, 20), 1f);
            oplp.leftMargin = dp(act, 4);
            orow.addView(opk, oplp);
            bind(key, "P", opk);
            col.addView(orow, new LinearLayout.LayoutParams(-1, -2));
            return col;
        }

        if ("S".equals(kind)) {
            EditText num = input(1, false);
            num.setHint("");
            if (cur != null && cur.optInt(key, 0) != 0) num.setText(String.valueOf(cur.optInt(key)));
            col.addView(num, new LinearLayout.LayoutParams(-1, dp(act, 20)));
            Pick judge = picker(NUM_JUDGE, cur != null ? cur.optInt(key + "_pos", 0) : 0, null);
            LinearLayout.LayoutParams jlp = new LinearLayout.LayoutParams(-1, dp(act, 20));
            jlp.topMargin = dp(act, 4);
            col.addView(judge, jlp);
            bind(key + "_pos", "P", judge);
            bind(key, "T", num);
            return col;
        }

        EditText et = input("N".equals(kind) ? 1 : 0, false);
        String h = CAP_HINT.get(key);
        et.setHint(h != null ? h : (req ? "必填" : "选填"));
        String v0 = cur != null ? cur.optString(key, "") : "";

        et.setText(v0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(act, 20));
        lp.topMargin = dp(act, 2);
        col.addView(et, lp);
        bind(key, "T", et);
        return col;
    }

    private void rebuild() {
        boolean lv = levelsFor(typeIdx);
        if (levelLab != null) levelLab.setVisibility(lv ? View.VISIBLE : View.GONE);
        if (levelPickRef != null) levelPickRef.setVisibility(lv ? View.VISIBLE : View.GONE);
        if (levelPickRef != null)
            levelPickRef.setTextColor(levelIdx == 0 ? C_WHITE : 0xFF7B92FF);
        rows.removeAllViews();
        bKeys.clear();
        bViews.clear();
        for (String[] f : fieldsOf(TYPES[typeIdx][2])) {
            if (!showAt(f[4])) continue;
            View row = buildRow(f[0], f[1], f[2], f[3].equals("1"));
            rows.addView(row, rowLp());
        }
        if (rows.getChildCount() == 0) {
            TextView t = new TextView(act);
            t.setText("当前档位没有可填项");
            t.setTextSize(13);
            t.setTextColor(0xFF9AA1AC);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(act, 12), 0, dp(act, 12));
            rows.addView(t);
        }
    }

    private static final String[] CAP_MODES = { "自动识别（内置）", "打码接口" };

    /** 验证码相关字段的输入占位提示 */
    private static final java.util.HashMap<String, String> CAP_HINT = new java.util.HashMap<String, String>();
    /** 验证码相关字段下方的灰色说明 */
    private static final java.util.HashMap<String, String> CAP_NOTE = new java.util.HashMap<String, String>();
    static {
        CAP_HINT.put("cap_rule", "如 4位字母数字 / 算式");
        CAP_HINT.put("cap_api", "接口地址，选「打码接口」才填");
        CAP_HINT.put("cap_key", "密钥，选「打码接口」才填");
        CAP_HINT.put("cap_input_index", "第几个输入框，默认 3");
        CAP_HINT.put("cap_anchor", "验证码图前的那段文字，可不填");
        CAP_NOTE.put("cap_inline", "开启后本步先识别验证码并写入指定输入框，再执行下面的填值与提交；不用再加单独的验证码步骤");
        CAP_NOTE.put("cap_input_index", "从页面可见输入框算起：账号 1、密码 2、验证码 3");
        CAP_NOTE.put("cap_anchor", "页面有多张图片时，用验证码图前的一段文字帮它定位");

        CAP_NOTE.put("cap_mode", "自动识别＝App 自己认，免费但准确率一般；打码接口＝第三方平台，最准");
        CAP_NOTE.put("cap_rule", "写位数和类型，留空＝4 位字母数字；只认字母数字，不会把 a×b 算成结果；算式码请写「算式」");
        CAP_NOTE.put("cap_api", "打码平台接口地址，只在「打码接口」方式下生效");
        CAP_NOTE.put("cap_key", "打码平台的密钥，与接口地址配套");
    }

    private static String[] optionsFor(String key) {
        if ("cap_mode".equals(key)) return CAP_MODES;
        return NUM_JUDGE;
    }

    private static boolean levelsFor(int t) {
        String[][] f = fieldsOf(TYPES[t][2]);
        for (String[] r : f) if (!"a".equals(r[4])) return true;
        return false;
    }

    /** 自写插件：名称 + JS 代码，存 ab_ui/plugins（每行 名称|代码） */
    private void writePlugin(final EditText target) {
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(act, 12), dp(act, 8), dp(act, 12), dp(act, 8));
        final EditText nm = input(0, false);
        nm.setHint("插件名称，如：自动答题");
        nm.setTextSize(13);
        final EditText code = input(0, false);
        code.setHint("JS 代码，可用 AB.clickText('登录') 等接口");
        code.setTextSize(12.5f);
        code.setMinLines(5);
        TextView tip = new TextView(act);
        tip.setText("保存后在「执行插件」里选它就能用");
        tip.setTextSize(11.5f);
        tip.setTextColor(0xFF9AA1AC);
        col.addView(nm, new LinearLayout.LayoutParams(-1, dp(act, 36)));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, dp(act, 130));
        clp.topMargin = dp(act, 6);
        col.addView(code, clp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(act, 6);
        col.addView(tip, tlp);
        new android.app.AlertDialog.Builder(act).setTitle("写插件").setView(col)
                .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        String n2 = nm.getText().toString().trim();
                        String c2 = code.getText().toString().trim();
                        if (n2.length() == 0 || c2.length() == 0) { Toast.makeText(act, "名称和代码都要填", Toast.LENGTH_SHORT).show(); return; }
                        android.content.SharedPreferences sp = act.getSharedPreferences("ab_ui", 0);
                        sp.edit().putString("plugins", sp.getString("plugins", "") + n2 + "|" + c2 + "\n").apply();
                        target.setText(n2);
                        Toast.makeText(act, "插件「" + n2 + "」已保存", Toast.LENGTH_SHORT).show();
                    }
                }).setNegativeButton("取消", null).show();
    }

    /** 档位/类型切换后：把滚动区高度重新按内容算一遍，让新增的行能看见，并回到顶部 */
    private void refitBody() {
        if (bodySv == null || hlCard == null) return;
        final int screenH = act.getResources().getDisplayMetrics().heightPixels;
        final int maxH = (int) (screenH * 0.82f);
        bodySv.post(new Runnable() {
            public void run() {
                LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) bodySv.getLayoutParams();
                p.height = -2;
                bodySv.setLayoutParams(p);
                hlCard.requestLayout();
                hlCard.post(new Runnable() {
                    public void run() {
                        int total = hlCard.getHeight();
                        if (total > maxH) {
                            int svh = Math.max(dp(act, 110), maxH - (total - bodySv.getHeight()));
                            LinearLayout.LayoutParams p2 = (LinearLayout.LayoutParams) bodySv.getLayoutParams();
                            p2.height = svh;
                            bodySv.setLayoutParams(p2);
                        }
                        bodySv.scrollTo(0, 0);
                    }
                });
            }
        });
    }

    private boolean showAt(String mask) {
        if (mask == null || mask.equals("a")) return true;
        if (mask.equals("np")) return levelIdx >= 1;
        return levelIdx >= 2;
    }

    private LinearLayout.LayoutParams rowLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(act, 3);
        return lp;
    }

    /** 右侧单位列占位：让没有单位按钮的行，输入框右边缘也和「执行延迟」行对齐 */
    private View slotHole() {
        View v = new View(act);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(act, 62), 1);
        lp.leftMargin = dp(act, 5);
        v.setLayoutParams(lp);
        return v;
    }

    private LinearLayout.LayoutParams rightLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(act, 20), dp(act, 20));
        lp.leftMargin = dp(act, 5);
        return lp;
    }

    private View buildRow(String key, String name, String kind, boolean req) {
        if (narrow && ("T".equals(kind) || "N".equals(kind) || "D".equals(kind) || "S".equals(kind))) {
            return buildRowNarrow(key, name, kind, req);
        }

        if ("X".equals(kind)) {
            TextView t = new TextView(act);
            t.setText(name);
            t.setTextSize(12.5f);
            t.setTextColor(C_BLUE);
            t.setPadding(dp(act, 2), dp(act, 4), 0, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(act, 7);
            t.setLayoutParams(lp);
            return t;
        }

        if ("M".equals(kind)) {
            LinearLayout col = new LinearLayout(act);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView lab = label(name);
            col.addView(lab);
            EditText et = input(0, true);
            et.setText(cur != null ? cur.optString(key, "") : "");
            et.setHint("可填写注意事项、使用条件、作者等，仅作备注用");
            et.setMinLines(2);
            et.setGravity(Gravity.TOP | Gravity.LEFT);
            et.setPadding(dp(act, 9), dp(act, 8), dp(act, 9), dp(act, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(act, 6);
            col.addView(et, lp);
            bind(key, "T", et);
            return col;
        }

        if ("L".equals(kind)) {
            LinearLayout col = new LinearLayout(act);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout h = new LinearLayout(act);
            h.setOrientation(LinearLayout.HORIZONTAL);
            h.setGravity(Gravity.CENTER_VERTICAL);
            h.addView(nameLabel(name));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(act, 24), dp(act, 24));
            hlp.leftMargin = dp(act, 2);
            h.addView(infoBtn("把每一行的内容按顺序填进页面的第 1、2、3 个输入框"), hlp);
            col.addView(h);

            final LinearLayout list = new LinearLayout(act);
            list.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, -2);
            llp.topMargin = dp(act, 4);
            col.addView(list, llp);

            String exist = cur != null ? cur.optString(key, "") : "";
            String[] one = exist.split("\n");
            for (String v : one) addInputRow(list, v);
            if (list.getChildCount() == 0) addInputRow(list, "");

            TextView add = new TextView(act);
            add.setText("＋  增加一个输入框");
            add.setTextSize(12.5f);
            add.setTextColor(C_BLUE);
            add.setPadding(dp(act, 2), dp(act, 7), dp(act, 2), dp(act, 2));
            add.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { addInputRow(list, ""); }
            });
            col.addView(add);
            bind(key, "L", list);
            return col;
        }

        if ("F".equals(kind)) {
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(nameLabel(name));
            final EditText et = input(0, false);
            et.setHint(req ? "必填" : "选填");
            et.setText(cur != null ? cur.optString(key, "") : "");
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, dp(act, 20), 1f);
            elp.leftMargin = dp(act, 2);
            row.addView(et, elp);
            TextView pk = new TextView(act);
            pk.setText("选择脚本");
            pk.setTextSize(11.5f);
            pk.setSingleLine(true);
            pk.setTextColor(C_WHITE);
            pk.setGravity(Gravity.CENTER);
            pk.setBackgroundDrawable(box(C_BTN_BG, C_BTN_BORDER, dp(act, 4)));
            LinearLayout.LayoutParams pklp = new LinearLayout.LayoutParams(dp(act, 62), dp(act, 20));
            pklp.leftMargin = dp(act, 5);
            row.addView(pk, pklp);
            pk.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    java.util.List<String> names = new java.util.ArrayList<String>();
                    if ("plugin".equals(key)) {
                        for (String x : com.vmb.auto.MainActivity.PLUGINS) names.add(x);
                        for (String x : com.vmb.auto.MainActivity.customPluginNames(act)) names.add("自写 · " + x);
                        names.add("＋ 写一个新插件…");
                    } else {
                        names.addAll(com.vmb.auto.MainActivity.listScriptFiles(act));
                    }
                    if (names.isEmpty()) {
                        Toast.makeText(act, "还没有保存过的脚本集，请先在面板里「保存」", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    pickScript(et, names, "plugin".equals(key), pk);
                }
            });
            row.addView(infoBtn(infoFor(key)), rightLp());
            bind(key, "T", et);
            return row;
        }

        if ("B".equals(kind)) {
            LinearLayout wrap = new LinearLayout(act);
            wrap.setOrientation(LinearLayout.HORIZONTAL);
            wrap.setGravity(Gravity.RIGHT);
            TextView bt = new TextView(act);
            String t = ScriptStore.T_GOTO.equals(TYPES[typeIdx][0]) ? (narrow ? "＋ 批量网址" : "＋ 批量添加网址") : (narrow ? "＋ 批量文字" : "＋ 批量添加文字");
            bt.setText(t);
            bt.setTextSize(narrow ? 11f : 12.5f);
            bt.setSingleLine(true);
            bt.setTextColor(C_WHITE);
            bt.setGravity(Gravity.CENTER);
            bt.setPadding(dp(act, 10), dp(act, 5), dp(act, 10), dp(act, 5));
            bt.setBackgroundDrawable(box(C_BLUE, 0, dp(act, 4)));
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { batchAdd(); }
            });
            wrap.addView(bt);
            return wrap;
        }

        if ("C".equals(kind)) {
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            Check chk = new Check(act);
            chk.setLabel(name);
            chk.setChecked(cur != null && cur.optBoolean(key, false));
            row.addView(chk, new LinearLayout.LayoutParams(0, dp(act, 22), 1f));
            row.addView(infoBtn(infoFor(key)), rightLp());
            bind(key, "C", chk);
            return row;
        }

        // 常规行：字段名 / 控件 / ?
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(nameLabel(name));

        if ("D".equals(kind)) {
            EditText et = input(1, false);
            et.setHint("选填");
            String dv = "";
            if (cur != null) { int di = cur.optInt("delay", 0); if (di > 0) dv = String.valueOf(di); }
            et.setText(dv);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(act, 20), 1f);
            lp.leftMargin = dp(act, 2);
            row.addView(et, lp);
            Pick unit = picker(UNITS, cur != null ? cur.optInt("unit", 0) : 0, null);
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(dp(act, 62), dp(act, 20));
            ulp.leftMargin = dp(act, 5);
            row.addView(unit, ulp);
            row.addView(infoBtn(infoFor(key)), rightLp());
            bind(key, "T", et);
            bind("unit", "P", unit);
            return row;
        }

        if ("S".equals(kind)) {
            String[] ent = NUM_JUDGE;
            Pick judge = picker(ent, cur != null ? cur.optInt(key + "_pos", 0) : 0, null);
            LinearLayout.LayoutParams jlp = new LinearLayout.LayoutParams(0, dp(act, 20), 1f);
            jlp.leftMargin = dp(act, 2);
            row.addView(judge, jlp);
            EditText num = input(1, false);
            num.setHint("");
            if (cur != null && cur.optInt(key, 0) != 0) num.setText(String.valueOf(cur.optInt(key)));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, dp(act, 20), 1f);
            nlp.leftMargin = dp(act, 2);
            row.addView(num, nlp);
            row.addView(slotHole());
            row.addView(infoBtn(infoFor(key)), rightLp());
            bind(key + "_pos", "P", judge);
            bind(key, "T", num);
            return row;
        }

        if ("O".equals(kind)) {
            final Pick opk = picker(optionsFor(key), cur != null ? cur.optInt(key, 0) : 0, null);
            LinearLayout.LayoutParams oplp = new LinearLayout.LayoutParams(0, dp(act, 20), 1f);
            oplp.leftMargin = dp(act, 2);
            row.addView(opk, oplp);
            row.addView(slotHole());
            row.addView(infoBtn(infoFor(key)), rightLp());
            bind(key, "P", opk);
            return row;
        }

        EditText et = input("N".equals(kind) ? 1 : 0, false);
        String h = CAP_HINT.get(key);
        et.setHint(h != null ? h : (req ? "必填" : "选填"));
        String v1 = cur != null ? cur.optString(key, "") : "";

        et.setText(v1);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(act, 20), 1f);
        lp.leftMargin = dp(act, 2);
        row.addView(et, lp);
        // T099：网址/点击文字这两个天天复用的字段，给一个「历史」按钮，点开是最近 5 条
        if (histKeys(key)) {
            TextView hb = new TextView(act);
            hb.setText("历史");
            hb.setTextSize(11f);
            hb.setSingleLine(true);
            hb.setTextColor(C_WHITE);
            hb.setGravity(Gravity.CENTER);
            hb.setBackgroundDrawable(box(C_BTN_BG, C_BTN_BORDER, dp(act, 4)));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(act, 40), dp(act, 20));
            hlp.leftMargin = dp(act, 5);
            row.addView(hb, hlp);
            hb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showHist(et, key); }
            });
        } else {
            row.addView(slotHole());
        }
        row.addView(infoBtn(infoFor(key)), rightLp());
        bind(key, "T", et);
        return row;
    }

    private void addInputRow(final LinearLayout list, String value) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(act, 5);

        TextView tag = new TextView(act);
        tag.setText("输入框" + (list.getChildCount() + 1));
        tag.setTextSize(12);
        tag.setTextColor(0xFFD6DAE2);
        tag.setGravity(Gravity.CENTER_VERTICAL);
        tag.setSingleLine(true);
        row.addView(tag, new LinearLayout.LayoutParams(dp(act, 54), dp(act, 20)));

        EditText et = input(0, false);
        et.setHint("可留空=全部匹配");
        et.setText(value);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(act, 20), 1f);
        row.addView(et, lp);

        TextView del = new TextView(act);
        del.setText("⊖");
        del.setTextSize(16);
        del.setTextColor(0xFFFF7A7A);
        del.setGravity(Gravity.CENTER);
        del.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (list.getChildCount() > 1) list.removeView((View) v.getParent());
                renumberInputs(list);
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(act, 20), dp(act, 20));
        dlp.leftMargin = dp(act, 4);
        row.addView(del, dlp);
        list.addView(row, rlp);
        renumberInputs(list);
    }

    /** 增删一栏后把「输入框1、2、3…」的编号重新排好 */
    private void renumberInputs(LinearLayout list) {
        for (int i = 0; i < list.getChildCount(); i++) {
            LinearLayout r = (LinearLayout) list.getChildAt(i);
            if (r.getChildCount() > 0 && r.getChildAt(0) instanceof TextView)
                ((TextView) r.getChildAt(0)).setText("输入框" + (i + 1));
        }
    }

    /* ------------------ 收集 / 校验 ------------------ */

    private void bind(String key, String kind, View v) {
        bKeys.add(new String[] { key, kind });
        bViews.add(v);
    }

    private void collect(JSONObject s) throws Exception {
        StringBuilder inputs = new StringBuilder();
        for (int i = 0; i < bKeys.size(); i++) {
            String key = bKeys.get(i)[0];
            String kind = bKeys.get(i)[1];
            View v = bViews.get(i);
            if ("C".equals(kind)) {
                s.put(key, ((Check) v).isChecked());
            } else if ("P".equals(kind)) {
                s.put(key, ((Pick) v).index);
            } else if ("L".equals(kind)) {
                LinearLayout list = (LinearLayout) v;
                inputs.setLength(0);
                for (int j = 0; j < list.getChildCount(); j++) {
                    LinearLayout r = (LinearLayout) list.getChildAt(j);
                    String val = "";
                    for (int q = 0; q < r.getChildCount(); q++) {
                        View cv = r.getChildAt(q);
                        if (cv instanceof EditText) { val = ((EditText) cv).getText().toString().trim(); break; }
                    }
                    if (j > 0) inputs.append('\n');
                    inputs.append(val);
                }
                s.put(key, inputs.toString());
            } else {
                s.put(key, ((EditText) v).getText().toString().trim());
            }
        }
    }

    private boolean validate(JSONObject s) throws Exception {
        String type = TYPES[typeIdx][0];
        String need = null, name = null;
        if (ScriptStore.T_CLICK_TEXT.equals(type)) { need = s.optString("text_clicked", ""); name = "点击文字"; }
        else if (ScriptStore.T_SUBMIT.equals(type)) { need = s.optString("inputlist", "").replace("\n", ""); name = "输入框列表"; }
        else if (ScriptStore.T_GOTO.equals(type)) { need = s.optString("enter_site", ""); name = "进入网址"; }
        else if (ScriptStore.T_TEXT_REPLACE.equals(type)) { need = s.optString("old_text", ""); name = "原文字"; }
        else if (ScriptStore.T_LOGIC_TEXT.equals(type)) { need = s.optString("text_appear", ""); name = "出现文字"; }
        else if (ScriptStore.T_LOGIC_TIME.equals(type)) { need = s.optString("set_time", ""); name = "设定时间"; }
        else if (ScriptStore.T_NOTICE.equals(type)) { need = s.optString("content", ""); name = "提醒内容"; }
        else if (ScriptStore.T_CONTROL.equals(type)) { need = s.optString("script_sn", ""); name = "脚本序号"; }
        else if (ScriptStore.T_RUN_PLUGIN.equals(type)) { need = s.optString("plugin", ""); name = "插件"; }
        else if (ScriptStore.T_RUN_LOCAL.equals(type)) { need = s.optString("script_name", ""); name = "本地脚本集"; }
        else if (ScriptStore.T_CHANGE_SCRIPT.equals(type)) { need = s.optString("script_name", ""); name = "替换脚本集"; }
        else if (ScriptStore.T_COMPARE_NUM.equals(type)) { need = s.optString("text_clicked", "").isEmpty() ? "" : "ok"; name = "点击文字"; }
        else if (ScriptStore.T_LOGIC_NUM.equals(type) || ScriptStore.T_CAPTCHA.equals(type) || ScriptStore.T_BASE.equals(type)) { need = "ok"; }
        if (ScriptStore.T_BASE.equals(type)) { need = s.optString("param", ""); name = "全局变量"; }
        if (ScriptStore.T_WAIT_TEXT.equals(type)) { need = s.optString("param", ""); name = "等待文字"; }
        // 必填校验：原来 need/name 只算不用，空字段也能直接存进去
        if (need != null && need.trim().length() == 0) {
            Toast.makeText(act, "「" + name + "」不能为空，填好再确定", Toast.LENGTH_SHORT).show();
            return false;
        }

        // T092：进入网址校验协议，没写协议的自动补 https，带空格的直接拒绝
        if (ScriptStore.T_GOTO.equals(type)) {
            String u = s.optString("enter_site", "").trim();
            if (u.contains(" ")) {
                Toast.makeText(act, "网址里有空格，地址不可能带空格，删掉再试", Toast.LENGTH_SHORT).show();
                return false;
            }
            if (!u.contains("://")) {
                u = "https://" + u;
                s.put("enter_site", u);
                Toast.makeText(act, "已自动补成 " + u, Toast.LENGTH_SHORT).show();
            } else if (u.startsWith("http://") || u.startsWith("https://")
                    || u.startsWith("file://") || u.startsWith("about:")) {
                // 合法，原样保留
            } else {
                Toast.makeText(act, "协议只认 http / https / file，当前是「"
                        + u.substring(0, u.indexOf("://")) + "://」", Toast.LENGTH_SHORT).show();
                return false;
            }
        }

        // 同步到执行引擎使用的旧字段
        s.put("level", levelIdx);
        if (ScriptStore.T_CLICK_TEXT.equals(type)) {
            s.put("param", s.optString("text_clicked", ""));
            s.put("exact", s.optBoolean("exact", false));
            s.put("index", s.optInt("appear_num", 0));
            s.put("before", s.optString("text_behind", ""));
            s.put("after", s.optString("text_before", ""));
            s.put("wait", s.optString("text_appear", ""));
        } else if (ScriptStore.T_SUBMIT.equals(type)) {
            s.put("param", s.optString("inputlist", ""));
            s.put("btn", s.optString("but_str", ""));
            s.put("index", s.optInt("appear_num", 0));
            s.put("regex", s.optBoolean("input_regex", false));
            s.put("keep", s.optBoolean("submit_empty", false));
            s.put("auto_submit", s.optBoolean("auto_submit", false));
        } else if (ScriptStore.T_GOTO.equals(type)) {
            s.put("param", s.optString("enter_site", ""));
        } else if (ScriptStore.T_RUN_LOCAL.equals(type) || ScriptStore.T_CHANGE_SCRIPT.equals(type)) {
            s.put("param", s.optString("script_name", ""));
        } else if (ScriptStore.T_RUN_PLUGIN.equals(type)) {
            s.put("param", s.optString("plugin", ""));
        } else if (ScriptStore.T_NEW_WINDOW.equals(type) || ScriptStore.T_CLICK_IMAGE.equals(type)) {
            s.put("param", s.optString("enter_site", s.optString("window_name", "")));
            s.put("index", s.optInt("appear_num", 0));
            s.put("before", s.optString("text_behind", ""));
            s.put("after", s.optString("text_before", ""));
        } else if (ScriptStore.T_BASE.equals(type)) {
            /* 全局变量整段就是 param，绝不能被下面的通用兜底清空 */
        } else if (ScriptStore.T_JS.equals(type)) {
            s.put("param", s.optString("code", ""));
        } else if (ScriptStore.T_NOTICE.equals(type) || ScriptStore.T_CLIP.equals(type)) {
            s.put("param", s.optString("content", ""));
        } else if (ScriptStore.T_SCRIPT_INFO.equals(type)) {
            s.put("param", s.optString("info", ""));
        } else if (ScriptStore.T_WAIT_TEXT.equals(type)) {
            /* 等待文字字段本身就是 param */
        } else if (ScriptStore.T_TEXT_REPLACE.equals(type)) {
            s.put("param", s.optString("old_text", ""));
        } else {
            s.put("param", s.optString("text_clicked", s.optString("old_text", s.optString("content", ""))));
        }

        int dl = 0;
        try { dl = Integer.parseInt(s.optString("delay", "0")); } catch (Exception ignored) { }
        int unit = s.optInt("unit", 0);
        if (unit == 1) dl *= 1000;
        else if (unit == 2) dl *= 60000;
        s.put("delay", dl);
        return true;
    }

    /* ------------------ 批量添加 ------------------ */

    private void batchAdd() {
        final boolean gotoType = ScriptStore.T_GOTO.equals(TYPES[typeIdx][0]);
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(box(C_CARD, 0, 0));
        int pad = dp(act, 10);

        TextView t = new TextView(act);
        t.setText(gotoType ? "批量添加进入网址" : "批量添加点击文字");
        t.setTextSize(15);
        t.setTextColor(C_WHITE);
        t.setPadding(pad, pad, pad, pad);
        card.addView(t);

        View div = new View(act);
        div.setBackgroundColor(C_DIV);
        LinearLayout.LayoutParams dv = new LinearLayout.LayoutParams(-1, 1);
        dv.leftMargin = pad;
        dv.rightMargin = pad;
        card.addView(div, dv);

        final LinearLayout rows = new LinearLayout(act);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(pad, dp(act, 6), pad, dp(act, 6));

        final ScrollView sv = new ScrollView(act);
        sv.setFadingEdgeLength(0);
        sv.addView(rows, new LinearLayout.LayoutParams(-1, -2));
        final int maxSh = (int) (act.getResources().getDisplayMetrics().heightPixels * 0.4f);
        fitSv = new Runnable() {
            public void run() {
                int n = Math.max(1, rows.getChildCount());
                LinearLayout.LayoutParams p2 = (LinearLayout.LayoutParams) sv.getLayoutParams();
                p2.height = Math.min(maxSh, n * dp(act, 40) + dp(act, 10));
                sv.setLayoutParams(p2);
            }
        };
        card.addView(sv, new LinearLayout.LayoutParams(-1, dp(act, 50)));

        final java.util.List<EditText[]> rowEdits = new java.util.ArrayList<EditText[]>();
        final java.util.List<View> rowViews = new java.util.ArrayList<View>();

        // 原版 script_mutiadd_click：一行 =「出现」输入框「点击」输入框（白色 16sp 标签，输入框左右各占一半）
        final Runnable addRow = new Runnable() {
            public void run() {
                final LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                final EditText a1 = input(0, false);
                a1.setTextSize(13.5f);
                a1.setHint("出现(可空)");
                final EditText a2 = input(0, false);
                a2.setTextSize(13.5f);
                a2.setHint("点击文字");
                TextView l1 = new TextView(act);
                l1.setText("出现");
                l1.setTextSize(14);
                l1.setTextColor(C_WHITE);
                l1.setGravity(Gravity.CENTER);
                TextView l2 = new TextView(act);
                l2.setText("点击");
                l2.setTextSize(14);
                l2.setTextColor(C_WHITE);
                l2.setGravity(Gravity.CENTER);
                TextView del = new TextView(act);
                del.setText("－");
                del.setTextSize(15);
                del.setTextColor(0xFFFF8A80);
                del.setGravity(Gravity.CENTER);
                del.setBackgroundDrawable(box(0xFF4A4C52, 0xFF7A7E86, dp(act, 4)));

                LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, dp(act, 20), 1f);
                elp.leftMargin = dp(act, 5);
                row.addView(l1, new LinearLayout.LayoutParams(-2, dp(act, 20)));
                row.addView(a1, elp);
                LinearLayout.LayoutParams elp2 = new LinearLayout.LayoutParams(0, dp(act, 20), 1f);
                elp2.leftMargin = dp(act, 5);
                row.addView(l2, new LinearLayout.LayoutParams(-2, dp(act, 20)));
                row.addView(a2, elp2);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(act, 20), dp(act, 20));
                dlp.leftMargin = dp(act, 5);
                row.addView(del, dlp);

                rows.addView(row, new LinearLayout.LayoutParams(-1, -2));
                rowEdits.add(new EditText[]{ a1, a2 });
                rowViews.add(row);
                del.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        rows.removeView(row);
                        rowEdits.remove(new EditText[]{ a1, a2 });
                        rowViews.remove(row);
                        fitSv.run();
                    }
                });
            }
        };

        final Runnable addSiteRow = new Runnable() {
            public void run() {
                final LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                final EditText et = input(0, false);
                et.setTextSize(13.5f);
                et.setHint("网址(必填)");
                et.setSingleLine(true);
                LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, dp(act, 20), 1f);
                row.addView(et, elp);
                TextView bk = new TextView(act);
                bk.setText("书签");
                bk.setTextSize(11.5f);
                bk.setTextColor(C_WHITE);
                bk.setGravity(Gravity.CENTER);
                bk.setSingleLine(true);
                bk.setBackgroundDrawable(box(C_BTN_BG, C_BTN_BORDER, dp(act, 4)));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(act, 44), dp(act, 20));
                blp.leftMargin = dp(act, 5);
                row.addView(bk, blp);
                TextView del = new TextView(act);
                del.setText("－");
                del.setTextSize(15);
                del.setTextColor(0xFFFF8A80);
                del.setGravity(Gravity.CENTER);
                del.setBackgroundDrawable(box(0xFF4A4C52, 0xFF7A7E86, dp(act, 4)));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(act, 20), dp(act, 20));
                dlp.leftMargin = dp(act, 5);
                row.addView(del, dlp);

                rows.addView(row, new LinearLayout.LayoutParams(-1, -2));
                rowEdits.add(new EditText[]{ et, null });
                rowViews.add(row);
                bk.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        final EditText target = et;
                        final java.util.ArrayList<String[]> bm = new java.util.ArrayList<String[]>();
                        String raw2 = act.getSharedPreferences("ab_ui", 0).getString("bookmarks", "");
                        for (String line : raw2.split("\\n")) {
                            String tx = line.trim();
                            if (tx.length() == 0) continue;
                            String[] f2 = tx.split("\\|");
                            String ti = f2.length >= 2 ? f2[0] : f2[0];
                            String u2 = f2.length >= 2 ? f2[1] : f2[0];
                            bm.add(new String[]{ ti, u2 });
                        }
                        if (bm.isEmpty()) { Toast.makeText(act, "书签为空", Toast.LENGTH_SHORT).show(); return; }
                        String[] names = new String[bm.size()];
                        for (int i = 0; i < bm.size(); i++) names[i] = bm.get(i)[0] + "  " + bm.get(i)[1];
                        android.app.AlertDialog ad = new android.app.AlertDialog.Builder(act).setTitle("从书签选择")
                                .setItems(names, new android.content.DialogInterface.OnClickListener() {
                                    public void onClick(android.content.DialogInterface dd, int w) {
                                        target.setText(bm.get(w)[1]);
                                    }
                                }).create();
                        ad.show();
                        placeBelow(ad, v);
                    }
                });
                del.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        rows.removeView(row);
                        rowViews.remove(row);
                        fitSv.run();
                    }
                });
            }
        };

        int initN = gotoType ? 3 : 3;
        for (int i = 0; i < initN; i++) {
            if (gotoType) addSiteRow.run(); else addRow.run();
        }

        LinearLayout tools = new LinearLayout(act);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setPadding(pad, 0, pad, dp(act, 6));
        TextView plus = new TextView(act);
        plus.setText("＋ 增加一行");
        plus.setTextSize(13);
        plus.setTextColor(0xFF7FB4FF);
        plus.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = new TextView(act);
        minus.setText("－ 删除末行");
        minus.setTextSize(13);
        minus.setTextColor(0xFFFF8A80);
        minus.setGravity(Gravity.CENTER_VERTICAL);
        tools.addView(plus, new LinearLayout.LayoutParams(-2, dp(act, 20)));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-2, dp(act, 20));
        mlp.leftMargin = dp(act, 18);
        tools.addView(minus, mlp);
        card.addView(tools);
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (gotoType) addSiteRow.run(); else addRow.run();
                fitSv.run();
                sv.post(new Runnable() { public void run() { sv.fullScroll(View.FOCUS_DOWN); } });
            }
        });
        minus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (rows.getChildCount() <= 1) { Toast.makeText(act, "至少要留一行", Toast.LENGTH_SHORT).show(); return; }
                int last = rows.getChildCount() - 1;
                rows.removeViewAt(last);
                if (last < rowEdits.size()) rowEdits.remove(last);
                if (last < rowViews.size()) rowViews.remove(last);
                fitSv.run();
            }
        });

        View div2 = new View(act);
        div2.setBackgroundColor(C_DIV);
        card.addView(div2, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout footer = new LinearLayout(act);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = footerBtn("取消");
        cancel.setTextSize(13);
        footer.addView(cancel, new LinearLayout.LayoutParams(0, dp(act, 40), 1f));
        View vd = new View(act);
        vd.setBackgroundColor(C_DIV);
        footer.addView(vd, new LinearLayout.LayoutParams(1, -1));
        TextView ok = footerBtn("添加");
        ok.setTextSize(13);
        footer.addView(ok, new LinearLayout.LayoutParams(0, dp(act, 40), 1f));
        card.addView(footer);

        int swB = act.getResources().getDisplayMetrics().widthPixels;
        int wB = (int) (swB * 0.88f);
        d.setContentView(card, new LinearLayout.LayoutParams(wB, -2));
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.32f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }

        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final int[] pos2 = { (pos >= 0 ? pos + 1 : steps.length()) };
                int added = 0;
                for (EditText[] pair : rowEdits) {
                    try {
                        if (gotoType) {
                            String tx = pair[0].getText().toString().trim();
                            if (tx.length() == 0) continue;
                            JSONObject o = ScriptStore.newStep(ScriptStore.T_GOTO);
                            o.put("enter_site", tx);
                            o.put("param", tx);
                            o.put("delay", 0);
                            o.put("level", 0);
                            if (pos2[0] >= steps.length()) steps.put(o); else steps.put(pos2[0], o);
                        } else {
                            String appear = pair[0].getText().toString().trim();
                            String clk = pair[1] == null ? "" : pair[1].getText().toString().trim();
                            if (clk.length() == 0) continue;
                            JSONObject o = ScriptStore.newStep(ScriptStore.T_CLICK_TEXT);
                            o.put("text_clicked", clk);
                            o.put("text_appear", appear);
                            o.put("wait", appear);
                            o.put("param", clk);
                            o.put("delay", 0);
                            o.put("level", 0);
                            if (pos2[0] >= steps.length()) steps.put(o); else steps.put(pos2[0], o);
                        }
                        pos2[0]++;
                        added++;
                    } catch (Exception ignored) { }
                }
                if (added > 0) {
                    cb.onSaved();
                    Toast.makeText(act, "已批量添加 " + added + " 条脚本", Toast.LENGTH_SHORT).show();
                    d.dismiss();
                } else {
                    Toast.makeText(act, "没有可添加的内容", Toast.LENGTH_SHORT).show();
                }
            }
        });
        d.show();
    }

    /* ------------------ 控件工厂 ------------------ */

    private TextView nameLabel(String text) {
        TextView v = new TextView(act);
        v.setText(text);
        v.setTextSize(12.5f);
        v.setTextColor(C_WHITE);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setWidth(dp(act, 66));
        return v;
    }

    private TextView label(String text) {
        TextView v = new TextView(act);
        v.setText(text);
        v.setTextSize(13);
        v.setTextColor(C_WHITE);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    private EditText input(int type, boolean multiline) {
        EditText et = new EditText(act);
        et.setTextSize(12.5f);
        et.setTextColor(C_INK);
        et.setHintTextColor(C_HINT);
        et.setBackgroundDrawable(box(C_INPUT_BG, C_INPUT_BORDER, dp(act, 4)));
        et.setPadding(dp(act, 4), dp(act, 1), dp(act, 4), dp(act, 1));
        et.setSingleLine(!multiline);
        et.setIncludeFontPadding(false);
        if (multiline) {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        } else if (type == 1) {
            et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        } else {
            et.setInputType(InputType.TYPE_CLASS_TEXT);
        }
        et.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        return et;
    }

    private TextView infoBtn(final String info) {
        TextView v = new TextView(act);
        v.setText("?");
        v.setTextSize(11);
        v.setTextColor(0xFFE0E4EA);
        v.setGravity(Gravity.CENTER);
        v.setBackgroundDrawable(box(0x00000000, 0xFF8A8E96, dp(act, 9)));
        v.setTag(info);
        v.setOnClickListener(new View.OnClickListener() {
            public void onClick(View view) {
                showInfo((String) view.getTag());
            }
        });
        return v;
    }

    /* 暗色「选择脚本」列表：单击行高亮，点确定回填 */
    private void pickScript(final EditText et, final java.util.List<String> names, final boolean pluginMode, final View fromBtn) {
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(box(0xFF2B2B2D, 0, dp(act, 6)));
        int pad = dp(act, 8);

        TextView title = new TextView(act);
        title.setText(pluginMode ? "选择插件" : "选择脚本");
        title.setTextSize(14.5f);
        title.setTextColor(C_WHITE);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(pad, pad, pad, pad);
        card.addView(title);

        View div1 = new View(act);
        div1.setBackgroundColor(C_DIV);
        LinearLayout.LayoutParams dvl = new LinearLayout.LayoutParams(-1, 1);
        dvl.leftMargin = pad;
        dvl.rightMargin = pad;
        card.addView(div1, dvl);

        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(pad, dp(act, 4), pad, dp(act, 4));

        ScrollView sv = new ScrollView(act);
        sv.setFadingEdgeLength(0);
        sv.addView(list, new LinearLayout.LayoutParams(-1, -2));
        int shP = act.getResources().getDisplayMetrics().heightPixels;
        int[] al = new int[2];
        if (fromBtn != null) fromBtn.getLocationOnScreen(al);
        int headFoot = dp(act, 36) + dp(act, 41) + 2;
        int spaceBelow = shP - (al[1] + (fromBtn != null ? fromBtn.getHeight() : 0)) - dp(act, 8) - headFoot;
        int spaceAbove = al[1] - sbHeight(act) - dp(act, 8) - headFoot;
        int need = names.size() * dp(act, 34) + dp(act, 8);
        boolean below = spaceBelow >= dp(act, 130) || spaceAbove < dp(act, 130);
        int room = below ? spaceBelow : spaceAbove;
        int hh = Math.min(need, Math.max(dp(act, 100), room));
        card.addView(sv, new LinearLayout.LayoutParams(-1, hh));

        View div2 = new View(act);
        div2.setBackgroundColor(C_DIV);
        card.addView(div2, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout footer = new LinearLayout(act);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = footerBtn("取消");
        cancel.setTextSize(13);
        footer.addView(cancel, new LinearLayout.LayoutParams(0, dp(act, 40), 1f));
        View vd = new View(act);
        vd.setBackgroundColor(C_DIV);
        footer.addView(vd, new LinearLayout.LayoutParams(1, -1));
        TextView ok = footerBtn("确定");
        ok.setTextSize(13);
        footer.addView(ok, new LinearLayout.LayoutParams(0, dp(act, 40), 1f));
        card.addView(footer);

        final int[] sel = { -1 };
        String curText = et.getText().toString().trim();
        for (int i = 0; i < names.size(); i++) {
            if (names.get(i).replace("自写 · ", "").equals(curText)) sel[0] = i;
        }

        final java.util.List<TextView> rowTv = new java.util.ArrayList<TextView>();
        for (int i = 0; i < names.size(); i++) {
            final int idx = i;
            TextView tv = new TextView(act);
            tv.setText(names.get(i));
            tv.setTextSize(12.5f);
            tv.setSingleLine(true);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            tv.setGravity(Gravity.CENTER_VERTICAL);
            tv.setPadding(dp(act, 10), 0, dp(act, 10), 0);
            tv.setTextColor(C_WHITE);
            tv.setBackgroundDrawable(box(0x00000000, 0, dp(act, 3)));
            list.addView(tv, new LinearLayout.LayoutParams(-1, dp(act, 34)));
            rowTv.add(tv);
            tv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    sel[0] = idx;
                    for (int k = 0; k < rowTv.size(); k++) {
                        TextView r = rowTv.get(k);
                        boolean on = k == sel[0];
                        r.setTextColor(on ? C_BLUE : C_WHITE);
                        r.setBackgroundDrawable(box(on ? 0x1A3D7BFF : 0x00000000, 0, dp(act, 3)));
                    }
                }
            });
        }

        int swP = act.getResources().getDisplayMetrics().widthPixels;
        int bwP = fromBtn != null ? fromBtn.getWidth() : 0;
        int wP = Math.max(bwP, dp(act, 300));
        if (wP > swP - dp(act, 16)) wP = swP - dp(act, 16);
        d.setContentView(card, new LinearLayout.LayoutParams(wP, -2));
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.32f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (sel[0] < 0) { d.dismiss(); return; }
                String picked = names.get(sel[0]);
                if (picked.startsWith("＋ 写一个新插件")) { d.dismiss(); writePlugin(et); return; }
                et.setText(picked.replace("自写 · ", ""));
                d.dismiss();
            }
        });
        d.show();
        Window pw = d.getWindow();
        if (pw != null && fromBtn != null) {
            try {
                int cardH = headFoot + hh;
                int swP2 = act.getResources().getDisplayMetrics().widthPixels;
                WindowManager.LayoutParams lpp = pw.getAttributes();
                lpp.gravity = Gravity.TOP | Gravity.LEFT;
                int ax = al[0];
                if (ax + wP > swP2 - dp(act, 8)) ax = al[0] + fromBtn.getWidth() - wP;
                if (ax < dp(act, 8)) ax = dp(act, 8);
                int ay = below ? (al[1] + fromBtn.getHeight() + dp(act, 2))
                              : (al[1] - cardH - dp(act, 4));
                if (ay + cardH > shP - dp(act, 8)) ay = Math.max(sbHeight(act) + dp(act, 4), shP - cardH - dp(act, 8));
                lpp.x = ax;
                lpp.y = ay - sbHeight(act);
                pw.setAttributes(lpp);
            } catch (Throwable ignored) { }
        }
        if (sel[0] >= 0) rowTv.get(sel[0]).performClick();
    }


    /** 把弹窗贴在 anchor 的下边缘出现（底部按钮触发的弹窗不调用） */
    static int sbHeight(android.content.Context c) {
        int r = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (r > 0) return c.getResources().getDimensionPixelSize(r);
        return (int) (24 * c.getResources().getDisplayMetrics().density);
    }

    static void placeBelow(Dialog d, View anchor) {
        if (d == null || anchor == null) return;
        try {
            final Window w = d.getWindow();
            if (w == null) return;
            final int[] loc = new int[2];
            anchor.getLocationOnScreen(loc);
            final Context c = anchor.getContext();
            final int sw = c.getResources().getDisplayMetrics().widthPixels;
            final int sh = c.getResources().getDisplayMetrics().heightPixels;
            final int anchorTop = loc[1], anchorBottom = loc[1] + anchor.getHeight();
            final int anchorLeft = loc[0], anchorRight = loc[0] + anchor.getWidth();
            w.getDecorView().post(new Runnable() {
                public void run() {
                    try {
                        Window w2 = d.getWindow();
                        if (w2 == null) return;
                        View deco = w2.getDecorView();
                        View cv2 = deco.findViewById(android.R.id.content);
                        int deW = deco.getWidth();
                        int deH = deco.getHeight();
                        if (cv2 != null && cv2.getHeight() > 0) {
                            int[] cl = new int[2];
                            cv2.getLocationOnScreen(cl);
                            deH = cl[1] + cv2.getHeight() - (anchorBottom - anchor.getHeight());
                            deH = cv2.getHeight();
                        }
                        if (deW <= 0 || deH <= 0) return;
                        WindowManager.LayoutParams lp = w2.getAttributes();
                        lp.gravity = Gravity.TOP | Gravity.LEFT;
                        int[] org = new int[2];
                        try { deco.getLocationOnScreen(org); } catch (Throwable e3) { }
                        // 横向：贴按钮左缘；右侧放不下就让右缘跟按钮右缘对齐
                        int x = anchorLeft;
                        if (x + deW > sw - dp(c, 8)) x = anchorRight - deW;
                        if (x > sw - deW - dp(c, 8)) x = sw - deW - dp(c, 8);
                        if (x < dp(c, 8)) x = dp(c, 8);
                        lp.x = x - org[0];
                        // 纵向：优先贴下沿；放不下翻到上方；都放不下就压进屏幕
                        int sb = sbHeight(c);
                        int y = anchorBottom + dp(c, 2);
                        if (y + deH > sh - dp(c, 8)) {
                            int above = anchorTop - deH - dp(c, 4);
                            if (above >= sb + dp(c, 4)) y = above;
                            else if (y + deH > sh - dp(c, 8)) y = Math.max(sb + dp(c, 4), sh - deH - dp(c, 8));
                        }
                        lp.y = y - org[1] - sb;
                        w2.setAttributes(lp);
                    } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
    }

    private TextView footerBtn(String text) {
        TextView b = new TextView(act);
        b.setText(text);
        b.setTextSize(14);
        b.setTextColor(0xFFEAEAEA);
        b.setGravity(Gravity.CENTER);
        return b;
    }

    /** 原版 MySpinnerButton：带边框按钮，点开下方弹出一列 */
    static class Pick extends TextView {
        String[] items;
        int index;
        Pick(Context c) { super(c); }
    }

    interface OnPick { void picked(Pick p); }

    private Pick picker(final String[] items, int sel, final OnPick onChange) {
        final Pick p = new Pick(act);
        p.items = items;
        p.index = Math.max(0, Math.min(items.length - 1, sel));
        p.setText(items[p.index]);
        p.setTextSize(13);
        p.setTextColor(C_WHITE);
        p.setGravity(Gravity.CENTER);
        p.setSingleLine(true);
        p.setBackgroundDrawable(box(C_BTN_BG, C_BTN_BORDER, dp(act, 4)));
        p.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final Pick self = (Pick) v;
                final Dialog d = new Dialog(act);
                d.requestWindowFeature(Window.FEATURE_NO_TITLE);
                LinearLayout col = new LinearLayout(act);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setBackgroundDrawable(box(C_CARD, 0, 0));
                ScrollView sv = new ScrollView(act);
                sv.setFadingEdgeLength(0);
                LinearLayout inner = new LinearLayout(act);
                inner.setOrientation(LinearLayout.VERTICAL);
                sv.addView(inner);
                for (int i = 0; i < self.items.length; i++) {
                    final int idx2 = i;
                    TextView it = new TextView(act);
                    it.setText(self.items[i]);
                    it.setTextSize(13.5f);
                    it.setHorizontallyScrolling(true);
                    it.setTextColor(i == self.index ? 0xFF7B92FF : C_WHITE);
                    it.setPadding(dp(act, 14), 0, dp(act, 14), 0);
                    it.setGravity(Gravity.CENTER_VERTICAL);
                    it.setSingleLine(false);
                    it.setMaxLines(1);
                    it.setEllipsize(null);
                    it.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View view) {
                            self.index = idx2;
                            self.setText(self.items[idx2]);
                            d.dismiss();
                            if (onChange != null) onChange.picked(self);
                        }
                    });
                    it.setMinHeight(dp(act, 40));
                    inner.addView(it, new LinearLayout.LayoutParams(-1, dp(act, 40)));
                    View line = new View(act);
                    line.setBackgroundColor(0xFF3C3C3C);
                    inner.addView(line, new LinearLayout.LayoutParams(-1, 1));
                }
                int screenH = act.getResources().getDisplayMetrics().heightPixels;
                int need = inner.getChildCount() * dp(act, 40);
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                int wv = Math.max(v.getWidth(), dp(act, 280));
                int sw = act.getResources().getDisplayMetrics().widthPixels;
                if (loc[0] + wv > sw - dp(act, 8)) wv = sw - loc[0] - dp(act, 8);
                int room = screenH - loc[1] - v.getHeight() - dp(act, 20);
                int h = Math.min(need, Math.min(dp(act, 340), (int) (screenH * 0.52f)));
                if (room > dp(act, 120)) h = Math.min(h, room);
                if (h < dp(act, 40) * 2) h = dp(act, 40) * 2;
                sv.setLayoutParams(new LinearLayout.LayoutParams(-1, h));
                col.addView(sv, new LinearLayout.LayoutParams(-1, h));
                // 下方放不下就往上弹，避免下拉框被屏幕底边裁掉看不见
                int topY = loc[1] + v.getHeight();
                if (topY + h > screenH - dp(act, 10) && loc[1] - h > dp(act, 20)) topY = loc[1] - h - dp(act, 4);
                final int fy = topY;
                d.setContentView(col);
                d.show();
                Window w2 = d.getWindow();
                if (w2 != null) {
                    WindowManager.LayoutParams lp2 = w2.getAttributes();
                    lp2.gravity = Gravity.TOP | Gravity.LEFT;
                    int[] org = new int[2];
                    try { d.getWindow().getDecorView().getLocationOnScreen(org); } catch (Throwable e2) { }
                    lp2.x = loc[0] - org[0];
                    lp2.y = fy - org[1] - sbHeight(act);
                    lp2.dimAmount = 0.18f;
                    w2.setAttributes(lp2);
                    w2.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                    w2.setLayout(wv, h);
                }
            }
        });
        return p;
    }

    /** 勾选框：白描边方框，选中时框内显示白色对勾 */
    static class Check extends LinearLayout {
        private TextView box;
        private boolean checked;

        Check(Context c) {
            super(c);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            box = new TextView(c);
            box.setTextSize(13);
            box.setGravity(Gravity.CENTER);
            box.setTextColor(0xFFFFFFFF);
            box.setBackgroundDrawable(boxDraw(checked));
            addView(box, new LinearLayout.LayoutParams(dp(c, 19), dp(c, 19)));
            setClickable(true);
            setOnClickListener(new OnClickListener() {
                public void onClick(View v) { setChecked(!checked); }
            });
        }

        private static GradientDrawable boxDraw(boolean on) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(0x00000000);
            g.setCornerRadius(dp(ctx, 3));
            g.setStroke(dp(ctx, 1), on ? 0xFFE6EAF2 : 0xFFC9CED6);
            return g;
        }

        void setLabel(String text) {
            TextView t = new TextView(getContext());
            t.setText(text);
            t.setTextSize(11.5f);
            t.setSingleLine(true);
            t.setTextColor(0xFFFFFFFF);
            t.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(getContext(), 30));
            lp.leftMargin = dp(getContext(), 8);
            addView(t, lp);
        }

        void setChecked(boolean v) {
            checked = v;
            box.setText(v ? "✓" : "");
            box.setBackgroundDrawable(boxDraw(v));
        }

        boolean isChecked() { return checked; }
    }

    private void showInfo(String info) {
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(box(C_CARD, 0, 0));
        TextView t = new TextView(act);
        t.setText(info == null || info.length() == 0 ? "暂无说明" : info);
        t.setTextSize(14);
        t.setTextColor(0xFFE6EAF2);
        t.setLineSpacing(dp(act, 3), 1f);
        t.setPadding(dp(act, 16), dp(act, 14), dp(act, 16), dp(act, 12));
        card.addView(t);
        View div = new View(act);
        div.setBackgroundColor(C_DIV);
        card.addView(div, new LinearLayout.LayoutParams(-1, 1));
        TextView btn = footerBtn("知道了");
        btn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); }
        });
        card.addView(btn, new LinearLayout.LayoutParams(-1, dp(act, 46)));
        d.setContentView(card);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.4f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        Window w2 = d.getWindow();
        if (w2 != null) {
            w2.setLayout((int) (getScreenW() * 0.84), WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    private int getScreenW() {
        return act.getResources().getDisplayMetrics().widthPixels;
    }

    /** 字段说明：验证码相关字段的详细说明 + 原有通用说明 */
    private static String infoFor(String key) {
        String note = CAP_NOTE.get(key);
        String base = infoOf(key);
        if (note == null) return base;
        if (base == null || base.length() == 0) return note;
        return note + "\n\n" + base;
    }

    private static String infoOf(String key) {
        if ("delay".equals(key)) return "本条脚本开始执行前等待的时间，可填毫秒/秒/分钟；留空则用面板上的全局延迟";
        if ("text_appear".equals(key)) return "页面上出现这段文字之后才执行本条脚本，可用来等页面加载完";
        if ("text_behind".equals(key)) return "要找的文字必须出现在这段文字之后";
        if ("text_before".equals(key)) return "要找的文字必须出现在这段文字之前";
        if ("text_clicked".equals(key)) return "要点击的网页文字，填部分文字即可；多个同名时在「出现数量」里选第几个";
        if ("appear_num".equals(key)) return "多个同名时填 2 表示取第 2 个；留空取第 1 个";
        if ("exact".equals(key)) return "勾上则文字必须完全一致才算匹配";
        if ("but_str".equals(key)) return "填提交按钮上的文字；留空则自动找表单的提交按钮";
        if ("inputlist".equals(key)) return "按顺序把每行内容填进页面第 1、2、3 个输入框";
        if ("enter_site".equals(key)) return "要进入的网址，需以 http:// 或 https:// 开头";
        if ("compare_num_judge".equals(key)) return "判断页面上的数值与右边填的数值的大小关系";
        if ("set_time".equals(key)) return "格式 时:分，例如 08:30";
        if ("old_text".equals(key)) return "页面上要被替换掉的文字";
        if ("change_to".equals(key)) return "替换成什么，留空表示删掉";
        if ("script_sn".equals(key)) return "要控制的脚本序号，从 1 开始";
        if ("fix_to".equals(key)) return "填 开 或 关";
        if ("content".equals(key)) return "执行到这一步时在通知栏弹出的提醒内容";
        if ("plugin".equals(key)) return "填插件名称（插件功能需自备插件文件）";
        if ("window_name".equals(key)) return "新窗口的名字，便于在窗口列表里辨认";
        if ("window_ua".equals(key)) return "新窗口使用的浏览器标识，留空用默认";
        if ("window_proxy".equals(key)) return "新窗口的代理地址，格式 ip:端口，留空不用代理";
        if ("bund_script".equals(key)) return "新窗口要绑定的脚本集名称，留空则不绑定";
        return "该字段的说明";
    }
}
