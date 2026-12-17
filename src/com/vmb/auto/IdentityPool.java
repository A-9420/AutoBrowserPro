package com.vmb.auto;

/**
 * 4.17.0 标识池：窗口自动分配时按品牌轮转，优先保证 UC / 百度 / Firefox / QQ / 微信 / 夸克 覆盖，
 * 预设用完后再按品牌合成，避免 194 条预设之后全部退化成 Android Chrome。
 *
 * 这里只负责“下一个该分哪个品牌”，具体 UA 仍由 MainActivity.synthFamilyUa() 生成，
 * 这样旧版预设、锁定标识、自定义标识都不受影响。
 */
public final class IdentityPool {

    /** 优先品牌：每个调度周期出现两次，141 窗时每个至少 6 条。 */
    public static final String[] PRIORITY = {
            "UC", "百度", "Firefox", "QQ", "微信", "夸克"
    };

    /** 全部可自动分配族群；不含“自动”和爬虫/机器人。 */
    public static final String[] FAMILIES = {
            "UC", "百度", "Firefox", "QQ", "微信", "夸克",
            "Chrome", "Safari", "Edge", "Opera", "Brave", "Vivaldi",
            "华为", "小米", "三星", "OPPO", "vivo", "荣耀", "一加", "真我",
            "魅族", "努比亚", "红魔", "索尼", "华硕", "摩托罗拉", "中兴", "联想",
            "搜狗", "360", "2345"
    };

    /** 非优先品牌：每个调度周期出现一次。 */
    private static final String[] OTHERS = {
            "Chrome", "Safari", "Edge", "Opera", "Brave", "Vivaldi",
            "华为", "小米", "三星", "OPPO", "vivo", "荣耀", "一加", "真我",
            "魅族", "努比亚", "红魔", "索尼", "华硕", "摩托罗拉", "中兴", "联想",
            "搜狗", "360", "2345"
    };

    /** 调度周期长度：6 个优先品牌 ×2 + 25 个其它品牌 = 37。 */
    public static final int CYCLE = 37;

    private IdentityPool() { }

    /** 第 seq 个窗口应取的品牌；seq 会一直递增，窗口数不设上限。 */
    public static String familyAt(int seq) {
        int p = Math.floorMod(seq, CYCLE);
        if (p < PRIORITY.length * 2) return PRIORITY[p / 2];
        return OTHERS[p - PRIORITY.length * 2];
    }

    /** 内置预设名是否属于该品牌。 */
    public static boolean matches(String family, String presetName) {
        if (family == null || presetName == null) return false;
        String f = family.trim();
        String n = presetName.trim();
        if (f.length() == 0 || n.length() == 0) return false;
        if (n.contains(f)) return true;
        if ("华为".equals(f)) return n.contains("HarmonyOS") || n.contains("鸿蒙");
        if ("360".equals(f)) return n.contains("360");
        if ("2345".equals(f)) return n.contains("2345");
        if ("Chrome".equals(f)) return n.contains("Chrome") && !n.contains("Edge");
        return false;
    }

    /** 给界面用：品牌短名，避免“微信内置浏览器（安卓）”这种长名字撑破列表。 */
    public static String shortName(String family) {
        if (family == null) return "";
        if ("Firefox".equals(family)) return "Firefox";
        if ("Chrome".equals(family)) return "Chrome";
        if ("Safari".equals(family)) return "Safari";
        return family;
    }
}
