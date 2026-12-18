package com.vmb.auto;

import android.content.Context;
import org.json.JSONObject;

/** JS 注入与单步代码生成 */
public class Js {

    public static String readAsset(Context c, String name) {
        try (java.io.InputStream in = c.getAssets().open(name);
             java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
            return new String(out.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    /** 注入 AB 接口 */
    public static String bridge(Context c) {
        return readAsset(c, "ab.js");
    }

    /** 注入录制器 */
    public static String recorder(Context c) {
        return readAsset(c, "rec.js");
    }

    /** 把一个步骤编译成「执行完回调 Android.stepDone」的 JS 片段 */
    public static String stepCode(JSONObject s) {
        return stepCode(s, false);
    }

    public static String stepCode(JSONObject s, boolean formSubmitCompat) {
        String type = s.optString("type");
        String param = s.optString("param", "");
        /* 双保险：param 空时回退 text_clicked，避免“空文字 = 点第一个可点元素” */
        if (param.length() == 0 && (ScriptStore.T_CLICK_TEXT.equals(type) || ScriptStore.T_COMPARE_NUM.equals(type))) {
            param = s.optString("text_clicked", "");
        }
        boolean exact0 = s.optBoolean("exact", false);
        String exs0 = s.optString("exact", "").trim().toLowerCase();
        if (exs0.equals("1") || exs0.equals("true") || exs0.equals("是")) exact0 = true;
        String before = s.optString("before", "");
        String after = s.optString("after", "");
        int index = s.optInt("index", 0);
        String wait = s.optString("wait", "");

        StringBuilder body = new StringBuilder();
        if (ScriptStore.T_CLICK_TEXT.equals(type)) {
            if (param.trim().length() == 0) {
                /* 没填点击文字绝不允许“点页面里随便一个可点元素”——那是静默误点 */
                return "(async function(){Android.stepDone('FAIL|第几步的「点击文字」没有填写内容，已拦下（不会再乱点页面）');})();";
            }
            if (wait.length() > 0) body.append("await AB.waitText(").append(q(wait)).append(", 20000);");
            body.append("await AB.clickText(").append(q(param)).append(", ").append(exact0).append(", ")
                    .append(index).append(", ").append(q(before)).append(", ").append(q(after)).append(");");
        } else if (ScriptStore.T_CLICK_IMAGE.equals(type)) {
            body.append("await AB.clickImage(").append(index).append(", ").append(q(before)).append(", ").append(q(after)).append(");");
        } else if (ScriptStore.T_SUBMIT.equals(type)) {
            // 输入内容每行填一个输入框；原版序列化的是「输入框1..N」，这里也要认得
            boolean regex = s.optBoolean("regex", false);
            boolean keepValue = s.optBoolean("keep", false);
            String[] vals;
            int[] nativeIdx = null;
            if (param.length() > 0) {
                vals = param.split("\n");
            } else {
                java.util.ArrayList<String> got = new java.util.ArrayList<String>();
                java.util.ArrayList<Integer> idxs = new java.util.ArrayList<Integer>();
                for (int i = 1; i <= 20; i++) {
                    String k = "输入框" + i;
                    if (!s.has(k)) continue;
                    got.add(s.optString(k, ""));
                    idxs.add(Integer.valueOf(i - 1));
                }
                vals = got.toArray(new String[0]);
                if (!idxs.isEmpty()) {
                    nativeIdx = new int[idxs.size()];
                    for (int i = 0; i < idxs.size(); i++) nativeIdx[i] = idxs.get(i).intValue();
                }
            }
            if (vals == null) vals = new String[0];
            StringBuilder arr = new StringBuilder("[");
            for (int i = 0; i < vals.length; i++) {
                if (i > 0) arr.append(",");
                arr.append(q(vals[i].trim()));
            }
            arr.append("]");
            String idxArr = "null";
            if (nativeIdx != null) {
                StringBuilder ia = new StringBuilder("[");
                for (int i = 0; i < nativeIdx.length; i++) {
                    if (i > 0) ia.append(",");
                    ia.append(nativeIdx[i]);
                }
                idxArr = ia.append("]").toString();
            }
            boolean autoSubmit = s.optBoolean("auto_submit", false);
            int capIdx = s.optBoolean("cap_inline", false)
                    ? Math.max(0, s.optInt("cap_input_index", 3) - 1) : -1;
            body.append("await AB.submitMulti(").append(arr).append(", ").append(q(s.optString("btn", "")))
                    .append(", ").append(index).append(", ").append(regex).append(", ").append(formSubmitCompat)
                    .append(", ").append(keepValue).append(", ").append(idxArr).append(", ").append(autoSubmit)
                    .append(", ").append(capIdx).append(");");
        } else if (ScriptStore.T_TEXT_REPLACE.equals(type)) {
            String an = s.optString("appear_num", "").trim();
            body.append("await AB.replaceText(").append(q(s.optString("old_text", ""))).append(", ")
                    .append(q(s.optString("change_to", ""))).append(", ").append(an.length() == 0 ? "null" : an).append(");");
        } else if (ScriptStore.T_LOGIC_TEXT.equals(type)) {
            body.append("await AB.waitText(").append(q(s.optString("text_appear", ""))).append(", 8000);");
        } else if (ScriptStore.T_COMPARE_NUM.equals(type)) {
            String marker = s.optString("text_behind", s.optString("before", ""));
            String beforeTxt = s.optString("text_before", s.optString("after", ""));
            body.append("await AB.compareClick(").append(q(marker)).append(", ")
                    .append(s.optInt("compare_num_judge_pos", 0)).append(", ")
                    .append(s.optDouble("compare_num_judge", 0)).append(", ")
                    .append(q(s.optString("text_clicked", ""))).append(", ")
                    .append(s.optInt("appear_num", 0)).append(", ")
                    .append(q(beforeTxt)).append(");");
        } else if (ScriptStore.T_WAIT_TEXT.equals(type)) {
            body.append("await AB.waitText(").append(q(param)).append(", 20000);");
        } else if (ScriptStore.T_SLEEP.equals(type)) {
            int ms = s.optInt("delay", 0);
            if (ms <= 0) {
                try {
                    ms = Integer.parseInt(param.trim());
                } catch (Exception ignored) {
                }
            }
            body.append("await AB.sleep(").append(ms > 0 ? ms : 1000).append(");");
        } else if (ScriptStore.T_JS.equals(type)) {
            body.append("await (async function(){\n").append(param).append("\n})();");
        } else {
            /* 未识别类型原来走 sleep(1) 然后报 OK，等于“什么都没做却打勾”，必须明确失败 */
            return "(async function(){Android.stepDone('FAIL|未识别的步骤类型：" + q(type) + "，这一步没有执行');})();";
        }

        return "(async function(){try{" + body +
                ";Android.stepDone('OK');}catch(e){Android.stepDone('FAIL|'+(e&&e.message?e.message:String(e)));}})();";
    }

    private static String q(String s) {
        return JSONObject.quote(s == null ? "" : s);
    }
}
