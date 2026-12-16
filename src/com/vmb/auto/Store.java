package com.vmb.auto;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/** 脚本与设置存储 */
public class Store {

    private static final String PREF = "ab_pref";

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /* ---------- 脚本 ---------- */

    public static JSONArray scripts(Context c) {
        String raw = sp(c).getString("scripts", "");
        if (raw == null || raw.length() == 0) {
            JSONArray a = new JSONArray();
            a.put(mk("s1", "演示：读取页面信息", DEMO_READ));
            a.put(mk("s2", "演示：查找元素并点击", DEMO_CLICK));
            a.put(mk("s3", "演示：循环轮询任务", DEMO_LOOP));
            save(c, a);
            return a;
        }
        try {
            return new JSONArray(raw);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static JSONObject mk(String id, String name, String code) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name);
            o.put("code", code);
        } catch (Exception ignored) {
        }
        return o;
    }

    public static void save(Context c, JSONArray a) {
        sp(c).edit().putString("scripts", a.toString()).apply();
    }

    public static JSONObject find(Context c, String id) {
        if (id == null || id.length() == 0) return null;
        JSONArray a = scripts(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return o;
        }
        return null;
    }

    public static int indexOf(Context c, String id) {
        JSONArray a = scripts(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return i;
        }
        return -1;
    }

    public static String newId() {
        return "s" + System.currentTimeMillis();
    }

    /* ---------- 设置 ---------- */

    public static String curScript(Context c) {
        return sp(c).getString("cur", "");
    }

    public static void setCurScript(Context c, String id) {
        sp(c).edit().putString("cur", id).apply();
    }

    public static boolean autoRun(Context c) {
        return sp(c).getBoolean("auto", true);
    }

    public static void setAutoRun(Context c, boolean v) {
        sp(c).edit().putBoolean("auto", v).apply();
    }

    public static int reloadSec(Context c) {
        return sp(c).getInt("reload", 0);
    }

    public static void setReloadSec(Context c, int v) {
        sp(c).edit().putInt("reload", v).apply();
    }

    public static int uaMode(Context c) {
        return sp(c).getInt("ua", 0);
    }

    public static void setUaMode(Context c, int v) {
        sp(c).edit().putInt("ua", v).apply();
    }

    /* ---------- 内置示例 ---------- */

    private static final String DEMO_READ =
            "// 读取当前页面信息\n" +
            "AB.log('标题: ' + document.title);\n" +
            "AB.log('网址: ' + location.href);\n" +
            "AB.log('链接数: ' + AB.all('a').length);\n" +
            "AB.toast('页面已读取');\n";

    private static final String DEMO_CLICK =
            "// 等待元素出现后点击（选择器支持 CSS / XPath / @文字）\n" +
            "await AB.wait('body', 8000);\n" +
            "var links = AB.all('a');\n" +
            "for (var i = 0; i < links.length && i < 3; i++) {\n" +
            "  AB.log((i + 1) + '. ' + (links[i].innerText || links[i].href));\n" +
            "}\n" +
            "// 需要时改成你自己的元素：\n" +
            "// await AB.input('#keyword', '手机');\n" +
            "// await AB.click('#search');\n" +
            "AB.toast('找到 ' + links.length + ' 个链接');\n";

    private static final String DEMO_LOOP =
            "// 循环轮询：适合签到、抢购、监控\n" +
            "var round = 0;\n" +
            "while (!window.__AB_STOP) {\n" +
            "  round++;\n" +
            "  AB.log('第 ' + round + ' 轮 · ' + new Date().toLocaleTimeString());\n" +
            "  try {\n" +
            "    if (AB.exists('#sign')) {\n" +
            "      await AB.click('#sign');\n" +
            "      AB.toast('第 ' + round + ' 轮已执行');\n" +
            "      break;\n" +
            "    }\n" +
            "  } catch (e) {\n" +
            "    AB.log('本轮异常: ' + e.message);\n" +
            "  }\n" +
            "  await AB.sleep(3000);\n" +
            "}\n";
}
